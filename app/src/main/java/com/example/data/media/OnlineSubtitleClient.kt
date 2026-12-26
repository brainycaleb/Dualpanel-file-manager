package com.example.data.media

import com.example.data.ops.OperationLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.abs

data class ParsedMediaQuery(
    val title: String,
    val year: Int? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val fileHash: String? = null
)

data class SubtitleSearchResult(
    val id: String,
    val title: String,
    val fileName: String,
    val language: String,
    val format: String,
    val source: SubtitleSource,
    val matchScore: Int,
    val localFile: File? = null,
    val remoteDownloadUrl: String? = null,
    val fileId: Long? = null,
    val releaseInfo: String = "",
    val isHashMatch: Boolean = false
)

enum class SubtitleSource(val label: String) {
    LOCAL_AUTO_MATCH("Local match"),
    OPENSUBTITLES_API("OpenSubtitles"),
    DIRECT_URL("Direct URL")
}

object OnlineSubtitleClient {

    private const val OPENSUBTITLES_BASE = "https://api.opensubtitles.com/api/v1"
    private const val USER_AGENT = "PaneVaultSubtitleFinder v9.0"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000

    private val SUPPORTED_EXTENSIONS = setOf("srt", "vtt", "ass", "ssa", "sub")

    private val SERIES_REGEX = Regex("""(?i)\bS(\d{1,2})[ ._-]?E(\d{1,2})\b|\b(\d{1,2})x(\d{1,2})\b""")
    private val YEAR_REGEX = Regex("""\b(19\d{2}|20\d{2})\b""")
    private val NOISE_TAGS_REGEX = Regex(
        """(?i)\b(2160p|1080p|720p|480p|4k|hdr10\+?|hdr|dv|dolby[ ._-]?vision|bluray|bdrip|brrip|web[ ._-]?dl|webrip|hdtv|dvdrip|x264|x265|hevc|av1|h\.?264|h\.?265|aac|ac3|eac3|dts|atmos|truehd|10bit|8bit|remux|repack|proper|extended|unrated|internal)\b"""
    )

    private val SRT_RANGE_REGEX = Regex(
        """(\d{2}):(\d{2}):(\d{2}),(\d{3})\s*-->\s*(\d{2}):(\d{2}):(\d{2}),(\d{3})(.*)"""
    )
    private val VTT_RANGE_REGEX = Regex(
        """(?:(\d{2}):)?(\d{2}):(\d{2})\.(\d{3})\s*-->\s*(?:(\d{2}):)?(\d{2}):(\d{2})\.(\d{3})(.*)"""
    )

