package com.example.data.archive

import com.example.data.ArchiveEntryInfo
import kotlinx.coroutines.ensureActive
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.min

/**
 * Pure-Kotlin reader, extractor, and creator for ISO-9660 / Joliet (.iso) images,
 * and reader/extractor for MBR/FAT12/FAT16/FAT32 raw disk images (.img).
 */
object DiscImageEngine {

    private const val ISO_SECTOR_SIZE = 2048
    private const val ISO_PVD_OFFSET = 16L * ISO_SECTOR_SIZE
    private const val MAX_ISO_SECTORS_SCAN = 32
    private const val MAX_IMG_ENTRIES = 2_000

    private data class IsoDirEntry(
        val path: String,
        val isDirectory: Boolean,
        val extentLba: Long,
        val sizeBytes: Long,
        val modifiedMillis: Long
    )

    private enum class FatType { FAT12, FAT16, FAT32 }

    private data class FatVolume(
        val partitionOffsetBytes: Long,
        val fatType: FatType,
        val bytesPerSector: Int,
        val sectorsPerCluster: Int,
        val reservedSectors: Int,
        val numFats: Int,
        val rootEntryCount: Int,
        val fatSizeSectors: Long,
        val rootDirSectors: Long,
        val firstDataSector: Long,
        val rootCluster: Long,
        val totalClusters: Long
    ) {
        val bytesPerCluster: Long get() = bytesPerSector.toLong() * sectorsPerCluster.toLong()
        val fatStartBytes: Long get() = partitionOffsetBytes + reservedSectors.toLong() * bytesPerSector.toLong()
        val rootDirStartBytes: Long
            get() = partitionOffsetBytes + (reservedSectors.toLong() + numFats.toLong() * fatSizeSectors) * bytesPerSector.toLong()

        fun clusterOffsetBytes(cluster: Long): Long {
            val firstSectorOfCluster = (cluster - 2L) * sectorsPerCluster.toLong() + firstDataSector
            return partitionOffsetBytes + firstSectorOfCluster * bytesPerSector.toLong()
        }
    }

    private data class ImgEntry(
        val path: String,
        val isDirectory: Boolean,
        val firstCluster: Long,
        val sizeBytes: Long,
        val modifiedMillis: Long
    )

