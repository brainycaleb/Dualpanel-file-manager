package com.example.data

import android.webkit.MimeTypeMap
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

object FileClassifier {

    private val imageExts = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif", "svg")
    private val videoExts = setOf("mp4", "mkv", "webm", "avi", "mov", "3gp", "m4v", "ts")
    private val audioExts = setOf("mp3", "wav", "m4a", "aac", "ogg", "flac", "opus", "wma")
    private val archiveExts = setOf(
        "zip", "zipx", "jar", "war", "ear", "tar", "tgz", "tbz", "tbz2", "txz", "tlz", "taz",
        "gz", "gzip", "bz2", "bzip2", "xz", "lzma", "7z", "rar", "cbr", "cbz",
        "ar", "deb", "cpio", "br", "z", "lz4", "sz", "snappy", "epub", "pvaddon", "pvtheme", "z01",
        "iso", "img", "apk", "apkm", "xapk", "apks", "aab", "pit"
    )
    private val pureArchiveExts = archiveExts - setOf("apk", "apkm", "xapk", "apks", "aab")
    private val apkBundleExts = setOf("apk", "apkm", "xapk", "apks", "aab")
    private val textCodeExts = setOf(
        "txt", "md", "markdown", "json", "xml", "kt", "kts", "java", "py", "js", "mjs", "jsx",
        "ts", "tsx", "html", "htm", "css", "scss", "sh", "bash", "zsh", "log", "csv", "tsv",
        "ini", "conf", "cfg", "properties", "prop", "yaml", "yml", "toml", "gradle", "sql",
        "c", "cpp", "cc", "cxx", "h", "hpp", "rs", "go", "rb", "php", "env", "gitignore",
        "lrc", "smali", "asm", "s"
    )
    private val directEbookExts = setOf("epub", "fb2", "mobi", "azw", "azw3", "cbz")
    private val ebookExts = setOf("epub", "pdf", "fb2", "mobi", "azw", "azw3", "cbz", "txt", "md", "markdown", "html", "htm")

    fun isDirectEbookExtension(ext: String): Boolean =
        ext.lowercase(Locale.ROOT) in directEbookExts

    fun isEbookExtension(ext: String): Boolean =
        ext.lowercase(Locale.ROOT) in ebookExts

    fun isEbookFileName(fileName: String): Boolean =
        isEbookExtension(fileName.substringAfterLast('.', ""))

    fun isArchiveExtension(ext: String): Boolean {
        val lower = ext.lowercase(Locale.ROOT)
        return lower in archiveExts ||
            (lower.length == 3 && lower.all { it.isDigit() }) ||
            (lower.startsWith("z") && lower.length >= 3 && lower.drop(1).all { it.isDigit() }) ||
            (lower.startsWith("r") && lower.length == 3 && lower.drop(1).all { it.isDigit() })
    }

