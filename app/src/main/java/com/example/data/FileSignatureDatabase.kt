package com.example.data

import java.io.File
import java.io.RandomAccessFile

data class FileSignatureMatch(
    val extension: String,
    val description: String,
    val mimeType: String
)

object FileSignatureDatabase {
    private data class SignatureEntry(
        val magic: ByteArray,
        val offset: Long,
        val extension: String,
        val description: String,
        val mimeType: String
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (javaClass != other?.javaClass) return false
            other as SignatureEntry
            return magic.contentEquals(other.magic) && offset == other.offset
        }
        override fun hashCode(): Int {
            var result = magic.contentHashCode()
            result = 31 * result + offset.hashCode()
            return result
        }
    }

    private val signatures = listOf(
        SignatureEntry(byteArrayOf(0x50.toByte(), 0x4B.toByte(), 0x03.toByte(), 0x04.toByte()), 0, "zip", "ZIP Archive / APK / JAR / EPUB", "application/zip"),
        SignatureEntry(byteArrayOf(0x7F.toByte(), 0x45.toByte(), 0x4C.toByte(), 0x46.toByte()), 0, "elf", "ELF Executable / Shared Library", "application/x-executable"),
        SignatureEntry(byteArrayOf(0x89.toByte(), 0x50.toByte(), 0x4E.toByte(), 0x47.toByte()), 0, "png", "PNG Image", "image/png"),
        SignatureEntry(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()), 0, "jpg", "JPEG Image", "image/jpeg"),
        SignatureEntry(byteArrayOf(0x25.toByte(), 0x50.toByte(), 0x44.toByte(), 0x46.toByte()), 0, "pdf", "PDF Document", "application/pdf"),
        SignatureEntry(byteArrayOf(0x1F.toByte(), 0x8B.toByte(), 0x08.toByte()), 0, "gz", "Gzip Compressed Stream", "application/gzip"),
        SignatureEntry(byteArrayOf(0x37.toByte(), 0x7A.toByte(), 0xBC.toByte(), 0xAF.toByte()), 0, "7z", "7-Zip Archive", "application/x-7z-compressed"),
        SignatureEntry(byteArrayOf(0x52.toByte(), 0x61.toByte(), 0x72.toByte(), 0x21.toByte()), 0, "rar", "RAR Archive", "application/vnd.rar"),
        SignatureEntry(byteArrayOf(0x4F.toByte(), 0x67.toByte(), 0x67.toByte(), 0x53.toByte()), 0, "ogg", "Ogg Audio / Video", "audio/ogg"),
        SignatureEntry(byteArrayOf(0x49.toByte(), 0x44.toByte(), 0x33.toByte()), 0, "mp3", "MP3 Audio (ID3v2)", "audio/mpeg"),
        SignatureEntry(byteArrayOf(0x53.toByte(), 0x51.toByte(), 0x4C.toByte(), 0x69.toByte()), 0, "sqlite", "SQLite 3 Database", "application/vnd.sqlite3"),
        SignatureEntry(byteArrayOf(0x4D.toByte(), 0x5A.toByte()), 0, "exe", "DOS / Windows Executable", "application/x-msdownload"),
        SignatureEntry(byteArrayOf(0x64.toByte(), 0x65.toByte(), 0x78.toByte(), 0x0A.toByte()), 0, "dex", "Dalvik Executable (Android DEX)", "application/vnd.android.dex")
    )

    fun identify(file: File): FileSignatureMatch? {
        if (!file.exists() || !file.isFile || !file.canRead()) return null
        try {
            RandomAccessFile(file, "r").use { raf ->
                val header = ByteArray(32)
                val read = raf.read(header)
                if (read <= 0) return null

                for (sig in signatures) {
                    if (read >= sig.offset + sig.magic.size) {
                        var match = true
                        for (i in sig.magic.indices) {
                            if (header[(sig.offset + i).toInt()] != sig.magic[i]) {
                                match = false
                                break
                            }
                        }
                        if (match) {
                            return FileSignatureMatch(sig.extension, sig.description, sig.mimeType)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            // ignore
        }
        return null
    }
}
