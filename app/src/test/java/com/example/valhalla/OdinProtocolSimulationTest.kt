package com.example.valhalla

import com.example.valhalla.data.FirmwareEntry
import com.example.valhalla.data.FirmwareSlotState
import com.example.valhalla.data.Md5Status
import com.example.valhalla.data.OdinBannerState
import com.example.valhalla.data.OdinFlashProgress
import com.example.valhalla.data.OdinOptions
import com.example.valhalla.data.OdinProtocolEngine
import com.example.valhalla.data.OdinSlotType
import com.example.valhalla.data.PitParser
import kotlinx.coroutines.test.runTest
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

class OdinProtocolSimulationTest {

    private class SimulatedOdinTransport(
        private val pitBytes: ByteArray,
        private val handshakeReply: String = "LOKE",
        private val rejectPartitionTransfer: Boolean = false
    ) : OdinProtocolEngine.OdinTransport {

        private val txQueue = ArrayDeque<ByteArray>()
        val controlLog = mutableListOf<Pair<Int, Int>>()
        val receivedPayloads = mutableListOf<Byte>()
        private var expectingPayloadBytes = 0

        override fun writeRaw(bytes: ByteArray, length: Int, timeoutMs: Int) {
            if (expectingPayloadBytes > 0) {
                val take = minOf(expectingPayloadBytes, length)
                for (i in 0 until take) {
                    receivedPayloads.add(bytes[i])
                }
                expectingPayloadBytes -= take
                return
            }
            if (length == 4 && String(bytes, 0, 4, StandardCharsets.US_ASCII) == "ODIN") {
                txQueue.addLast(handshakeReply.toByteArray(StandardCharsets.US_ASCII))
                return
            }
            if (length == 1024) {
                val bb = ByteBuffer.wrap(bytes, 0, length).order(ByteOrder.LITTLE_ENDIAN)
                val pktType = bb.int
                val reqType = bb.int
                val arg0 = bb.int
                controlLog.add(pktType to reqType)
                when (pktType) {
                    0x64 -> { // Session
                        when (reqType) {
                            0 -> txQueue.addLast(resp(0x64, 5)) // Proto v5
                            else -> txQueue.addLast(resp(0x64, 0))
                        }
                    }
                    0x65 -> { // PIT
                        when (reqType) {
                            1 -> txQueue.addLast(resp(0x65, pitBytes.size)) // PIT_DUMP
                            2 -> { // PIT_CHUNK
                                val start = arg0 * 500
                                val end = minOf(pitBytes.size, start + 500)
                                txQueue.addLast(pitBytes.copyOfRange(start, end))
                            }
                            3 -> txQueue.addLast(resp(0x65, 0)) // PIT_END
                            else -> txQueue.addLast(resp(0x65, 0))
                        }
                    }
                    0x66 -> { // FileTransfer
                        when (reqType) {
                            0 -> txQueue.addLast(resp(0x66, 0)) // TRANSFER_FLASH
                            2 -> { // TRANSFER_PART_INFO
                                expectingPayloadBytes = arg0
                                txQueue.addLast(resp(0x66, 0))
                            }
                            3 -> { // TRANSFER_END_PART
                                val code = if (rejectPartitionTransfer) -1 else 0
                                txQueue.addLast(resp(0x66, code))
                            }
                            else -> txQueue.addLast(resp(0x66, 0))
                        }
                    }
                    0x67 -> { // EndSession
                        txQueue.addLast(resp(0x67, 0))
                    }
                }
            }
        }

        override fun readExact(length: Int, timeoutMs: Int): ByteArray {
            val next = txQueue.removeFirstOrNull()
                ?: error("Simulated Odin transport queue empty (expected $length bytes)")
            require(next.size >= length) { "Simulated packet short: got ${next.size}, need $length" }
            return next.copyOf(length)
        }

        override fun readBulkUpTo(buf: ByteArray, maxLen: Int, timeoutMs: Int): Int = -1

        override fun close() = Unit

        private fun resp(type: Int, value: Int): ByteArray =
            ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(type).putInt(value).array()
    }

    private fun buildValidPitBytes(): ByteArray {
        val count = 2
        val total = 28 + count * 132
        val bb = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(PitParser.PIT_MAGIC)
        bb.putInt(count)
        for (i in 0 until 5) bb.putInt(0) // reserved header

        fun writeEntry(id: Int, part: String, flash: String) {
            val entryBytes = ByteArray(132)
            val eb = ByteBuffer.wrap(entryBytes).order(ByteOrder.LITTLE_ENDIAN)
            eb.putInt(0) // binaryType AP
            eb.putInt(2) // deviceType MMC/UFS
            eb.putInt(id)
            eb.putInt(0)
            eb.putInt(0)
            eb.putInt(0)
            eb.putInt(4096)
            eb.putInt(0)
            eb.putInt(0)
            part.toByteArray(StandardCharsets.US_ASCII).copyInto(entryBytes, 36)
            flash.toByteArray(StandardCharsets.US_ASCII).copyInto(entryBytes, 68)
            bb.put(entryBytes)
        }

        writeEntry(10, "BOOT", "boot.img")
        writeEntry(15, "RADIO", "modem.bin")
        return bb.array()
    }