    fun isArchiveFileName(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "")
        return isArchiveExtension(ext)
    }

    fun isPureArchiveFileName(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext !in apkBundleExts && isArchiveExtension(ext)
    }

    fun classifyExtension(ext: String): FileCategory {
        val lower = ext.lowercase(Locale.ROOT)
        return when {
            lower in imageExts -> FileCategory.IMAGE
            lower in videoExts -> FileCategory.VIDEO
            lower in audioExts -> FileCategory.AUDIO
            lower == "pdf" -> FileCategory.PDF
            lower in textCodeExts -> FileCategory.TEXT_CODE
            lower in pureArchiveExts ||
                (lower.length == 3 && lower.all { it.isDigit() }) ||
                (lower.startsWith("z") && lower.length >= 3 && lower.drop(1).all { it.isDigit() }) ||
                (lower.startsWith("r") && lower.length == 3 && lower.drop(1).all { it.isDigit() }) -> FileCategory.ARCHIVE
            lower in apkBundleExts -> FileCategory.APK
            else -> FileCategory.BINARY
        }
    }

    fun mimeTypeForExtension(ext: String): String {
        val lower = ext.lowercase(Locale.ROOT)
        if (lower.isBlank()) return "application/octet-stream"
        val mapMime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(lower)
        if (!mapMime.isNullOrBlank()) return mapMime
        return when (lower) {
            "md", "markdown" -> "text/markdown"
            "kt", "kts", "java", "py", "sh", "conf", "prop", "yaml", "yml", "toml", "lrc" -> "text/plain"
            "json" -> "application/json"
            "mkv" -> "video/x-matroska"
            "flac" -> "audio/flac"
            "opus" -> "audio/opus"
            "wav" -> "audio/wav"
            "7z" -> "application/x-7z-compressed"
            "tar" -> "application/x-tar"
            "gz", "gzip", "tgz" -> "application/gzip"
            "bz2", "bzip2", "tbz", "tbz2" -> "application/x-bzip2"
            "xz", "txz" -> "application/x-xz"
            "lzma", "tlz" -> "application/x-lzma"
            "rar", "cbr" -> "application/vnd.rar"
            "cbz" -> "application/vnd.comicbook+zip"
            "epub" -> "application/epub+zip"
            "fb2" -> "application/x-fictionbook+xml"
            "mobi", "azw", "azw3" -> "application/x-mobipocket-ebook"
            "cpio" -> "application/x-cpio"
            "ar", "deb" -> "application/x-archive"
            "br" -> "application/x-brotli"
            "lz4" -> "application/x-lz4"
            "iso" -> "application/x-iso9660-image"
            "img" -> "application/x-raw-disk-image"
            "apk" -> "application/vnd.android.package-archive"
            "apkm", "xapk", "apks" -> "application/zip"
            else -> "application/octet-stream"
        }
    }

    fun stripArchiveExtension(fileName: String): String {
        val lower = fileName.lowercase(Locale.ROOT)
        val compound = listOf(".tar.gz", ".tar.bz2", ".tar.xz", ".tar.lzma", ".tar.z", ".tar.lz4", ".tar.sz")
        for (ext in compound) {
            if (lower.endsWith(ext) && fileName.length > ext.length) {
                return fileName.dropLast(ext.length)
            }
        }
        return fileName.substringBeforeLast('.').ifBlank { fileName }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 0) return "—"
        if (bytes < 1024) return "$bytes B"
        val exp = (ln(bytes.toDouble()) / ln(1024.0)).toInt().coerceAtMost(4)
        val unit = "KMGT"[exp - 1]
        val value = bytes / 1024.0.pow(exp.toDouble())
        return if (value >= 100) {
            String.format(Locale.US, "%.0f %sB", value, unit)
        } else {
            String.format(Locale.US, "%.1f %sB", value, unit)
        }
    }

    private val shortDateFormatter = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("MMM d, HH:mm", Locale.US)
    }
    private val fullDateFormatter = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    }

    fun formatDate(millis: Long): String {
        if (millis <= 0L) return "—"
        return shortDateFormatter.get()?.format(Date(millis)) ?: "—"
    }

    fun formatDateFull(millis: Long): String {
        if (millis <= 0L) return "Unknown"
        return fullDateFormatter.get()?.format(Date(millis)) ?: "Unknown"
    }

    fun formatDuration(millis: Long): String {
        if (millis <= 0L) return "0:00"
        val totalSeconds = millis / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun formatElapsedCompact(millis: Long): String {
        val safe = millis.coerceAtLeast(0L)
        return when {
            safe < 10_000L -> String.format(Locale.US, "%.1fs", safe / 1000.0)
            else -> formatDuration(safe)
        }
    }

    fun formatEta(etaMillis: Long?, isExact: Boolean = false): String {
        if (etaMillis == null) return "Calculating…"
        if (etaMillis < 1_000L) return if (isExact) "<1s left" else "Almost done…"
        val prefix = if (isExact) "" else "~"
        val totalSeconds = (etaMillis + 500L) / 1000L
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return when {
            hours > 0 -> "${prefix}${hours}h ${minutes}m left"
            minutes > 0 -> "${prefix}${minutes}m ${seconds.toString().padStart(2, '0')}s left"
            else -> "${prefix}${seconds}s left"
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "—"
        return "${formatBytes(bytesPerSec)}/s"
    }

    private val popularStandardExts = imageExts + videoExts + audioExts +
        pureArchiveExts + apkBundleExts +
        setOf(
            "pdf", "txt", "md", "markdown", "json", "xml", "html", "htm",
            "csv", "log", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "rtf"
        )

    /**
     * Returns true when a file has no extension (including single-dot hidden configs like .bashrc)
     * or uses an uncommon/unpopular extension outside standard media, archive, office, and plain text types.
     */
    fun isExtensionlessOrUnpopularExtension(
        fileName: String,
        extension: String = fileName.substringAfterLast('.', "")
    ): Boolean {
        val cleanName = fileName.trim()
        if (cleanName.isBlank()) return false
        val isSingleDotHidden = cleanName.startsWith('.') && cleanName.indexOf('.', 1) == -1
        if (isSingleDotHidden) return true
        val ext = extension.trim().lowercase(Locale.ROOT)
        if (ext.isBlank()) return true
        return ext !in popularStandardExts
    }
}
