package com.example.valhalla.data

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Parser for Samsung binary PIT (Partition Information Table) files and live device dumps.
 * Spec: 28-byte header (magic 0x12349876, uint32 entryCount, 20 bytes reserved/project info)
 * followed by entryCount x 132-byte little-endian partition descriptors.
 */
object PitParser {

    const val PIT_MAGIC: Int = 0x12349876
    private const val HEADER_SIZE = 28
    private const val ENTRY_SIZE = 132
    private const val NAME_LEN = 32
    private const val FOTA_LEN = 64

    fun parse(bytes: ByteArray, sourceLabel: String = "PIT"): Result<PitTable> = runCatching {
        require(bytes.size >= HEADER_SIZE) {
            "PIT data too short (${bytes.size} bytes; expected at least $HEADER_SIZE)"
        }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = buf.int
        require(magic == PIT_MAGIC) {
            "Invalid PIT header magic: 0x${magic.toUInt().toString(16)} (expected 0x12349876)"
        }
        val count = buf.int
        require(count in 1..256) {
            "Invalid PIT entry count: $count"
        }
        val expectedMin = HEADER_SIZE + count * ENTRY_SIZE
        require(bytes.size >= expectedMin) {
            "Truncated PIT table: got ${bytes.size} bytes, need $expectedMin for $count entries"
        }

        // Skip remaining 20 header bytes (dummy/chip/project metadata)
        buf.position(HEADER_SIZE)

        val entries = ArrayList<PitEntry>(count)
        for (i in 0 until count) {
            val binaryType = buf.int
            val deviceType = buf.int
            val identifier = buf.int
            val attributes = buf.int
            val updateAttributes = buf.int
            val blockSizeOrOffset = buf.int.toLong() and 0xFFFF_FFFFL
            val blockCount = buf.int.toLong() and 0xFFFF_FFFFL
            val fileOffset = buf.int.toLong() and 0xFFFF_FFFFL
            val fileSize = buf.int.toLong() and 0xFFFF_FFFFL
            val partitionName = readNullTerminatedAscii(buf, NAME_LEN)
            val flashFilename = readNullTerminatedAscii(buf, NAME_LEN)
            val fotaFilename = readNullTerminatedAscii(buf, FOTA_LEN)

            entries += PitEntry(
                index = i,
                binaryType = binaryType,
                deviceType = deviceType,
                identifier = identifier,
                attributes = attributes,
                updateAttributes = updateAttributes,
                blockSizeOrOffset = blockSizeOrOffset,
                blockCount = blockCount,
                fileOffset = fileOffset,
                fileSize = fileSize,
                partitionName = partitionName,
                flashFilename = flashFilename,
                fotaFilename = fotaFilename
            )
        }
        PitTable(
            sourceLabel = sourceLabel,
            entryCount = count,
            entries = entries,
            rawBytes = bytes.copyOf()
        )
    }

    private fun readNullTerminatedAscii(buf: ByteBuffer, fixedLen: Int): String {
        val raw = ByteArray(fixedLen)
        buf.get(raw)
        val zeroIdx = raw.indexOfFirst { it == 0.toByte() }
        val len = if (zeroIdx >= 0) zeroIdx else fixedLen
        return String(raw, 0, len, Charsets.US_ASCII).trim()
    }

    fun formatSummaryText(pit: PitTable): String = buildString {
        appendLine("PIT Source : ${pit.sourceLabel}")
        appendLine("Entries    : ${pit.entryCount}")
        appendLine("Size       : ${pit.rawBytes.size} bytes")
        appendLine("------------------------------------------------------------------")
        appendLine(String.format("%-4s %-16s %-22s %-8s %s", "ID", "PARTITION", "FILENAME", "TYPE", "BLOCKS"))
        pit.entries.forEach { e ->
            appendLine(
                String.format(
                    "%-4d %-16s %-22s %-8s %d",
                    e.identifier,
                    e.partitionName.ifBlank { "-" }.take(16),
                    e.flashFilename.ifBlank { "-" }.take(22),
                    e.typeLabel.take(8),
                    e.blockCount
                )
            )
        }
    }
}
