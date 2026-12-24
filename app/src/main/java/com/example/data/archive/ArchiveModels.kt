package com.example.data.archive

import androidx.compose.runtime.Immutable
import com.example.data.ArchiveEntryInfo
import java.io.File

enum class ArchiveCategory(val label: String, val subtitle: String) {
    ARCHIVAL_ONLY("Archival", "Bundle without compression"),
    COMPRESSION_ONLY("Compression", "Compress stream"),
    ARCHIVAL_AND_COMPRESSION("Archive + Compress", "Bundle & compress")
}

enum class ArchiveFormat(
    val displayName: String,
    val extension: String,
    val category: ArchiveCategory,
    val supportsCreate: Boolean,
    val supportsEdit: Boolean,
    val supportsPassword: Boolean,
    val supportsSplit: Boolean,
    val supportsCompressionLevel: Boolean,
    val supportsRepair: Boolean
) {
    // Archival + Compression
    ZIP("ZIP", "zip", ArchiveCategory.ARCHIVAL_AND_COMPRESSION, true, true, true, true, true, true),
    SEVEN_Z("7-Zip", "7z", ArchiveCategory.ARCHIVAL_AND_COMPRESSION, true, true, true, true, true, true),
    TAR_GZ("TAR.GZ", "tar.gz", ArchiveCategory.ARCHIVAL_AND_COMPRESSION, true, true, false, true, true, true),
    TAR_BZ2("TAR.BZ2", "tar.bz2", ArchiveCategory.ARCHIVAL_AND_COMPRESSION, true, true, false, true, true, true),
    TAR_XZ("TAR.XZ", "tar.xz", ArchiveCategory.ARCHIVAL_AND_COMPRESSION, true, true, false, true, true, true),
    TAR_LZMA("TAR.LZMA", "tar.lzma", ArchiveCategory.ARCHIVAL_AND_COMPRESSION, true, true, false, true, false, true),

    // Archival Only (Bundle, no compression)
    TAR("TAR", "tar", ArchiveCategory.ARCHIVAL_ONLY, true, true, false, true, false, true),
    ZIP_STORE("ZIP (Store)", "zip", ArchiveCategory.ARCHIVAL_ONLY, true, true, true, true, false, true),
    ISO("ISO-9660", "iso", ArchiveCategory.ARCHIVAL_ONLY, true, false, false, true, false, false),
    CPIO("CPIO", "cpio", ArchiveCategory.ARCHIVAL_ONLY, true, true, false, true, false, false),
    AR("AR", "ar", ArchiveCategory.ARCHIVAL_ONLY, true, true, false, true, false, false),

    // Compression Only (Single stream)
    GZIP("GZIP", "gz", ArchiveCategory.COMPRESSION_ONLY, true, false, false, true, true, true),
    BZIP2("BZIP2", "bz2", ArchiveCategory.COMPRESSION_ONLY, true, false, false, true, true, true),
    XZ("XZ", "xz", ArchiveCategory.COMPRESSION_ONLY, true, false, false, true, true, true),
    LZMA("LZMA", "lzma", ArchiveCategory.COMPRESSION_ONLY, true, false, false, true, false, true),

    // Read-only / Specialized containers
    RAR("RAR", "rar", ArchiveCategory.ARCHIVAL_AND_COMPRESSION, false, false, true, false, false, true),
    IMG("Disk IMG", "img", ArchiveCategory.ARCHIVAL_ONLY, false, false, false, false, false, false),
    TAR_Z("TAR.Z", "tar.Z", ArchiveCategory.ARCHIVAL_AND_COMPRESSION, false, false, false, false, false, false),
    TAR_LZ4("TAR.LZ4", "tar.lz4", ArchiveCategory.ARCHIVAL_AND_COMPRESSION, false, false, false, false, false, false),
    TAR_SNAPPY("TAR.SZ", "tar.sz", ArchiveCategory.ARCHIVAL_AND_COMPRESSION, false, false, false, false, false, false),
    BROTLI("Brotli", "br", ArchiveCategory.COMPRESSION_ONLY, false, false, false, false, false, false),
    Z_UNIX("Unix Z", "Z", ArchiveCategory.COMPRESSION_ONLY, false, false, false, false, false, false),
    LZ4_FRAMED("LZ4", "lz4", ArchiveCategory.COMPRESSION_ONLY, false, false, false, false, false, false),
    SNAPPY_FRAMED("Snappy", "sz", ArchiveCategory.COMPRESSION_ONLY, false, false, false, false, false, false),
    JAR("JAR/APK/XAPK", "jar", ArchiveCategory.ARCHIVAL_AND_COMPRESSION, false, true, false, false, false, true),
    DEB("DEB", "deb", ArchiveCategory.ARCHIVAL_ONLY, false, false, false, false, false, false),
    UNKNOWN("Archive", "", ArchiveCategory.ARCHIVAL_AND_COMPRESSION, false, false, false, false, false, true);

    companion object {
        fun creatableForCategory(category: ArchiveCategory): List<ArchiveFormat> =
            entries.filter { it.supportsCreate && it.category == category }

        fun convertibleTargets(): List<ArchiveFormat> =
            listOf(ZIP, SEVEN_Z, TAR_GZ, TAR_XZ, TAR_BZ2, TAR, ZIP_STORE, ISO, CPIO, AR)
    }
}

