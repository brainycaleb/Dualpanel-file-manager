package com.example.data.remote

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Persists remote & cloud storage connection profiles along with encrypted
 * credentials/tokens/SSH private keys via [RemoteCredentialVault] when persistent login is enabled.
 */
class RemoteConnectionsRepository(
    private val storeFile: File,
    private val credentialVault: RemoteCredentialVault =
        RemoteCredentialVault(File(storeFile.parentFile ?: File("."), "remote_credentials.enc"))
) {

    constructor(context: Context) : this(
        storeFile = File(context.filesDir, "remote_profiles.json"),
        credentialVault = RemoteCredentialVault(File(context.filesDir, "remote_credentials.enc"))
    )

    companion object {
        private const val SSH_KEY_PREFIX = "ssh_key:"
    }

    private val lock = Any()

    suspend fun loadProfiles(): List<RemoteProfile> = withContext(Dispatchers.IO) {
        credentialVault.loadAll()
        synchronized(lock) { readInternal() }
    }

    suspend fun saveProfile(
        profile: RemoteProfile,
        sessionPassword: String? = null,
        sessionSshPrivateKey: String? = null
    ): List<RemoteProfile> = withContext(Dispatchers.IO) {
        if (sessionPassword != null) {
            if (sessionPassword.isNotEmpty()) {
                credentialVault.saveSecret(profile.id, sessionPassword, persistToVault = profile.rememberLogin)
            } else if (!profile.rememberLogin) {
                credentialVault.removeSecret(profile.id)
            }
        } else if (!profile.rememberLogin) {
            val existing = credentialVault.getSecret(profile.id)
            credentialVault.saveSecret(profile.id, existing, persistToVault = false)
        }
        if (sessionSshPrivateKey != null) {
            val keySlot = "$SSH_KEY_PREFIX${profile.id}"
            if (sessionSshPrivateKey.isNotEmpty()) {
                credentialVault.saveSecret(keySlot, sessionSshPrivateKey, persistToVault = profile.rememberLogin)
            } else {
                credentialVault.removeSecret(keySlot)
            }
        }
        synchronized(lock) {
            val current = readInternal().filterNot { it.id == profile.id }
            val updated = listOf(profile) + current
            writeInternal(updated)
            updated
        }
    }

    suspend fun touchLastConnected(profileId: String): List<RemoteProfile> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val current = readInternal()
            val updated = current.map {
                if (it.id == profileId) it.copy(lastConnectedMillis = now) else it
            }
            writeInternal(updated)
            updated
        }
    }

    suspend fun updateSshHostFingerprint(profileId: String, fingerprint: String): List<RemoteProfile> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val current = readInternal()
            val updated = current.map {
                if (it.id == profileId) it.copy(sshHostFingerprint = fingerprint) else it
            }
            writeInternal(updated)
            updated
        }
    }

    suspend fun signOutProfile(profileId: String): List<RemoteProfile> = withContext(Dispatchers.IO) {
        credentialVault.removeSecret(profileId)
        credentialVault.removeSecret("$SSH_KEY_PREFIX$profileId")
        synchronized(lock) {
            val updated = readInternal().map {
                if (it.id == profileId) it.copy(safTreeUri = "", rememberLogin = false) else it
            }
            writeInternal(updated)
            updated
        }
    }

    suspend fun deleteProfile(profileId: String): List<RemoteProfile> = withContext(Dispatchers.IO) {
        credentialVault.removeSecret(profileId)
        credentialVault.removeSecret("$SSH_KEY_PREFIX$profileId")
        synchronized(lock) {
            val updated = readInternal().filterNot { it.id == profileId }
            writeInternal(updated)
            updated
        }
    }

    fun getSessionPassword(profileId: String): String = credentialVault.getSecret(profileId)

    fun getSshPrivateKey(profileId: String): String = credentialVault.getSecret("$SSH_KEY_PREFIX$profileId")

    fun saveSshPrivateKeySession(profileId: String, pem: String, persistToVault: Boolean) {
        val keySlot = "$SSH_KEY_PREFIX$profileId"
        if (pem.isEmpty()) credentialVault.removeSecret(keySlot)
        else credentialVault.saveSecret(keySlot, pem, persistToVault = persistToVault)
    }

    fun hasSavedLogin(profile: RemoteProfile): Boolean {
        return when (profile.protocol) {
            RemoteProtocol.CLOUD_SAF -> profile.safTreeUri.isNotBlank()
            RemoteProtocol.SFTP -> credentialVault.hasPersistedSecret(profile.id) ||
                credentialVault.hasPersistedSecret("$SSH_KEY_PREFIX${profile.id}")
            RemoteProtocol.SMB -> profile.rememberLogin && (
                credentialVault.hasPersistedSecret(profile.id) || profile.username.isBlank()
            )
            else -> credentialVault.hasPersistedSecret(profile.id)
        }
    }

    fun setSessionPassword(profileId: String, password: String) {
        credentialVault.setSessionOnlySecret(profileId, password)
    }

    private fun readInternal(): List<RemoteProfile> {
        if (!storeFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(storeFile.readText(Charsets.UTF_8))
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val protoName = o.optString("protocol", RemoteProtocol.WEBDAV.name)
                    val proto = runCatching { RemoteProtocol.valueOf(protoName) }.getOrDefault(RemoteProtocol.WEBDAV)
                    val host = o.optString("host").trim()
                    val safTreeUri = o.optString("safTreeUri", "")
                    if (host.isEmpty() && safTreeUri.isEmpty() && !proto.isApiBearerToken) continue
                    val providerName = o.optString("providerId", CloudProviderId.CUSTOM.name)
                    val providerId = runCatching { CloudProviderId.valueOf(providerName) }.getOrDefault(CloudProviderId.CUSTOM)
                    add(
                        RemoteProfile(
                            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                            label = o.optString("label").ifBlank { host.ifBlank { providerId.displayName } },
                            protocol = proto,
                            host = host,
                            port = o.optInt("port", proto.defaultPort).coerceIn(1, 65535),
                            basePath = o.optString("basePath", "/").ifBlank {
                                when (proto) {
                                    RemoteProtocol.GOOGLE_DRIVE_API, RemoteProtocol.ONEDRIVE_API -> "root"
                                    RemoteProtocol.BOX_API -> "0"
                                    else -> "/"
                                }
                            },
                            username = o.optString("username", ""),
                            useTls = o.optBoolean("useTls", proto == RemoteProtocol.WEBDAV || proto.isCloudProvider || proto == RemoteProtocol.SFTP),
                            providerId = providerId,
                            safTreeUri = safTreeUri,
                            rememberLogin = o.optBoolean("rememberLogin", true),
                            lastConnectedMillis = o.optLong("lastConnectedMillis", 0L),
                            smbShare = o.optString("smbShare", ""),
                            smbDomain = o.optString("smbDomain", ""),
                            sshUseKeyAuth = o.optBoolean("sshUseKeyAuth", false),
                            sshHostFingerprint = o.optString("sshHostFingerprint", "")
                        )
                    )
                }
            }
        }.getOrElse { emptyList() }
    }

    private fun writeInternal(items: List<RemoteProfile>) {
        storeFile.parentFile?.mkdirs()
        val arr = JSONArray()
        items.forEach { p ->
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("label", p.label)
                    .put("protocol", p.protocol.name)
                    .put("host", p.host)
                    .put("port", p.port)
                    .put("basePath", p.basePath)
                    .put("username", p.username)
                    .put("useTls", p.useTls)
                    .put("providerId", p.providerId.name)
                    .put("safTreeUri", p.safTreeUri)
                    .put("rememberLogin", p.rememberLogin)
                    .put("lastConnectedMillis", p.lastConnectedMillis)
                    .put("smbShare", p.smbShare)
                    .put("smbDomain", p.smbDomain)
                    .put("sshUseKeyAuth", p.sshUseKeyAuth)
                    .put("sshHostFingerprint", p.sshHostFingerprint)
            )
        }
        val json = arr.toString(2)
        val tmp = File(storeFile.parentFile, "${storeFile.name}.tmp")
        tmp.writeText(json, Charsets.UTF_8)
        if (!tmp.renameTo(storeFile)) {
            storeFile.writeText(json, Charsets.UTF_8)
            tmp.delete()
        }
    }
}
