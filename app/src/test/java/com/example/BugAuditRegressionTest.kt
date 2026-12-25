package com.example

import com.example.data.ops.OperationJobStatus
import com.example.data.ops.OperationQueueManager
import com.example.data.remote.RemoteStorageClient
import com.example.data.trash.RecycleBinRepository
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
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
class BugAuditRegressionTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @After
    fun tearDown() {
        OperationQueueManager.clearAll()
    }

    @Test
    fun sanitizeControlCharsStripsCrlfAndNull() {
        val raw = "folder\r\nDELE /secret\u0000.txt"
        val clean = RemoteStorageClient.sanitizeControlChars(raw)
        assertEquals("folderDELE /secret.txt", clean)
    }

    @Test
    fun parsePropfindXmlParsesEntriesAndSkipsSelf() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <D:multistatus xmlns:D="DAV:">
              <D:response>
                <D:href>/dav/</D:href>
                <D:propstat><D:prop><D:resourcetype><D:collection/></D:resourcetype></D:prop></D:propstat>
              </D:response>
              <D:response>
                <D:href>/dav/Photos/</D:href>
                <D:propstat><D:prop><D:displayname>Photos</D:displayname><D:resourcetype><D:collection/></D:resourcetype></D:prop></D:propstat>
              </D:response>
              <D:response>
                <D:href>/dav/report.pdf</D:href>
                <D:propstat><D:prop><D:getcontentlength>4096</D:getcontentlength><D:resourcetype/></D:prop></D:propstat>
              </D:response>
            </D:multistatus>
        """.trimIndent()
        val entries = RemoteStorageClient.parsePropfindXml(xml, "/dav")
        assertEquals(2, entries.size)
        assertEquals("Photos", entries[0].name)
        assertTrue(entries[0].isDirectory)
        assertEquals("report.pdf", entries[1].name)
        assertEquals(4096L, entries[1].sizeBytes)
    }

    @Test(expected = Exception::class)
    fun parsePropfindXmlRejectsDoctypeEntities() {
        val malicious = """
            <!DOCTYPE foo [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
            <D:multistatus xmlns:D="DAV:"><D:response><D:href>&xxe;</D:href></D:response></D:multistatus>
        """.trimIndent()
        RemoteStorageClient.parsePropfindXml(malicious, "/")
    }

    @Test
    fun recycleBinBlocksMovingItselfIntoTrash() = runTest {
        val trashRoot = File(tempFolder.root, ".recycle_bin").apply { mkdirs() }
        val repo = RecycleBinRepository(trashRoot)
        val result = repo.moveToTrash(trashRoot)
        assertTrue(result.isFailure)
    }

    @Test
    fun operationQueueStillCancelsWhenCallbackThrows() {
        val id = OperationQueueManager.registerJob(
            title = "Test Op",
            kind = "Copy",
            onCancel = { error("boom") },
            onPauseToggle = { error("pause boom") }
        )
        OperationQueueManager.togglePause(id)
        assertEquals(OperationJobStatus.PAUSED, OperationQueueManager.jobs.value.first { it.id == id }.status)

        OperationQueueManager.cancelJob(id)
        assertEquals(OperationJobStatus.CANCELLED, OperationQueueManager.jobs.value.first { it.id == id }.status)
        assertEquals(0, OperationQueueManager.activeCount())
    }
}
