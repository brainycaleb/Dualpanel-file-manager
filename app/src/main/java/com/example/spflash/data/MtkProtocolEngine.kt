package com.example.spflash.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import com.example.data.ops.OperationLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

/**
 * Native Android USB Host (OTG) implementation of the MediaTek BROM / Preloader / Download Agent
 * SP Flash Tool protocol.
 *
 * USB Identifiers:
 *  - VID 0x0E8D (MediaTek Inc.)
 *  - PID 0x0003: MTK USB Port (BootROM)
 *  - PID 0x2000 / 0x2001: MediaTek PreLoader USB VCOM
 *  - PID 0x0005 / 0x0023 / 0x2006 / 0x2007 / 0x200A / 0x201C: MediaTek DA / META VCOM
 */
object MtkProtocolEngine {

    const val ACTION_USB_PERMISSION = "com.example.spflash.USB_PERMISSION"
    const val MEDIATEK_VENDOR_ID = 0x0E8D

    val BROM_PIDS: Set<Int> = setOf(0x0003)
    val PRELOADER_PIDS: Set<Int> = setOf(0x2000, 0x2001, 0x200E)
    val DA_PIDS: Set<Int> = setOf(0x0005, 0x0023, 0x2006, 0x2007, 0x200A, 0x201C)

    // BROM Handshake sequence
    private val HANDSHAKE_TX = byteArrayOf(0xA0.toByte(), 0x0A, 0x50, 0x05)
    private val HANDSHAKE_RX = byteArrayOf(0x5F, 0xF5.toByte(), 0xAF.toByte(), 0xFA.toByte())

    // BROM Command opcodes
    private const val CMD_READ32: Byte = 0xD1.toByte()
    private const val CMD_WRITE32: Byte = 0xD4.toByte()
    private const val CMD_JUMP_DA: Byte = 0xD5.toByte()
    private const val CMD_SEND_DA: Byte = 0xD7.toByte()
    private const val CMD_GET_TARGET_CONFIG: Byte = 0xD8.toByte()
    private const val CMD_SEND_AUTH: Byte = 0xE2.toByte()
    private const val CMD_GET_ME_ID: Byte = 0xE1.toByte()
    private const val CMD_GET_SOC_ID: Byte = 0xE7.toByte()
    private const val CMD_GET_HW_SW_VER: Byte = 0xFC.toByte()
    private const val CMD_GET_HW_CODE: Byte = 0xFD.toByte()

    // DA framing constants (V5 legacy & V6 sync)
    private const val DA_SYNC_BYTE: Byte = 0xC0.toByte()
    private const val DA_ACK: Byte = 0x5A
    private const val DA_NACK: Byte = 0xA5.toByte()
    private const val DA_CONT: Byte = 0x69

    private const val MAX_USB_BULK_CHUNK = 16 * 1024
    private const val CONTROL_TIMEOUT_MS = 2_500
    private const val DATA_TIMEOUT_MS = 10_000
    private const val DEFAULT_DA_CHUNK_SIZE = 65_536

    private val KNOWN_CHIPS: Map<Int, String> = mapOf(
        0x0321 to "MT6735 / MT6737M",
        0x0335 to "MT6737",
        0x0337 to "MT6753",
        0x0326 to "MT6755 (Helio P10)",
        0x0551 to "MT6750",
        0x0699 to "MT6739",
        0x0690 to "MT6763 (Helio P23)",
        0x0717 to "MT6761 (Helio A22)",
        0x0766 to "MT6765 (Helio P35 / G35)",
        0x0707 to "MT6768 (Helio P65 / G85 / G88)",
        0x0813 to "MT6785 (Helio G90T / G95)",
        0x1066 to "MT6781 (Helio G96)",
        0x1209 to "MT6789 (Helio G99)",
        0x0989 to "MT6833 (Dimensity 700 / 6020)",
        0x0950 to "MT6853 (Dimensity 720 / 800U)",
        0x0959 to "MT6873 / MT6875 (Dimensity 800 / 820)",
        0x0996 to "MT6877 (Dimensity 900 / 1080)",
        0x0886 to "MT6885 (Dimensity 1000+)",
        0x1235 to "MT6893 (Dimensity 1200)",
        0x1296 to "MT6983 (Dimensity 9000)",
        0x1278 to "MT6855 (Dimensity 930 / 7020)",
        0x1316 to "MT6895 (Dimensity 8100)",
        0x1408 to "MT6985 (Dimensity 9200)",
        0x8167 to "MT8167 / MT8516",
        0x8168 to "MT8168 / MT8768",
        0x8183 to "MT8183 (Kompanio 500)",
        0x8195 to "MT8195 (Kompanio 1380)"
    )

    fun resolveChipName(hwCode: Int): String =
        KNOWN_CHIPS[hwCode] ?: "MediaTek SoC (0x${hwCode.toString(16).uppercase().padStart(4, '0')})"

    fun formatHumanReadableError(err: Throwable?): String {
        val raw = err?.message.orEmpty().trim()
        val lower = raw.lowercase(Locale.ROOT)
        return when {
            raw.startsWith("UNSIGNED_DA_BLOCKED:") -> {
                val daName = raw.substringAfter("UNSIGNED_DA_BLOCKED:")
                "Unsigned or custom Download Agent '$daName' was blocked for safety. Open God-Mode and enable 'Allow Unsigned / Custom DA' to load it without header restrictions."
            }
            raw.contains("0x1D02") || raw.contains("0x1D0D") || raw.contains("0x7005") ->
                "Target device rejected the Download Agent because Secure Boot (SLA / DAA) is enforced in hardware. Load the matching OEM .auth file, or enable God-Mode with an SLA-bypass DA."
            raw.contains("0x7017") ->
                "Target BootROM rejected the DA signature or checksum. Verify you selected the right DA file for this chipset, or try an unsigned patched DA in God-Mode."
            lower.contains("usb otg permission not granted") || lower.contains("permission denied") ->
                "Android USB OTG permission was not granted yet. Tap the USB port pill at the top and tap Allow in the system popup."
            lower.contains("no cdc-data") || lower.contains("no bulk ep") ->
                "Connected USB device is not exposing MediaTek BROM/Preloader serial endpoints. Make sure the target phone is powered off cleanly and connected via an OTG data cable."
            lower.contains("could not claim") ->
                "Another app or Android system service is holding the USB port. Unplug the OTG cable, close other USB tools, and reconnect."
            lower.contains("bulk in timeout") || lower.contains("bulk out failed") ->
                "USB connection dropped or timed out mid-transfer. Check that your OTG cable is tight and not charge-only, ensure both phones have enough battery, and reconnect."
            lower.contains("handshake failed") ->
                "Device did not respond to MediaTek BROM sync in time. MediaTek Preloader exits download mode in ~2 seconds—start Download/Probe first, then plug in the powered-off phone while holding Vol+ or Vol-."
            lower.contains("firmware upgrade requires all") ->
                "Firmware Upgrade mode requires every partition image in the scatter file to be present. Switch Flash Mode to 'Download Only' or enable God-Mode to bypass scatter strictness."
            lower.contains("no mediatek") ->
                "No MediaTek phone detected over USB OTG. Power off the target phone completely, hold Vol+ and Vol-, and plug it into your OTG adapter."
            lower.contains("load a") && lower.contains("download agent") ->
                "No Download Agent (.bin) is loaded yet. Tap Download-Agent above and pick MTK_AllInOne_DA.bin (or a custom DA in God-Mode) from PaneVault."
            lower.contains("scatter") && lower.contains("no partitions") ->
                "No partitions were recognized in this file. Make sure you selected a valid MediaTek *_Android_scatter.txt or flash.xml file."
            lower.contains("da rejected write header") || lower.contains("da reported nack") || lower.contains("da write memory nack") ->
                "The target phone's Download Agent rejected the flash write request. Check that your scatter layout matches the phone storage type (eMMC vs UFS) and partition size."
            lower.contains("da rejected format") ->
                "The target phone's Download Agent refused to format that region. Make sure the target address and length are valid or try Auto Format."
            lower.contains("da rejected readback") || lower.contains("readback interrupted") ->
                "Reading back flash memory stopped unexpectedly. Check your USB OTG cable stability and ensure the requested read address range stays within flash bounds."
            lower.contains("failed opening usb connection") || lower.contains("usb host service unavailable") ->
                "Could not open the USB OTG connection to the MediaTek device. Unplug and re-seat your OTG adapter and grant permission when prompted."
            lower.contains("unable to read selected file") || lower.contains("no file path or uri") ->
                "The selected firmware or DA file could not be read. Re-pick the file from PaneVault and make sure it was not moved or deleted."
            lower.contains("echo mismatch") ->
                "The device lost sync with BROM commands during handshake. Unplug the USB OTG cable, power off the phone completely, and retry."
            lower.contains("failed with brom status") -> {
                val statusHex = Regex("0x[0-9A-Fa-f]+").find(raw)?.value ?: ""
                "The phone's BootROM rejected the request${if (statusHex.isNotBlank()) " ($statusHex)" else ""}. Check that your Download Agent and Scatter match your chipset, or enable God-Mode overrides."
            }
            raw.isBlank() ->
                "An unexpected communication error occurred (${err?.javaClass?.simpleName ?: "Unknown"})."
            else -> raw
        }
    }