    @Test
    fun simulatedOdinPitDumpParsesPartitionsCleanly() = runTest {
        val pitBytes = buildValidPitBytes()
        val transport = SimulatedOdinTransport(pitBytes)
        val logs = mutableListOf<String>()

        val result = OdinProtocolEngine.readDevicePitWithTransport(
            transport = transport,
            sourceLabel = "Simulated Galaxy",
            onLog = { msg, _ -> logs += msg }
        )

        assertTrue(result.isSuccess)
        val pit = result.getOrThrow()
        assertEquals(2, pit.entryCount)
        assertEquals("BOOT", pit.entries[0].partitionName)
        assertEquals("RADIO", pit.entries[1].partitionName)
        assertTrue(logs.any { it.contains("PIT received: 2 partitions") })
        assertTrue(transport.controlLog.any { it == (0x67 to 0) }) // END_SESSION
    }

    @Test
    fun simulatedOdinFlashStreamsTarEntriesAndCompletes() = runTest {
        val pitBytes = buildValidPitBytes()
        val transport = SimulatedOdinTransport(pitBytes)
        val bootPayload = ByteArray(4096) { (it % 251).toByte() }

        val tarBytes = ByteArrayOutputStream().use { bos ->
            TarArchiveOutputStream(bos).use { tos ->
                val e = TarArchiveEntry("boot.img")
                e.size = bootPayload.size.toLong()
                tos.putArchiveEntry(e)
                tos.write(bootPayload)
                tos.closeArchiveEntry()
            }
            bos.toByteArray()
        }

        val slot = FirmwareSlotState(
            slot = OdinSlotType.AP,
            enabled = true,
            localPath = "/sim/AP_boot.tar",
            fileName = "AP_boot.tar",
            sizeBytes = bootPayload.size.toLong(),
            md5Status = Md5Status.UNSIGNED_TAR,
            entries = listOf(
                FirmwareEntry(
                    slot = OdinSlotType.AP,
                    entryName = "boot.img",
                    cleanPartitionName = "boot",
                    sizeBytes = bootPayload.size.toLong(),
                    isLz4 = false
                )
            )
        )

        var loadedPitName = ""
        var lastProgress = OdinFlashProgress()
        val banners = mutableListOf<OdinBannerState>()

        val res = OdinProtocolEngine.flashFirmwareWithTransport(
            transport = transport,
            slots = listOf(slot),
            options = OdinOptions(autoReboot = true, dryRunOnly = false),
            customPit = null,
            rawStreamOpener = { error("Unused") },
            tarStreamOpener = { TarArchiveInputStream(ByteArrayInputStream(tarBytes)) },
            onLog = { _, _ -> },
            onBanner = { b, _ -> banners += b },
            onPitLoaded = { loadedPitName = it.sourceLabel },
            onProgress = { lastProgress = it }
        )

        assertTrue(res.isSuccess)
        assertEquals("Device PIT", loadedPitName)
        assertEquals("COMPLETE", lastProgress.phaseLabel)
        assertEquals(bootPayload.size.toLong(), lastProgress.bytesTransferred)
        assertTrue(bootPayload.contentEquals(transport.receivedPayloads.toByteArray()))
        assertTrue(transport.controlLog.any { it == (0x67 to 1) }) // END_REBOOT sent
        assertTrue(OdinBannerState.FLASHING in banners)
    }

    @Test
    fun simulatedOdinDryRunWritesZeroDevicePacketsAndRejectsBadHandshakeOrNack() = runTest {
        val pitBytes = buildValidPitBytes()
        val dryTransport = SimulatedOdinTransport(pitBytes)
        val rawPayload = ByteArray(1024) { 0x5A }
        val slot = FirmwareSlotState(
            slot = OdinSlotType.AP,
            enabled = true,
            localPath = "/sim/boot.img",
            fileName = "boot.img",
            sizeBytes = rawPayload.size.toLong(),
            isRawImage = true,
            md5Status = Md5Status.RAW_IMAGE,
            entries = listOf(FirmwareEntry(OdinSlotType.AP, "boot.img", "boot", rawPayload.size.toLong(), false, isRawImage = true))
        )

        val dryRes = OdinProtocolEngine.flashFirmwareWithTransport(
            transport = dryTransport,
            slots = listOf(slot),
            options = OdinOptions(autoReboot = true, dryRunOnly = true),
            customPit = null,
            rawStreamOpener = { ByteArrayInputStream(rawPayload) },
            tarStreamOpener = { error("Unused") },
            onLog = { _, _ -> },
            onBanner = { _, _ -> },
            onPitLoaded = {},
            onProgress = {}
        )
        assertTrue(dryRes.isSuccess)
        assertTrue(dryTransport.receivedPayloads.isEmpty())
        assertFalse(dryTransport.controlLog.any { it.first == 0x66 }) // Never sent TRANSFER packets

        // Bad handshake reply
        val badHandshake = OdinProtocolEngine.readDevicePitWithTransport(
            transport = SimulatedOdinTransport(pitBytes, handshakeReply = "NOPE")
        )
        assertTrue(badHandshake.isFailure)
        assertTrue(badHandshake.exceptionOrNull()?.message?.contains("LOKE") == true)

        // Rejected partition transfer
        val nackTransport = SimulatedOdinTransport(pitBytes, rejectPartitionTransfer = true)
        val nackRes = OdinProtocolEngine.flashFirmwareWithTransport(
            transport = nackTransport,
            slots = listOf(slot),
            options = OdinOptions(autoReboot = false, dryRunOnly = false),
            customPit = null,
            rawStreamOpener = { ByteArrayInputStream(rawPayload) },
            tarStreamOpener = { error("Unused") },
            onLog = { _, _ -> },
            onBanner = { _, _ -> },
            onPitLoaded = {},
            onProgress = {}
        )
        assertTrue(nackRes.isFailure)
        assertTrue(nackRes.exceptionOrNull()?.message?.contains("rejected partition") == true)
    }
}
