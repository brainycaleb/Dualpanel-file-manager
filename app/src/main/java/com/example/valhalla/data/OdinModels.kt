package com.example.valhalla.data

import android.hardware.usb.UsbDevice
import android.net.Uri
import androidx.compose.runtime.Immutable

enum class OdinSlotType(
    val code: String,
    val title: String,
    val description: String,
    val sortOrder: Int
) {
    BL("BL", "Bootloader", "sboot, param, abl, xbl, tz (.tar/.img/.bin)", 0),
    AP("AP", "AP / System", "boot, init_boot, recovery (TWRP/Magisk), vbmeta, super", 1),
    CP("CP", "CP / Modem", "modem, modem_debug, radio (.tar/.bin/.img)", 2),
    CSC("CSC", "CSC / Region", "cache, omr, prism, optics (HOME_CSC keeps data)", 3),
    USERDATA("USERDATA", "USERDATA", "carrier / userdata / custom image", 4)
}

enum class OdinBannerState(val label: String) {
    IDLE("READY"),
    ANALYZING("MD5"),
    CONNECTING("SETUP!"),
    PIT_DUMP("GET PIT"),
    FLASHING("FLASH!"),
    PASS("PASS!"),
    FAIL("FAIL!"),
    RESET("RESET!")
}

enum class OdinLogKind {
    OSM,      // <OSM> message (file analysis, MD5, host status)
    PORT,     // <ID:0/00X> message (USB device/Odin protocol status)
    SUCCESS,  // green highlight
    WARN,     // amber highlight
    ERROR     // crimson highlight
}

@Immutable
data class OdinLogLine(
    val id: Long,
    val timestamp: String,
    val prefix: String,
    val text: String,
    val kind: OdinLogKind
)

enum class Md5Status {
    PENDING,
    CHECKING,
    VERIFIED,
    UNSIGNED_TAR,
    RAW_IMAGE,
    MISMATCH,
    SKIPPED,
    ERROR
}

@Immutable
data class FirmwareEntry(
    val slot: OdinSlotType,
    val entryName: String,
    val cleanPartitionName: String,
    val sizeBytes: Long,
    val isLz4: Boolean,
    val isRawImage: Boolean = false,
    val matchedPitId: Int? = null,
    val matchedPitName: String? = null,
    val targetPitOverrideId: Int? = null,
    val targetPitOverrideName: String? = null
) {
    val effectivePitId: Int? get() = targetPitOverrideId ?: matchedPitId
    val effectivePitName: String? get() = targetPitOverrideName ?: matchedPitName
    val hasManualOverride: Boolean get() = targetPitOverrideId != null
}

@Immutable
data class FirmwareSlotState(
    val slot: OdinSlotType,
    val enabled: Boolean = false,
    val uri: Uri? = null,
    val localPath: String? = null,
    val fileName: String? = null,
    val sizeBytes: Long = 0L,
    val isHomeCsc: Boolean = false,
    val isRawImage: Boolean = false,
    val md5Status: Md5Status = Md5Status.PENDING,
    val expectedMd5: String? = null,
    val computedMd5: String? = null,
    val entries: List<FirmwareEntry> = emptyList(),
    val isBusy: Boolean = false,
    val error: String? = null
) {
    val isLoaded: Boolean get() = uri != null || !localPath.isNullOrBlank()
    val hasValidChecksum: Boolean
        get() = md5Status == Md5Status.VERIFIED ||
            md5Status == Md5Status.UNSIGNED_TAR ||
            md5Status == Md5Status.RAW_IMAGE ||
            md5Status == Md5Status.SKIPPED
}

@Immutable
data class PitEntry(
    val index: Int,
    val binaryType: Int,
    val deviceType: Int,
    val identifier: Int,
    val attributes: Int,
    val updateAttributes: Int,
    val blockSizeOrOffset: Long,
    val blockCount: Long,
    val fileOffset: Long,
    val fileSize: Long,
    val partitionName: String,
    val flashFilename: String,
    val fotaFilename: String
) {
    val isApBinary: Boolean get() = binaryType == 0
    val typeLabel: String
        get() = when (deviceType) {
            0 -> "OneNAND"
            1 -> "File/FAT"
            2 -> "MMC/UFS"
            3 -> "All"
            else -> "Dev($deviceType)"
        }
}

