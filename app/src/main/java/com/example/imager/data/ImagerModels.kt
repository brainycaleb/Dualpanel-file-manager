package com.example.imager.data

import android.hardware.usb.UsbDevice
import android.net.Uri
import com.example.data.BackendType
import com.example.data.FileNode
import com.example.data.StorageLocation

enum class OsFamily(val title: String, val badge: String) {
    WINDOWS_9X("Windows 95 / 98 / Me", "Win9x"),
    WINDOWS_NT_XP("Windows NT 4 / 2000 / XP / 2003", "WinXP"),
    WINDOWS_VISTA_8("Windows Vista / 7 / 8 / 8.1", "Win7/8"),
    WINDOWS_10("Windows 10", "Win10"),
    WINDOWS_11("Windows 11", "Win11"),
    DEBIAN_LINUX("Linux (Debian-Based)", "Debian"),
    GENERIC_IMG("Generic Bootable / Raw Image", "Raw")
}

enum class PartitionScheme(val label: String, val shortLabel: String, val description: String) {
    MBR("MBR (Legacy BIOS / CSM & Early UEFI)", "MBR", "Universal master boot record supporting BIOS/CSM, Windows 95–10, and Debian Legacy boot."),
    GPT("GPT (Modern UEFI Class 2/3)", "GPT", "GUID Partition Table required officially for Windows 11 UEFI Secure Boot and >2 TB drives.")
}

enum class TargetFileSystem(val label: String, val maxSingleFileBytes: Long, val description: String) {
    FAT16("FAT16", 2L * 1024L * 1024L * 1024L - 1L, "Legacy MS-DOS / Windows 95 RTM–OSR1 filesystem (≤ 2 GB volume & file limit)."),
    FAT32("FAT32", 4L * 1024L * 1024L * 1024L - 1L, "Universal UEFI ESP & Win95 OSR2 / 98 / Me / Windows 7–11 bootable FS (4 GiB - 1 max file)."),
    NTFS("NTFS", Long.MAX_VALUE, "Windows NT–11 native filesystem; supports install.wim > 4 GiB without splitting (legacy BIOS or UEFI NTFS driver)."),
    EXFAT("exFAT", Long.MAX_VALUE, "High-capacity flash FS (>4 GiB files); ideal for data/storage recovery format, not UEFI native boot."),
    ISOHYBRID_RAW("ISOHybrid Raw (Block-for-Block dd)", Long.MAX_VALUE, "Official Debian/Ubuntu/Kali/Mint method: writes ISO image starting at LBA 0 preserving signed hybrid MBR/GPT & ESP.")
}

enum class WriteStrategy(val label: String, val summary: String) {
    ISOHYBRID_RAW_DD("ISOHybrid Raw Write (dd)", "Writes raw ISO/IMG sectors directly from LBA 0. Official recommended method for all Debian-based Linux ISOs and .img files."),
    FILE_COPY_MBR_GPT("Partition + Format + Extract OS Files", "Creates clean MBR/GPT partition table, writes selected filesystem + VBR bootloader, and extracts all ISO/UDF/El Torito files.")
}

data class OfficialOsGuideProfile(
    val family: OsFamily,
    val eraLabel: String,
    val officialFileSystems: String,
    val recommendedFs: TargetFileSystem,
    val recommendedScheme: PartitionScheme,
    val recommendedStrategy: WriteStrategy,
    val firmwareTarget: String,
    val maxSingleFileCaveat: String,
    val provenViableNotes: String
)

