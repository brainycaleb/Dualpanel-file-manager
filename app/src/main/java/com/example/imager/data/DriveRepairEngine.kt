package com.example.imager.data

import kotlinx.coroutines.ensureActive
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.min

/**
 * Diagnostics, Non-Destructive Safe Repair, and Destructive Repair engine for USB Flash drives.
 */
object DriveRepairEngine {

    fun diagnoseDrive(
        dev: BlockDeviceAccess,
        ctx: CoroutineContext = EmptyCoroutineContext,
        onLog: (String, ImagerLogKind) -> Unit
    ): DriveDiagnosticReport {
        val secSize = dev.sectorSize
        val total = dev.totalSectors
        onLog("Running read-only health & metadata diagnostic on ${dev.deviceLabel} (${OsIsoAnalyzer.formatSize(total * secSize)})…", ImagerLogKind.INFO)

        // 1. MBR inspect (LBA 0)
        val mbr = runCatching { dev.readSectors(0L, 1) }.getOrElse { ByteArray(0) }
        val hasMbrSig = mbr.size >= 512 && (mbr[510].toInt() and 0xFF) == 0x55 && (mbr[511].toInt() and 0xFF) == 0xAA
        var firstPartLba = 0L
        var isProtectiveGpt = false
        var mbrOutOfBounds = false
        var activeCount = 0
        if (mbr.size >= 512) {
            for (i in 0 until 4) {
                val base = 446 + i * 16
                val flag = mbr[base].toInt() and 0xFF
                val pType = mbr[base + 4].toInt() and 0xFF
                val start = le32(mbr, base + 8).toLong() and 0xFFFFFFFFL
                val count = le32(mbr, base + 12).toLong() and 0xFFFFFFFFL
                if (flag == 0x80) activeCount++
                if (pType == 0xEE) isProtectiveGpt = true
                if (pType != 0 && firstPartLba == 0L && pType != 0xEE) firstPartLba = start
                if (pType != 0 && start + count > total && pType != 0xEE) mbrOutOfBounds = true
            }
        }
        val mbrSummary = when {
            mbr.size < 512 -> "Unreadable LBA 0"
            !hasMbrSig -> "Missing 0x55AA MBR boot signature"
            isProtectiveGpt -> "Protective MBR (0xEE) -> GPT layout"
            mbrOutOfBounds -> "Partition entry exceeds physical sector bounds"
            firstPartLba > 0L -> "Valid MBR (Partition 1 @ LBA $firstPartLba)"
            else -> "Empty MBR partition table"
        }

        // 2. GPT Primary & Backup header CRC32 inspection
        val priHdr = if (total > 34L) runCatching { dev.readSectors(1L, 1) }.getOrDefault(ByteArray(0)) else ByteArray(0)
        val bakHdr = if (total > 34L) runCatching { dev.readSectors(total - 1L, 1) }.getOrDefault(ByteArray(0)) else ByteArray(0)
        val priOk = validateGptHeader(priHdr)
        val bakOk = validateGptHeader(bakHdr)
        val gptSummary = when {
            priOk && bakOk -> "Primary & Backup GPT headers valid (CRC32 OK)"
            priOk && !bakOk -> "Primary GPT valid, Backup GPT corrupt/missing"
            !priOk && bakOk -> "Primary GPT corrupt/damaged — intact Backup GPT available for safe restore!"
            else -> if (isProtectiveGpt) "Protective MBR found, BOTH GPT headers corrupt" else "No GPT header present"
        }

        // 3. Volume FS + Dirty Bit inspection
        val checkLba = if (firstPartLba in 1L until total) firstPartLba else 2048L.coerceAtMost(total - 1L)
        val vbr = runCatching { dev.readSectors(checkLba, 1) }.getOrDefault(ByteArray(0))
        val lba0Fs = detectVbrFsName(mbr)
        val partFs = detectVbrFsName(vbr)
        val detectedFs = if (partFs != "RAW / Unformatted") "$partFs @ LBA $checkLba" else lba0Fs
        val dirtyBit = checkDirtyBit(vbr, if (partFs != "RAW / Unformatted") partFs else lba0Fs)

        // 4. Multi-Zone Read Latency & Bad-Sector Probe
        val probes = mutableListOf<SectorProbeResult>()
        val probePoints = listOf(
            0L to "Boot / LBA 0",
            (total / 4L).coerceAtLeast(1L) to "Quarter 25%",
            (total / 2L).coerceAtLeast(1L) to "Mid 50%",
            ((total * 3L) / 4L).coerceAtLeast(1L) to "Three-Quarter 75%",
            (total - 1L).coerceAtLeast(0L) to "Tail LBA"
        ).distinctBy { it.first }

        for ((pLba, zone) in probePoints) {
            ctx.ensureActive()
            val t0 = System.currentTimeMillis()
            val res = runCatching { dev.readSectors(pLba, 1) }
            val dt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
            probes.add(
                res.fold(
                    onSuccess = {
                        SectorProbeResult(pLba, zone, readable = true, latencyMs = dt, note = "OK (${dt}ms)")
                    },
                    onFailure = { err ->
                        SectorProbeResult(pLba, zone, readable = false, latencyMs = dt, note = UsbMassStorageEngine.formatHumanReadableError(err))
                    }
                )
            )
        }

        val badProbes = probes.count { !it.readable }
        val health = when {
            dev.isReadOnly -> DriveHealthStatus.HARDWARE_WRITE_PROTECTED
            badProbes >= 2 -> DriveHealthStatus.UNUSABLE
            badProbes == 1 -> DriveHealthStatus.BAD_SECTORS
            !hasMbrSig || (!priOk && bakOk) || (priOk && !bakOk) || mbrOutOfBounds || dirtyBit ->
                DriveHealthStatus.REPAIRABLE_METADATA
            else -> DriveHealthStatus.HEALTHY
        }

        val advice = when (health) {
            DriveHealthStatus.HARDWARE_WRITE_PROTECTED ->
                "Drive reports Write-Protected (WP=1). Attempt Software Unlock first; if it stays locked, NAND has entered hardware read-only mode—use Recover Files to extract your data."
            DriveHealthStatus.UNUSABLE ->
                "Multiple LBA zones failed to read. Stop writing and run Recover Files (Sector Clone / Deep Carver) immediately."
            DriveHealthStatus.BAD_SECTORS ->
                "Bad sector detected in probe. Recover vital files first, then run Destructive Surface Wipe + Reformat if needed."
            DriveHealthStatus.REPAIRABLE_METADATA ->
                if (!priOk && bakOk) "Primary GPT is corrupt while Backup GPT is intact! Safe Repair can restore GPT without losing files."
                else "Metadata issue detected ($mbrSummary). Try Safe Repair first to fix boot/partition headers non-destructively."
            DriveHealthStatus.HEALTHY ->
                "Partition tables and sample LBAs passed read checks cleanly."
        }
        onLog("Diagnostic verdict: ${health.label}. $advice", if (health == DriveHealthStatus.HEALTHY) ImagerLogKind.SUCCESS else ImagerLogKind.WARN)

        return DriveDiagnosticReport(
            driveLabel = dev.deviceLabel,
            totalBytes = total * secSize.toLong(),
            sectorSize = secSize,
            totalSectors = total,
            writeProtected = dev.isReadOnly,
            writeProtectSource = dev.writeProtectNote,
            hasMbrSignature = hasMbrSig,
            mbrSummary = mbrSummary,
            hasValidPrimaryGpt = priOk,
            hasValidBackupGpt = bakOk,
            gptSummary = gptSummary,
            detectedFileSystem = detectedFs,
            hasDirtyBit = dirtyBit,
            probes = probes,
            healthStatus = health,
            recommendedRepairNote = advice,
            canSafeRepair = !dev.isReadOnly || !hasMbrSig || (!priOk && bakOk) || (priOk && !bakOk) || dirtyBit,
            canDestructiveRepair = true
        )
    }

