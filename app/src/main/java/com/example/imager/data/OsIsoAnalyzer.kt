package com.example.imager.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.min

data class DiscFileEntry(
    val path: String,
    val isDirectory: Boolean,
    val extentByteOffset: Long,
    val sizeBytes: Long,
    val inlineData: ByteArray? = null
)

/**
 * Pure-Kotlin analyzer & extractor supporting:
 * - ISO-9660 + Joliet UTF-16BE
 * - UDF Bridge (ECMA-167) used by official Windows Vista / 7 / 8 / 10 / 11 ISOs
 * - El Torito Boot Catalog (floppies for Windows 95/98/Me & No-Emulation for XP+)
 * - ISOHybrid MBR/GPT signatures used by Debian / Ubuntu / Kali / Mint ISOs
 */
object OsIsoAnalyzer {

    private const val ISO_SECTOR = 2048L

    fun analyzeImage(
        context: Context,
        sourceName: String,
        localFile: File?,
        uri: Uri?
    ): Result<OsIsoAnalysis> = runCatching {
        val file = resolveReadableFile(context, sourceName, localFile, uri)
        val analyzed = analyzeLocalFile(file, sourceName, localFile?.absolutePath, uri)
        if (localFile == null) analyzed.copy(resolvedCachePath = file.absolutePath) else analyzed
    }