@Immutable
data class PitTable(
    val sourceLabel: String,
    val entryCount: Int,
    val entries: List<PitEntry>,
    val rawBytes: ByteArray
) {
    fun findMatchForEntry(entry: FirmwareEntry): PitEntry? {
        val overrideId = entry.targetPitOverrideId
        if (overrideId != null) {
            entries.firstOrNull { it.identifier == overrideId }?.let { return it }
            val overrideName = entry.targetPitOverrideName
            if (!overrideName.isNullOrBlank()) {
                entries.firstOrNull { it.partitionName.equals(overrideName, ignoreCase = true) }?.let { return it }
            }
        }
        return findMatchForFilename(entry.entryName)
    }

    fun findMatchForFilename(entryName: String): PitEntry? {
        val base = entryName.substringAfterLast('/')
        val noLz4 = base.removeSuffix(".lz4").removeSuffix(".LZ4")
        val stem = noLz4.substringBefore('.')
        val lower = noLz4.lowercase(java.util.Locale.ROOT)

        // 1. Exact flash filename or partition name match (stock firmware standard)
        val exact = entries.firstOrNull { it.flashFilename.equals(base, ignoreCase = true) }
            ?: entries.firstOrNull { it.flashFilename.equals(noLz4, ignoreCase = true) }
            ?: entries.firstOrNull {
                val f = it.flashFilename.removeSuffix(".lz4")
                f.equals(noLz4, ignoreCase = true)
            }
            ?: entries.firstOrNull { it.partitionName.equals(stem, ignoreCase = true) }
        if (exact != null) return exact

        // 2. Smart alias matching for custom recoveries, patched boots, vbmeta, dtbo, GSIs, etc.
        fun matchPartition(vararg candidates: String): PitEntry? {
            for (cand in candidates) {
                entries.firstOrNull { it.partitionName.equals(cand, ignoreCase = true) }?.let { return it }
            }
            return null
        }

        return when {
            lower.contains("orangefox") || lower.contains("ofox") ||
                lower.contains("twrp") || lower.contains("pbrp") ||
                lower.contains("skyhawk") || lower.contains("shrp") ||
                lower.contains("pitchblack") || lower.startsWith("recovery") ||
                lower.contains("_recovery") || lower.contains("-recovery") ->
                matchPartition("RECOVERY", "VENDOR_BOOT", "BOOT")

            lower.contains("init_boot") || lower.contains("initboot") ->
                matchPartition("INIT_BOOT", "BOOT")

            lower.contains("vendor_boot") || lower.contains("vendorboot") ->
                matchPartition("VENDOR_BOOT", "BOOT")

            lower.contains("magisk_patched") || lower.contains("kernelsu") ||
                lower.contains("ksu_patched") || lower.contains("apatch") ->
                // Check explicit hints inside patched filename first
                when {
                    lower.contains("recovery") -> matchPartition("RECOVERY", "INIT_BOOT", "BOOT")
                    lower.contains("init") -> matchPartition("INIT_BOOT", "BOOT")
                    else -> matchPartition("BOOT", "INIT_BOOT", "RECOVERY")
                }

            lower.startsWith("vbmeta_system") || lower.contains("vbmeta-system") ->
                matchPartition("VBMETA_SYSTEM", "VBMETA")

            lower.startsWith("vbmeta_vendor") || lower.contains("vbmeta-vendor") ->
                matchPartition("VBMETA_VENDOR", "VBMETA")

            lower.contains("vbmeta") ->
                matchPartition("VBMETA")

            lower.contains("dtbo") ->
                matchPartition("DTBO")

            lower.startsWith("boot") || lower.contains("_boot") || lower.contains("-boot") ->
                matchPartition("BOOT", "INIT_BOOT")

            lower.contains("super") ->
                matchPartition("SUPER")

            lower.contains("system_ext") ->
                matchPartition("SYSTEM_EXT", "SYSTEM")

            lower.contains("system") || lower.contains("gsi") ->
                matchPartition("SYSTEM", "SUPER")

            lower.contains("vendor") ->
                matchPartition("VENDOR", "SUPER")

            lower.contains("product") ->
                matchPartition("PRODUCT", "SUPER")

            lower.contains("odm") ->
                matchPartition("ODM", "SUPER")

            lower.contains("userdata") ->
                matchPartition("USERDATA")

            lower.contains("modem") || lower.contains("non-hlos") || lower.contains("cp_modem") ->
                matchPartition("RADIO", "MODEM", "CP_DEBUG")

            lower.contains("cache") ->
                matchPartition("CACHE")

            lower.contains("optics") ->
                matchPartition("OPTICS")

            lower.contains("prism") ->
                matchPartition("PRISM")

            lower.contains("param") ->
                matchPartition("PARAM", "UP_PARAM")

            else -> null
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PitTable) return false
        return sourceLabel == other.sourceLabel &&
            entryCount == other.entryCount &&
            entries == other.entries &&
            rawBytes.contentEquals(other.rawBytes)
    }

    override fun hashCode(): Int {
        var result = sourceLabel.hashCode()
        result = 31 * result + entryCount
        result = 31 * result + entries.hashCode()
        result = 31 * result + rawBytes.contentHashCode()
        return result
    }
}