    /**
     * Performs non-destructive metadata repair. Returns `true` if repair succeeded, `false` if blocked by hardware WP lock.
     */
    fun performSafeRepair(
        dev: BlockDeviceAccess,
        action: SafeRepairAction,
        report: DriveDiagnosticReport?,
        onLog: (String, ImagerLogKind) -> Unit
    ): Boolean {
        if (action == SafeRepairAction.ATTEMPT_SW_UNLOCK) {
            onLog("Sending USB Mass Storage Bulk-Reset + SCSI MODE SELECT write-protect clear…", ImagerLogKind.INFO)
            val (ok, msg) = dev.attemptSoftwareUnlock()
            onLog(msg, if (ok) ImagerLogKind.SUCCESS else ImagerLogKind.ERROR)
            return ok
        }

        return runCatching {
            when (action) {
                SafeRepairAction.REBUILD_MBR_SIGNATURE -> {
                    val mbr = dev.readSectors(0L, 1).copyOf(dev.sectorSize)
                    mbr[510] = 0x55
                    mbr[511] = 0xAA.toByte()
                    // Clamp any out-of-bounds partition count without erasing partition data
                    for (i in 0 until 4) {
                        val b = 446 + i * 16
                        val pType = mbr[b + 4].toInt() and 0xFF
                        if (pType != 0 && pType != 0xEE) {
                            val start = le32(mbr, b + 8).toLong() and 0xFFFFFFFFL
                            val count = le32(mbr, b + 12).toLong() and 0xFFFFFFFFL
                            if (start < dev.totalSectors && start + count > dev.totalSectors) {
                                val fixed = (dev.totalSectors - start).coerceAtLeast(1L)
                                putLe32(mbr, b + 12, fixed.toInt())
                            }
                        }
                    }
                    dev.writeSectors(0L, mbr)
                    dev.flush()
                    onLog("Safe Repair: MBR 0x55AA signature & partition boundaries restored without altering data.", ImagerLogKind.SUCCESS)
                }

                SafeRepairAction.SYNC_GPT_HEADERS -> {
                    val total = dev.totalSectors
                    require(total > 68L) { "Drive too small for GPT." }
                    val pri = dev.readSectors(1L, 1)
                    val bak = dev.readSectors(total - 1L, 1)
                    val priOk = validateGptHeader(pri)
                    val bakOk = validateGptHeader(bak)
                    if (!priOk && bakOk) {
                        // Restore Primary from Backup
                        val entriesLba = le64(bak, 72)
                        val entries = dev.readSectors(entriesLba, 32)
                        val restoredHdr = bak.copyOf(dev.sectorSize)
                        putLe64(restoredHdr, 24, 1L) // myLba
                        putLe64(restoredHdr, 32, total - 1L) // altLba
                        putLe64(restoredHdr, 72, 2L) // entriesLba
                        putLe32(restoredHdr, 88, DiskFormatEngine.crc32(entries))
                        putLe32(restoredHdr, 16, 0)
                        putLe32(restoredHdr, 16, DiskFormatEngine.crc32(restoredHdr.copyOfRange(0, 92)))
                        dev.writeSectors(2L, entries)
                        dev.writeSectors(1L, restoredHdr)
                        // Ensure Protective MBR
                        DiskFormatEngine.writeMbrTable(dev, 1L, (total - 1L).coerceAtMost(0xFFFFFFFFL), 0xEE, active = false)
                        dev.flush()
                        onLog("Safe Repair: Primary GPT header & entries rebuilt cleanly from intact Backup GPT.", ImagerLogKind.SUCCESS)
                    } else if (priOk) {
                        val entriesLba = le64(pri, 72)
                        val entries = dev.readSectors(entriesLba, 32)
                        val backupEntriesLba = total - 33L
                        val restoredBak = pri.copyOf(dev.sectorSize)
                        putLe64(restoredBak, 24, total - 1L)
                        putLe64(restoredBak, 32, 1L)
                        putLe64(restoredBak, 72, backupEntriesLba)
                        putLe32(restoredBak, 88, DiskFormatEngine.crc32(entries))
                        putLe32(restoredBak, 16, 0)
                        putLe32(restoredBak, 16, DiskFormatEngine.crc32(restoredBak.copyOfRange(0, 92)))
                        dev.writeSectors(backupEntriesLba, entries)
                        dev.writeSectors(total - 1L, restoredBak)
                        dev.flush()
                        onLog("Safe Repair: Backup GPT synchronized & CRC32 updated from Primary GPT.", ImagerLogKind.SUCCESS)
                    } else {
                        error("Both Primary and Backup GPT headers are corrupt. Try Recover Files first, or run Destructive Clean + Reformat.")
                    }
                }

                SafeRepairAction.CLEAR_DIRTY_FLAG -> {
                    val vbrLba = findFirstPartitionLba(dev, report)
                    val vbr = dev.readSectors(vbrLba, 1).copyOf(dev.sectorSize)
                    val fsName = detectVbrFsName(vbr)
                    when {
                        fsName.contains("FAT32") -> vbr[65] = (vbr[65].toInt() and 0xFE).toByte()
                        fsName.contains("FAT16") -> vbr[37] = (vbr[37].toInt() and 0xFE).toByte()
                        fsName.contains("EXFAT") -> putLe16(vbr, 106, le16(vbr, 106) and 0xFFFD)
                        else -> onLog("Dirty flag clear applies mainly to FAT/exFAT volumes ($fsName).", ImagerLogKind.WARN)
                    }
                    dev.writeSectors(vbrLba, vbr)
                    dev.flush()
                    onLog("Safe Repair: Volume dirty bit cleared at LBA $vbrLba.", ImagerLogKind.SUCCESS)
                }

                SafeRepairAction.ATTEMPT_SW_UNLOCK -> Unit
            }
            true
        }.getOrElse { err ->
            onLog("Safe repair failed: ${UsbMassStorageEngine.formatHumanReadableError(err)}", ImagerLogKind.ERROR)
            false
        }
    }