    fun analyzeLocalFile(
        file: File,
        displayName: String = file.name,
        localPath: String? = file.absolutePath,
        uri: Uri? = null
    ): OsIsoAnalysis {
        require(file.exists() && file.length() >= 512L) { "Selected image file is empty or unreadable." }
        val fileSize = file.length()

        return RandomAccessFile(file, "r").use { raf ->
            // 1. Inspect LBA 0 (512-byte sector) for ISOHybrid / MBR / Protective MBR
            val mbrSector = readFullyAt(raf, 0L, 512)
            val hasMbrSig = mbrSector.size == 512 &&
                (mbrSector[510].toInt() and 0xFF) == 0x55 &&
                (mbrSector[511].toInt() and 0xFF) == 0xAA
            val mbrAscii = String(mbrSector, StandardCharsets.ISO_8859_1)
            val hasIsoHybridMarker = hasMbrSig && (
                mbrAscii.contains("ISOLINUX", ignoreCase = true) ||
                    mbrAscii.contains("GRUB", ignoreCase = true) ||
                    hasGptAtLba1(raf) ||
                    hasNonZeroMbrPartition(mbrSector)
                )

            // 2. Scan ISO-9660 Volume Descriptors (sectors 16..31)
            var pvdLabel = ""
            var hasIso9660 = false
            var hasJoliet = false
            var hasUdfBridge = false
            var isoRootOffset = 0L
            var isoRootSize = 0L
            var jolietRootOffset = 0L
            var jolietRootSize = 0L
            var elToritoCatalogLba: Long? = null

            if (fileSize >= 17L * ISO_SECTOR) {
                for (sec in 16..31) {
                    val vd = readFullyAt(raf, sec * ISO_SECTOR, 2048)
                    if (vd.size < 2048) break
                    val vdType = vd[0].toInt() and 0xFF
                    val ident = String(vd, 1, 5, StandardCharsets.US_ASCII)
                    if (vdType == 255) break
                    if (ident == "CD001") {
                        when (vdType) {
                            1 -> {
                                hasIso9660 = true
                                pvdLabel = String(vd, 40, 32, StandardCharsets.US_ASCII).trim()
                                isoRootOffset = (le32(vd, 156 + 2) and 0xFFFFFFFFL) * ISO_SECTOR
                                isoRootSize = le32(vd, 156 + 10) and 0xFFFFFFFFL
                            }
                            2 -> {
                                // Check Joliet UCS-2 escape sequence at offset 88
                                val esc0 = vd[88].toInt() and 0xFF
                                val esc1 = vd[89].toInt() and 0xFF
                                if (esc0 == 0x25 && esc1 == 0x2F) {
                                    hasJoliet = true
                                    val jLbl = String(vd, 40, 32, StandardCharsets.UTF_16BE).trim('\u0000', ' ')
                                    if (jLbl.isNotBlank()) pvdLabel = jLbl
                                    jolietRootOffset = (le32(vd, 156 + 2) and 0xFFFFFFFFL) * ISO_SECTOR
                                    jolietRootSize = le32(vd, 156 + 10) and 0xFFFFFFFFL
                                }
                            }
                            0 -> {
                                val sysId = String(vd, 7, 23, StandardCharsets.US_ASCII).trim('\u0000', ' ')
                                if (sysId.startsWith("EL TORITO SPECIFICATION")) {
                                    elToritoCatalogLba = le32(vd, 71) and 0xFFFFFFFFL
                                }
                            }
                        }
                    } else if (ident == "BEA01" || ident == "NSR02" || ident == "NSR03") {
                        hasUdfBridge = true
                    }
                }
            }

            // 3. Parse El Torito Boot Catalog if present
            var elToritoBootOffsetLba: Long? = null
            var elToritoBootBytes = 0L
            var hasElToritoBios = false
            var hasElToritoEfi = false
            elToritoCatalogLba?.let { catLba ->
                val cat = readFullyAt(raf, catLba * ISO_SECTOR, 2048)
                if (cat.size >= 64 && (cat[0].toInt() and 0xFF) == 0x01) {
                    val bootInd = cat[32].toInt() and 0xFF
                    if (bootInd == 0x88) {
                        hasElToritoBios = true
                        val mediaType = cat[33].toInt() and 0x0F
                        val sectorCount512 = le16(cat, 38).coerceAtLeast(1)
                        val rba = le32(cat, 40) and 0xFFFFFFFFL
                        if (rba > 0L) {
                            elToritoBootOffsetLba = rba
                            elToritoBootBytes = when (mediaType) {
                                1 -> 1200L * 1024L
                                2 -> 1440L * 1024L
                                3 -> 2880L * 1024L
                                else -> sectorCount512.toLong() * 512L
                            }
                        }
                    }
                    // Scan subsequent Section Headers for EFI entry (platformId == 0xEF)
                    var off = 64
                    while (off + 32 <= cat.size) {
                        val headerType = cat[off].toInt() and 0xFF
                        val platform = cat[off + 1].toInt() and 0xFF
                        if ((headerType == 0x90 || headerType == 0x91) && platform == 0xEF) {
                            hasElToritoEfi = true
                        }
                        off += 32
                    }
                }
            }

            // 4. Read directory entries: try UDF first (Windows Vista..11), then Joliet, then ISO-9660
            val udfEntries = if (hasUdfBridge) runCatching { readUdfEntries(raf, fileSize) }.getOrDefault(emptyList()) else emptyList()
            val isoOrJolietEntries = when {
                jolietRootOffset > 0L -> runCatching { readIsoDirTree(raf, jolietRootOffset, jolietRootSize, isJoliet = true) }.getOrDefault(emptyList())
                isoRootOffset > 0L -> runCatching { readIsoDirTree(raf, isoRootOffset, isoRootSize, isJoliet = false) }.getOrDefault(emptyList())
                else -> emptyList()
            }

            // Prefer UDF when it contains richer payload (Windows Vista–11 ISOs put only README.TXT in ISO-9660!)
            val entries = when {
                udfEntries.size > isoOrJolietEntries.size + 1 -> udfEntries
                isoOrJolietEntries.isNotEmpty() -> isoOrJolietEntries
                else -> udfEntries
            }

            val lowerPaths = entries.map { it.path.lowercase(Locale.ROOT) }
            val largestFile = entries.filter { !it.isDirectory }.maxByOrNull { it.sizeBytes }
            val hasUefiBoot = hasElToritoEfi || lowerPaths.any {
                it == "efi/boot/bootx64.efi" || it == "efi/boot/bootaa64.efi" || it == "efi/boot/bootia32.efi"
            }

            // 5. Identify OS Family & Edition + Official Proven-Viable Recommendation
            val lowerLabel = pvdLabel.lowercase(Locale.ROOT)
            val lowerName = displayName.lowercase(Locale.ROOT)
            val win9xHit = lowerPaths.any {
                it.startsWith("win95/") || it.startsWith("win98/") || it.startsWith("win9x/") ||
                    it == "io.sys" || it.endsWith("win98_21.cab") || it.endsWith("win95_02.cab")
            } || lowerName.contains("win95") || lowerName.contains("win98") || lowerName.contains("winme")

            val winXpHit = lowerPaths.any {
                it == "i386/txtsetup.sif" || it == "amd64/txtsetup.sif" || it == "win51" ||
                    it == "win51ip" || it == "win51ic" || it == "i386/ntdetect.com"
            } || lowerName.contains("winxp") || lowerName.contains("windows_xp") ||
                lowerName.contains("win2000") || lowerName.contains("win2k")

            val debianHit = lowerPaths.any {
                it == ".disk/info" || it.startsWith("dists/") || it.startsWith("live/") ||
                    it.startsWith("casper/") || it == "casper/filesystem.squashfs" ||
                    it == "live/filesystem.squashfs"
            } || lowerLabel.contains("debian") || lowerLabel.contains("ubuntu") ||
                lowerLabel.contains("kali") || lowerLabel.contains("mint") ||
                lowerLabel.contains("pop") || lowerLabel.contains("proxmox") ||
                lowerLabel.contains("tails") || lowerLabel.contains("parrot") ||
                lowerName.contains("debian") || lowerName.contains("ubuntu") ||
                lowerName.contains("kali") || lowerName.contains("mint")

            val modernWinHit = lowerPaths.any {
                it == "sources/install.wim" || it == "sources/install.esd" || it == "sources/boot.wim"
            }

            val family: OsFamily
            val editionLabel: String
            when {
                win9xHit -> {
                    family = OsFamily.WINDOWS_9X
                    editionLabel = when {
                        lowerPaths.any { it.startsWith("win95/") } || lowerName.contains("95") -> "Windows 95 (FAT16/FAT32 Setup Media)"
                        lowerPaths.any { it.startsWith("win9x/") } || lowerName.contains("me") -> "Windows Millennium Edition (FAT32)"
                        else -> "Windows 98 / 98 SE (FAT32 LBA)"
                    }
                }
                winXpHit -> {
                    family = OsFamily.WINDOWS_NT_XP
                    editionLabel = when {
                        lowerPaths.any { it == "amd64/txtsetup.sif" } -> "Windows XP / Server 2003 x64 (NT 5.2)"
                        lowerPaths.any { it == "win51ic" || it == "win51ip" } || lowerName.contains("xp") -> "Windows XP (NT 5.1)"
                        else -> "Windows NT 4 / 2000 / 2003 (NT 5.x)"
                    }
                }
                debianHit -> {
                    family = OsFamily.DEBIAN_LINUX
                    editionLabel = when {
                        lowerLabel.contains("ubuntu") || lowerName.contains("ubuntu") -> "Ubuntu (Debian-Based ISOHybrid)"
                        lowerLabel.contains("kali") || lowerName.contains("kali") -> "Kali Linux (Debian-Based ISOHybrid)"
                        lowerLabel.contains("mint") || lowerName.contains("mint") -> "Linux Mint (Debian/Ubuntu-Based)"
                        lowerLabel.contains("proxmox") || lowerName.contains("proxmox") -> "Proxmox VE (Debian-Based ISOHybrid)"
                        lowerLabel.contains("tails") || lowerName.contains("tails") -> "Tails OS (Debian-Based ISOHybrid)"
                        else -> "Debian GNU/Linux (${if (pvdLabel.isNotBlank()) pvdLabel else "ISOHybrid"})"
                    }
                }
                modernWinHit || lowerName.contains("win11") || lowerName.contains("win10") || lowerName.contains("win7") || lowerName.contains("win8") -> {
                    val installBytes = entries.firstOrNull {
                        val l = it.path.lowercase(Locale.ROOT)
                        l == "sources/install.wim" || l == "sources/install.esd"
                    }?.sizeBytes ?: 0L

                    val isWin11 = lowerName.contains("win11") || lowerName.contains("windows 11") ||
                        lowerName.contains("22621") || lowerName.contains("22631") || lowerName.contains("26100") ||
                        lowerLabel.contains("22621") || lowerLabel.contains("22631") || lowerLabel.contains("26100") ||
                        lowerLabel.contains("win11")
                    val isWin7Or8 = lowerName.contains("win7") || lowerName.contains("win8") ||
                        lowerName.contains("vista") || lowerLabel.contains("grmcul") ||
                        (installBytes in 1L..(3_200_000_000L) && lowerName.contains("windows_7"))
                    val isWin10 = !isWin11 && !isWin7Or8 && (
                        lowerName.contains("win10") || lowerName.contains("windows 10") ||
                            lowerLabel.contains("1904") || lowerLabel.contains("cccoma") || installBytes > 0L
                        )

                    when {
                        isWin11 -> {
                            family = OsFamily.WINDOWS_11
                            editionLabel = "Windows 11 x64 (${pvdLabel.ifBlank { "UEFI GPT" }})"
                        }
                        isWin10 -> {
                            family = OsFamily.WINDOWS_10
                            editionLabel = "Windows 10 (${pvdLabel.ifBlank { "BIOS + UEFI" }})"
                        }
                        else -> {
                            family = OsFamily.WINDOWS_VISTA_8
                            editionLabel = "Windows Vista / 7 / 8.x (${pvdLabel.ifBlank { "NT 6.x" }})"
                        }
                    }
                }
                !hasIso9660 && !hasUdfBridge -> {
                    family = OsFamily.GENERIC_IMG
                    editionLabel = if (hasIsoHybridMarker) "Raw Hybrid Disk Image (.img)" else "Raw Disk Image"
                }
                else -> {
                    family = OsFamily.GENERIC_IMG
                    editionLabel = "Bootable ISO-9660 Disc (${pvdLabel.ifBlank { displayName }})"
                }
            }

            val largestSize = largestFile?.sizeBytes ?: 0L
            val exceedsFat32 = largestSize > TargetFileSystem.FAT32.maxSingleFileBytes
            val guide = OsOfficialCatalog.forFamily(family)

            val recStrategy = when {
                family == OsFamily.DEBIAN_LINUX && hasIsoHybridMarker -> WriteStrategy.ISOHYBRID_RAW_DD
                family == OsFamily.GENERIC_IMG && !hasIso9660 -> WriteStrategy.ISOHYBRID_RAW_DD
                family == OsFamily.DEBIAN_LINUX -> WriteStrategy.ISOHYBRID_RAW_DD
                else -> guide.recommendedStrategy
            }
            val recScheme = when {
                family == OsFamily.WINDOWS_11 -> PartitionScheme.GPT
                family == OsFamily.WINDOWS_10 && hasUefiBoot -> PartitionScheme.GPT
                family == OsFamily.DEBIAN_LINUX -> PartitionScheme.GPT
                else -> guide.recommendedScheme
            }
            val recFs = when {
                recStrategy == WriteStrategy.ISOHYBRID_RAW_DD -> TargetFileSystem.ISOHYBRID_RAW
                family == OsFamily.WINDOWS_9X && lowerName.contains("95") -> TargetFileSystem.FAT16
                family == OsFamily.WINDOWS_9X -> TargetFileSystem.FAT32
                family == OsFamily.WINDOWS_NT_XP -> TargetFileSystem.NTFS
                exceedsFat32 -> TargetFileSystem.NTFS
                else -> guide.recommendedFs
            }

            val warnings = buildList {
                if (exceedsFat32) {
                    add("Largest file '${largestFile?.path}' is ${formatSize(largestSize)}, which exceeds FAT32's 4 GiB (4,294,967,295 B) single-file limit. Use NTFS (or split install.wim into .swm chunks for strict UEFI FAT32).")
                }
                if (family == OsFamily.WINDOWS_9X && fileSize > 2L * 1024L * 1024L * 1024L && recFs == TargetFileSystem.FAT16) {
                    add("FAT16 volumes are limited to 2 GB maximum; ensure target partition fits within 2 GB.")
                }
                if (family == OsFamily.WINDOWS_NT_XP) {
                    add("Windows XP/2000 requires Legacy BIOS / CSM enabled on the target PC; pure UEFI Class 3 machines cannot boot NT 5.x.")
                }
                if (family == OsFamily.DEBIAN_LINUX && !hasIsoHybridMarker) {
                    add("No MBR/GPT hybrid header found at LBA 0 of this Linux ISO; FAT32 file extraction may work better than raw dd.")
                }
                if (family == OsFamily.WINDOWS_VISTA_8 && !hasUefiBoot) {
                    add("EFI boot loader (/efi/boot/bootx64.efi) was not found in ISO root — Legacy BIOS (MBR) boot is recommended.")
                }
            }

            val formatDesc = buildList {
                if (hasUdfBridge) add("UDF Bridge")
                if (hasJoliet) add("Joliet")
                if (hasIso9660) add("ISO-9660")
                if (elToritoCatalogLba != null) add("El Torito")
                if (hasIsoHybridMarker) add("ISOHybrid")
                if (isEmpty()) add("Raw IMG/MBR")
            }.joinToString(" + ")

            OsIsoAnalysis(
                sourceName = displayName,
                localPath = localPath,
                uri = uri,
                sizeBytes = fileSize,
                containerFormat = formatDesc,
                volumeLabel = pvdLabel.ifBlank { displayName.substringBeforeLast('.').take(11).uppercase(Locale.US) },
                detectedFamily = family,
                detectedEditionLabel = editionLabel,
                hasIsoHybridBoot = hasIsoHybridMarker,
                hasUefiBoot = hasUefiBoot,
                hasLegacyBiosBoot = hasMbrSig || hasElToritoBios || win9xHit || winXpHit,
                elToritoBootImageOffsetLba = elToritoBootOffsetLba,
                elToritoBootImageBytes = elToritoBootBytes,
                fileCount = entries.count { !it.isDirectory },
                largestEntryPath = largestFile?.path,
                largestEntryBytes = largestSize,
                exceedsFat32FileLimit = exceedsFat32,
                recommendedScheme = recScheme,
                recommendedFs = recFs,
                recommendedStrategy = recStrategy,
                compatibilityWarnings = warnings,
                sampleEntries = entries.take(20).map { (if (it.isDirectory) "[DIR] " else "") + it.path }
            )
        }
    }