    fun parseMediaQuery(fileName: String, videoFile: File? = null): ParsedMediaQuery {
        val base = fileName.substringBeforeLast('.')
        var season: Int? = null
        var episode: Int? = null
        var year: Int? = null

        val seriesMatch = SERIES_REGEX.find(base)
        if (seriesMatch != null) {
            season = (seriesMatch.groupValues[1].ifBlank { seriesMatch.groupValues[3] }).toIntOrNull()
            episode = (seriesMatch.groupValues[2].ifBlank { seriesMatch.groupValues[4] }).toIntOrNull()
        }

        val cutBeforeSeries = if (seriesMatch != null) base.substring(0, seriesMatch.range.first) else base
        val yearMatch = YEAR_REGEX.find(cutBeforeSeries)
        if (yearMatch != null) {
            year = yearMatch.groupValues[1].toIntOrNull()
        }

        val cutBeforeNoise = if (yearMatch != null) {
            cutBeforeSeries.substring(0, yearMatch.range.first)
        } else {
            cutBeforeSeries
        }

        val cleaned = cutBeforeNoise
            .replace(NOISE_TAGS_REGEX, " ")
            .replace(Regex("""\[[^\]]*]|\([^)]*\)"""), " ")
            .replace(Regex("""[._-]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        val title = cleaned.ifBlank {
            base.replace(Regex("""[._-]+"""), " ").trim()
        }

        val hash = videoFile?.takeIf { it.isFile && it.length() >= 131_072L }
            ?.let { runCatching { computeOpenSubtitlesHash(it) }.getOrNull() }

        return ParsedMediaQuery(
            title = title,
            year = year,
            season = season,
            episode = episode,
            fileHash = hash
        )
    }

    /**
     * Computes the OpenSubtitles 64-bit movie hash (size + first 64KB + last 64KB).
     */
    fun computeOpenSubtitlesHash(file: File): String {
        val size = file.length()
        if (size < 65_536L) return ""
        val chunkSize = 65_536
        var hash = size

        FileInputStream(file).use { fis ->
            val head = ByteArray(chunkSize)
            val headRead = fis.read(head)
            if (headRead > 0) {
                val buf = ByteBuffer.wrap(head, 0, headRead - (headRead % 8)).order(ByteOrder.LITTLE_ENDIAN)
                while (buf.remaining() >= 8) {
                    hash += buf.long
                }
            }
        }

        java.io.RandomAccessFile(file, "r").use { raf ->
            raf.seek((size - chunkSize).coerceAtLeast(0L))
            val tail = ByteArray(chunkSize)
            val tailRead = raf.read(tail)
            if (tailRead > 0) {
                val buf = ByteBuffer.wrap(tail, 0, tailRead - (tailRead % 8)).order(ByteOrder.LITTLE_ENDIAN)
                while (buf.remaining() >= 8) {
                    hash += buf.long
                }
            }
        }

        return String.format(Locale.US, "%016x", hash)
    }

    /**
     * Scans sibling folder, `Subtitles/`, and common sibling folders to auto-match local subtitles.
     */
    suspend fun findBestLocalMatches(videoFile: File): List<SubtitleSearchResult> = withContext(Dispatchers.IO) {
        val parent = videoFile.parentFile ?: return@withContext emptyList()
        val parsed = parseMediaQuery(videoFile.name, null)
        val videoStem = videoFile.nameWithoutExtension.lowercase(Locale.ROOT)
        val queryTokens = tokenize(parsed.title)

        val searchDirs = buildList {
            add(parent)
            add(File(parent, "Subtitles"))
            add(File(parent, "Subs"))
            add(File(parent, "subs"))
            parent.parentFile?.let { grand ->
                add(File(grand, "Subtitles"))
            }
            val downloads = android.os.Environment.getExternalStoragePublicDirectory(
                android.os.Environment.DIRECTORY_DOWNLOADS
            )
            if (downloads != null && downloads != parent) add(downloads)
        }.filter { it.isDirectory && it.canRead() }.distinctBy { it.absolutePath }

        val candidates = mutableListOf<SubtitleSearchResult>()
        val seenPaths = mutableSetOf<String>()

        for (dir in searchDirs) {
            val files = dir.listFiles() ?: continue
            for (file in files) {
                if (!file.isFile) continue
                val ext = file.extension.lowercase(Locale.ROOT)
                if (ext !in SUPPORTED_EXTENSIONS) continue
                if (!seenPaths.add(file.absolutePath)) continue

                val subStem = file.nameWithoutExtension.lowercase(Locale.ROOT)
                val subParsed = parseMediaQuery(file.name, null)
                val score = computeMatchScore(
                    videoStem = videoStem,
                    videoQuery = parsed,
                    videoTokens = queryTokens,
                    subStem = subStem,
                    subQuery = subParsed,
                    sameFolder = dir.absolutePath == parent.absolutePath
                )
                if (score >= 25) {
                    candidates += SubtitleSearchResult(
                        id = "local_${file.absolutePath.hashCode()}",
                        title = file.nameWithoutExtension,
                        fileName = file.name,
                        language = inferLanguageCode(file.name),
                        format = ext.uppercase(Locale.ROOT),
                        source = SubtitleSource.LOCAL_AUTO_MATCH,
                        matchScore = score.coerceIn(0, 100),
                        localFile = file,
                        releaseInfo = dir.name
                    )
                }
            }
        }

        val sorted = candidates.sortedByDescending { it.matchScore }.take(20)
        OperationLog.info("SUBTITLES", "Local auto-match complete for ${videoFile.name}", "matches=${sorted.size}")
        sorted
    }

    /**
     * Queries OpenSubtitles REST API v1 using an optional user-provided API key (held strictly in memory).
     */
    suspend fun searchOpenSubtitles(
        query: String,
        language: String,
        apiKey: String,
        videoFile: File? = null
    ): Result<List<SubtitleSearchResult>> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(
                IllegalArgumentException("Enter your OpenSubtitles API key to search online, or use Local Auto-Match.")
            )
        }
        val parsed = parseMediaQuery(query, videoFile)
        val langParam = language.trim().lowercase(Locale.ROOT).ifBlank { "en" }
        val queryParts = mutableListOf<String>()
        if (!parsed.fileHash.isNullOrBlank()) {
            queryParts += "moviehash=${URLEncoder.encode(parsed.fileHash, "UTF-8")}"
        }
        if (parsed.title.isNotBlank()) {
            queryParts += "query=${URLEncoder.encode(parsed.title, "UTF-8")}"
        }
        if (parsed.year != null) {
            queryParts += "year=${parsed.year}"
        }
        if (parsed.season != null) {
            queryParts += "season_number=${parsed.season}"
        }
        if (parsed.episode != null) {
            queryParts += "episode_number=${parsed.episode}"
        }
        queryParts += "languages=${URLEncoder.encode(langParam, "UTF-8")}"
        queryParts += "order_by=download_count"

        val urlStr = "$OPENSUBTITLES_BASE/subtitles?${queryParts.joinToString("&")}"
        runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Api-Key", cleanKey)
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            try {
                val code = conn.responseCode
                val body = if (code in 200..299) {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } else {
                    val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    throw IllegalStateException("OpenSubtitles HTTP $code${if (err.isNotBlank()) ": ${err.take(120)}" else ""}")
                }
                parseOpenSubtitlesResponse(body, parsed)
            } finally {
                conn.disconnect()
            }
        }.onSuccess { results ->
            OperationLog.info("SUBTITLES", "OpenSubtitles search finished: \"${parsed.title}\"", "lang=$langParam results=${results.size}")
        }.onFailure { err ->
            OperationLog.error("SUBTITLES", "OpenSubtitles search failed: \"${parsed.title}\"", throwable = err, detail = err.message)
        }
    }

    suspend fun requestOpenSubtitlesDownloadUrl(
        fileId: Long,
        apiKey: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("API key required to download subtitle."))
        }
        runCatching {
            val conn = (URL("$OPENSUBTITLES_BASE/download").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Api-Key", cleanKey)
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
            }
            try {
                val payload = JSONObject().put("file_id", fileId).toString()
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val body = if (code in 200..299) {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } else {
                    val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    throw IllegalStateException("Download request failed (HTTP $code): ${err.take(120)}")
                }
                val json = JSONObject(body)
                json.optString("link").takeIf { it.startsWith("https://") || it.startsWith("http://") }
                    ?: throw IllegalStateException("No download URL returned by OpenSubtitles.")
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun downloadSubtitleToFile(
        downloadUrl: String,
        destFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL(downloadUrl)
            if (url.protocol !in setOf("https", "http")) {
                throw IllegalArgumentException("Only HTTP/HTTPS subtitle URLs are supported.")
            }
            destFile.parentFile?.mkdirs()
            val tempFile = File(destFile.parentFile ?: destFile.absoluteFile.parentFile, ".${destFile.name}.download.tmp")
            if (tempFile.exists()) tempFile.delete()
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("Subtitle download failed (HTTP $code).")
                }
                BufferedInputStream(conn.inputStream).use { input ->
                    tempFile.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        var total = 0L
                        val maxBytes = 8L * 1024L * 1024L
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            total += read
                            if (total > maxBytes) {
                                throw IllegalStateException("Subtitle file exceeds 8 MB limit.")
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                }
                if (destFile.exists() && !tempFile.renameTo(destFile)) {
                    destFile.delete()
                }
                if (!destFile.exists() && !tempFile.renameTo(destFile)) {
                    tempFile.copyTo(destFile, overwrite = true)
                    tempFile.delete()
                }
                destFile
            } catch (e: Exception) {
                runCatching { tempFile.delete() }
                throw e
            } finally {
                conn.disconnect()
            }
        }.onSuccess { file ->
            OperationLog.action("SUBTITLES", "Subtitle downloaded: ${file.name}", "size=${file.length()}B")
        }.onFailure { err ->
            OperationLog.error("SUBTITLES", "Subtitle download failed: ${destFile.name}", throwable = err, detail = err.message)
        }
    }

    /**
     * Shifts every cue timestamp in an SRT or WebVTT file by [offsetMs] (clamped >= 0) and writes to [dstFile].
     */
    suspend fun shiftSubtitleFile(
        srcFile: File,
        dstFile: File,
        offsetMs: Long
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val content = srcFile.readText(Charsets.UTF_8)
            val ext = srcFile.extension.lowercase(Locale.ROOT)
            val isVtt = ext == "vtt" || content.trimStart().startsWith("WEBVTT")

            val shifted = if (offsetMs == 0L) {
                content
            } else {
                content.lineSequence().joinToString("\n") { line ->
                    val srtMatch = SRT_RANGE_REGEX.matchEntire(line.trim())
                    if (srtMatch != null) {
                        val startMs = toMillis(
                            srtMatch.groupValues[1].toLong(),
                            srtMatch.groupValues[2].toLong(),
                            srtMatch.groupValues[3].toLong(),
                            srtMatch.groupValues[4].toLong()
                        )
                        val endMs = toMillis(
                            srtMatch.groupValues[5].toLong(),
                            srtMatch.groupValues[6].toLong(),
                            srtMatch.groupValues[7].toLong(),
                            srtMatch.groupValues[8].toLong()
                        )
                        val rest = srtMatch.groupValues[9]
                        val newStart = (startMs + offsetMs).coerceAtLeast(0L)
                        val newEnd = (endMs + offsetMs).coerceAtLeast(newStart + 100L)
                        "${formatSrtTime(newStart)} --> ${formatSrtTime(newEnd)}$rest"
                    } else if (isVtt) {
                        val vttMatch = VTT_RANGE_REGEX.matchEntire(line.trim())
                        if (vttMatch != null) {
                            val startMs = toMillis(
                                vttMatch.groupValues[1].ifBlank { "0" }.toLong(),
                                vttMatch.groupValues[2].toLong(),
                                vttMatch.groupValues[3].toLong(),
                                vttMatch.groupValues[4].toLong()
                            )
                            val endMs = toMillis(
                                vttMatch.groupValues[5].ifBlank { "0" }.toLong(),
                                vttMatch.groupValues[6].toLong(),
                                vttMatch.groupValues[7].toLong(),
                                vttMatch.groupValues[8].toLong()
                            )
                            val rest = vttMatch.groupValues[9]
                            val newStart = (startMs + offsetMs).coerceAtLeast(0L)
                            val newEnd = (endMs + offsetMs).coerceAtLeast(newStart + 100L)
                            "${formatVttTime(newStart)} --> ${formatVttTime(newEnd)}$rest"
                        } else {
                            line
                        }
                    } else {
                        line
                    }
                }
            }

            dstFile.parentFile?.mkdirs()
            dstFile.writeText(shifted, Charsets.UTF_8)
            dstFile
        }.onSuccess {
            OperationLog.action("SUBTITLES", "Shifted subtitle timing: ${srcFile.name}", "offset=${offsetMs}ms")
        }.onFailure { err ->
            OperationLog.error("SUBTITLES", "Failed to shift subtitle: ${srcFile.name}", throwable = err, detail = err.message)
        }
    }

    private fun parseOpenSubtitlesResponse(
        body: String,
        query: ParsedMediaQuery
    ): List<SubtitleSearchResult> {
        val root = JSONObject(body)
        val data = root.optJSONArray("data") ?: return emptyList()
        val queryTokens = tokenize(query.title)
        val results = mutableListOf<SubtitleSearchResult>()

        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val attrs = item.optJSONObject("attributes") ?: continue
            val files = attrs.optJSONArray("files") ?: continue
            val firstFile = files.optJSONObject(0) ?: continue
            val fileId = firstFile.optLong("file_id", -1L).takeIf { it > 0L } ?: continue
            val fileName = firstFile.optString("file_name").ifBlank { "subtitle_$fileId.srt" }
            val release = attrs.optString("release")
            val language = attrs.optString("language", "en")
            val isHashMatch = attrs.optBoolean("moviehash_match", false)
            val downloads = attrs.optInt("download_count", 0)
            val feature = attrs.optJSONObject("feature_details")
            val title = feature?.optString("title").orEmpty().ifBlank { release.ifBlank { fileName } }

            val candidateTokens = tokenize("$title $release $fileName")
            val overlap = if (queryTokens.isEmpty()) 0 else queryTokens.count { it in candidateTokens }
            val tokenScore = if (queryTokens.isEmpty()) 50 else (overlap * 55 / queryTokens.size)
            val score = (if (isHashMatch) 98 else (35 + tokenScore + (if (downloads > 500) 8 else 0))).coerceIn(0, 100)

            results += SubtitleSearchResult(
                id = "os_$fileId",
                title = title,
                fileName = fileName,
                language = language.uppercase(Locale.ROOT),
                format = fileName.substringAfterLast('.', "srt").uppercase(Locale.ROOT),
                source = SubtitleSource.OPENSUBTITLES_API,
                matchScore = score,
                fileId = fileId,
                releaseInfo = buildString {
                    if (isHashMatch) append("Hash match · ")
                    if (release.isNotBlank()) append(release.take(42))
                    if (downloads > 0) {
                        if (isNotEmpty()) append(" · ")
                        append("$downloads dl")
                    }
                },
                isHashMatch = isHashMatch
            )
        }
        return results.sortedWith(
            compareByDescending<SubtitleSearchResult> { it.isHashMatch }
                .thenByDescending { it.matchScore }
        )
    }

    private fun computeMatchScore(
        videoStem: String,
        videoQuery: ParsedMediaQuery,
        videoTokens: Set<String>,
        subStem: String,
        subQuery: ParsedMediaQuery,
        sameFolder: Boolean
    ): Int {
        if (subStem == videoStem || subStem.startsWith("$videoStem.")) return 100
        if (subStem.startsWith(videoStem)) return 94

        var score = if (sameFolder) 20 else 5
        val subTokens = tokenize(subQuery.title)
        if (videoTokens.isNotEmpty() && subTokens.isNotEmpty()) {
            val overlap = videoTokens.count { it in subTokens }
            val ratio = overlap.toFloat() / videoTokens.size.toFloat()
            score += (ratio * 55f).toInt()
        }
        if (videoQuery.season != null && videoQuery.episode != null) {
            if (videoQuery.season == subQuery.season && videoQuery.episode == subQuery.episode) {
                score += 25
            } else if (subQuery.season != null && subQuery.episode != null) {
                score -= 20
            }
        }
        if (videoQuery.year != null && videoQuery.year == subQuery.year) {
            score += 10
        }
        if (abs(videoStem.length - subStem.length) <= 6 && score >= 45) {
            score += 5
        }
        return score.coerceIn(0, 100)
    }

    private fun tokenize(text: String): Set<String> =
        text.lowercase(Locale.ROOT)
            .split(Regex("""[^a-z0-9]+"""))
            .filter { it.length >= 2 }
            .toSet()

    private fun inferLanguageCode(fileName: String): String {
        val parts = fileName.substringBeforeLast('.').split('.', '_', '-')
        val last = parts.lastOrNull()?.lowercase(Locale.ROOT).orEmpty()
        val known = mapOf(
            "en" to "EN", "eng" to "EN", "english" to "EN",
            "es" to "ES", "spa" to "ES", "spanish" to "ES",
            "fr" to "FR", "fra" to "FR", "fre" to "FR", "french" to "FR",
            "de" to "DE", "deu" to "DE", "ger" to "DE", "german" to "DE",
            "it" to "IT", "ita" to "IT", "italian" to "IT",
            "pt" to "PT", "por" to "PT", "portuguese" to "PT",
            "ja" to "JA", "jpn" to "JA", "japanese" to "JA",
            "ko" to "KO", "kor" to "KO", "korean" to "KO",
            "zh" to "ZH", "chi" to "ZH", "zho" to "ZH", "chinese" to "ZH",
            "ar" to "AR", "ara" to "AR", "arabic" to "AR",
            "hi" to "HI", "hin" to "HI", "hindi" to "HI",
            "ru" to "RU", "rus" to "RU", "russian" to "RU"
        )
        return known[last] ?: "SUB"
    }

    private fun toMillis(h: Long, m: Long, s: Long, ms: Long): Long =
        (((h * 60L) + m) * 60L + s) * 1000L + ms

    private fun formatSrtTime(totalMs: Long): String {
        val h = totalMs / 3_600_000L
        val m = (totalMs % 3_600_000L) / 60_000L
        val s = (totalMs % 60_000L) / 1000L
        val ms = totalMs % 1000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", h, m, s, ms)
    }

    private fun formatVttTime(totalMs: Long): String {
        val h = totalMs / 3_600_000L
        val m = (totalMs % 3_600_000L) / 60_000L
        val s = (totalMs % 60_000L) / 1000L
        val ms = totalMs % 1000L
        return String.format(Locale.US, "%02d:%02d:%02d.%03d", h, m, s, ms)
    }
}