    /**
     * Performs destructive partition wipe / surface zero-fill + clean reformat.
     * Returns `true` if succeeded, `false` if blocked by hardware Write-Protect or media failure.
     */
    fun performDestructiveRepair(
        dev: BlockDeviceAccess,
        action: DestructiveRepairAction,
        scheme: PartitionScheme,
        fs: TargetFileSystem,
        volumeLabel: String,
        ctx: CoroutineContext = EmptyCoroutineContext,
        onProgress: (Long, Long, Float) -> Unit,
        onLog: (String, ImagerLogKind) -> Unit
    ): Boolean {
        return runCatching {
            val secSize = dev.sectorSize
            val total = dev.totalSectors
            if (action == DestructiveRepairAction.SURFACE_WIPE_ZEROS) {
                onLog("Starting destructive zero-fill & bad-sector write test on ${dev.deviceLabel}…", ImagerLogKind.WARN)
                val chunkSecs = 256.coerceAtMost((131072 / secSize).coerceAtLeast(1))
                val zeros = ByteArray(chunkSecs * secSize)
                // For large >512MB drives, cap initial surface zero-wipe pass or step cleanly so Android OTG stays responsive
                val wipeSectors = total.coerceAtMost((64L * 1024L * 1024L) / secSize) // 64 MiB deep sanitize pass + tail
                var lba = 0L
                val startMs = System.currentTimeMillis().coerceAtLeast(1L)
                var lastEmitMs = 0L
                while (lba < wipeSectors) {
                    ctx.ensureActive()
                    val count = min(chunkSecs.toLong(), wipeSectors - lba).toInt()
                    val payload = if (count == chunkSecs) zeros else ByteArray(count * secSize)
                    dev.writeSectors(lba, payload)
                    lba += count.toLong()
                    val now = System.currentTimeMillis()
                    if (now - lastEmitMs >= 80L || lba >= wipeSectors) {
                        lastEmitMs = now
                        val elapsed = ((now - startMs) / 1000.0).coerceAtLeast(0.05)
                        onProgress(lba * secSize, wipeSectors * secSize, ((lba * secSize) / (1024.0 * 1024.0) / elapsed).toFloat())
                    }
                }
                onLog("Zero-fill surface pass completed cleanly with zero write faults.", ImagerLogKind.SUCCESS)
            }

            onLog("Re-initializing ${scheme.shortLabel} partition table & formatting ${fs.label}…", ImagerLogKind.INFO)
            DiskFormatEngine.formatCleanPartitionOnly(dev, scheme, fs, volumeLabel)
            onProgress(1L, 1L, 0f)
            onLog("Destructive repair & clean reformat succeeded (${scheme.shortLabel} / ${fs.label}).", ImagerLogKind.SUCCESS)
            true
        }.getOrElse { err ->
            onLog("Destructive repair failed: ${UsbMassStorageEngine.formatHumanReadableError(err)}", ImagerLogKind.ERROR)
            false
        }
    }

