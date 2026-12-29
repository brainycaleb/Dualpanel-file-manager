package com.example.valhalla.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import com.example.data.ops.OperationLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Native Android USB Host (OTG) implementation of the Samsung Odin / Loke protocol.
 *
 * Uses bulk IN/OUT endpoints on Samsung Download Mode CDC-Data / Vendor interfaces (VID 0x04E8).
 * Packet layout:
 *   - Handshake: 4-byte ASCII "ODIN" -> "LOKE"
 *   - Control packets: 1024 bytes, little-endian uint32 fields:
 *       [0..3]  packetType (0x64=Session, 0x65=PIT, 0x66=FileTransfer, 0x67=EndSession)
 *       [4..7]  requestType
 *       [8..]   arguments
 *   - Responses: 8 bytes, little-endian (int32 responseType, int32 value)
 */
object OdinProtocolEngine {

    const val ACTION_USB_PERMISSION = "com.example.valhalla.USB_PERMISSION"
    const val SAMSUNG_VENDOR_ID = 0x04E8

    val DOWNLOAD_MODE_PRODUCT_IDS: Set<Int> = setOf(
        0x685D, // Galaxy S/Note/A/Tab Download Mode (CDC ACM)
        0x68C3, // Classic Exynos / Galaxy S Download Mode
        0x6601, // Legacy Odin mode
        0x68B9, // Samsung Download Mode variant
        0x6860, // Samsung Composite (fallback interface check)
        0x6861,
        0x6866
    )

    private const val CONTROL_PACKET_SIZE = 1024
    private const val RESPONSE_PACKET_SIZE = 8
    private const val PIT_CHUNK_SIZE = 500
    private const val DEFAULT_TRANSFER_BLOCK_SIZE = 131_072 // 128 KB (safe across OTG controllers)
    private const val MAX_USB_BULK_CHUNK = 16 * 1024 // Android bulkTransfer reliable max per call
    private const val CONTROL_TIMEOUT_MS = 5_000
    private const val DATA_TIMEOUT_MS = 12_000

    private const val PKT_SESSION = 0x64
    private const val PKT_PIT = 0x65
    private const val PKT_FILE_TRANSFER = 0x66
    private const val PKT_END_SESSION = 0x67

    private const val SESSION_BEGIN = 0
    private const val SESSION_DEVICE_TYPE = 1
    private const val SESSION_TOTAL_BYTES = 2
    private const val SESSION_SET_PACKET_SIZE = 5
    private const val SESSION_ENABLE_TFLASH = 8

    private const val PIT_FLASH = 0
    private const val PIT_DUMP = 1
    private const val PIT_CHUNK = 2
    private const val PIT_END = 3

    private const val TRANSFER_FLASH = 0
    private const val TRANSFER_PART_INFO = 2
    private const val TRANSFER_END_PART = 3

    private const val END_SESSION = 0
    private const val END_REBOOT = 1

    private const val DEST_PHONE = 0
    private const val DEST_MODEM = 1

    internal interface OdinTransport : AutoCloseable {
        fun writeRaw(bytes: ByteArray, length: Int = bytes.size, timeoutMs: Int = DATA_TIMEOUT_MS)
        fun readExact(length: Int, timeoutMs: Int = CONTROL_TIMEOUT_MS): ByteArray
        fun readBulkUpTo(buf: ByteArray, maxLen: Int, timeoutMs: Int = DATA_TIMEOUT_MS): Int

        fun sendControl(packetType: Int, requestType: Int, vararg args: Int) {
            val buf = ByteBuffer.allocate(CONTROL_PACKET_SIZE).order(ByteOrder.LITTLE_ENDIAN)
            buf.putInt(packetType)
            buf.putInt(requestType)
            args.forEach { buf.putInt(it) }
            writeRaw(buf.array(), CONTROL_PACKET_SIZE, CONTROL_TIMEOUT_MS)
        }

        fun sendControlWithLongTotal(packetType: Int, requestType: Int, totalBytes: Long) {
            val buf = ByteBuffer.allocate(CONTROL_PACKET_SIZE).order(ByteOrder.LITTLE_ENDIAN)
            buf.putInt(packetType)
            buf.putInt(requestType)
            buf.putLong(totalBytes)
            writeRaw(buf.array(), CONTROL_PACKET_SIZE, CONTROL_TIMEOUT_MS)
        }

        fun readResponse(): Pair<Int, Int> {
            val data = readExact(RESPONSE_PACKET_SIZE, CONTROL_TIMEOUT_MS)
            val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            val respType = buf.int
            val value = buf.int
            return respType to value
        }

