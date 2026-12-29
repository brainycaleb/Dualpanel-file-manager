package com.example.spflash.data

import android.hardware.usb.UsbDevice
import android.net.Uri

enum class MtkUsbMode(val label: String) {
    EMPTY("Disconnected"),
    NEEDS_PERMISSION("Permission Required"),
    BROM("MTK USB Port (BROM)"),
    PRELOADER("MediaTek PreLoader USB VCOM"),
    DA("MediaTek DA USB VCOM"),
    OTHER_USB("USB Device")
}

data class MtkPortSlot(
    val index: Int,
    val comNumber: Int,
    val status: MtkUsbMode = MtkUsbMode.EMPTY,
    val deviceName: String = "",
    val vendorId: Int = 0,
    val productId: Int = 0,
    val manufacturerName: String? = null,
    val productName: String? = null,
    val interfaceSummary: String = "",
    val usbDevice: UsbDevice? = null
) {
    val isConnected: Boolean
        get() = status == MtkUsbMode.BROM || status == MtkUsbMode.PRELOADER || status == MtkUsbMode.DA
}

enum class MtkStorageType(val label: String) {
    EMMC("eMMC"),
    UFS("UFS"),
    NAND("NAND"),
    NOR("NOR"),
    UNKNOWN("Unknown")
}

enum class MtkDownloadMode(val label: String, val subtitle: String) {
    DOWNLOAD_ONLY(
        "Download Only",
        "Flash only checked partitions using the existing device partition table."
    ),
    FIRMWARE_UPGRADE(
        "Firmware Upgrade",
        "Requires all essential partitions checked; adapts layout and preserves NVRAM/nvdata."
    ),
    FORMAT_ALL_DOWNLOAD(
        "Format All + Download",
        "Erases entire flash (including calibration/IMEI NVRAM) before writing all partitions."
    )
}

enum class MtkFormatScope(val label: String) {
    WHOLE_FLASH("Format whole flash"),
    EXCEPT_BOOTLOADER("Format whole flash except Bootloader")
}

enum class MtkFormatMode(val label: String) {
    AUTO("Auto Format Flash"),
    MANUAL("Manual Format Flash")
}

enum class MtkSpTab(val label: String) {
    DOWNLOAD("Download"),
    FORMAT("Format"),
    READBACK("Readback"),
    WRITE_MEMORY("Write Memory"),
    MEMORY_TEST("Memory Test"),
    CONSOLE("Log & Chip")
}

enum class MtkBannerState(val label: String) {
    IDLE("READY"),
    WAITING_DEVICE("WAIT USB"),
    BROM_HANDSHAKE("BROM SYNC"),
    DA_UPLOAD("SEND DA"),
    FLASHING("DOWNLOADING"),
    FORMATTING("FORMATTING"),
    READING_BACK("READBACK"),
    WRITING_MEM("WRITE MEM"),
    MEM_TESTING("MEM TEST"),
    COMPLETE("DOWNLOAD OK"),
    ABORTED("ABORTED"),
    FAIL("FAIL")
}

enum class MtkLogKind {
    INFO,
    BROM,
    DA,
    SUCCESS,
    WARN,
    ERROR
}

data class MtkLogLine(
    val id: Long,
    val timestamp: String,
    val message: String,
    val kind: MtkLogKind = MtkLogKind.INFO
)

data class MtkChipInfo(
    val hwCode: Int = 0,
    val hwSubCode: Int = 0,
    val hwVersion: Int = 0,
    val swVersion: Int = 0,
    val targetConfigRaw: Int = 0,
    val sbcEnabled: Boolean = false,
    val slaEnabled: Boolean = false,
    val daaEnabled: Boolean = false,
    val chipName: String = "Unknown MediaTek SoC",
    val meIdHex: String = "",
    val socIdHex: String = "",
    val storageSummary: String = "",
    val usbModeLabel: String = ""
) {
    val hwCodeHex: String
        get() = "0x" + hwCode.toString(16).uppercase().padStart(4, '0')
    val hwSubCodeHex: String
        get() = "0x" + hwSubCode.toString(16).uppercase().padStart(4, '0')
    val hwVersionHex: String
        get() = "0x" + hwVersion.toString(16).uppercase().padStart(4, '0')
    val swVersionHex: String
        get() = "0x" + swVersion.toString(16).uppercase().padStart(4, '0')
}