enum class PortConnectionStatus {
    EMPTY,
    NEEDS_PERMISSION,
    READY_DOWNLOAD_MODE,
    NON_DOWNLOAD_SAMSUNG
}

@Immutable
data class OdinPortSlot(
    val index: Int,
    val comNumber: Int,
    val status: PortConnectionStatus = PortConnectionStatus.EMPTY,
    val deviceName: String? = null,
    val vendorId: Int = 0,
    val productId: Int = 0,
    val manufacturerName: String? = null,
    val productName: String? = null,
    val usbDevice: UsbDevice? = null
) {
    val label: String
        get() = when (status) {
            PortConnectionStatus.EMPTY -> ""
            else -> "$index:[COM$comNumber]"
        }
}

@Immutable
data class OdinOptions(
    val autoReboot: Boolean = true,
    val fResetTime: Boolean = true,
    val rePartition: Boolean = false,
    val nandErase: Boolean = false,
    val deviceInfo: Boolean = false,
    val flashLock: Boolean = false,
    val tFlash: Boolean = false,
    val skipMd5Check: Boolean = false,
    val allowMd5MismatchBypass: Boolean = false,
    val nativeLz4Stream: Boolean = true,
    val dryRunOnly: Boolean = false
)

@Immutable
data class OdinFlashProgress(
    val active: Boolean = false,
    val phaseLabel: String = "",
    val currentFile: String = "",
    val fraction: Float = 0f,
    val bytesTransferred: Long = 0L,
    val totalBytes: Long = 0L,
    val speedMbps: Float = 0f,
    val elapsedMs: Long = 0L
)

@Immutable
data class OdinUiState(
    val ports: List<OdinPortSlot> = List(8) { OdinPortSlot(index = it, comNumber = it + 1) },
    val selectedPortIndex: Int = 0,
    val banner: OdinBannerState = OdinBannerState.IDLE,
    val bannerSubtext: String = "",
    val progress: OdinFlashProgress = OdinFlashProgress(),
    val options: OdinOptions = OdinOptions(),
    val showSimulationTestKits: Boolean = true,
    val slots: Map<OdinSlotType, FirmwareSlotState> = OdinSlotType.entries.associateWith { FirmwareSlotState(it) },
    val pitTable: PitTable? = null,
    val pitFileName: String? = null,
    val logs: List<OdinLogLine> = emptyList(),
    val activeTab: Int = 0, // 0=Log, 1=Options, 2=Pit, 3=Files
    val isFlashing: Boolean = false,
    val isReadingPit: Boolean = false,
    val isAnalyzing: Boolean = false,
    val protocolVersion: String = "v(ID:4.000)",
    val lastDeviceSummary: String? = null,
    val showConfirmFlashDialog: Boolean = false,
    val hasDismissedSafetyNotice: Boolean = false,
    val usbHostSupported: Boolean = true,
    val statusMessage: String? = null,
    // Advanced Mod ("God-Mode") state
    val advancedModEnabled: Boolean = false,
    val showAdvancedModSheet: Boolean = false,
    val showAdvancedModEnableConfirm: Boolean = false,
    val advancedImageName: String? = null,
    val advancedImagePath: String? = null,
    val advancedImageUri: Uri? = null,
    val advancedImageSizeBytes: Long = 0L,
    val advancedTargetPit: PitEntry? = null,
    val showConfirmAdvancedImgFlash: Boolean = false
) {
    val activePort: OdinPortSlot?
        get() = ports.firstOrNull { it.index == selectedPortIndex && it.status != PortConnectionStatus.EMPTY }
            ?: ports.firstOrNull { it.status == PortConnectionStatus.READY_DOWNLOAD_MODE }
            ?: ports.firstOrNull { it.status == PortConnectionStatus.NEEDS_PERMISSION }
            ?: ports.firstOrNull { it.status != PortConnectionStatus.EMPTY }

    val connectedReadyCount: Int
        get() = ports.count { it.status == PortConnectionStatus.READY_DOWNLOAD_MODE }

    val selectedSlots: List<FirmwareSlotState>
        get() = OdinSlotType.entries.mapNotNull { t ->
            slots[t]?.takeIf { it.enabled && it.isLoaded }
        }

    val totalSelectedBytes: Long
        get() = selectedSlots.sumOf { s ->
            if (s.entries.isNotEmpty()) s.entries.sumOf { it.sizeBytes } else s.sizeBytes
        }

    val allParsedEntries: List<FirmwareEntry>
        get() = OdinSlotType.entries.flatMap { t ->
            slots[t]?.entries.orEmpty()
        }
}
