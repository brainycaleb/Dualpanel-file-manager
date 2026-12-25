package com.example.data

import androidx.compose.runtime.Immutable
import java.io.File
import java.io.RandomAccessFile

@Immutable
data class ByteWindowResult(
    val bytes: ByteArray,
    val baseOffset: Long,
    val totalFileSize: Long,
    val windowSize: Int
) {
    val hasPrev: Boolean get() = baseOffset > 0L
    val hasNext: Boolean get() = baseOffset + bytes.size < totalFileSize
    val endOffsetExclusive: Long get() = baseOffset + bytes.size
}

/**
 * Pure random-access paged byte reader allowing multi-GB local files to be inspected
 * at arbitrary offsets without loading the entire file into memory.
 */
object RandomAccessByteWindow {
    const val DEFAULT_WINDOW_BYTES = 64 * 1024

    fun readWindow(
        file: File,
        offset: Long,
        windowSize: Int = DEFAULT_WINDOW_BYTES
    ): Result<ByteWindowResult> = runCatching {
        require(file.exists() && file.isFile) { "File is not accessible for random-access read" }
        val total = file.length()
        val safeWindow = windowSize.coerceIn(1024, 1024 * 1024)
        val alignedOffset = offset.coerceIn(0L, (total - 1L).coerceAtLeast(0L))
        val toRead = (total - alignedOffset).coerceIn(0L, safeWindow.toLong()).toInt()
        val buf = ByteArray(toRead)
        if (toRead > 0) {
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(alignedOffset)
                var readTotal = 0
                while (readTotal < toRead) {
                    val r = raf.read(buf, readTotal, toRead - readTotal)
                    if (r <= 0) break
                    readTotal += r
                }
                if (readTotal < toRead) {
                    return@runCatching ByteWindowResult(
                        bytes = buf.copyOf(readTotal),
                        baseOffset = alignedOffset,
                        totalFileSize = total,
                        windowSize = safeWindow
                    )
                }
            }
        }
        ByteWindowResult(
            bytes = buf,
            baseOffset = alignedOffset,
            totalFileSize = total,
            windowSize = safeWindow
        )
    }
}
