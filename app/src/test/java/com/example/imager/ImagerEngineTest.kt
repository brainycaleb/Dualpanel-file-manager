package com.example.imager

import com.example.data.PaneVaultMode
import com.example.imager.data.DestructiveRepairAction
import com.example.imager.data.DiskFormatEngine
import com.example.imager.data.DriveHealthStatus
import com.example.imager.data.DriveRecoveryEngine
import com.example.imager.data.DriveRepairEngine
import com.example.imager.data.FileBlockDevice
import com.example.imager.data.OsFamily
import com.example.imager.data.OsIsoAnalyzer
import com.example.imager.data.PartitionScheme
import com.example.imager.data.SafeRepairAction
import com.example.imager.data.TargetFileSystem
import com.example.imager.data.WriteStrategy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.StandardCharsets
import kotlin.io.path.createTempDirectory

class ImagerEngineTest {

    @Test
    fun verifyWorkstationModeGateForImager() {
        assertFalse(PaneVaultMode.EVERYDAY.allowsImager())
        assertFalse(PaneVaultMode.POWER_USER.allowsImager())
        assertTrue(PaneVaultMode.WORKSTATION.allowsImager())
    }

    @Test
    fun verifyOsIsoDetectionAcrossWindowsErasAndDebian() {
        val dir = createTempDirectory("imager_iso_test").toFile()
        try {
            // 1. Debian ISOHybrid image (ISO-9660 + MBR + ISOLINUX tag)
            val debianIso = buildSyntheticIso(
                out = File(dir, "debian-12.5-amd64.iso"),
                label = "DEBIAN 12",
                withIsoHybrid = true,
                files = mapOf(".disk/info" to "Debian GNU/Linux 12".toByteArray(), "live/filesystem.squashfs" to ByteArray(512))
            )
            val debAnalysis = OsIsoAnalyzer.analyzeLocalFile(debianIso)
            assertEquals(OsFamily.DEBIAN_LINUX, debAnalysis.detectedFamily)
            assertEquals(WriteStrategy.ISOHYBRID_RAW_DD, debAnalysis.recommendedStrategy)
            assertEquals(TargetFileSystem.ISOHYBRID_RAW, debAnalysis.recommendedFs)
            assertTrue(debAnalysis.hasIsoHybridBoot)

            // 2. Windows XP (NT 5.1) image
            val xpIso = buildSyntheticIso(
                out = File(dir, "winxp_sp3_x86.iso"),
                label = "GRTMPVOL_EN",
                withIsoHybrid = false,
                files = mapOf("I386/TXTSETUP.SIF" to "SetupData".toByteArray(), "WIN51IP" to ByteArray(16))
            )
            val xpAnalysis = OsIsoAnalyzer.analyzeLocalFile(xpIso)
            assertEquals(OsFamily.WINDOWS_NT_XP, xpAnalysis.detectedFamily)
            assertEquals(PartitionScheme.MBR, xpAnalysis.recommendedScheme)
            assertEquals(TargetFileSystem.NTFS, xpAnalysis.recommendedFs)

            // 3. Windows 98 SE image
            val win98Iso = buildSyntheticIso(
                out = File(dir, "win98se.iso"),
                label = "WIN98SE",
                withIsoHybrid = false,
                files = mapOf("WIN98/SETUP.EXE" to ByteArray(128), "IO.SYS" to ByteArray(64))
            )
            val w98Analysis = OsIsoAnalyzer.analyzeLocalFile(win98Iso)
            assertEquals(OsFamily.WINDOWS_9X, w98Analysis.detectedFamily)
            assertEquals(PartitionScheme.MBR, w98Analysis.recommendedScheme)
            assertEquals(TargetFileSystem.FAT32, w98Analysis.recommendedFs)

            // 4. Windows 11 image
            val win11Iso = buildSyntheticIso(
                out = File(dir, "Win11_24H2_x64.iso"),
                label = "CCCOMA_X64FRE",
                withIsoHybrid = false,
                files = mapOf(
                    "sources/install.wim" to ByteArray(1024),
                    "sources/boot.wim" to ByteArray(512),
                    "efi/boot/bootx64.efi" to ByteArray(256)
                )
            )
            val w11Analysis = OsIsoAnalyzer.analyzeLocalFile(win11Iso)
            assertEquals(OsFamily.WINDOWS_11, w11Analysis.detectedFamily)
            assertEquals(PartitionScheme.GPT, w11Analysis.recommendedScheme)
            assertTrue(w11Analysis.hasUefiBoot)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun verifyGptDiagnosticsAndNonDestructivePrimaryGptSafeRepair() {
        val dir = createTempDirectory("imager_gpt_repair").toFile()
        try {
            val diskImg = File(dir, "usb_disk.img")
            diskImg.writeBytes(ByteArray(16 * 1024 * 1024)) // 16 MiB virtual USB flash

            FileBlockDevice(diskImg, isReadOnly = false).use { dev ->
                DiskFormatEngine.formatCleanPartitionOnly(dev, PartitionScheme.GPT, TargetFileSystem.FAT32, "MYUSB")
                val healthy = DriveRepairEngine.diagnoseDrive(dev) { _, _ -> }
                assertEquals(DriveHealthStatus.HEALTHY, healthy.healthStatus)
                assertTrue(healthy.hasValidPrimaryGpt)
                assertTrue(healthy.hasValidBackupGpt)

                // Corrupt Primary GPT Header at LBA 1
                dev.writeSectors(1L, ByteArray(512))
                val broken = DriveRepairEngine.diagnoseDrive(dev) { _, _ -> }
                assertEquals(DriveHealthStatus.REPAIRABLE_METADATA, broken.healthStatus)
                assertFalse(broken.hasValidPrimaryGpt)
                assertTrue(broken.hasValidBackupGpt)

                // Perform Safe Repair restoring Primary GPT from Backup GPT
                val repaired = DriveRepairEngine.performSafeRepair(dev, SafeRepairAction.SYNC_GPT_HEADERS, broken) { _, _ -> }
                assertTrue(repaired)

                val afterRepair = DriveRepairEngine.diagnoseDrive(dev) { _, _ -> }
                assertEquals(DriveHealthStatus.HEALTHY, afterRepair.healthStatus)
                assertTrue(afterRepair.hasValidPrimaryGpt)
                assertTrue(afterRepair.hasValidBackupGpt)
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun verifyWriteProtectedDriveBlocksRepairAndSucceedsWithReadOnlyFileRecovery() {
        val dir = createTempDirectory("imager_wp_recover").toFile()
        try {
            val diskImg = File(dir, "locked_damaged_usb.img")
            val raw = ByteArray(4 * 1024 * 1024)

            // Embed a JPEG file at sector 100 (offset 51200) and PDF at sector 200 (offset 102400)
            val jpegPayload = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10) +
                ByteArray(600) { 0x42 } + byteArrayOf(0xFF.toByte(), 0xD9.toByte())
            System.arraycopy(jpegPayload, 0, raw, 100 * 512, jpegPayload.size)

            val pdfPayload = "%PDF-1.7\n1 0 obj\n<<>>\nendobj\n%%EOF".toByteArray(StandardCharsets.US_ASCII)
            System.arraycopy(pdfPayload, 0, raw, 200 * 512, pdfPayload.size)
            diskImg.writeBytes(raw)

            // Open with Read-Only Write-Protect AND bad sector at LBA 50
            FileBlockDevice(
                file = diskImg,
                isReadOnly = true,
                simulatedBadSectors = setOf(50L)
            ).use { roDev ->
                val report = DriveRepairEngine.diagnoseDrive(roDev) { _, _ -> }
                assertTrue(report.writeProtected)
                assertEquals(DriveHealthStatus.HARDWARE_WRITE_PROTECTED, report.healthStatus)

                // Safe & Destructive repair cannot write to locked drive
                val unlockOk = DriveRepairEngine.performSafeRepair(roDev, SafeRepairAction.ATTEMPT_SW_UNLOCK, report) { _, _ -> }
                assertFalse(unlockOk)
                val destOk = DriveRepairEngine.performDestructiveRepair(
                    dev = roDev,
                    action = DestructiveRepairAction.WIPE_PT_AND_REFORMAT,
                    scheme = PartitionScheme.MBR,
                    fs = TargetFileSystem.FAT32,
                    volumeLabel = "FAIL",
                    onProgress = { _, _, _ -> },
                    onLog = { _, _ -> }
                )
                assertFalse(destOk)

                // File Recovery STILL works purely Read-Only while skipping bad sector LBA 50!
                val scan = DriveRecoveryEngine.scanRecoverableFiles(roDev, onProgress = { _, _ -> }, onLog = { _, _ -> })
                assertTrue(scan.badSectorsSkipped >= 1)
                assertTrue(scan.candidates.any { it.extension == "jpg" })
                assertTrue(scan.candidates.any { it.extension == "pdf" })

                val recoverDir = File(dir, "rescued")
                val extractedCount = DriveRecoveryEngine.extractRecoveredFiles(
                    dev = roDev,
                    files = scan.candidates,
                    destDir = recoverDir,
                    onProgress = { _, _, _ -> },
                    onLog = { _, _ -> }
                )
                assertEquals(scan.candidates.size, extractedCount)
                val jpgFile = recoverDir.listFiles()?.firstOrNull { it.extension == "jpg" }
                assertTrue(jpgFile != null && jpgFile.length() == jpegPayload.size.toLong())
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun buildSyntheticIso(
        out: File,
        label: String,
        withIsoHybrid: Boolean,
        files: Map<String, ByteArray>
    ): File {
        // Minimal valid ISO-9660 image with PVD at LBA 16 and root/subdir records
        val sector = 2048
        val dirSecLba = 18
        val subDirs = files.keys.filter { it.contains('/') }.map { it.substringBefore('/') }.distinct()
        var nextLba = 20

        val totalSectors = 64
        val img = ByteArray(totalSectors * sector)

        if (withIsoHybrid) {
            "ISOLINUX".toByteArray(StandardCharsets.US_ASCII).copyInto(img, 64)
            img[446 + 4] = 0x17
            img[510] = 0x55
            img[511] = 0xAA.toByte()
        }

        // PVD at LBA 16
        val pvdOff = 16 * sector
        img[pvdOff] = 1
        "CD001".toByteArray(StandardCharsets.US_ASCII).copyInto(img, pvdOff + 1)
        img[pvdOff + 6] = 1
        label.padEnd(32, ' ').take(32).toByteArray(StandardCharsets.US_ASCII).copyInto(img, pvdOff + 40)
        // Root dir record in PVD at +156
        writeIsoRec(img, pvdOff + 156, dirSecLba, sector, isDir = true, name = "\u0000")

        // Terminator at LBA 17
        img[17 * sector] = 255.toByte()
        "CD001".toByteArray(StandardCharsets.US_ASCII).copyInto(img, 17 * sector + 1)

        var rootPos = dirSecLba * sector
        // Root files (non-nested)
        for ((path, data) in files) {
            if (!path.contains('/')) {
                val dataLba = nextLba++
                System.arraycopy(data, 0, img, dataLba * sector, minOf(data.size, sector))
                rootPos += writeIsoRec(img, rootPos, dataLba, data.size, isDir = false, name = "$path;1")
            }
        }
        // Subdirectories
        for (sub in subDirs) {
            val subDirLba = nextLba++
            rootPos += writeIsoRec(img, rootPos, subDirLba, sector, isDir = true, name = sub)
            var subPos = subDirLba * sector
            for ((path, data) in files) {
                if (path.startsWith("$sub/")) {
                    val leaf = path.substringAfter('/')
                    val dataLba = nextLba++
                    System.arraycopy(data, 0, img, dataLba * sector, minOf(data.size, sector))
                    subPos += writeIsoRec(img, subPos, dataLba, data.size, isDir = false, name = "$leaf;1")
                }
            }
        }

        out.writeBytes(img)
        return out
    }

    private fun writeIsoRec(buf: ByteArray, off: Int, lba: Int, size: Int, isDir: Boolean, name: String): Int {
        val nameBytes = name.toByteArray(StandardCharsets.US_ASCII)
        val recLen = ((33 + nameBytes.size + 1) / 2) * 2
        buf[off] = recLen.toByte()
        putLe32(buf, off + 2, lba)
        putLe32(buf, off + 10, size)
        buf[off + 25] = if (isDir) 0x02 else 0x00
        buf[off + 32] = nameBytes.size.toByte()
        System.arraycopy(nameBytes, 0, buf, off + 33, nameBytes.size)
        return recLen
    }

    private fun putLe32(b: ByteArray, o: Int, v: Int) {
        b[o] = (v and 0xFF).toByte()
        b[o + 1] = ((v ushr 8) and 0xFF).toByte()
        b[o + 2] = ((v ushr 16) and 0xFF).toByte()
        b[o + 3] = ((v ushr 24) and 0xFF).toByte()
    }
}