object OsOfficialCatalog {
    val profiles: List<OfficialOsGuideProfile> = listOf(
        OfficialOsGuideProfile(
            family = OsFamily.WINDOWS_9X,
            eraLabel = "1995 – 2000 (DOS 7.x / Real-Mode Kernel)",
            officialFileSystems = "FAT16 (Win95 RTM/OSR1 ≤2 GB) • FAT32 LBA (Win95 OSR2 / 98 / 98 SE / Me)",
            recommendedFs = TargetFileSystem.FAT32,
            recommendedScheme = PartitionScheme.MBR,
            recommendedStrategy = WriteStrategy.FILE_COPY_MBR_GPT,
            firmwareTarget = "Legacy BIOS / INT 13h USB-HDD emulation (No UEFI)",
            maxSingleFileCaveat = "FAT16 max partition 2 GB; FAT32 max single file 4 GiB - 1 (all Win9x CABs fit well under 4 GB).",
            provenViableNotes = "Requires MBR active primary partition (0x80) with IO.SYS / MSDOS.SYS / COMMAND.COM or El Torito floppy boot image + WIN95/WIN98/WIN9X setup folder. Select FAT16 for original 1995/OSR1, FAT32 (0x0C LBA) for OSR2/98/Me."
        ),
        OfficialOsGuideProfile(
            family = OsFamily.WINDOWS_NT_XP,
            eraLabel = "1996 – 2006 (NT 4.0 / 2000 / XP / Server 2003)",
            officialFileSystems = "NTFS (0x07, Official Primary) • FAT32 LBA (0x0C, Supported Alternative)",
            recommendedFs = TargetFileSystem.NTFS,
            recommendedScheme = PartitionScheme.MBR,
            recommendedStrategy = WriteStrategy.FILE_COPY_MBR_GPT,
            firmwareTarget = "Legacy BIOS / CSM only (XP x86/x64 lacks UEFI Class 3 support)",
            maxSingleFileCaveat = "I386 / AMD64 files fit within FAT32 (<4 GB), but NTFS is Microsoft's official NT 5.x runtime FS and handles XP installations fastest.",
            provenViableNotes = "XP/2000 setup ISOs use El Torito No-Emulation boot and cannot simply be raw-dd'd to USB. Proven-viable method formats MBR Active (0x80) NTFS/FAT32, writes NTLDR/SETUPLDR VBR boot code, and extracts I386 + TXTSETUP.SIF."
        ),
        OfficialOsGuideProfile(
            family = OsFamily.WINDOWS_VISTA_8,
            eraLabel = "2007 – 2014 (Vista / Windows 7 / 8 / 8.1)",
            officialFileSystems = "FAT32 (UEFI x64 Official when install.wim ≤ 4 GiB) • NTFS (BIOS / >4 GiB WIM)",
            recommendedFs = TargetFileSystem.FAT32,
            recommendedScheme = PartitionScheme.MBR,
            recommendedStrategy = WriteStrategy.FILE_COPY_MBR_GPT,
            firmwareTarget = "Dual BIOS (BOOTMGR MBR) or UEFI x64 (Windows 7 SP1+ / 8 / 8.1 GPT FAT32)",
            maxSingleFileCaveat = "FAT32 cannot store files ≥ 4 GiB. Stock Vista/7/8 ISOs stay under 4 GiB; custom multi-edition Win7/8.1 ISOs >4 GiB require NTFS or WIM splitting (.swm).",
            provenViableNotes = "Microsoft uses UDF on Vista/7/8 ISOs. Note: Windows 7 x64 ISOs require /efi/boot/bootx64.efi alongside BOOTMGR for UEFI booting; Legacy BIOS systems work universally with MBR + NTFS/FAT32 + BOOTMGR VBR."
        ),
        OfficialOsGuideProfile(
            family = OsFamily.WINDOWS_10,
            eraLabel = "2015 – Present (Windows 10 NT 10.0)",
            officialFileSystems = "FAT32 (Official UEFI Media Creation Tool + split .swm) • NTFS (Single >4 GiB install.wim)",
            recommendedFs = TargetFileSystem.NTFS,
            recommendedScheme = PartitionScheme.GPT,
            recommendedStrategy = WriteStrategy.FILE_COPY_MBR_GPT,
            firmwareTarget = "UEFI x64/ARM64 (GPT) or Legacy BIOS/CSM (MBR)",
            maxSingleFileCaveat = "Modern Windows 10 ISOs contain sources/install.wim > 4 GiB (often 4.5–5.5 GiB), exceeding FAT32's 4 GiB limit.",
            provenViableNotes = "Official UEFI boot strictly mounts FAT32 ESPs out of the box unless firmware includes an NTFS DXE driver. When install.wim > 4 GiB, proven-viable USBs use either FAT32 with split install.swm chunks OR NTFS with UEFI:NTFS / motherboard NTFS support."
        ),
        OfficialOsGuideProfile(
            family = OsFamily.WINDOWS_11,
            eraLabel = "2021 – Present (Windows 11 21H2 – 24H2+)",
            officialFileSystems = "GPT + FAT32 (Official UEFI Secure Boot w/ WIM ≤4 GiB or .swm) • GPT + NTFS (>4 GiB install.wim)",
            recommendedFs = TargetFileSystem.NTFS,
            recommendedScheme = PartitionScheme.GPT,
            recommendedStrategy = WriteStrategy.FILE_COPY_MBR_GPT,
            firmwareTarget = "UEFI Class 3 (64-bit GPT required; Legacy BIOS unsupported officially; TPM 2.0 & Secure Boot)",
            maxSingleFileCaveat = "Windows 11 install.wim is ~4.7–6.2 GiB, strictly too large for a single unsplit FAT32 file.",
            provenViableNotes = "Imager reads the UDF Bridge inside Windows 11 ISOs directly, measures sources/install.wim, and warns if FAT32 would truncate it—recommending NTFS + GPT (or split .swm on FAT32 for strict Secure Boot UEFI)."
        ),
        OfficialOsGuideProfile(
            family = OsFamily.DEBIAN_LINUX,
            eraLabel = "Debian, Ubuntu, Linux Mint, Kali, Pop!_OS, MX Linux, Proxmox, Tails",
            officialFileSystems = "ISOHybrid Raw ISO-9660/RockRidge + Embedded EFI FAT ESP (Official) • FAT32 (Live Extract Fallback)",
            recommendedFs = TargetFileSystem.ISOHYBRID_RAW,
            recommendedScheme = PartitionScheme.GPT,
            recommendedStrategy = WriteStrategy.ISOHYBRID_RAW_DD,
            firmwareTarget = "Dual BIOS (ISOLINUX MBR) & UEFI x64/ARM64 (Embedded FAT ESP efi.img)",
            maxSingleFileCaveat = "ISOHybrid raw write ignores 4 GiB FAT limits completely. FAT32 live-extract mode hits the 4 GiB limit if casper/filesystem.squashfs ≥ 4 GiB.",
            provenViableNotes = "Per official Debian & Ubuntu documentation, ISOHybrid images must be written block-for-block from LBA 0 (dd mode). Extracting Debian/Kali installers onto FAT32 can break apt-cdrom volume detection during installation."
        )
    )

