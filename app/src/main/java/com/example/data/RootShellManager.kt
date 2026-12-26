package com.example.data

import com.example.data.ops.OperationLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class ShellResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String
) {
    val isSuccess: Boolean get() = exitCode == 0
}

/**
 * Real root shell detection and strictly escaped `su` execution manager.
 * Never fabricates root access: gracefully reports UNAVAILABLE when no `su` binary is present.
 */
class RootShellManager {

    private val candidatePaths = listOf(
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/su/bin/su",
        "/magisk/.core/bin/su",
        "/data/local/su",
        "/data/local/bin/su",
        "/data/local/xbin/su"
    )

    companion object {
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val ISO_DATE_REGEX = Regex("\\d{4}-\\d{2}-\\d{2}")
        private val TZ_REGEX = Regex("[+-]\\d{4}|UTC|GMT")
        private val isoDateFormat = object : ThreadLocal<SimpleDateFormat>() {
            override fun initialValue() = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        }
        private val shortDateFormat = object : ThreadLocal<SimpleDateFormat>() {
            override fun initialValue() = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        }
    }

    @Volatile
    private var cachedSuBinary: String? = null

    fun findSuBinary(): String? {
        cachedSuBinary?.let { if (File(it).exists()) return it }
        for (path in candidatePaths) {
            if (File(path).exists()) {
                cachedSuBinary = path
                return path
            }
        }
        return runCatching {
            val process = ProcessBuilder("which", "su").redirectErrorStream(true).start()
            val out = try {
                BufferedReader(InputStreamReader(process.inputStream)).use { it.readLine()?.trim() }
            } finally {
                if (!process.waitFor(2, TimeUnit.SECONDS)) {
                    process.destroyForcibly()
                }
            }
            if (!out.isNullOrBlank() && File(out).exists()) {
                cachedSuBinary = out
                out
            } else {
                null
            }
        }.getOrNull()
    }

    suspend fun checkAvailability(): RootStatus = withContext(Dispatchers.IO) {
        val su = findSuBinary()
        if (su == null) {
            RootStatus(
                availability = RootAvailability.UNAVAILABLE,
                suPath = null,
                message = "No su binary detected on this device. Standard & SAF browsing remain active."
            )
        } else {
            RootStatus(
                availability = RootAvailability.AVAILABLE,
                suPath = su,
                message = "Root binary found at $su. Toggle Root Mode to request elevated shell access."
            )
        }
    }

    suspend fun requestRootAccess(): RootStatus = withContext(Dispatchers.IO) {
        val su = findSuBinary() ?: return@withContext RootStatus(
            availability = RootAvailability.UNAVAILABLE,
            suPath = null,
            message = "Root binary not found. Cannot elevate privileges."
        )
        val result = execRoot("id", timeoutSeconds = 8)
        if (result.isSuccess && result.stdout.contains("uid=0")) {
            OperationLog.info("Root", "Root access granted", detail = "su=$su, id=${result.stdout.trim()}")
            RootStatus(
                availability = RootAvailability.GRANTED,
                suPath = su,
                identityOutput = result.stdout.trim(),
                message = "Root granted: ${result.stdout.trim()}"
            )
        } else {
            val err = result.stderr.ifBlank { result.stdout }.trim().ifBlank { "Permission denied by superuser manager" }
            OperationLog.warn("Root", "Root access denied", detail = err)
            RootStatus(
                availability = RootAvailability.DENIED,
                suPath = su,
                identityOutput = err,
                message = "Root denied: $err"
            )
        }
    }