data class DaAgentInfo(
    val fileName: String = "",
    val localPath: String? = null,
    val uri: Uri? = null,
    val sizeBytes: Long = 0L,
    val formatLabel: String = "",
    val isValidHeader: Boolean = false,
    val loadAddressHex: String = "0x00200000",
    val sectionCount: Int = 0
) {
    val isLoaded: Boolean get() = fileName.isNotBlank() && sizeBytes > 0L
}

data class AuxSecurityFile(
    val fileName: String = "",
    val localPath: String? = null,
    val uri: Uri? = null,
    val sizeBytes: Long = 0L
) {
    val isLoaded: Boolean get() = fileName.isNotBlank() && sizeBytes > 0L
}

data class ScatterPartition(
    val partitionIndex: Int,
    val partitionName: String,
    val fileName: String,
    val isDownload: Boolean,
    val type: String = "NORMAL_ROM",
    val linearStartAddr: Long = 0L,
    val physicalStartAddr: Long = 0L,
    val partitionSize: Long = 0L,
    val region: String = "EMMC_USER",
    val storageType: MtkStorageType = MtkStorageType.EMMC,
    val boundaryCheck: Boolean = true,
    val isReserved: Boolean = false,
    val operationType: String = "UPDATE",
    val isUpgradable: Boolean = true,
    val resolvedLocalPath: String? = null,
    val resolvedUri: Uri? = null,
    val resolvedSizeBytes: Long = 0L,
    val enabled: Boolean = false
) {
    val linearStartHex: String
        get() = "0x" + linearStartAddr.toULong().toString(16).uppercase().padStart(10, '0')
    val physicalStartHex: String
        get() = "0x" + physicalStartAddr.toULong().toString(16).uppercase().padStart(10, '0')
    val sizeHex: String
        get() = "0x" + partitionSize.toULong().toString(16).uppercase().padStart(10, '0')
    val hasResolvedImage: Boolean
        get() = !resolvedLocalPath.isNullOrBlank() || resolvedUri != null
    val expectsFile: Boolean
        get() = isDownload && !fileName.equals("NONE", ignoreCase = true) && fileName.isNotBlank()
}

data class ScatterDocument(
    val fileName: String,
    val localPath: String? = null,
    val uri: Uri? = null,
    val sourceDirPath: String? = null,
    val configVersion: String = "V1.1.2",
    val platform: String = "UNKNOWN",
    val project: String = "",
    val storageType: MtkStorageType = MtkStorageType.EMMC,
    val partitions: List<ScatterPartition> = emptyList(),
    val isXmlFormat: Boolean = false
) {
    val downloadableCount: Int get() = partitions.count { it.expectsFile }
    val enabledCount: Int get() = partitions.count { it.enabled }
    val resolvedCount: Int get() = partitions.count { it.expectsFile && it.hasResolvedImage }
}

data class MtkReadbackItem(
    val id: String,
    val name: String,
    val region: String = "EMMC_USER",
    val startAddressHex: String = "0x0000000000000000",
    val lengthHex: String = "0x0000000004000000",
    val outputPath: String = "",
    val enabled: Boolean = true
)

data class MtkFormatConfig(
    val mode: MtkFormatMode = MtkFormatMode.AUTO,
    val autoScope: MtkFormatScope = MtkFormatScope.WHOLE_FLASH,
    val region: String = "EMMC_USER",
    val manualBeginAddressHex: String = "0x0000000000000000",
    val manualLengthHex: String = "0x0000000001000000"
)

data class MtkWriteMemoryConfig(
    val fileName: String = "",
    val localPath: String? = null,
    val uri: Uri? = null,
    val fileSizeBytes: Long = 0L,
    val region: String = "EMMC_USER",
    val beginAddressHex: String = "0x0000000000000000"
) {
    val isReady: Boolean get() = (!localPath.isNullOrBlank() || uri != null) && fileSizeBytes > 0L
}