    /**
     * Reads all file & directory entries from an ISO using UDF (preferred on Win7/8/10/11) or Joliet/ISO-9660.
     */
    fun readAllDiscEntries(file: File): List<DiscFileEntry> {
        RandomAccessFile(file, "r").use { raf ->
            var hasUdf = false
            var isoRootOff = 0L
            var isoRootLen = 0L
            var jolietRootOff = 0L
            var jolietRootLen = 0L

            for (sec in 16..31) {
                val vd = readFullyAt(raf, sec * ISO_SECTOR, 2048)
                if (vd.size < 2048) break
                val vdType = vd[0].toInt() and 0xFF
                val ident = String(vd, 1, 5, StandardCharsets.US_ASCII)
                if (vdType == 255) break
                if (ident == "CD001") {
                    if (vdType == 1) {
                        isoRootOff = (le32(vd, 156 + 2) and 0xFFFFFFFFL) * ISO_SECTOR
                        isoRootLen = le32(vd, 156 + 10) and 0xFFFFFFFFL
                    } else if (vdType == 2 && (vd[88].toInt() and 0xFF) == 0x25 && (vd[89].toInt() and 0xFF) == 0x2F) {
                        jolietRootOff = (le32(vd, 156 + 2) and 0xFFFFFFFFL) * ISO_SECTOR
                        jolietRootLen = le32(vd, 156 + 10) and 0xFFFFFFFFL
                    }
                } else if (ident == "BEA01" || ident == "NSR02" || ident == "NSR03") {
                    hasUdf = true
                }
            }

            val udf = if (hasUdf) runCatching { readUdfEntries(raf, file.length()) }.getOrDefault(emptyList()) else emptyList()
            val iso = when {
                jolietRootOff > 0L -> runCatching { readIsoDirTree(raf, jolietRootOff, jolietRootLen, isJoliet = true) }.getOrDefault(emptyList())
                isoRootOff > 0L -> runCatching { readIsoDirTree(raf, isoRootOff, isoRootLen, isJoliet = false) }.getOrDefault(emptyList())
                else -> emptyList()
            }
            return if (udf.size > iso.size + 1) udf else iso
        }
    }

