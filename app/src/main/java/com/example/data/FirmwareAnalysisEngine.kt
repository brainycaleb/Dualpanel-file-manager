package com.example.data

import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

data class PartitionInfo(
    val name: String,
    val startOffset: Long,
    val sizeBytes: Long,
    val type: String
)

data class FirmwareAnalysisResult(
    val fileName: String,
    val fileSize: Long,
    val signatureMatch: FileSignatureMatch?,
    val md5: String,
    val sha256: String,
    val partitionTableType: String,
    val partitions: List<PartitionInfo>,
    val bootImageMagic: String?,
    val isSparseImage: Boolean
)

object FirmwareAnalysisEngine {

    fun analyze(file: File): FirmwareAnalysisResult {
        var md5 = ""
        var sha256 = ""
        var signatureMatch: FileSignatureMatch? = null
        var partitionTableType = "Unknown / Raw"
        val partitions = mutableListOf<PartitionInfo>()
        var bootImageMagic: String? = null
        var isSparseImage = false

        if (file.exists() && file.isFile) {
            signatureMatch = FileSignatureDatabase.identify(file)
            try {
                val md5Digest = MessageDigest.getInstance("MD5")
                val sha256Digest = MessageDigest.getInstance("SHA-256")
                RandomAccessFile(file, "r").use { raf ->
                    val len = raf.length()
                    val header = ByteArray(512)
                    val read = raf.read(header)

                    // Check boot image header "ANDROID!"
                    if (read >= 8) {
                        val magicStr = String(header, 0, 8, Charsets.US_ASCII)
                        if (magicStr == "ANDROID!") {
                            bootImageMagic = "Android Boot Image v1-v4"
                        }
                    }

                    // Check Android sparse image magic (0xED26FF3A)
                    if (read >= 4) {
                        val sparseMagic = ((header[3].toInt() and 0xFF) shl 24) or
                                ((header[2].toInt() and 0xFF) shl 16) or
                                ((header[1].toInt() and 0xFF) shl 8) or
                                (header[0].toInt() and 0xFF)
                        if (sparseMagic == 0xED26FF3A.toInt()) {
                            isSparseImage = true
                            partitionTableType = "Android Sparse Image"
                        }
                    }

                    // Check MBR partition table at offset 446
                    if (read >= 512 && header[510].toInt() == 0x55 && header[511].toInt() == 0xAA) {
                        partitionTableType = "MBR Partition Table"
                        for (i in 0 until 4) {
                            val entryOffset = 446 + (i * 16)
                            val partitionType = header[entryOffset + 4].toInt() and 0xFF
                            if (partitionType != 0) {
                                val startLba = ((header[entryOffset + 11].toInt() and 0xFF) shl 24) or
                                        ((header[entryOffset + 10].toInt() and 0xFF) shl 16) or
                                        ((header[entryOffset + 9].toInt() and 0xFF) shl 8) or
                                        (header[entryOffset + 8].toInt() and 0xFF)
                                val sectorCount = ((header[entryOffset + 15].toInt() and 0xFF) shl 24) or
                                        ((header[entryOffset + 14].toInt() and 0xFF) shl 16) or
                                        ((header[entryOffset + 13].toInt() and 0xFF) shl 8) or
                                        (header[entryOffset + 12].toInt() and 0xFF)
                                partitions.add(
                                    PartitionInfo(
                                        name = "Partition ${i + 1} (Type 0x%02X)".format(partitionType),
                                        startOffset = startLba * 512L,
                                        sizeBytes = sectorCount * 512L,
                                        type = "Primary MBR"
                                    )
                                )
                            }
                        }
                    }

                    // Compute hashes in chunks
                    raf.seek(0)
                    val buffer = ByteArray(8192)
                    var bytesRead = raf.read(buffer)
                    while (bytesRead != -1) {
                        md5Digest.update(buffer, 0, bytesRead)
                        sha256Digest.update(buffer, 0, bytesRead)
                        bytesRead = raf.read(buffer)
                    }
                    md5 = md5Digest.digest().joinToString("") { "%02x".format(it) }
                    sha256 = sha256Digest.digest().joinToString("") { "%02x".format(it) }
                }
            } catch (e: Exception) {
                // error fallback
            }
        }

        return FirmwareAnalysisResult(
            fileName = file.name,
            fileSize = if (file.exists()) file.length() else 0L,
            signatureMatch = signatureMatch,
            md5 = md5,
            sha256 = sha256,
            partitionTableType = partitionTableType,
            partitions = partitions,
            bootImageMagic = bootImageMagic,
            isSparseImage = isSparseImage
        )
    }
}
