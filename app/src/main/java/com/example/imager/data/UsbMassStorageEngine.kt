package com.example.imager.data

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
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

interface BlockDeviceAccess : Closeable {
    val deviceLabel: String
    val sectorSize: Int
    val totalSectors: Long
    val isReadOnly: Boolean
    val writeProtectNote: String

    fun readSectors(lba: Long, sectorCount: Int): ByteArray
    fun writeSectors(lba: Long, data: ByteArray)
    fun flush()
    fun eject() {}
    fun attemptSoftwareUnlock(): Pair<Boolean, String>
}

/**
 * Raw block device backed by a local file (for rescue .img cloning, .img output, and deterministic JVM tests).
 */
class FileBlockDevice(
    private val file: File,
    override val isReadOnly: Boolean = false,
    override val sectorSize: Int = 512,
    override val deviceLabel: String = file.name,
    private val simulatedWriteProtectLock: Boolean = false,
    private val simulatedBadSectors: Set<Long> = emptySet()
) : BlockDeviceAccess {

    private var softwareLockCleared = false
    private val raf = RandomAccessFile(file, if (isReadOnly) "r" else "rw")

    override val totalSectors: Long
        get() = raf.length() / sectorSize.toLong()

    override val writeProtectNote: String
        get() = if (isReadOnly || (simulatedWriteProtectLock && !softwareLockCleared)) {
            "Read-Only / Write-Protected"
        } else {
            "Writable"
        }

    override fun readSectors(lba: Long, sectorCount: Int): ByteArray {
        require(lba >= 0L && sectorCount > 0) { "Invalid LBA read range: $lba +$sectorCount" }
        for (i in 0 until sectorCount) {
            if ((lba + i) in simulatedBadSectors) {
                throw IOException("SCSI MEDIUM ERROR at LBA ${lba + i} (Sense 0x03/0x11 Unrecovered Read Error)")
            }
        }
        val offset = lba * sectorSize.toLong()
        val total = sectorCount * sectorSize
        val buf = ByteArray(total)
        raf.seek(offset)
        var done = 0
        while (done < total) {
            val r = raf.read(buf, done, total - done)
            if (r <= 0) break
            done += r
        }
        return if (done == total) buf else buf.copyOf(done)
    }

    override fun writeSectors(lba: Long, data: ByteArray) {
        if (isReadOnly || (simulatedWriteProtectLock && !softwareLockCleared)) {
            throw IOException("SCSI DATA PROTECT: Drive is write-protected (Sense Key 0x07)")
        }
        require(lba >= 0L && data.isNotEmpty() && data.size % sectorSize == 0) {
            "Unaligned block write: lba=$lba bytes=${data.size}"
        }
        raf.seek(lba * sectorSize.toLong())
        raf.write(data)
    }

    override fun flush() {
        runCatching { raf.fd.sync() }
    }

    override fun attemptSoftwareUnlock(): Pair<Boolean, String> {
        return if (isReadOnly) {
            false to "Device is permanently read-only (Sense Key 0x07 DATA PROTECT persisted after reset)."
        } else if (simulatedWriteProtectLock) {
            softwareLockCleared = true
            true to "Software lock cleared via MODE SELECT."
        } else {
            true to "Drive is already writable."
        }
    }

    override fun close() {
        raf.close()
    }
}

/**
 * Real Android USB Host Mass Storage Bulk-Only Transport (BOT / SCSI Transparent) engine.
 */
object UsbMassStorageEngine {

    const val ACTION_USB_PERMISSION = "com.example.imager.USB_PERMISSION"
    private const val CBW_SIGNATURE = 0x43425355 // "USBC" LE
    private const val CSW_SIGNATURE = 0x53425355 // "USBS" LE

