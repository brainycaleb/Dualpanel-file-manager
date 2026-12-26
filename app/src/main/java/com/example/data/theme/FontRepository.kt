package com.example.data.theme

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale

@Immutable
data class InstalledFontInfo(
    val id: String,
    val displayName: String,
    val fileName: String,
    val format: String, // "TTF", "OTF", or "BUILT-IN"
    val filePath: String = "",
    val sizeBytes: Long = 0L,
    val isBuiltIn: Boolean = false
)

/**
 * Installs, validates, caches, and loads custom `.ttf` and `.otf` font files across API 24–37.
 * Verifies real TrueType/OpenType magic headers and enforces size & path boundaries.
 */
class FontRepository(private val context: Context) {

    companion object {
        const val MAX_FONT_BYTES = 10L * 1024L * 1024L // 10 MB safety cap
        private val SUPPORTED_EXTS = setOf("ttf", "otf")
        private val ID_REGEX = Regex("^[a-zA-Z0-9][a-zA-Z0-9._-]{1,80}$")

        fun isFontFileName(name: String): Boolean {
            val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
            return ext in SUPPORTED_EXTS
        }

        const val BUILTIN_DEFAULT = "builtin:default"
        const val BUILTIN_SPACE_GROTESK = "builtin:space_grotesk"
        const val BUILTIN_INTER = "builtin:inter"
        const val BUILTIN_JETBRAINS_MONO = "builtin:jetbrains_mono"
    }

    /** Public folder visible in PaneVault's tree view for dropping `.ttf`/`.otf` fonts */
    val workspaceFontsDir: File
        get() = File(context.filesDir, "DPF/Fonts").apply { mkdirs() }

    /** Internal registry of validated installed fonts */
    private val installedFontsDir: File
        get() = File(context.filesDir, ".installed_fonts").apply { mkdirs() }

    private val typefaceCache = mutableMapOf<String, FontFamily>()

    fun builtInFonts(): List<InstalledFontInfo> = listOf(
        InstalledFontInfo(BUILTIN_DEFAULT, "PaneVault Default", "default", "BUILT-IN", isBuiltIn = true),
        InstalledFontInfo(BUILTIN_SPACE_GROTESK, "Space Grotesk", "space_grotesk.ttf", "TTF", isBuiltIn = true),
        InstalledFontInfo(BUILTIN_INTER, "Inter", "inter.ttf", "TTF", isBuiltIn = true),
        InstalledFontInfo(BUILTIN_JETBRAINS_MONO, "JetBrains Mono", "jetbrains_mono.ttf", "OTF/TTF", isBuiltIn = true)
    )

