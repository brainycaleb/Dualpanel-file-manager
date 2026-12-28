package com.example.spflash.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import org.w3c.dom.Element
import java.io.File
import java.io.InputStream
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Parses MediaTek scatter files (both classic YAML-like `*_Android_scatter.txt` and modern XML scatter),
 * MediaTek Download Agents (`MTK_AllInOne_DA*.bin`, `DA_*.bin`), and security `.auth` / `.cert` binaries.
 */
object ScatterParser {

    fun resolveDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val v = c.getString(idx)
                        if (!v.isNullOrBlank()) return v
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "firmware.bin"
    }

    fun resolveUriSize(context: Context, uri: Uri): Long {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !c.isNull(idx)) return c.getLong(idx)
                }
            }
        }
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length.coerceAtLeast(0L) } ?: 0L
        }.getOrDefault(0L)
    }

    fun parseHexLong(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val clean = raw.trim()
            .removePrefix("0x")
            .removePrefix("0X")
            .replace("_", "")
            .trim()
        if (clean.isEmpty()) return 0L
        return clean.toULongOrNull(16)?.toLong() ?: raw.trim().toLongOrNull() ?: 0L
    }

    fun parseStorageType(raw: String?): MtkStorageType {
        val u = raw.orEmpty().trim().uppercase(Locale.ROOT)
        return when {
            u.contains("UFS") -> MtkStorageType.UFS
            u.contains("EMMC") -> MtkStorageType.EMMC
            u.contains("NAND") -> MtkStorageType.NAND
            u.contains("NOR") -> MtkStorageType.NOR
            else -> MtkStorageType.UNKNOWN
        }
    }

    fun parseDownloadAgent(
        context: Context,
        localFile: File? = null,
        uri: Uri? = null,
        allowUnsignedDa: Boolean = false
    ): Result<DaAgentInfo> = runCatching {
        val name = localFile?.name ?: uri?.let { resolveDisplayName(context, it) }
            ?: error("No Download Agent file selected")
        val size = localFile?.length() ?: uri?.let { resolveUriSize(context, it) } ?: 0L
        require(size > 32L) { "The selected Download Agent '$name' is empty or too small to be a valid binary ($size bytes)." }

        val header = ByteArray(128)
        val readCount = openStream(context, localFile, uri).use { it.read(header) }
        val asciiHeader = String(header, 0, readCount.coerceAtLeast(0), Charsets.US_ASCII)

        val hasStandardDaMagic = asciiHeader.contains("MTK_DOWNLOAD_AGENT", ignoreCase = true) ||
            asciiHeader.contains("MTK_BLOADER_INFO", ignoreCase = true) ||
            asciiHeader.contains("DA_INFO", ignoreCase = true) ||
            asciiHeader.startsWith("<?xml", ignoreCase = true)

        if (!hasStandardDaMagic && !allowUnsignedDa) {
            error("UNSIGNED_DA_BLOCKED:$name")
        }

        val formatLabel = when {
            asciiHeader.startsWith("<?xml", ignoreCase = true) -> "XML DA (V6+)"
            asciiHeader.contains("MTK_DOWNLOAD_AGENT", ignoreCase = true) -> {
                if (size > 2_000_000L) "AllInOne DA (V5/V6)" else "Signed MTK DA"
            }
            hasStandardDaMagic -> "MTK DA Binary"
            else -> "Unsigned / Patched DA"
        }

        // Heuristic section count in classic MTK_DOWNLOAD_AGENT headers
        var sectionCount = 0
        if (readCount >= 0x40 && asciiHeader.contains("MTK_DOWNLOAD_AGENT")) {
            sectionCount = ((header[0x24].toInt() and 0xFF) or
                ((header[0x25].toInt() and 0xFF) shl 8)).coerceIn(0, 512)
        }

        DaAgentInfo(
            fileName = name,
            localPath = localFile?.absolutePath,
            uri = uri,
            sizeBytes = size,
            formatLabel = formatLabel,
            isValidHeader = hasStandardDaMagic,
            loadAddressHex = "0x00200000",
            sectionCount = sectionCount
        )
    }

    fun parseScatterFile(
        context: Context,
        localFile: File? = null,
        uri: Uri? = null
    ): Result<ScatterDocument> = runCatching {
        val fileName = localFile?.name ?: uri?.let { resolveDisplayName(context, it) }
            ?: error("No scatter file selected")
        val text = openStream(context, localFile, uri).bufferedReader(Charsets.UTF_8).use { it.readText() }
        require(text.isNotBlank()) { "Scatter file '$fileName' is empty" }

        val dirPath = localFile?.parentFile?.absolutePath
        val trimmed = text.trimStart()
        val parsed = if (trimmed.startsWith("<")) {
            parseXmlScatterText(
                xmlText = text,
                fileName = fileName,
                localPath = localFile?.absolutePath,
                uri = uri,
                sourceDirPath = dirPath
            )
        } else {
            parseTextScatter(
                text = text,
                fileName = fileName,
                localPath = localFile?.absolutePath,
                uri = uri,
                sourceDirPath = dirPath
            )
        }
        require(parsed.partitions.isNotEmpty()) {
            "No partitions found in '$fileName'. Ensure this is a valid MediaTek scatter file."
        }
        if (dirPath != null) {
            resolveSiblingImages(parsed, File(dirPath))
        } else {
            parsed
        }
    }

    fun parseTextScatter(
        text: String,
        fileName: String,
        localPath: String? = null,
        uri: Uri? = null,
        sourceDirPath: String? = null
    ): ScatterDocument {
        var configVersion = "V1.1.2"
        var platform = "UNKNOWN"
        var project = ""
        var headerStorage = MtkStorageType.UNKNOWN

        val partitions = mutableListOf<ScatterPartition>()

        var currentIndex: Int? = null
        val fields = mutableMapOf<String, String>()

        fun flushCurrent() {
            val idx = currentIndex ?: return
            val name = fields["partition_name"].orEmpty().ifBlank { "PART_$idx" }
            val fName = fields["file_name"].orEmpty().ifBlank { "NONE" }
            val isDl = fields["is_download"].equals("true", ignoreCase = true) ||
                fields["is_download"] == "1"
            val linearAddr = parseHexLong(fields["linear_start_addr"])
            val physicalAddr = parseHexLong(fields["physical_start_addr"])
            val partSize = parseHexLong(fields["partition_size"])
            val region = fields["region"].orEmpty().ifBlank {
                if (headerStorage == MtkStorageType.UFS) "UFS_LU2" else "EMMC_USER"
            }
            val pStorage = parseStorageType(fields["storage"]).let {
                if (it != MtkStorageType.UNKNOWN) it else headerStorage
            }
            val type = fields["type"].orEmpty().ifBlank { "NORMAL_ROM" }
            val boundaryCheck = !fields["boundary_check"].equals("false", ignoreCase = true)
            val isReserved = fields["is_reserved"].equals("true", ignoreCase = true)
            val opType = fields["operation_type"].orEmpty().ifBlank { "UPDATE" }
            val isUpgradable = !fields["is_upgradable"].equals("false", ignoreCase = true)

            val shouldAutoEnable = isDl && !fName.equals("NONE", ignoreCase = true)
            partitions += ScatterPartition(
                partitionIndex = idx,
                partitionName = name,
                fileName = fName,
                isDownload = isDl,
                type = type,
                linearStartAddr = linearAddr,
                physicalStartAddr = physicalAddr,
                partitionSize = partSize,
                region = region,
                storageType = if (pStorage == MtkStorageType.UNKNOWN) MtkStorageType.EMMC else pStorage,
                boundaryCheck = boundaryCheck,
                isReserved = isReserved,
                operationType = opType,
                isUpgradable = isUpgradable,
                enabled = shouldAutoEnable
            )
            currentIndex = null
            fields.clear()
        }

        text.lineSequence().forEach { rawLine ->
            val line = rawLine.substringBefore('#').trim()
            if (line.isEmpty()) return@forEach

            if (line.startsWith("-")) {
                val afterDash = line.removePrefix("-").trim()
                if (afterDash.startsWith("partition_index", ignoreCase = true)) {
                    flushCurrent()
                    val v = afterDash.substringAfter(':').trim()
                    val parsedIdx = v.removePrefix("SYS").toIntOrNull() ?: partitions.size
                    currentIndex = parsedIdx
                    fields.clear()
                    return@forEach
                }
            }

            if (line.contains(':')) {
                val key = line.substringBefore(':').trim().lowercase(Locale.ROOT)
                val value = line.substringAfter(':').trim()
                if (currentIndex == null) {
                    when (key) {
                        "config_version" -> configVersion = value
                        "platform" -> platform = value
                        "project" -> project = value
                        "storage" -> headerStorage = parseStorageType(value)
                    }
                } else {
                    fields[key] = value
                }
            }
        }
        flushCurrent()

        val resolvedStorage = if (headerStorage != MtkStorageType.UNKNOWN) {
            headerStorage
        } else {
            partitions.firstOrNull { it.storageType != MtkStorageType.UNKNOWN }?.storageType
                ?: MtkStorageType.EMMC
        }

        return ScatterDocument(
            fileName = fileName,
            localPath = localPath,
            uri = uri,
            sourceDirPath = sourceDirPath,
            configVersion = configVersion,
            platform = platform,
            project = project,
            storageType = resolvedStorage,
            partitions = partitions,
            isXmlFormat = false
        )
    }

    fun parseXmlScatterText(
        xmlText: String,
        fileName: String,
        localPath: String? = null,
        uri: Uri? = null,
        sourceDirPath: String? = null
    ): ScatterDocument {
        val factory = DocumentBuilderFactory.newInstance().apply {
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        val doc = factory.newDocumentBuilder().parse(xmlText.byteInputStream(Charsets.UTF_8))
        val root = doc.documentElement

        val platform = root.getElementsByTagName("platform").item(0)?.textContent?.trim()
            ?.takeIf { it.isNotBlank() } ?: "MTK_XML"
        val project = root.getElementsByTagName("project").item(0)?.textContent?.trim().orEmpty()
        val storageAttr = root.getElementsByTagName("storage_type").item(0)?.textContent
            ?: root.getElementsByTagName("storage").item(0)?.textContent
        val docStorage = parseStorageType(storageAttr).let {
            if (it == MtkStorageType.UNKNOWN) MtkStorageType.UFS else it
        }

        val partitions = mutableListOf<ScatterPartition>()
        val nodeList = doc.getElementsByTagName("partition_index")
        val targetNodes = if (nodeList.length > 0) nodeList else doc.getElementsByTagName("rom")

        for (i in 0 until targetNodes.length) {
            val el = targetNodes.item(i) as? Element ?: continue
            fun tag(vararg names: String): String {
                for (n in names) {
                    el.getAttribute(n).takeIf { it.isNotBlank() }?.let { return it.trim() }
                    val children = el.getElementsByTagName(n)
                    if (children.length > 0) {
                        val txt = children.item(0)?.textContent?.trim()
                        if (!txt.isNullOrBlank()) return txt
                    }
                }
                return ""
            }

            val name = tag("partition_name", "name").ifBlank { "PART_$i" }
            val romFile = tag("rom_file", "file_name", "path").substringAfterLast('/').ifBlank { "NONE" }
            val isDlStr = tag("is_download", "download")
            val isDl = isDlStr.equals("true", ignoreCase = true) || isDlStr == "1" ||
                (!romFile.equals("NONE", ignoreCase = true) && romFile.isNotBlank())
            val startAddr = parseHexLong(tag("linear_start_addr", "start_addr", "begin_addr"))
            val physAddr = parseHexLong(tag("physical_start_addr", "start_addr")).let {
                if (it == 0L) startAddr else it
            }
            val size = parseHexLong(tag("partition_size", "size"))
            val region = tag("region", "lun").ifBlank {
                if (docStorage == MtkStorageType.UFS) "UFS_LU2" else "EMMC_USER"
            }

            partitions += ScatterPartition(
                partitionIndex = i,
                partitionName = name,
                fileName = romFile,
                isDownload = isDl,
                type = tag("type").ifBlank { "NORMAL_ROM" },
                linearStartAddr = startAddr,
                physicalStartAddr = physAddr,
                partitionSize = size,
                region = region,
                storageType = docStorage,
                operationType = tag("operation_type").ifBlank { "UPDATE" },
                enabled = isDl && !romFile.equals("NONE", ignoreCase = true)
            )
        }

        return ScatterDocument(
            fileName = fileName,
            localPath = localPath,
            uri = uri,
            sourceDirPath = sourceDirPath,
            configVersion = "XML V2.0",
            platform = platform,
            project = project,
            storageType = docStorage,
            partitions = partitions,
            isXmlFormat = true
        )
    }

    fun resolveSiblingImages(doc: ScatterDocument, dir: File): ScatterDocument {
        if (!dir.exists() || !dir.isDirectory) return doc
        val filesByLower = dir.listFiles()?.filter { it.isFile }?.associateBy {
            it.name.lowercase(Locale.ROOT)
        }.orEmpty()

        val updated = doc.partitions.map { part ->
            if (!part.expectsFile) return@map part
            val targetName = part.fileName.substringAfterLast('/').substringAfterLast('\\')
            val match = filesByLower[targetName.lowercase(Locale.ROOT)]
                ?: findAlternativeImg(filesByLower, targetName)
            if (match != null) {
                part.copy(
                    resolvedLocalPath = match.absolutePath,
                    resolvedSizeBytes = match.length(),
                    enabled = part.isDownload
                )
            } else {
                part.copy(
                    resolvedLocalPath = null,
                    resolvedSizeBytes = 0L,
                    enabled = false
                )
            }
        }
        return doc.copy(partitions = updated)
    }

    private fun findAlternativeImg(filesByLower: Map<String, File>, expectedName: String): File? {
        val base = expectedName.substringBeforeLast('.').lowercase(Locale.ROOT)
        return filesByLower["$base.img"] ?: filesByLower["$base.bin"]
    }

    private fun openStream(context: Context, localFile: File?, uri: Uri?): InputStream {
        return when {
            localFile != null -> localFile.inputStream()
            uri != null -> context.contentResolver.openInputStream(uri)
                ?: error("Unable to open stream for URI: $uri")
            else -> error("No file or URI provided")
        }
    }
}
