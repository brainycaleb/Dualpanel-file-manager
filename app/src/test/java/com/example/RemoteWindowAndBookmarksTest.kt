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

    @Test
    fun normalizeServerEndpointExtractsSchemeHostPortAndPath() {
        val nextcloudUrl = RemoteStorageClient.normalizeServerEndpoint(
            rawHost = "https://cloud.example.org:8443/remote.php/dav/files/alex/",
            currentPort = 443,
            currentBasePath = "/remote.php/dav/files/",
            currentUseTls = true,
            protocol = com.example.data.remote.RemoteProtocol.WEBDAV
        )
        assertEquals("cloud.example.org", nextcloudUrl.host)
        assertEquals(8443, nextcloudUrl.port)
        assertEquals("/remote.php/dav/files/alex/", nextcloudUrl.basePath)
        assertTrue(nextcloudUrl.useTls)

        val nasHttp = RemoteStorageClient.normalizeServerEndpoint(
            rawHost = "http://192.168.1.50:5005/webdav",
            currentPort = 5006,
            currentBasePath = "/",
            currentUseTls = true,
            protocol = com.example.data.remote.RemoteProtocol.WEBDAV
        )
        assertEquals("192.168.1.50", nasHttp.host)
        assertEquals(5005, nasHttp.port)
        assertEquals("/webdav", nasHttp.basePath)
        assertFalse(nasHttp.useTls)

        val plainPcloud = RemoteStorageClient.normalizeServerEndpoint(
            rawHost = "webdav.pcloud.com",
            currentPort = 443,
            currentBasePath = "/",
            currentUseTls = true,
            protocol = com.example.data.remote.RemoteProtocol.WEBDAV
        )
        assertEquals("webdav.pcloud.com", plainPcloud.host)
        assertEquals(443, plainPcloud.port)
        assertEquals("/", plainPcloud.basePath)
        assertTrue(plainPcloud.useTls)
    }

    @Test
    fun organizedCloudProvidersCoverAllSectionsAndPresets() {
        val categorized = com.example.data.remote.ORGANIZED_CLOUD_SECTIONS.flatMap { sec ->
            com.example.data.remote.POPULAR_CLOUD_PROVIDERS.filter { it.category == sec }
        }
        assertEquals(com.example.data.remote.CloudProviderId.entries.size, categorized.size)
        assertEquals(2, com.example.data.remote.CloudProviderId.PCLOUD.hostPresets.size)
        assertTrue(com.example.data.remote.CloudProviderId.PCLOUD.hostPresets.any { it.host == "ewebdav.pcloud.com" })

        val cloudDrives = listOf(
            com.example.data.remote.CloudProviderId.GOOGLE_DRIVE,
            com.example.data.remote.CloudProviderId.ONEDRIVE,
            com.example.data.remote.CloudProviderId.DROPBOX,
            com.example.data.remote.CloudProviderId.BOX,
            com.example.data.remote.CloudProviderId.MEGA,
            com.example.data.remote.CloudProviderId.PCLOUD,
            com.example.data.remote.CloudProviderId.KOOFR,
            com.example.data.remote.CloudProviderId.YANDEX_DISK,
            com.example.data.remote.CloudProviderId.HIDRIVE,
            com.example.data.remote.CloudProviderId.FOUR_SHARED
        )
        cloudDrives.forEach { provider ->
            assertEquals(com.example.data.remote.RemoteProtocol.WEBDAV, provider.defaultProtocol)
            assertFalse(provider.supportsSystemCloudAppLink)
        }

        val selfHosted = listOf(
            com.example.data.remote.CloudProviderId.NEXTCLOUD,
            com.example.data.remote.CloudProviderId.OWNCLOUD
        )
        selfHosted.forEach { provider ->
            assertEquals(com.example.data.remote.RemoteProtocol.WEBDAV, provider.defaultProtocol)
            assertTrue(provider.supportsSystemCloudAppLink)
        }
    }
}
