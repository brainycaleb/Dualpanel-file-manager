package com.example.spflash

import com.example.spflash.data.MtkProtocolEngine
import com.example.spflash.data.MtkStorageType
import com.example.spflash.data.ScatterParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class SpFlashEngineTest {

    @Test
    fun parseClassicTextScatterAndResolveSiblings() {
        val scatterText = """
            ############################################################################################################
            # General Setting
            ############################################################################################################
            - general: MTK_PLATFORM_CFG
              info:
                - config_version: V1.1.2
                  platform: MT6789
                  project: k6789v1_64
                  storage: UFS
            ############################################################################################################
            - partition_index: SYS0
              partition_name: preloader
              file_name: preloader_k6789v1_64.bin
              is_download: true
              type: SV5_BL_BIN
              linear_start_addr: 0x0
              physical_start_addr: 0x0
              partition_size: 0x80000
              region: UFS_LU0
              storage: HW_STORAGE_UFS
              boundary_check: true
              is_reserved: false
              operation_type: BOOTLOADERS
            - partition_index: SYS1
              partition_name: boot
              file_name: boot.img
              is_download: true
              type: NORMAL_ROM
              linear_start_addr: 0x120000000
              physical_start_addr: 0x120000000
              partition_size: 0x4000000
              region: UFS_LU2
              storage: HW_STORAGE_UFS
              operation_type: UPDATE
            - partition_index: SYS2
              partition_name: nvdata
              file_name: NONE
              is_download: false
              type: EXT4_IMG
              linear_start_addr: 0x160000000
              physical_start_addr: 0x160000000
              partition_size: 0x4000000
              region: UFS_LU2
              storage: HW_STORAGE_UFS
              operation_type: INVISIBLE
        """.trimIndent()

        val tempDir = createTempDirectory("spflash_test").toFile()
        try {
            File(tempDir, "boot.img").writeBytes(ByteArray(2048))
            val parsed = ScatterParser.parseTextScatter(
                text = scatterText,
                fileName = "MT6789_Android_scatter.txt",
                sourceDirPath = tempDir.absolutePath
            )
            val resolved = ScatterParser.resolveSiblingImages(parsed, tempDir)

            assertEquals("MT6789", resolved.platform)
            assertEquals(MtkStorageType.UFS, resolved.storageType)
            assertEquals(3, resolved.partitions.size)

            val boot = resolved.partitions[1]
            assertEquals("boot", boot.partitionName)
            assertEquals(0x120000000L, boot.linearStartAddr)
            assertEquals(0x4000000L, boot.partitionSize)
            assertTrue(boot.hasResolvedImage)
            assertTrue(boot.enabled)

            val preloader = resolved.partitions[0]
            assertFalse(preloader.hasResolvedImage)
            assertFalse(preloader.enabled)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun parseXmlScatterParsesUfsPartitions() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <flashtool-config version="2.0">
                <general>
                    <platform>MT6833</platform>
                    <project>k6833v1_64</project>
                    <storage_type>UFS</storage_type>
                </general>
                <commands>
                    <partition_index name="preloader">
                        <partition_name>preloader</partition_name>
                        <rom_file>preloader.bin</rom_file>
                        <is_download>true</is_download>
                        <linear_start_addr>0x0</linear_start_addr>
                        <partition_size>0x100000</partition_size>
                        <region>UFS_LU0</region>
                    </partition_index>
                    <partition_index name="super">
                        <partition_name>super</partition_name>
                        <rom_file>super.img</rom_file>
                        <is_download>true</is_download>
                        <linear_start_addr>0x20000000</linear_start_addr>
                        <partition_size>0x200000000</partition_size>
                        <region>UFS_LU2</region>
                    </partition_index>
                </commands>
            </flashtool-config>
        """.trimIndent()

        val doc = ScatterParser.parseXmlScatterText(xml, "flash.xml")
        assertTrue(doc.isXmlFormat)
        assertEquals("MT6833", doc.platform)
        assertEquals(MtkStorageType.UFS, doc.storageType)
        assertEquals(2, doc.partitions.size)
        assertEquals(0x200000000L, doc.partitions[1].partitionSize)
        assertEquals("UFS_LU2", doc.partitions[1].region)
    }

    @Test
    fun verifyBromXorChecksumAndChipLookup() {
        val payload = byteArrayOf(0x34, 0x12, 0x78, 0x56, 0x01)
        // Words LE: 0x1234 xor 0x5678 xor 0x0001 = 0x444D
        val xor = MtkProtocolEngine.computeBromXorChecksum(payload)
        assertEquals(0x444D, xor)
        assertTrue(MtkProtocolEngine.resolveChipName(0x1209).contains("MT6789"))
        assertTrue(MtkProtocolEngine.resolveChipName(0x0707).contains("MT6768"))
    }

    @Test
    fun verifyHumanReadableErrorsAndWorkstationFlashingGate() {
        val unsignedMsg = MtkProtocolEngine.formatHumanReadableError(
            IllegalStateException("UNSIGNED_DA_BLOCKED:patched_da.bin")
        )
        assertTrue(unsignedMsg.contains("patched_da.bin"))
        assertTrue(unsignedMsg.contains("God-Mode"))

        val slaMsg = MtkProtocolEngine.formatHumanReadableError(
            IllegalStateException("CMD_SEND_DA header failed with BROM status 0x1D02")
        )
        assertTrue(slaMsg.contains("Secure Boot"))

        val usbDropMsg = MtkProtocolEngine.formatHumanReadableError(
            IllegalStateException("MTK USB bulk IN timeout/error (got=-1, expected=4, read=0)")
        )
        assertTrue(usbDropMsg.contains("cable"))
        assertTrue(usbDropMsg.contains("battery"))

        val echoMsg = MtkProtocolEngine.formatHumanReadableError(
            IllegalStateException("BROM command echo mismatch: expected 0xD2, got 0x00")
        )
        assertTrue(echoMsg.contains("lost sync", ignoreCase = true))

        val genericBromMsg = MtkProtocolEngine.formatHumanReadableError(
            IllegalStateException("CMD_JUMP_DA failed with BROM status 0x3001")
        )
        assertTrue(genericBromMsg.contains("0x3001"))
        assertTrue(genericBromMsg.contains("BootROM", ignoreCase = true))

        assertFalse(com.example.data.PaneVaultMode.EVERYDAY.allowsFlashingTools())
        assertFalse(com.example.data.PaneVaultMode.EVERYDAY.allowsValhallaHall())
        assertFalse(com.example.data.PaneVaultMode.EVERYDAY.allowsSpFlashTool())
        assertFalse(com.example.data.PaneVaultMode.POWER_USER.allowsFlashingTools())
        assertFalse(com.example.data.PaneVaultMode.POWER_USER.allowsValhallaHall())
        assertFalse(com.example.data.PaneVaultMode.POWER_USER.allowsSpFlashTool())
        assertTrue(com.example.data.PaneVaultMode.WORKSTATION.allowsFlashingTools())
        assertTrue(com.example.data.PaneVaultMode.WORKSTATION.allowsValhallaHall())
        assertTrue(com.example.data.PaneVaultMode.WORKSTATION.allowsSpFlashTool())
    }
}
