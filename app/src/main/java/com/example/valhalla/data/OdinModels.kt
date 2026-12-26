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
    BL("BL", "Bootloader", "sboot, param, abl, xbl, tz", 0),
    AP("AP", "AP / System", "boot, super, recovery, vendor_boot", 1),
    CP("CP", "CP / Modem", "modem, modem_debug, radio", 2),
    CSC("CSC", "CSC / Region", "cache, omr, prism, optics (HOME_CSC keeps data)", 3),
    USERDATA("USERDATA", "USERDATA", "carrier / userdata image", 4)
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
    val matchedPitId: Int? = null,
    val matchedPitName: String? = null
)

@Immutable
data class FirmwareSlotState(
    val slot: OdinSlotType,
    val enabled: Boolean = false,
    val uri: Uri? = null,
    val localPath: String? = null,
    val fileName: String? = null,
    val sizeBytes: Long = 0L,
    val isHomeCsc: Boolean = false,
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
    fun findMatchForFilename(entryName: String): PitEntry? {
        val base = entryName.substringAfterLast('/')
        val noLz4 = base.removeSuffix(".lz4").removeSuffix(".LZ4")
        val stem = noLz4.substringBefore('.')
        return entries.firstOrNull { it.flashFilename.equals(base, ignoreCase = true) }
            ?: entries.firstOrNull { it.flashFilename.equals(noLz4, ignoreCase = true) }
            ?: entries.firstOrNull {
                val f = it.flashFilename.removeSuffix(".lz4")
                f.equals(noLz4, ignoreCase = true)
            }
            ?: entries.firstOrNull { it.partitionName.equals(stem, ignoreCase = true) }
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
    val statusMessage: String? = null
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