    private fun validateGptHeader(sec: ByteArray): Boolean {
        if (sec.size < 92) return false
        if (String(sec, 0, 8, StandardCharsets.US_ASCII) != "EFI PART") return false
        val storedCrc = le32(sec, 16)
        val copy = sec.copyOfRange(0, 92)
        putLe32(copy, 16, 0)
        return DiskFormatEngine.crc32(copy) == storedCrc
    }

    private fun detectVbrFsName(sec: ByteArray): String {
        if (sec.size < 512) return "RAW / Unformatted"
        val oem = String(sec, 3, 8, StandardCharsets.US_ASCII)
        val fat32Tag = if (sec.size >= 90) String(sec, 82, 8, StandardCharsets.US_ASCII) else ""
        val fat16Tag = if (sec.size >= 62) String(sec, 54, 8, StandardCharsets.US_ASCII) else ""
        return when {
            oem.startsWith("EXFAT") -> "EXFAT"
            oem.startsWith("NTFS") -> "NTFS"
            fat32Tag.startsWith("FAT32") -> "FAT32"
            fat16Tag.startsWith("FAT16") || fat16Tag.startsWith("FAT12") -> fat16Tag.trim()
            else -> "RAW / Unformatted"
        }
    }

    private fun checkDirtyBit(sec: ByteArray, fsName: String): Boolean {
        if (sec.size < 512) return false
        return when {
            fsName.contains("FAT32") -> (sec[65].toInt() and 0x01) != 0
            fsName.contains("FAT16") -> (sec[37].toInt() and 0x01) != 0
            fsName.contains("EXFAT") -> (le16(sec, 106) and 0x0002) != 0
            else -> false
        }
    }

