package com.example.data

import android.net.Uri
import androidx.compose.runtime.Immutable

enum class ThemeMode { SYSTEM, LIGHT, DARK, AMOLED, WOOD_PARCHMENT, DARK_WOOD }

enum class PaneId {
    LEFT,
    RIGHT;

    fun opposite(): PaneId = if (this == LEFT) RIGHT else LEFT
}

enum class LayoutMode {
    SPLIT_VERTICAL,   // Side by side (default dual-pane)
    SPLIT_HORIZONTAL, // Stacked top/bottom
    SINGLE_EXPANDED   // Active pane maximized
}

enum class SortBy { NAME, SIZE, DATE, TYPE }

enum class SortOrder { ASC, DESC }

enum class FileCategory {
    FOLDER,
    IMAGE,
    VIDEO,
    AUDIO,
    PDF,
    TEXT_CODE,
    ARCHIVE,
    APK,
    BINARY
}

enum class BackendType { LOCAL, SAF, ROOT }

@Immutable
data class FileNode(
    val id: String,
    val name: String,
    val path: String,
    val uri: Uri? = null,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val mimeType: String,
    val extension: String,
    val category: FileCategory,
    val permissions: String = "",
    val owner: String = "",
    val isHidden: Boolean = name.startsWith("."),
    val isReadable: Boolean = true,
    val isWritable: Boolean = true,
    val isSymlink: Boolean = false,
    val backend: BackendType = BackendType.LOCAL,
    val childCount: Int? = null,
    val archiveContainerPath: String? = null,
    val archiveEntryPath: String? = null,
    val posixOctal: String = "",
    val symlinkTarget: String = ""
) {
    val isVirtualArchiveEntry: Boolean get() = archiveContainerPath != null
}

@Immutable
data class StorageLocation(
    val id: String,
    val label: String,
    val subtitle: String,
    val path: String,
    val uri: Uri? = null,
    val backend: BackendType,
    val isRemovableOrSaf: Boolean = false,
    val totalBytes: Long = 0L,
    val freeBytes: Long = 0L
)

enum class RootAvailability { CHECKING, AVAILABLE, GRANTED, DENIED, UNAVAILABLE }

@Immutable
data class RootStatus(
    val availability: RootAvailability = RootAvailability.CHECKING,
    val suPath: String? = null,
    val identityOutput: String = "",
    val message: String = "Checking root binary…"
)

enum class PaneViewMode { TREE, LIST, GRID }

@Immutable
data class TreeRow(
    val key: String,
    val node: FileNode,
    val depth: Int,
    val isDriveRoot: Boolean = false,
    val isExpanded: Boolean = false,
    val isLoading: Boolean = false,
    val isLastChild: Boolean = false,
    /** For each ancestor column 0 until depth, true if that column needs a continuing vertical line */
    val ancestorContinues: List<Boolean> = emptyList(),
    val freeBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val parentKey: String? = null,
    val safTreeUri: Uri? = null,
    val errorText: String? = null,
    val isArchiveContainer: Boolean = false,
    val isVirtualArchiveEntry: Boolean = false,
    val isSearchMatch: Boolean = false,
    val hasSearchMatchDescendant: Boolean = false,
    val hasChildren: Boolean = false
)

@Immutable
data class PaneTab(
    val id: String,
    val label: String,
    val path: String,
    val uri: Uri? = null,
    val backend: BackendType = BackendType.LOCAL,
    val safTreeUri: Uri? = null,
    val viewMode: PaneViewMode = PaneViewMode.TREE,
    val focusedDirKey: String? = null
)

@Immutable
data class PaneState(
    val id: PaneId,
    val currentPath: String = "",
    val currentUri: Uri? = null,
    val currentLabel: String = "DPF",
    val backend: BackendType = BackendType.LOCAL,
    val canNavigateUp: Boolean = false,
    val files: List<FileNode> = emptyList(),
    val treeRows: List<TreeRow> = emptyList(),
    val expandedKeys: Set<String> = emptySet(),
    val loadingKeys: Set<String> = emptySet(),
    val focusedDirKey: String? = null,
    val lastFocusedNodeId: String? = null,
    val viewMode: PaneViewMode = PaneViewMode.TREE,
    val selectedIds: Set<String> = emptySet(),
    val searchQuery: String = "",
    val isSearchVisible: Boolean = false,
    val sortBy: SortBy = SortBy.NAME,
    val sortOrder: SortOrder = SortOrder.ASC,
    val isGridView: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val breadcrumbs: List<BreadcrumbSegment> = emptyList(),
    val historyBackStack: List<HistoryEntry> = emptyList(),
    val safTreeUri: Uri? = null,
    val pinnedInfo: FilePropertiesInfo? = null,
    val tabs: List<PaneTab> = emptyList(),
    val activeTabIndex: Int = 0,
    val expandedInfoKeys: Set<String> = emptySet()
)

