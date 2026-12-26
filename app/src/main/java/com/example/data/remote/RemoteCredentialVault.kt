package com.example.data.remote

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore (AES-256-GCM) credential vault for persistent
 * Remote Drive logins (app passwords, OAuth Bearer tokens, WebDAV/FTP secrets).
 * Falls back cleanly to memory-only when Keystore is unavailable in headless JVM tests.
 */
class RemoteCredentialVault(private val storeFile: File) {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "panevault_remote_vault_v1"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val IV_LENGTH_BYTES = 12
    }

    private val lock = Any()
    private val inMemoryCache = ConcurrentHashMap<String, String>()
    private var loaded = false

    fun loadAll(): Map<String, String> {
        synchronized(lock) {
            if (!loaded) {
                loaded = true
                readFromDiskLocked().forEach { (k, v) ->
                    if (v.isNotEmpty()) inMemoryCache[k] = v
                }
            }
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
            if (!loaded) {
                loaded = true
                readFromDiskLocked().forEach { (k, v) ->
                    if (v.isNotEmpty()) inMemoryCache[k] = v
                }
            }
            if (secret.isEmpty()) {
                inMemoryCache.remove(profileId)
            } else {
                inMemoryCache[profileId] = secret
            }
            val diskMap = readFromDiskLocked().toMutableMap()
            if (persistToVault && secret.isNotEmpty()) {
                diskMap[profileId] = secret
                writeToDiskLocked(diskMap)
            } else if (!persistToVault || secret.isEmpty()) {
                if (diskMap.remove(profileId) != null) {
                    writeToDiskLocked(diskMap)
                }
            }
        }
    }

    fun removeSecret(profileId: String) {
        synchronized(lock) {
            if (!loaded) {
                loaded = true
                readFromDiskLocked().forEach { (k, v) ->
                    if (v.isNotEmpty()) inMemoryCache[k] = v
                }
            }
            inMemoryCache.remove(profileId)
            val diskMap = readFromDiskLocked().toMutableMap()
            if (diskMap.remove(profileId) != null) {
                writeToDiskLocked(diskMap)
            }
        }
    }

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(lock) {
            if (!loaded) {
                loaded = true
                readFromDiskLocked().forEach { (k, v) ->
                    if (v.isNotEmpty()) inMemoryCache[k] = v
                }
            }
        }
    }

    private fun getOrCreateKey(): SecretKey? = runCatching {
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

    private fun readFromDiskLocked(): Map<String, String> {
        if (!storeFile.exists()) return emptyMap()
        val key = getOrCreateKey() ?: return emptyMap()
        return runCatching {
            val raw = storeFile.readText(Charsets.UTF_8).trim()
            if (raw.isEmpty()) return emptyMap()
            val payload = Base64.getDecoder().decode(raw)
            if (payload.size <= IV_LENGTH_BYTES) return emptyMap()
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
        }.getOrElse { emptyMap() }
    }

    private fun writeToDiskLocked(map: Map<String, String>) {
        val key = getOrCreateKey() ?: return
        runCatching {
            if (map.isEmpty()) {
                if (storeFile.exists()) storeFile.delete()
                return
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
            val tmp = File(storeFile.parentFile, "${storeFile.name}.tmp")
            tmp.writeText(encoded, Charsets.UTF_8)
            if (!tmp.renameTo(storeFile)) {
                storeFile.writeText(encoded, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }
}