    fun scanMassStorageDevices(context: Context): List<UsbDriveInfo> {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return emptyList()
        return usbManager.deviceList.values
            .filter { dev -> findMassStorageInterface(dev) != null }
            .sortedBy { it.deviceName }
            .map { dev ->
                val granted = usbManager.hasPermission(dev)
                val productName = listOfNotNull(
                    dev.manufacturerName?.takeIf { it.isNotBlank() },
                    dev.productName?.takeIf { it.isNotBlank() }
                ).joinToString(" ").ifBlank { "USB Mass Storage (${dev.deviceName})" }

                val base = UsbDriveInfo(
                    usbDevice = dev,
                    deviceKey = "${dev.vendorId}:${dev.productId}:${dev.deviceId}",
                    displayName = productName,
                    vendorId = dev.vendorId,
                    productId = dev.productId,
                    hasPermission = granted
                )
                if (!granted) {
                    base
                } else {
                    probeDeviceQuick(usbManager, base)
                }
            }
    }

    fun requestPermission(context: Context, device: UsbDevice) {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pi = PendingIntent.getBroadcast(context, device.deviceId, intent, flags)
        usbManager.requestPermission(device, pi)
    }

    fun openBlockDevice(context: Context, info: UsbDriveInfo): Result<UsbScsiBlockDevice> = runCatching {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            ?: error("Android USB Host service is unavailable on this device.")
        if (!usbManager.hasPermission(info.usbDevice)) {
            error("USB permission not granted yet. Tap the USB Drive banner to grant OTG permission.")
        }
        val ifaceTriple = findMassStorageInterface(info.usbDevice)
            ?: error("USB device does not expose a SCSI Bulk-Only Mass Storage interface (Class 0x08 / Subclass 0x06 / Protocol 0x50).")
        val connection = usbManager.openDevice(info.usbDevice)
            ?: error("Could not open USB OTG handle. Unplug the adapter, wait 2 seconds, and reconnect.")
        if (!connection.claimInterface(ifaceTriple.first, true)) {
            connection.close()
            error("USB interface is claimed by Android system storage. Unmount or eject it in Android Settings or retry.")
        }
        val transport = UsbScsiBlockDevice(
            connection = connection,
            usbInterface = ifaceTriple.first,
            bulkIn = ifaceTriple.second,
            bulkOut = ifaceTriple.third,
            baseLabel = info.displayName
        )
        runCatching { transport.initialize() }.onFailure { err ->
            runCatching { transport.close() }
            throw err
        }
        transport
    }

    private fun probeDeviceQuick(usbManager: UsbManager, base: UsbDriveInfo): UsbDriveInfo {
        val ifaceTriple = findMassStorageInterface(base.usbDevice) ?: return base
        val connection = runCatching { usbManager.openDevice(base.usbDevice) }.getOrNull() ?: return base
        if (!connection.claimInterface(ifaceTriple.first, true)) {
            connection.close()
            return base.copy(senseSummary = "Mounted by Android OS (tap Probe/Repair to claim)")
        }
        return UsbScsiBlockDevice(
            connection = connection,
            usbInterface = ifaceTriple.first,
            bulkIn = ifaceTriple.second,
            bulkOut = ifaceTriple.third,
            baseLabel = base.displayName
        ).use { scsi ->
            runCatching {
                scsi.initialize()
                base.copy(
                    inquiryVendor = scsi.vendor,
                    inquiryProduct = scsi.product,
                    inquiryRevision = scsi.revision,
                    totalSectors = scsi.totalSectors,
                    sectorSizeBytes = scsi.sectorSize,
                    isHardwareWriteProtected = scsi.isReadOnly,
                    unitReady = scsi.unitReady,
                    senseSummary = scsi.writeProtectNote,
                    usbSpeedLabel = scsi.usbSpeedLabel,
                    maxLun = scsi.maxLun,
                    scsiVersion = scsi.scsiVersion,
                    deviceTypeLabel = scsi.scsiDeviceType
                )
            }.getOrElse { err ->
                base.copy(
                    senseSummary = formatHumanReadableError(err),
                    usbSpeedLabel = classifyUsbSpeed(ifaceTriple.second.maxPacketSize)
                )
            }
        }
    }

