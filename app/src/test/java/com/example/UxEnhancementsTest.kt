package com.example

import com.example.data.AppPreferences
import com.example.data.BackendType
import com.example.data.EditorTab
import com.example.data.FileCategory
import com.example.data.FileNode
import com.example.data.PaneVaultMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UxEnhancementsTest {

    private fun dummyNode(path: String = "/tmp/folder/untitled_1.txt") = FileNode(
        id = "local_$path",
        name = path.substringAfterLast('/'),
        path = path,
        isDirectory = false,
        sizeBytes = 0L,
        lastModifiedMillis = 0L,
        mimeType = "text/plain",
        extension = "txt",
        category = FileCategory.TEXT_CODE,
        isReadable = true,
        isWritable = true,
        backend = BackendType.LOCAL
    )

    @Test
    fun editorTab_newUnsavedIsDirtyImmediately() {
        val tab = EditorTab(
            id = "new_1",
            node = dummyNode(),
            content = "hello",
            originalContent = "hello",
            isReadOnly = false,
            isNewUnsaved = true
        )
        assertTrue("Brand-new unsaved draft must enable Save immediately", tab.isDirty)

        val saved = tab.copy(isNewUnsaved = false)
        assertFalse("Saved tab with matching content must not be dirty", saved.isDirty)
    }

    @Test
    fun editorTab_modifiedExistingTabRemainsDirty() {
        val tab = EditorTab(
            id = "existing_1",
            node = dummyNode(),
            content = "updated",
            originalContent = "original",
            isReadOnly = false,
            isNewUnsaved = false
        )
        assertTrue(tab.isDirty)
    }

    @Test
    fun appPreferences_defaultsMatchExpectedUxContract() {
        val prefs = AppPreferences()
        assertEquals(PaneVaultMode.EVERYDAY, prefs.operatingMode)
        assertEquals(16f, prefs.lyricsFontSizeSp, 0.001f)
        assertTrue(prefs.showSimulationTestKits)
    }
}
