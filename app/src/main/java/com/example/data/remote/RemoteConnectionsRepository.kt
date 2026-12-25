package com.example.data.remote

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Stores remote connection metadata (no plaintext passwords) and keeps optional
 * session-only passwords in memory.
 */
class RemoteConnectionsRepository(private val storeFile: File) {

    constructor(context: Context) : this(File(context.filesDir, "remote_profiles.json"))

    private val lock = Any()
    private val sessionPasswords = ConcurrentHashMap<String, String>()

    suspend fun loadProfiles(): List<RemoteProfile> = withContext(Dispatchers.IO) {
        synchronized(lock) { readInternal() }
    }

    suspend fun saveProfile(profile: RemoteProfile, sessionPassword: String? = null): List<RemoteProfile> =
        withContext(Dispatchers.IO) {
            if (!sessionPassword.isNullOrEmpty()) {
                sessionPasswords[profile.id] = sessionPassword
            }
            synchronized(lock) {
                val current = readInternal().filterNot { it.id == profile.id }
                val updated = listOf(profile) + current
                writeInternal(updated)
                updated
            }
        }

    suspend fun deleteProfile(profileId: String): List<RemoteProfile> = withContext(Dispatchers.IO) {
        sessionPasswords.remove(profileId)
        synchronized(lock) {
            val updated = readInternal().filterNot { it.id == profileId }
            writeInternal(updated)
            updated
        }
    }

    fun getSessionPassword(profileId: String): String = sessionPasswords[profileId].orEmpty()

    fun setSessionPassword(profileId: String, password: String) {
        if (password.isEmpty()) sessionPasswords.remove(profileId)
        else sessionPasswords[profileId] = password
    }

    private fun readInternal(): List<RemoteProfile> {
        if (!storeFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(storeFile.readText(Charsets.UTF_8))
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val host = o.optString("host").trim()
                    if (host.isEmpty()) continue
                    val protoName = o.optString("protocol", RemoteProtocol.WEBDAV.name)
                    val proto = runCatching { RemoteProtocol.valueOf(protoName) }.getOrDefault(RemoteProtocol.WEBDAV)
                    add(
                        RemoteProfile(
                            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                            label = o.optString("label").ifBlank { host },
                            protocol = proto,
                            host = host,
                            port = o.optInt("port", proto.defaultPort).coerceIn(1, 65535),
                            basePath = o.optString("basePath", "/").ifBlank { "/" },
                            username = o.optString("username", ""),
                            useTls = o.optBoolean("useTls", proto == RemoteProtocol.WEBDAV)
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