    suspend fun loadInstalledFonts(): List<InstalledFontInfo> = withContext(Dispatchers.IO) {
        val custom = installedFontsDir.listFiles()
            ?.filter { it.isFile && isFontFileName(it.name) }
            ?.sortedBy { it.name.lowercase(Locale.ROOT) }
            ?.map { file ->
                val ext = file.extension.uppercase(Locale.ROOT)
                val pretty = file.nameWithoutExtension
                    .replace('_', ' ')
                    .replace('-', ' ')
                    .split(' ')
                    .filter { it.isNotBlank() }
                    .joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(Locale.ROOT) } }
                    .ifBlank { file.nameWithoutExtension }
                InstalledFontInfo(
                    id = "file:${file.name}",
                    displayName = pretty,
                    fileName = file.name,
                    format = ext,
                    filePath = file.absolutePath,
                    sizeBytes = file.length(),
                    isBuiltIn = false
                )
            }
            .orEmpty()
        builtInFonts() + custom
    }

    suspend fun installFontFromFile(file: File): Result<InstalledFontInfo> = withContext(Dispatchers.IO) {
        runCatching {
            if (!file.exists() || !file.canRead()) {
                throw IllegalArgumentException("Cannot read font file")
            }
            if (!isFontFileName(file.name)) {
                throw IllegalArgumentException("Only .ttf and .otf font files are supported")
            }
            if (file.length() > MAX_FONT_BYTES) {
                throw SecurityException("Font file exceeds 10 MB limit")
            }
            FileInputStream(file).use { input ->
                installFontFromStream(input, file.name)
            }
        }
    }

    suspend fun installFontFromUri(uri: Uri, displayName: String): Result<InstalledFontInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeRawName = displayName.ifBlank { "custom_font.ttf" }
                if (!isFontFileName(safeRawName)) {
                    throw IllegalArgumentException("Please select a .ttf or .otf font file")
                }
                val stream = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Unable to open selected font file")
                stream.use { input ->
                    installFontFromStream(input, safeRawName)
                }
            }
        }

    private fun installFontFromStream(input: InputStream, originalName: String): InstalledFontInfo {
        val bytes = readBounded(input, MAX_FONT_BYTES)
        validateSfntHeader(bytes)

        val ext = originalName.substringAfterLast('.', "ttf").lowercase(Locale.ROOT)
        val cleanBase = originalName.substringBeforeLast('.', originalName)
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9._-]"), "_")
            .replace(Regex("\\.{2,}"), "_")
            .trim('.', '_', '-')
            .take(56)
            .ifBlank { "font_${System.currentTimeMillis()}" }
        val finalName = "$cleanBase.$ext"
        val dest = File(installedFontsDir, finalName)
        verifyInsideDir(dest, installedFontsDir)
        FileOutputStream(dest).use { it.write(bytes) }

        // Probe-load immediately via Typeface to reject corrupt font tables before activating
        val loaded = runCatching { Typeface.createFromFile(dest) }.getOrNull()
        if (loaded == null) {
            dest.delete()
            throw IllegalArgumentException("Font file appears corrupted or unsupported by Android")
        }
        val id = "file:$finalName"
        typefaceCache[id] = FontFamily(loaded)

        return InstalledFontInfo(
            id = id,
            displayName = cleanBase.replace('_', ' ').replaceFirstChar { it.titlecase(Locale.ROOT) },
            fileName = finalName,
            format = ext.uppercase(Locale.ROOT),
            filePath = dest.absolutePath,
            sizeBytes = dest.length(),
            isBuiltIn = false
        )
    }

    suspend fun deleteFont(fontInfo: InstalledFontInfo): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (fontInfo.isBuiltIn) throw IllegalArgumentException("Cannot delete built-in font")
            val safeName = fontInfo.fileName
            require(ID_REGEX.matches(safeName) && !safeName.contains("..")) { "Invalid font file name" }
            val target = File(installedFontsDir, safeName)
            verifyInsideDir(target, installedFontsDir)
            if (target.exists()) target.delete()
            typefaceCache.remove(fontInfo.id)
            Unit
        }
    }

    fun resolveFontFamily(fontId: String?, fallback: FontFamily): FontFamily {
        if (fontId.isNullOrBlank() || fontId == BUILTIN_DEFAULT) return fallback
        typefaceCache[fontId]?.let { return it }

        val resolved = when (fontId) {
            BUILTIN_SPACE_GROTESK -> runCatching {
                FontFamily(androidx.compose.ui.text.font.Font(com.example.R.font.space_grotesk))
            }.getOrNull()
            BUILTIN_INTER -> runCatching {
                FontFamily(androidx.compose.ui.text.font.Font(com.example.R.font.inter))
            }.getOrNull()
            BUILTIN_JETBRAINS_MONO -> runCatching {
                FontFamily(androidx.compose.ui.text.font.Font(com.example.R.font.jetbrains_mono))
            }.getOrNull()
            else -> {
                if (fontId.startsWith("file:")) {
                    val fileName = fontId.removePrefix("file:")
                    if (ID_REGEX.matches(fileName) && !fileName.contains("..")) {
                        val file = File(installedFontsDir, fileName)
                        if (file.exists() && file.canonicalPath.startsWith(installedFontsDir.canonicalPath + File.separator)) {
                            runCatching {
                                val tf = Typeface.createFromFile(file)
                                FontFamily(tf)
                            }.getOrNull()
                        } else null
                    } else null
                } else null
            }
        }
        return if (resolved != null) {
            typefaceCache[fontId] = resolved
            resolved
        } else {
            fallback
        }
    }

    private fun validateSfntHeader(bytes: ByteArray) {
        if (bytes.size < 16) {
            throw IllegalArgumentException("File is too small to be a valid TTF/OTF font")
        }
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        val isTrueType = b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00
        val tag = String(byteArrayOf(bytes[0], bytes[1], bytes[2], bytes[3]), Charsets.US_ASCII)
        val isValidTag = tag == "OTTO" || tag == "true" || tag == "typ1" || tag == "ttcf"
        if (!isTrueType && !isValidTag) {
            throw IllegalArgumentException("Unrecognized font header. Only genuine TrueType (.ttf) and OpenType (.otf) files are allowed.")
        }
    }

    private fun readBounded(input: InputStream, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) throw SecurityException("Font file exceeds 10 MB limit")
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun verifyInsideDir(target: File, dir: File) {
        if (!target.canonicalPath.startsWith(dir.canonicalPath + File.separator)) {
            throw SecurityException("Blocked invalid font path")
        }
    }
}