@Immutable
data class BreadcrumbSegment(
    val label: String,
    val path: String,
    val uri: Uri? = null
)

@Immutable
data class HistoryEntry(
    val path: String,
    val uri: Uri?,
    val label: String,
    val backend: BackendType,
    val safTreeUri: Uri?,
    val focusedDirKey: String? = null,
    val expandedKeys: Set<String>? = null
)

@Immutable
data class ArchiveEntryInfo(
    val name: String,
    val sizeBytes: Long,
    val compressedBytes: Long,
    val isDirectory: Boolean,
    val crc: Long = -1L,
    val encrypted: Boolean = false,
    val modifiedMillis: Long = 0L,
    val compressionMethod: String = ""
)

@Immutable
data class FilePropertiesInfo(
    val node: FileNode,
    val md5: String,
    val sha256: String,
    val hexPreview: String,
    val itemCount: Int? = null,
    val totalDirSize: Long? = null,
    val sha1: String = "",
    val crc32: String = "",
    val magicDescription: String = "",
    val folderCount: Int? = null,
    val fileCount: Int? = null,
    val largestItemName: String? = null,
    val largestItemBytes: Long? = null,
    val categoryBreakdown: Map<FileCategory, Pair<Int, Long>> = emptyMap(),
    val posixMetadata: LinuxPosixMetadata? = null,
    val symlinkTarget: String = "",
    val isBrokenSymlink: Boolean = false
)

@Immutable
data class InlineTelemetry(
    val key: String,
    val isLoading: Boolean = false,
    val sizeText: String = "—",
    val modifiedText: String = "—",
    val permissionsText: String = "—",
    val fileTypeText: String = "—",
    val sha256: String = "",
    val md5: String = "",
    val errorText: String? = null
)

enum class OpenAsMode(val label: String) {
    TEXT_CODE("Text / Source Code"),
    HEX("Hex Binary Editor"),
    ARCHIVE("Archive Container"),
    IMAGE("Image Viewer"),
    VIDEO("Video Player"),
    AUDIO("Audio Player"),
    PDF("PDF Document"),
    APK_PACKAGE("Android Package"),
    EXTERNAL("Open With System App")
}

@Immutable
data class ContextMenuRequest(
    val paneId: PaneId,
    val node: FileNode,
    val anchorX: Int? = null,
    val anchorY: Int? = null
)

@Immutable
data class ClipboardState(
    val paneId: PaneId,
    val nodes: List<FileNode>,
    val isCut: Boolean
)

@Immutable
data class EditorTab(
    val id: String,
    val node: FileNode,
    val content: String,
    val originalContent: String,
    val isReadOnly: Boolean,
    val wordWrap: Boolean = true,
    val useCrlf: Boolean = false,
    val isNewUnsaved: Boolean = false
) {
    val isDirty: Boolean get() = isNewUnsaved || content != originalContent
}

@Immutable
data class VideoLibraryItem(
    val node: FileNode,
    val folderName: String,
    val durationMillis: Long,
    val width: Int = 0,
    val height: Int = 0,
    val mimeType: String = "video/*"
)

sealed interface ViewerTarget {
    data class ImageGallery(val initialIndex: Int, val items: List<FileNode>) : ViewerTarget
    data class VideoPlayer(
        val node: FileNode,
        val playlist: List<FileNode> = listOf(node),
        val initialIndex: Int = 0
    ) : ViewerTarget
    data class AudioPlayer(
        val initialIndex: Int,
        val items: List<FileNode>,
        val startShuffled: Boolean = false,
        val playlistLabel: String = ""
    ) : ViewerTarget
    data class TextEditor(val node: FileNode, val content: String, val isReadOnly: Boolean) : ViewerTarget
    data class HexEditor(val node: FileNode, val isReadOnly: Boolean) : ViewerTarget
    data class PdfViewer(val node: FileNode) : ViewerTarget
    data class EbookReader(val node: FileNode, val initialPage: Int = -1) : ViewerTarget
    data class ArchiveInspector(
        val node: FileNode,
        val entries: List<ArchiveEntryInfo>,
        val details: com.example.data.archive.ArchiveDetails? = null,
        val password: String = ""
    ) : ViewerTarget
    data class PropertiesSheet(val info: FilePropertiesInfo) : ViewerTarget
}

enum class IncomingShareMode(val label: String) {
    CHOOSER("Choose Action"),
    ARCHIVE("Archive with PaneVault"),
    SAVE_TO_STORAGE("Save to Storage"),
    MUSIC_PLAYER("Open via Music Player"),
    VIDEO_PLAYER("Open via Video Player"),
    DOCUMENTS_READER("Read in Documents")
}

