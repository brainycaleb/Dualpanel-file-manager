package com.example

import com.example.data.trash.RecycleBinRepository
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
class RecycleBinRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun moveToTrashAndRestoreRoundTrip() = runTest {
        val trashDir = tempFolder.newFolder("trash")
        val workDir = tempFolder.newFolder("work")
        val repo = RecycleBinRepository(trashDir)

        val file = File(workDir, "report.txt").apply { writeText("hello panevault") }
        val entry = repo.moveToTrash(file).getOrThrow()

        assertFalse(file.exists())
        assertEquals(1, repo.listItems().size)
        assertEquals("report.txt", entry.name)

        val restored = repo.restoreItem(entry.id).getOrThrow()
        assertTrue(restored.exists())
        assertEquals("hello panevault", restored.readText())
        assertTrue(repo.listItems().isEmpty())
    }

    @Test
    fun restoreResolvesNameConflictSafely() = runTest {
        val trashDir = tempFolder.newFolder("trash_conflict")
        val workDir = tempFolder.newFolder("work_conflict")
        val repo = RecycleBinRepository(trashDir)

        val original = File(workDir, "notes.md").apply { writeText("old content") }
        val entry = repo.moveToTrash(original).getOrThrow()

        // Recreate file at original location before restoring
        val replacement = File(workDir, "notes.md").apply { writeText("new content") }

        val restored = repo.restoreItem(entry.id).getOrThrow()
        assertTrue(replacement.exists())
        assertEquals("new content", replacement.readText())
        assertTrue(restored.exists())
        assertTrue(restored.name.contains("restored"))
        assertEquals("old content", restored.readText())
    }

    @Test
    fun emptyTrashRemovesAllItemsAndFolders() = runTest {
        val trashDir = tempFolder.newFolder("trash_empty")
        val workDir = tempFolder.newFolder("work_empty")
        val repo = RecycleBinRepository(trashDir)

        val f1 = File(workDir, "a.bin").apply { writeBytes(ByteArray(32) { 1 }) }
        val dir = File(workDir, "sub").apply { mkdirs() }
        File(dir, "b.txt").writeText("nested")

        repo.moveToTrash(f1).getOrThrow()
        repo.moveToTrash(dir).getOrThrow()
        assertEquals(2, repo.listItems().size)

        val removed = repo.emptyTrash().getOrThrow()
        assertEquals(2, removed)
        assertTrue(repo.listItems().isEmpty())
        assertEquals(0L, repo.totalSizeBytes())
    }
}