    fun forFamily(family: OsFamily): OfficialOsGuideProfile =
        profiles.firstOrNull { it.family == family } ?: profiles.last()
}

data class UsbDriveInfo(
    val usbDevice: UsbDevice,
    val deviceKey: String,
    val displayName: String,
    val vendorId: Int,
    val productId: Int,
    val hasPermission: Boolean,
    val inquiryVendor: String = "",
    val inquiryProduct: String = "",
    val inquiryRevision: String = "",
    val totalSectors: Long = 0L,
    val sectorSizeBytes: Int = 512,
    val isHardwareWriteProtected: Boolean = false,
    val unitReady: Boolean = false,
    val senseSummary: String = "",
    val usbSpeedLabel: String = "USB OTG",
    val maxLun: Int = 0,
    val scsiVersion: String = "SCSI-2 / SPC",
    val deviceTypeLabel: String = "Direct Access Block Device"
) {
    val totalBytes: Long get() = totalSectors * sectorSizeBytes.toLong()
}

data class OsIsoAnalysis(
    val sourceName: String,
    val localPath: String? = null,
    val resolvedCachePath: String? = null,
    val uri: Uri? = null,
    val sizeBytes: Long,
    val containerFormat: String, // "UDF Bridge + ISO-9660", "ISO-9660 + Joliet", "ISOHybrid MBR/GPT", "Raw IMG"
    val volumeLabel: String,
    val detectedFamily: OsFamily,
    val detectedEditionLabel: String,
    val hasIsoHybridBoot: Boolean,
    val hasUefiBoot: Boolean,
    val hasLegacyBiosBoot: Boolean,
    val elToritoBootImageOffsetLba: Long? = null,
    val elToritoBootImageBytes: Long = 0L,
    val fileCount: Int = 0,
    val largestEntryPath: String? = null,
    val largestEntryBytes: Long = 0L,
    val exceedsFat32FileLimit: Boolean = false,
    val recommendedScheme: PartitionScheme,
    val recommendedFs: TargetFileSystem,
    val recommendedStrategy: WriteStrategy,
    val compatibilityWarnings: List<String> = emptyList(),
    val sampleEntries: List<String> = emptyList()
)