    fun looksLikeIso(file: File): Boolean {
        if (!file.exists() || !file.canRead() || file.length() < ISO_PVD_OFFSET + 8) return false
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val sig = ByteArray(6)
                raf.seek(ISO_PVD_OFFSET)
                if (raf.read(sig) < 6) return@runCatching false
                sig[1] == 'C'.code.toByte() &&
                    sig[2] == 'D'.code.toByte() &&
                    sig[3] == '0'.code.toByte() &&
                    sig[4] == '0'.code.toByte() &&
                    sig[5] == '1'.code.toByte()
            }
        }.getOrDefault(false)
    }

    fun inspectIso(file: File): List<ArchiveEntryInfo> {
        return readIsoDirectoryEntries(file).map { e ->
            ArchiveEntryInfo(
                name = e.path,
                sizeBytes = if (e.isDirectory) 0L else e.sizeBytes,
                compressedBytes = if (e.isDirectory) 0L else e.sizeBytes,
                isDirectory = e.isDirectory,
                modifiedMillis = e.modifiedMillis,
                compressionMethod = "ISO-9660"
            )
        }
    }

    fun extractIso(
        isoFile: File,
        destDir: File,
        onlyEntries: Set<String>?,
        ctx: CoroutineContext = EmptyCoroutineContext,
        onProgress: ((String, Long, Int) -> Unit)? = null
    ): Int {
        destDir.mkdirs()
        val filter = onlyEntries?.map { it.trimEnd('/') }?.toSet()
        val entries = readIsoDirectoryEntries(isoFile)
        var count = 0
        val buf = ByteArray(ArchiveEngine.BUFFER_SIZE)
        RandomAccessFile(isoFile, "r").use { raf ->
            for (entry in entries) {
                ctx.ensureActive()
                val clean = entry.path.trimEnd('/')
                if (filter != null && filter.none { clean == it || clean.startsWith("$it/") }) continue
                val target = ArchiveEngine.resolveSafeChild(destDir, clean)
                if (entry.isDirectory) {
                    target.mkdirs()
                    count++
                } else {
                    target.parentFile?.mkdirs()
                    onProgress?.invoke(target.name, 0L, 0)
                    raf.seek(entry.extentLba * ISO_SECTOR_SIZE.toLong())
                    var remaining = entry.sizeBytes
                    BufferedOutputStream(FileOutputStream(target), ArchiveEngine.BUFFER_SIZE).use { out ->
                        while (remaining > 0L) {
                            ctx.ensureActive()
                            val toRead = min(buf.size.toLong(), remaining).toInt()
                            val read = raf.read(buf, 0, toRead)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            remaining -= read.toLong()
                            onProgress?.invoke(target.name, read.toLong(), 0)
                        }
                    }
                    count++
                    onProgress?.invoke(target.name, 0L, 1)
                }
            }
        }
        return count
    }

    /**
     * Writes a clean standard ISO-9660 + Joliet UTF-16BE disc image containing [sources].
     */
    fun createIso9660(
        sources: List<File>,
        outputFile: File,
        volumeLabel: String = "PANEVAULT",
        ctx: CoroutineContext = EmptyCoroutineContext,
        onProgress: ((String, Long, Int) -> Unit)? = null
    ): File {
        require(sources.isNotEmpty()) { "No files selected for ISO image." }
        data class NodeSpec(
            val name: String,
            val file: File,
            val isDir: Boolean,
            val children: MutableList<NodeSpec> = mutableListOf(),
            var dataLba: Long = 0L,
            var dataSize: Long = 0L,
            var isoDirLba: Long = 0L,
            var isoDirSize: Long = 0L,
            var jolietDirLba: Long = 0L,
            var jolietDirSize: Long = 0L
        )

        fun buildTree(name: String, f: File): NodeSpec {
            ctx.ensureActive()
            val node = NodeSpec(name = name, file = f, isDir = f.isDirectory, dataSize = if (f.isFile) f.length() else 0L)
            if (f.isDirectory) {
                f.listFiles()?.sortedBy { it.name.lowercase(Locale.ROOT) }?.forEach { child ->
                    node.children.add(buildTree(child.name, child))
                }
            }
            return node
        }

        val rootSpec = NodeSpec(name = "", file = outputFile, isDir = true)
        sources.sortedBy { it.name.lowercase(Locale.ROOT) }.forEach { src ->
            rootSpec.children.add(buildTree(src.name, src))
        }

        val allDirs = mutableListOf<NodeSpec>()
        val allFiles = mutableListOf<NodeSpec>()
        fun collect(node: NodeSpec) {
            if (node.isDir) {
                allDirs.add(node)
                node.children.forEach { collect(it) }
            } else {
                allFiles.add(node)
            }
        }
        collect(rootSpec)

        fun isoAsciiName(n: NodeSpec): ByteArray {
            if (n.isDir) {
                val clean = n.name.uppercase(Locale.US).replace(Regex("[^A-Z0-9_]"), "_").take(30).ifBlank { "DIR" }
                return clean.toByteArray(StandardCharsets.US_ASCII)
            }
            val dot = n.name.lastIndexOf('.')
            val base = (if (dot > 0) n.name.substring(0, dot) else n.name)
                .uppercase(Locale.US).replace(Regex("[^A-Z0-9_]"), "_").take(24).ifBlank { "FILE" }
            val ext = if (dot > 0) {
                n.name.substring(dot + 1).uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "").take(4)
            } else ""
            val full = if (ext.isNotEmpty()) "$base.$ext;1" else "$base;1"
            return full.toByteArray(StandardCharsets.US_ASCII)
        }

        fun jolietNameBytes(n: NodeSpec): ByteArray {
            val clean = if (n.isDir) n.name.take(64) else n.name.take(62)
            return clean.toByteArray(StandardCharsets.UTF_16BE)
        }

        fun dirRecordSize(identLen: Int): Int {
            val raw = 33 + identLen
            return if (raw % 2 == 1) raw + 1 else raw
        }

        fun computeDirectoryBytes(dir: NodeSpec, joliet: Boolean): Int {
            var pos = 0
            fun advanceForRecord(recLen: Int) {
                val sectorRem = ISO_SECTOR_SIZE - (pos % ISO_SECTOR_SIZE)
                if (recLen > sectorRem) pos += sectorRem
                pos += recLen
            }
            advanceForRecord(dirRecordSize(1)) // "."
            advanceForRecord(dirRecordSize(1)) // ".."
            for (child in dir.children) {
                val idLen = if (joliet) jolietNameBytes(child).size else isoAsciiName(child).size
                advanceForRecord(dirRecordSize(idLen))
            }
            val sectors = ((pos + ISO_SECTOR_SIZE - 1) / ISO_SECTOR_SIZE).coerceAtLeast(1)
            return sectors * ISO_SECTOR_SIZE
        }

        // Layout:
        // Sectors 0..15: blank
        // Sector 16: Primary Volume Descriptor (PVD)
        // Sector 17: Supplementary Volume Descriptor (Joliet)
        // Sector 18: Volume Descriptor Terminator
        var nextLba = 19L
        for (d in allDirs) {
            d.isoDirSize = computeDirectoryBytes(d, joliet = false).toLong()
            d.isoDirLba = nextLba
            nextLba += (d.isoDirSize / ISO_SECTOR_SIZE)
        }
        for (d in allDirs) {
            d.jolietDirSize = computeDirectoryBytes(d, joliet = true).toLong()
            d.jolietDirLba = nextLba
            nextLba += (d.jolietDirSize / ISO_SECTOR_SIZE)
        }
        for (f in allFiles) {
            f.dataLba = nextLba
            val sectors = ((f.dataSize + ISO_SECTOR_SIZE - 1L) / ISO_SECTOR_SIZE).coerceAtLeast(0L)
            nextLba += sectors
        }
        val totalVolumeSectors = nextLba

        fun writeDirRecord(
            buf: ByteBuffer,
            lba: Long,
            size: Long,
            isDir: Boolean,
            ident: ByteArray,
            modifiedMillis: Long
        ) {
            val recLen = dirRecordSize(ident.size)
            val startPos = buf.position()
            buf.put(recLen.toByte())
            buf.put(0.toByte()) // ext attr length
            putBothEndian32(buf, lba.toInt())
            putBothEndian32(buf, size.toInt())
            putIsoRecordingDate(buf, modifiedMillis)
            buf.put((if (isDir) 0x02 else 0x00).toByte())
            buf.put(0.toByte()) // file unit size
            buf.put(0.toByte()) // interleave gap
            putBothEndian16(buf, 1) // volume seq num
            buf.put(ident.size.toByte())
            buf.put(ident)
            while (buf.position() - startPos < recLen) buf.put(0.toByte())
        }

        fun serializeDirectory(dir: NodeSpec, parentMap: Map<NodeSpec, NodeSpec>, joliet: Boolean): ByteArray {
            val bytesNeeded = (if (joliet) dir.jolietDirSize else dir.isoDirSize).toInt()
            val out = ByteArray(bytesNeeded)
            val bb = ByteBuffer.wrap(out)
            val parent = parentMap[dir] ?: dir

            fun ensureSectorSpace(recLen: Int) {
                val rem = ISO_SECTOR_SIZE - (bb.position() % ISO_SECTOR_SIZE)
                if (recLen > rem) bb.position(bb.position() + rem)
            }

            val selfLba = if (joliet) dir.jolietDirLba else dir.isoDirLba
            val selfSize = if (joliet) dir.jolietDirSize else dir.isoDirSize
            val parentLba = if (joliet) parent.jolietDirLba else parent.isoDirLba
            val parentSize = if (joliet) parent.jolietDirSize else parent.isoDirSize

            ensureSectorSpace(dirRecordSize(1))
            writeDirRecord(bb, selfLba, selfSize, true, byteArrayOf(0x00), System.currentTimeMillis())
            ensureSectorSpace(dirRecordSize(1))
            writeDirRecord(bb, parentLba, parentSize, true, byteArrayOf(0x01), System.currentTimeMillis())

            for (child in dir.children) {
                val ident = if (joliet) jolietNameBytes(child) else isoAsciiName(child)
                ensureSectorSpace(dirRecordSize(ident.size))
                val cLba = if (child.isDir) {
                    if (joliet) child.jolietDirLba else child.isoDirLba
                } else child.dataLba
                val cSize = if (child.isDir) {
                    if (joliet) child.jolietDirSize else child.isoDirSize
                } else child.dataSize
                writeDirRecord(bb, cLba, cSize, child.isDir, ident, child.file.lastModified())
            }
            return out
        }

        val parentMap = HashMap<NodeSpec, NodeSpec>()
        for (d in allDirs) {
            for (c in d.children) {
                if (c.isDir) parentMap[c] = d
            }
        }

        outputFile.parentFile?.mkdirs()
        if (outputFile.exists()) outputFile.delete()
        val ioBuf = ByteArray(ArchiveEngine.BUFFER_SIZE)
        val zeroSector = ByteArray(ISO_SECTOR_SIZE)

        BufferedOutputStream(FileOutputStream(outputFile), ArchiveEngine.BUFFER_SIZE).use { out ->
            // Sectors 0..15
            repeat(16) { out.write(zeroSector) }

            // Sector 16: PVD
            out.write(
                buildVolumeDescriptor(
                    typeCode = 1,
                    volumeLabel = volumeLabel,
                    totalSectors = totalVolumeSectors,
                    rootLba = rootSpec.isoDirLba,
                    rootSize = rootSpec.isoDirSize,
                    joliet = false
                )
            )
            // Sector 17: Joliet SVD
            out.write(
                buildVolumeDescriptor(
                    typeCode = 2,
                    volumeLabel = volumeLabel,
                    totalSectors = totalVolumeSectors,
                    rootLba = rootSpec.jolietDirLba,
                    rootSize = rootSpec.jolietDirSize,
                    joliet = true
                )
            )
            // Sector 18: Set Terminator
            val term = ByteArray(ISO_SECTOR_SIZE)
            term[0] = 0xFF.toByte()
            "CD001".toByteArray(StandardCharsets.US_ASCII).copyInto(term, 1)
            term[6] = 1
            out.write(term)

            // ISO-9660 Directories
            for (d in allDirs) {
                ctx.ensureActive()
                out.write(serializeDirectory(d, parentMap, joliet = false))
            }
            // Joliet Directories
            for (d in allDirs) {
                ctx.ensureActive()
                out.write(serializeDirectory(d, parentMap, joliet = true))
            }
            // File Extents
            for (f in allFiles) {
                ctx.ensureActive()
                onProgress?.invoke(f.file.name, 0L, 0)
                var written = 0L
                FileInputStream(f.file).use { inp ->
                    while (true) {
                        ctx.ensureActive()
                        val n = inp.read(ioBuf)
                        if (n <= 0) break
                        out.write(ioBuf, 0, n)
                        written += n.toLong()
                        onProgress?.invoke(f.file.name, n.toLong(), 0)
                    }
                }
                val rem = (written % ISO_SECTOR_SIZE).toInt()
                if (rem != 0) {
                    out.write(zeroSector, 0, ISO_SECTOR_SIZE - rem)
                }
                onProgress?.invoke(f.file.name, 0L, 1)
            }
        }
        return outputFile
    }

    private fun buildVolumeDescriptor(
        typeCode: Int,
        volumeLabel: String,
        totalSectors: Long,
        rootLba: Long,
        rootSize: Long,
        joliet: Boolean
    ): ByteArray {
        val sec = ByteArray(ISO_SECTOR_SIZE)
        val bb = ByteBuffer.wrap(sec)
        bb.put(typeCode.toByte())
        bb.put("CD001".toByteArray(StandardCharsets.US_ASCII))
        bb.put(1.toByte()) // Version
        bb.put(0.toByte())

        val sysId = ByteArray(32) { ' '.code.toByte() }
        "ANDROID PANEVAULT".toByteArray(StandardCharsets.US_ASCII).copyInto(sysId)
        bb.put(sysId)

        val volId = ByteArray(32) { if (joliet) 0 else ' '.code.toByte() }
        if (joliet) {
            val utf16 = volumeLabel.take(16).toByteArray(StandardCharsets.UTF_16BE)
            utf16.copyInto(volId, 0, 0, min(utf16.size, 32))
        } else {
            val asc = volumeLabel.uppercase(Locale.US).replace(Regex("[^A-Z0-9_]"), "_").take(32)
                .toByteArray(StandardCharsets.US_ASCII)
            asc.copyInto(volId)
        }
        bb.put(volId)

        bb.position(80)
        putBothEndian32(bb, totalSectors.toInt())

        if (joliet) {
            bb.position(88)
            bb.put(byteArrayOf(0x25, 0x2F, 0x45)) // Joliet UCS-2 Level 3 "%/E"
        }

        bb.position(120)
        putBothEndian16(bb, 1) // Volume set size
        putBothEndian16(bb, 1) // Volume sequence number
        putBothEndian16(bb, ISO_SECTOR_SIZE) // Logical block size

        // Root directory record starts at offset 156 (34 bytes)
        bb.position(156)
        bb.put(34.toByte())
        bb.put(0.toByte())
        putBothEndian32(bb, rootLba.toInt())
        putBothEndian32(bb, rootSize.toInt())
        putIsoRecordingDate(bb, System.currentTimeMillis())
        bb.put(0x02.toByte())
        bb.put(0.toByte())
        bb.put(0.toByte())
        putBothEndian16(bb, 1)
        bb.put(1.toByte())
        bb.put(0x00.toByte())

        // File structure version at offset 881
        sec[881] = 1
        return sec
    }

    private fun readIsoDirectoryEntries(file: File): List<IsoDirEntry> {
        val result = mutableListOf<IsoDirEntry>()
        RandomAccessFile(file, "r").use { raf ->
            var pvdRootLba = -1L
            var pvdRootSize = -1L
            var jolietRootLba = -1L
            var jolietRootSize = -1L

            val sector = ByteArray(ISO_SECTOR_SIZE)
            for (idx in 0 until MAX_ISO_SECTORS_SCAN) {
                val offset = (16L + idx) * ISO_SECTOR_SIZE.toLong()
                if (offset + ISO_SECTOR_SIZE > raf.length()) break
                raf.seek(offset)
                raf.readFully(sector)
                val sig = String(sector, 1, 5, StandardCharsets.US_ASCII)
                if (sig != "CD001") break
                val type = sector[0].toInt() and 0xFF
                if (type == 255) break
                val rootLba = le32(sector, 156 + 2)
                val rootSize = le32(sector, 156 + 10)
                if (type == 1) {
                    pvdRootLba = rootLba
                    pvdRootSize = rootSize
                } else if (type == 2) {
                    // Check Joliet escape sequence "%/@", "%/C", or "%/E" in bytes 88..119
                    val esc0 = sector[88].toInt() and 0xFF
                    val esc1 = sector[89].toInt() and 0xFF
                    val esc2 = sector[90].toInt() and 0xFF
                    if (esc0 == 0x25 && esc1 == 0x2F && (esc2 == 0x40 || esc2 == 0x43 || esc2 == 0x45)) {
                        jolietRootLba = rootLba
                        jolietRootSize = rootSize
                    }
                }
            }

            val useJoliet = jolietRootLba > 0L && jolietRootSize > 0L
            val rootLba = if (useJoliet) jolietRootLba else pvdRootLba
            val rootSize = if (useJoliet) jolietRootSize else pvdRootSize
            if (rootLba <= 0L || rootSize <= 0L) return emptyList()

            val visitedDirs = HashSet<Long>()
            val queue = ArrayDeque<Triple<String, Long, Long>>()
            queue.add(Triple("", rootLba, rootSize))

            while (queue.isNotEmpty() && result.size < MAX_IMG_ENTRIES) {
                val (prefix, lba, size) = queue.removeFirst()
                if (!visitedDirs.add(lba)) continue
                val dirBytes = ByteArray(size.coerceAtMost(8L * 1024L * 1024L).toInt())
                if (lba * ISO_SECTOR_SIZE + dirBytes.size > raf.length()) continue
                raf.seek(lba * ISO_SECTOR_SIZE)
                raf.readFully(dirBytes)

                var pos = 0
                while (pos < dirBytes.size) {
                    val recLen = dirBytes[pos].toInt() and 0xFF
                    if (recLen == 0) {
                        val nextSector = ((pos / ISO_SECTOR_SIZE) + 1) * ISO_SECTOR_SIZE
                        if (nextSector >= dirBytes.size) break
                        pos = nextSector
                        continue
                    }
                    if (pos + recLen > dirBytes.size || recLen < 34) break
                    val entryLba = le32(dirBytes, pos + 2)
                    val entrySize = le32(dirBytes, pos + 10)
                    val modified = parseIsoRecordingDate(dirBytes, pos + 18)
                    val flags = dirBytes[pos + 25].toInt() and 0xFF
                    val isDir = (flags and 0x02) != 0
                    val identLen = dirBytes[pos + 32].toInt() and 0xFF
                    if (pos + 33 + identLen <= pos + recLen && identLen > 0) {
                        val isDotOrDotDot = identLen == 1 && (dirBytes[pos + 33].toInt() == 0 || dirBytes[pos + 33].toInt() == 1)
                        if (!isDotOrDotDot) {
                            val rawName = if (useJoliet) {
                                String(dirBytes, pos + 33, identLen, StandardCharsets.UTF_16BE)
                            } else {
                                String(dirBytes, pos + 33, identLen, StandardCharsets.US_ASCII)
                            }
                            val cleanName = rawName.substringBefore(';').trim().trimEnd('/')
                            if (cleanName.isNotEmpty()) {
                                val fullPath = if (prefix.isEmpty()) cleanName else "$prefix/$cleanName"
                                result.add(IsoDirEntry(fullPath, isDir, entryLba, entrySize, modified))
                                if (isDir && entryLba > 0L && entrySize > 0L) {
                                    queue.add(Triple(fullPath, entryLba, entrySize))
                                }
                            }
                        }
                    }
                    pos += recLen
                }
            }
        }
        return result
    }

    // -------------------------------------------------------------------------
    // .IMG Disk Image Inspection & Extraction (ISO fallback or MBR/FAT12/16/32)
    // -------------------------------------------------------------------------

    fun inspectImg(file: File): Pair<String, List<ArchiveEntryInfo>> {
        if (looksLikeIso(file)) {
            return "IMG (ISO-9660)" to inspectIso(file)
        }
        RandomAccessFile(file, "r").use { raf ->
            val vol = detectFatVolume(raf)
                ?: return "RAW IMG" to emptyList()
            val entries = readFatEntries(raf, vol).map { e ->
                ArchiveEntryInfo(
                    name = e.path,
                    sizeBytes = if (e.isDirectory) 0L else e.sizeBytes,
                    compressedBytes = if (e.isDirectory) 0L else e.sizeBytes,
                    isDirectory = e.isDirectory,
                    modifiedMillis = e.modifiedMillis,
                    compressionMethod = vol.fatType.name
                )
            }
            return "IMG (${vol.fatType.name})" to entries
        }
    }

    fun extractImg(
        imgFile: File,
        destDir: File,
        onlyEntries: Set<String>?,
        ctx: CoroutineContext = EmptyCoroutineContext,
        onProgress: ((String, Long, Int) -> Unit)? = null
    ): Int {
        if (looksLikeIso(imgFile)) {
            return extractIso(imgFile, destDir, onlyEntries, ctx, onProgress)
        }
        destDir.mkdirs()
        val filter = onlyEntries?.map { it.trimEnd('/') }?.toSet()
        var count = 0
        RandomAccessFile(imgFile, "r").use { raf ->
            val vol = detectFatVolume(raf)
                ?: throw IllegalStateException("Unsupported .img filesystem (supports FAT12/FAT16/FAT32 & ISO-9660).")
            val entries = readFatEntries(raf, vol)
            val clusBuf = ByteArray(vol.bytesPerCluster.toInt().coerceAtLeast(512))
            for (entry in entries) {
                ctx.ensureActive()
                val clean = entry.path.trimEnd('/')
                if (filter != null && filter.none { clean == it || clean.startsWith("$it/") }) continue
                val target = ArchiveEngine.resolveSafeChild(destDir, clean)
                if (entry.isDirectory) {
                    target.mkdirs()
                    count++
                } else {
                    target.parentFile?.mkdirs()
                    onProgress?.invoke(target.name, 0L, 0)
                    BufferedOutputStream(FileOutputStream(target), ArchiveEngine.BUFFER_SIZE).use { out ->
                        var remaining = entry.sizeBytes
                        var cluster = entry.firstCluster
                        val visited = HashSet<Long>()
                        while (remaining > 0L && cluster >= 2L && cluster < vol.totalClusters + 2L && visited.add(cluster)) {
                            ctx.ensureActive()
                            val off = vol.clusterOffsetBytes(cluster)
                            if (off < 0 || off >= raf.length()) break
                            raf.seek(off)
                            val chunk = min(clusBuf.size.toLong(), remaining).toInt()
                            val read = raf.read(clusBuf, 0, chunk)
                            if (read <= 0) break
                            out.write(clusBuf, 0, read)
                            remaining -= read.toLong()
                            onProgress?.invoke(target.name, read.toLong(), 0)
                            cluster = nextFatCluster(raf, vol, cluster) ?: break
                        }
                    }
                    count++
                    onProgress?.invoke(target.name, 0L, 1)
                }
            }
        }
        return count
    }

    private fun detectFatVolume(raf: RandomAccessFile): FatVolume? {
        if (raf.length() < 512L) return null
        val sector0 = ByteArray(512)
        raf.seek(0L)
        raf.readFully(sector0)

        parseFatBootSector(sector0, 0L)?.let { return it }

        // Check MBR partition table entries at 446..509
        if ((sector0[510].toInt() and 0xFF) == 0x55 && (sector0[511].toInt() and 0xFF) == 0xAA) {
            for (p in 0 until 4) {
                val base = 446 + p * 16
                val partType = sector0[base + 4].toInt() and 0xFF
                val startLba = le32(sector0, base + 8)
                val partSecCount = le32(sector0, base + 12)
                if (partType != 0 && startLba > 0L && partSecCount > 0L) {
                    val partOffset = startLba * 512L
                    if (partOffset + 512L <= raf.length()) {
                        val bpb = ByteArray(512)
                        raf.seek(partOffset)
                        raf.readFully(bpb)
                        parseFatBootSector(bpb, partOffset)?.let { return it }
                    }
                }
            }
        }
        return null
    }

    private fun parseFatBootSector(bpb: ByteArray, offset: Long): FatVolume? {
        if ((bpb[510].toInt() and 0xFF) != 0x55 || (bpb[511].toInt() and 0xFF) != 0xAA) return null
        val bytesPerSec = le16(bpb, 11)
        val secPerClus = bpb[13].toInt() and 0xFF
        val rsvdSecCnt = le16(bpb, 14)
        val numFats = bpb[16].toInt() and 0xFF
        val rootEntCnt = le16(bpb, 17)
        val totSec16 = le16(bpb, 19)
        val fatSz16 = le16(bpb, 22)
        val totSec32 = le32(bpb, 32)
        if (bytesPerSec !in listOf(512, 1024, 2048, 4096) || secPerClus == 0 || (secPerClus and (secPerClus - 1)) != 0) {
            return null
        }
        if (rsvdSecCnt <= 0 || numFats <= 0) return null

        val fatSz32 = le32(bpb, 36)
        val fatSize = if (fatSz16 != 0) fatSz16.toLong() else fatSz32
        val totalSec = if (totSec16 != 0) totSec16.toLong() else totSec32
        if (fatSize <= 0L || totalSec <= 0L) return null

        val rootDirSectors = ((rootEntCnt * 32L) + (bytesPerSec - 1L)) / bytesPerSec
        val firstDataSector = rsvdSecCnt.toLong() + (numFats.toLong() * fatSize) + rootDirSectors
        val dataSec = totalSec - firstDataSector
        if (dataSec <= 0L) return null
        val countOfClusters = dataSec / secPerClus.toLong()
        val fatType = when {
            countOfClusters < 4085L -> FatType.FAT12
            countOfClusters < 65525L -> FatType.FAT16
            else -> FatType.FAT32
        }
        val rootClus = if (fatType == FatType.FAT32) le32(bpb, 44).coerceAtLeast(2L) else 0L
        return FatVolume(
            partitionOffsetBytes = offset,
            fatType = fatType,
            bytesPerSector = bytesPerSec,
            sectorsPerCluster = secPerClus,
            reservedSectors = rsvdSecCnt,
            numFats = numFats,
            rootEntryCount = rootEntCnt,
            fatSizeSectors = fatSize,
            rootDirSectors = rootDirSectors,
            firstDataSector = firstDataSector,
            rootCluster = rootClus,
            totalClusters = countOfClusters
        )
    }

    private fun readFatEntries(raf: RandomAccessFile, vol: FatVolume): List<ImgEntry> {
        val result = mutableListOf<ImgEntry>()
        val queue = ArrayDeque<Pair<String, Long?>>() // prefix, cluster (null = fixed root dir for FAT12/16)
        if (vol.fatType == FatType.FAT32) {
            queue.add("" to vol.rootCluster)
        } else {
            queue.add("" to null)
        }
        val visitedClusters = HashSet<Long>()
        while (queue.isNotEmpty() && result.size < MAX_IMG_ENTRIES) {
            val (prefix, startCluster) = queue.removeFirst()
            val dirBytes = if (startCluster == null) {
                val len = (vol.rootDirSectors * vol.bytesPerSector.toLong()).toInt().coerceAtMost(1024 * 1024)
                val b = ByteArray(len)
                raf.seek(vol.rootDirStartBytes)
                raf.readFully(b)
                b
            } else {
                readClusterChainBytes(raf, vol, startCluster, maxBytes = 2 * 1024 * 1024)
            }

            val lfnParts = HashMap<Int, String>()
            var pos = 0
            while (pos + 32 <= dirBytes.size && result.size < MAX_IMG_ENTRIES) {
                val first = dirBytes[pos].toInt() and 0xFF
                if (first == 0x00) break
                if (first == 0xE5) {
                    lfnParts.clear()
                    pos += 32
                    continue
                }
                val attr = dirBytes[pos + 11].toInt() and 0xFF
                if (attr == 0x0F) {
                    val seq = first and 0x1F
                    lfnParts[seq] = decodeVfatLfnChunk(dirBytes, pos)
                    pos += 32
                    continue
                }
                if ((attr and 0x08) != 0) {
                    lfnParts.clear()
                    pos += 32
                    continue
                }
                val longName = if (lfnParts.isNotEmpty()) {
                    lfnParts.entries.sortedBy { it.key }.joinToString("") { it.value }.trim()
                } else ""
                lfnParts.clear()

                val name = longName.ifBlank { decodeShort83Name(dirBytes, pos) }
                if (name == "." || name == ".." || name.isBlank()) {
                    pos += 32
                    continue
                }

                val isDir = (attr and 0x10) != 0
                val hiClus = if (vol.fatType == FatType.FAT32) le16(dirBytes, pos + 20).toLong() else 0L
                val loClus = le16(dirBytes, pos + 26).toLong()
                val cluster = (hiClus shl 16) or loClus
                val size = le32(dirBytes, pos + 28)
                val modMillis = parseDosDateTime(le16(dirBytes, pos + 24), le16(dirBytes, pos + 22))
                val fullPath = if (prefix.isEmpty()) name else "$prefix/$name"
                result.add(ImgEntry(fullPath, isDir, cluster, size, modMillis))
                if (isDir && cluster >= 2L && visitedClusters.add(cluster)) {
                    queue.add(fullPath to cluster)
                }
                pos += 32
            }
        }
        return result
    }

    private fun readClusterChainBytes(
        raf: RandomAccessFile,
        vol: FatVolume,
        startCluster: Long,
        maxBytes: Int
    ): ByteArray {
        val out = ArrayList<ByteArray>()
        var total = 0
        var cluster: Long? = startCluster
        val visited = HashSet<Long>()
        val clusBytes = vol.bytesPerCluster.toInt().coerceAtLeast(512)
        while (cluster != null && cluster >= 2L && cluster < vol.totalClusters + 2L &&
            visited.add(cluster) && total < maxBytes
        ) {
            val off = vol.clusterOffsetBytes(cluster)
            if (off < 0 || off + clusBytes > raf.length()) break
            val buf = ByteArray(clusBytes)
            raf.seek(off)
            raf.readFully(buf)
            out.add(buf)
            total += clusBytes
            cluster = nextFatCluster(raf, vol, cluster)
        }
        val combined = ByteArray(total)
        var cursor = 0
        for (chunk in out) {
            chunk.copyInto(combined, cursor)
            cursor += chunk.size
        }
        return combined
    }

    private fun nextFatCluster(raf: RandomAccessFile, vol: FatVolume, cluster: Long): Long? {
        return when (vol.fatType) {
            FatType.FAT12 -> {
                val fatOffset = vol.fatStartBytes + cluster + (cluster / 2L)
                if (fatOffset + 2 > raf.length()) return null
                raf.seek(fatOffset)
                val b0 = raf.read()
                val b1 = raf.read()
                val raw = ((b1 shl 8) or b0)
                val entry = if ((cluster and 1L) != 0L) raw ushr 4 else raw and 0x0FFF
                if (entry >= 0xFF8 || entry < 2) null else entry.toLong()
            }
            FatType.FAT16 -> {
                val fatOffset = vol.fatStartBytes + cluster * 2L
                if (fatOffset + 2 > raf.length()) return null
                raf.seek(fatOffset)
                val b0 = raf.read()
                val b1 = raf.read()
                val entry = ((b1 shl 8) or b0)
                if (entry >= 0xFFF8 || entry < 2) null else entry.toLong()
            }
            FatType.FAT32 -> {
                val fatOffset = vol.fatStartBytes + cluster * 4L
                if (fatOffset + 4 > raf.length()) return null
                raf.seek(fatOffset)
                val b = ByteArray(4)
                raf.readFully(b)
                val entry = le32(b, 0) and 0x0FFFFFFFL
                if (entry >= 0x0FFFFFF8L || entry < 2L) null else entry
            }
        }
    }

    private fun decodeVfatLfnChunk(dirBytes: ByteArray, pos: Int): String {
        val sb = StringBuilder()
        val offsets = intArrayOf(1, 3, 5, 7, 9, 14, 16, 18, 20, 22, 24, 28, 30)
        for (o in offsets) {
            val ch = ((dirBytes[pos + o + 1].toInt() and 0xFF) shl 8) or (dirBytes[pos + o].toInt() and 0xFF)
            if (ch == 0x0000 || ch == 0xFFFF) break
            sb.append(ch.toChar())
        }
        return sb.toString()
    }

    private fun decodeShort83Name(dirBytes: ByteArray, pos: Int): String {
        val base = String(dirBytes, pos, 8, StandardCharsets.US_ASCII).trimEnd()
        val ext = String(dirBytes, pos + 8, 3, StandardCharsets.US_ASCII).trimEnd()
        return if (ext.isNotEmpty()) "$base.$ext" else base
    }

    private fun le16(b: ByteArray, offset: Int): Int =
        (b[offset].toInt() and 0xFF) or ((b[offset + 1].toInt() and 0xFF) shl 8)

    private fun le32(b: ByteArray, offset: Int): Long =
        (b[offset].toLong() and 0xFFL) or
            ((b[offset + 1].toLong() and 0xFFL) shl 8) or
            ((b[offset + 2].toLong() and 0xFFL) shl 16) or
            ((b[offset + 3].toLong() and 0xFFL) shl 24)

    private fun putBothEndian16(buf: ByteBuffer, value: Int) {
        buf.order(ByteOrder.LITTLE_ENDIAN).putShort(value.toShort())
        buf.order(ByteOrder.BIG_ENDIAN).putShort(value.toShort())
    }

    private fun putBothEndian32(buf: ByteBuffer, value: Int) {
        buf.order(ByteOrder.LITTLE_ENDIAN).putInt(value)
        buf.order(ByteOrder.BIG_ENDIAN).putInt(value)
    }

    private fun putIsoRecordingDate(buf: ByteBuffer, millis: Long) {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = if (millis > 0L) millis else System.currentTimeMillis()
        }
        buf.put((cal.get(Calendar.YEAR) - 1900).coerceIn(0, 255).toByte())
        buf.put((cal.get(Calendar.MONTH) + 1).toByte())
        buf.put(cal.get(Calendar.DAY_OF_MONTH).toByte())
        buf.put(cal.get(Calendar.HOUR_OF_DAY).toByte())
        buf.put(cal.get(Calendar.MINUTE).toByte())
        buf.put(cal.get(Calendar.SECOND).toByte())
        buf.put(0.toByte())
    }

    private fun parseIsoRecordingDate(bytes: ByteArray, offset: Int): Long = runCatching {
        val year = 1900 + (bytes[offset].toInt() and 0xFF)
        val month = (bytes[offset + 1].toInt() and 0xFF).coerceIn(1, 12) - 1
        val day = (bytes[offset + 2].toInt() and 0xFF).coerceIn(1, 31)
        val hour = (bytes[offset + 3].toInt() and 0xFF).coerceIn(0, 23)
        val min = (bytes[offset + 4].toInt() and 0xFF).coerceIn(0, 59)
        val sec = (bytes[offset + 5].toInt() and 0xFF).coerceIn(0, 59)
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(year, month, day, hour, min, sec)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }.getOrDefault(0L)

    private fun parseDosDateTime(date: Int, time: Int): Long = runCatching {
        if (date == 0) return 0L
        val day = (date and 0x1F).coerceIn(1, 31)
        val month = ((date ushr 5) and 0x0F).coerceIn(1, 12) - 1
        val year = 1980 + ((date ushr 9) and 0x7F)
        val sec = ((time and 0x1F) * 2).coerceIn(0, 59)
        val min = ((time ushr 5) and 0x3F).coerceIn(0, 59)
        val hour = ((time ushr 11) and 0x1F).coerceIn(0, 23)
        Calendar.getInstance().apply {
            set(year, month, day, hour, min, sec)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }.getOrDefault(0L)
}
