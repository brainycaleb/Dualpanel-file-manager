package com.example

import com.example.data.BackendType
import com.example.data.FileCategory
import com.example.data.FileNode
import com.example.ui.components.compactDigestPreview
import com.example.viewmodel.buildBaselineInlineTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InlineTelemetryTest {

    @Test
    fun fileBaselineTelemetryPopulatesSizeModPermTypeAndPendingSums() {
        val fileNode = FileNode(
            id = "f1",
            name = "archive.zip",
            path = "/storage/emulated/0/archive.zip",
            isDirectory = false,
            sizeBytes = 2048L,
            lastModifiedMillis = 1_700_000_000_000L,
            mimeType = "application/zip",
            extension = "zip",
            category = FileCategory.ARCHIVE,
            permissions = "rw-r--r--"
        )
        val t = buildBaselineInlineTelemetry(
            key = "node:f1",
            node = fileNode,
            isDriveRoot = false,
            totalBytes = 0L,
            freeBytes = 0L,
            hashesAllowed = true
        )
        assertTrue(t.isLoading)
        assertTrue(t.sizeText.contains("2048 B"))
        assertFalse(t.modifiedText == "—")
        assertEquals("rw-r--r--", t.permissionsText)
        assertEquals("application/zip (.zip)", t.fileTypeText)
        assertEquals("Computing…", t.sha256)
        assertEquals("Computing…", t.md5)
    }

    @Test
    fun folderBaselineTelemetryMarksDirectorySumsAndSymlink() {
        val folderNode = FileNode(
            id = "d1",
            name = "Projects",
            path = "/storage/emulated/0/Projects",
            isDirectory = true,
            sizeBytes = 0L,
            lastModifiedMillis = 1_700_000_000_000L,
            mimeType = "inode/directory",
            extension = "",
            category = FileCategory.FOLDER,
            permissions = "rwxr-xr-x",
            isSymlink = true,
            childCount = 12
        )
        val t = buildBaselineInlineTelemetry(
            key = "node:d1",
            node = folderNode,
            isDriveRoot = false,
            totalBytes = 0L,
            freeBytes = 0L,
            hashesAllowed = true
        )
        assertTrue(t.isLoading)
        assertTrue(t.sizeText.contains("12 items"))
        assertEquals("rwxr-xr-x →link", t.permissionsText)
        assertEquals("Folder", t.fileTypeText)
        assertEquals("— (Directory)", t.sha256)
        assertEquals("— (Directory)", t.md5)
    }

    @Test
    fun storageRootTelemetryFormatsCapacityAndVolumePermissions() {
        val driveNode = FileNode(
            id = "drv",
            name = "Internal Storage",
            path = "/storage/emulated/0",
            isDirectory = true,
            sizeBytes = 0L,
            lastModifiedMillis = 1_700_000_000_000L,
            mimeType = "inode/directory",
            extension = "",
            category = FileCategory.FOLDER,
            backend = BackendType.LOCAL,
            isWritable = true
        )
        val t = buildBaselineInlineTelemetry(
            key = "drive:root",
            node = driveNode,
            isDriveRoot = true,
            totalBytes = 10_000_000_000L,
            freeBytes = 4_000_000_000L,
            hashesAllowed = true
        )
        assertFalse(t.isLoading)
        assertTrue(t.sizeText.contains("used"))
        assertTrue(t.sizeText.contains("free"))
        assertEquals("LOCAL • RW", t.permissionsText)
        assertEquals("Storage (LOCAL)", t.fileTypeText)
        assertEquals("— (Volume)", t.sha256)
        assertEquals("— (Volume)", t.md5)
    }

    @Test
    fun compactDigestPreviewTruncatesHexCleanlyAndPreservesMarkers() {
        assertEquals("9f86d081…0a9b2c", compactDigestPreview("9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b00a9b2c"))
        assertEquals("— (Directory)", compactDigestPreview("— (Directory)"))
        assertEquals("—", compactDigestPreview(""))
    }
}