enum class DriveHealthStatus(val label: String) {
    HEALTHY("Healthy & Ready"),
    REPAIRABLE_METADATA("Corrupt Partition / Boot Metadata (Repairable)"),
    BAD_SECTORS("Media Read/Bad Sectors Detected"),
    HARDWARE_WRITE_PROTECTED("Hardware / Firmware Write-Protected (Locked)"),
    UNUSABLE("Severe Controller / Medium Failure")
}

data class SectorProbeResult(
    val lba: Long,
    val zoneName: String,
    val readable: Boolean,
    val latencyMs: Long,
    val note: String
)

data class DriveDiagnosticReport(
    val driveLabel: String,
    val totalBytes: Long,
    val sectorSize: Int,
    val totalSectors: Long,
    val writeProtected: Boolean,
    val writeProtectSource: String,
    val hasMbrSignature: Boolean,
    val mbrSummary: String,
    val hasValidPrimaryGpt: Boolean,
    val hasValidBackupGpt: Boolean,
    val gptSummary: String,
    val detectedFileSystem: String,
    val hasDirtyBit: Boolean,
    val probes: List<SectorProbeResult>,
    val healthStatus: DriveHealthStatus,
    val recommendedRepairNote: String,
    val canSafeRepair: Boolean,
    val canDestructiveRepair: Boolean
)

enum class SafeRepairAction(val label: String, val detail: String) {
    REBUILD_MBR_SIGNATURE("Restore MBR Boot Signature (0x55AA)", "Writes 0x55AA at offset 510 and normalizes active/CHS bounds without touching data sectors."),
    SYNC_GPT_HEADERS("Sync / Rebuild GPT Header & CRC32", "Reconstructs damaged Primary GPT from intact Backup GPT (or Backup from Primary) and updates IEEE CRC32."),
    ATTEMPT_SW_UNLOCK("Attempt Software Write-Protect Unlock", "Sends USB Bulk-Only Reset + SCSI MODE SELECT unlock sequence. Cannot override physical NAND or switch locks."),
    CLEAR_DIRTY_FLAG("Clear Volume Dirty Bit", "Clears the Windows/FAT32 dirty shutdown flag in the boot sector without formatting user files.")
}

enum class DestructiveRepairAction(val label: String, val detail: String) {
    WIPE_PT_AND_REFORMAT("Clean Partition Table + Reformat", "Zeroes LBA 0–34 & backup GPT, builds fresh MBR or GPT, and formats a clean filesystem."),
    SURFACE_WIPE_ZEROS("Destructive Surface Zero-Fill + Bad Sector Map", "Writes zeros across test/full regions to test flash NAND retention and remap wear-out failures, then reformats.")
}