@Immutable
data class IncomingShareRequest(
    val uris: List<android.net.Uri>,
    val mode: IncomingShareMode,
    val sharedText: String = "",
    val mimeType: String = "*/*"
)

@Immutable
data class IncomingProcessTextRequest(
    val text: String,
    val readOnly: Boolean = true
)

@Immutable
data class TransferProgress(
    val title: String,
    val currentFile: String,
    val completed: Int,
    val total: Int,
    val bytesProcessed: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val elapsedMillis: Long = 0L,
    val etaMillis: Long? = null,
    val isScanning: Boolean = false,
    val isIndeterminate: Boolean = false,
    val isExactEta: Boolean = false,
    val canCancel: Boolean = true,
    val isPaused: Boolean = false,
    val canPause: Boolean = true,
    val operationKind: String = "Operation"
)

data class TransferPlan(
    val totalFiles: Int,
    val totalBytes: Long
)

@Immutable
data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val rootModeEnabled: Boolean = false,
    val showHiddenFiles: Boolean = true,
    val layoutMode: LayoutMode = LayoutMode.SPLIT_VERTICAL,
    val splitRatio: Float = 0.5f,
    val safBookmarks: List<Pair<String, String>> = emptyList(),
    val eqEnabled: Boolean = true,
    val eqPreset: String = "Flat",
    val eqPreampDb: Float = 0f,
    val eqBandsDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
    val crossfadeSeconds: Int = 5,
    val lyricsFontSizeSp: Float = 16f,
    val subtitleFontScale: Float = 1.0f,
    val activeCustomThemeId: String = "",
    val activeUiFontId: String = "",
    val activeMonoFontId: String = "",
    val uiFontScale: Float = 1.0f,
    val fileListFontScale: Float = 1.0f,
    val hideBottomActionBar: Boolean = false,
    val showTopQuickActions: Boolean = true,
    val showMiniPlayerBar: Boolean = true,
    val showPaneFooter: Boolean = true,
    val showPathBar: Boolean = true,
    val showFuturisticHud: Boolean = true,
    val keepVideoScreenOn: Boolean = true,
    val autoBackgroundMediaScan: Boolean = true,
    val confirmDelete: Boolean = true,
    val showVideoLauncherShortcut: Boolean = false,
    val showMusicLauncherShortcut: Boolean = false,
    val showValhallaLauncherShortcut: Boolean = false,
    val showSpFlashLauncherShortcut: Boolean = false,
    val showImagerLauncherShortcut: Boolean = false,
    val showSimulationTestKits: Boolean = true,
    val promptAdminFullName: String = "Chinoso Caleb Amechi",
    val subtitleBgStyle: String = "GLASSY_DARK",
    val subtitleTextColor: String = "WHITE",
    val hasCompletedIntroTour: Boolean = false,
    // Per-feature master switches
    val featureDualPaneEnabled: Boolean = true,
    val featureFolderTabsEnabled: Boolean = true,
    val featureBookmarksEnabled: Boolean = true,
    val featureRecycleBinEnabled: Boolean = true,
    val featureDragAndDropEnabled: Boolean = true,
    val featureDesktopShortcutsEnabled: Boolean = true,
    val featureCommandPaletteEnabled: Boolean = true,
    val featureInlineArchiveBrowseEnabled: Boolean = true,
    val featureArchiveStudioEnabled: Boolean = true,
    val featureDiskMapEnabled: Boolean = true,
    val featureAdvancedSearchEnabled: Boolean = true,
    val featureDuplicateFinderEnabled: Boolean = true,
    val featureHexEditorEnabled: Boolean = true,
    val featureTextEditorEnabled: Boolean = true,
    val featurePdfViewerEnabled: Boolean = true,
    val featurePropertiesHashesEnabled: Boolean = true,
    val featureMusicLibraryEnabled: Boolean = true,
    val featureVideoLibraryEnabled: Boolean = true,
    val featureImageGalleryEnabled: Boolean = true,
    val featureAppManagerEnabled: Boolean = true,
    val featureAddonsEnabled: Boolean = true,
    val featureRemoteStorageEnabled: Boolean = true,
    val featureBackgroundOpsServiceEnabled: Boolean = true,
    val featureOperationQueueEnabled: Boolean = true,
    val featureThemeStudioEnabled: Boolean = true,
    val featureInlineTelemetryEnabled: Boolean = true,
    // User-operable plain-text logging preferences
    val loggingEnabled: Boolean = true,
    val loggingPersistToFile: Boolean = true,
    val loggingMinLevel: String = "DEBUG",
    val loggingMaxFileSizeKb: Int = 2048,
    val loggingCaptureStackTraces: Boolean = true,
    val loggingCaptureCrashes: Boolean = true,
    val operatingMode: PaneVaultMode = PaneVaultMode.EVERYDAY
)