    /**
     * Escapes any path or argument for safe POSIX single-quoted execution.
     */
    fun escapeArg(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    suspend fun execRoot(command: String, timeoutSeconds: Long = 15): ShellResult =
        withContext(Dispatchers.IO) {
            val su = findSuBinary()
                ?: return@withContext ShellResult(127, "", "su binary not found")
            runCatching {
                val process = ProcessBuilder(su, "-c", command).start()
                val stdoutBuilder = StringBuilder()
                val stderrBuilder = StringBuilder()

                val outReader = Thread {
                    BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                        var line: String?
                        while (reader.readLine().also { line = it } != null) {
                            stdoutBuilder.appendLine(line)
                        }
                    }
                }.apply { isDaemon = true }
                val errReader = Thread {
                    BufferedReader(InputStreamReader(process.errorStream)).use { reader ->
                        var line: String?
                        while (reader.readLine().also { line = it } != null) {
                            stderrBuilder.appendLine(line)
                        }
                    }
                }.apply { isDaemon = true }
                outReader.start()
                errReader.start()

                val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
                if (!finished) {
                    process.destroyForcibly()
                    OperationLog.warn("Root", "Root command timed out after ${timeoutSeconds}s", detail = command.take(120))
                    return@withContext ShellResult(124, stdoutBuilder.toString(), "Command timed out")
                }
                outReader.join(1000)
                errReader.join(1000)
                val code = process.exitValue()
                if (code != 0) {
                    OperationLog.debug("Root", "Root cmd exited $code", detail = "${command.take(100)}\n${stderrBuilder.toString().take(200)}")
                }
                ShellResult(code, stdoutBuilder.toString(), stderrBuilder.toString())
            }.getOrElse { e ->
                OperationLog.error("Root", "Root execution error", e, detail = command.take(120))
                ShellResult(1, "", e.message ?: "Root execution error")
            }
        }

    suspend fun listDirectory(path: String): Result<List<FileNode>> = withContext(Dispatchers.IO) {
        val safePath = escapeArg(path)
        val result = execRoot("ls -la --full-time $safePath 2>/dev/null || ls -la $safePath")
        if (!result.isSuccess) {
            return@withContext Result.failure(
                IllegalStateException(result.stderr.ifBlank { "Unable to list $path via root" })
            )
        }
        val nodes = parseLsOutput(path, result.stdout)
        Result.success(nodes)
    }

    private fun parseLsOutput(parentPath: String, output: String): List<FileNode> {
        val isoFormat = isoDateFormat.get()
        val shortFormat = shortDateFormat.get()
        val results = mutableListOf<FileNode>()

        for (rawLine in output.lineSequence()) {
            val line = rawLine.trimEnd()
            if (line.isBlank() || line.startsWith("total ")) continue
            // Match standard toybox/GNU ls -la output
            val tokens = line.split(WHITESPACE_REGEX)
            if (tokens.size < 7) continue
            val perms = tokens[0]
            if (perms.length < 10) continue
            val typeChar = perms[0]
            if (typeChar != '-' && typeChar != 'd' && typeChar != 'l') continue

            val owner = tokens.getOrElse(2) { "root" }
            val sizeIdx = tokens.indexOfFirstIndexed(startIndex = 3) { it.all { ch -> ch.isDigit() } }
            val sizeBytes = if (sizeIdx in tokens.indices) tokens[sizeIdx].toLongOrNull() ?: 0L else 0L

            // Extract date & filename heuristically
            var lastModified = 0L
            var rawName = tokens.last()
            if (sizeIdx >= 0 && sizeIdx + 3 < tokens.size) {
                val datePart = tokens[sizeIdx + 1]
                val timePart = tokens[sizeIdx + 2]
                if (ISO_DATE_REGEX.matches(datePart)) {
                    lastModified = runCatching {
                        isoFormat?.parse("$datePart ${timePart.take(5)}")?.time
                            ?: shortFormat?.parse(datePart)?.time ?: 0L
                    }.getOrDefault(0L)
                    // Full-time has date + time + tz before filename
                    val nameStartIdx = if (TZ_REGEX.matches(tokens.getOrElse(sizeIdx + 3) { "" })) {
                        sizeIdx + 4
                    } else {
                        sizeIdx + 3
                    }
                    if (nameStartIdx < tokens.size) {
                        rawName = tokens.subList(nameStartIdx, tokens.size).joinToString(" ")
                    }
                }
            }

            val isSymlink = typeChar == 'l'
            val cleanName = if (isSymlink && rawName.contains(" -> ")) {
                rawName.substringBefore(" -> ")
            } else {
                rawName
            }
            if (cleanName == "." || cleanName == ".." || cleanName.isBlank()) continue

            val normalizedParent = if (parentPath.endsWith("/")) parentPath else "$parentPath/"
            val fullPath = normalizedParent + cleanName
            val isDir = typeChar == 'd'
            val ext = if (isDir) "" else cleanName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            results.add(
                FileNode(
                    id = "root:$fullPath",
                    name = cleanName,
                    path = fullPath,
                    isDirectory = isDir,
                    sizeBytes = if (isDir) 0L else sizeBytes,
                    lastModifiedMillis = lastModified,
                    mimeType = if (isDir) "inode/directory" else FileClassifier.mimeTypeForExtension(ext),
                    extension = ext,
                    category = if (isDir) FileCategory.FOLDER else FileClassifier.classifyExtension(ext),
                    permissions = perms,
                    owner = owner,
                    isHidden = cleanName.startsWith("."),
                    isReadable = true,
                    isWritable = true,
                    isSymlink = isSymlink,
                    backend = BackendType.ROOT
                )
            )
        }
        return results
    }