data class MtkMemoryTestConfig(
    val ramTestEnabled: Boolean = true,
    val ramDataBusTest: Boolean = true,
    val ramAddrBusTest: Boolean = true,
    val ramDedicatedPatternTest: Boolean = true,
    val ramIncDecTest: Boolean = true,
    val storageFlashTestEnabled: Boolean = true,
    val results: List<MtkMemoryTestResult> = emptyList()
)

data class MtkMemoryTestResult(
    val testName: String,
    val status: String,
    val passed: Boolean,
    val detail: String
)

data class MtkOperationProgress(
    val active: Boolean = false,
    val phaseLabel: String = "READY",
    val currentTarget: String = "",
    val fraction: Float = 0f,
    val bytesTransferred: Long = 0L,
    val totalBytes: Long = 0L,
    val speedMbps: Float = 0f,
    val elapsedMs: Long = 0L
)

data class MtkSpOptions(
    val autoWaitUsbAttach: Boolean = true,
    val disableWdtAfterBrom: Boolean = true,
    val useHighSpeedUsb: Boolean = true,
    val verifyChecksumAfterWrite: Boolean = true,
    val dryRunSimulateOnly: Boolean = false,
    val rebootDeviceAfterOp: Boolean = true,
    // God-Mode overrides
    val allowUnsignedDa: Boolean = false,
    val skipScatterStrictness: Boolean = false,
    val allowAllPartitionsFlash: Boolean = false,
    val forceBypassHostAuthGate: Boolean = false,
    val ignoreDaChecksumMismatch: Boolean = false
)

data class SpFlashUiState(
    val usbHostSupported: Boolean = true,
    val ports: List<MtkPortSlot> = emptyList(),
    val selectedPortIndex: Int = 0,
    val activeTab: MtkSpTab = MtkSpTab.DOWNLOAD,
    val banner: MtkBannerState = MtkBannerState.IDLE,
    val bannerSubtext: String = "",
    val isBusy: Boolean = false,
    val isWaitingForUsb: Boolean = false,
    val hasDismissedSafetyNotice: Boolean = false,
    val godModeEnabled: Boolean = false,
    val showGodModeSheet: Boolean = false,
    val showGodModeEnableConfirm: Boolean = false,
    val chipInfo: MtkChipInfo? = null,
    val downloadAgent: DaAgentInfo? = null,
    val scatter: ScatterDocument? = null,
    val authFile: AuxSecurityFile? = null,
    val certFile: AuxSecurityFile? = null,
    val downloadMode: MtkDownloadMode = MtkDownloadMode.DOWNLOAD_ONLY,
    val partitionSearchQuery: String = "",
    val formatConfig: MtkFormatConfig = MtkFormatConfig(),
    val readbackItems: List<MtkReadbackItem> = emptyList(),
    val writeMemoryConfig: MtkWriteMemoryConfig = MtkWriteMemoryConfig(),
    val memoryTestConfig: MtkMemoryTestConfig = MtkMemoryTestConfig(),
    val options: MtkSpOptions = MtkSpOptions(),
    val showSimulationTestKits: Boolean = true,
    val progress: MtkOperationProgress = MtkOperationProgress(),
    val logs: List<MtkLogLine> = emptyList(),
    val showConfirmDangerDialog: Boolean = false,
    val pendingDangerActionLabel: String = "",
    val pendingDangerWarning: String = ""
) {
    val activePort: MtkPortSlot?
        get() = ports.getOrNull(selectedPortIndex) ?: ports.firstOrNull { it.status != MtkUsbMode.EMPTY }

    val availableRegions: List<String>
        get() {
            val storage = scatter?.storageType ?: MtkStorageType.EMMC
            return when (storage) {
                MtkStorageType.UFS -> listOf("UFS_LU0", "UFS_LU1", "UFS_LU2", "UFS_LU0_LU1")
                MtkStorageType.NAND -> listOf("NAND_BMT", "NAND_PAGE_SPARE", "NAND_PAGE_ONLY")
                else -> listOf("EMMC_USER", "EMMC_BOOT_1", "EMMC_BOOT_2", "EMMC_RPMB")
            }
        }
}