    private fun findMassStorageInterface(device: UsbDevice): Triple<UsbInterface, UsbEndpoint, UsbEndpoint>? {
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            val isMsc = iface.interfaceClass == UsbConstants.USB_CLASS_MASS_STORAGE &&
                (iface.interfaceSubclass == 6 || iface.interfaceSubclass == 5 || iface.interfaceSubclass == 1) &&
                iface.interfaceProtocol == 80
            val isMscFallback = iface.interfaceClass == UsbConstants.USB_CLASS_MASS_STORAGE
            if (!isMsc && !isMscFallback) continue

            var epIn: UsbEndpoint? = null
            var epOut: UsbEndpoint? = null
            for (e in 0 until iface.endpointCount) {
                val ep = iface.getEndpoint(e)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    if (ep.direction == UsbConstants.USB_DIR_IN && epIn == null) epIn = ep
                    if (ep.direction == UsbConstants.USB_DIR_OUT && epOut == null) epOut = ep
                }
            }
            if (epIn != null && epOut != null) {
                return Triple(iface, epIn, epOut)
            }
        }
        return null
    }

    fun formatHumanReadableError(err: Throwable?): String {
        val raw = err?.message.orEmpty().trim()
        val lower = raw.lowercase()
        return when {
            lower.contains("data protect") || lower.contains("write-protect") || lower.contains("sense 0x07") ->
                "Drive controller rejected write access (SCSI Sense 0x07 DATA PROTECT). The flash drive is locked by a hardware switch or NAND wear-out controller protection—use Read-Only File Recovery to extract your files."
            lower.contains("medium error") || lower.contains("sense 0x03") ->
                "USB flash controller reported a physical NAND read/write failure (SCSI Medium Error). Switch to Recover Files to salvage readable data before the drive fails completely."
            lower.contains("not ready") || lower.contains("medium not present") ->
                "USB card reader or flash drive reports no media inserted / unit not ready."
            lower.contains("claimed by android") || lower.contains("claim") ->
                "Android system USB storage driver currently holds this drive. Safely unmount it in Android Storage settings if prompt appears, or reconnect via OTG."
            lower.contains("permission") ->
                "USB OTG permission has not been granted. Tap the target drive card and accept the Android USB permission dialog."
            lower.contains("stall") || lower.contains("bulk transfer failed") || lower.contains("timeout") ->
                "USB OTG transfer stalled or timed out. Check OTG adapter tightness, avoid unpowered USB hubs with high-draw SSDs, and retry."
            raw.isBlank() ->
                "Unexpected USB Mass Storage I/O error (${err?.javaClass?.simpleName ?: "Unknown"})."
            else -> raw
        }
    }

    internal fun classifyUsbSpeed(maxPacketSize: Int): String = when (maxPacketSize) {
        1024 -> "USB 3.x SuperSpeed (5+ Gbps)"
        512 -> "USB 2.0 High-Speed (480 Mbps)"
        64 -> "USB 1.1 Full-Speed (12 Mbps)"
        else -> "USB ($maxPacketSize B/pkt)"
    }
}