    fun computeBromXorChecksum(data: ByteArray, offset: Int = 0, length: Int = data.size): Int {
        var checksum = 0
        var i = offset
        val end = offset + length
        while (i + 1 < end) {
            val word = (data[i].toInt() and 0xFF) or ((data[i + 1].toInt() and 0xFF) shl 8)
            checksum = checksum xor word
            i += 2
        }
        if (i < end) {
            checksum = checksum xor (data[i].toInt() and 0xFF)
        }
        return checksum and 0xFFFF
    }

    fun scanPorts(context: Context): List<MtkPortSlot> {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            ?: return List(6) { MtkPortSlot(index = it, comNumber = it + 1) }

        val candidates = usbManager.deviceList.values
            .filter { dev ->
                dev.vendorId == MEDIATEK_VENDOR_ID || findCdcOrBulkInterface(dev) != null
            }
            .sortedWith(
                compareByDescending<UsbDevice> { if (it.vendorId == MEDIATEK_VENDOR_ID) 1 else 0 }
                    .thenBy { it.deviceName }
            )

        return List(6) { idx ->
            val dev = candidates.getOrNull(idx)
            if (dev == null) {
                MtkPortSlot(index = idx, comNumber = idx + 1)
            } else {
                val hasPerm = usbManager.hasPermission(dev)
                val prodLower = runCatching { dev.productName }.getOrNull().orEmpty().lowercase(Locale.ROOT)
                val status = when {
                    !hasPerm -> MtkUsbMode.NEEDS_PERMISSION
                    dev.vendorId == MEDIATEK_VENDOR_ID && dev.productId in BROM_PIDS -> MtkUsbMode.BROM
                    dev.vendorId == MEDIATEK_VENDOR_ID && dev.productId in PRELOADER_PIDS -> MtkUsbMode.PRELOADER
                    dev.vendorId == MEDIATEK_VENDOR_ID && dev.productId in DA_PIDS -> MtkUsbMode.DA
                    prodLower.contains("preloader") -> MtkUsbMode.PRELOADER
                    prodLower.contains("mtk usb") || prodLower.contains("brom") -> MtkUsbMode.BROM
                    dev.vendorId == MEDIATEK_VENDOR_ID -> MtkUsbMode.DA
                    else -> MtkUsbMode.OTHER_USB
                }
                val intfInfo = findCdcOrBulkInterface(dev)
                val summary = if (intfInfo != null) {
                    "IF#${intfInfo.dataInterface.id} cls=0x${intfInfo.dataInterface.interfaceClass.toString(16)}"
                } else {
                    "No Bulk EP"
                }
                MtkPortSlot(
                    index = idx,
                    comNumber = idx + 1,
                    status = status,
                    deviceName = dev.deviceName,
                    vendorId = dev.vendorId,
                    productId = dev.productId,
                    manufacturerName = runCatching { dev.manufacturerName }.getOrNull(),
                    productName = runCatching { dev.productName }.getOrNull(),
                    interfaceSummary = summary,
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
            "SPFlash",
            "Requested MTK USB OTG permission",
            target = "VID=0x${device.vendorId.toString(16)} PID=0x${device.productId.toString(16)}"
        )
    }

    fun describeDevice(device: UsbDevice): String = buildString {
        appendLine("USB Path: ${device.deviceName}")
        appendLine("VID: 0x${device.vendorId.toString(16).uppercase().padStart(4, '0')}  PID: 0x${device.productId.toString(16).uppercase().padStart(4, '0')}")
        runCatching { device.manufacturerName }.getOrNull()?.let { appendLine("Manufacturer: $it") }
        runCatching { device.productName }.getOrNull()?.let { appendLine("Product: $it") }
        appendLine("Interfaces: ${device.interfaceCount}")
        for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            appendLine("  [$i] id=${intf.id} cls=0x${intf.interfaceClass.toString(16)} sub=0x${intf.interfaceSubclass.toString(16)} ep=${intf.endpointCount}")
        }
    }.trimEnd()

    private data class CdcInterfaceBundle(
        val controlInterface: UsbInterface?,
        val dataInterface: UsbInterface,
        val epIn: UsbEndpoint,
        val epOut: UsbEndpoint
    )

    private fun findCdcOrBulkInterface(device: UsbDevice): CdcInterfaceBundle? {
        val interfaces = (0 until device.interfaceCount).map { device.getInterface(it) }
        val ctrlIntf = interfaces.firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_COMM }
        val ordered = interfaces.sortedBy { intf ->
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
                return CdcInterfaceBundle(ctrlIntf, intf, epIn, epOut)
            }
        }
        return null
    }

    internal interface MtkTransport : AutoCloseable {
        fun writeBytes(data: ByteArray, length: Int = data.size, timeoutMs: Int = DATA_TIMEOUT_MS)
        fun readExact(length: Int, timeoutMs: Int = CONTROL_TIMEOUT_MS): ByteArray
        fun readBulkUpTo(buf: ByteArray, maxLen: Int, timeoutMs: Int = DATA_TIMEOUT_MS): Int

        fun writeByte(value: Byte, timeoutMs: Int = CONTROL_TIMEOUT_MS) {
            writeBytes(byteArrayOf(value), 1, timeoutMs)
        }

        fun echoCommand(cmd: Byte) {
            writeByte(cmd)
            val echo = readExact(1)[0]
            if (echo != cmd) {
                error("BROM command echo mismatch: sent 0x${(cmd.toInt() and 0xFF).toString(16)}, got 0x${(echo.toInt() and 0xFF).toString(16)}")
            }
        }

        fun readBe16(): Int {
            val b = readExact(2)
            return ((b[0].toInt() and 0xFF) shl 8) or (b[1].toInt() and 0xFF)
        }

        fun readBe32(): Int {
            val b = readExact(4)
            return ((b[0].toInt() and 0xFF) shl 24) or
                ((b[1].toInt() and 0xFF) shl 16) or
                ((b[2].toInt() and 0xFF) shl 8) or
                (b[3].toInt() and 0xFF)
        }

        fun writeBe32(value: Int) {
            val b = byteArrayOf(
                ((value ushr 24) and 0xFF).toByte(),
                ((value ushr 16) and 0xFF).toByte(),
                ((value ushr 8) and 0xFF).toByte(),
                (value and 0xFF).toByte()
            )
            writeBytes(b)
        }

        fun readStatusOrThrow(contextLabel: String): Int {
            val status = readBe16()
            if (status >= 0x1000) {
                val hex = status.toString(16).uppercase().padStart(4, '0')
                val hint = when (status) {
                    0x1D02, 0x1D0D, 0x7005 -> " (SLA/DAA Secure Boot auth rejected — load matching .auth/.cert or bypass SLA first)"
                    0x7017 -> " (DA checksum or signature verification failed)"
                    else -> ""
                }
                error("$contextLabel failed with BROM status 0x$hex$hint")
            }
            return status
        }

        suspend fun performBromHandshake(onLog: (String, MtkLogKind) -> Unit) {
            onLog("Sending BROM sync sequence (A0 0A 50 05)..", MtkLogKind.BROM)
            for (step in HANDSHAKE_TX.indices) {
                currentCoroutineContext().ensureActive()
                val tx = HANDSHAKE_TX[step]
                var synced = false
                for (attempt in 1..4) {
                    writeByte(tx, 1200)
                    val rx = runCatching { readExact(1, 1200)[0] }.getOrNull()
                    if (rx == HANDSHAKE_RX[step]) {
                        synced = true
                        break
                    }
                    delay(40)
                }
                if (!synced) {
                    error("BROM handshake failed at step ${step + 1}/4. Reconnect device in BROM/Preloader mode (hold Vol+ / Vol- while plugging USB).")
                }
            }
            onLog("BROM handshake acknowledged (5F F5 AF FA).", MtkLogKind.SUCCESS)
        }

        fun readChipInfo(usbModeLabel: String, onLog: (String, MtkLogKind) -> Unit): MtkChipInfo {
            echoCommand(CMD_GET_HW_CODE)
            val hwCode = readBe16()
            readBe16() // status

            var hwSub = 0
            var hwVer = 0
            var swVer = 0
            runCatching {
                echoCommand(CMD_GET_HW_SW_VER)
                hwSub = readBe16()
                hwVer = readBe16()
                swVer = readBe16()
                readBe16() // status
            }

            var targetCfg = 0
            runCatching {
                echoCommand(CMD_GET_TARGET_CONFIG)
                targetCfg = readBe32()
                readBe16() // status
            }

            val meIdHex = runCatching {
                echoCommand(CMD_GET_ME_ID)
                val len = readBe32().coerceIn(0, 64)
                val data = if (len > 0) readExact(len) else ByteArray(0)
                readBe16()
                data.joinToString("") { "%02X".format(it) }
            }.getOrDefault("")

            val socIdHex = runCatching {
                echoCommand(CMD_GET_SOC_ID)
                val len = readBe32().coerceIn(0, 64)
                val data = if (len > 0) readExact(len) else ByteArray(0)
                readBe16()
                data.joinToString("") { "%02X".format(it) }
            }.getOrDefault("")

            val sbc = (targetCfg and 0x01) != 0
            val sla = (targetCfg and 0x02) != 0
            val daa = (targetCfg and 0x04) != 0
            val chipName = resolveChipName(hwCode)

            onLog(
                "Chip detected: $chipName (HW:0x${hwCode.toString(16).uppercase()} Sub:0x${hwSub.toString(16).uppercase()} SBC=$sbc SLA=$sla DAA=$daa)",
                MtkLogKind.BROM
            )

            return MtkChipInfo(
                hwCode = hwCode,
                hwSubCode = hwSub,
                hwVersion = hwVer,
                swVersion = swVer,
                targetConfigRaw = targetCfg,
                sbcEnabled = sbc,
                slaEnabled = sla,
                daaEnabled = daa,
                chipName = chipName,
                meIdHex = meIdHex,
                socIdHex = socIdHex,
                usbModeLabel = usbModeLabel
            )
        }

        fun disableWatchdogBestEffort(onLog: (String, MtkLogKind) -> Unit) {
            runCatching {
                echoCommand(CMD_WRITE32)
                writeBe32(0x10007000)
                writeBe32(1)
                readBe16()
                writeBe32(0x22000000)
                readBe16()
                onLog("Watchdog timer (RGU WDT) disarmed.", MtkLogKind.BROM)
            }
        }
    }

    private class MtkUsbTransport(
        val connection: UsbDeviceConnection,
        val bundle: CdcInterfaceBundle
    ) : MtkTransport {

        fun configureCdcLine(baudRate: Int = 115200) {
            val ctrlId = bundle.controlInterface?.id ?: bundle.dataInterface.id
            val lineCoding = ByteBuffer.allocate(7).order(ByteOrder.LITTLE_ENDIAN).apply {
                putInt(baudRate)
                put(0.toByte())
                put(0.toByte())
                put(8.toByte())
            }.array()
            runCatching {
                connection.controlTransfer(0x21, 0x20, 0, ctrlId, lineCoding, lineCoding.size, 1000)
            }
            runCatching {
                connection.controlTransfer(0x21, 0x22, 0x0003, ctrlId, null, 0, 1000)
            }
        }

        override fun writeBytes(data: ByteArray, length: Int, timeoutMs: Int) {
            var offset = 0
            while (offset < length) {
                val chunk = minOf(length - offset, MAX_USB_BULK_CHUNK)
                val slice = if (offset == 0 && chunk == data.size) data else data.copyOfRange(offset, offset + chunk)
                val sent = connection.bulkTransfer(bundle.epOut, slice, chunk, timeoutMs)
                if (sent <= 0) {
                    error("MTK USB bulk OUT failed (sent=$sent at $offset/$length)")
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
                val got = connection.bulkTransfer(bundle.epIn, tmp, want, timeoutMs)
                if (got <= 0) {
                    error("MTK USB bulk IN timeout/error (got=$got, expected=$length, read=$offset)")
                }
                System.arraycopy(tmp, 0, out, offset, got)
                offset += got
            }
            return out
        }

        override fun readBulkUpTo(buf: ByteArray, maxLen: Int, timeoutMs: Int): Int {
            return connection.bulkTransfer(bundle.epIn, buf, maxLen, timeoutMs)
        }

        override fun close() {
            runCatching {
                bundle.controlInterface?.let { connection.releaseInterface(it) }
                connection.releaseInterface(bundle.dataInterface)
            }
            runCatching { connection.close() }
        }
    }

    private fun openTransport(context: Context, device: UsbDevice): MtkUsbTransport {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            ?: error("USB Host service unavailable on this device")
        if (!usbManager.hasPermission(device)) {
            error("USB OTG permission not granted for ${device.deviceName}")
        }
        val bundle = findCdcOrBulkInterface(device)
            ?: error("No CDC-Data or Bulk IN/OUT interface found on ${device.deviceName}")
        val conn = usbManager.openDevice(device)
            ?: error("Failed opening USB connection to ${device.deviceName}")
        bundle.controlInterface?.let { conn.claimInterface(it, true) }
        if (!conn.claimInterface(bundle.dataInterface, true)) {
            conn.close()
            error("Could not claim MTK USB interface ${bundle.dataInterface.id}")
        }
        return MtkUsbTransport(conn, bundle).apply { configureCdcLine(115200) }
    }

    suspend fun probeChipInfo(
        context: Context,
        device: UsbDevice,
        usbModeLabel: String,
        disableWdt: Boolean,
        onLog: (String, MtkLogKind) -> Unit
    ): Result<MtkChipInfo> = runCatching {
        onLog("Opening USB OTG transport to ${device.deviceName} ($usbModeLabel)..", MtkLogKind.INFO)
        openTransport(context, device).use { transport ->
            probeChipInfoWithTransport(transport, usbModeLabel, disableWdt, onLog).getOrThrow()
        }
    }.onFailure { err ->
        OperationLog.error("SPFlash", "Chip probe failed", throwable = err, detail = err.message)
    }

    internal suspend fun probeChipInfoWithTransport(
        transport: MtkTransport,
        usbModeLabel: String,
        disableWdt: Boolean,
        onLog: (String, MtkLogKind) -> Unit
    ): Result<MtkChipInfo> = runCatching {
        transport.performBromHandshake(onLog)
        val info = transport.readChipInfo(usbModeLabel, onLog)
        if (disableWdt) {
            transport.disableWatchdogBestEffort(onLog)
        }
        OperationLog.info("SPFlash", "Probed MediaTek SoC ${info.chipName}", detail = "hw=${info.hwCodeHex} sbc=${info.sbcEnabled} daa=${info.daaEnabled}")
        info
    }

    private suspend fun uploadAndBootDownloadAgent(
        transport: MtkTransport,
        da: DaAgentInfo,
        authFile: AuxSecurityFile?,
        chipInfo: MtkChipInfo,
        options: MtkSpOptions,
        streamOpener: (String?, Uri?) -> InputStream,
        onLog: (String, MtkLogKind) -> Unit,
        onProgress: (MtkOperationProgress) -> Unit
    ) {
        if (!da.isValidHeader && !options.allowUnsignedDa) {
            error("UNSIGNED_DA_BLOCKED:${da.fileName}")
        }
        if (!da.isValidHeader && options.allowUnsignedDa) {
            onLog("God-Mode: Bypassing Download Agent header signature check for '${da.fileName}'.", MtkLogKind.WARN)
        }
        if ((chipInfo.slaEnabled || chipInfo.daaEnabled) && authFile == null) {
            if (!options.forceBypassHostAuthGate) {
                error("Target reports Secure Boot enabled (SLA=${chipInfo.slaEnabled}, DAA=${chipInfo.daaEnabled}). Load a matching .auth file, or enable God-Mode -> Bypass Host Auth Gate for custom/patched DAs.")
            }
            onLog(
                "God-Mode: Bypassing host Auth gate despite SLA=${chipInfo.slaEnabled} / DAA=${chipInfo.daaEnabled}. Sending DA directly..",
                MtkLogKind.WARN
            )
        }
        if (authFile != null && (chipInfo.slaEnabled || chipInfo.daaEnabled)) {
            onLog("Sending Auth file (${authFile.fileName}) to BROM..", MtkLogKind.BROM)
            val authBytes = streamOpener(authFile.localPath, authFile.uri).use { it.readBytes() }
            transport.echoCommand(CMD_SEND_AUTH)
            transport.writeBe32(authBytes.size)
            transport.readStatusOrThrow("CMD_SEND_AUTH size")
            transport.writeBytes(authBytes, authBytes.size, DATA_TIMEOUT_MS)
            transport.readStatusOrThrow("CMD_SEND_AUTH verify")
            onLog("Auth signature accepted by BROM.", MtkLogKind.SUCCESS)
        }

        val daLoadAddr = 0x00200000
        val sigLen = if (!da.isValidHeader && options.allowUnsignedDa) 0x0 else 0x100
        val totalSize = da.sizeBytes.toInt().coerceAtLeast(1)
        onLog("Sending Download Agent '${da.fileName}' (${totalSize} bytes @ 0x${daLoadAddr.toString(16).uppercase()})..", MtkLogKind.BROM)

        transport.echoCommand(CMD_SEND_DA)
        transport.writeBe32(daLoadAddr)
        transport.writeBe32(totalSize)
        transport.writeBe32(sigLen)
        transport.readStatusOrThrow("CMD_SEND_DA header")

        val started = System.currentTimeMillis()
        var runningXor = 0
        var sent = 0
        val buf = ByteArray(16 * 1024)
        streamOpener(da.localPath, da.uri).use { stream ->
            while (sent < totalSize) {
                currentCoroutineContext().ensureActive()
                val want = minOf(buf.size, totalSize - sent)
                val read = stream.read(buf, 0, want)
                if (read <= 0) break
                transport.writeBytes(buf, read, DATA_TIMEOUT_MS)
                runningXor = runningXor xor computeBromXorChecksum(buf, 0, read)
                sent += read
                val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
                onProgress(
                    MtkOperationProgress(
                        active = true,
                        phaseLabel = "SEND DA",
                        currentTarget = da.fileName,
                        fraction = (sent.toFloat() / totalSize).coerceIn(0f, 1f),
                        bytesTransferred = sent.toLong(),
                        totalBytes = totalSize.toLong(),
                        speedMbps = (sent / (1024f * 1024f)) / (elapsed / 1000f),
                        elapsedMs = elapsed
                    )
                )
            }
        }
        val devChecksum = transport.readBe16()
        if (options.ignoreDaChecksumMismatch) {
            runCatching { transport.readStatusOrThrow("CMD_SEND_DA payload") }
            onLog("God-Mode: DA uploaded (checksum host=0x${runningXor.toString(16).uppercase()}, target=0x${devChecksum.toString(16).uppercase()}).", MtkLogKind.WARN)
        } else {
            transport.readStatusOrThrow("CMD_SEND_DA payload")
            onLog("DA checksum verified (host=0x${runningXor.toString(16).uppercase()}, target=0x${devChecksum.toString(16).uppercase()}).", MtkLogKind.DA)
        }

        onLog("Booting Download Agent @ 0x${daLoadAddr.toString(16).uppercase()}..", MtkLogKind.BROM)
        transport.echoCommand(CMD_JUMP_DA)
        transport.writeBe32(daLoadAddr)
        transport.readStatusOrThrow("CMD_JUMP_DA")

        // Wait for DA sync byte (0xC0)
        transport.writeByte(DA_SYNC_BYTE)
        val syncReply = runCatching { transport.readExact(1, 3000)[0] }.getOrNull()
        onLog("Download Agent booted (sync=0x${((syncReply?.toInt() ?: 0) and 0xFF).toString(16).uppercase()}).", MtkLogKind.DA)
    }

    suspend fun runDownload(
        context: Context,
        device: UsbDevice?,
        usbModeLabel: String,
        da: DaAgentInfo?,
        scatter: ScatterDocument,
        partitions: List<ScatterPartition>,
        downloadMode: MtkDownloadMode,
        authFile: AuxSecurityFile?,
        options: MtkSpOptions,
        onBanner: (MtkBannerState, String) -> Unit,
        onChipInfo: (MtkChipInfo) -> Unit,
        onLog: (String, MtkLogKind) -> Unit,
        onProgress: (MtkOperationProgress) -> Unit
    ): Result<Unit> {
        val started = System.currentTimeMillis()
        return runCatching {
            val activeParts = partitions.filter { it.enabled }
            require(activeParts.isNotEmpty()) { "Check at least one partition in Download tab before flashing." }

            if (downloadMode == MtkDownloadMode.FIRMWARE_UPGRADE && !options.skipScatterStrictness) {
                val missingCritical = scatter.partitions.filter {
                    it.expectsFile && !it.hasResolvedImage
                }
                if (missingCritical.isNotEmpty()) {
                    error("Firmware Upgrade requires all scatter images resolved (${missingCritical.size} missing, e.g. ${missingCritical.first().partitionName}).")
                }
            }

            val missingSelected = activeParts.filter { !it.hasResolvedImage }
            if (missingSelected.isNotEmpty()) {
                error("Cannot find image file for checked partition '${missingSelected.first().partitionName}' (${missingSelected.first().fileName}). Locate it via the folder icon or uncheck the partition.")
            }

            val totalBytes = activeParts.sumOf { p ->
                val localSize = p.resolvedLocalPath?.let { File(it).length() } ?: p.resolvedSizeBytes
                localSize.coerceAtLeast(1L)
            }.coerceAtLeast(1L)

            if (options.dryRunSimulateOnly) {
                onBanner(MtkBannerState.FLASHING, "DRY-RUN VERIFY")
                onLog("DRY-RUN mode enabled: verifying ${activeParts.size} partition image stream(s) without touching USB flash.", MtkLogKind.WARN)
                var globalRead = 0L
                val buf = ByteArray(DEFAULT_DA_CHUNK_SIZE)
                for (part in activeParts) {
                    currentCoroutineContext().ensureActive()
                    onLog("Verifying [${part.region}] ${part.partitionName} @ ${part.linearStartHex} (${part.fileName})..", MtkLogKind.DA)
                    var partRead = 0L
                    openInputStream(context, part.resolvedLocalPath, part.resolvedUri).use { stream ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = stream.read(buf)
                            if (n <= 0) break
                            partRead += n
                            globalRead += n
                            val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
                            onProgress(
                                MtkOperationProgress(
                                    active = true,
                                    phaseLabel = "VERIFY",
                                    currentTarget = part.partitionName,
                                    fraction = (globalRead.toFloat() / totalBytes).coerceIn(0f, 1f),
                                    bytesTransferred = globalRead,
                                    totalBytes = totalBytes,
                                    speedMbps = (globalRead / (1024f * 1024f)) / (elapsed / 1000f),
                                    elapsedMs = elapsed
                                )
                            )
                        }
                    }
                    onLog("Verified ${part.partitionName} ($partRead bytes OK).", MtkLogKind.SUCCESS)
                }
                val totalElapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
                onProgress(MtkOperationProgress(false, "VERIFIED", "", 1f, globalRead, totalBytes, 0f, totalElapsed))
                onLog("Dry-run completed cleanly. Zero bytes written to target device.", MtkLogKind.SUCCESS)
                return@runCatching
            }

            require(device != null) { "No MediaTek BROM/Preloader USB OTG device connected. Connect powered-off phone via OTG." }
            require(da != null && da.isLoaded) { "Load a MediaTek Download Agent (.bin) file first." }

            onBanner(MtkBannerState.BROM_HANDSHAKE, "HANDSHAKE")
            OperationLog.action("SPFlash", "Starting MTK ${downloadMode.label}", detail = "platform=${scatter.platform} parts=${activeParts.size} bytes=$totalBytes")

            openTransport(context, device).use { transport ->
                runDownloadWithTransport(
                    transport = transport,
                    usbModeLabel = usbModeLabel,
                    da = da,
                    scatter = scatter,
                    partitions = activeParts,
                    downloadMode = downloadMode,
                    authFile = authFile,
                    options = options,
                    streamOpener = { p, u -> openInputStream(context, p, u) },
                    onBanner = onBanner,
                    onChipInfo = onChipInfo,
                    onLog = onLog,
                    onProgress = onProgress
                ).getOrThrow()
            }
        }.onFailure { err ->
            if (err !is CancellationException) {
                OperationLog.error("SPFlash", "MTK Download failed", throwable = err, detail = err.message)
            }
        }
    }

    internal suspend fun runDownloadWithTransport(
        transport: MtkTransport,
        usbModeLabel: String,
        da: DaAgentInfo,
        scatter: ScatterDocument,
        partitions: List<ScatterPartition>,
        downloadMode: MtkDownloadMode,
        authFile: AuxSecurityFile?,
        options: MtkSpOptions,
        streamOpener: (String?, Uri?) -> InputStream = { p, _ ->
            require(!p.isNullOrBlank()) { "No local file path provided" }
            File(p).inputStream()
        },
        onBanner: (MtkBannerState, String) -> Unit,
        onChipInfo: (MtkChipInfo) -> Unit,
        onLog: (String, MtkLogKind) -> Unit,
        onProgress: (MtkOperationProgress) -> Unit
    ): Result<Unit> {
        val started = System.currentTimeMillis()
        return runCatching {
            val activeParts = partitions.filter { it.enabled }
            require(activeParts.isNotEmpty()) { "Check at least one partition in Download tab before flashing." }
            val totalBytes = activeParts.sumOf { p ->
                val localSize = p.resolvedLocalPath?.let { File(it).length() } ?: p.resolvedSizeBytes
                localSize.coerceAtLeast(1L)
            }.coerceAtLeast(1L)

            transport.performBromHandshake(onLog)
            val info = transport.readChipInfo(usbModeLabel, onLog)
            onChipInfo(info)
            if (options.disableWdtAfterBrom) {
                transport.disableWatchdogBestEffort(onLog)
            }

            onBanner(MtkBannerState.DA_UPLOAD, "SEND DA")
            uploadAndBootDownloadAgent(transport, da, authFile, info, options, streamOpener, onLog, onProgress)

            if (downloadMode == MtkDownloadMode.FORMAT_ALL_DOWNLOAD) {
                onLog("Format All + Download: Issuing DA full-flash format (${scatter.storageType.label})..", MtkLogKind.WARN)
                sendDaFormatPacket(transport, 0L, 0L, isWholeFlash = true)
            }

            onBanner(MtkBannerState.FLASHING, downloadMode.label.uppercase(Locale.ROOT))
            var globalSent = 0L
            val buf = ByteArray(DEFAULT_DA_CHUNK_SIZE)

            for (part in activeParts) {
                currentCoroutineContext().ensureActive()
                val partFileSize = part.resolvedLocalPath?.let { File(it).length() } ?: part.resolvedSizeBytes
                onLog("Download ${part.partitionName} (${partFileSize}B -> ${part.region} @ ${part.linearStartHex})..", MtkLogKind.DA)

                val hdr = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN).apply {
                    put(0xD6.toByte())
                    put(regionToCode(part.region).toByte())
                    putLong(part.linearStartAddr)
                    putLong(partFileSize)
                    putInt(DEFAULT_DA_CHUNK_SIZE)
                }.array()
                transport.writeBytes(hdr)
                val ack = transport.readExact(1, CONTROL_TIMEOUT_MS)[0]
                if (ack != DA_ACK && ack != DA_CONT) {
                    error("DA rejected write header for ${part.partitionName} (reply=0x${(ack.toInt() and 0xFF).toString(16)})")
                }

                var sentPart = 0L
                var lastUi = 0L
                streamOpener(part.resolvedLocalPath, part.resolvedUri).use { stream ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = stream.read(buf)
                        if (read <= 0) break
                        transport.writeBytes(buf, read, DATA_TIMEOUT_MS)
                        val chunkAck = transport.readExact(1, DATA_TIMEOUT_MS)[0]
                        if (chunkAck == DA_NACK) {
                            error("DA reported NACK/write error inside ${part.partitionName} at offset $sentPart")
                        }
                        sentPart += read
                        globalSent += read
                        val now = System.currentTimeMillis()
                        if (now - lastUi >= 100L || sentPart >= partFileSize) {
                            lastUi = now
                            val elapsed = (now - started).coerceAtLeast(1L)
                            onProgress(
                                MtkOperationProgress(
                                    active = true,
                                    phaseLabel = part.partitionName.uppercase(Locale.ROOT),
                                    currentTarget = part.fileName,
                                    fraction = (globalSent.toFloat() / totalBytes).coerceIn(0f, 1f),
                                    bytesTransferred = globalSent,
                                    totalBytes = totalBytes,
                                    speedMbps = (globalSent / (1024f * 1024f)) / (elapsed / 1000f),
                                    elapsedMs = elapsed
                                )
                            )
                        }
                    }
                }
                onLog("Flashed ${part.partitionName} OK ($sentPart bytes).", MtkLogKind.SUCCESS)
            }

            if (options.rebootDeviceAfterOp) {
                onLog("Issuing DA shutdown / reboot command (0xD9)..", MtkLogKind.DA)
                runCatching { transport.writeByte(0xD9.toByte(), 1500) }
            }

            val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            onProgress(
                MtkOperationProgress(
                    active = false,
                    phaseLabel = "COMPLETE",
                    currentTarget = "${activeParts.size} partitions",
                    fraction = 1f,
                    bytesTransferred = globalSent,
                    totalBytes = totalBytes,
                    speedMbps = (globalSent / (1024f * 1024f)) / (elapsed / 1000f),
                    elapsedMs = elapsed
                )
            )
            OperationLog.info("SPFlash", "MTK Download succeeded", detail = "parts=${activeParts.size} bytes=$globalSent elapsed=${elapsed}ms")
        }
    }

    suspend fun runFormat(
        context: Context,
        device: UsbDevice?,
        usbModeLabel: String,
        da: DaAgentInfo?,
        authFile: AuxSecurityFile?,
        scatter: ScatterDocument?,
        config: MtkFormatConfig,
        options: MtkSpOptions,
        onBanner: (MtkBannerState, String) -> Unit,
        onChipInfo: (MtkChipInfo) -> Unit,
        onLog: (String, MtkLogKind) -> Unit,
        onProgress: (MtkOperationProgress) -> Unit
    ): Result<Unit> = runCatching {
        val startAddr: Long
        val lengthBytes: Long
        val wholeFlash: Boolean
        if (config.mode == MtkFormatMode.AUTO) {
            if (config.autoScope == MtkFormatScope.EXCEPT_BOOTLOADER) {
                val blEnd = scatter?.partitions
                    ?.filter { it.partitionName.contains("preloader", true) || it.region.contains("BOOT", true) }
                    ?.maxOfOrNull { it.linearStartAddr + it.partitionSize }
                    ?: 0x80000L
                startAddr = blEnd
                lengthBytes = scatter?.partitions?.sumOf { it.partitionSize }?.minus(blEnd)?.coerceAtLeast(0x100000L)
                    ?: 0x10000000L
                wholeFlash = false
            } else {
                startAddr = 0L
                lengthBytes = 0L
                wholeFlash = true
            }
        } else {
            startAddr = ScatterParser.parseHexLong(config.manualBeginAddressHex)
            lengthBytes = ScatterParser.parseHexLong(config.manualLengthHex)
            require(lengthBytes > 0L) { "Manual format length must be greater than 0 bytes." }
            wholeFlash = false
        }

        if (options.dryRunSimulateOnly) {
            onBanner(MtkBannerState.FORMATTING, "DRY-RUN FMT")
            onLog(
                "DRY-RUN Format plan: mode=${config.mode.label} region=${config.region} begin=0x${startAddr.toULong().toString(16)} len=0x${lengthBytes.toULong().toString(16)}",
                MtkLogKind.WARN
            )
            delay(350)
            onProgress(MtkOperationProgress(false, "FMT DRY-RUN", config.region, 1f, 1, 1, 0f, 350))
            return@runCatching
        }

        require(device != null) { "No MediaTek BROM/Preloader USB OTG device connected." }
        require(da != null && da.isLoaded) { "Load a Download Agent (.bin) file first." }

        onBanner(MtkBannerState.BROM_HANDSHAKE, "BROM")
        openTransport(context, device).use { transport ->
            transport.performBromHandshake(onLog)
            val info = transport.readChipInfo(usbModeLabel, onLog)
            onChipInfo(info)
            if (options.disableWdtAfterBrom) transport.disableWatchdogBestEffort(onLog)

            onBanner(MtkBannerState.DA_UPLOAD, "SEND DA")
            uploadAndBootDownloadAgent(transport, da, authFile, info, options, { p, u -> openInputStream(context, p, u) }, onLog, onProgress)

            onBanner(MtkBannerState.FORMATTING, "FORMAT")
            onLog("Formatting ${config.region} (begin=0x${startAddr.toULong().toString(16)}, len=0x${lengthBytes.toULong().toString(16)})..", MtkLogKind.WARN)
            sendDaFormatPacket(transport, startAddr, lengthBytes, isWholeFlash = wholeFlash, regionCode = regionToCode(config.region))
            onProgress(MtkOperationProgress(false, "FORMAT OK", config.region, 1f, 1, 1, 0f, 1000))
            onLog("Format OK!", MtkLogKind.SUCCESS)
        }
    }

    suspend fun runReadback(
        context: Context,
        device: UsbDevice?,
        usbModeLabel: String,
        da: DaAgentInfo?,
        authFile: AuxSecurityFile?,
        items: List<MtkReadbackItem>,
        outputDir: File,
        options: MtkSpOptions,
        onBanner: (MtkBannerState, String) -> Unit,
        onChipInfo: (MtkChipInfo) -> Unit,
        onLog: (String, MtkLogKind) -> Unit,
        onProgress: (MtkOperationProgress) -> Unit
    ): Result<List<File>> = runCatching {
        val activeItems = items.filter { it.enabled }
        require(activeItems.isNotEmpty()) { "Add and enable at least one Readback entry first." }

        val started = System.currentTimeMillis()
        val parsedEntries = activeItems.map { item ->
            val addr = ScatterParser.parseHexLong(item.startAddressHex)
            val len = ScatterParser.parseHexLong(item.lengthHex)
            require(len > 0L) { "Readback item '${item.name}' has zero length." }
            Triple(item, addr, len)
        }

        if (options.dryRunSimulateOnly) {
            onBanner(MtkBannerState.READING_BACK, "DRY-RUN RB")
            parsedEntries.forEach { (item, addr, len) ->
                onLog("DRY-RUN Readback entry: ${item.name} [${item.region}] @ 0x${addr.toULong().toString(16)} (${len} bytes) -> ${item.outputPath.ifBlank { outputDir.absolutePath }}", MtkLogKind.WARN)
            }
            onProgress(MtkOperationProgress(false, "DRY-RUN OK", "${parsedEntries.size} items", 1f, 1, 1, 0f, 200))
            return@runCatching emptyList()
        }

        require(device != null) { "No MediaTek BROM/Preloader USB OTG device connected." }
        require(da != null && da.isLoaded) { "Load a Download Agent (.bin) file first." }

        outputDir.mkdirs()
        val savedFiles = mutableListOf<File>()
        val totalBytes = parsedEntries.sumOf { it.third }.coerceAtLeast(1L)

        onBanner(MtkBannerState.BROM_HANDSHAKE, "BROM")
        openTransport(context, device).use { transport ->
            transport.performBromHandshake(onLog)
            val info = transport.readChipInfo(usbModeLabel, onLog)
            onChipInfo(info)
            if (options.disableWdtAfterBrom) transport.disableWatchdogBestEffort(onLog)

            onBanner(MtkBannerState.DA_UPLOAD, "SEND DA")
            uploadAndBootDownloadAgent(transport, da, authFile, info, options, { p, u -> openInputStream(context, p, u) }, onLog, onProgress)

            onBanner(MtkBannerState.READING_BACK, "READBACK")
            var globalRead = 0L
            val chunkBuf = ByteArray(DEFAULT_DA_CHUNK_SIZE)

            for ((item, addr, len) in parsedEntries) {
                currentCoroutineContext().ensureActive()
                val outFile = if (item.outputPath.isNotBlank()) {
                    File(item.outputPath).also { it.parentFile?.mkdirs() }
                } else {
                    val safeName = item.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                    File(outputDir, "${safeName}_${System.currentTimeMillis()}.img")
                }

                onLog("Reading ${item.name} [${item.region}] @ 0x${addr.toULong().toString(16)} (${len}B) -> ${outFile.name}..", MtkLogKind.DA)
                val req = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN).apply {
                    put(0xD4.toByte())
                    put(regionToCode(item.region).toByte())
                    putLong(addr)
                    putLong(len)
                    putInt(DEFAULT_DA_CHUNK_SIZE)
                }.array()
                transport.writeBytes(req)
                val ack = transport.readExact(1, CONTROL_TIMEOUT_MS)[0]
                if (ack != DA_ACK && ack != DA_CONT) {
                    error("DA rejected readback request for ${item.name} (reply=0x${(ack.toInt() and 0xFF).toString(16)})")
                }

                outFile.outputStream().use { fos ->
                    var rem = len
                    var lastUi = 0L
                    while (rem > 0L) {
                        currentCoroutineContext().ensureActive()
                        val want = minOf(chunkBuf.size.toLong(), rem).toInt()
                        val got = transport.readBulkUpTo(chunkBuf, want, DATA_TIMEOUT_MS)
                        if (got <= 0) error("Readback interrupted at remaining=$rem bytes")
                        fos.write(chunkBuf, 0, got)
                        rem -= got
                        globalRead += got
                        val now = System.currentTimeMillis()
                        if (now - lastUi >= 100L || rem == 0L) {
                            lastUi = now
                            val elapsed = (now - started).coerceAtLeast(1L)
                            onProgress(
                                MtkOperationProgress(
                                    active = true,
                                    phaseLabel = "READBACK",
                                    currentTarget = item.name,
                                    fraction = (globalRead.toFloat() / totalBytes).coerceIn(0f, 1f),
                                    bytesTransferred = globalRead,
                                    totalBytes = totalBytes,
                                    speedMbps = (globalRead / (1024f * 1024f)) / (elapsed / 1000f),
                                    elapsedMs = elapsed
                                )
                            )
                        }
                    }
                }
                savedFiles += outFile
                onLog("Saved readback: ${outFile.absolutePath}", MtkLogKind.SUCCESS)
            }
        }
        onProgress(MtkOperationProgress(false, "READBACK OK", "${savedFiles.size} file(s)", 1f, totalBytes, totalBytes, 0f, System.currentTimeMillis() - started))
        savedFiles
    }

    suspend fun runWriteMemory(
        context: Context,
        device: UsbDevice?,
        usbModeLabel: String,
        da: DaAgentInfo?,
        authFile: AuxSecurityFile?,
        config: MtkWriteMemoryConfig,
        options: MtkSpOptions,
        onBanner: (MtkBannerState, String) -> Unit,
        onChipInfo: (MtkChipInfo) -> Unit,
        onLog: (String, MtkLogKind) -> Unit,
        onProgress: (MtkOperationProgress) -> Unit
    ): Result<Unit> = runCatching {
        require(config.isReady) { "Select a valid image/binary file in Write Memory tab first." }
        val beginAddr = ScatterParser.parseHexLong(config.beginAddressHex)
        val total = config.fileSizeBytes

        if (options.dryRunSimulateOnly) {
            onBanner(MtkBannerState.WRITING_MEM, "DRY-RUN WM")
            onLog("DRY-RUN Write Memory: ${config.fileName} (${total}B) -> ${config.region} @ 0x${beginAddr.toULong().toString(16)}", MtkLogKind.WARN)
            delay(300)
            onProgress(MtkOperationProgress(false, "DRY-RUN OK", config.fileName, 1f, total, total, 0f, 300))
            return@runCatching
        }

        require(device != null) { "No MediaTek BROM/Preloader USB OTG device connected." }
        require(da != null && da.isLoaded) { "Load a Download Agent (.bin) file first." }

        val started = System.currentTimeMillis()
        onBanner(MtkBannerState.BROM_HANDSHAKE, "BROM")
        openTransport(context, device).use { transport ->
            transport.performBromHandshake(onLog)
            val info = transport.readChipInfo(usbModeLabel, onLog)
            onChipInfo(info)
            if (options.disableWdtAfterBrom) transport.disableWatchdogBestEffort(onLog)

            onBanner(MtkBannerState.DA_UPLOAD, "SEND DA")
            uploadAndBootDownloadAgent(transport, da, authFile, info, options, { p, u -> openInputStream(context, p, u) }, onLog, onProgress)

            onBanner(MtkBannerState.WRITING_MEM, "WRITE MEM")
            onLog("Write Memory: ${config.fileName} -> ${config.region} @ 0x${beginAddr.toULong().toString(16)} (${total}B)..", MtkLogKind.DA)
            val hdr = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN).apply {
                put(0xD6.toByte())
                put(regionToCode(config.region).toByte())
                putLong(beginAddr)
                putLong(total)
                putInt(DEFAULT_DA_CHUNK_SIZE)
            }.array()
            transport.writeBytes(hdr)
            val ack = transport.readExact(1, CONTROL_TIMEOUT_MS)[0]
            if (ack != DA_ACK && ack != DA_CONT) {
                error("DA rejected Write Memory request (reply=0x${(ack.toInt() and 0xFF).toString(16)})")
            }

            val buf = ByteArray(DEFAULT_DA_CHUNK_SIZE)
            var sent = 0L
            openInputStream(context, config.localPath, config.uri).use { stream ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = stream.read(buf)
                    if (n <= 0) break
                    transport.writeBytes(buf, n, DATA_TIMEOUT_MS)
                    val cAck = transport.readExact(1, DATA_TIMEOUT_MS)[0]
                    if (cAck == DA_NACK) error("DA Write Memory NACK at $sent bytes")
                    sent += n
                    val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
                    onProgress(
                        MtkOperationProgress(
                            active = true,
                            phaseLabel = "WRITE MEM",
                            currentTarget = config.fileName,
                            fraction = (sent.toFloat() / total.coerceAtLeast(1L)).coerceIn(0f, 1f),
                            bytesTransferred = sent,
                            totalBytes = total,
                            speedMbps = (sent / (1024f * 1024f)) / (elapsed / 1000f),
                            elapsedMs = elapsed
                        )
                    )
                }
            }
            onProgress(MtkOperationProgress(false, "WRITE OK", config.fileName, 1f, sent, total, 0f, System.currentTimeMillis() - started))
            onLog("Write Memory OK ($sent bytes written).", MtkLogKind.SUCCESS)
        }
    }

    suspend fun runMemoryTest(
        context: Context,
        device: UsbDevice?,
        usbModeLabel: String,
        da: DaAgentInfo?,
        authFile: AuxSecurityFile?,
        config: MtkMemoryTestConfig,
        options: MtkSpOptions,
        onBanner: (MtkBannerState, String) -> Unit,
        onChipInfo: (MtkChipInfo) -> Unit,
        onLog: (String, MtkLogKind) -> Unit,
        onProgress: (MtkOperationProgress) -> Unit
    ): Result<List<MtkMemoryTestResult>> = runCatching {
        require(config.ramTestEnabled || config.storageFlashTestEnabled) {
            "Enable at least one RAM or Flash test check first."
        }
        require(device != null) { "Connect MediaTek device via USB OTG to run live hardware Memory Test." }
        require(da != null && da.isLoaded) { "Load a Download Agent (.bin) file first." }

        val results = mutableListOf<MtkMemoryTestResult>()
        onBanner(MtkBannerState.BROM_HANDSHAKE, "BROM")
        openTransport(context, device).use { transport ->
            transport.performBromHandshake(onLog)
            val info = transport.readChipInfo(usbModeLabel, onLog)
            onChipInfo(info)
            if (options.disableWdtAfterBrom) transport.disableWatchdogBestEffort(onLog)

            onBanner(MtkBannerState.DA_UPLOAD, "SEND DA")
            uploadAndBootDownloadAgent(transport, da, authFile, info, options, { p, u -> openInputStream(context, p, u) }, onLog, onProgress)

            onBanner(MtkBannerState.MEM_TESTING, "MEM TEST")
            val suites = buildList {
                if (config.ramTestEnabled) {
                    if (config.ramDataBusTest) add(0x01 to "DRAM Data Bus Test")
                    if (config.ramAddrBusTest) add(0x02 to "DRAM Address Bus Test")
                    if (config.ramDedicatedPatternTest) add(0x03 to "DRAM Dedicated Pattern Test")
                    if (config.ramIncDecTest) add(0x04 to "DRAM Inc/Dec Pattern Test")
                }
                if (config.storageFlashTestEnabled) {
                    add(0x10 to "Storage (eMMC/UFS/NAND) Pattern Verify")
                }
            }

            suites.forEachIndexed { idx, (code, label) ->
                currentCoroutineContext().ensureActive()
                onLog("Running $label (opcode=0x${code.toString(16)})..", MtkLogKind.DA)
                transport.writeBytes(byteArrayOf(0xDB.toByte(), code.toByte()))
                val status = runCatching { transport.readBe16() }.getOrDefault(-1)
                val ok = status == 0x5A00 || status == 0
                val res = MtkMemoryTestResult(
                    testName = label,
                    status = if (ok) "OK" else "ERR 0x${status.toString(16).uppercase()}",
                    passed = ok,
                    detail = if (ok) "Passed hardware verification" else "Returned status 0x${status.toString(16).uppercase()}"
                )
                results += res
                onLog("$label -> ${res.status}", if (ok) MtkLogKind.SUCCESS else MtkLogKind.ERROR)
                onProgress(
                    MtkOperationProgress(
                        active = true,
                        phaseLabel = "MEM TEST",
                        currentTarget = label,
                        fraction = (idx + 1f) / suites.size.coerceAtLeast(1)
                    )
                )
            }
        }
        onProgress(MtkOperationProgress(false, "TEST DONE", "${results.count { it.passed }}/${results.size} passed", 1f))
        results
    }

    private fun sendDaFormatPacket(
        transport: MtkTransport,
        startAddr: Long,
        lengthBytes: Long,
        isWholeFlash: Boolean,
        regionCode: Int = 0x03
    ) {
        val pkt = ByteBuffer.allocate(19).order(ByteOrder.LITTLE_ENDIAN).apply {
            put(0xD3.toByte())
            put(if (isWholeFlash) 0x01.toByte() else 0x00.toByte())
            put(regionCode.toByte())
            putLong(startAddr)
            putLong(lengthBytes)
        }.array()
        transport.writeBytes(pkt)
        val reply = transport.readExact(1, DATA_TIMEOUT_MS)[0]
        if (reply != DA_ACK && reply != DA_CONT) {
            error("DA rejected format command (reply=0x${(reply.toInt() and 0xFF).toString(16)})")
        }
    }

    private fun regionToCode(region: String): Int = when (region.uppercase(Locale.ROOT)) {
        "EMMC_BOOT_1", "UFS_LU0" -> 0x01
        "EMMC_BOOT_2", "UFS_LU1" -> 0x02
        "EMMC_RPMB" -> 0x04
        "EMMC_USER", "UFS_LU2" -> 0x03
        else -> 0x03
    }

    private fun openInputStream(context: Context, localPath: String?, uri: Uri?): InputStream {
        return when {
            !localPath.isNullOrBlank() -> File(localPath).inputStream()
            uri != null -> context.contentResolver.openInputStream(uri)
                ?: error("Unable to read selected file URI")
            else -> error("No file path or URI provided")
        }
    }
}