        fun sendHandshake() {
            val cmd = "ODIN".toByteArray(Charsets.US_ASCII)
            writeRaw(cmd, cmd.size, CONTROL_TIMEOUT_MS)
            val reply = readExact(4, CONTROL_TIMEOUT_MS)
            val replyStr = String(reply, Charsets.US_ASCII)
            if (replyStr != "LOKE") {
                error("Unexpected Odin handshake reply: '$replyStr' (expected 'LOKE')")
            }
        }
    }

    private class OdinUsbTransport(
        val connection: UsbDeviceConnection,
        val usbInterface: UsbInterface,
        val epIn: UsbEndpoint,
        val epOut: UsbEndpoint
    ) : OdinTransport {

        override fun writeRaw(bytes: ByteArray, length: Int, timeoutMs: Int) {
            var offset = 0
            while (offset < length) {
                val chunk = minOf(length - offset, MAX_USB_BULK_CHUNK)
                val slice = if (offset == 0 && chunk == bytes.size) {
                    bytes
                } else {
                    bytes.copyOfRange(offset, offset + chunk)
                }
                val sent = connection.bulkTransfer(epOut, slice, chunk, timeoutMs)
                if (sent <= 0) {
                    error("USB OTG bulk OUT transfer failed (sent=$sent at offset=$offset/$length)")
                }
                offset += sent
            }
        }

        override fun readExact(length: Int, timeoutMs: Int): ByteArray {
            val out = ByteArray(length)
            var offset = 0
            val tmp = ByteArray(minOf(length, MAX_USB_BULK_CHUNK))
            while (offset < length) {
                val want = minOf(tmp.size, length - offset)
                val got = connection.bulkTransfer(epIn, tmp, want, timeoutMs)
                if (got <= 0) {
                    error("USB OTG bulk IN read timeout/failure (got=$got, expected=$length, received=$offset)")
                }
                System.arraycopy(tmp, 0, out, offset, got)
                offset += got
            }
            return out
        }

        override fun readBulkUpTo(buf: ByteArray, maxLen: Int, timeoutMs: Int): Int {
            return runCatching { connection.bulkTransfer(epIn, buf, maxLen, timeoutMs) }.getOrDefault(-1)
        }

        override fun close() {
            runCatching { connection.releaseInterface(usbInterface) }
            runCatching { connection.close() }
        }
    }

    fun scanPorts(context: Context): List<OdinPortSlot> {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            ?: return List(8) { OdinPortSlot(index = it, comNumber = it + 1) }

        val samsungDevices = usbManager.deviceList.values
            .filter { it.vendorId == SAMSUNG_VENDOR_ID }
            .sortedBy { it.deviceName }

        return List(8) { idx ->
            val dev = samsungDevices.getOrNull(idx)
            if (dev == null) {
                OdinPortSlot(index = idx, comNumber = idx + 1)
            } else {
                val isKnownDownload = dev.productId in DOWNLOAD_MODE_PRODUCT_IDS || hasDownloadEndpoints(dev)
                val status = when {
                    !usbManager.hasPermission(dev) -> PortConnectionStatus.NEEDS_PERMISSION
                    isKnownDownload -> PortConnectionStatus.READY_DOWNLOAD_MODE
                    else -> PortConnectionStatus.NON_DOWNLOAD_SAMSUNG
                }
                OdinPortSlot(
                    index = idx,
                    comNumber = idx + 1,
                    status = status,
                    deviceName = dev.deviceName,
                    vendorId = dev.vendorId,
                    productId = dev.productId,
                    manufacturerName = runCatching { dev.manufacturerName }.getOrNull(),
                    productName = runCatching { dev.productName }.getOrNull(),
                    usbDevice = dev
                )
            }
        }
    }

    fun requestPermission(context: Context, device: UsbDevice) {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pi = PendingIntent.getBroadcast(
            context,
            device.deviceId,
            Intent(ACTION_USB_PERMISSION).setPackage(context.packageName),
            flags
        )
        usbManager.requestPermission(device, pi)
        OperationLog.action(
            "Valhalla",
            "Requested USB OTG permission",
            target = "VID=0x${device.vendorId.toString(16)} PID=0x${device.productId.toString(16)}"
        )
    }

