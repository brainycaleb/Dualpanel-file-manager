package com.example.data.remote

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.example.data.ops.OperationLog
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface VaultKeyProvider {
    fun getOrCreateKey(): SecretKey?
}

object AndroidKeystoreVaultKeyProvider : VaultKeyProvider {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "panevault_remote_vault_v1"

    override fun getOrCreateKey(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey) ?: run {
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            generator.init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            generator.generateKey()
        }
    }.getOrNull()
}

enum class VaultStatus {
    HEALTHY,
    KEYSTORE_UNAVAILABLE_SESSION_ONLY,
    RECOVERED_FROM_BACKUP,
    DECRYPT_FAILED_QUARANTINED,
    CORRUPT_QUARANTINED
}

data class VaultHealth(
    val status: VaultStatus = VaultStatus.HEALTHY,
    val message: String = "",
    val quarantinedBackupFile: File? = null
)

/**
 * Hardware-backed AES-256-GCM credential vault for persistent Remote Drive & media logins
 * with atomic `.tmp`/`.bak` replacement, verified backup recovery, and non-destructive
 * quarantine of unreadable/key-invalidated vault blobs.
 */
class RemoteCredentialVault @JvmOverloads constructor(
    private val storeFile: File,
    private val keyProvider: VaultKeyProvider = AndroidKeystoreVaultKeyProvider
) {

    companion object {
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val IV_LENGTH_BYTES = 12
    }

    private val lock = Any()
    private val inMemoryCache = ConcurrentHashMap<String, String>()
    private val persistedKeys = ConcurrentHashMap.newKeySet<String>()
    private var loaded = false

    @Volatile
    private var healthState = VaultHealth()

    private val backupFile: File
        get() = File(storeFile.parentFile ?: File("."), "${storeFile.name}.bak")

    fun getHealth(): VaultHealth {
        ensureLoaded()
        return healthState
    }

    fun listQuarantinedBackups(): List<File> {
        val dir = storeFile.parentFile ?: return emptyList()
        val prefix = "${storeFile.name}.corrupt."
        return dir.listFiles()
            ?.filter { it.isFile && it.name.startsWith(prefix) && it.name.endsWith(".bak") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
    }

    fun loadAll(): Map<String, String> {
        synchronized(lock) {
            ensureLoadedLocked()
            return HashMap(inMemoryCache)
        }
    }

    fun getSecret(profileId: String): String {
        ensureLoaded()
        return inMemoryCache[profileId].orEmpty()
    }

    fun hasPersistedSecret(profileId: String): Boolean {
        ensureLoaded()
        return !inMemoryCache[profileId].isNullOrEmpty()
    }

    fun isPersistedOnDisk(profileId: String): Boolean {
        ensureLoaded()
        return profileId in persistedKeys
    }

    fun setSessionOnlySecret(profileId: String, secret: String) {
        ensureLoaded()
        if (secret.isEmpty()) {
            inMemoryCache.remove(profileId)
        } else {
            inMemoryCache[profileId] = secret
        }
    }

    fun saveSecret(profileId: String, secret: String, persistToVault: Boolean) {
        synchronized(lock) {
            ensureLoadedLocked()
            if (secret.isEmpty()) {
                inMemoryCache.remove(profileId)
            } else {
                inMemoryCache[profileId] = secret
            }
            val diskMap = if (persistedKeys.isNotEmpty()) {
                persistedKeys.mapNotNull { key -> inMemoryCache[key]?.let { key to it } }.toMap().toMutableMap()
            } else {
                readFromDiskLocked(quarantineOnError = false).toMutableMap()
            }
            if (persistToVault && secret.isNotEmpty()) {
                diskMap[profileId] = secret
                val wrote = writeToDiskLocked(diskMap)
                if (wrote) persistedKeys.add(profileId) else persistedKeys.remove(profileId)
            } else if (!persistToVault || secret.isEmpty()) {
                val removed = diskMap.remove(profileId) != null
                persistedKeys.remove(profileId)
                if (removed) {
                    writeToDiskLocked(diskMap)
                }
            }
        }
    }

    fun removeSecret(profileId: String) {
        synchronized(lock) {
            ensureLoadedLocked()
            inMemoryCache.remove(profileId)
            val diskMap = if (persistedKeys.isNotEmpty()) {
                persistedKeys.mapNotNull { key -> inMemoryCache[key]?.let { key to it } }.toMap().toMutableMap()
            } else {
                readFromDiskLocked(quarantineOnError = false).toMutableMap()
            }
            val removed = diskMap.remove(profileId) != null
            persistedKeys.remove(profileId)
            if (removed) {
                writeToDiskLocked(diskMap)
            }
        }
    }

    fun clearQuarantinedState() {
        synchronized(lock) {
            healthState = VaultHealth(VaultStatus.HEALTHY, "")
        }
    }

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(lock) {
            ensureLoadedLocked()
        }
    }

    private fun ensureLoadedLocked() {
        if (loaded) return
        loaded = true
        val diskSecrets = readFromDiskLocked(quarantineOnError = true)
        persistedKeys.clear()
        diskSecrets.forEach { (k, v) ->
            if (v.isNotEmpty()) {
                inMemoryCache[k] = v
                persistedKeys.add(k)
            }
        }
    }

    private fun tryDecryptFile(file: File, key: SecretKey): Result<Map<String, String>> = runCatching {
        val raw = file.readText(Charsets.UTF_8).trim()
        if (raw.isEmpty()) error("Empty credential vault file")
        val payload = Base64.getDecoder().decode(raw)
        if (payload.size <= IV_LENGTH_BYTES) error("Truncated ciphertext payload")
        val iv = payload.copyOfRange(0, IV_LENGTH_BYTES)
        val cipherBytes = payload.copyOfRange(IV_LENGTH_BYTES, payload.size)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plain = String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        val obj = JSONObject(plain)
        buildMap {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k, "")
                if (v.isNotEmpty()) put(k, v)
            }
        }
    }

    private fun quarantineFile(corruptFile: File): File? {
        if (!corruptFile.exists()) return null
        val parent = corruptFile.parentFile ?: File(".")
        val quarantine = File(parent, "${storeFile.name}.corrupt.${System.currentTimeMillis()}.bak")
        return runCatching {
            if (!corruptFile.renameTo(quarantine)) {
                corruptFile.copyTo(quarantine, overwrite = true)
                corruptFile.delete()
            }
            quarantine
        }.getOrNull()
    }

    private fun writeFileSynced(target: File, content: String): Boolean {
        val parent = target.parentFile ?: File(".")
        parent.mkdirs()
        val tmp = File(parent, "${target.name}.tmp")
        return runCatching {
            FileOutputStream(tmp).use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            if (!tmp.renameTo(target)) {
                FileOutputStream(target).use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                    out.fd.sync()
                }
                tmp.delete()
            }
            true
        }.getOrElse {
            runCatching { tmp.delete() }
            false
        }
    }

    private fun readFromDiskLocked(quarantineOnError: Boolean): Map<String, String> {
        val hasPrimary = storeFile.exists()
        val hasBackup = backupFile.exists()
        if (!hasPrimary && !hasBackup) {
            healthState = VaultHealth(VaultStatus.HEALTHY, "")
            return emptyMap()
        }

        val key = keyProvider.getOrCreateKey()
        if (key == null) {
            healthState = VaultHealth(
                status = VaultStatus.KEYSTORE_UNAVAILABLE_SESSION_ONLY,
                message = "Keystore unavailable; existing vault on disk was preserved untouched.",
                quarantinedBackupFile = if (hasPrimary) storeFile else backupFile
            )
            return emptyMap()
        }

        if (hasPrimary) {
            val primaryResult = tryDecryptFile(storeFile, key)
            if (primaryResult.isSuccess) {
                healthState = VaultHealth(VaultStatus.HEALTHY, "")
                return primaryResult.getOrThrow()
            }
            val primaryError = primaryResult.exceptionOrNull()
            // Primary failed: try verified .bak before declaring corruption
            if (hasBackup) {
                val backupResult = tryDecryptFile(backupFile, key)
                if (backupResult.isSuccess) {
                    val quarantined = if (quarantineOnError) quarantineFile(storeFile) else null
                    val rawBak = runCatching { backupFile.readText(Charsets.UTF_8) }.getOrNull()
                    if (!rawBak.isNullOrBlank()) {
                        writeFileSynced(storeFile, rawBak)
                    }
                    healthState = VaultHealth(
                        status = VaultStatus.RECOVERED_FROM_BACKUP,
                        message = "Primary credential vault was damaged and recovered automatically from backup.",
                        quarantinedBackupFile = quarantined
                    )
                    OperationLog.warn("Vault", healthState.message, detail = quarantined?.name)
                    return backupResult.getOrThrow()
                }
            }

            if (quarantineOnError) {
                val quarantined = quarantineFile(storeFile)
                if (hasBackup) quarantineFile(backupFile)
                val status = if (primaryError is GeneralSecurityException) {
                    VaultStatus.DECRYPT_FAILED_QUARANTINED
                } else {
                    VaultStatus.CORRUPT_QUARANTINED
                }
                val msg = if (status == VaultStatus.DECRYPT_FAILED_QUARANTINED) {
                    "Encrypted vault key changed or ciphertext tag failed; unreadable vault quarantined."
                } else {
                    "Credential vault file was malformed; unreadable data quarantined."
                }
                healthState = VaultHealth(status = status, message = msg, quarantinedBackupFile = quarantined)
                OperationLog.warn("Vault", msg, detail = primaryError?.message)
            }
            return emptyMap()
        }

        // Only backup exists
        val backupResult = tryDecryptFile(backupFile, key)
        if (backupResult.isSuccess) {
            val rawBak = runCatching { backupFile.readText(Charsets.UTF_8) }.getOrNull()
            if (!rawBak.isNullOrBlank()) {
                writeFileSynced(storeFile, rawBak)
            }
            healthState = VaultHealth(
                status = VaultStatus.RECOVERED_FROM_BACKUP,
                message = "Recovered missing credential vault from verified backup."
            )
            return backupResult.getOrThrow()
        }
        if (quarantineOnError) {
            val quarantined = quarantineFile(backupFile)
            healthState = VaultHealth(
                status = VaultStatus.CORRUPT_QUARANTINED,
                message = "Orphan vault backup could not be decrypted and was quarantined.",
                quarantinedBackupFile = quarantined
            )
        }
        return emptyMap()
    }

    private fun writeToDiskLocked(map: Map<String, String>): Boolean {
        val key = keyProvider.getOrCreateKey()
        if (key == null) {
            healthState = VaultHealth(
                status = VaultStatus.KEYSTORE_UNAVAILABLE_SESSION_ONLY,
                message = "Keystore unavailable; secrets stored in session memory only."
            )
            return false
        }
        return runCatching {
            if (map.isEmpty()) {
                if (storeFile.exists()) storeFile.delete()
                if (backupFile.exists()) backupFile.delete()
                return@runCatching true
            }
            storeFile.parentFile?.mkdirs()
            val obj = JSONObject()
            map.forEach { (k, v) -> obj.put(k, v) }
            val plainBytes = obj.toString().toByteArray(Charsets.UTF_8)
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainBytes)
            val combined = ByteBuffer.allocate(iv.size + encrypted.size)
                .put(iv)
                .put(encrypted)
                .array()
            val encoded = Base64.getEncoder().encodeToString(combined)

            if (storeFile.exists()) {
                val existingRaw = runCatching { storeFile.readText(Charsets.UTF_8) }.getOrNull()
                if (!existingRaw.isNullOrBlank()) {
                    writeFileSynced(backupFile, existingRaw)
                }
            }
            val wrotePrimary = writeFileSynced(storeFile, encoded)
            if (wrotePrimary) {
                healthState = VaultHealth(VaultStatus.HEALTHY, "")
            }
            wrotePrimary
        }.getOrElse { err ->
            OperationLog.error("Vault", "Failed writing encrypted credential vault", throwable = err)
            false
        }
    }
}
