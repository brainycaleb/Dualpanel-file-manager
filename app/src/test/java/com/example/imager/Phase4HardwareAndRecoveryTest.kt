package com.example.imager

import android.hardware.usb.UsbDevice
import com.example.MainActivity
import com.example.imager.data.DriveRecoveryEngine
import com.example.imager.data.FileBlockDevice
import com.example.imager.data.RecoverCategory
import com.example.imager.data.UsbDriveInfo
import com.example.imager.data.UsbMassStorageEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase4HardwareAndRecoveryTest {

    @Test
    fun testExFatIntactAndDeletedCatalogRecovery() {
        val dir = createTempDirectory("imager_exfat_test").toFile()
        try {
            val diskFile = File(dir, "exfat_drive.img")
            val totalBytes = 1024 * 1024L // 1 MiB virtual drive
            RandomAccessFile(diskFile, "rw").use { raf ->
                raf.setLength(totalBytes)

                // Write exFAT VBR at sector 0
                val vbr = ByteArray(512)
                vbr[0] = 0xEB.toByte(); vbr[1] = 0x76.toByte(); vbr[2] = 0x90.toByte() // JMP
                System.arraycopy("EXFAT   ".toByteArray(StandardCharsets.US_ASCII), 0, vbr, 3, 8) // OEM Name
                // byte 108: BytesPerSectorShift = 9 (512 bytes)
                vbr[108] = 9
                // byte 109: SectorsPerClusterShift = 1 (2 sectors = 1024 bytes per cluster)
                vbr[109] = 1
                // ClusterHeapOffset at byte 88 = 32 sectors
                ByteBuffer.wrap(vbr, 88, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(32)
                // FirstClusterOfRootDir at byte 96 = 2
                ByteBuffer.wrap(vbr, 96, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(2)

                raf.seek(0)
                raf.write(vbr)

                // Root Dir is at cluster 2 -> sector 32 + (2-2)*2 = sector 32
                val rootDirOffset = 32L * 512L
                raf.seek(rootDirOffset)

                // 1. Active File Entry: "report.pdf" (Cluster 3, Length 2048)
                val activeFileEntry = buildExFatFileEntrySet(
                    fileName = "report.pdf",
                    isDeleted = false,
                    firstCluster = 3,
                    dataLength = 2048L
                )
                raf.write(activeFileEntry)

                // 2. Deleted File Entry: "secret_plan.jpg" (Cluster 4, Length 4096)
                val deletedFileEntry = buildExFatFileEntrySet(
                    fileName = "secret_plan.jpg",
                    isDeleted = true,
                    firstCluster = 4,
                    dataLength = 4096L
                )
                raf.write(deletedFileEntry)
            }

            val dev = FileBlockDevice(diskFile, isReadOnly = true, deviceLabel = "exFAT Disk")
            val summary = DriveRecoveryEngine.scanRecoverableFiles(dev, fullCapacityScan = true, onProgress = { _, _ -> }, onLog = { _, _ -> })

            assertEquals(2, summary.candidates.size)

            val active = summary.candidates.firstOrNull { it.fileName == "report.pdf" }
            assertNotNull(active)
            assertFalse(active!!.isDeletedOrOrphan)
            assertEquals("exFAT Catalog", active.recoverySource)
            assertEquals("pdf", active.extension)
            assertEquals(2048L, active.sizeBytes)
            assertEquals(RecoverCategory.DOCUMENTS, active.category)

            val deleted = summary.candidates.firstOrNull { it.fileName == "_secret_plan.jpg" || it.fileName == "secret_plan.jpg" }
            assertNotNull(deleted)
            assertTrue(deleted!!.isDeletedOrOrphan)
            assertEquals("Deleted exFAT Entry", deleted.recoverySource)
            assertEquals("jpg", deleted.extension)
            assertEquals(4096L, deleted.sizeBytes)
            assertEquals(RecoverCategory.IMAGES, deleted.category)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun testNtfsMftIntactAndDeletedRecordRecovery() {
        val dir = createTempDirectory("imager_ntfs_test").toFile()
        try {
            val diskFile = File(dir, "ntfs_drive.img")
            val totalBytes = 2 * 1024 * 1024L // 2 MiB virtual drive
            RandomAccessFile(diskFile, "rw").use { raf ->
                raf.setLength(totalBytes)

                // Write NTFS Boot Sector at LBA 0
                val bpb = ByteArray(512)
                System.arraycopy("NTFS    ".toByteArray(StandardCharsets.US_ASCII), 0, bpb, 3, 8)
                // Bytes per sector at offset 11 = 512
                ByteBuffer.wrap(bpb, 11, 2).order(ByteOrder.LITTLE_ENDIAN).putShort(512.toShort())
                // Sectors per cluster at offset 13 = 8 (4096 bytes)
                bpb[13] = 8
                // MFT cluster at offset 48 = 4 (LBA = 4 * 8 = 32)
                ByteBuffer.wrap(bpb, 48, 8).order(ByteOrder.LITTLE_ENDIAN).putLong(4L)
                // Clusters per MFT record at offset 64: -10 -> 2^10 = 1024 bytes
                bpb[64] = (-10).toByte()

                raf.seek(0)
                raf.write(bpb)

                // MFT starts at LBA 32 (Offset 32 * 512 = 16384)
                val mftOffset = 32L * 512L
                raf.seek(mftOffset)

                // Record 0: Active file "budget.xlsx" (resident data, 1500 bytes)
                val activeRec = buildNtfsMftRecord(
                    fileName = "budget.xlsx",
                    isAllocated = true,
                    dataSize = 1500L,
                    resident = true,
                    dataCluster = 0L
                )
                raf.write(activeRec)

                // Record 1: Deleted file "deleted_memo.txt" (non-resident data, cluster 12, 4096 bytes)
                val deletedRec = buildNtfsMftRecord(
                    fileName = "deleted_memo.txt",
                    isAllocated = false,
                    dataSize = 4096L,
                    resident = false,
                    dataCluster = 12L
                )
                raf.write(deletedRec)
            }

            val dev = FileBlockDevice(diskFile, isReadOnly = true, deviceLabel = "NTFS Disk")
            val summary = DriveRecoveryEngine.scanRecoverableFiles(dev, fullCapacityScan = true, onProgress = { _, _ -> }, onLog = { _, _ -> })

            assertEquals(2, summary.candidates.size)

            val active = summary.candidates.firstOrNull { it.fileName == "budget.xlsx" }
            assertNotNull(active)
            assertFalse(active!!.isDeletedOrOrphan)
            assertEquals("NTFS MFT Catalog", active.recoverySource)
            assertEquals("xlsx", active.extension)
            assertEquals(1500L, active.sizeBytes)

            val deleted = summary.candidates.firstOrNull { it.fileName == "_deleted_memo.txt" || it.fileName == "deleted_memo.txt" }
            assertNotNull(deleted)
            assertTrue(deleted!!.isDeletedOrOrphan)
            assertEquals("Deleted NTFS MFT Record", deleted.recoverySource)
            assertEquals("txt", deleted.extension)
            assertEquals(4096L, deleted.sizeBytes)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun testExt4SuperblockDetection() {
        val dir = createTempDirectory("imager_ext4_test").toFile()
        try {
            val diskFile = File(dir, "ext4_drive.img")
            val totalBytes = 1024 * 1024L
            RandomAccessFile(diskFile, "rw").use { raf ->
                raf.setLength(totalBytes)

                // ext4 superblock is located at byte offset 1024 (LBA 2)
                val sb = ByteArray(1024)
                // Magic at offset 56: 0xEF53
                ByteBuffer.wrap(sb, 56, 2).order(ByteOrder.LITTLE_ENDIAN).putShort(0xEF53.toShort())
                // Block size shift at offset 24: 2 (1024 << 2 = 4096)
                ByteBuffer.wrap(sb, 24, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(2)
                // Volume name at offset 120 (16 bytes)
                System.arraycopy("Debian_Linux".toByteArray(StandardCharsets.US_ASCII), 0, sb, 120, 12)

                raf.seek(1024L)
                raf.write(sb)
            }

            val dev = FileBlockDevice(diskFile, isReadOnly = true, deviceLabel = "ext4 Disk")
            val summary = DriveRecoveryEngine.scanRecoverableFiles(dev, fullCapacityScan = true, onProgress = { _, _ -> }, onLog = { _, _ -> })

            val ext4Candidate = summary.candidates.firstOrNull { it.extension == "ext4" }
            assertNotNull(ext4Candidate)
            assertEquals("ext4 Superblock (Magic 0xEF53)", ext4Candidate!!.recoverySource)
            assertTrue(ext4Candidate.fileName.contains("Debian_Linux"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun testFullCapacityScanVsFastScanBehavior() {
        val dir = createTempDirectory("imager_full_cap_test").toFile()
        try {
            val diskFile = File(dir, "large_sparse_drive.img")
            // Create 200 MiB virtual drive (fast scan caps at 128 MiB)
            val totalBytes = 200 * 1024 * 1024L
            RandomAccessFile(diskFile, "rw").use { raf ->
                raf.setLength(totalBytes)
                // Place a JPEG signature at 150 MiB (LBA = 150 * 1024 * 1024 / 512 = 307200)
                val jpegOffset = 150L * 1024L * 1024L
                raf.seek(jpegOffset)
                // JPEG header: FF D8 FF E0 ... and footer FF D9
                val jpeg = ByteArray(1024)
                jpeg[0] = 0xFF.toByte(); jpeg[1] = 0xD8.toByte(); jpeg[2] = 0xFF.toByte(); jpeg[3] = 0xE0.toByte()
                jpeg[1022] = 0xFF.toByte(); jpeg[1023] = 0xD9.toByte()
                raf.write(jpeg)
            }

            val dev = FileBlockDevice(diskFile, isReadOnly = true, deviceLabel = "Sparse Drive")

            // 1. Fast Scan (128 MiB cap) - should NOT find file beyond 128 MiB
            val fastSummary = DriveRecoveryEngine.scanRecoverableFiles(dev, fullCapacityScan = false, onProgress = { _, _ -> }, onLog = { _, _ -> })
            val foundInFast = fastSummary.candidates.any { it.startOffsetBytes == 150L * 1024L * 1024L }
            assertFalse(foundInFast)

            // 2. Full Capacity Scan - MUST scan up to 200 MiB and find the file!
            val fullSummary = DriveRecoveryEngine.scanRecoverableFiles(dev, fullCapacityScan = true, onProgress = { _, _ -> }, onLog = { _, _ -> })
            val foundInFull = fullSummary.candidates.firstOrNull { it.startOffsetBytes == 150L * 1024L * 1024L }
            assertNotNull(foundInFull)
            assertEquals("jpg", foundInFull!!.extension)
            assertEquals(RecoverCategory.IMAGES, foundInFull.category)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun testUsbHardwareTelemetryAndSpeedClassification() {
        assertEquals("USB 3.x SuperSpeed (5+ Gbps)", UsbMassStorageEngine.classifyUsbSpeed(1024))
        assertEquals("USB 2.0 High-Speed (480 Mbps)", UsbMassStorageEngine.classifyUsbSpeed(512))
        assertEquals("USB 1.1 Full-Speed (12 Mbps)", UsbMassStorageEngine.classifyUsbSpeed(64))

        val mockDevice = Shadow.newInstanceOf(UsbDevice::class.java)
        val mockUsbInfo = UsbDriveInfo(
            usbDevice = mockDevice,
            deviceKey = "1234:5678:1",
            displayName = "SanDisk Ultra 3.0",
            vendorId = 0x0781,
            productId = 0x5581,
            hasPermission = true,
            usbSpeedLabel = "USB 3.x SuperSpeed (5+ Gbps)",
            maxLun = 0,
            scsiVersion = "SPC-4",
            deviceTypeLabel = "Direct-access block device (SBC)"
        )

        assertEquals("USB 3.x SuperSpeed (5+ Gbps)", mockUsbInfo.usbSpeedLabel)
        assertEquals(0, mockUsbInfo.maxLun)
        assertEquals("SPC-4", mockUsbInfo.scsiVersion)
        assertEquals("Direct-access block device (SBC)", mockUsbInfo.deviceTypeLabel)
    }

    @Test
    fun testCrossModuleNavigationIntentConstants() {
        assertEquals("com.example.NAVIGATE_PATH", MainActivity.EXTRA_NAVIGATE_PATH)
        assertEquals("com.example.NAVIGATE_LABEL", MainActivity.EXTRA_NAVIGATE_LABEL)
        assertEquals("com.example.OPEN_HEX_PATH", MainActivity.EXTRA_OPEN_HEX_PATH)
    }

    // ---- Synthetic Filesystem Helpers ----

    private fun buildExFatFileEntrySet(
        fileName: String,
        isDeleted: Boolean,
        firstCluster: Int,
        dataLength: Long
    ): ByteArray {
        val out = ByteArray(32 * 3) // 1 file + 1 stream + 1 filename entry
        val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)

        // Entry 0: File Directory Entry (0x85 active, 0x05 deleted)
        out[0] = if (isDeleted) 0x05 else 0x85.toByte()
        out[1] = 2 // SecondaryCount (stream + filename)
        bb.position(4)
        bb.putShort(0x20.toShort()) // FileAttributes (Archive)

        // Entry 1: Stream Extension Entry (0xC0 active, 0x40 deleted)
        val sOff = 32
        out[sOff] = if (isDeleted) 0x40 else 0xC0.toByte()
        out[sOff + 1] = 0x01 // GeneralSecondaryFlags (NoFatChain)
        out[sOff + 3] = fileName.length.toByte()
        bb.position(sOff + 20)
        bb.putInt(firstCluster)
        bb.putLong(dataLength)

        // Entry 2: File Name Directory Entry (0xC1 active, 0x41 deleted)
        val nOff = 64
        out[nOff] = if (isDeleted) 0x41 else 0xC1.toByte()
        for (i in fileName.indices) {
            bb.position(nOff + 2 + i * 2)
            bb.putChar(fileName[i])
        }

        return out
    }

    private fun buildNtfsMftRecord(
        fileName: String,
        isAllocated: Boolean,
        dataSize: Long,
        resident: Boolean,
        dataCluster: Long
    ): ByteArray {
        val rec = ByteArray(1024)
        val bb = ByteBuffer.wrap(rec).order(ByteOrder.LITTLE_ENDIAN)

        // Magic "FILE"
        System.arraycopy("FILE".toByteArray(StandardCharsets.US_ASCII), 0, rec, 0, 4)
        // Offset to update sequence = 48
        bb.position(4)
        bb.putShort(48.toShort())
        // Size of update sequence = 3
        bb.putShort(3.toShort())
        // First attribute offset = 56
        bb.position(20)
        bb.putShort(56.toShort())
        // Flags: 0x0001 (in-use), 0x0000 (deleted)
        bb.putShort(if (isAllocated) 1.toShort() else 0.toShort())

        // Attribute 1: $FILE_NAME (0x30) starting at offset 56
        var attrOff = 56
        bb.position(attrOff)
        bb.putInt(0x30) // Type
        val fnAttrLen = (24 + 66 + fileName.length * 2 + 7) and 7.inv()
        bb.putInt(fnAttrLen) // Length
        rec[attrOff + 8] = 0 // Resident
        bb.position(attrOff + 20)
        bb.putShort(24.toShort()) // Content offset
        // Content: offset 56 + 24 = 80
        val contentOff = attrOff + 24
        rec[contentOff + 64] = fileName.length.toByte() // Name characters
        rec[contentOff + 65] = 1 // POSIX namespace
        for (i in fileName.indices) {
            bb.position(contentOff + 66 + i * 2)
            bb.putChar(fileName[i])
        }

        // Attribute 2: $DATA (0x80) starting at offset 56 + 96 = 152
        attrOff += fnAttrLen
        bb.position(attrOff)
        bb.putInt(0x80) // Type
        val dataAttrLen = 120
        bb.putInt(dataAttrLen)
        rec[attrOff + 8] = if (resident) 0 else 1 // Non-resident flag
        rec[attrOff + 9] = 0 // Unnamed data stream

        if (resident) {
            bb.position(attrOff + 16)
            bb.putInt(dataSize.toInt()) // Resident size
            bb.putShort(24.toShort()) // Content offset
        } else {
            bb.position(attrOff + 32)
            bb.putShort(64.toShort()) // Run list offset
            bb.position(attrOff + 48)
            bb.putLong(dataSize) // Real data size

            // Encode data run: cluster count 1, cluster offset dataCluster
            val runOff = attrOff + 64
            rec[runOff] = 0x21 // 1 byte length, 2 bytes offset
            rec[runOff + 1] = 1 // 1 cluster length
            bb.position(runOff + 2)
            bb.putShort(dataCluster.toShort())
            rec[runOff + 4] = 0 // End of run list
        }

        // End of attributes marker 0xFFFFFFFF
        bb.position(attrOff + dataAttrLen)
        bb.putInt(0xFFFFFFFF.toInt())

        return rec
    }
}