    suspend fun copy(sourcePath: String, destDir: String, name: String): Result<Unit> {
        val target = joinPath(destDir, name)
        val res = execRoot("cp -rf ${escapeArg(sourcePath)} ${escapeArg(target)}")
        return if (res.isSuccess) Result.success(Unit)
        else Result.failure(IllegalStateException(res.stderr.ifBlank { "Root copy failed" }))
    }

    suspend fun move(sourcePath: String, destDir: String, name: String): Result<Unit> {
        val target = joinPath(destDir, name)
        val res = execRoot("mv -f ${escapeArg(sourcePath)} ${escapeArg(target)}")
        return if (res.isSuccess) Result.success(Unit)
        else Result.failure(IllegalStateException(res.stderr.ifBlank { "Root move failed" }))
    }

    suspend fun delete(path: String): Result<Unit> {
        val res = execRoot("rm -rf ${escapeArg(path)}")
        return if (res.isSuccess) Result.success(Unit)
        else Result.failure(IllegalStateException(res.stderr.ifBlank { "Root delete failed" }))
    }

    suspend fun mkdir(parentDir: String, name: String): Result<Unit> {
        val target = joinPath(parentDir, name)
        val res = execRoot("mkdir -p ${escapeArg(target)}")
        return if (res.isSuccess) Result.success(Unit)
        else Result.failure(IllegalStateException(res.stderr.ifBlank { "Root mkdir failed" }))
    }

    suspend fun createFile(parentDir: String, name: String): Result<Unit> {
        val target = joinPath(parentDir, name)
        val res = execRoot("touch ${escapeArg(target)}")
        return if (res.isSuccess) Result.success(Unit)
        else Result.failure(IllegalStateException(res.stderr.ifBlank { "Root touch failed" }))
    }

    suspend fun rename(path: String, newName: String): Result<Unit> {
        val parent = File(path).parent ?: "/"
        val target = joinPath(parent, newName)
        val res = execRoot("mv ${escapeArg(path)} ${escapeArg(target)}")
        return if (res.isSuccess) Result.success(Unit)
        else Result.failure(IllegalStateException(res.stderr.ifBlank { "Root rename failed" }))
    }

    suspend fun chmod(path: String, octalMode: String): Result<Unit> {
        val clean = octalMode.filter { it in '0'..'7' }.take(4)
        if (clean.length < 3) return Result.failure(IllegalArgumentException("Enter valid octal mode (e.g. 644 or 755)"))
        val res = execRoot("chmod $clean ${escapeArg(path)}")
        return if (res.isSuccess) Result.success(Unit)
        else Result.failure(IllegalStateException(res.stderr.ifBlank { "chmod failed" }))
    }

    suspend fun readText(path: String): Result<String> {
        val res = execRoot("cat ${escapeArg(path)}")
        return if (res.isSuccess) Result.success(res.stdout)
        else Result.failure(IllegalStateException(res.stderr.ifBlank { "Failed to read file via root" }))
    }

    suspend fun writeText(path: String, content: String): Result<Unit> {
        // Safely write via printf escaping so arbitrary file content cannot break out of shell quoting
        val res = execRoot("printf '%s' ${escapeArg(content)} > ${escapeArg(path)}")
        return if (res.isSuccess) Result.success(Unit)
        else Result.failure(IllegalStateException(res.stderr.ifBlank { "Failed to write file via root" }))
    }

    private fun joinPath(parent: String, name: String): String {
        return if (parent.endsWith("/")) parent + name else "$parent/$name"
    }

    private inline fun <T> List<T>.indexOfFirstIndexed(startIndex: Int, predicate: (T) -> Boolean): Int {
        for (i in startIndex until size) {
            if (predicate(this[i])) return i
        }
        return -1
    }
}