    fun resolveReadableFile(context: Context, sourceName: String, localFile: File?, uri: Uri?): File {
        if (localFile != null && localFile.exists() && localFile.canRead()) return localFile
        requireNotNull(uri) { "Image file could not be read. Re-select it via PaneVault." }
        val cacheDir = File(context.cacheDir, "imager_iso_cache").apply { mkdirs() }
        val safeName = sourceName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "os_image.iso" }
        val cached = File(cacheDir, safeName)

        // Reuse existing cached ISO when SAF reported size matches exactly
        val expectedSize = runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getLong(0) else -1L
            } ?: -1L
        }.getOrDefault(-1L)
        if (cached.exists() && cached.canRead() && expectedSize > 0L && cached.length() == expectedSize) {
            return cached
        }

        // Remove older cached ISOs so app cache never balloons across multiple multi-GB images
        cacheDir.listFiles()?.forEach { old ->
            if (old.isFile && old.name != safeName) old.delete()
        }

        context.contentResolver.openInputStream(uri)?.use { input ->
            cached.outputStream().buffered(256 * 1024).use { output -> input.copyTo(output, 256 * 1024) }
        } ?: error("Unable to open image URI via Android Storage.")
        return cached
    }

    // ---- ISO-9660 + Joliet Reader ----

    private fun readIsoDirTree(
        raf: RandomAccessFile,
        rootOffset: Long,
        rootLen: Long,
        isJoliet: Boolean
    ): List<DiscFileEntry> {
        val out = mutableListOf<DiscFileEntry>()
        val queue = ArrayDeque<Triple<String, Long, Long>>()
        queue.add(Triple("", rootOffset, rootLen))
        val visitedOffsets = HashSet<Long>()

        while (queue.isNotEmpty() && out.size < 25_000) {
            val (prefix, dirOff, dirLen) = queue.removeFirst()
            if (!visitedOffsets.add(dirOff)) continue
            val len = dirLen.coerceIn(0L, 4L * 1024L * 1024L).toInt()
            if (len <= 0) continue
            val bytes = readFullyAt(raf, dirOff, len)
            var pos = 0
            while (pos < bytes.size) {
                val recLen = bytes[pos].toInt() and 0xFF
                if (recLen == 0) {
                    val nextSector = ((pos / 2048) + 1) * 2048
                    if (nextSector >= bytes.size) break
                    pos = nextSector
                    continue
                }
                if (pos + recLen > bytes.size || recLen < 33) break
                val extentLba = le32(bytes, pos + 2) and 0xFFFFFFFFL
                val dataLen = le32(bytes, pos + 10) and 0xFFFFFFFFL
                val flags = bytes[pos + 25].toInt() and 0xFF
                val identLen = bytes[pos + 32].toInt() and 0xFF
                if (33 + identLen <= recLen && identLen > 0) {
                    val id0 = bytes[pos + 33].toInt() and 0xFF
                    if (!(identLen == 1 && (id0 == 0 || id0 == 1))) {
                        val rawName = if (isJoliet) {
                            String(bytes, pos + 33, identLen, StandardCharsets.UTF_16BE)
                        } else {
                            String(bytes, pos + 33, identLen, StandardCharsets.US_ASCII)
                        }.substringBefore(';').trim('\u0000')
                        if (rawName.isNotBlank()) {
                            val cleanPath = if (prefix.isEmpty()) rawName else "$prefix/$rawName"
                            val isDir = (flags and 0x02) != 0
                            val childOff = extentLba * ISO_SECTOR
                            out.add(DiscFileEntry(cleanPath, isDir, childOff, dataLen))
                            if (isDir) {
                                queue.add(Triple(cleanPath, childOff, dataLen))
                            }
                        }
                    }
                }
                pos += recLen
            }
        }
        return out
    }

    // ---- ECMA-167 / UDF Bridge Reader (for Windows Vista / 7 / 8 / 10 / 11 ISOs) ----

    private fun readUdfEntries(raf: RandomAccessFile, fileSize: Long): List<DiscFileEntry> {
        if (fileSize < 257L * ISO_SECTOR) return emptyList()
        val avdp = readFullyAt(raf, 256L * ISO_SECTOR, 512)
        if (avdp.size < 32 || le16(avdp, 0) != 2) return emptyList() // TagID 2 = AVDP

        val mvdsExtentLen = le32(avdp, 16) and 0xFFFFFFFFL
        val mvdsLocLba = le32(avdp, 20) and 0xFFFFFFFFL
        val mvdsSectors = (mvdsExtentLen / ISO_SECTOR).coerceIn(1L, 64L).toInt()

        var partStartLba = 0L
        var fsdRelLba = 0L

        for (i in 0 until mvdsSectors) {
            val sec = readFullyAt(raf, (mvdsLocLba + i) * ISO_SECTOR, 2048)
            if (sec.size < 24) break
            val tagId = le16(sec, 0)
            if (tagId == 8) break // Terminating Descriptor
            if (tagId == 5 && sec.size >= 196) { // Partition Descriptor
                partStartLba = le32(sec, 188) and 0xFFFFFFFFL
            } else if (tagId == 6 && sec.size >= 412) { // Logical Volume Descriptor
                // LogicalVolumeContentsUse long_ad at offset 248 (len 16): len@0, lbn@4
                fsdRelLba = le32(sec, 248 + 4) and 0xFFFFFFFFL
            }
        }
        if (partStartLba == 0L) return emptyList()

        val fsdSec = readFullyAt(raf, (partStartLba + fsdRelLba) * ISO_SECTOR, 2048)
        if (fsdSec.size < 416 || le16(fsdSec, 0) != 256) return emptyList() // File Set Descriptor
        val rootIcbBlock = le32(fsdSec, 400 + 4) and 0xFFFFFFFFL

        val result = mutableListOf<DiscFileEntry>()
        val queue = ArrayDeque<Pair<String, Long>>()
        queue.add("" to rootIcbBlock)
        val visited = HashSet<Long>()

        while (queue.isNotEmpty() && result.size < 30_000) {
            val (prefix, icbRelLba) = queue.removeFirst()
            if (!visited.add(icbRelLba)) continue
            val dirStream = readUdfFileData(raf, partStartLba, icbRelLba, maxBytes = 8 * 1024 * 1024) ?: continue
            var pos = 0
            while (pos + 38 <= dirStream.size) {
                val tag = le16(dirStream, pos)
                if (tag != 257) break // File Identifier Descriptor
                val fileChars = dirStream[pos + 18].toInt() and 0xFF
                val idLen = dirStream[pos + 19].toInt() and 0xFF
                val childIcbRel = le32(dirStream, pos + 20 + 4) and 0xFFFFFFFFL
                val impUseLen = le16(dirStream, pos + 36)
                val totalRecLen = ((38 + impUseLen + idLen + 3) / 4) * 4
                val isParent = (fileChars and 0x08) != 0
                val isDeleted = (fileChars and 0x04) != 0
                val isDir = (fileChars and 0x02) != 0
                val idOff = pos + 38 + impUseLen
                if (!isParent && !isDeleted && idLen > 0 && idOff + idLen <= dirStream.size) {
                    val name = decodeUdfDString(dirStream, idOff, idLen)
                    if (name.isNotBlank()) {
                        val fullPath = if (prefix.isEmpty()) name else "$prefix/$name"
                        if (isDir) {
                            result.add(DiscFileEntry(fullPath, true, (partStartLba + childIcbRel) * ISO_SECTOR, 0L))
                            queue.add(fullPath to childIcbRel)
                        } else {
                            val fileLoc = resolveUdfFileLocation(raf, partStartLba, childIcbRel)
                            if (fileLoc != null) {
                                result.add(
                                    DiscFileEntry(
                                        path = fullPath,
                                        isDirectory = false,
                                        extentByteOffset = fileLoc.first,
                                        sizeBytes = fileLoc.second,
                                        inlineData = fileLoc.third
                                    )
                                )
                            }
                        }
                    }
                }
                pos += totalRecLen.coerceAtLeast(40)
            }
        }
        return result
    }

    private fun readUdfFileData(raf: RandomAccessFile, partStartLba: Long, icbRelLba: Long, maxBytes: Int): ByteArray? {
        val fe = readFullyAt(raf, (partStartLba + icbRelLba) * ISO_SECTOR, 2048)
        if (fe.size < 180) return null
        val tag = le16(fe, 0)
        if (tag != 261 && tag != 266) return null
        val allocDescType = le16(fe, 34) and 0x07
        val infoLen = le64(fe, 56).coerceIn(0L, maxBytes.toLong()).toInt()
        val lEa = (if (tag == 261) le32(fe, 168) else le32(fe, 208)).coerceIn(0L, 2048L).toInt()
        val lAd = (if (tag == 261) le32(fe, 172) else le32(fe, 212)).coerceIn(0L, 2048L).toInt()
        val adOff = (if (tag == 261) 176 else 216) + lEa
        if (adOff + lAd > fe.size) return null

        return when (allocDescType) {
            3 -> fe.copyOfRange(adOff, min(fe.size, adOff + infoLen)) // Inline data inside ICB
            0 -> { // Short Allocation Descriptors (8 bytes each: len@0, pos@4)
                val out = ByteArray(infoLen)
                var written = 0
                var p = adOff
                while (p + 8 <= adOff + lAd && written < infoLen) {
                    val segLen = (le32(fe, p) and 0x3FFFFFFFL).toInt()
                    val segPos = le32(fe, p + 4) and 0xFFFFFFFFL
                    if (segLen > 0) {
                        val toRead = min(segLen, infoLen - written)
                        val chunk = readFullyAt(raf, (partStartLba + segPos) * ISO_SECTOR, toRead)
                        System.arraycopy(chunk, 0, out, written, chunk.size)
                        written += chunk.size
                    }
                    p += 8
                }
                out
            }
            1 -> { // Long Allocation Descriptors (16 bytes each: len@0, lbn@4)
                val out = ByteArray(infoLen)
                var written = 0
                var p = adOff
                while (p + 16 <= adOff + lAd && written < infoLen) {
                    val segLen = (le32(fe, p) and 0x3FFFFFFFL).toInt()
                    val segPos = le32(fe, p + 4) and 0xFFFFFFFFL
                    if (segLen > 0) {
                        val toRead = min(segLen, infoLen - written)
                        val chunk = readFullyAt(raf, (partStartLba + segPos) * ISO_SECTOR, toRead)
                        System.arraycopy(chunk, 0, out, written, chunk.size)
                        written += chunk.size
                    }
                    p += 16
                }
                out
            }
            else -> null
        }
    }

    private fun resolveUdfFileLocation(raf: RandomAccessFile, partStartLba: Long, icbRelLba: Long): Triple<Long, Long, ByteArray?>? {
        val fe = readFullyAt(raf, (partStartLba + icbRelLba) * ISO_SECTOR, 2048)
        if (fe.size < 180) return null
        val tag = le16(fe, 0)
        if (tag != 261 && tag != 266) return null
        val allocDescType = le16(fe, 34) and 0x07
        val infoLen = le64(fe, 56).coerceAtLeast(0L)
        val lEa = (if (tag == 261) le32(fe, 168) else le32(fe, 208)).coerceIn(0L, 2048L).toInt()
        val adOff = (if (tag == 261) 176 else 216) + lEa
        if (adOff > fe.size) return null

        return when (allocDescType) {
            3 -> {
                val len = infoLen.coerceAtMost((fe.size - adOff).toLong()).toInt()
                Triple(0L, infoLen, fe.copyOfRange(adOff, adOff + len))
            }
            0 -> {
                if (adOff + 8 > fe.size) return null
                val segPos = le32(fe, adOff + 4) and 0xFFFFFFFFL
                Triple((partStartLba + segPos) * ISO_SECTOR, infoLen, null)
            }
            1 -> {
                if (adOff + 16 > fe.size) return null
                val segPos = le32(fe, adOff + 4) and 0xFFFFFFFFL
                Triple((partStartLba + segPos) * ISO_SECTOR, infoLen, null)
            }
            else -> null
        }
    }

    private fun decodeUdfDString(bytes: ByteArray, offset: Int, len: Int): String {
        if (len <= 1 || offset + len > bytes.size) return ""
        val compId = bytes[offset].toInt() and 0xFF
        return when (compId) {
            8 -> String(bytes, offset + 1, len - 1, StandardCharsets.ISO_8859_1).trim('\u0000')
            16 -> String(bytes, offset + 1, len - 1, StandardCharsets.UTF_16BE).trim('\u0000')
            else -> ""
        }
    }

    private fun hasGptAtLba1(raf: RandomAccessFile): Boolean {
        val sec1 = readFullyAt(raf, 512L, 512)
        return sec1.size >= 8 && String(sec1, 0, 8, StandardCharsets.US_ASCII) == "EFI PART"
    }

    private fun hasNonZeroMbrPartition(mbr: ByteArray): Boolean {
        for (i in 0 until 4) {
            val partType = mbr[446 + i * 16 + 4].toInt() and 0xFF
            if (partType != 0) return true
        }
        return false
    }

    private fun readFullyAt(raf: RandomAccessFile, offset: Long, len: Int): ByteArray {
        if (offset < 0L || offset >= raf.length()) return ByteArray(0)
        val clamped = min(len.toLong(), raf.length() - offset).toInt()
        if (clamped <= 0) return ByteArray(0)
        val out = ByteArray(clamped)
        raf.seek(offset)
        var done = 0
        while (done < clamped) {
            val r = raf.read(out, done, clamped - done)
            if (r <= 0) break
            done += r
        }
        return if (done == clamped) out else out.copyOf(done)
    }

    private fun le16(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)

    private fun le32(b: ByteArray, o: Int): Long =
        ((b[o].toInt() and 0xFF).toLong()) or
            ((b[o + 1].toInt() and 0xFF).toLong() shl 8) or
            ((b[o + 2].toInt() and 0xFF).toLong() shl 16) or
            ((b[o + 3].toInt() and 0xFF).toLong() shl 24)

    private fun le64(b: ByteArray, o: Int): Long =
        (le32(b, o) and 0xFFFFFFFFL) or ((le32(b, o + 4) and 0xFFFFFFFFL) shl 32)

    fun formatSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }
}
