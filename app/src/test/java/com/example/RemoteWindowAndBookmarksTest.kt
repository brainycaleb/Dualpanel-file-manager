package com.example

import com.example.data.BackendType
import com.example.data.RandomAccessByteWindow
import com.example.data.remote.RemoteStorageClient
import com.example.data.trash.BookmarksRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RemoteWindowAndBookmarksTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun randomAccessByteWindowPagesArbitraryOffsets() {
        val file = File(tempFolder.root, "large.bin")
        val data = ByteArray(10_000) { idx -> (idx % 251).toByte() }
        file.writeBytes(data)

        val first = RandomAccessByteWindow.readWindow(file, offset = 0L, windowSize = 4096).getOrThrow()
        assertEquals(0L, first.baseOffset)
        assertEquals(4096, first.bytes.size)
        assertFalse(first.hasPrev)
        assertTrue(first.hasNext)
        assertEquals(data[0], first.bytes[0])

        val second = RandomAccessByteWindow.readWindow(file, offset = 4096L, windowSize = 4096).getOrThrow()
        assertEquals(4096L, second.baseOffset)
        assertTrue(second.hasPrev)
        assertTrue(second.hasNext)
        assertEquals(data[4096], second.bytes[0])

        val tail = RandomAccessByteWindow.readWindow(file, offset = 8192L, windowSize = 4096).getOrThrow()
        assertEquals(10_000 - 8192, tail.bytes.size)
        assertTrue(tail.hasPrev)
        assertFalse(tail.hasNext)
        assertEquals(data.last(), tail.bytes.last())
    }

    @Test
    fun ftpUnixListParserParsesDirsAndFiles() {
        val sample = listOf(
            "drwxr-xr-x 2 user group 4096 Jan 10 12:00 Docs",
            "-rw-r--r-- 1 user group 12345 Jan 10 12:05 photo.jpg",
            "drwxr-xr-x 2 user group 4096 Jan 10 12:00 ."
        )
        val parsed = RemoteStorageClient.parseFtpListLines(sample, "/shared")
        assertEquals(2, parsed.size)
        assertEquals("Docs", parsed[0].name)
        assertTrue(parsed[0].isDirectory)
        assertEquals("/shared/Docs", parsed[0].remotePath)
        assertEquals("photo.jpg", parsed[1].name)
        assertFalse(parsed[1].isDirectory)
        assertEquals(12345L, parsed[1].sizeBytes)
    }

    @Test
    fun bookmarksToggleAndPersist() = runTest {
        val store = File(tempFolder.root, "bookmarks.json")
        val repo = BookmarksRepository(store)

        val (afterPin, pinned) = repo.toggleBookmark("Projects", "/storage/emulated/0/Projects", BackendType.LOCAL)
        assertTrue(pinned)
        assertEquals(1, afterPin.size)

        val reloaded = repo.loadBookmarks()
        assertEquals("Projects", reloaded.first().label)

        val (afterUnpin, pinned2) = repo.toggleBookmark("Projects", "/storage/emulated/0/Projects", BackendType.LOCAL)
        assertFalse(pinned2)
        assertTrue(afterUnpin.isEmpty())
    }
}