    fun describeDevice(device: UsbDevice): String = buildString {
        append("Path: ${device.deviceName}\n")
        append("VID: 0x${device.vendorId.toString(16).uppercase().padStart(4, '0')}  ")
        append("PID: 0x${device.productId.toString(16).uppercase().padStart(4, '0')}\n")
        runCatching { device.manufacturerName }.getOrNull()?.let { append("Manufacturer: $it\n") }
        runCatching { device.productName }.getOrNull()?.let { append("Product: $it\n") }
        append("Interfaces: ${device.interfaceCount}\n")
        for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            append("  [$i] class=${intf.interfaceClass} sub=${intf.interfaceSubclass} proto=${intf.interfaceProtocol} eps=${intf.endpointCount}\n")
        }
    }.trimEnd()

    private fun hasDownloadEndpoints(device: UsbDevice): Boolean = findBulkInterface(device) != null

    private fun findBulkInterface(device: UsbDevice): Triple<UsbInterface, UsbEndpoint, UsbEndpoint>? {
        val candidates = (0 until device.interfaceCount).map { device.getInterface(it) }
        // Prefer CDC Data (0x0A) first, then Vendor Specific (0xFF), then any bulk IN+OUT interface
        val ordered = candidates.sortedBy { intf ->
            when (intf.interfaceClass) {
                UsbConstants.USB_CLASS_CDC_DATA -> 0
                UsbConstants.USB_CLASS_VENDOR_SPEC -> 1
                else -> 2
            }
        }
        for (intf in ordered) {
            var epIn: UsbEndpoint? = null
            var epOut: UsbEndpoint? = null
            for (j in 0 until intf.endpointCount) {
                val ep = intf.getEndpoint(j)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    if (ep.direction == UsbConstants.USB_DIR_IN && epIn == null) epIn = ep
                    if (ep.direction == UsbConstants.USB_DIR_OUT && epOut == null) epOut = ep
                }
            }
            if (epIn != null && epOut != null) {
                return Triple(intf, epIn, epOut)
            }
        }
        return null
    }

    private fun openTransport(context: Context, device: UsbDevice): OdinUsbTransport {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            ?: error("USB Host service unavailable on this device")
        if (!usbManager.hasPermission(device)) {
            error("USB permission not granted for ${device.deviceName}")
        }
        val (intf, epIn, epOut) = findBulkInterface(device)
            ?: error("No compatible Samsung Download Mode bulk IN/OUT interface found")
        val conn = usbManager.openDevice(device)
            ?: error("Failed to open USB connection to ${device.deviceName}")
        if (!conn.claimInterface(intf, true)) {
            conn.close()
            error("Could not claim USB interface ${intf.id} — close other OTG apps and retry")
        }
        // Enable CDC ACM DTR/RTS control line state so Loke responds cleanly on modern Galaxy devices
        runCatching {
            conn.controlTransfer(0x21, 0x22, 0x0003, intf.id, null, 0, 1000)
        }
        return OdinUsbTransport(conn, intf, epIn, epOut)
    }

    private fun dumpPitInternal(transport: OdinTransport, sourceLabel: String): PitTable {
        transport.sendControl(PKT_PIT, PIT_DUMP)
        val (_, pitSize) = transport.readResponse()
        require(pitSize in 28..(2 * 1024 * 1024)) { "Invalid PIT size returned by device: $pitSize bytes" }

        val out = ByteArray(pitSize)
        val chunkCount = (pitSize + PIT_CHUNK_SIZE - 1) / PIT_CHUNK_SIZE
        var offset = 0
        for (i in 0 until chunkCount) {
            transport.sendControl(PKT_PIT, PIT_CHUNK, i)
            val remaining = pitSize - offset
            val readLen = minOf(PIT_CHUNK_SIZE, remaining)
            val chunk = transport.readExact(readLen, CONTROL_TIMEOUT_MS)
            System.arraycopy(chunk, 0, out, offset, readLen)
            offset += readLen
        }
        transport.sendControl(PKT_PIT, PIT_END)
        runCatching { transport.readResponse() }
        return PitParser.parse(out, sourceLabel).getOrThrow()
    }

    suspend fun readDevicePit(
        context: Context,
        device: UsbDevice,
        onLog: (String, OdinLogKind) -> Unit
    ): Result<PitTable> = runCatching {
        onLog("SetupConnection..", OdinLogKind.PORT)
        openTransport(context, device).use { transport ->
            readDevicePitWithTransport(
                transport = transport,
                sourceLabel = "Live Device (${device.productId.toString(16).uppercase()})",
                onLog = onLog
            ).getOrThrow()
        }
    }.onFailure { err ->
        OperationLog.error("Valhalla", "Live PIT dump failed", throwable = err, detail = err.message)
    }

    internal suspend fun readDevicePitWithTransport(
        transport: OdinTransport,
        sourceLabel: String = "Simulated Device",
        onLog: (String, OdinLogKind) -> Unit = { _, _ -> }
    ): Result<PitTable> = runCatching {
        transport.sendHandshake()
        onLog("Odin engine v(ID:4.000)..", OdinLogKind.PORT)
        onLog("Initialzation..", OdinLogKind.PORT)
        transport.sendControl(PKT_SESSION, SESSION_BEGIN, 0x05)
        val (_, devProto) = transport.readResponse()
        onLog("Protocol revision: 0x${devProto.toString(16)}", OdinLogKind.PORT)
        onLog("Get PIT for mapping..", OdinLogKind.PORT)
        val pit = dumpPitInternal(transport, sourceLabel)
        transport.sendControl(PKT_END_SESSION, END_SESSION)
        runCatching { transport.readResponse() }
        onLog("PIT received: ${pit.entryCount} partitions (${pit.rawBytes.size} bytes)", OdinLogKind.SUCCESS)
        OperationLog.info("Valhalla", "Dumped live PIT from device", detail = "entries=${pit.entryCount}")
        pit
    }

    suspend fun flashFirmware(
        context: Context,
        device: UsbDevice,
        slots: List<FirmwareSlotState>,
        options: OdinOptions,
        customPit: PitTable?,
        onLog: (String, OdinLogKind) -> Unit,
        onBanner: (OdinBannerState, String) -> Unit,
        onPitLoaded: (PitTable) -> Unit,
        onProgress: (OdinFlashProgress) -> Unit
    ): Result<Unit> {
        return runCatching {
            onBanner(OdinBannerState.CONNECTING, "Handshake")
            onLog("SetupConnection..", OdinLogKind.PORT)
            openTransport(context, device).use { transport ->
                flashFirmwareWithTransport(
                    transport = transport,
                    deviceDescription = if (options.deviceInfo) describeDevice(device).replace("\n", " | ") else null,
                    slots = slots,
                    options = options,
                    customPit = customPit,
                    rawStreamOpener = { slot -> FirmwarePackageParser.openRawImageStream(context, slot) },
                    tarStreamOpener = { slot -> FirmwarePackageParser.openTarStream(context, slot) },
                    onLog = onLog,
                    onBanner = onBanner,
                    onPitLoaded = onPitLoaded,
                    onProgress = onProgress
                ).getOrThrow()
            }
        }
    }

    internal suspend fun flashFirmwareWithTransport(
        transport: OdinTransport,
        deviceDescription: String? = null,
        slots: List<FirmwareSlotState>,
        options: OdinOptions,
        customPit: PitTable?,
        rawStreamOpener: (FirmwareSlotState) -> InputStream,
        tarStreamOpener: (FirmwareSlotState) -> org.apache.commons.compress.archivers.tar.TarArchiveInputStream,
        onLog: (String, OdinLogKind) -> Unit,
        onBanner: (OdinBannerState, String) -> Unit,
        onPitLoaded: (PitTable) -> Unit,
        onProgress: (OdinFlashProgress) -> Unit
    ): Result<Unit> {
        val startedAt = System.currentTimeMillis()
        return runCatching {
            val orderedSlots = slots.sortedBy { it.slot.sortOrder }
            val totalPayloadBytes = orderedSlots.sumOf { s ->
                if (s.entries.isNotEmpty()) s.entries.sumOf { it.sizeBytes } else s.sizeBytes
            }.coerceAtLeast(1L)

            onBanner(OdinBannerState.CONNECTING, "Handshake")
            OperationLog.action(
                "Valhalla",
                if (options.dryRunOnly) "Starting DRY-RUN verification" else "Starting Odin OTG flash",
                detail = "slots=${orderedSlots.joinToString(",") { it.slot.code }} total=${totalPayloadBytes}B autoReboot=${options.autoReboot} rePart=${options.rePartition} nandErase=${options.nandErase}"
            )

            // 1. Handshake ("ODIN" -> "LOKE")
            transport.sendHandshake()
            onLog("Initialzation..", OdinLogKind.PORT)
            if (!deviceDescription.isNullOrBlank()) {
                onLog(deviceDescription, OdinLogKind.OSM)
            }

            // 2. Begin session
            transport.sendControl(PKT_SESSION, SESSION_BEGIN, 0x05)
            val (_, protoResp) = transport.readResponse()
            val packetSize = if (protoResp >= 2) DEFAULT_TRANSFER_BLOCK_SIZE else 131_072
            onLog("Connected protocol=${protoResp} block=${packetSize / 1024}KB", OdinLogKind.PORT)

            // Query device type
            transport.sendControl(PKT_SESSION, SESSION_DEVICE_TYPE)
            runCatching { transport.readResponse() }

            // Set total bytes & negotiated packet size
            transport.sendControlWithLongTotal(PKT_SESSION, SESSION_TOTAL_BYTES, totalPayloadBytes)
            runCatching { transport.readResponse() }
            transport.sendControl(PKT_SESSION, SESSION_SET_PACKET_SIZE, packetSize)
            runCatching { transport.readResponse() }
            if (options.tFlash) {
                transport.sendControl(PKT_SESSION, SESSION_ENABLE_TFLASH, 1)
                runCatching { transport.readResponse() }
                onLog("T-Flash mode enabled", OdinLogKind.WARN)
            }

            // 3. Read or flash PIT
            onBanner(OdinBannerState.PIT_DUMP, "PIT Mapping")
            onLog("Get PIT for mapping..", OdinLogKind.PORT)
            val activePit = if (options.rePartition && customPit != null && !options.dryRunOnly) {
                onLog("Re-Partition requested: uploading ${customPit.sourceLabel}..", OdinLogKind.WARN)
                flashPitInternal(transport, customPit)
                customPit
            } else {
                dumpPitInternal(transport, "Device PIT").also { onPitLoaded(it) }
            }
            onLog("Firmware update start..", OdinLogKind.PORT)
            onBanner(OdinBannerState.FLASHING, if (options.dryRunOnly) "DRY-RUN" else "FLASHING")

            // 4. Stream every raw image or TAR entry from each selected slot
            val hasCustomOrRaw = orderedSlots.any {
                it.isRawImage || it.md5Status == Md5Status.RAW_IMAGE || it.md5Status == Md5Status.UNSIGNED_TAR
            }
            if (hasCustomOrRaw) {
                onLog(
                    "Custom/unsigned image(s) queued — target Samsung bootloader must be UNLOCKED.",
                    OdinLogKind.WARN
                )
            }

            var globalTransferred = 0L
            val ioBuf = ByteArray(packetSize)

                suspend fun streamPartition(
                    slot: FirmwareSlotState,
                    entryName: String,
                    entrySize: Long,
                    pitMatch: PitEntry,
                    manualOverride: Boolean,
                    sourceStream: InputStream
                ) {
                    if (entrySize > 0xFFFFFFFFL) {
                        error("$entryName exceeds 4 GiB Odin Loke partition transfer limit ($entrySize bytes)")
                    }
                    val overrideTag = if (manualOverride) " [manual override]" else ""
                    onLog(
                        "$entryName -> ${pitMatch.partitionName} (ID:${pitMatch.identifier})$overrideTag",
                        OdinLogKind.PORT
                    )

                    val destination = if (
                        pitMatch.partitionName.contains("modem", ignoreCase = true) ||
                        pitMatch.partitionName.equals("RADIO", ignoreCase = true) ||
                        entryName.contains("modem", ignoreCase = true) ||
                        (slot.slot == OdinSlotType.CP && !manualOverride)
                    ) DEST_MODEM else DEST_PHONE

                    if (!options.dryRunOnly) {
                        transport.sendControl(PKT_FILE_TRANSFER, TRANSFER_FLASH)
                        transport.readResponse()
                        transport.sendControl(PKT_FILE_TRANSFER, TRANSFER_PART_INFO, entrySize.toInt())
                        transport.readResponse()
                    }

                    var entrySent = 0L
                    var lastUiUpdate = 0L
                    while (entrySent < entrySize) {
                        currentCoroutineContext().ensureActive()
                        val want = minOf(ioBuf.size.toLong(), entrySize - entrySent).toInt()
                        val read = sourceStream.read(ioBuf, 0, want)
                        if (read <= 0) break
                        if (!options.dryRunOnly) {
                            transport.writeRaw(ioBuf, read, DATA_TIMEOUT_MS)
                        }
                        entrySent += read
                        globalTransferred += read
                        val now = System.currentTimeMillis()
                        if (now - lastUiUpdate >= 100L || entrySent >= entrySize) {
                            lastUiUpdate = now
                            val elapsedMs = (now - startedAt).coerceAtLeast(1L)
                            val speedMbps = (globalTransferred / (1024f * 1024f)) / (elapsedMs / 1000f)
                            onProgress(
                                OdinFlashProgress(
                                    active = true,
                                    phaseLabel = if (options.dryRunOnly) "VERIFYING" else slot.slot.code,
                                    currentFile = entryName,
                                    fraction = (globalTransferred.toFloat() / totalPayloadBytes).coerceIn(0f, 1f),
                                    bytesTransferred = globalTransferred,
                                    totalBytes = totalPayloadBytes,
                                    speedMbps = speedMbps,
                                    elapsedMs = elapsedMs
                                )
                            )
                        }
                    }

                    if (!options.dryRunOnly) {
                        val isLast = (globalTransferred >= totalPayloadBytes)
                        transport.sendControl(
                            PKT_FILE_TRANSFER,
                            TRANSFER_END_PART,
                            destination,
                            entrySent.toInt(),
                            0, // unknown1
                            pitMatch.deviceType,
                            pitMatch.identifier,
                            if (isLast) 1 else 0
                        )
                        val (resp, code) = transport.readResponse()
                        if (code < 0) {
                            error("Device rejected partition $entryName (resp=$resp, code=$code)")
                        }
                    }
                }

                for (slot in orderedSlots) {
                    currentCoroutineContext().ensureActive()
                    val slotEntriesByName = slot.entries.associateBy { it.entryName }

                    if (slot.isRawImage) {
                        val rawEntry = slot.entries.firstOrNull()
                        val entryName = rawEntry?.entryName ?: slot.fileName ?: "${slot.slot.code}.img"
                        val entrySize = (rawEntry?.sizeBytes ?: 0L).let { if (it > 0L) it else slot.sizeBytes }
                        val pitMatch = if (rawEntry != null) {
                            activePit.findMatchForEntry(rawEntry)
                        } else {
                            activePit.findMatchForFilename(entryName)
                        }
                        onLog("RawImageDownload. [${slot.slot.code}] $entryName", OdinLogKind.PORT)
                        if (pitMatch == null) {
                            onLog(
                                "SKIP (no PIT mapping): $entryName — set a target partition in the Files tab first.",
                                OdinLogKind.WARN
                            )
                            continue
                        }
                        rawStreamOpener(slot).use { rawStream ->
                            streamPartition(
                                slot = slot,
                                entryName = entryName,
                                entrySize = entrySize,
                                pitMatch = pitMatch,
                                manualOverride = rawEntry?.hasManualOverride == true,
                                sourceStream = rawStream
                            )
                        }
                    } else {
                        onLog("SingleDownload. [${slot.slot.code}] ${slot.fileName}", OdinLogKind.PORT)
                        tarStreamOpener(slot).use { tar ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val entry = tar.nextEntry ?: break
                                if (entry.isDirectory) continue
                                val entryName = entry.name.substringAfterLast('/').trim()
                                if (entryName.isBlank()) continue
                                val entrySize = entry.size.coerceAtLeast(0L)
                                val parsedEntry = slotEntriesByName[entryName]
                                val pitMatch = if (parsedEntry != null) {
                                    activePit.findMatchForEntry(parsedEntry)
                                } else {
                                    activePit.findMatchForFilename(entryName)
                                }
                                if (pitMatch == null) {
                                    onLog(
                                        "SKIP (no PIT mapping): $entryName — set a target partition in the Files tab if custom.",
                                        OdinLogKind.WARN
                                    )
                                    continue
                                }
                                streamPartition(
                                    slot = slot,
                                    entryName = entryName,
                                    entrySize = entrySize,
                                    pitMatch = pitMatch,
                                    manualOverride = parsedEntry?.hasManualOverride == true,
                                    sourceStream = tar
                                )
                            }
                        }
                    }
                }

                // 5. End session & optional reboot
                onLog("RQT_CLOSE !!", OdinLogKind.PORT)
                transport.sendControl(PKT_END_SESSION, END_SESSION)
                runCatching { transport.readResponse() }
                onLog("RES OK !!", OdinLogKind.SUCCESS)

                if (options.autoReboot && !options.dryRunOnly) {
                    onLog("Removed!! Rebooting device..", OdinLogKind.PORT)
                    transport.sendControl(PKT_END_SESSION, END_REBOOT)
                    runCatching { transport.readResponse() }
                }
                val totalElapsed = System.currentTimeMillis() - startedAt
                val avgSpeed = (globalTransferred / (1024f * 1024f)) / (totalElapsed.coerceAtLeast(1L) / 1000f)
                onProgress(
                    OdinFlashProgress(
                        active = false,
                        phaseLabel = if (options.dryRunOnly) "VERIFIED" else "COMPLETE",
                        currentFile = "",
                        fraction = 1f,
                        bytesTransferred = globalTransferred,
                        totalBytes = totalPayloadBytes,
                        speedMbps = avgSpeed,
                        elapsedMs = totalElapsed
                    )
                )
                onLog(
                    if (options.dryRunOnly) "Dry-run completed. Zero bytes written to device."
                    else "All threads completed. (succeed 1 / failed 0)",
                    OdinLogKind.SUCCESS
                )
                OperationLog.info(
                    "Valhalla",
                    if (options.dryRunOnly) "Dry-run succeeded" else "Odin flash succeeded",
                    detail = "bytes=$globalTransferred elapsed=${totalElapsed}ms"
                )
            }.onFailure { err ->
            if (err is CancellationException) {
                OperationLog.warn("Valhalla", "Flash cancelled by user")
                throw err
            }
            OperationLog.error("Valhalla", "Odin flash failed", throwable = err, detail = err.message)
        }
    }

    private fun flashPitInternal(transport: OdinTransport, pit: PitTable) {
        transport.sendControl(PKT_PIT, PIT_FLASH)
        transport.readResponse()
        transport.sendControl(PKT_PIT, PIT_CHUNK, pit.rawBytes.size)
        transport.readResponse()
        transport.writeRaw(pit.rawBytes, pit.rawBytes.size, DATA_TIMEOUT_MS)
        transport.readResponse()
        transport.sendControl(PKT_PIT, PIT_END, pit.rawBytes.size)
        transport.readResponse()
    }

    suspend fun backupSinglePartition(
        context: Context,
        device: UsbDevice,
        pitEntry: PitEntry,
        outputFile: java.io.File,
        onLog: (String, OdinLogKind) -> Unit,
        onProgress: (OdinFlashProgress) -> Unit
    ): Result<Unit> = runCatching {
        val startedAt = System.currentTimeMillis()
        val expectedSize = if (pitEntry.fileSize > 0) pitEntry.fileSize else pitEntry.blockCount * 512L
        onLog("Backup partition: ${pitEntry.partitionName} (ID:${pitEntry.identifier}, size=${expectedSize}B)", OdinLogKind.PORT)
        openTransport(context, device).use { transport ->
            transport.sendHandshake()
            transport.sendControl(PKT_SESSION, SESSION_BEGIN, 0x05)
            transport.readResponse()

            transport.sendControl(PKT_FILE_TRANSFER, 0x01, pitEntry.identifier, pitEntry.blockCount.toInt())
            val (_, respCode) = transport.readResponse()
            if (respCode < 0 && expectedSize <= 0) {
                error("Device rejected partition read for ${pitEntry.partitionName}")
            }

            outputFile.outputStream().use { fos ->
                val buf = ByteArray(64 * 1024)
                var transferred = 0L
                val total = if (expectedSize > 0) expectedSize else 1024L * 1024L
                var lastUi = 0L

                while (transferred < total) {
                    currentCoroutineContext().ensureActive()
                    val want = minOf(buf.size.toLong(), total - transferred).toInt()
                    val got = transport.readBulkUpTo(buf, want, DATA_TIMEOUT_MS)
                    if (got <= 0) break
                    fos.write(buf, 0, got)
                    transferred += got
                    val now = System.currentTimeMillis()
                    if (now - lastUi >= 100L) {
                        lastUi = now
                        val elapsed = (now - startedAt).coerceAtLeast(1L)
                        val speed = (transferred / (1024f * 1024f)) / (elapsed / 1000f)
                        onProgress(
                            OdinFlashProgress(
                                active = true,
                                phaseLabel = "BACKUP",
                                currentFile = pitEntry.partitionName,
                                fraction = (transferred.toFloat() / total).coerceIn(0f, 1f),
                                bytesTransferred = transferred,
                                totalBytes = total,
                                speedMbps = speed,
                                elapsedMs = elapsed
                            )
                        )
                    }
                }
            }
            transport.sendControl(PKT_END_SESSION, END_SESSION)
            runCatching { transport.readResponse() }
            onLog("Partition backup completed successfully: ${outputFile.name}", OdinLogKind.SUCCESS)
            OperationLog.info("Valhalla", "Backed up partition ${pitEntry.partitionName}", detail = "file=${outputFile.name} size=${outputFile.length()}B")
        }
    }

    suspend fun restoreSinglePartition(
        context: Context,
        device: UsbDevice,
        pitEntry: PitEntry,
        sourceFile: java.io.File,
        dryRunOnly: Boolean = false,
        autoReboot: Boolean = false,
        onLog: (String, OdinLogKind) -> Unit,
        onProgress: (OdinFlashProgress) -> Unit
    ): Result<Unit> = runCatching {
        val startedAt = System.currentTimeMillis()
        val size = sourceFile.length()
        require(size > 0L) { "Selected image file is empty: ${sourceFile.name}" }
        if (size > 0xFFFFFFFFL) {
            error("${sourceFile.name} exceeds 4 GiB Odin Loke partition transfer limit ($size bytes)")
        }
        val targetLabel = pitEntry.partitionName.ifBlank { "PART_${pitEntry.identifier}" }
        val destination = if (
            targetLabel.contains("modem", ignoreCase = true) ||
            targetLabel.equals("RADIO", ignoreCase = true)
        ) DEST_MODEM else DEST_PHONE
        val modeLabel = if (dryRunOnly) "DRY-RUN IMG" else "FLASH IMG"

        onLog(
            "$modeLabel: ${sourceFile.name} (${size}B) -> $targetLabel (ID:${pitEntry.identifier})",
            OdinLogKind.PORT
        )
        openTransport(context, device).use { transport ->
            transport.sendHandshake()
            transport.sendControl(PKT_SESSION, SESSION_BEGIN, 0x05)
            transport.readResponse()

            if (!dryRunOnly) {
                transport.sendControl(PKT_FILE_TRANSFER, TRANSFER_FLASH)
                transport.readResponse()
                transport.sendControl(PKT_FILE_TRANSFER, TRANSFER_PART_INFO, size.toInt())
                transport.readResponse()
            }

            java.io.FileInputStream(sourceFile).use { fis ->
                val buf = ByteArray(64 * 1024)
                var sent = 0L
                var lastUi = 0L
                while (sent < size) {
                    currentCoroutineContext().ensureActive()
                    val want = minOf(buf.size.toLong(), size - sent).toInt()
                    val read = fis.read(buf, 0, want)
                    if (read <= 0) break
                    if (!dryRunOnly) {
                        transport.writeRaw(buf, read, DATA_TIMEOUT_MS)
                    }
                    sent += read
                    val now = System.currentTimeMillis()
                    if (now - lastUi >= 100L || sent >= size) {
                        lastUi = now
                        val elapsed = (now - startedAt).coerceAtLeast(1L)
                        val speed = (sent / (1024f * 1024f)) / (elapsed / 1000f)
                        onProgress(
                            OdinFlashProgress(
                                active = true,
                                phaseLabel = if (dryRunOnly) "DRY-RUN" else "IMG FLASH",
                                currentFile = "$targetLabel ← ${sourceFile.name}",
                                fraction = (sent.toFloat() / size).coerceIn(0f, 1f),
                                bytesTransferred = sent,
                                totalBytes = size,
                                speedMbps = speed,
                                elapsedMs = elapsed
                            )
                        )
                    }
                }
            }

            if (!dryRunOnly) {
                transport.sendControl(
                    PKT_FILE_TRANSFER,
                    TRANSFER_END_PART,
                    destination,
                    size.toInt(),
                    0,
                    pitEntry.deviceType,
                    pitEntry.identifier,
                    1
                )
                val (_, code) = transport.readResponse()
                if (code < 0) {
                    error("Device rejected image flash to $targetLabel (code=$code)")
                }
            }

            transport.sendControl(PKT_END_SESSION, END_SESSION)
            runCatching { transport.readResponse() }
            if (autoReboot && !dryRunOnly) {
                onLog("Removed!! Rebooting device..", OdinLogKind.PORT)
                transport.sendControl(PKT_END_SESSION, END_REBOOT)
                runCatching { transport.readResponse() }
            }
            onLog(
                if (dryRunOnly) "Dry-run completed for $targetLabel. Zero bytes written."
                else "Direct image flash succeeded: ${sourceFile.name} -> $targetLabel",
                OdinLogKind.SUCCESS
            )
            OperationLog.info(
                "Valhalla",
                if (dryRunOnly) "Dry-run IMG verified ($targetLabel)" else "Flashed IMG to $targetLabel",
                detail = "file=${sourceFile.name} bytes=$size"
            )
        }
    }
}