enum class ZipEncryptionMode(val label: String) {
    NONE("None"),
    AES_256("AES-256"),
    ZIP_CRYPTO("ZipCrypto")
}

enum class ArchiveCompressionLevel(val label: String, val zipLevel: Int, val xzPreset: Int, val bz2BlockSize: Int) {
    STORE("Store (0)", 0, 0, 1),
    FAST("Fast (1)", 1, 1, 1),
    BALANCED("Normal (5)", 5, 5, 5),
    MAXIMUM("High (7)", 7, 7, 7),
    ULTRA("Ultra (9)", 9, 9, 9)
}

@Immutable
data class ArchiveCreateOptions(
    val archiveName: String,
    val format: ArchiveFormat = ArchiveFormat.ZIP,
    val level: ArchiveCompressionLevel = ArchiveCompressionLevel.BALANCED,
    val password: String = "",
    val encryptionMode: ZipEncryptionMode = ZipEncryptionMode.NONE,
    val splitSizeMb: Int = 0,
    val splitSizeBytes: Long = 0L,
    val useGenericNumericSplit: Boolean = false,
    val saveToOppositePane: Boolean = true,
    val generateChecksumSidecar: Boolean = false
) {
    val effectiveSplitBytes: Long
        get() = when {
            splitSizeBytes > 0L -> splitSizeBytes
            splitSizeMb > 0 -> splitSizeMb.toLong() * 1024L * 1024L
            else -> 0L
        }
}

@Immutable
data class ArchiveDetails(
    val format: ArchiveFormat,
    val detectedByMagic: Boolean = false,
    val isEncrypted: Boolean = false,
    val isPasswordRequired: Boolean = false,
    val isEditable: Boolean = false,
    val isRepairable: Boolean = false,
    val isSplitVolume: Boolean = false,
    val splitVolumeCount: Int = 1,
    val splitVolumeNames: List<String> = emptyList(),
    val missingVolumeNames: List<String> = emptyList(),
    val uncompressedTotalBytes: Long = 0L,
    val compressedTotalBytes: Long = 0L,
    val entryCount: Int = 0,
    val entries: List<ArchiveEntryInfo> = emptyList(),
    val warningMessage: String? = null
) {
    val compressionRatioPercent: Int
        get() = if (uncompressedTotalBytes > 0L && compressedTotalBytes >= 0L) {
            (((uncompressedTotalBytes - compressedTotalBytes).toDouble() / uncompressedTotalBytes) * 100.0)
                .toInt().coerceIn(-99, 99)
        } else 0
}

@Immutable
data class ArchiveIntegrityReport(
    val format: ArchiveFormat,
    val totalEntries: Int,
    val validEntries: Int,
    val corruptEntries: Int,
    val missingCentralDir: Boolean = false,
    val truncatedStream: Boolean = false,
    val healthy: Boolean,
    val issues: List<String> = emptyList(),
    val summary: String = ""
)

@Immutable
data class ArchiveRepairReport(
    val repairedFile: File?,
    val outputName: String,
    val formatUsed: String,
    val recoveredEntries: Int,
    val salvagedPartialEntries: Int,
    val skippedEntries: Int,
    val notes: List<String>,
    val success: Boolean
)