class UsbScsiBlockDevice(
    private val connection: UsbDeviceConnection,
    private val usbInterface: UsbInterface,
    private val bulkIn: UsbEndpoint,
    private val bulkOut: UsbEndpoint,
    private val baseLabel: String
) : BlockDeviceAccess {

    private var tagSeq = 1
    private val cbwScratch = ByteArray(31)
    private val cswScratch = ByteArray(13)
    var vendor: String = ""
        private set
    var product: String = ""
        private set
    var revision: String = ""
        private set
    var unitReady: Boolean = false
        private set
    var scsiDeviceType: String = "Direct-access block device"
        private set
    var scsiVersion: String = "SCSI-2"
        private set
    var maxLun: Int = 0
        private set
    val usbSpeedLabel: String
        get() = UsbMassStorageEngine.classifyUsbSpeed(bulkIn.maxPacketSize)

    override var sectorSize: Int = 512
        private set
    override var totalSectors: Long = 0L
        private set
    override var isReadOnly: Boolean = false
        private set
    override var writeProtectNote: String = "Checking..."
        private set
    override val deviceLabel: String
        get() = listOf(vendor, product).filter { it.isNotBlank() }.joinToString(" ").ifBlank { baseLabel }

    fun initialize() {
        // 1. INQUIRY (0x12)
        val inqCdb = ByteArray(6).apply {
            this[0] = 0x12
            this[4] = 36
        }
        val inqData = executeScsi(inqCdb, 36, dataIn = true, timeoutMs = 4000)
        if (inqData.size >= 36) {
            val devType = inqData[0].toInt() and 0x1F
            scsiDeviceType = when (devType) {
                0x00 -> "Direct-access block device (SBC)"
                0x04 -> "Write-once device (WORM)"
                0x05 -> "CD/DVD-ROM device (MMC)"
                0x07 -> "Optical memory device"
                0x0E -> "Simplified direct-access device (RBC)"
                else -> "SCSI device (type 0x%02X)".format(devType)
            }
            val ver = inqData[2].toInt() and 0x07
            scsiVersion = when (ver) {
                0x02 -> "SCSI-2"
                0x03 -> "SPC (SCSI-3)"
                0x04 -> "SPC-2"
                0x05 -> "SPC-3"
                0x06 -> "SPC-4"
                0x07 -> "SPC-5"
                else -> "SCSI (ANSI 0x%02X)".format(ver)
            }
            vendor = String(inqData, 8, 8, Charsets.US_ASCII).trim()
            product = String(inqData, 16, 16, Charsets.US_ASCII).trim()
            revision = String(inqData, 32, 4, Charsets.US_ASCII).trim()
        }

        // Detect Multi-LUN via USB BOT Get Max LUN (0xA1, 0xFE)
        val lunBuf = ByteArray(1)
        val lunRes = runCatching {
            connection.controlTransfer(0xA1, 0xFE, 0, usbInterface.id, lunBuf, 1, 1000)
        }.getOrDefault(-1)
        if (lunRes >= 1) {
            maxLun = (lunBuf[0].toInt() and 0x0F).coerceIn(0, 15)
        } else {
            maxLun = 0
        }

        // 2. TEST UNIT READY (0x00) with retry
        var ready = false
        repeat(4) { attempt ->
            val ok = runCatching {
                executeScsi(ByteArray(6), 0, dataIn = false, timeoutMs = 3000)
                true
            }.getOrElse {
                if (attempt == 3) {
                    val sense = requestSense()
                    if (sense.senseKey == 0x02) {
                        error("USB drive unit not ready (${sense.summary})")
                    }
                }
                Thread.sleep(150)
                false
            }
            if (ok) {
                ready = true
                return@repeat
            }
        }
        unitReady = ready

        // 3. READ CAPACITY (10) -> fallback READ CAPACITY (16) for >2 TB
        val cap10 = executeScsi(ByteArray(10).apply { this[0] = 0x25 }, 8, dataIn = true, timeoutMs = 4000)
        val bb = ByteBuffer.wrap(cap10).order(ByteOrder.BIG_ENDIAN)
        val lastLba10 = bb.int.toLong() and 0xFFFFFFFFL
        val blkLen10 = bb.int
        if (lastLba10 == 0xFFFFFFFFL) {
            val cap16Cdb = ByteArray(16).apply {
                this[0] = 0x9E.toByte()
                this[1] = 0x10
                this[13] = 32
            }
            val cap16 = executeScsi(cap16Cdb, 32, dataIn = true, timeoutMs = 4000)
            val bb16 = ByteBuffer.wrap(cap16).order(ByteOrder.BIG_ENDIAN)
            totalSectors = bb16.long + 1L
            sectorSize = bb16.int.coerceIn(512, 4096)
        } else {
            totalSectors = lastLba10 + 1L
            sectorSize = blkLen10.coerceIn(512, 4096)
        }

        // 4. MODE SENSE (6) / (10) WP bit detection (Bit 7 of byte 2 in 6-byte, byte 3 in 10-byte)
        val wpDetected = checkWriteProtectBit()
        isReadOnly = wpDetected
        writeProtectNote = if (wpDetected) {
            "Hardware/Controller Write-Protected (MODE SENSE WP=1)"
        } else {
            "Writable (${sectorSize}B sectors)"
        }
    }

    private fun checkWriteProtectBit(): Boolean {
        val ms6 = runCatching {
            val cdb = ByteArray(6).apply {
                this[0] = 0x1A
                this[2] = 0x3F // Return all pages / header WP byte
                this[4] = 64
            }
            executeScsi(cdb, 64, dataIn = true, timeoutMs = 3000)
        }.getOrNull()
        if (ms6 != null && ms6.size >= 3) {
            if ((ms6[2].toInt() and 0x80) != 0) return true
            return false
        }
        val ms10 = runCatching {
            val cdb = ByteArray(10).apply {
                this[0] = 0x5A
                this[2] = 0x3F
                this[8] = 64
            }
            executeScsi(cdb, 64, dataIn = true, timeoutMs = 3000)
        }.getOrNull()
        if (ms10 != null && ms10.size >= 4) {
            if ((ms10[3].toInt() and 0x80) != 0) return true
        }
        return false
    }

    override fun readSectors(lba: Long, sectorCount: Int): ByteArray {
        require(lba >= 0L && sectorCount > 0)
        val total = sectorCount * sectorSize
        val out = ByteArray(total)
        var doneSectors = 0
        val maxBatchSectors = min(128, (65536 / sectorSize).coerceAtLeast(1))
        while (doneSectors < sectorCount) {
            val batch = min(maxBatchSectors, sectorCount - doneSectors)
            val curLba = lba + doneSectors
            val cdb = ByteArray(10).apply {
                this[0] = 0x28 // READ (10)
                ByteBuffer.wrap(this, 2, 4).order(ByteOrder.BIG_ENDIAN).putInt(curLba.toInt())
                ByteBuffer.wrap(this, 7, 2).order(ByteOrder.BIG_ENDIAN).putShort(batch.toShort())
            }
            val chunk = executeScsi(cdb, batch * sectorSize, dataIn = true, timeoutMs = 15_000)
            System.arraycopy(chunk, 0, out, doneSectors * sectorSize, min(chunk.size, batch * sectorSize))
            doneSectors += batch
        }
        return out
    }

    override fun writeSectors(lba: Long, data: ByteArray) {
        if (isReadOnly) {
            throw IOException("SCSI DATA PROTECT: Drive is write-protected (WP=1)")
        }
        require(lba >= 0L && data.isNotEmpty() && data.size % sectorSize == 0)
        val sectorCount = data.size / sectorSize
        var doneSectors = 0
        val maxBatchSectors = min(128, (65536 / sectorSize).coerceAtLeast(1))
        while (doneSectors < sectorCount) {
            val batch = min(maxBatchSectors, sectorCount - doneSectors)
            val curLba = lba + doneSectors
            val byteOffset = doneSectors * sectorSize
            val byteLen = batch * sectorSize
            val cdb = ByteArray(10).apply {
                this[0] = 0x2A // WRITE (10)
                ByteBuffer.wrap(this, 2, 4).order(ByteOrder.BIG_ENDIAN).putInt(curLba.toInt())
                ByteBuffer.wrap(this, 7, 2).order(ByteOrder.BIG_ENDIAN).putShort(batch.toShort())
            }
            executeScsiWithWriteData(cdb, data, byteOffset, byteLen, timeoutMs = 20_000)
            doneSectors += batch
        }
    }

    override fun flush() {
        runCatching {
            val cdb = ByteArray(10).apply { this[0] = 0x35 } // SYNCHRONIZE CACHE (10)
            executeScsi(cdb, 0, dataIn = false, timeoutMs = 10_000)
        }
    }

    override fun eject() {
        runCatching {
            flush()
            val cdb = ByteArray(6).apply {
                this[0] = 0x1B // START STOP UNIT
                this[4] = 0x02 // LoEj = 1, Start = 0 (Eject)
            }
            executeScsi(cdb, 0, dataIn = false, timeoutMs = 5_000)
        }
    }

    override fun attemptSoftwareUnlock(): Pair<Boolean, String> {
        performBulkOnlyReset()
        // Attempt MODE SELECT (6) clearing Device-Specific Parameter WP bit
        runCatching {
            val header = ByteArray(4) // WP=0
            val cdb = ByteArray(6).apply {
                this[0] = 0x15 // MODE SELECT (6)
                this[4] = header.size.toByte()
            }
            executeScsiWithWriteData(cdb, header, 0, header.size, timeoutMs = 5000)
        }
        val stillWp = checkWriteProtectBit()
        isReadOnly = stillWp
        writeProtectNote = if (stillWp) {
            "Hardware/Controller Write-Protected (cannot be cleared in software)"
        } else {
            "Writable (${sectorSize}B sectors)"
        }
        return if (stillWp) {
            false to "Controller still enforces WP=1 after USB Reset & MODE SELECT. This is a physical switch lock or NAND end-of-life read-only mode—use Recover Files to extract your data safely."
        } else {
            true to "Write-protect lock cleared successfully. Drive is now writable."
        }
    }

    private data class SenseInfo(val senseKey: Int, val asc: Int, val ascq: Int) {
        val summary: String
            get() = when (senseKey) {
                0x07 -> "Sense 0x07 DATA PROTECT (Write Protected)"
                0x03 -> "Sense 0x03 MEDIUM ERROR (ASC=0x${asc.toString(16)})"
                0x02 -> "Sense 0x02 NOT READY (ASC=0x${asc.toString(16)})"
                0x05 -> "Sense 0x05 ILLEGAL REQUEST (ASC=0x${asc.toString(16)})"
                else -> "Sense 0x${senseKey.toString(16)} ASC=0x${asc.toString(16)} ASCQ=0x${ascq.toString(16)}"
            }
    }

    private fun requestSense(): SenseInfo {
        return runCatching {
            val cdb = ByteArray(6).apply {
                this[0] = 0x03
                this[4] = 18
            }
            val data = executeScsi(cdb, 18, dataIn = true, timeoutMs = 3000, suppressSenseCheck = true)
            if (data.size >= 14) {
                SenseInfo(
                    senseKey = data[2].toInt() and 0x0F,
                    asc = data[12].toInt() and 0xFF,
                    ascq = data[13].toInt() and 0xFF
                )
            } else SenseInfo(0, 0, 0)
        }.getOrDefault(SenseInfo(0, 0, 0))
    }

    @Synchronized
    private fun executeScsi(
        cdb: ByteArray,
        expectedBytes: Int,
        dataIn: Boolean,
        timeoutMs: Int,
        suppressSenseCheck: Boolean = false
    ): ByteArray {
        val tag = tagSeq++
        val cbw = buildCbw(tag, expectedBytes, if (dataIn) 0x80 else 0x00, cdb)
        val sent = connection.bulkTransfer(bulkOut, cbw, cbw.size, timeoutMs)
        if (sent != cbw.size) {
            performBulkOnlyReset()
            throw IOException("USB Bulk OUT CBW stall/error (sent=$sent)")
        }
        val data = if (expectedBytes > 0) {
            val buf = ByteArray(expectedBytes)
            var offset = 0
            while (offset < expectedBytes) {
                val read = connection.bulkTransfer(bulkIn, buf, offset, expectedBytes - offset, timeoutMs)
                if (read < 0) {
                    clearEndpointHalt(bulkIn)
                    break
                }
                if (read == 0) break
                offset += read
            }
            if (offset == expectedBytes) buf else buf.copyOf(offset)
        } else {
            ByteArray(0)
        }
        readAndVerifyCsw(tag, timeoutMs, suppressSenseCheck)
        return data
    }

    @Synchronized
    private fun executeScsiWithWriteData(
        cdb: ByteArray,
        payload: ByteArray,
        payloadOffset: Int,
        payloadLength: Int,
        timeoutMs: Int
    ) {
        val tag = tagSeq++
        val cbw = buildCbw(tag, payloadLength, 0x00, cdb)
        val sent = connection.bulkTransfer(bulkOut, cbw, cbw.size, timeoutMs)
        if (sent != cbw.size) {
            performBulkOnlyReset()
            throw IOException("USB Bulk OUT CBW failed (sent=$sent)")
        }
        var offset = 0
        while (offset < payloadLength) {
            val chunk = min(16384, payloadLength - offset)
            val w = connection.bulkTransfer(bulkOut, payload, payloadOffset + offset, chunk, timeoutMs)
            if (w <= 0) {
                clearEndpointHalt(bulkOut)
                performBulkOnlyReset()
                throw IOException("USB Bulk OUT data write stall at offset $offset")
            }
            offset += w
        }
        readAndVerifyCsw(tag, timeoutMs, suppressSenseCheck = false)
    }

    private fun buildCbw(tag: Int, transferLen: Int, flags: Int, cdb: ByteArray): ByteArray {
        val cbw = cbwScratch
        cbw.fill(0)
        val bb = ByteBuffer.wrap(cbw).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(0x43425355) // CBW_SIGNATURE
        bb.putInt(tag)
        bb.putInt(transferLen)
        bb.put(flags.toByte())
        bb.put(0) // LUN 0
        bb.put(cdb.size.coerceIn(1, 16).toByte())
        System.arraycopy(cdb, 0, cbw, 15, min(cdb.size, 16))
        return cbw
    }

    private fun readAndVerifyCsw(expectedTag: Int, timeoutMs: Int, suppressSenseCheck: Boolean) {
        val csw = cswScratch
        csw.fill(0)
        var got = connection.bulkTransfer(bulkIn, csw, 13, timeoutMs)
        if (got < 0) {
            clearEndpointHalt(bulkIn)
            got = connection.bulkTransfer(bulkIn, csw, 13, timeoutMs)
        }
        if (got != 13) {
            performBulkOnlyReset()
            throw IOException("SCSI CSW status read failed (got=$got)")
        }
        val bb = ByteBuffer.wrap(csw).order(ByteOrder.LITTLE_ENDIAN)
        val sig = bb.int
        val tag = bb.int
        bb.int // residue
        val status = bb.get().toInt() and 0xFF
        if (sig != 0x53425355 || tag != expectedTag) { // CSW_SIGNATURE
            performBulkOnlyReset()
            throw IOException("SCSI BOT phase desync (sig=0x${sig.toString(16)})")
        }
        if (status == 2) {
            performBulkOnlyReset()
            throw IOException("SCSI Phase Error (status=2)")
        }
        if (status == 1 && !suppressSenseCheck) {
            val sense = requestSense()
            throw IOException("SCSI Command Failed: ${sense.summary}")
        } else if (status != 0 && suppressSenseCheck) {
            throw IOException("SCSI Command Failed (status=$status)")
        }
    }

    private fun performBulkOnlyReset() {
        runCatching {
            connection.controlTransfer(
                0x21, // Class | Interface | Host-to-Device
                0xFF, // Bulk-Only Mass Storage Reset
                0,
                usbInterface.id,
                null,
                0,
                3000
            )
            clearEndpointHalt(bulkIn)
            clearEndpointHalt(bulkOut)
        }
    }

    private fun clearEndpointHalt(ep: UsbEndpoint) {
        runCatching {
            connection.controlTransfer(
                0x02, // Standard | Endpoint | Host-to-Device
                0x01, // CLEAR_FEATURE
                0x00, // ENDPOINT_HALT
                ep.address,
                null,
                0,
                2000
            )
        }
    }

    override fun close() {
        runCatching { connection.releaseInterface(usbInterface) }
        runCatching { connection.close() }
    }
}