enum class RecoverCategory(val label: String) {
    ALL("All"),
    CATALOG("FS Catalog"),
    IMAGES("Images"),
    DOCUMENTS("Docs"),
    ARCHIVES("Archives"),
    MEDIA("Media")
}

data class RecoverableFileCandidate(
    val id: String,
    val fileName: String,
    val extension: String,
    val sizeBytes: Long,
    val startOffsetBytes: Long,
    val recoverySource: String, // e.g., "FAT32 Catalog", "Deleted FAT Entry", "Raw Signature Carve"
    val isDeletedOrOrphan: Boolean,
    val category: RecoverCategory,
    val clusterChain: List<Long> = emptyList(),
    val clusterSizeBytes: Int = 0,
    val dataRegionOffsetBytes: Long = 0L,
    val selected: Boolean = true
)

enum class ImagerTab(val label: String) {
    WRITE("Write OS"),
    GUIDE("OS Guide"),
    REPAIR("Repair USB"),
    RECOVER("Recover Files")
}

enum class ImagerLogKind { INFO, PROGRESS, SUCCESS, WARN, ERROR }

data class ImagerLogLine(
    val id: Long,
    val timestamp: String,
    val message: String,
    val kind: ImagerLogKind
)

data class ImagerPickerData(
    val locations: List<StorageLocation>,
    val showHiddenDefault: Boolean,
    val rootEnabled: Boolean
)

enum class ImagerPickerMode {
    SOURCE_OS_IMAGE,
    DAMAGED_IMG_FOR_RECOVERY,
    RESCUE_OUTPUT_FOLDER
}

data class ImagerUiState(
    val activeTab: ImagerTab = ImagerTab.WRITE,
    val attachedDrives: List<UsbDriveInfo> = emptyList(),
    val selectedDriveKey: String? = null,
    val useLocalOutputImg: Boolean = false,
    val localOutputImgName: String = "imager_bootable_output.img",
    val sourceAnalysis: OsIsoAnalysis? = null,
    val selectedStrategy: WriteStrategy = WriteStrategy.ISOHYBRID_RAW_DD,
    val selectedScheme: PartitionScheme = PartitionScheme.GPT,
    val selectedFs: TargetFileSystem = TargetFileSystem.FAT32,
    val volumeLabel: String = "IMAGER_USB",
    val verifyAfterWrite: Boolean = true,
    val isBusy: Boolean = false,
    val busyTitle: String = "",
    val progressFraction: Float = 0f,
    val progressBytesDone: Long = 0L,
    val progressBytesTotal: Long = 0L,
    val speedMbps: Float = 0f,
    val diagnosticReport: DriveDiagnosticReport? = null,
    val repairCannotUnlockFallback: Boolean = false,
    val damagedImgPath: String? = null,
    val damagedImgName: String? = null,
    val recoveredFiles: List<RecoverableFileCandidate> = emptyList(),
    val recoveryCategoryFilter: RecoverCategory = RecoverCategory.ALL,
    val recoveryLastBadSectors: Int = 0,
    val recoveryScannedPercent: Float = 0f,
    val showWriteConfirmDialog: Boolean = false,
    val pendingSafeRepair: SafeRepairAction? = null,
    val pendingDestructiveRepair: DestructiveRepairAction? = null,
    val destructiveFormatFs: TargetFileSystem = TargetFileSystem.FAT32,
    val destructiveFormatScheme: PartitionScheme = PartitionScheme.MBR,
    val logs: List<ImagerLogLine> = emptyList(),
    val showLogsSheet: Boolean = false,
    val pickerMode: ImagerPickerMode? = null,
    val hasDismissedSafetyNotice: Boolean = false,
    val lastExtractedDir: String? = null,
    val lastExtractedCount: Int = 0
) {
    val selectedDrive: UsbDriveInfo?
        get() = attachedDrives.firstOrNull { it.deviceKey == selectedDriveKey } ?: attachedDrives.firstOrNull()
}
