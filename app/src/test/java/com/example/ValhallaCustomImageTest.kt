package com.example

import com.example.valhalla.data.FirmwareEntry
import com.example.valhalla.data.FirmwarePackageParser
import com.example.valhalla.data.OdinSlotType
import com.example.valhalla.data.PitEntry
import com.example.valhalla.data.PitTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ValhallaCustomImageTest {

    private fun samplePit(): PitTable = PitTable(
        sourceLabel = "test.pit",
        entryCount = 6,
        entries = listOf(
            PitEntry(0, 0, 2, 10, 0, 0, 0, 1000, 0, 0, "BOOT", "boot.img", ""),
            PitEntry(1, 0, 2, 11, 0, 0, 0, 1000, 0, 0, "INIT_BOOT", "init_boot.img", ""),
            PitEntry(2, 0, 2, 12, 0, 0, 0, 1000, 0, 0, "RECOVERY", "recovery.img", ""),
            PitEntry(3, 0, 2, 13, 0, 0, 0, 1000, 0, 0, "VBMETA", "vbmeta.img", ""),
            PitEntry(4, 0, 2, 14, 0, 0, 0, 1000, 0, 0, "DTBO", "dtbo.img", ""),
            PitEntry(5, 1, 2, 15, 0, 0, 0, 1000, 0, 0, "RADIO", "modem.bin", "")
        ),
        rawBytes = ByteArray(0)
    )

    @Test
    fun detectsCustomImagesAndArchives() {
        assertEquals(OdinSlotType.AP, FirmwarePackageParser.detectSlotFromFilename("twrp-3.7.0_12-0-a52q.img"))
        assertEquals(OdinSlotType.AP, FirmwarePackageParser.detectSlotFromFilename("OrangeFox-R11.1.tar"))
        assertEquals(OdinSlotType.AP, FirmwarePackageParser.detectSlotFromFilename("magisk_patched-27000_abc.tar"))
        assertEquals(OdinSlotType.AP, FirmwarePackageParser.detectSlotFromFilename("vbmeta_disabled.img"))
        assertEquals(OdinSlotType.AP, FirmwarePackageParser.detectSlotFromFilename("init_boot.img.lz4"))
        assertEquals(OdinSlotType.CP, FirmwarePackageParser.detectSlotFromFilename("modem.bin"))
        assertEquals(OdinSlotType.BL, FirmwarePackageParser.detectSlotFromFilename("sboot.bin.lz4"))

        assertTrue(FirmwarePackageParser.isRawImageName("twrp-3.7.0.img"))
        assertTrue(FirmwarePackageParser.isRawImageName("boot.img.lz4"))
        assertTrue(FirmwarePackageParser.isFirmwareArchiveName("custom_kernel.tar.gz"))
        assertTrue(FirmwarePackageParser.isFirmwareArchiveName("custom_recovery.tar.xz"))
        assertFalse(FirmwarePackageParser.isRawImageName("twrp.tar"))
        assertFalse(FirmwarePackageParser.isFirmwareArchiveName("lineage-21.0.zip"))
    }

    @Test
    fun matchesCustomFilenamesToPitAliasesAndHonorsManualOverride() {
        val pit = samplePit()
        assertEquals("RECOVERY", pit.findMatchForFilename("twrp-3.7.0-a52q.img")?.partitionName)
        assertEquals("RECOVERY", pit.findMatchForFilename("OrangeFox-R11.img")?.partitionName)
        assertEquals("INIT_BOOT", pit.findMatchForFilename("magisk_patched-27000_init_boot.img")?.partitionName)
        assertEquals("BOOT", pit.findMatchForFilename("magisk_patched-27000_boot.img")?.partitionName)
        assertEquals("VBMETA", pit.findMatchForFilename("vbmeta_disabled.img")?.partitionName)
        assertEquals("DTBO", pit.findMatchForFilename("custom_dtbo.img.lz4")?.partitionName)
        assertEquals("RADIO", pit.findMatchForFilename("modem.bin")?.partitionName)

        val overridden = FirmwareEntry(
            slot = OdinSlotType.AP,
            entryName = "custom_mystery.img",
            cleanPartitionName = "custom_mystery.img",
            sizeBytes = 4096L,
            isLz4 = false,
            isRawImage = true,
            targetPitOverrideId = 14,
            targetPitOverrideName = "DTBO"
        )
        val matched = pit.findMatchForEntry(overridden)
        assertNotNull(matched)
        assertEquals("DTBO", matched?.partitionName)
    }
}
