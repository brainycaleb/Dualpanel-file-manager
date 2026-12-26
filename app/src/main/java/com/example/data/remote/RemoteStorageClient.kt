package com.example.data.remote

import com.example.data.ops.OperationLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.io.StringReader
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Base64
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Pure-JDK WebDAV (HTTP/HTTPS over raw sockets so PROPFIND/MKCOL work on Android/OpenJDK)
 * and passive FTP client. Supports directory listing, download, upload, mkdir, and delete.
 */
object RemoteStorageClient {

    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MAX_HEADER_LINE_BYTES = 16 * 1024
    private const val MAX_REDIRECTS = 3

    suspend fun listDirectory(
        profile: RemoteProfile,
        password: String,
        remotePath: String
    ): Result<List<RemoteEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            when (profile.protocol) {
                RemoteProtocol.WEBDAV -> webDavList(profile, password, remotePath)
                RemoteProtocol.FTP -> ftpList(profile, password, remotePath)
            }.also {
                OperationLog.info("Remote", "Listed ${it.size} item(s) at ${profile.label}:$remotePath")
            }
        }.onFailure { err ->
            OperationLog.error("Remote", "List failed on ${profile.label}:$remotePath", err)
        }
    }

    suspend fun downloadFile(
        profile: RemoteProfile,
        password: String,
        remotePath: String,
        destFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            destFile.parentFile?.mkdirs()
            val staging = com.example.data.ops.FileEngineSafety.buildPartialStagingFile(destFile)
            var promoted = false
            try {
                when (profile.protocol) {
                    RemoteProtocol.WEBDAV -> webDavDownload(profile, password, remotePath, staging)
                    RemoteProtocol.FTP -> ftpDownload(profile, password, remotePath, staging)
                }
                if (destFile.exists()) destFile.delete()
                if (!staging.renameTo(destFile)) {
                    staging.copyTo(destFile, overwrite = true)
                    staging.delete()
                }
                promoted = true
                OperationLog.info("Remote", "Downloaded ${destFile.name} from ${profile.label}")
                destFile
            } finally {
                if (!promoted && staging.exists()) runCatching { staging.delete() }
            }
        }.onFailure { err ->
            OperationLog.error("Remote", "Download failed: $remotePath", err)
        }
    }

    suspend fun uploadFile(
        profile: RemoteProfile,
        password: String,
        remoteDir: String,
        sourceFile: File
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceFile.isFile) { "Source must be a file" }
            val targetPath = joinRemotePath(remoteDir, sourceFile.name)
            when (profile.protocol) {
                RemoteProtocol.WEBDAV -> webDavUpload(profile, password, targetPath, sourceFile)
                RemoteProtocol.FTP -> ftpUpload(profile, password, targetPath, sourceFile)
            }
            OperationLog.info("Remote", "Uploaded ${sourceFile.name} to ${profile.label}:$remoteDir")
        }.onFailure { err ->
            OperationLog.error("Remote", "Upload failed: ${sourceFile.name}", err)
        }
    }

    suspend fun createDirectory(
        profile: RemoteProfile,
        password: String,
        parentDir: String,
        folderName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = sanitizeSingleSegment(folderName)
            require(cleanName.isNotEmpty()) { "Folder name cannot be empty" }
            val targetPath = joinRemotePath(parentDir, cleanName)
            when (profile.protocol) {
                RemoteProtocol.WEBDAV -> webDavMkcol(profile, password, targetPath)
                RemoteProtocol.FTP -> ftpMkdir(profile, password, targetPath)
            }
            OperationLog.info("Remote", "Created folder $cleanName on ${profile.label}")
        }.onFailure { err ->
            OperationLog.error("Remote", "Create folder failed: $folderName", err)
        }
    }

    suspend fun deleteEntry(
        profile: RemoteProfile,
        password: String,
        entry: RemoteEntry
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            when (profile.protocol) {
                RemoteProtocol.WEBDAV -> webDavDelete(profile, password, entry.remotePath)
                RemoteProtocol.FTP -> ftpDelete(profile, password, entry.remotePath, entry.isDirectory)
            }
            OperationLog.info("Remote", "Deleted ${entry.name} on ${profile.label}")
        }.onFailure { err ->
            OperationLog.error("Remote", "Delete failed: ${entry.remotePath}", err)
        }
    }

    fun joinRemotePath(dir: String, name: String): String {
        val base = dir.trim().trimEnd('/').ifEmpty { "" }
        val child = name.trim().trimStart('/')
        return if (child.isEmpty()) base.ifEmpty { "/" } else "$base/$child"
    }

    fun parentRemotePath(path: String): String {
        val clean = path.trim().trimEnd('/')
        if (clean.isEmpty() || clean == "/") return "/"
        val idx = clean.lastIndexOf('/')
        return if (idx <= 0) "/" else clean.substring(0, idx)
    }

    /** Strips control characters (including CR/LF) to prevent protocol command/header injection. */
    internal fun sanitizeControlChars(value: String): String =
        value.replace("\r", "").replace("\n", "").replace("\u0000", "")

    private fun sanitizeSingleSegment(name: String): String =
        sanitizeControlChars(name).trim().trim('/').replace("/", "_")

    // ─── WebDAV HTTP/1.1 Socket Client (supports PROPFIND, MKCOL, GET, PUT, DELETE) ───

    private data class HttpResponseHead(
        val statusCode: Int,
        val statusLine: String,
        val headers: Map<String, String>
    )

    private fun encodeWebDavPath(remotePath: String, trailingSlash: Boolean): String {
        val cleanPath = sanitizeControlChars(remotePath).trim().let { if (it.startsWith("/")) it else "/$it" }
        val encoded = cleanPath.split('/').joinToString("/") { seg ->
            if (seg.isEmpty()) "" else URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
        }
        return if (trailingSlash && !encoded.endsWith("/")) "$encoded/" else encoded
    }

    private fun openRawHttpSocket(host: String, port: Int, useTls: Boolean): Socket {
        val cleanHost = sanitizeControlChars(host).trim()
        val raw = Socket()
        raw.connect(InetSocketAddress(cleanHost, port), CONNECT_TIMEOUT_MS)
        raw.soTimeout = READ_TIMEOUT_MS
        if (!useTls) return raw
        return try {
            val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val ssl = sslFactory.createSocket(raw, cleanHost, port, true) as SSLSocket
            val params: SSLParameters = ssl.sslParameters
            params.endpointIdentificationAlgorithm = "HTTPS"
            ssl.sslParameters = params
            ssl.soTimeout = READ_TIMEOUT_MS
            ssl.startHandshake()
            val verifier = HttpsURLConnection.getDefaultHostnameVerifier()
            if (!verifier.verify(cleanHost, ssl.session)) {
                ssl.close()
                error("TLS hostname verification failed for $cleanHost")
            }
            ssl
        } catch (t: Throwable) {
            runCatching { raw.close() }
            throw t
        }
    }

    private fun formatHostHeader(host: String, port: Int, useTls: Boolean): String {
        val defaultPort = if (useTls) 443 else 80
        val clean = sanitizeControlChars(host).trim()
        val bracketed = if (clean.contains(':') && !clean.startsWith("[")) "[$clean]" else clean
        return if (port == defaultPort) bracketed else "$bracketed:$port"
    }

    private fun buildRequestHeaders(
        method: String,
        host: String,
        port: Int,
        useTls: Boolean,
        encodedPath: String,
        username: String,
        password: String,
        contentLength: Long?,
        extraHeaders: Map<String, String>
    ): ByteArray {
        val sb = StringBuilder()
        sb.append(method).append(' ').append(encodedPath).append(" HTTP/1.1\r\n")
        sb.append("Host: ").append(formatHostHeader(host, port, useTls)).append("\r\n")
        sb.append("User-Agent: PaneVault/1.0\r\n")
        sb.append("Connection: close\r\n")
        if (username.isNotBlank() || password.isNotEmpty()) {
            val rawCred = "${sanitizeControlChars(username)}:${sanitizeControlChars(password)}"
            val token = Base64.getEncoder().encodeToString(rawCred.toByteArray(Charsets.UTF_8))
            sb.append("Authorization: Basic ").append(token).append("\r\n")
        }
        if (contentLength != null) {
            sb.append("Content-Length: ").append(contentLength).append("\r\n")
        }
        extraHeaders.forEach { (k, v) ->
            sb.append(sanitizeControlChars(k)).append(": ").append(sanitizeControlChars(v)).append("\r\n")
        }
        sb.append("\r\n")
        return sb.toString().toByteArray(Charsets.ISO_8859_1)
    }

    private fun readAsciiLine(inp: InputStream): String? {
        val out = ByteArrayOutputStream(128)
        while (true) {
            val b = inp.read()
            if (b == -1) {
                return if (out.size() == 0) null else out.toString(Charsets.ISO_8859_1.name())
            }
            if (b == '\n'.code) break
            if (b != '\r'.code) {
                if (out.size() < MAX_HEADER_LINE_BYTES) out.write(b)
            }
        }
        return out.toString(Charsets.ISO_8859_1.name())
    }

    private fun readResponseHead(inp: InputStream): HttpResponseHead {
        val statusLine = readAsciiLine(inp) ?: error("Empty HTTP response from WebDAV server")
        val parts = statusLine.split(' ')
        val code = parts.getOrNull(1)?.toIntOrNull() ?: error("Malformed HTTP status: $statusLine")
        val headers = LinkedHashMap<String, String>()
        while (true) {
            val line = readAsciiLine(inp) ?: break
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) {
                val key = line.substring(0, colon).trim().lowercase(Locale.ROOT)
                val value = line.substring(colon + 1).trim()
                headers[key] = value
            }
        }
        return HttpResponseHead(code, statusLine, headers)
    }

    private fun copyResponseBody(head: HttpResponseHead, inp: InputStream, out: OutputStream) {
        val te = head.headers["transfer-encoding"].orEmpty().lowercase(Locale.ROOT)
        if (te.contains("chunked")) {
            copyChunkedBody(inp, out)
            return
        }
        val contentLength = head.headers["content-length"]?.toLongOrNull()
        val buf = ByteArray(16 * 1024)
        if (contentLength != null && contentLength >= 0L) {
            var remaining = contentLength
            while (remaining > 0L) {
                val toRead = minOf(buf.size.toLong(), remaining).toInt()
                val n = inp.read(buf, 0, toRead)
                if (n <= 0) break
                out.write(buf, 0, n)
                remaining -= n
            }
        } else {
            while (true) {
                val n = inp.read(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
            }
        }
        out.flush()
    }

    private fun copyChunkedBody(inp: InputStream, out: OutputStream) {
        val buf = ByteArray(16 * 1024)
        while (true) {
            val sizeLine = readAsciiLine(inp)?.substringBefore(';')?.trim() ?: break
            if (sizeLine.isEmpty()) continue
            val chunkSize = sizeLine.toIntOrNull(16) ?: error("Malformed HTTP chunk size: $sizeLine")
            if (chunkSize == 0) break
            var remaining = chunkSize
            while (remaining > 0) {
                val toRead = minOf(buf.size, remaining)
                val n = inp.read(buf, 0, toRead)
                if (n <= 0) break
                out.write(buf, 0, n)
                remaining -= n
            }
            readAsciiLine(inp) // consume trailing CRLF after chunk
        }
        out.flush()
    }

    private fun <T> executeWebDav(
        profile: RemoteProfile,
        password: String,
        method: String,
        remotePath: String,
        trailingSlash: Boolean,
        extraHeaders: Map<String, String> = emptyMap(),
        bodyLength: Long? = null,
        writeBody: ((OutputStream) -> Unit)? = null,
        handleResponse: (HttpResponseHead, InputStream) -> T
    ): T {
        val originalHost = profile.host.trim()
        val originalTls = profile.useTls
        var host = originalHost
        var port = profile.port
        var useTls = originalTls
        var encodedPath = encodeWebDavPath(remotePath, trailingSlash)
        var redirects = 0

        while (true) {
            var redirected = false
            var result: T? = null
            var hasResult = false
            val allowAuthHeader = host.equals(originalHost, ignoreCase = true) && (!originalTls || useTls)
            openRawHttpSocket(host, port, useTls).use { sock ->
                val out = BufferedOutputStream(sock.getOutputStream())
                val headerBytes = buildRequestHeaders(
                    method = method,
                    host = host,
                    port = port,
                    useTls = useTls,
                    encodedPath = encodedPath,
                    username = if (allowAuthHeader) profile.username else "",
                    password = if (allowAuthHeader) password else "",
                    contentLength = bodyLength,
                    extraHeaders = extraHeaders
                )
                out.write(headerBytes)
                writeBody?.invoke(out)
                out.flush()

                val inp = BufferedInputStream(sock.getInputStream())
                val head = readResponseHead(inp)
                val loc = head.headers["location"]
                if (head.statusCode in setOf(301, 302, 303, 307, 308) && !loc.isNullOrBlank() && redirects < MAX_REDIRECTS) {
                    val target = runCatching {
                        val base = URI(if (useTls) "https" else "http", null, host, port, encodedPath, null, null)
                        base.resolve(loc)
                    }.getOrNull()
                    if (target != null && !target.host.isNullOrBlank()) {
                        useTls = target.scheme.equals("https", ignoreCase = true)
                        host = target.host
                        port = if (target.port > 0) target.port else if (useTls) 443 else 80
                        encodedPath = target.rawPath.ifBlank { "/" }
                        if (!target.host.equals(originalHost, ignoreCase = true) || (originalTls && !useTls)) {
                            OperationLog.warn(
                                "Remote",
                                "WebDAV redirect changed origin/TLS; stripping credentials",
                                "to=${target.host} tls=$useTls"
                            )
                        }
                        redirects++
                        redirected = true
                        return@use
                    }
                }
                result = handleResponse(head, inp)
                hasResult = true
            }
            if (redirected) continue
            if (hasResult) {
                @Suppress("UNCHECKED_CAST")
                return result as T
            }
            error("WebDAV request terminated without a response")
        }
    }

    private fun webDavList(profile: RemoteProfile, password: String, remotePath: String): List<RemoteEntry> {
        val bodyBytes = """<?xml version="1.0" encoding="utf-8" ?><D:propfind xmlns:D="DAV:"><D:prop><D:displayname/><D:getcontentlength/><D:getlastmodified/><D:resourcetype/></D:prop></D:propfind>"""
            .toByteArray(Charsets.UTF_8)
        val xml = executeWebDav(
            profile = profile,
            password = password,
            method = "PROPFIND",
            remotePath = remotePath,
            trailingSlash = true,
            extraHeaders = mapOf(
                "Depth" to "1",
                "Content-Type" to "application/xml; charset=utf-8"
            ),
            bodyLength = bodyBytes.size.toLong(),
            writeBody = { it.write(bodyBytes) }
        ) { head, inp ->
            val buf = ByteArrayOutputStream()
            copyResponseBody(head, inp, buf)
            val text = buf.toString(Charsets.UTF_8.name())
            if (head.statusCode !in 200..299 && head.statusCode != 207) {
                error("WebDAV PROPFIND failed (${head.statusCode}) ${text.take(160)}")
            }
            text
        }
        return parsePropfindXml(xml, remotePath)
    }

    internal fun parsePropfindXml(xml: String, requestedPath: String): List<RemoteEntry> {
        val normReq = requestedPath.trim().trimEnd('/').ifEmpty { "/" }
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { isXIncludeAware = false }
        }
        val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
        val responses = doc.getElementsByTagNameNS("*", "response")
        val out = mutableListOf<RemoteEntry>()

        for (i in 0 until responses.length) {
            val el = responses.item(i) as? Element ?: continue
            val hrefRaw = firstChildText(el, "href") ?: continue
            val hrefPath = runCatching {
                val parsed = if (hrefRaw.startsWith("http")) URI(hrefRaw).rawPath else hrefRaw
                URLDecoder.decode(parsed, "UTF-8")
            }.getOrDefault(hrefRaw).trimEnd('/').ifEmpty { "/" }

            if (hrefPath.equals(normReq, ignoreCase = false)) continue

            val isDir = el.getElementsByTagNameNS("*", "collection").length > 0
            val displayName = firstChildText(el, "displayname")?.takeIf { it.isNotBlank() }
                ?: hrefPath.substringAfterLast('/').ifBlank { hrefPath }
            val size = firstChildText(el, "getcontentlength")?.toLongOrNull() ?: 0L
            out.add(
                RemoteEntry(
                    name = displayName,
                    remotePath = hrefPath,
                    isDirectory = isDir,
                    sizeBytes = if (isDir) 0L else size
                )
            )
        }
        return out.sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    private fun firstChildText(parent: Element, localName: String): String? {
        val list = parent.getElementsByTagNameNS("*", localName)
        return if (list.length > 0) list.item(0)?.textContent?.trim() else null
    }

    private fun webDavDownload(profile: RemoteProfile, password: String, remotePath: String, destFile: File) {
        executeWebDav(
            profile = profile,
            password = password,
            method = "GET",
            remotePath = remotePath,
            trailingSlash = false
        ) { head, inp ->
            if (head.statusCode !in 200..299) {
                error("WebDAV download failed (${head.statusCode})")
            }
            FileOutputStream(destFile).use { out ->
                copyResponseBody(head, inp, out)
            }
        }
    }

    private fun webDavUpload(profile: RemoteProfile, password: String, remotePath: String, sourceFile: File) {
        executeWebDav(
            profile = profile,
            password = password,
            method = "PUT",
            remotePath = remotePath,
            trailingSlash = false,
            extraHeaders = mapOf("Content-Type" to "application/octet-stream"),
            bodyLength = sourceFile.length(),
            writeBody = { out ->
                FileInputStream(sourceFile).use { inp -> inp.copyTo(out) }
            }
        ) { head, _ ->
            if (head.statusCode !in 200..299) {
                error("WebDAV upload failed (${head.statusCode})")
            }
        }
    }

    private fun webDavMkcol(profile: RemoteProfile, password: String, remotePath: String) {
        executeWebDav(
            profile = profile,
            password = password,
            method = "MKCOL",
            remotePath = remotePath,
            trailingSlash = true
        ) { head, _ ->
            if (head.statusCode !in 200..299) {
                error("WebDAV MKCOL failed (${head.statusCode})")
            }
        }
    }

    private fun webDavDelete(profile: RemoteProfile, password: String, remotePath: String) {
        executeWebDav(
            profile = profile,
            password = password,
            method = "DELETE",
            remotePath = remotePath,
            trailingSlash = false
        ) { head, _ ->
            if (head.statusCode !in 200..299) {
                error("WebDAV DELETE failed (${head.statusCode})")
            }
        }
    }

    // ─── Minimal Passive FTP Implementation ─────────────────────────────

    private class FtpSession(private val profile: RemoteProfile, private val password: String) : AutoCloseable {
        private val control = Socket()
        private lateinit var reader: BufferedReader
        private lateinit var writer: BufferedWriter

        fun connect() {
            control.connect(InetSocketAddress(sanitizeControlChars(profile.host).trim(), profile.port), CONNECT_TIMEOUT_MS)
            control.soTimeout = READ_TIMEOUT_MS
            reader = BufferedReader(InputStreamReader(control.getInputStream(), Charsets.UTF_8))
            writer = BufferedWriter(OutputStreamWriter(control.getOutputStream(), Charsets.UTF_8))
            val welcome = readReply()
            if (welcome.first >= 400) error("FTP rejected connection: ${welcome.second}")
            val user = sanitizeControlChars(profile.username).ifBlank { "anonymous" }
            val pass = if (user == "anonymous" && password.isEmpty()) "panevault@local" else sanitizeControlChars(password)
            val uReply = send("USER $user")
            if (uReply.first == 331) {
                val pReply = send("PASS $pass")
                if (pReply.first >= 400) error("FTP login failed: ${pReply.second}")
            } else if (uReply.first >= 400) {
                error("FTP USER failed: ${uReply.second}")
            }
            send("TYPE I")
        }

        fun send(cmd: String): Pair<Int, String> {
            val safeCmd = sanitizeControlChars(cmd)
            writer.write("$safeCmd\r\n")
            writer.flush()
            return readReply()
        }

        fun openPassiveSocket(): Socket {
            val reply = send("PASV")
            if (reply.first != 227) error("FTP PASV failed: ${reply.second}")
            val match = Regex("\\((\\d+),(\\d+),(\\d+),(\\d+),(\\d+),(\\d+)\\)").find(reply.second)
                ?: error("Could not parse FTP PASV response")
            val g = match.groupValues
            val octets = (1..4).map { g[it].toIntOrNull() ?: -1 }
            if (octets.any { it !in 0..255 }) error("Invalid FTP PASV IP address octets")
            val p1 = g[5].toIntOrNull() ?: -1
            val p2 = g[6].toIntOrNull() ?: -1
            if (p1 !in 0..255 || p2 !in 0..255) error("Invalid FTP PASV port bytes")
            val ip = octets.joinToString(".")
            val port = p1 * 256 + p2
            if (port !in 1..65535) error("Invalid FTP PASV port: $port")
            return Socket().apply {
                connect(InetSocketAddress(ip, port), CONNECT_TIMEOUT_MS)
                soTimeout = READ_TIMEOUT_MS
            }
        }

        fun readReply(): Pair<Int, String> {
            val first = reader.readLine() ?: error("FTP connection closed")
            val code = first.take(3).toIntOrNull() ?: 500
            if (first.length >= 4 && first[3] == '-') {
                val sb = StringBuilder(first)
                val endPrefix = "${first.take(3)} "
                while (true) {
                    val line = reader.readLine() ?: break
                    sb.append('\n').append(line)
                    if (line.startsWith(endPrefix)) break
                }
                return code to sb.toString()
            }
            return code to first
        }

        override fun close() {
            runCatching { send("QUIT") }
            runCatching { control.close() }
        }
    }

    private fun ftpList(profile: RemoteProfile, password: String, remotePath: String): List<RemoteEntry> {
        FtpSession(profile, password).use { ftp ->
            ftp.connect()
            val cwd = ftp.send("CWD ${sanitizeControlChars(remotePath)}")
            if (cwd.first >= 400) error("FTP CWD failed: ${cwd.second}")
            val lines = ftp.openPassiveSocket().use { sock ->
                val listReply = ftp.send("LIST")
                if (listReply.first >= 400) error("FTP LIST failed: ${listReply.second}")
                BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8)).readLines()
            }
            ftp.readReply() // 226 transfer complete
            return parseFtpListLines(lines, remotePath)
        }
    }

    internal fun parseFtpListLines(lines: List<String>, basePath: String): List<RemoteEntry> {
        val out = mutableListOf<RemoteEntry>()
        val unixRegex = Regex("^([d\\-l])[rwxstST\\-]{9}\\s+\\d+\\s+\\S+\\s+\\S+\\s+(\\d+)\\s+\\S+\\s+\\S+\\s+\\S+\\s+(.+)$")
        lines.forEach { raw ->
            val m = unixRegex.find(raw.trim()) ?: return@forEach
            val type = m.groupValues[1]
            val size = m.groupValues[2].toLongOrNull() ?: 0L
            val name = m.groupValues[3].trim()
            if (name == "." || name == ".." || name.isEmpty()) return@forEach
            val cleanName = if (type == "l") name.substringBefore(" -> ").trim() else name
            out.add(
                RemoteEntry(
                    name = cleanName,
                    remotePath = joinRemotePath(basePath, cleanName),
                    isDirectory = type == "d",
                    sizeBytes = if (type == "d") 0L else size
                )
            )
        }
        return out.sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    private fun ftpDownload(profile: RemoteProfile, password: String, remotePath: String, destFile: File) {
        FtpSession(profile, password).use { ftp ->
            ftp.connect()
            ftp.openPassiveSocket().use { sock ->
                val r = ftp.send("RETR ${sanitizeControlChars(remotePath)}")
                if (r.first >= 400) error("FTP RETR failed: ${r.second}")
                BufferedInputStream(sock.getInputStream()).use { inp ->
                    FileOutputStream(destFile).use { out -> inp.copyTo(out) }
                }
            }
            ftp.readReply()
        }
    }

    private fun ftpUpload(profile: RemoteProfile, password: String, remotePath: String, sourceFile: File) {
        FtpSession(profile, password).use { ftp ->
            ftp.connect()
            ftp.openPassiveSocket().use { sock ->
                val r = ftp.send("STOR ${sanitizeControlChars(remotePath)}")
                if (r.first >= 400) error("FTP STOR failed: ${r.second}")
                BufferedOutputStream(sock.getOutputStream()).use { out ->
                    FileInputStream(sourceFile).use { inp -> inp.copyTo(out) }
                    out.flush()
                }
            }
            ftp.readReply()
        }
    }

    private fun ftpMkdir(profile: RemoteProfile, password: String, remotePath: String) {
        FtpSession(profile, password).use { ftp ->
            ftp.connect()
            val r = ftp.send("MKD ${sanitizeControlChars(remotePath)}")
            if (r.first >= 400) error("FTP MKD failed: ${r.second}")
        }
    }

    private fun ftpDelete(profile: RemoteProfile, password: String, remotePath: String, isDir: Boolean) {
        FtpSession(profile, password).use { ftp ->
            ftp.connect()
            val safePath = sanitizeControlChars(remotePath)
            val r = ftp.send(if (isDir) "RMD $safePath" else "DELE $safePath")
            if (r.first >= 400) error("FTP delete failed: ${r.second}")
        }
    }
}
