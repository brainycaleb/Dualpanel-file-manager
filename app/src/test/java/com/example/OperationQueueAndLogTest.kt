package com.example

import com.example.data.ops.LogLevel
import com.example.data.ops.OperationJobStatus
import com.example.data.ops.OperationLog
import com.example.data.ops.OperationQueueManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OperationQueueAndLogTest {

    @Before
    fun setup() {
        OperationQueueManager.clearAll()
        OperationLog.clear()
    }

    @Test
    fun queueLifecyclePauseCancelAndFinish() {
        var pauseObserved = false
        var cancelObserved = false
        val id = OperationQueueManager.registerJob(
            title = "Copy dataset",
            kind = "Copy",
            detail = "file1.bin",
            onPauseToggle = { paused -> pauseObserved = paused },
            onCancel = { cancelObserved = true }
        )

        assertEquals(1, OperationQueueManager.activeCount())
        val paused = OperationQueueManager.togglePause(id)
        assertTrue(paused)
        assertTrue(pauseObserved)
        assertEquals(OperationJobStatus.PAUSED, OperationQueueManager.primaryActiveJob()?.status)

        val resumed = OperationQueueManager.togglePause(id)
        assertFalse(resumed)
        assertEquals(OperationJobStatus.RUNNING, OperationQueueManager.primaryActiveJob()?.status)

        OperationQueueManager.cancelJob(id)
        assertTrue(cancelObserved)
        assertEquals(0, OperationQueueManager.activeCount())
        OperationQueueManager.clearFinished()
        assertTrue(OperationQueueManager.jobs.value.isEmpty())
    }

    @Test
    fun operationLogRingBufferCapsAndExportsFilteredEntries() {
        for (i in 1..1520) {
            OperationLog.info("Test", "Entry $i")
        }
        OperationLog.error("Archive", "Corrupt header", detail = "offset 0x10")

        assertEquals(1500, OperationLog.entries.value.size)
        val allText = OperationLog.exportAsText()
        assertFalse(allText.contains("Entry 1\n"))
        val errText = OperationLog.exportAsText(LogLevel.ERROR)
        assertTrue(errText.contains("Corrupt header"))
        assertTrue(errText.contains("offset 0x10"))
    }
}
