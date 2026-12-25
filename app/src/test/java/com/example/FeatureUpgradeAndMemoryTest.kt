package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import androidx.test.core.app.ApplicationProvider
import com.example.data.BackendType
import com.example.data.FileCategory
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.PaneId
import com.example.data.PaneViewMode
import com.example.data.TreeRow
import com.example.viewmodel.FileManagerViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class FeatureUpgradeAndMemoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun extensionlessAndUnpopularExtensionsTriggerViewOrEditAsText() {
        assertTrue(FileClassifier.isExtensionlessOrUnpopularExtension("Makefile"))
        assertTrue(FileClassifier.isExtensionlessOrUnpopularExtension("hosts"))
        assertTrue(FileClassifier.isExtensionlessOrUnpopularExtension(".bashrc"))
        assertTrue(FileClassifier.isExtensionlessOrUnpopularExtension(".gitignore"))
        assertTrue(FileClassifier.isExtensionlessOrUnpopularExtension("notes.nfo"))
        assertTrue(FileClassifier.isExtensionlessOrUnpopularExtension("subtitles.srt"))
        assertTrue(FileClassifier.isExtensionlessOrUnpopularExtension("config.dat"))
        assertTrue(FileClassifier.isExtensionlessOrUnpopularExtension("script.customext"))

        assertFalse(FileClassifier.isExtensionlessOrUnpopularExtension("song.mp3"))
        assertFalse(FileClassifier.isExtensionlessOrUnpopularExtension("clip.mp4"))
        assertFalse(FileClassifier.isExtensionlessOrUnpopularExtension("photo.jpg"))
        assertFalse(FileClassifier.isExtensionlessOrUnpopularExtension("archive.zip"))
        assertFalse(FileClassifier.isExtensionlessOrUnpopularExtension("document.pdf"))
        assertFalse(FileClassifier.isExtensionlessOrUnpopularExtension("notes.txt"))
        assertFalse(FileClassifier.isExtensionlessOrUnpopularExtension("config.json"))
        assertFalse(FileClassifier.isExtensionlessOrUnpopularExtension(".hidden.mp3"))
        assertFalse(FileClassifier.isExtensionlessOrUnpopularExtension("   "))
    }

    @Test
    fun navigateBackFolderRevertsToPreviousFolderInListAndGridModes() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileManagerViewModel(app)

        val folderA = File(tempFolder.root, "FolderA").apply { mkdirs() }
        val folderB = File(folderA, "FolderB").apply { mkdirs() }

        // Test LIST mode
        vm.setViewMode(PaneId.LEFT, PaneViewMode.LIST)
        vm.loadDirectory(
            paneId = PaneId.LEFT,
            path = folderA.absolutePath,
            uri = null,
            label = "FolderA",
            backend = BackendType.LOCAL,
            pushHistory = false
        )
        vm.loadDirectory(
            paneId = PaneId.LEFT,
            path = folderB.absolutePath,
            uri = null,
            label = "FolderB",
            backend = BackendType.LOCAL,
            pushHistory = true
        )
        assertEquals(folderB.absolutePath, vm.leftPane.value.currentPath)

        vm.navigateBackFolder(PaneId.LEFT)
        assertEquals(folderA.absolutePath, vm.leftPane.value.currentPath)
        assertEquals("FolderA", vm.leftPane.value.currentLabel)

        // Test GRID mode
        vm.setViewMode(PaneId.RIGHT, PaneViewMode.GRID)
        vm.loadDirectory(
            paneId = PaneId.RIGHT,
            path = folderA.absolutePath,
            uri = null,
            label = "FolderA",
            backend = BackendType.LOCAL,
            pushHistory = false
        )
        vm.loadDirectory(
            paneId = PaneId.RIGHT,
            path = folderB.absolutePath,
            uri = null,
            label = "FolderB",
            backend = BackendType.LOCAL,
            pushHistory = true
        )
        assertEquals(folderB.absolutePath, vm.rightPane.value.currentPath)

        vm.navigateBackFolder(PaneId.RIGHT)
        assertEquals(folderA.absolutePath, vm.rightPane.value.currentPath)
        assertEquals("FolderA", vm.rightPane.value.currentLabel)
    }

    @Test
    fun navigateBackFolderRevertsTreeSelectionAndExpansion() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileManagerViewModel(app)

        val rootDir = File(tempFolder.root, "TreeRoot").apply { mkdirs() }
        val childDir = File(rootDir, "SubFolder").apply { mkdirs() }

        vm.setViewMode(PaneId.LEFT, PaneViewMode.TREE)
        vm.loadDirectory(
            paneId = PaneId.LEFT,
            path = rootDir.absolutePath,
            uri = null,
            label = "TreeRoot",
            backend = BackendType.LOCAL,
            pushHistory = false
        )
        val childNode = FileNode(
            id = childDir.absolutePath,
            name = "SubFolder",
            path = childDir.absolutePath,
            isDirectory = true,
            sizeBytes = 0L,
            lastModifiedMillis = 0L,
            mimeType = "inode/directory",
            extension = "",
            category = FileCategory.FOLDER,
            backend = BackendType.LOCAL
        )
        val row = TreeRow(
            key = "node:${childDir.absolutePath}",
            node = childNode,
            depth = 1,
            parentKey = "drive:root",
            isExpanded = false
        )

        vm.toggleTreeExpand(PaneId.LEFT, row)
        assertEquals(childDir.absolutePath, vm.leftPane.value.currentPath)
        assertEquals(row.key, vm.leftPane.value.focusedDirKey)

        vm.navigateBackFolder(PaneId.LEFT)
        assertEquals(rootDir.absolutePath, vm.leftPane.value.currentPath)
        assertEquals("TreeRoot", vm.leftPane.value.currentLabel)
    }

    @Test
    fun trimMemoryPreservesOpenEditorTabsWhileReleasingClosedOverlayCaches() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileManagerViewModel(app)

        val sampleFile = File(tempFolder.root, "Hosts").apply {
            writeText("127.0.0.1 localhost\n")
        }
        val textNode = FileNode(
            id = sampleFile.absolutePath,
            name = sampleFile.name,
            path = sampleFile.absolutePath,
            isDirectory = false,
            sizeBytes = sampleFile.length(),
            lastModifiedMillis = sampleFile.lastModified(),
            mimeType = "application/octet-stream",
            extension = "",
            category = FileCategory.BINARY,
            backend = BackendType.LOCAL,
            isWritable = true
        )

        vm.openTextEditorTab(textNode, "127.0.0.1 localhost\n", isReadOnly = false)
        vm.updateEditorTabContent(textNode.id, "127.0.0.1 localhost\n::1 localhost\n")

        vm.trimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)

        assertTrue(vm.editorTabs.value.any { it.id == textNode.id && it.isDirty })
        assertNotNull(vm.viewerTarget.value)
        assertTrue(vm.videoItems.value.isEmpty())
        assertTrue(vm.musicTracks.value.isEmpty())
    }
}
