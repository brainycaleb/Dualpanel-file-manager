package com.example.spflash

import com.example.spflash.data.AuxSecurityFile
import com.example.spflash.data.DaAgentInfo
import com.example.spflash.data.MtkBannerState
import com.example.spflash.data.MtkChipInfo
import com.example.spflash.data.MtkDownloadMode
import com.example.spflash.data.MtkLogKind
import com.example.spflash.data.MtkOperationProgress
import com.example.spflash.data.MtkProtocolEngine
import com.example.spflash.data.MtkSpOptions
import com.example.spflash.data.MtkStorageType
import com.example.spflash.data.ScatterDocument
import com.example.spflash.data.ScatterPartition
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Deterministic JVM simulation suite exercising MediaTek BROM, Secure Boot Auth,
 * Download Agent upload/boot, Format All, streaming Download, and error handling
 * directly against [MtkProtocolEngine].
 */
class MtkProtocolSimulationTest {

    private class SimulatedMtkTransport(
        private val hwCode: Int = 0x1209, // MT6789 (Helio G99)
        private val hwSub: Int = 0x8A00,
        private val hwVer: Int = 0xCA00,
        private val swVer: Int = 0x0001,
        private val targetConfig: Int = 0x00000000, // SBC/SLA/DAA flags
        private val meId: ByteArray = byteArrayOf(0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte()),
        private val socId: ByteArray = byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x06),
        private val failHandshakeAtStep: Int = -1,
        private val corruptEchoForCmd: Byte? = null,
        private val daHeaderStatus: Int = 0x0000,
        private val daPayloadStatus: Int = 0x0000,
        private val rejectWriteHeader: Boolean = false,
        private val nackDataChunk: Boolean = false,
        private val useContAck: Boolean = false
    ) : MtkProtocolEngine.MtkTransport {

        private enum class State {
            IDLE,
            WRITE32_ADDR,
            WRITE32_COUNT,
            WRITE32_DATA,
            SEND_AUTH_SIZE,
            SEND_AUTH_DATA,
            SEND_DA_ARGS,
            SEND_DA_DATA,
            JUMP_DA_ADDR,
            WAIT_WRITE_CHUNK
        }

        private var state = State.IDLE
        private val rxBuffer = ArrayDeque<Byte>()
        private val txQueue = ArrayDeque<Byte>()

        private var expectedAuthSize = 0
        private var expectedDaSize = 0
        private var expectedPartSize = 0L
        private var receivedPartSize = 0L
        private val daReceived = mutableListOf<Byte>()

        var handshakeCount = 0
        var authReceivedBytes = ByteArray(0)
        var lastDaSigLen = -1
        var watchdogDisarmed = false
        var formatIssued = false
        var formatWholeFlash = false
        var rebootIssued = false
        val receivedCommands = mutableListOf<Int>()
        val receivedPartitionBytes = mutableListOf<Byte>()

        private val ackByte: Byte get() = if (useContAck) 0x69 else 0x5A

        private fun enqueueBytes(bytes: ByteArray) {
            for (b in bytes) txQueue.addLast(b)
        }

        private fun enqueueBe16(value: Int) {
            txQueue.addLast(((value ushr 8) and 0xFF).toByte())
            txQueue.addLast((value and 0xFF).toByte())
        }

        private fun enqueueBe32(value: Int) {
            txQueue.addLast(((value ushr 24) and 0xFF).toByte())
            txQueue.addLast(((value ushr 16) and 0xFF).toByte())
            txQueue.addLast(((value ushr 8) and 0xFF).toByte())
            txQueue.addLast((value and 0xFF).toByte())
        }

        override fun writeBytes(data: ByteArray, length: Int, timeoutMs: Int) {
            for (i in 0 until length) rxBuffer.addLast(data[i])
            processBuffer()
        }

        override fun readExact(length: Int, timeoutMs: Int): ByteArray {
            if (txQueue.size < length) {
                error("MTK USB bulk IN timeout/error (expected=$length, available=${txQueue.size})")
            }
            return ByteArray(length) { txQueue.removeFirst() }
        }

        override fun readBulkUpTo(buf: ByteArray, maxLen: Int, timeoutMs: Int): Int {
            val count = minOf(maxLen, txQueue.size)
            if (count <= 0) return -1
            for (i in 0 until count) buf[i] = txQueue.removeFirst()
            return count
        }

        override fun close() = Unit

        private fun takeBytes(n: Int): ByteArray = ByteArray(n) { rxBuffer.removeFirst() }

        private fun takeBe32(): Int {
            val b = takeBytes(4)
            return ((b[0].toInt() and 0xFF) shl 24) or
                ((b[1].toInt() and 0xFF) shl 16) or
                ((b[2].toInt() and 0xFF) shl 8) or
                (b[3].toInt() and 0xFF)
        }

        private fun processBuffer() {
            while (true) {
                when (state) {
                    State.IDLE -> {
                        val first = rxBuffer.firstOrNull() ?: return
                        val opcode = first.toInt() and 0xFF
                        when {
                            // BROM 4-step sync bytes
                            opcode == 0xA0 && handshakeCount == 0 -> {
                                rxBuffer.removeFirst()
                                txQueue.addLast(if (failHandshakeAtStep == 0) 0x00 else 0x5F)
                                if (failHandshakeAtStep != 0) handshakeCount = 1
                            }
                            opcode == 0x0A && handshakeCount == 1 -> {
                                rxBuffer.removeFirst()
                                txQueue.addLast(if (failHandshakeAtStep == 1) 0x00 else 0xF5.toByte())
                                if (failHandshakeAtStep != 1) handshakeCount = 2
                            }
                            opcode == 0x50 && handshakeCount == 2 -> {
                                rxBuffer.removeFirst()
                                txQueue.addLast(if (failHandshakeAtStep == 2) 0x00 else 0xAF.toByte())
                                if (failHandshakeAtStep != 2) handshakeCount = 3
                            }
                            opcode == 0x05 && handshakeCount == 3 -> {
                                rxBuffer.removeFirst()
                                txQueue.addLast(if (failHandshakeAtStep == 3) 0x00 else 0xFA.toByte())
                                if (failHandshakeAtStep != 3) handshakeCount = 4
                            }
                            // Format packet (19 bytes LE)
                            opcode == 0xD3 -> {
                                if (rxBuffer.size < 19) return
                                val pkt = takeBytes(19)
                                formatIssued = true
                                formatWholeFlash = pkt[1].toInt() == 0x01
                                receivedCommands += opcode
                                txQueue.addLast(ackByte)
                            }
                            // Write partition header (22 bytes LE)
                            opcode == 0xD6 -> {
                                if (rxBuffer.size < 22) return
                                val pkt = takeBytes(22)
                                val bb = ByteBuffer.wrap(pkt).order(ByteOrder.LITTLE_ENDIAN)
                                bb.get() // opcode
                                bb.get() // region
                                bb.long // startAddr
                                expectedPartSize = bb.long
                                receivedPartSize = 0L
                                receivedCommands += opcode
                                if (rejectWriteHeader) {
                                    txQueue.addLast(0xA5.toByte())
                                } else {
                                    txQueue.addLast(ackByte)
                                    state = State.WAIT_WRITE_CHUNK
                                }
                            }
                            // DA Sync byte
                            opcode == 0xC0 -> {
                                rxBuffer.removeFirst()
                                receivedCommands += opcode
                                txQueue.addLast(ackByte)
                            }
                            // Reboot / Shutdown
                            opcode == 0xD9 -> {
                                rxBuffer.removeFirst()
                                receivedCommands += opcode
                                rebootIssued = true
                            }
                            // Single-byte BROM echo commands
                            else -> {
                                val cmd = rxBuffer.removeFirst()
                                receivedCommands += opcode
                                val echo = if (corruptEchoForCmd == cmd) (cmd.toInt() xor 0xFF).toByte() else cmd
                                txQueue.addLast(echo)
                                if (echo != cmd) continue
                                when (opcode) {
                                    0xFD -> { // CMD_GET_HW_CODE
                                        enqueueBe16(hwCode)
                                        enqueueBe16(0x0000)
                                    }
                                    0xFC -> { // CMD_GET_HW_SW_VER
                                        enqueueBe16(hwSub)
                                        enqueueBe16(hwVer)
                                        enqueueBe16(swVer)
                                        enqueueBe16(0x0000)
                                    }
                                    0xD8 -> { // CMD_GET_TARGET_CONFIG
                                        enqueueBe32(targetConfig)
                                        enqueueBe16(0x0000)
                                    }
                                    0xE1 -> { // CMD_GET_ME_ID
                                        enqueueBe32(meId.size)
                                        enqueueBytes(meId)
                                        enqueueBe16(0x0000)
                                    }
                                    0xE7 -> { // CMD_GET_SOC_ID
                                        enqueueBe32(socId.size)
                                        enqueueBytes(socId)
                                        enqueueBe16(0x0000)
                                    }
                                    0xD4 -> state = State.WRITE32_ADDR
                                    0xE2 -> state = State.SEND_AUTH_SIZE
                                    0xD7 -> state = State.SEND_DA_ARGS
                                    0xD5 -> state = State.JUMP_DA_ADDR
                                }
                            }
                        }
                    }
                    State.WRITE32_ADDR -> {
                        if (rxBuffer.size < 4) return
                        val addr = takeBe32()
                        if (addr == 0x10007000) watchdogDisarmed = true
                        state = State.WRITE32_COUNT
                    }
                    State.WRITE32_COUNT -> {
                        if (rxBuffer.size < 4) return
                        takeBe32()
                        enqueueBe16(0x0000)
                        state = State.WRITE32_DATA
                    }
                    State.WRITE32_DATA -> {
                        if (rxBuffer.size < 4) return
                        takeBe32()
                        enqueueBe16(0x0000)
                        state = State.IDLE
                    }
                    State.SEND_AUTH_SIZE -> {
                        if (rxBuffer.size < 4) return
                        expectedAuthSize = takeBe32()
                        enqueueBe16(0x0000)
                        state = State.SEND_AUTH_DATA
                    }
                    State.SEND_AUTH_DATA -> {
                        if (rxBuffer.size < expectedAuthSize) return
                        authReceivedBytes = takeBytes(expectedAuthSize)
                        enqueueBe16(0x0000)
                        state = State.IDLE
                    }
                    State.SEND_DA_ARGS -> {
                        if (rxBuffer.size < 12) return
                        takeBe32() // loadAddr
                        expectedDaSize = takeBe32()
                        lastDaSigLen = takeBe32()
                        daReceived.clear()
                        enqueueBe16(daHeaderStatus)
                        state = if (daHeaderStatus >= 0x1000) State.IDLE else State.SEND_DA_DATA
                    }
                    State.SEND_DA_DATA -> {
                        while (rxBuffer.isNotEmpty() && daReceived.size < expectedDaSize) {
                            daReceived.add(rxBuffer.removeFirst())
                        }
                        if (daReceived.size < expectedDaSize) return
                        val xor = MtkProtocolEngine.computeBromXorChecksum(daReceived.toByteArray())
                        enqueueBe16(xor)
                        enqueueBe16(daPayloadStatus)
                        state = State.IDLE
                    }
                    State.JUMP_DA_ADDR -> {
                        if (rxBuffer.size < 4) return
                        takeBe32() // loadAddr
                        enqueueBe16(0x0000)
                        state = State.IDLE
                    }
                    State.WAIT_WRITE_CHUNK -> {
                        if (rxBuffer.isEmpty()) return
                        val remain = (expectedPartSize - receivedPartSize).toInt().coerceAtLeast(0)
                        val take = minOf(rxBuffer.size, remain)
                        repeat(take) { receivedPartitionBytes.add(rxBuffer.removeFirst()) }
                        receivedPartSize += take
                        txQueue.addLast(if (nackDataChunk) 0xA5.toByte() else ackByte)
                        if (receivedPartSize >= expectedPartSize) {
                            state = State.IDLE
                        }
                    }
                }
            }
        }
    }

    private fun testDa(
        payloadSize: Int = 64,
        isValidHeader: Boolean = true,
        name: String = "MTK_AllInOne_DA.bin"
    ) = DaAgentInfo(
        fileName = name,
        localPath = "/sim/$name",
        sizeBytes = payloadSize.toLong(),
        isValidHeader = isValidHeader
    )

    private fun testScatter(partition: ScatterPartition) = ScatterDocument(
        fileName = "MT6789_Android_scatter.txt",
        platform = "MT6789",
        storageType = MtkStorageType.UFS,
        partitions = listOf(partition)
    )

    private fun testPartition(
        name: String = "boot",
        sizeBytes: Long = 2048L,
        region: String = "UFS_LU2"
    ) = ScatterPartition(
        partitionIndex = 0,
        partitionName = name,
        fileName = "$name.img",
        isDownload = true,
        enabled = true,
        type = "NORMAL_ROM",
        linearStartAddr = 0x120000000L,
        physicalStartAddr = 0x120000000L,
        partitionSize = sizeBytes,
        region = region,
        storageType = MtkStorageType.UFS,
        resolvedSizeBytes = sizeBytes
    )

    @Test
    fun simulatedMtkProbeChipInfoAndWatchdogDisarm() = runTest {
        val transport = SimulatedMtkTransport(targetConfig = 0x05) // SBC + DAA
        val logs = mutableListOf<Pair<String, MtkLogKind>>()

        val res = MtkProtocolEngine.probeChipInfoWithTransport(
            transport = transport,
            usbModeLabel = "BROM",
            disableWdt = true,
            onLog = { msg, kind -> logs += msg to kind }
        )

        assertTrue(res.isSuccess)
        val chip = res.getOrThrow()
        assertEquals(0x1209, chip.hwCode)
        assertTrue(chip.chipName.contains("MT6789"))
        assertTrue(chip.sbcEnabled)
        assertFalse(chip.slaEnabled)
        assertTrue(chip.daaEnabled)
        assertEquals("DEADBEEF", chip.meIdHex)
        assertEquals("010203040506", chip.socIdHex)
        assertTrue(transport.watchdogDisarmed)
        assertTrue(logs.any { it.second == MtkLogKind.SUCCESS && it.first.contains("handshake") })
    }

    @Test
    fun simulatedMtkDownloadStreamsPartitionsAndReboots() = runTest {
        val daPayload = ByteArray(64) { (it * 3).toByte() }
        val bootPayload = ByteArray(2048) { (it % 251).toByte() }
        val part = testPartition(sizeBytes = bootPayload.size.toLong())
        val transport = SimulatedMtkTransport()

        val banners = mutableListOf<MtkBannerState>()
        var detectedChip: MtkChipInfo? = null
        var lastProgress = MtkOperationProgress()

        val res = MtkProtocolEngine.runDownloadWithTransport(
            transport = transport,
            usbModeLabel = "PreLoader",
            da = testDa(payloadSize = daPayload.size),
            scatter = testScatter(part),
            partitions = listOf(part),
            downloadMode = MtkDownloadMode.DOWNLOAD_ONLY,
            authFile = null,
            options = MtkSpOptions(disableWdtAfterBrom = true, rebootDeviceAfterOp = true),
            streamOpener = { path, _ ->
                if (path?.endsWith(".bin") == true) ByteArrayInputStream(daPayload)
                else ByteArrayInputStream(bootPayload)
            },
            onBanner = { b, _ -> banners += b },
            onChipInfo = { detectedChip = it },
            onLog = { _, _ -> },
            onProgress = { lastProgress = it }
        )

        assertTrue(res.isSuccess)
        assertEquals(0x1209, detectedChip?.hwCode)
        assertEquals(0x100, transport.lastDaSigLen)
        assertTrue(transport.watchdogDisarmed)
        assertTrue(transport.rebootIssued)
        assertFalse(transport.formatIssued)
        assertEquals("COMPLETE", lastProgress.phaseLabel)
        assertEquals(bootPayload.size.toLong(), lastProgress.bytesTransferred)
        assertTrue(bootPayload.contentEquals(transport.receivedPartitionBytes.toByteArray()))
        assertTrue(MtkBannerState.DA_UPLOAD in banners)
        assertTrue(MtkBannerState.FLASHING in banners)
    }

    @Test
    fun simulatedMtkSecureBootRequiresAuthOrGodModeBypass() = runTest {
        val daPayload = ByteArray(32) { 0x42 }
        val bootPayload = ByteArray(512) { 0x11 }
        val authBytes = ByteArray(16) { (it + 1).toByte() }
        val part = testPartition(sizeBytes = bootPayload.size.toLong())

        // 1. Blocked without auth file in standard mode
        val blockedRes = MtkProtocolEngine.runDownloadWithTransport(
            transport = SimulatedMtkTransport(targetConfig = 0x06), // SLA + DAA
            usbModeLabel = "BROM",
            da = testDa(payloadSize = daPayload.size),
            scatter = testScatter(part),
            partitions = listOf(part),
            downloadMode = MtkDownloadMode.DOWNLOAD_ONLY,
            authFile = null,
            options = MtkSpOptions(forceBypassHostAuthGate = false),
            streamOpener = { _, _ -> ByteArrayInputStream(daPayload) },
            onBanner = { _, _ -> },
            onChipInfo = {},
            onLog = { _, _ -> },
            onProgress = {}
        )
        assertTrue(blockedRes.isFailure)
        assertTrue(blockedRes.exceptionOrNull()?.message?.contains("Secure Boot") == true)

        // 2. Succeeds when valid auth file is supplied
        val authTransport = SimulatedMtkTransport(targetConfig = 0x06)
        val authRes = MtkProtocolEngine.runDownloadWithTransport(
            transport = authTransport,
            usbModeLabel = "BROM",
            da = testDa(payloadSize = daPayload.size),
            scatter = testScatter(part),
            partitions = listOf(part),
            downloadMode = MtkDownloadMode.DOWNLOAD_ONLY,
            authFile = AuxSecurityFile("device.auth", "/sim/device.auth", null, authBytes.size.toLong()),
            options = MtkSpOptions(rebootDeviceAfterOp = false),
            streamOpener = { path, _ ->
                when {
                    path?.endsWith(".auth") == true -> ByteArrayInputStream(authBytes)
                    path?.endsWith(".bin") == true -> ByteArrayInputStream(daPayload)
                    else -> ByteArrayInputStream(bootPayload)
                }
            },
            onBanner = { _, _ -> },
            onChipInfo = {},
            onLog = { _, _ -> },
            onProgress = {}
        )
        assertTrue(authRes.isSuccess)
        assertTrue(authBytes.contentEquals(authTransport.authReceivedBytes))

        // 3. Succeeds via God-Mode host auth gate bypass without auth file
        val bypassTransport = SimulatedMtkTransport(targetConfig = 0x02) // SLA only
        val bypassRes = MtkProtocolEngine.runDownloadWithTransport(
            transport = bypassTransport,
            usbModeLabel = "BROM",
            da = testDa(payloadSize = daPayload.size),
            scatter = testScatter(part),
            partitions = listOf(part),
            downloadMode = MtkDownloadMode.DOWNLOAD_ONLY,
            authFile = null,
            options = MtkSpOptions(forceBypassHostAuthGate = true, rebootDeviceAfterOp = false),
            streamOpener = { path, _ ->
                if (path?.endsWith(".bin") == true) ByteArrayInputStream(daPayload)
                else ByteArrayInputStream(bootPayload)
            },
            onBanner = { _, _ -> },
            onChipInfo = {},
            onLog = { _, _ -> },
            onProgress = {}
        )
        assertTrue(bypassRes.isSuccess)
    }

    @Test
    fun simulatedMtkUnsignedDaBlockedUnlessGodModeEnabled() = runTest {
        val daPayload = ByteArray(32) { 0x7A }
        val bootPayload = ByteArray(256) { 0x2B }
        val part = testPartition(sizeBytes = bootPayload.size.toLong())

        val blocked = MtkProtocolEngine.runDownloadWithTransport(
            transport = SimulatedMtkTransport(),
            usbModeLabel = "BROM",
            da = testDa(payloadSize = daPayload.size, isValidHeader = false, name = "custom_da.bin"),
            scatter = testScatter(part),
            partitions = listOf(part),
            downloadMode = MtkDownloadMode.DOWNLOAD_ONLY,
            authFile = null,
            options = MtkSpOptions(allowUnsignedDa = false),
            streamOpener = { _, _ -> ByteArrayInputStream(daPayload) },
            onBanner = { _, _ -> },
            onChipInfo = {},
            onLog = { _, _ -> },
            onProgress = {}
        )
        assertTrue(blocked.isFailure)
        assertTrue(blocked.exceptionOrNull()?.message?.startsWith("UNSIGNED_DA_BLOCKED:custom_da.bin") == true)

        val godTransport = SimulatedMtkTransport()
        val allowed = MtkProtocolEngine.runDownloadWithTransport(
            transport = godTransport,
            usbModeLabel = "BROM",
            da = testDa(payloadSize = daPayload.size, isValidHeader = false, name = "custom_da.bin"),
            scatter = testScatter(part),
            partitions = listOf(part),
            downloadMode = MtkDownloadMode.DOWNLOAD_ONLY,
            authFile = null,
            options = MtkSpOptions(allowUnsignedDa = true, rebootDeviceAfterOp = false),
            streamOpener = { path, _ ->
                if (path?.endsWith(".bin") == true) ByteArrayInputStream(daPayload)
                else ByteArrayInputStream(bootPayload)
            },
            onBanner = { _, _ -> },
            onChipInfo = {},
            onLog = { _, _ -> },
            onProgress = {}
        )
        assertTrue(allowed.isSuccess)
        assertEquals(0, godTransport.lastDaSigLen)
    }

    @Test
    fun simulatedMtkFormatAllAndFailureGuards() = runTest {
        val daPayload = ByteArray(32) { 0x33 }
        val bootPayload = ByteArray(512) { 0x44 }
        val part = testPartition(sizeBytes = bootPayload.size.toLong())

        // Format All + Download with DA_CONT acks
        val fmtTransport = SimulatedMtkTransport(useContAck = true)
        val fmtRes = MtkProtocolEngine.runDownloadWithTransport(
            transport = fmtTransport,
            usbModeLabel = "BROM",
            da = testDa(payloadSize = daPayload.size),
            scatter = testScatter(part),
            partitions = listOf(part),
            downloadMode = MtkDownloadMode.FORMAT_ALL_DOWNLOAD,
            authFile = null,
            options = MtkSpOptions(rebootDeviceAfterOp = false),
            streamOpener = { path, _ ->
                if (path?.endsWith(".bin") == true) ByteArrayInputStream(daPayload)
                else ByteArrayInputStream(bootPayload)
            },
            onBanner = { _, _ -> },
            onChipInfo = {},
            onLog = { _, _ -> },
            onProgress = {}
        )
        assertTrue(fmtRes.isSuccess)
        assertTrue(fmtTransport.formatIssued)
        assertTrue(fmtTransport.formatWholeFlash)

        // Bad handshake fails cleanly
        val badHandshake = MtkProtocolEngine.probeChipInfoWithTransport(
            transport = SimulatedMtkTransport(failHandshakeAtStep = 2),
            usbModeLabel = "BROM",
            disableWdt = false,
            onLog = { _, _ -> }
        )
        assertTrue(badHandshake.isFailure)
        assertTrue(badHandshake.exceptionOrNull()?.message?.contains("handshake failed") == true)

        // Echo mismatch fails cleanly
        val badEcho = MtkProtocolEngine.probeChipInfoWithTransport(
            transport = SimulatedMtkTransport(corruptEchoForCmd = 0xFD.toByte()),
            usbModeLabel = "BROM",
            disableWdt = false,
            onLog = { _, _ -> }
        )
        assertTrue(badEcho.isFailure)
        assertTrue(badEcho.exceptionOrNull()?.message?.contains("echo mismatch") == true)

        // DA SLA/DAA header rejection (0x1D02)
        val daRejected = MtkProtocolEngine.runDownloadWithTransport(
            transport = SimulatedMtkTransport(daHeaderStatus = 0x1D02),
            usbModeLabel = "BROM",
            da = testDa(payloadSize = daPayload.size),
            scatter = testScatter(part),
            partitions = listOf(part),
            downloadMode = MtkDownloadMode.DOWNLOAD_ONLY,
            authFile = null,
            options = MtkSpOptions(),
            streamOpener = { _, _ -> ByteArrayInputStream(daPayload) },
            onBanner = { _, _ -> },
            onChipInfo = {},
            onLog = { _, _ -> },
            onProgress = {}
        )
        assertTrue(daRejected.isFailure)
        assertTrue(daRejected.exceptionOrNull()?.message?.contains("0x1D02") == true)

        // DA NACK mid-transfer aborts cleanly
        val nackRes = MtkProtocolEngine.runDownloadWithTransport(
            transport = SimulatedMtkTransport(nackDataChunk = true),
            usbModeLabel = "BROM",
            da = testDa(payloadSize = daPayload.size),
            scatter = testScatter(part),
            partitions = listOf(part),
            downloadMode = MtkDownloadMode.DOWNLOAD_ONLY,
            authFile = null,
            options = MtkSpOptions(),
            streamOpener = { path, _ ->
                if (path?.endsWith(".bin") == true) ByteArrayInputStream(daPayload)
                else ByteArrayInputStream(bootPayload)
            },
            onBanner = { _, _ -> },
            onChipInfo = {},
            onLog = { _, _ -> },
            onProgress = {}
        )
        assertTrue(nackRes.isFailure)
        assertTrue(nackRes.exceptionOrNull()?.message?.contains("NACK") == true)
    }

    @Test
    fun simulatedMtkChecksumMismatchHandledWithGodModeToggle() = runTest {
        val daPayload = ByteArray(32) { 0x55 }
        val bootPayload = ByteArray(256) { 0x66 }
        val part = testPartition(sizeBytes = bootPayload.size.toLong())

        val rejected = MtkProtocolEngine.runDownloadWithTransport(
            transport = SimulatedMtkTransport(daPayloadStatus = 0x7017),
            usbModeLabel = "BROM",
            da = testDa(payloadSize = daPayload.size),
            scatter = testScatter(part),
            partitions = listOf(part),
            downloadMode = MtkDownloadMode.DOWNLOAD_ONLY,
            authFile = null,
            options = MtkSpOptions(ignoreDaChecksumMismatch = false),
            streamOpener = { _, _ -> ByteArrayInputStream(daPayload) },
            onBanner = { _, _ -> },
            onChipInfo = {},
            onLog = { _, _ -> },
            onProgress = {}
        )
        assertTrue(rejected.isFailure)
        assertTrue(rejected.exceptionOrNull()?.message?.contains("0x7017") == true)

        val bypassed = MtkProtocolEngine.runDownloadWithTransport(
            transport = SimulatedMtkTransport(daPayloadStatus = 0x7017),
            usbModeLabel = "BROM",
            da = testDa(payloadSize = daPayload.size),
            scatter = testScatter(part),
            partitions = listOf(part),
            downloadMode = MtkDownloadMode.DOWNLOAD_ONLY,
            authFile = null,
            options = MtkSpOptions(ignoreDaChecksumMismatch = true, rebootDeviceAfterOp = false),
            streamOpener = { path, _ ->
                if (path?.endsWith(".bin") == true) ByteArrayInputStream(daPayload)
                else ByteArrayInputStream(bootPayload)
            },
            onBanner = { _, _ -> },
            onChipInfo = {},
            onLog = { _, _ -> },
            onProgress = {}
        )
        assertTrue(bypassed.isSuccess)
    }
}