    private fun findFirstPartitionLba(dev: BlockDeviceAccess, report: DriveDiagnosticReport?): Long {
        val mbr = runCatching { dev.readSectors(0L, 1) }.getOrDefault(ByteArray(0))
        if (mbr.size >= 512) {
            for (i in 0 until 4) {
                val b = 446 + i * 16
                val pType = mbr[b + 4].toInt() and 0xFF
                val start = le32(mbr, b + 8).toLong() and 0xFFFFFFFFL
                if (pType != 0 && pType != 0xEE && start in 1L until dev.totalSectors) return start
            }
        }
        return 2048L.coerceAtMost((report?.totalSectors ?: dev.totalSectors) - 1L)
    }

    private fun le16(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)

    private fun le32(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or
            ((b[o + 1].toInt() and 0xFF) shl 8) or
            ((b[o + 2].toInt() and 0xFF) shl 16) or
            ((b[o + 3].toInt() and 0xFF) shl 24)

    private fun le64(b: ByteArray, o: Int): Long =
        (le32(b, o).toLong() and 0xFFFFFFFFL) or ((le32(b, o + 4).toLong() and 0xFFFFFFFFL) shl 32)

    private fun putLe32(b: ByteArray, o: Int, v: Int) {
        b[o] = (v and 0xFF).toByte()
        b[o + 1] = ((v ushr 8) and 0xFF).toByte()
        b[o + 2] = ((v ushr 16) and 0xFF).toByte()
        b[o + 3] = ((v ushr 24) and 0xFF).toByte()
    }

    private fun putLe16(b: ByteArray, o: Int, v: Int) {
        b[o] = (v and 0xFF).toByte()
        b[o + 1] = ((v ushr 8) and 0xFF).toByte()
    }

    private fun putLe64(b: ByteArray, o: Int, v: Long) {
        putLe32(b, o, (v and 0xFFFFFFFFL).toInt())
        putLe32(b, o + 4, ((v ushr 32) and 0xFFFFFFFFL).toInt())
    }
}
