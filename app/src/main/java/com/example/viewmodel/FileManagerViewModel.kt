package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import com.example.data.AdvancedSearchCriteria
import com.example.data.AdvancedSearchProgress
import com.example.data.AppPreferences
import com.example.data.BackendType
import com.example.data.BreadcrumbSegment
import com.example.data.ContextMenuRequest
import com.example.data.DiskMapAnalysis
import com.example.data.DuplicateFinderEngine
import com.example.data.DuplicateProgress
import com.example.data.DuplicateScanReport
import com.example.data.FileCategory
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.FileSystemRepository
import com.example.data.HistoryEntry
import com.example.data.LayoutMode
import com.example.data.OpenAsMode
import com.example.data.PaneId
import com.example.data.PaneState
import com.example.data.PaneViewMode
import com.example.data.PreferencesRepository
import com.example.data.RootAvailability
import com.example.data.RootShellManager
import com.example.data.RootStatus
import com.example.data.SortBy
import com.example.data.SortOrder
import com.example.data.StorageLocation
import com.example.data.ThemeMode
import com.example.data.TransferProgress
import com.example.data.TreeRow
import com.example.data.ViewerTarget
import com.example.data.WorkspaceToolsEngine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import com.example.data.addons.AddonAction
import com.example.data.addons.AddonExecutionResult
import com.example.data.addons.AddonExecutor
import com.example.data.addons.AddonPackage
import com.example.data.addons.AddonRepository
import com.example.data.addons.RenamePreviewItem
import com.example.data.theme.CustomThemeSpec
import com.example.data.theme.FontRepository
import com.example.data.theme.InstalledFontInfo
import com.example.data.theme.ThemeRepository
import com.example.data.media.AudioPlaybackController
import com.example.data.media.AudioPlaybackState
import com.example.data.media.MediaMetadataRepository
import com.example.data.media.MediaPlaylist
import com.example.data.media.MediaPlaylistKind
import com.example.data.media.MediaPlaylistRepository
import com.example.data.media.MediaTagData
import com.example.data.media.MusicSortBy
import com.example.data.media.MusicTrackItem
import com.example.data.media.NowPlayingSnapshot
import com.example.data.ClipboardState
import com.example.data.EditorTab
import com.example.data.VideoLibraryItem
import com.example.data.apk.AppPackageRepository
import com.example.data.apk.InstalledAppInfo
import com.example.data.apk.PackageInspectResult
import com.example.data.archive.ArchiveCreateOptions
import com.example.data.archive.ArchiveFormat
import com.example.data.archive.ArchiveIntegrityReport
import com.example.data.archive.ArchiveRepairReport
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

enum class DuplicateSelectionMode {
    KEEP_OLDEST, KEEP_NEWEST, KEEP_SHORTEST_PATH, CLEAR
}

sealed interface UiEvent {
    data class Snackbar(val message: String, val isError: Boolean = false) : UiEvent
    data class LaunchIntent(val intent: Intent, val chooserTitle: String) : UiEvent
}

class FileManagerViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = PreferencesRepository(application.applicationContext)
    private val rootShell = RootShellManager()
    val repository = FileSystemRepository(application.applicationContext, rootShell)
    val mediaMetadata = MediaMetadataRepository(application.applicationContext)
    val playlistRepository = MediaPlaylistRepository(application.applicationContext)
    val addonRepository = AddonRepository(application.applicationContext)
    val addonExecutor = AddonExecutor(addonRepository, repository, mediaMetadata)
    val themeRepository = ThemeRepository(application.applicationContext)
    val fontRepository = FontRepository(application.applicationContext)
    val appPackageRepository = AppPackageRepository(application.applicationContext, rootShell)

    val preferences: StateFlow<AppPreferences> = prefsRepo.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppPreferences()
    )

    private val _allFilesAccessGranted = MutableStateFlow(repository.isAllFilesAccessGranted())
    val allFilesAccessGranted: StateFlow<Boolean> = _allFilesAccessGranted.asStateFlow()

    private val _activePaneId = MutableStateFlow(PaneId.LEFT)
    val activePaneId: StateFlow<PaneId> = _activePaneId.asStateFlow()

    private val _leftPane = MutableStateFlow(PaneState(id = PaneId.LEFT, viewMode = PaneViewMode.TREE))
    val leftPane: StateFlow<PaneState> = _leftPane.asStateFlow()

    private val _rightPane = MutableStateFlow(PaneState(id = PaneId.RIGHT, viewMode = PaneViewMode.TREE))
    val rightPane: StateFlow<PaneState> = _rightPane.asStateFlow()

    private val _rootStatus = MutableStateFlow(RootStatus())
    val rootStatus: StateFlow<RootStatus> = _rootStatus.asStateFlow()

    private val _viewerTarget = MutableStateFlow<ViewerTarget?>(null)
    val viewerTarget: StateFlow<ViewerTarget?> = _viewerTarget.asStateFlow()

    private val _transferProgress = MutableStateFlow<TransferProgress?>(null)
    val transferProgress: StateFlow<TransferProgress?> = _transferProgress.asStateFlow()

    private val _activeTrackTags = MutableStateFlow<MediaTagData?>(null)
    val activeTrackTags: StateFlow<MediaTagData?> = _activeTrackTags.asStateFlow()

    private val _editingMetadata = MutableStateFlow<Pair<FileNode, MediaTagData>?>(null)
    val editingMetadata: StateFlow<Pair<FileNode, MediaTagData>?> = _editingMetadata.asStateFlow()

    private val _editingMetadataLyricsMode = MutableStateFlow(false)
    val editingMetadataLyricsMode: StateFlow<Boolean> = _editingMetadataLyricsMode.asStateFlow()

    private val _showMusicLibrary = MutableStateFlow(false)
    val showMusicLibrary: StateFlow<Boolean> = _showMusicLibrary.asStateFlow()

    private val _musicTracks = MutableStateFlow<List<MusicTrackItem>>(emptyList())
    val musicTracks: StateFlow<List<MusicTrackItem>> = _musicTracks.asStateFlow()

    private val _musicLoading = MutableStateFlow(false)
    val musicLoading: StateFlow<Boolean> = _musicLoading.asStateFlow()

    private val _musicSortBy = MutableStateFlow(MusicSortBy.TITLE)
    val musicSortBy: StateFlow<MusicSortBy> = _musicSortBy.asStateFlow()

    private val _musicAscending = MutableStateFlow(true)
    val musicAscending: StateFlow<Boolean> = _musicAscending.asStateFlow()

    private val _musicOfflineOnly = MutableStateFlow(false)
    val musicOfflineOnly: StateFlow<Boolean> = _musicOfflineOnly.asStateFlow()

    private val _audioPlaylists = MutableStateFlow<List<MediaPlaylist>>(emptyList())
    val audioPlaylists: StateFlow<List<MediaPlaylist>> = _audioPlaylists.asStateFlow()

    private val _videoPlaylists = MutableStateFlow<List<MediaPlaylist>>(emptyList())
    val videoPlaylists: StateFlow<List<MediaPlaylist>> = _videoPlaylists.asStateFlow()

    private val _favoriteIds = MutableStateFlow<Set<String>>(emptySet())
    val favoriteIds: StateFlow<Set<String>> = _favoriteIds.asStateFlow()

    val audioPlaybackState: StateFlow<AudioPlaybackState> = AudioPlaybackController.state

    private val _nowPlaying = MutableStateFlow<NowPlayingSnapshot?>(null)
    val nowPlaying: StateFlow<NowPlayingSnapshot?> = _nowPlaying.asStateFlow()

    private val _addons = MutableStateFlow<List<AddonPackage>>(emptyList())
    val addons: StateFlow<List<AddonPackage>> = _addons.asStateFlow()

    private val _showAddonManager = MutableStateFlow(false)
    val showAddonManager: StateFlow<Boolean> = _showAddonManager.asStateFlow()

    private val _pendingAddonInput = MutableStateFlow<Pair<AddonPackage, AddonAction>?>(null)
    val pendingAddonInput: StateFlow<Pair<AddonPackage, AddonAction>?> = _pendingAddonInput.asStateFlow()

    private val _addonResult = MutableStateFlow<AddonExecutionResult?>(null)
    val addonResult: StateFlow<AddonExecutionResult?> = _addonResult.asStateFlow()

    private val _installedThemes = MutableStateFlow<List<CustomThemeSpec>>(emptyList())
    val installedThemes: StateFlow<List<CustomThemeSpec>> = _installedThemes.asStateFlow()

    private val _showThemeStudio = MutableStateFlow(false)
    val showThemeStudio: StateFlow<Boolean> = _showThemeStudio.asStateFlow()

    private val _installedFonts = MutableStateFlow<List<InstalledFontInfo>>(emptyList())
    val installedFonts: StateFlow<List<InstalledFontInfo>> = _installedFonts.asStateFlow()

    private val _archiveIntegrityReport = MutableStateFlow<ArchiveIntegrityReport?>(null)
    val archiveIntegrityReport: StateFlow<ArchiveIntegrityReport?> = _archiveIntegrityReport.asStateFlow()

    private val _archiveRepairReport = MutableStateFlow<ArchiveRepairReport?>(null)
    val archiveRepairReport: StateFlow<ArchiveRepairReport?> = _archiveRepairReport.asStateFlow()

    private val _archiveBusy = MutableStateFlow(false)
    val archiveBusy: StateFlow<Boolean> = _archiveBusy.asStateFlow()

    private val _storageRefreshTick = MutableStateFlow(0)

    private val _showVideoLibrary = MutableStateFlow(false)
    val showVideoLibrary: StateFlow<Boolean> = _showVideoLibrary.asStateFlow()

    private val _videoItems = MutableStateFlow<List<VideoLibraryItem>>(emptyList())
    val videoItems: StateFlow<List<VideoLibraryItem>> = _videoItems.asStateFlow()

    private val _videoLoading = MutableStateFlow(false)
    val videoLoading: StateFlow<Boolean> = _videoLoading.asStateFlow()

    private val _showAppManager = MutableStateFlow(false)
    val showAppManager: StateFlow<Boolean> = _showAppManager.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _appsLoading = MutableStateFlow(false)
    val appsLoading: StateFlow<Boolean> = _appsLoading.asStateFlow()

    private val _inspectingPackage = MutableStateFlow<PackageInspectResult?>(null)
    val inspectingPackage: StateFlow<PackageInspectResult?> = _inspectingPackage.asStateFlow()

    private val _contextMenuTarget = MutableStateFlow<ContextMenuRequest?>(null)
    val contextMenuTarget: StateFlow<ContextMenuRequest?> = _contextMenuTarget.asStateFlow()

    private val _showDiskMap = MutableStateFlow(false)
    val showDiskMap: StateFlow<Boolean> = _showDiskMap.asStateFlow()

    private val _diskMapLoading = MutableStateFlow(false)
    val diskMapLoading: StateFlow<Boolean> = _diskMapLoading.asStateFlow()

    private val _diskMapAnalysis = MutableStateFlow<DiskMapAnalysis?>(null)
    val diskMapAnalysis: StateFlow<DiskMapAnalysis?> = _diskMapAnalysis.asStateFlow()

    private val _diskMapStatus = MutableStateFlow("")
    val diskMapStatus: StateFlow<String> = _diskMapStatus.asStateFlow()

    private val _showAdvancedSearch = MutableStateFlow(false)
    val showAdvancedSearch: StateFlow<Boolean> = _showAdvancedSearch.asStateFlow()

    private val _advSearchRunning = MutableStateFlow(false)
    val advSearchRunning: StateFlow<Boolean> = _advSearchRunning.asStateFlow()

    private val _advSearchProgress = MutableStateFlow<AdvancedSearchProgress?>(null)
    val advSearchProgress: StateFlow<AdvancedSearchProgress?> = _advSearchProgress.asStateFlow()

    private val _advSearchResults = MutableStateFlow<List<FileNode>>(emptyList())
    val advSearchResults: StateFlow<List<FileNode>> = _advSearchResults.asStateFlow()

    private val _showDuplicateFinder = MutableStateFlow(false)
    val showDuplicateFinder: StateFlow<Boolean> = _showDuplicateFinder.asStateFlow()

    private val _dupRunning = MutableStateFlow(false)
    val dupRunning: StateFlow<Boolean> = _dupRunning.asStateFlow()

    private val _dupProgress = MutableStateFlow<DuplicateProgress?>(null)
    val dupProgress: StateFlow<DuplicateProgress?> = _dupProgress.asStateFlow()

    private val _dupReport = MutableStateFlow<DuplicateScanReport?>(null)
    val dupReport: StateFlow<DuplicateScanReport?> = _dupReport.asStateFlow()

    private val _dupSelectedPaths = MutableStateFlow<Set<String>>(emptySet())
    val dupSelectedPaths: StateFlow<Set<String>> = _dupSelectedPaths.asStateFlow()

    private val _clipboard = MutableStateFlow<ClipboardState?>(null)
    val clipboard: StateFlow<ClipboardState?> = _clipboard.asStateFlow()

    private val _editorTabs = MutableStateFlow<List<EditorTab>>(emptyList())
    val editorTabs: StateFlow<List<EditorTab>> = _editorTabs.asStateFlow()

    private val _activeEditorTabId = MutableStateFlow<String?>(null)
    val activeEditorTabId: StateFlow<String?> = _activeEditorTabId.asStateFlow()

    val activeCustomTheme: StateFlow<CustomThemeSpec?> = combine(
        preferences,
        _installedThemes
    ) { prefs, list ->
        val id = prefs.activeCustomThemeId
        if (id.isBlank()) null else list.firstOrNull { it.id == id }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = null
    )

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 16)
    val events = _events.asSharedFlow()

    // Per-pane cached children for instant inline X-plore tree expansion & refresh
    private val leftChildrenCache = mutableMapOf<String, List<FileNode>>()
    private val rightChildrenCache = mutableMapOf<String, List<FileNode>>()
    private val leftErrors = mutableMapOf<String, String>()
    private val rightErrors = mutableMapOf<String, String>()
    // Raw unfiltered cache for flat LIST/GRID mode so typing in search is 0ms in-memory!
    private val leftFlatRawCache = mutableListOf<FileNode>()
    private val rightFlatRawCache = mutableListOf<FileNode>()

    private var leftLoadJob: Job? = null
    private var rightLoadJob: Job? = null
    private var leftTreeRebuildJob: Job? = null
    private var rightTreeRebuildJob: Job? = null
    private var transferJob: Job? = null
    private var diskMapJob: Job? = null
    private var advSearchJob: Job? = null
    private var duplicateScanJob: Job? = null

    val storageLocations: StateFlow<List<StorageLocation>> = combine(
        preferences,
        _rootStatus,
        _allFilesAccessGranted,
        _storageRefreshTick
    ) { prefs, root, _, _ ->
        repository.buildStorageLocations(
            safBookmarks = prefs.safBookmarks,
            rootGranted = prefs.rootModeEnabled && root.availability == RootAvailability.GRANTED
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    init {
        viewModelScope.launch {
            repository.ensureStarterWorkspace()
            addonRepository.ensureStarterAddonsAndReadme()
            _addons.value = addonRepository.loadInstalledAddons()
            themeRepository.ensureStarterThemes()
            _installedThemes.value = themeRepository.loadInstalledThemes()
            _installedFonts.value = fontRepository.loadInstalledFonts()
            _audioPlaylists.value = playlistRepository.loadPlaylists(MediaPlaylistKind.AUDIO)
            _videoPlaylists.value = playlistRepository.loadPlaylists(MediaPlaylistKind.VIDEO)
            _favoriteIds.value = playlistRepository.loadFavoriteIds()
            AudioPlaybackController.nodeMaterializer = { node ->
                repository.materializeLocalCacheFile(node, effectiveRootEnabled())
            }
            AudioPlaybackController.metadataReader = { node ->
                mediaMetadata.readMetadata(node)
            }
            val status = rootShell.checkAvailability()
            _rootStatus.value = status
            val currentPrefs = prefsRepo.preferencesFlow.first()
            if (currentPrefs.rootModeEnabled && status.availability != RootAvailability.AVAILABLE) {
                prefsRepo.setRootModeEnabled(false)
            }

            // Pane A opens with Workspace expanded in X-plore tree; Pane B opens with Media expanded!
            val locs = repository.buildStorageLocations(
                safBookmarks = currentPrefs.safBookmarks,
                rootGranted = currentPrefs.rootModeEnabled && status.availability == RootAvailability.GRANTED
            )
            val workspaceNode = locs.firstOrNull { it.id == "app_workspace" }?.toDriveNode()
            val mediaNode = locs.firstOrNull { it.id == "app_media" }?.toDriveNode()

            _leftPane.update {
                it.copy(
                    currentPath = repository.workspaceDir.absolutePath,
                    currentLabel = "Workspace",
                    backend = BackendType.LOCAL,
                    focusedDirKey = workspaceNode?.id,
                    expandedKeys = setOfNotNull(workspaceNode?.id),
                    breadcrumbs = buildBreadcrumbs(repository.workspaceDir.absolutePath, null, "Workspace", BackendType.LOCAL)
                )
            }
            _rightPane.update {
                it.copy(
                    currentPath = repository.mediaDir.absolutePath,
                    currentLabel = "Media",
                    backend = BackendType.LOCAL,
                    focusedDirKey = mediaNode?.id,
                    expandedKeys = setOfNotNull(mediaNode?.id),
                    breadcrumbs = buildBreadcrumbs(repository.mediaDir.absolutePath, null, "Media", BackendType.LOCAL)
                )
            }

            // Rebuild initial tree skeletons and asynchronously load expanded drive roots
            rebuildTree(PaneId.LEFT, locs)
            rebuildTree(PaneId.RIGHT, locs)
            workspaceNode?.let { fetchTreeChildren(PaneId.LEFT, it, locs) }
            mediaNode?.let { fetchTreeChildren(PaneId.RIGHT, it, locs) }

            // Background full-storage media scan (music & videos)
            if (currentPrefs.autoBackgroundMediaScan) {
                autoScanMediaBackground()
            }
        }
        // Start USB OTG & external SD hotplug monitoring
        repository.storageMonitor.start()
        viewModelScope.launch {
            repository.storageMonitor.events.collect { ev ->
                _storageRefreshTick.update { it + 1 }
                val locs = currentLocations()
                rebuildTree(PaneId.LEFT, locs)
                rebuildTree(PaneId.RIGHT, locs)
                val label = when {
                    ev.action.contains("MOUNTED") -> "External storage connected"
                    ev.action.contains("ATTACHED") -> "USB storage device attached"
                    ev.action.contains("REMOVED") || ev.action.contains("EJECT") || ev.action.contains("DETACHED") ->
                        "External storage disconnected"
                    else -> "Storage volumes updated"
                }
                _events.tryEmit(UiEvent.Snackbar(label))
            }
        }
        // Keep nowPlaying snapshot continuously mirrored from the background audio service
        viewModelScope.launch {
            AudioPlaybackController.state.collect { state ->
                _nowPlaying.value = state.toNowPlayingSnapshot()
            }
        }
    }

    override fun onCleared() {
        repository.storageMonitor.stop()
        super.onCleared()
    }

    private fun paneFlow(id: PaneId): MutableStateFlow<PaneState> =
        if (id == PaneId.LEFT) _leftPane else _rightPane

    private fun childrenCache(id: PaneId): MutableMap<String, List<FileNode>> =
        if (id == PaneId.LEFT) leftChildrenCache else rightChildrenCache

    private fun errorCache(id: PaneId): MutableMap<String, String> =
        if (id == PaneId.LEFT) leftErrors else rightErrors

    private fun flatRawCache(id: PaneId): MutableList<FileNode> =
        if (id == PaneId.LEFT) leftFlatRawCache else rightFlatRawCache

    private fun setLoadJob(id: PaneId, job: Job?) {
        if (id == PaneId.LEFT) {
            leftLoadJob?.cancel()
            leftLoadJob = job
        } else {
            rightLoadJob?.cancel()
            rightLoadJob = job
        }
    }

    private fun currentLocations(): List<StorageLocation> = repository.buildStorageLocations(
        safBookmarks = preferences.value.safBookmarks,
        rootGranted = effectiveRootEnabled()
    )

    private fun StorageLocation.toDriveNode(): FileNode = FileNode(
        id = "drive:$id",
        name = label,
        path = path,
        uri = uri,
        isDirectory = true,
        sizeBytes = 0L,
        lastModifiedMillis = 0L,
        mimeType = "inode/directory",
        extension = "",
        category = FileCategory.FOLDER,
        permissions = if (backend == BackendType.ROOT) "drwx" else "drw-",
        owner = if (backend == BackendType.ROOT) "root" else "app",
        isHidden = false,
        isReadable = true,
        isWritable = backend != BackendType.LOCAL || path != "/",
        backend = backend
    )

    fun getPane(id: PaneId): PaneState = paneFlow(id).value
    fun getActivePane(): PaneState = getPane(_activePaneId.value)
    fun getOppositePane(): PaneState = getPane(_activePaneId.value.opposite())

    fun setActivePane(id: PaneId) {
        _activePaneId.value = id
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            prefsRepo.setActiveCustomThemeId("")
            prefsRepo.setThemeMode(mode)
        }
    }

    fun toggleQuickDarkLight(currentlyDark: Boolean) {
        setThemeMode(if (currentlyDark) ThemeMode.LIGHT else ThemeMode.DARK)
    }

    fun setLayoutMode(mode: LayoutMode) {
        viewModelScope.launch { prefsRepo.setLayoutMode(mode) }
    }

    fun cycleLayoutMode() {
        val next = when (preferences.value.layoutMode) {
            LayoutMode.SPLIT_VERTICAL -> LayoutMode.SPLIT_HORIZONTAL
            LayoutMode.SPLIT_HORIZONTAL -> LayoutMode.SINGLE_EXPANDED
            LayoutMode.SINGLE_EXPANDED -> LayoutMode.SPLIT_VERTICAL
        }
        setLayoutMode(next)
    }

    fun updateSplitRatio(ratio: Float) {
        viewModelScope.launch { prefsRepo.setSplitRatio(ratio) }
    }

    fun setShowHiddenFiles(show: Boolean) {
        viewModelScope.launch {
            prefsRepo.setShowHiddenFiles(show)
            val locs = currentLocations()
            rebuildTree(PaneId.LEFT, locs)
            rebuildTree(PaneId.RIGHT, locs)
            if (_leftPane.value.viewMode != PaneViewMode.TREE) refreshFlatPane(PaneId.LEFT)
            if (_rightPane.value.viewMode != PaneViewMode.TREE) refreshFlatPane(PaneId.RIGHT)
        }
    }

    fun toggleRootMode(enable: Boolean) {
        viewModelScope.launch {
            if (!enable) {
                prefsRepo.setRootModeEnabled(false)
                _rootStatus.value = rootShell.checkAvailability()
                _events.tryEmit(UiEvent.Snackbar("Root Mode disabled — standard privileges active"))
                refreshBoth()
                return@launch
            }
            _rootStatus.update { it.copy(availability = RootAvailability.CHECKING, message = "Requesting superuser access…") }
            val result = rootShell.requestRootAccess()
            _rootStatus.value = result
            if (result.availability == RootAvailability.GRANTED) {
                prefsRepo.setRootModeEnabled(true)
                _events.tryEmit(UiEvent.Snackbar("Root privileges granted (${result.identityOutput})"))
                refreshBoth()
            } else {
                prefsRepo.setRootModeEnabled(false)
                _events.tryEmit(UiEvent.Snackbar(result.message, isError = true))
            }
        }
    }

    private fun effectiveRootEnabled(): Boolean =
        preferences.value.rootModeEnabled && _rootStatus.value.availability == RootAvailability.GRANTED

    private fun isExpandableArchiveNode(node: FileNode): Boolean =
        !node.isDirectory && !node.isVirtualArchiveEntry && (
            node.category == FileCategory.ARCHIVE ||
                node.extension.lowercase(Locale.ROOT) in setOf("apkm", "xapk", "apks", "apk")
            )

    /**
     * Expands or collapses a drive, folder, or archive container inline inside the tree view,
     * and sets that folder as the pane's active target path for Copy/Move/New operations.
     */
    fun toggleTreeExpand(paneId: PaneId, row: TreeRow) {
        _activePaneId.value = paneId
        val flow = paneFlow(paneId)
        val node = row.node
        val isCurrentlyExpanded = row.key in flow.value.expandedKeys
        val locs = currentLocations()

        // Update the active folder target so Create / Copy / Paste also work inside expanded archives!
        if (!node.isVirtualArchiveEntry && !isExpandableArchiveNode(node)) {
            val targetSafTree = if (node.backend == BackendType.SAF) row.safTreeUri ?: node.uri else null
            flow.update { state ->
                val nextExpanded = if (isCurrentlyExpanded) state.expandedKeys - row.key else state.expandedKeys + row.key
                state.copy(
                    expandedKeys = nextExpanded,
                    focusedDirKey = row.key,
                    currentPath = node.path,
                    currentUri = node.uri,
                    currentLabel = node.name,
                    backend = node.backend,
                    safTreeUri = targetSafTree,
                    breadcrumbs = buildBreadcrumbs(node.path, node.uri, node.name, node.backend)
                )
            }
        } else {
            val targetVirtualPath = if (isExpandableArchiveNode(node)) "${node.path}!/" else node.path
            val targetSafTree = if (node.backend == BackendType.SAF) row.safTreeUri ?: node.uri else null
            flow.update { state ->
                val nextExpanded = if (isCurrentlyExpanded) state.expandedKeys - row.key else state.expandedKeys + row.key
                state.copy(
                    expandedKeys = nextExpanded,
                    focusedDirKey = row.key,
                    currentPath = targetVirtualPath,
                    currentUri = node.uri ?: state.currentUri,
                    currentLabel = node.name,
                    backend = node.backend,
                    safTreeUri = targetSafTree ?: state.safTreeUri,
                    breadcrumbs = buildBreadcrumbs(targetVirtualPath, node.uri, node.name, node.backend)
                )
            }
        }

        if (!isCurrentlyExpanded) {
            if (node.isVirtualArchiveEntry) {
                rebuildTree(paneId, locs)
            } else if (isExpandableArchiveNode(node)) {
                fetchArchiveTreeChildren(paneId, node, locs)
            } else {
                fetchTreeChildren(paneId, node, locs)
            }
        } else {
            rebuildTree(paneId, locs)
        }
    }

    fun collapseAllInPane(paneId: PaneId) {
        _activePaneId.value = paneId
        paneFlow(paneId).update { it.copy(expandedKeys = emptySet(), selectedIds = emptySet()) }
        rebuildTree(paneId, currentLocations())
        _events.tryEmit(UiEvent.Snackbar("Collapsed all folders in ${if (paneId == PaneId.LEFT) "Pane A" else "Pane B"}"))
    }

    private fun fetchArchiveTreeChildren(
        paneId: PaneId,
        archiveNode: FileNode,
        locs: List<StorageLocation> = currentLocations()
    ) {
        val flow = paneFlow(paneId)
        val cache = childrenCache(paneId)
        val errs = errorCache(paneId)

        flow.update { it.copy(loadingKeys = it.loadingKeys + archiveNode.id) }
        rebuildTree(paneId, locs)

        viewModelScope.launch(Dispatchers.IO) {
            val res = repository.inspectArchiveDetails(archiveNode, effectiveRootEnabled())
            res.fold(
                onSuccess = { details ->
                    val folderChildren = HashMap<String, MutableList<FileNode>>()
                    val seenFolders = HashSet<String>()
                    val rootKey = archiveNode.id
                    fun keyForParent(parentRel: String): String =
                        if (parentRel.isEmpty()) rootKey else "archdir:${archiveNode.path}|$parentRel"

                    fun ensureFolderChain(relDir: String) {
                        if (relDir.isEmpty()) return
                        val parts = relDir.split('/').filter { it.isNotEmpty() }
                        var accum = ""
                        for (part in parts) {
                            val parent = accum
                            accum = if (accum.isEmpty()) part else "$accum/$part"
                            if (seenFolders.add(accum)) {
                                val fNode = FileNode(
                                    id = "archdir:${archiveNode.path}|$accum",
                                    name = part,
                                    path = "${archiveNode.path}!/$accum",
                                    isDirectory = true,
                                    sizeBytes = 0L,
                                    lastModifiedMillis = archiveNode.lastModifiedMillis,
                                    mimeType = "inode/directory",
                                    extension = "",
                                    category = FileCategory.FOLDER,
                                    isReadable = true,
                                    isWritable = true,
                                    backend = archiveNode.backend,
                                    archiveContainerPath = archiveNode.path,
                                    archiveEntryPath = accum,
                                    uri = archiveNode.uri
                                )
                                folderChildren.getOrPut(keyForParent(parent)) { mutableListOf() }.add(fNode)
                            }
                        }
                    }

                    for (entry in details.entries) {
                        val cleaned = entry.name.replace('\\', '/').trim('/')
                        if (cleaned.isEmpty()) continue
                        if (entry.isDirectory) {
                            ensureFolderChain(cleaned)
                        } else {
                            val parentRel = cleaned.substringBeforeLast('/', "")
                            if (parentRel.isNotEmpty()) ensureFolderChain(parentRel)
                            val fName = cleaned.substringAfterLast('/')
                            val ext = fName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                            val fileNode = FileNode(
                                id = "archfile:${archiveNode.path}|$cleaned",
                                name = fName,
                                path = "${archiveNode.path}!/$cleaned",
                                uri = archiveNode.uri,
                                isDirectory = false,
                                sizeBytes = entry.sizeBytes,
                                lastModifiedMillis = entry.modifiedMillis,
                                mimeType = FileClassifier.mimeTypeForExtension(ext),
                                extension = ext,
                                category = FileClassifier.classifyExtension(ext),
                                isReadable = true,
                                isWritable = true,
                                backend = archiveNode.backend,
                                archiveContainerPath = archiveNode.path,
                                archiveEntryPath = cleaned
                            )
                            folderChildren.getOrPut(keyForParent(parentRel)) { mutableListOf() }.add(fileNode)
                        }
                    }
                    cache[rootKey] = folderChildren[rootKey].orEmpty()
                    folderChildren.forEach { (k, list) -> cache[k] = list }
                    errs.remove(archiveNode.id)
                },
                onFailure = { error ->
                    cache[archiveNode.id] = emptyList()
                    errs[archiveNode.id] = error.message ?: "Could not inspect archive"
                }
            )
            flow.update { it.copy(loadingKeys = it.loadingKeys - archiveNode.id) }
            rebuildTree(paneId, currentLocations())
        }
    }

    private fun fetchTreeChildren(
        paneId: PaneId,
        node: FileNode,
        locs: List<StorageLocation> = currentLocations()
    ) {
        val flow = paneFlow(paneId)
        val cache = childrenCache(paneId)
        val errs = errorCache(paneId)

        flow.update { it.copy(loadingKeys = it.loadingKeys + node.id) }
        rebuildTree(paneId, locs)

        viewModelScope.launch {
            val res = repository.listDirectory(
                path = node.path,
                uri = node.uri,
                backend = node.backend,
                rootEnabled = effectiveRootEnabled()
            )
            res.fold(
                onSuccess = { children ->
                    cache[node.id] = children
                    errs.remove(node.id)
                },
                onFailure = { error ->
                    cache[node.id] = emptyList()
                    errs[node.id] = error.message ?: "Access denied"
                }
            )
            flow.update { it.copy(loadingKeys = it.loadingKeys - node.id) }
            rebuildTree(paneId, currentLocations())
        }
    }

    private fun rebuildTree(paneId: PaneId, locations: List<StorageLocation>) {
        val prevJob = if (paneId == PaneId.LEFT) leftTreeRebuildJob else rightTreeRebuildJob
        prevJob?.cancel()
        val state = paneFlow(paneId).value
        // Snapshot caches cleanly before hopping to Default dispatcher
        val cacheSnapshot = childrenCache(paneId).toMap()
        val errsSnapshot = errorCache(paneId).toMap()
        val showHidden = preferences.value.showHiddenFiles
        val query = state.searchQuery.trim()
        val expandedKeys = state.expandedKeys
        val loadingKeys = state.loadingKeys
        val sortBy = state.sortBy
        val sortOrder = state.sortOrder

        val job = viewModelScope.launch(Dispatchers.Default) {
            val rows = ArrayList<TreeRow>(locations.size + expandedKeys.size * 8)
            val flatVisibleFiles = ArrayList<FileNode>(expandedKeys.size * 8)

            fun appendChildren(
                parentKey: String,
                parentDepth: Int,
                ancestorContinues: List<Boolean>,
                safTreeUri: Uri?
            ) {
                val raw = cacheSnapshot[parentKey].orEmpty()
                val baseSorted = applyFilterAndSort(
                    items = raw,
                    query = "",
                    sortBy = sortBy,
                    sortOrder = sortOrder,
                    showHidden = showHidden
                )
                // When searching, keep folders/archives that are already expanded so matches inside stay visible
                val visibleItems = if (query.isBlank()) {
                    baseSorted
                } else {
                    baseSorted.filter { child ->
                        child.name.contains(query, ignoreCase = true) ||
                            ((child.isDirectory || isExpandableArchiveNode(child)) && child.id in expandedKeys)
                    }
                }

                visibleItems.forEachIndexed { idx, child ->
                    val isLast = idx == visibleItems.lastIndex
                    val isArch = isExpandableArchiveNode(child)
                    val canExpand = child.isDirectory || isArch
                    val isExpanded = canExpand && child.id in expandedKeys
                    val isLoading = child.id in loadingKeys
                    rows.add(
                        TreeRow(
                            key = child.id,
                            node = child,
                            depth = parentDepth + 1,
                            isDriveRoot = false,
                            isExpanded = isExpanded,
                            isLoading = isLoading,
                            isLastChild = isLast,
                            ancestorContinues = ancestorContinues,
                            parentKey = parentKey,
                            safTreeUri = if (child.backend == BackendType.SAF) safTreeUri else null,
                            errorText = errsSnapshot[child.id],
                            isArchiveContainer = isArch,
                            isVirtualArchiveEntry = child.isVirtualArchiveEntry
                        )
                    )
                    flatVisibleFiles.add(child)
                    if (isExpanded) {
                        appendChildren(
                            parentKey = child.id,
                            parentDepth = parentDepth + 1,
                            ancestorContinues = ancestorContinues + (!isLast),
                            safTreeUri = if (child.backend == BackendType.SAF) safTreeUri else null
                        )
                    }
                }
            }

            locations.forEachIndexed { idx, loc ->
                val driveNode = loc.toDriveNode()
                val isLastDrive = idx == locations.lastIndex
                val isExpanded = driveNode.id in expandedKeys
                val isLoading = driveNode.id in loadingKeys
                rows.add(
                    TreeRow(
                        key = driveNode.id,
                        node = driveNode,
                        depth = 0,
                        isDriveRoot = true,
                        isExpanded = isExpanded,
                        isLoading = isLoading,
                        isLastChild = isLastDrive,
                        ancestorContinues = emptyList(),
                        freeBytes = loc.freeBytes,
                        totalBytes = loc.totalBytes,
                        safTreeUri = if (loc.backend == BackendType.SAF) loc.uri else null,
                        errorText = errsSnapshot[driveNode.id]
                    )
                )
                if (isExpanded) {
                    appendChildren(
                        parentKey = driveNode.id,
                        parentDepth = 0,
                        ancestorContinues = emptyList(),
                        safTreeUri = if (loc.backend == BackendType.SAF) loc.uri else null
                    )
                }
            }

            paneFlow(paneId).update {
                if (it.viewMode == PaneViewMode.TREE) {
                    it.copy(
                        treeRows = rows,
                        files = flatVisibleFiles,
                        canNavigateUp = it.expandedKeys.isNotEmpty()
                    )
                } else {
                    it.copy(treeRows = rows)
                }
            }
        }
        if (paneId == PaneId.LEFT) leftTreeRebuildJob = job else rightTreeRebuildJob = job
    }

    fun loadDirectory(
        paneId: PaneId,
        path: String,
        uri: Uri?,
        label: String,
        backend: BackendType,
        safTreeUri: Uri? = if (backend == BackendType.SAF) uri else null,
        pushHistory: Boolean = true
    ) {
        val flow = paneFlow(paneId)
        val previous = flow.value
        val newHistory = if (pushHistory && previous.currentPath.isNotBlank()) {
            (previous.historyBackStack + HistoryEntry(
                path = previous.currentPath,
                uri = previous.currentUri,
                label = previous.currentLabel,
                backend = previous.backend,
                safTreeUri = previous.safTreeUri
            )).takeLast(30)
        } else {
            previous.historyBackStack
        }

        flow.update {
            it.copy(
                currentPath = path,
                currentUri = uri,
                currentLabel = label,
                backend = backend,
                safTreeUri = safTreeUri,
                selectedIds = emptySet(),
                isLoading = true,
                errorMessage = null,
                historyBackStack = newHistory,
                breadcrumbs = buildBreadcrumbs(path, uri, label, backend)
            )
        }

        val job = viewModelScope.launch {
            val result = repository.listDirectory(
                path = path,
                uri = uri,
                backend = backend,
                rootEnabled = effectiveRootEnabled()
            )
            result.fold(
                onSuccess = { rawList ->
                    val rawCache = flatRawCache(paneId)
                    rawCache.clear()
                    rawCache.addAll(rawList)
                    val filtered = withContext(Dispatchers.Default) {
                        applyFilterAndSort(
                            items = rawList,
                            query = flow.value.searchQuery,
                            sortBy = flow.value.sortBy,
                            sortOrder = flow.value.sortOrder,
                            showHidden = preferences.value.showHiddenFiles
                        )
                    }
                    val canUp = repository.parseArchiveVirtualPath(path) != null || when (backend) {
                        BackendType.SAF -> newHistory.isNotEmpty()
                        else -> path != "/" && File(path).parent != null
                    }
                    flow.update {
                        it.copy(
                            files = filtered,
                            canNavigateUp = canUp,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { error ->
                    flow.update {
                        it.copy(
                            files = emptyList(),
                            canNavigateUp = path != "/" || newHistory.isNotEmpty(),
                            isLoading = false,
                            errorMessage = error.message ?: "Unable to read directory"
                        )
                    }
                }
            )
        }
        setLoadJob(paneId, job)
    }

    private fun refreshFlatPane(paneId: PaneId) {
        val state = getPane(paneId)
        if (state.currentPath.isBlank()) return
        loadDirectory(
            paneId = paneId,
            path = state.currentPath,
            uri = state.currentUri,
            label = state.currentLabel,
            backend = state.backend,
            safTreeUri = state.safTreeUri,
            pushHistory = false
        )
    }

    private fun buildBreadcrumbs(
        path: String,
        uri: Uri?,
        label: String,
        backend: BackendType
    ): List<BreadcrumbSegment> {
        val archiveVirtual = repository.parseArchiveVirtualPath(path)
        if (archiveVirtual != null) {
            val (containerPath, subPrefix) = archiveVirtual
            val containerName = containerPath.substringAfterLast('/').ifBlank { label }
            val segments = if (backend == BackendType.SAF) {
                mutableListOf(
                    BreadcrumbSegment(
                        label = containerName,
                        path = "$containerPath!/",
                        uri = uri
                    )
                )
            } else {
                buildBreadcrumbs(containerPath, uri, containerName, backend)
                    .dropLast(1)
                    .plus(
                        BreadcrumbSegment(
                            label = containerName,
                            path = "$containerPath!/",
                            uri = uri
                        )
                    )
                    .toMutableList()
            }
            if (subPrefix.isNotEmpty()) {
                var acc = ""
                for (part in subPrefix.split('/').filter { it.isNotEmpty() }) {
                    acc = if (acc.isEmpty()) part else "$acc/$part"
                    segments.add(
                        BreadcrumbSegment(
                            label = part,
                            path = "$containerPath!/$acc",
                            uri = uri
                        )
                    )
                }
            }
            return segments
        }
        if (backend == BackendType.SAF) {
            return listOf(BreadcrumbSegment(label = label, path = path, uri = uri))
        }
        val appFilesPrefix = getApplication<Application>().filesDir.absolutePath
        if (path.startsWith(appFilesPrefix)) {
            val relative = path.removePrefix(appFilesPrefix).trim('/')
            val segments = mutableListOf(BreadcrumbSegment(label = "App", path = appFilesPrefix))
            var current = appFilesPrefix
            if (relative.isNotEmpty()) {
                for (part in relative.split('/')) {
                    current = "$current/$part"
                    segments.add(BreadcrumbSegment(label = part, path = current))
                }
            }
            return segments
        }
        val parts = path.split('/').filter { it.isNotBlank() }
        val list = mutableListOf(BreadcrumbSegment(label = "/", path = "/"))
        var acc = ""
        for (part in parts) {
            acc = "$acc/$part"
            list.add(BreadcrumbSegment(label = part, path = acc))
        }
        return list
    }

    fun navigateUp(paneId: PaneId) {
        val state = getPane(paneId)
        _activePaneId.value = paneId
        if (state.viewMode == PaneViewMode.TREE) {
            collapseAllInPane(paneId)
            return
        }
        val archiveVirtual = repository.parseArchiveVirtualPath(state.currentPath)
        if (archiveVirtual != null) {
            val (containerPath, subPrefix) = archiveVirtual
            if (subPrefix.isNotEmpty()) {
                val parentSub = subPrefix.substringBeforeLast('/', "")
                val nextPath = if (parentSub.isEmpty()) "$containerPath!/" else "$containerPath!/$parentSub"
                val nextLabel = if (parentSub.isEmpty()) containerPath.substringAfterLast('/') else parentSub.substringAfterLast('/')
                loadDirectory(
                    paneId = paneId,
                    path = nextPath,
                    uri = state.currentUri,
                    label = nextLabel,
                    backend = state.backend,
                    safTreeUri = state.safTreeUri,
                    pushHistory = true
                )
                return
            }
            // At archive root -> step out to containing folder
            if (state.backend == BackendType.SAF) {
                val prev = state.historyBackStack.lastOrNull() ?: return
                paneFlow(paneId).update { it.copy(historyBackStack = it.historyBackStack.dropLast(1)) }
                loadDirectory(paneId, prev.path, prev.uri, prev.label, prev.backend, prev.safTreeUri, pushHistory = false)
                return
            }
            val parent = File(containerPath).parent ?: return
            val parentLabel = if (parent == "/") "/" else File(parent).name.ifBlank { "/" }
            loadDirectory(paneId, parent, null, parentLabel, state.backend, pushHistory = true)
            return
        }
        if (state.backend == BackendType.SAF) {
            val prev = state.historyBackStack.lastOrNull() ?: return
            paneFlow(paneId).update { it.copy(historyBackStack = it.historyBackStack.dropLast(1)) }
            loadDirectory(paneId, prev.path, prev.uri, prev.label, prev.backend, prev.safTreeUri, pushHistory = false)
            return
        }
        val parent = File(state.currentPath).parent ?: return
        val parentLabel = if (parent == "/") "/" else File(parent).name.ifBlank { "/" }
        loadDirectory(paneId, parent, null, parentLabel, state.backend, pushHistory = true)
    }

    fun navigateToLocation(paneId: PaneId, location: StorageLocation) {
        _activePaneId.value = paneId
        val flow = paneFlow(paneId)
        if (flow.value.viewMode == PaneViewMode.TREE) {
            val driveNode = location.toDriveNode()
            val locs = currentLocations()
            flow.update {
                it.copy(
                    expandedKeys = it.expandedKeys + driveNode.id,
                    focusedDirKey = driveNode.id,
                    currentPath = location.path,
                    currentUri = location.uri,
                    currentLabel = location.label,
                    backend = location.backend,
                    safTreeUri = if (location.backend == BackendType.SAF) location.uri else null,
                    breadcrumbs = buildBreadcrumbs(location.path, location.uri, location.label, location.backend)
                )
            }
            fetchTreeChildren(paneId, driveNode, locs)
        } else {
            loadDirectory(
                paneId = paneId,
                path = location.path,
                uri = location.uri,
                label = location.label,
                backend = location.backend,
                safTreeUri = if (location.backend == BackendType.SAF) location.uri else null
            )
        }
    }

    fun refreshPane(paneId: PaneId) {
        val state = getPane(paneId)
        val locs = currentLocations()
        if (state.viewMode == PaneViewMode.TREE) {
            // Re-fetch all currently expanded folders in a single coordinated batch so tree rebuilds once
            val expandedRows = state.treeRows.filter { it.isExpanded }
            if (expandedRows.isEmpty()) {
                rebuildTree(paneId, locs)
            } else {
                val flow = paneFlow(paneId)
                val cache = childrenCache(paneId)
                val errs = errorCache(paneId)
                val rootOn = effectiveRootEnabled()
                viewModelScope.launch {
                    expandedRows.forEach { row ->
                        val res = repository.listDirectory(
                            path = row.node.path,
                            uri = row.node.uri,
                            backend = row.node.backend,
                            rootEnabled = rootOn
                        )
                        res.fold(
                            onSuccess = { children ->
                                cache[row.node.id] = children
                                errs.remove(row.node.id)
                            },
                            onFailure = { error ->
                                cache[row.node.id] = emptyList()
                                errs[row.node.id] = error.message ?: "Access denied"
                            }
                        )
                    }
                    rebuildTree(paneId, currentLocations())
                }
            }
        } else {
            refreshFlatPane(paneId)
        }
    }

    fun refreshBoth() {
        refreshPane(PaneId.LEFT)
        refreshPane(PaneId.RIGHT)
    }

    fun swapPanes() {
        val left = _leftPane.value
        val right = _rightPane.value
        val tempCache = HashMap(leftChildrenCache)
        leftChildrenCache.clear()
        leftChildrenCache.putAll(rightChildrenCache)
        rightChildrenCache.clear()
        rightChildrenCache.putAll(tempCache)

        val tempErrs = HashMap(leftErrors)
        leftErrors.clear()
        leftErrors.putAll(rightErrors)
        rightErrors.clear()
        rightErrors.putAll(tempErrs)

        val tempFlat = ArrayList(leftFlatRawCache)
        leftFlatRawCache.clear()
        leftFlatRawCache.addAll(rightFlatRawCache)
        rightFlatRawCache.clear()
        rightFlatRawCache.addAll(tempFlat)

        _leftPane.value = right.copy(id = PaneId.LEFT, selectedIds = emptySet())
        _rightPane.value = left.copy(id = PaneId.RIGHT, selectedIds = emptySet())
        _events.tryEmit(UiEvent.Snackbar("Swapped Pane A ↔ Pane B"))
    }

    fun syncOppositeToActive() {
        val active = getActivePane()
        val oppositeId = active.id.opposite()
        val oppositeFlow = paneFlow(oppositeId)
        if (oppositeFlow.value.viewMode == PaneViewMode.TREE) {
            val activeLoc = currentLocations().firstOrNull { active.currentPath.startsWith(it.path) && it.path != "/" }
                ?: currentLocations().firstOrNull { it.path == active.currentPath }
            if (activeLoc != null) {
                navigateToLocation(oppositeId, activeLoc)
            }
        } else {
            loadDirectory(
                paneId = oppositeId,
                path = active.currentPath,
                uri = active.currentUri,
                label = active.currentLabel,
                backend = active.backend,
                safTreeUri = active.safTreeUri
            )
        }
        _events.tryEmit(UiEvent.Snackbar("Synced ${if (oppositeId == PaneId.LEFT) "Pane A" else "Pane B"} to ${active.currentLabel}"))
    }

    fun setViewMode(paneId: PaneId, mode: PaneViewMode) {
        val flow = paneFlow(paneId)
        flow.update {
            it.copy(
                viewMode = mode,
                isGridView = mode == PaneViewMode.GRID
            )
        }
        if (mode == PaneViewMode.TREE) {
            val locs = currentLocations()
            rebuildTree(paneId, locs)
            // Make sure expanded items are fetched
            flow.value.expandedKeys.forEach { key ->
                flow.value.treeRows.firstOrNull { it.key == key }?.let { row ->
                    if (!childrenCache(paneId).containsKey(key)) {
                        fetchTreeChildren(paneId, row.node, locs)
                    }
                }
            }
        } else {
            refreshFlatPane(paneId)
        }
    }

    fun toggleGridView(paneId: PaneId) {
        val current = getPane(paneId).viewMode
        val next = when (current) {
            PaneViewMode.TREE -> PaneViewMode.GRID
            PaneViewMode.GRID -> PaneViewMode.LIST
            PaneViewMode.LIST -> PaneViewMode.TREE
        }
        setViewMode(paneId, next)
    }

    fun toggleSearch(paneId: PaneId) {
        _activePaneId.value = paneId
        paneFlow(paneId).update { state ->
            val nextVisible = !state.isSearchVisible
            state.copy(
                isSearchVisible = nextVisible,
                searchQuery = if (!nextVisible) "" else state.searchQuery
            )
        }
        if (getPane(paneId).viewMode == PaneViewMode.TREE) {
            rebuildTree(paneId, currentLocations())
        } else if (!getPane(paneId).isSearchVisible) {
            refreshFlatPane(paneId)
        }
    }

    fun updateSearchQuery(paneId: PaneId, query: String) {
        val flow = paneFlow(paneId)
        flow.update { it.copy(searchQuery = query) }
        if (flow.value.viewMode == PaneViewMode.TREE) {
            rebuildTree(paneId, currentLocations())
            return
        }
        // Instant 0ms in-memory filtering against cached raw entries (no disk I/O per keystroke)
        val snapshot = flatRawCache(paneId).toList()
        if (snapshot.isEmpty() && flow.value.currentPath.isNotBlank()) {
            refreshFlatPane(paneId)
            return
        }
        val state = flow.value
        val showHidden = preferences.value.showHiddenFiles
        viewModelScope.launch(Dispatchers.Default) {
            val filtered = applyFilterAndSort(
                items = snapshot,
                query = query,
                sortBy = state.sortBy,
                sortOrder = state.sortOrder,
                showHidden = showHidden
            )
            flow.update { it.copy(files = filtered) }
        }
    }

    fun updateSort(paneId: PaneId, sortBy: SortBy, sortOrder: SortOrder) {
        val flow = paneFlow(paneId)
        flow.update { it.copy(sortBy = sortBy, sortOrder = sortOrder) }
        if (flow.value.viewMode == PaneViewMode.TREE) {
            rebuildTree(paneId, currentLocations())
        } else {
            val snapshot = flatRawCache(paneId).ifEmpty { flow.value.files }.toList()
            val query = flow.value.searchQuery
            val showHidden = preferences.value.showHiddenFiles
            viewModelScope.launch(Dispatchers.Default) {
                val sorted = applyFilterAndSort(
                    items = snapshot,
                    query = query,
                    sortBy = sortBy,
                    sortOrder = sortOrder,
                    showHidden = showHidden
                )
                flow.update { it.copy(files = sorted) }
            }
        }
    }

    private fun applyFilterAndSort(
        items: List<FileNode>,
        query: String,
        sortBy: SortBy,
        sortOrder: SortOrder,
        showHidden: Boolean
    ): List<FileNode> {
        val visible = items.filter { node ->
            (showHidden || !node.isHidden) &&
                (query.isBlank() || node.name.contains(query, ignoreCase = true))
        }
        val baseComparator: Comparator<FileNode> = when (sortBy) {
            SortBy.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            SortBy.SIZE -> compareBy { it.sizeBytes }
            SortBy.DATE -> compareBy { it.lastModifiedMillis }
            SortBy.TYPE -> compareBy<FileNode> { it.extension.lowercase() }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        }
        val directional = if (sortOrder == SortOrder.ASC) baseComparator else baseComparator.reversed()
        return visible.sortedWith(compareByDescending<FileNode> { it.isDirectory }.then(directional))
    }

    fun onTreeRowClicked(paneId: PaneId, row: TreeRow) {
        _activePaneId.value = paneId
        val pane = getPane(paneId)
        if (pane.selectedIds.isNotEmpty() && !row.isDriveRoot) {
            toggleSelection(paneId, row.node.id)
            return
        }
        if (row.node.isDirectory || row.isDriveRoot || isExpandableArchiveNode(row.node)) {
            toggleTreeExpand(paneId, row)
        } else {
            openNodeViewer(pane, row.node)
        }
    }

    fun onTreeRowLongClicked(paneId: PaneId, row: TreeRow, anchorX: Int? = null, anchorY: Int? = null) {
        _activePaneId.value = paneId
        if (row.isDriveRoot) {
            inspectProperties(row.node)
        } else {
            openContextMenu(paneId, row.node, anchorX, anchorY)
        }
    }

    fun onItemClicked(paneId: PaneId, node: FileNode) {
        _activePaneId.value = paneId
        val pane = getPane(paneId)
        if (pane.selectedIds.isNotEmpty()) {
            toggleSelection(paneId, node.id)
            return
        }
        if (node.isDirectory) {
            loadDirectory(
                paneId = paneId,
                path = node.path,
                uri = node.uri,
                label = node.name,
                backend = node.backend,
                safTreeUri = pane.safTreeUri
            )
        } else if (!node.isVirtualArchiveEntry &&
            !AddonRepository.isAddonFileName(node.name) &&
            !ThemeRepository.isThemeFileName(node.name) &&
            node.category == FileCategory.ARCHIVE
        ) {
            // Browse archives seamlessly just like folders
            loadDirectory(
                paneId = paneId,
                path = "${node.path}!/",
                uri = if (node.backend == BackendType.SAF) node.uri else pane.currentUri,
                label = node.name,
                backend = node.backend,
                safTreeUri = pane.safTreeUri
            )
        } else {
            openNodeViewer(pane, node)
        }
    }

    fun onItemLongPressed(paneId: PaneId, node: FileNode, anchorX: Int? = null, anchorY: Int? = null) {
        _activePaneId.value = paneId
        openContextMenu(paneId, node, anchorX, anchorY)
    }

    private val lastSelectionAnchorByPane = mutableMapOf<PaneId, String>()

    fun toggleSelection(paneId: PaneId, nodeId: String) {
        paneFlow(paneId).update { state ->
            val next = if (nodeId in state.selectedIds) {
                state.selectedIds - nodeId
            } else {
                lastSelectionAnchorByPane[paneId] = nodeId
                state.selectedIds + nodeId
            }
            state.copy(selectedIds = next)
        }
    }

    fun selectRange(paneId: PaneId, targetNodeId: String) {
        _activePaneId.value = paneId
        paneFlow(paneId).update { state ->
            val orderedIds = if (state.viewMode == PaneViewMode.TREE) {
                state.treeRows.filter { !it.isDriveRoot }.map { it.node.id }
            } else {
                state.files.map { it.id }
            }
            val anchorId = lastSelectionAnchorByPane[paneId]
            val startIdx = anchorId?.let { orderedIds.indexOf(it) } ?: -1
            val endIdx = orderedIds.indexOf(targetNodeId)
            if (startIdx >= 0 && endIdx >= 0) {
                val range = if (startIdx <= endIdx) startIdx..endIdx else endIdx..startIdx
                val rangeIds = range.map { orderedIds[it] }.toSet()
                state.copy(selectedIds = state.selectedIds + rangeIds)
            } else {
                lastSelectionAnchorByPane[paneId] = targetNodeId
                state.copy(selectedIds = state.selectedIds + targetNodeId)
            }
        }
    }

    fun selectAll(paneId: PaneId) {
        paneFlow(paneId).update { state ->
            val selectableIds = if (state.viewMode == PaneViewMode.TREE) {
                state.treeRows.filter { !it.isDriveRoot }.map { it.node.id }.toSet()
            } else {
                state.files.map { it.id }.toSet()
            }
            if (state.selectedIds.size == selectableIds.size && selectableIds.isNotEmpty()) {
                state.copy(selectedIds = emptySet())
            } else {
                state.copy(selectedIds = selectableIds)
            }
        }
    }

    fun clearSelection(paneId: PaneId) {
        paneFlow(paneId).update { it.copy(selectedIds = emptySet()) }
    }

    fun selectedNodes(paneId: PaneId): List<FileNode> {
        val pane = getPane(paneId)
        val sourceList = if (pane.viewMode == PaneViewMode.TREE) {
            pane.treeRows.filter { !it.isDriveRoot }.map { it.node }
        } else {
            pane.files
        }
        return sourceList.filter { it.id in pane.selectedIds }.distinctBy { it.id }
    }

    fun cancelActiveTransfer() {
        transferJob?.cancel()
        transferJob = null
    }

    /**
     * Monotonic-clock transfer tracker with EMA throughput smoothing and throttled UI emissions
     * (~14 Hz) so large operations never jitter ETA or spam Compose recompositions.
     */
    private inner class TransferTracker(
        private val title: String,
        var totalFiles: Int = 0,
        var totalBytes: Long = 0L,
        private val canCancel: Boolean = true
    ) {
        private val startMs = SystemClock.elapsedRealtime()
        private var lastEmitMs = 0L
        private var lastSampleMs = startMs
        private var lastSampleBytes = 0L
        private var smoothedBps = 0.0
        private var completedFiles = 0
        private var processedBytes = 0L
        private var currentFile = "Preparing…"

        val elapsedMillis: Long get() = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(0L)
        val bytesDone: Long get() = processedBytes

        fun emitScanning(name: String, scannedFiles: Int, scannedBytes: Long) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastEmitMs < 80L) return
            lastEmitMs = now
            _transferProgress.value = TransferProgress(
                title = title,
                currentFile = "Scanning: $name ($scannedFiles files)",
                completed = 0,
                total = scannedFiles,
                bytesProcessed = 0L,
                totalBytes = scannedBytes,
                elapsedMillis = now - startMs,
                isScanning = true,
                isIndeterminate = true,
                canCancel = canCancel
            )
        }

        fun updateTotals(files: Int, bytes: Long) {
            totalFiles = files.coerceAtLeast(1)
            totalBytes = bytes.coerceAtLeast(0L)
            emit(force = true)
        }

        fun onDelta(fileName: String, bytesDelta: Long, filesCompletedDelta: Int) {
            if (fileName.isNotEmpty()) currentFile = fileName
            if (bytesDelta > 0L) processedBytes += bytesDelta
            if (filesCompletedDelta > 0) completedFiles += filesCompletedDelta
            emit(force = false)
        }

        fun emit(force: Boolean = false) {
            val now = SystemClock.elapsedRealtime()
            if (!force && now - lastEmitMs < 70L) return
            lastEmitMs = now

            val elapsed = (now - startMs).coerceAtLeast(1L)
            val sampleWindow = now - lastSampleMs
            if (sampleWindow >= 250L) {
                val deltaBytes = (processedBytes - lastSampleBytes).coerceAtLeast(0L)
                val instBps = deltaBytes * 1000.0 / sampleWindow.toDouble()
                smoothedBps = if (smoothedBps <= 0.0) instBps else (0.28 * instBps + 0.72 * smoothedBps)
                lastSampleMs = now
                lastSampleBytes = processedBytes
            } else if (smoothedBps <= 0.0 && elapsed >= 200L && processedBytes > 0L) {
                smoothedBps = processedBytes * 1000.0 / elapsed.toDouble()
            }

            val etaMs: Long?
            val isExact: Boolean
            when {
                totalBytes > 0L && processedBytes >= totalBytes -> {
                    etaMs = 0L
                    isExact = true
                }
                totalBytes > 0L && smoothedBps > 100.0 && elapsed >= 250L -> {
                    val remaining = (totalBytes - processedBytes).coerceAtLeast(0L)
                    etaMs = (remaining * 1000.0 / smoothedBps).toLong().coerceAtLeast(0L)
                    isExact = false
                }
                totalBytes == 0L && totalFiles > 0 && completedFiles >= totalFiles -> {
                    etaMs = 0L
                    isExact = true
                }
                totalBytes == 0L && totalFiles > 0 && completedFiles > 0 && elapsed >= 250L -> {
                    val avgPerItem = elapsed.toDouble() / completedFiles.toDouble()
                    etaMs = ((totalFiles - completedFiles).coerceAtLeast(0) * avgPerItem).toLong()
                    isExact = false
                }
                else -> {
                    etaMs = null
                    isExact = false
                }
            }

            _transferProgress.value = TransferProgress(
                title = title,
                currentFile = currentFile,
                completed = completedFiles.coerceAtMost(totalFiles.coerceAtLeast(1)),
                total = totalFiles.coerceAtLeast(1),
                bytesProcessed = processedBytes,
                totalBytes = totalBytes,
                speedBytesPerSec = smoothedBps.toLong().coerceAtLeast(0L),
                elapsedMillis = elapsed,
                etaMillis = etaMs,
                isScanning = false,
                isIndeterminate = totalBytes == 0L && totalFiles <= 1,
                isExactEta = isExact,
                canCancel = canCancel
            )
        }
    }

    fun transferSelectedToOpposite(move: Boolean) {
        val sourcePane = getActivePane()
        val destPane = getOppositePane()
        val items = selectedNodes(sourcePane.id)
        if (items.isEmpty()) {
            _events.tryEmit(UiEvent.Snackbar("Long-press or tap checkboxes to select files first"))
            return
        }
        val verb = if (move) "Moving" else "Copying"
        val destLabel = "${if (destPane.id == PaneId.LEFT) "Pane A" else "Pane B"}/${destPane.currentLabel}"
        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            val tracker = TransferTracker(title = "$verb to $destLabel", totalFiles = items.size)
            var successCount = 0
            var lastError: String? = null
            var cancelled = false
            try {
                val hasDirs = items.any { it.isDirectory }
                if (hasDirs) {
                    tracker.emitScanning(items.first().name, 0, 0L)
                }
                val plan = repository.estimateTransferPlan(items) { name, files, bytes ->
                    tracker.emitScanning(name, files, bytes)
                }
                tracker.updateTotals(plan.totalFiles, plan.totalBytes)

                val rootOn = effectiveRootEnabled()
                items.forEach { node ->
                    val res = repository.copyOrMoveNode(
                        source = node,
                        destPane = destPane,
                        move = move,
                        rootEnabled = rootOn,
                        onProgress = { fileName, bytesDelta, filesDone ->
                            tracker.onDelta(fileName, bytesDelta, filesDone)
                        }
                    )
                    if (res.isSuccess) successCount++
                    else {
                        val err = res.exceptionOrNull()
                        if (err is CancellationException) throw err
                        lastError = err?.message
                    }
                }
            } catch (_: CancellationException) {
                cancelled = true
            } finally {
                val elapsed = com.example.data.FileClassifier.formatElapsedCompact(tracker.elapsedMillis)
                val sizeLabel = if (tracker.bytesDone > 0L) " (${com.example.data.FileClassifier.formatBytes(tracker.bytesDone)})" else ""
                _transferProgress.value = null
                transferJob = null
                clearSelection(sourcePane.id)
                followArchiveRedirectIfNeeded(destPane.id)
                refreshBoth()
                when {
                    cancelled -> _events.tryEmit(UiEvent.Snackbar("$verb cancelled after $elapsed"))
                    successCount == items.size -> _events.tryEmit(
                        UiEvent.Snackbar("${if (move) "Moved" else "Copied"} $successCount item(s)$sizeLabel in $elapsed")
                    )
                    else -> _events.tryEmit(
                        UiEvent.Snackbar("Transferred $successCount/${items.size}: ${lastError ?: "Some items failed"}", isError = true)
                    )
                }
            }
        }
    }

    private fun followArchiveRedirectIfNeeded(paneId: PaneId) {
        val state = getPane(paneId)
        val vp = repository.parseArchiveVirtualPath(state.currentPath) ?: return
        val redirectedContainer = repository.consumeContainerRedirect(vp.first) ?: return
        val nextPath = if (vp.second.isEmpty()) "$redirectedContainer!/" else "$redirectedContainer!/${vp.second}"
        val nextLabel = File(redirectedContainer).name
        paneFlow(paneId).update {
            it.copy(
                currentPath = nextPath,
                breadcrumbs = buildBreadcrumbs(nextPath, it.currentUri, nextLabel, it.backend)
            )
        }
        _events.tryEmit(UiEvent.Snackbar("Converted archive to writable $nextLabel"))
    }

    fun createFolder(name: String) {
        val pane = getActivePane()
        viewModelScope.launch {
            repository.createFolder(pane, name, effectiveRootEnabled()).fold(
                onSuccess = {
                    followArchiveRedirectIfNeeded(pane.id)
                    refreshBoth()
                    _events.tryEmit(UiEvent.Snackbar("Created folder \"$name\" in ${pane.currentLabel}"))
                },
                onFailure = { _events.tryEmit(UiEvent.Snackbar(it.message ?: "Failed to create folder", isError = true)) }
            )
        }
    }

    fun createFile(name: String) {
        val pane = getActivePane()
        viewModelScope.launch {
            repository.createTextFile(pane, name, effectiveRootEnabled()).fold(
                onSuccess = {
                    followArchiveRedirectIfNeeded(pane.id)
                    refreshBoth()
                    _events.tryEmit(UiEvent.Snackbar("Created file \"$name\" in ${pane.currentLabel}"))
                },
                onFailure = { _events.tryEmit(UiEvent.Snackbar(it.message ?: "Failed to create file", isError = true)) }
            )
        }
    }

    fun createNewArchive(archiveName: String, format: ArchiveFormat) {
        val pane = getActivePane()
        viewModelScope.launch {
            repository.createNewArchive(pane, archiveName, format, effectiveRootEnabled()).fold(
                onSuccess = { createdName ->
                    followArchiveRedirectIfNeeded(pane.id)
                    refreshBoth()
                    _events.tryEmit(UiEvent.Snackbar("Created archive \"$createdName\" in ${pane.currentLabel}"))
                },
                onFailure = { _events.tryEmit(UiEvent.Snackbar(it.message ?: "Failed to create archive", isError = true)) }
            )
        }
    }

    fun renameSelected(newName: String) {
        val pane = getActivePane()
        val node = selectedNodes(pane.id).firstOrNull() ?: return
        viewModelScope.launch {
            repository.renameNode(node, newName, effectiveRootEnabled()).fold(
                onSuccess = {
                    clearSelection(pane.id)
                    followArchiveRedirectIfNeeded(pane.id)
                    refreshBoth()
                    _events.tryEmit(UiEvent.Snackbar("Renamed to \"$newName\""))
                },
                onFailure = { _events.tryEmit(UiEvent.Snackbar(it.message ?: "Rename failed", isError = true)) }
            )
        }
    }

    fun deleteSelected() {
        val pane = getActivePane()
        val items = selectedNodes(pane.id)
        if (items.isEmpty()) return
        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            val tracker = TransferTracker(title = "Deleting items", totalFiles = items.size, totalBytes = 0L)
            tracker.emit(force = true)
            var count = 0
            var lastErr: String? = null
            var cancelled = false
            try {
                val rootOn = effectiveRootEnabled()
                items.forEach { node ->
                    tracker.onDelta(node.name, 0L, 0)
                    val res = repository.deleteNode(node, rootOn)
                    if (res.isSuccess) count++
                    else {
                        val err = res.exceptionOrNull()
                        if (err is CancellationException) throw err
                        lastErr = err?.message
                    }
                    tracker.onDelta(node.name, 0L, 1)
                }
            } catch (_: CancellationException) {
                cancelled = true
            } finally {
                val elapsed = com.example.data.FileClassifier.formatElapsedCompact(tracker.elapsedMillis)
                _transferProgress.value = null
                transferJob = null
                clearSelection(pane.id)
                followArchiveRedirectIfNeeded(pane.id)
                refreshBoth()
                when {
                    cancelled -> _events.tryEmit(UiEvent.Snackbar("Delete cancelled after $elapsed"))
                    count == items.size -> _events.tryEmit(UiEvent.Snackbar("Deleted $count item(s) in $elapsed"))
                    else -> _events.tryEmit(UiEvent.Snackbar("Deleted $count/${items.size}: ${lastErr ?: "Error"}", isError = true))
                }
            }
        }
    }

    fun zipSelectedToOpposite(archiveName: String) {
        createArchiveAdvanced(
            ArchiveCreateOptions(
                archiveName = archiveName,
                format = ArchiveFormat.ZIP,
                saveToOppositePane = true
            )
        )
    }

    fun createArchiveAdvanced(options: ArchiveCreateOptions) {
        val sourcePane = getActivePane()
        val destPane = if (options.saveToOppositePane) getOppositePane() else sourcePane
        val items = selectedNodes(sourcePane.id)
        if (items.isEmpty()) {
            _events.tryEmit(UiEvent.Snackbar("Select one or more files or folders first.", isError = true))
            return
        }
        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            val tracker = TransferTracker(title = "Creating ${options.format.displayName}", totalFiles = items.size)
            var cancelled = false
            var result: Result<String>? = null
            try {
                val plan = repository.estimateTransferPlan(items) { name, files, bytes ->
                    tracker.emitScanning(name, files, bytes)
                }
                tracker.updateTotals(plan.totalFiles, plan.totalBytes)
                result = repository.createArchiveFromNodes(
                    sources = items,
                    destPane = destPane,
                    options = options,
                    rootEnabled = effectiveRootEnabled(),
                    onProgress = { name, bytesDelta, filesDone ->
                        tracker.onDelta(name, bytesDelta, filesDone)
                    }
                )
                result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            } catch (_: CancellationException) {
                cancelled = true
            } finally {
                val elapsed = FileClassifier.formatElapsedCompact(tracker.elapsedMillis)
                _transferProgress.value = null
                transferJob = null
                if (cancelled) {
                    refreshPane(destPane.id)
                    _events.tryEmit(UiEvent.Snackbar("${options.format.displayName} cancelled after $elapsed"))
                } else {
                    result?.fold(
                        onSuccess = { createdName ->
                            clearSelection(sourcePane.id)
                            refreshPane(destPane.id)
                            _events.tryEmit(UiEvent.Snackbar("Created $createdName in $elapsed"))
                        },
                        onFailure = {
                            _events.tryEmit(UiEvent.Snackbar(it.message ?: "Archive creation failed", isError = true))
                        }
                    )
                }
            }
        }
    }

    fun extractArchiveToOpposite(node: FileNode) {
        extractArchiveSelection(node, null, "", null)
    }

    fun extractArchiveHere(paneId: PaneId, node: FileNode) {
        extractArchiveSelection(node, null, "", getPane(paneId))
    }

    fun openArchiveInspector(node: FileNode) {
        viewModelScope.launch {
            repository.inspectArchiveDetails(node, effectiveRootEnabled()).fold(
                onSuccess = { details ->
                    _viewerTarget.value = ViewerTarget.ArchiveInspector(node, details.entries, details, "")
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Unable to open archive", isError = true))
                }
            )
        }
    }

    fun extractArchiveSelection(
        node: FileNode,
        onlyEntries: Set<String>?,
        password: String = "",
        destPaneOverride: PaneState? = null
    ) {
        val destPane = destPaneOverride ?: getOppositePane()
        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            val tracker = TransferTracker(
                title = if (onlyEntries != null) "Extracting ${onlyEntries.size} items" else "Extracting Archive",
                totalFiles = onlyEntries?.size ?: 1
            )
            tracker.emitScanning(node.name, 0, 0L)
            var cancelled = false
            var result: Result<String>? = null
            try {
                val rootOn = effectiveRootEnabled()
                val plan = repository.inspectZipUncompressedStats(node, rootOn)
                tracker.updateTotals(plan.totalFiles, plan.totalBytes)
                result = repository.extractArchiveAdvanced(
                    node = node,
                    destPane = destPane,
                    onlyEntries = onlyEntries,
                    password = password,
                    rootEnabled = rootOn,
                    onProgress = { name, bytesDelta, filesDone ->
                        tracker.onDelta(name, bytesDelta, filesDone)
                    }
                )
                result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            } catch (_: CancellationException) {
                cancelled = true
            } finally {
                val elapsed = FileClassifier.formatElapsedCompact(tracker.elapsedMillis)
                _transferProgress.value = null
                transferJob = null
                if (cancelled) {
                    refreshPane(destPane.id)
                    _events.tryEmit(UiEvent.Snackbar("Extraction cancelled after $elapsed"))
                } else {
                    result?.fold(
                        onSuccess = { label ->
                            if (onlyEntries == null) _viewerTarget.value = null
                            refreshPane(destPane.id)
                            _events.tryEmit(UiEvent.Snackbar("Extracted $label in $elapsed"))
                        },
                        onFailure = {
                            _events.tryEmit(UiEvent.Snackbar(it.message ?: "Extract failed", isError = true))
                        }
                    )
                }
            }
        }
    }

    fun reloadArchiveInspector(node: FileNode, password: String = "") {
        viewModelScope.launch {
            _archiveBusy.value = true
            try {
                repository.inspectArchiveDetails(node, effectiveRootEnabled(), password).fold(
                    onSuccess = { details ->
                        _viewerTarget.value = ViewerTarget.ArchiveInspector(node, details.entries, details, password)
                    },
                    onFailure = { err ->
                        _events.tryEmit(UiEvent.Snackbar(err.message ?: "Unable to read archive", isError = true))
                    }
                )
            } finally {
                _archiveBusy.value = false
            }
        }
    }

    fun addOppositeSelectionToArchive(archiveNode: FileNode, targetSubFolder: String, password: String) {
        val opposite = getOppositePane()
        val items = selectedNodes(opposite.id)
        if (items.isEmpty()) {
            _events.tryEmit(UiEvent.Snackbar("Select file(s) in the opposite pane first to add them.", isError = true))
            return
        }
        viewModelScope.launch {
            _archiveBusy.value = true
            try {
                repository.addNodesToArchive(
                    archiveNode = archiveNode,
                    sources = items,
                    targetSubFolder = targetSubFolder,
                    password = password,
                    rootEnabled = effectiveRootEnabled()
                ).fold(
                    onSuccess = {
                        clearSelection(opposite.id)
                        refreshBoth()
                        reloadArchiveInspector(archiveNode, password)
                        _events.tryEmit(UiEvent.Snackbar("Added ${items.size} item(s) to ${archiveNode.name}"))
                    },
                    onFailure = { err ->
                        _events.tryEmit(UiEvent.Snackbar(err.message ?: "Add failed", isError = true))
                    }
                )
            } finally {
                _archiveBusy.value = false
            }
        }
    }

    fun deleteEntriesFromArchive(archiveNode: FileNode, entryNames: Set<String>, password: String) {
        if (entryNames.isEmpty()) return
        viewModelScope.launch {
            _archiveBusy.value = true
            try {
                repository.deleteArchiveEntries(archiveNode, entryNames, password, effectiveRootEnabled()).fold(
                    onSuccess = {
                        refreshBoth()
                        reloadArchiveInspector(archiveNode, password)
                        _events.tryEmit(UiEvent.Snackbar("Removed ${entryNames.size} entry(ies)"))
                    },
                    onFailure = { err ->
                        _events.tryEmit(UiEvent.Snackbar(err.message ?: "Delete entry failed", isError = true))
                    }
                )
            } finally {
                _archiveBusy.value = false
            }
        }
    }

    fun renameEntryInArchive(archiveNode: FileNode, oldName: String, newName: String, password: String) {
        viewModelScope.launch {
            _archiveBusy.value = true
            try {
                repository.renameArchiveEntry(archiveNode, oldName, newName, password, effectiveRootEnabled()).fold(
                    onSuccess = {
                        refreshBoth()
                        reloadArchiveInspector(archiveNode, password)
                        _events.tryEmit(UiEvent.Snackbar("Renamed entry to $newName"))
                    },
                    onFailure = { err ->
                        _events.tryEmit(UiEvent.Snackbar(err.message ?: "Rename failed", isError = true))
                    }
                )
            } finally {
                _archiveBusy.value = false
            }
        }
    }

    fun createFolderInsideArchive(archiveNode: FileNode, folderPath: String, password: String) {
        viewModelScope.launch {
            _archiveBusy.value = true
            try {
                repository.createArchiveFolder(archiveNode, folderPath, password, effectiveRootEnabled()).fold(
                    onSuccess = {
                        refreshBoth()
                        reloadArchiveInspector(archiveNode, password)
                        _events.tryEmit(UiEvent.Snackbar("Created folder $folderPath inside archive"))
                    },
                    onFailure = { err ->
                        _events.tryEmit(UiEvent.Snackbar(err.message ?: "Create folder failed", isError = true))
                    }
                )
            } finally {
                _archiveBusy.value = false
            }
        }
    }

    fun convertArchiveToFormat(archiveNode: FileNode, options: ArchiveCreateOptions, sourcePassword: String) {
        val destPane = if (options.saveToOppositePane) getOppositePane() else getActivePane()
        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            val tracker = TransferTracker(title = "Converting → ${options.format.displayName}", totalFiles = 1)
            tracker.emitScanning(archiveNode.name, 0, 0L)
            var result: Result<String>? = null
            try {
                result = repository.convertArchiveNode(
                    archiveNode = archiveNode,
                    destPane = destPane,
                    options = options,
                    sourcePassword = sourcePassword,
                    rootEnabled = effectiveRootEnabled(),
                    onProgress = { name, delta, filesDone -> tracker.onDelta(name, delta, filesDone) }
                )
                result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            } catch (_: CancellationException) {
                _events.tryEmit(UiEvent.Snackbar("Conversion cancelled"))
            } finally {
                _transferProgress.value = null
                transferJob = null
                result?.fold(
                    onSuccess = { name ->
                        refreshBoth()
                        _events.tryEmit(UiEvent.Snackbar("Converted to $name"))
                    },
                    onFailure = { err ->
                        _events.tryEmit(UiEvent.Snackbar(err.message ?: "Conversion failed", isError = true))
                    }
                )
            }
        }
    }

    fun verifyArchiveIntegrity(archiveNode: FileNode, password: String) {
        viewModelScope.launch {
            _archiveBusy.value = true
            try {
                repository.verifyArchiveNode(archiveNode, password, effectiveRootEnabled()).fold(
                    onSuccess = { report -> _archiveIntegrityReport.value = report },
                    onFailure = { err ->
                        _events.tryEmit(UiEvent.Snackbar(err.message ?: "Integrity check failed", isError = true))
                    }
                )
            } finally {
                _archiveBusy.value = false
            }
        }
    }

    fun repairDamagedArchive(archiveNode: FileNode, password: String) {
        val destPane = getActivePane()
        viewModelScope.launch {
            _archiveBusy.value = true
            try {
                repository.repairArchiveNode(archiveNode, destPane, password, effectiveRootEnabled()).fold(
                    onSuccess = { report ->
                        _archiveRepairReport.value = report
                        if (report.success) refreshBoth()
                    },
                    onFailure = { err ->
                        _events.tryEmit(UiEvent.Snackbar(err.message ?: "Repair failed", isError = true))
                    }
                )
            } finally {
                _archiveBusy.value = false
            }
        }
    }

    fun dismissArchiveIntegrityReport() {
        _archiveIntegrityReport.value = null
    }

    fun dismissArchiveRepairReport() {
        _archiveRepairReport.value = null
    }

    fun inspectSelectedProperties() {
        val pane = getActivePane()
        val node = selectedNodes(pane.id).firstOrNull() ?: return
        inspectProperties(node)
    }

    fun inspectProperties(node: FileNode) {
        viewModelScope.launch {
            repository.inspectProperties(node, effectiveRootEnabled()).fold(
                onSuccess = { info -> _viewerTarget.value = ViewerTarget.PropertiesSheet(info) },
                onFailure = { _events.tryEmit(UiEvent.Snackbar(it.message ?: "Unable to read properties", isError = true)) }
            )
        }
    }

    fun applyChmod(node: FileNode, octalMode: String) {
        viewModelScope.launch {
            if (!effectiveRootEnabled()) {
                _events.tryEmit(UiEvent.Snackbar("Enable Root Mode to modify POSIX permissions", isError = true))
                return@launch
            }
            rootShell.chmod(node.path, octalMode).fold(
                onSuccess = {
                    _events.tryEmit(UiEvent.Snackbar("Updated permissions to $octalMode"))
                    refreshBoth()
                },
                onFailure = { _events.tryEmit(UiEvent.Snackbar(it.message ?: "chmod failed", isError = true)) }
            )
        }
    }

    fun openNodeViewer(pane: PaneState, node: FileNode) {
        viewModelScope.launch {
            if (node.isVirtualArchiveEntry && !node.isDirectory) {
                if (node.category == FileCategory.TEXT_CODE) {
                    repository.readTextFile(node, effectiveRootEnabled()).fold(
                        onSuccess = { content ->
                            openTextEditorTab(
                                node = node,
                                content = content,
                                isReadOnly = false
                            )
                        },
                        onFailure = { err ->
                            _events.tryEmit(UiEvent.Snackbar(err.message ?: "Cannot read archive entry", isError = true))
                        }
                    )
                    return@launch
                }
                repository.materializeLocalCacheFile(node, effectiveRootEnabled()).fold(
                    onSuccess = { extracted ->
                        val tempNode = repository.fileNodeFromLocal(extracted).copy(isWritable = false)
                        openNodeViewer(pane, tempNode)
                    },
                    onFailure = { err ->
                        _events.tryEmit(UiEvent.Snackbar(err.message ?: "Cannot preview archive entry", isError = true))
                    }
                )
                return@launch
            }
            if (!node.isDirectory && AddonRepository.isAddonFileName(node.name)) {
                installAddonFromNode(node)
                return@launch
            }
            if (!node.isDirectory && ThemeRepository.isThemeFileName(node.name)) {
                importThemeFromNode(node)
                return@launch
            }
            if (!node.isDirectory && FontRepository.isFontFileName(node.name)) {
                installFontFromNode(node)
                return@launch
            }
            val lowerExt = node.extension.lowercase(Locale.ROOT)
            if (!node.isDirectory && (lowerExt == "m3u" || lowerExt == "m3u8")) {
                importM3uFromNode(node)
                return@launch
            }
            when (node.category) {
                FileCategory.IMAGE -> {
                    val images = pane.files.filter { it.category == FileCategory.IMAGE }.distinctBy { it.id }
                    val index = images.indexOfFirst { it.id == node.id }.coerceAtLeast(0)
                    _viewerTarget.value = ViewerTarget.ImageGallery(index, if (images.isEmpty()) listOf(node) else images)
                }
                FileCategory.VIDEO -> {
                    val videos = pane.files.filter { it.category == FileCategory.VIDEO }.distinctBy { it.id }
                    val list = if (videos.isEmpty()) listOf(node) else videos
                    val index = list.indexOfFirst { it.id == node.id }.coerceAtLeast(0)
                    _viewerTarget.value = ViewerTarget.VideoPlayer(node = node, playlist = list, initialIndex = index)
                }
                FileCategory.AUDIO -> {
                    val tracks = pane.files.filter { it.category == FileCategory.AUDIO }.distinctBy { it.id }
                    val index = tracks.indexOfFirst { it.id == node.id }.coerceAtLeast(0)
                    val label = File(node.path).parentFile?.name?.ifBlank { pane.currentLabel } ?: pane.currentLabel
                    playFromMusicLibrary(
                        playlist = if (tracks.isEmpty()) listOf(node) else tracks,
                        index = index,
                        startShuffled = false,
                        playlistLabel = label
                    )
                }
                FileCategory.PDF -> _viewerTarget.value = ViewerTarget.PdfViewer(node)
                FileCategory.TEXT_CODE -> {
                    repository.readTextFile(node, effectiveRootEnabled()).fold(
                        onSuccess = { content ->
                            openTextEditorTab(
                                node = node,
                                content = content,
                                isReadOnly = !node.isWritable && !effectiveRootEnabled()
                            )
                        },
                        onFailure = { err ->
                            _events.tryEmit(UiEvent.Snackbar(err.message ?: "Cannot read text file", isError = true))
                        }
                    )
                }
                FileCategory.ARCHIVE -> {
                    loadDirectory(
                        paneId = pane.id,
                        path = "${node.path}!/",
                        uri = if (node.backend == BackendType.SAF) node.uri else pane.currentUri,
                        label = node.name,
                        backend = node.backend,
                        safTreeUri = pane.safTreeUri
                    )
                }
                FileCategory.APK -> inspectPackageNode(node)
                else -> inspectProperties(node)
            }
        }
    }

    fun openNodeAs(paneId: PaneId, node: FileNode, mode: OpenAsMode) {
        val pane = getPane(paneId)
        if (node.isDirectory && mode != OpenAsMode.ARCHIVE) {
            onItemClicked(paneId, node)
            return
        }
        viewModelScope.launch {
            when (mode) {
                OpenAsMode.TEXT_CODE -> {
                    repository.readTextFile(node, effectiveRootEnabled()).fold(
                        onSuccess = { content ->
                            openTextEditorTab(
                                node = node,
                                content = content,
                                isReadOnly = !node.isWritable && !node.isVirtualArchiveEntry && !effectiveRootEnabled()
                            )
                        },
                        onFailure = { err ->
                            _events.tryEmit(UiEvent.Snackbar(err.message ?: "Cannot read as text", isError = true))
                        }
                    )
                }
                OpenAsMode.HEX -> openHexEditor(node)
                OpenAsMode.ARCHIVE -> {
                    val targetPath = if (node.isDirectory) node.path else "${node.path}!/"
                    if (pane.viewMode == PaneViewMode.TREE) {
                        paneFlow(paneId).update { it.copy(viewMode = PaneViewMode.LIST, isGridView = false) }
                    }
                    loadDirectory(
                        paneId = paneId,
                        path = targetPath,
                        uri = node.uri ?: pane.currentUri,
                        label = node.name,
                        backend = node.backend,
                        safTreeUri = pane.safTreeUri
                    )
                }
                OpenAsMode.IMAGE -> _viewerTarget.value = ViewerTarget.ImageGallery(0, listOf(node))
                OpenAsMode.VIDEO -> _viewerTarget.value = ViewerTarget.VideoPlayer(node, listOf(node), 0)
                OpenAsMode.AUDIO -> playFromMusicLibrary(listOf(node), 0, false, node.name)
                OpenAsMode.PDF -> _viewerTarget.value = ViewerTarget.PdfViewer(node)
                OpenAsMode.APK_PACKAGE -> inspectPackageNode(node)
                OpenAsMode.EXTERNAL -> openWithExternal(node)
            }
        }
    }

    fun openHexEditor(node: FileNode) {
        if (node.isDirectory) {
            _events.tryEmit(UiEvent.Snackbar("Select a file to open in the Hex Editor"))
            return
        }
        val readOnly = !node.isWritable && !node.isVirtualArchiveEntry && !effectiveRootEnabled()
        _viewerTarget.value = ViewerTarget.HexEditor(node = node, isReadOnly = readOnly)
    }

    suspend fun loadHexBytes(node: FileNode): Result<Pair<ByteArray, Boolean>> =
        repository.readBinaryForHex(node, effectiveRootEnabled())

    fun saveHexBytes(node: FileNode, bytes: ByteArray, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            repository.writeBinaryBytes(node, bytes, effectiveRootEnabled()).fold(
                onSuccess = {
                    followArchiveRedirectIfNeeded(_activePaneId.value)
                    refreshBoth()
                    _events.tryEmit(UiEvent.Snackbar("Saved ${bytes.size} bytes to ${node.name}"))
                    onComplete(true)
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Failed to save binary bytes", isError = true))
                    onComplete(false)
                }
            )
        }
    }

    fun openTextEditorTab(node: FileNode, content: String, isReadOnly: Boolean) {
        val existing = _editorTabs.value.firstOrNull { it.id == node.id }
        if (existing == null) {
            val useCrlf = content.contains("\r\n")
            _editorTabs.update {
                it + EditorTab(
                    id = node.id,
                    node = node,
                    content = content,
                    originalContent = content,
                    isReadOnly = isReadOnly,
                    useCrlf = useCrlf
                )
            }
        }
        _activeEditorTabId.value = node.id
        val current = _editorTabs.value.first { it.id == node.id }
        _viewerTarget.value = ViewerTarget.TextEditor(current.node, current.content, current.isReadOnly)
    }

    fun switchEditorTab(tabId: String) {
        val tab = _editorTabs.value.firstOrNull { it.id == tabId } ?: return
        _activeEditorTabId.value = tabId
        _viewerTarget.value = ViewerTarget.TextEditor(tab.node, tab.content, tab.isReadOnly)
    }

    fun updateEditorTabContent(tabId: String, newContent: String) {
        _editorTabs.update { tabs ->
            tabs.map { if (it.id == tabId) it.copy(content = newContent) else it }
        }
    }

    fun toggleEditorTabWrap(tabId: String) {
        _editorTabs.update { tabs ->
            tabs.map { if (it.id == tabId) it.copy(wordWrap = !it.wordWrap) else it }
        }
    }

    fun closeEditorTab(tabId: String) {
        val remaining = _editorTabs.value.filterNot { it.id == tabId }
        _editorTabs.value = remaining
        if (remaining.isEmpty()) {
            _activeEditorTabId.value = null
            _viewerTarget.value = null
        } else if (_activeEditorTabId.value == tabId) {
            val next = remaining.last()
            _activeEditorTabId.value = next.id
            _viewerTarget.value = ViewerTarget.TextEditor(next.node, next.content, next.isReadOnly)
        }
    }

    fun saveTextFile(node: FileNode, newContent: String) {
        viewModelScope.launch {
            repository.writeTextFile(node, newContent, effectiveRootEnabled()).fold(
                onSuccess = {
                    _editorTabs.update { tabs ->
                        tabs.map {
                            if (it.id == node.id) it.copy(content = newContent, originalContent = newContent) else it
                        }
                    }
                    followArchiveRedirectIfNeeded(_activePaneId.value)
                    _events.tryEmit(UiEvent.Snackbar("Saved ${node.name}"))
                    refreshBoth()
                },
                onFailure = { _events.tryEmit(UiEvent.Snackbar(it.message ?: "Failed to save file", isError = true)) }
            )
        }
    }

    fun dismissViewer() {
        _viewerTarget.value = null
    }

    fun shareNode(node: FileNode) {
        val intent = repository.buildShareIntent(node) ?: run {
            _events.tryEmit(UiEvent.Snackbar("Unable to share this file", isError = true))
            return
        }
        _events.tryEmit(UiEvent.LaunchIntent(intent, "Share ${node.name}"))
    }

    fun openWithExternal(node: FileNode) {
        val intent = repository.buildOpenWithIntent(node) ?: run {
            _events.tryEmit(UiEvent.Snackbar("Unable to open externally", isError = true))
            return
        }
        _events.tryEmit(UiEvent.LaunchIntent(intent, "Open ${node.name} with"))
    }

    fun onSafFolderMounted(treeUri: Uri) {
        viewModelScope.launch {
            val label = repository.queryDisplayName(treeUri)
                ?: treeUri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/')
                ?: "Mounted Folder"
            prefsRepo.addSafBookmark(treeUri.toString(), label)
            val activeId = _activePaneId.value
            val locs = repository.buildStorageLocations(
                safBookmarks = preferences.value.safBookmarks + (treeUri.toString() to label),
                rootGranted = effectiveRootEnabled()
            )
            val mounted = locs.firstOrNull { it.uri == treeUri }
            if (mounted != null) {
                navigateToLocation(activeId, mounted)
            }
            _events.tryEmit(UiEvent.Snackbar("Mounted \"$label\" in ${if (activeId == PaneId.LEFT) "Pane A" else "Pane B"}"))
        }
    }

    fun removeSafBookmark(uriString: String) {
        viewModelScope.launch {
            prefsRepo.removeSafBookmark(uriString)
            rebuildTree(PaneId.LEFT, currentLocations())
            rebuildTree(PaneId.RIGHT, currentLocations())
            _events.tryEmit(UiEvent.Snackbar("Removed folder bookmark"))
        }
    }

    fun importUrisIntoActivePane(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val pane = getActivePane()
        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            val tracker = TransferTracker(title = "Importing into ${pane.currentLabel}", totalFiles = uris.size)
            var cancelled = false
            var result: Result<Int>? = null
            try {
                val totalBytes = withContext(Dispatchers.IO) {
                    uris.sumOf { repository.queryFileSize(it).coerceAtLeast(0L) }
                }
                tracker.updateTotals(uris.size, totalBytes)
                result = repository.importUrisIntoPane(
                    uris = uris,
                    pane = pane,
                    onProgress = { name, bytesDelta, filesDone ->
                        tracker.onDelta(name, bytesDelta, filesDone)
                    }
                )
                result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            } catch (_: CancellationException) {
                cancelled = true
            } finally {
                val elapsed = com.example.data.FileClassifier.formatElapsedCompact(tracker.elapsedMillis)
                _transferProgress.value = null
                transferJob = null
                refreshPane(pane.id)
                if (cancelled) {
                    _events.tryEmit(UiEvent.Snackbar("Import cancelled after $elapsed"))
                } else {
                    result?.fold(
                        onSuccess = { count ->
                            _events.tryEmit(UiEvent.Snackbar("Imported $count item(s) in $elapsed"))
                        },
                        onFailure = {
                            _events.tryEmit(UiEvent.Snackbar(it.message ?: "Import failed", isError = true))
                        }
                    )
                }
            }
        }
    }

    fun materializeForViewer(node: FileNode, onReady: (File) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            repository.materializeLocalCacheFile(node, effectiveRootEnabled()).fold(
                onSuccess = onReady,
                onFailure = { onError(it.message ?: "Unable to load media file") }
            )
        }
    }

    fun refreshAllFilesAccessStatus() {
        val granted = repository.isAllFilesAccessGranted()
        if (granted != _allFilesAccessGranted.value) {
            _allFilesAccessGranted.value = granted
            rebuildTree(PaneId.LEFT, currentLocations())
            rebuildTree(PaneId.RIGHT, currentLocations())
        }
    }

    fun saveEqSettings(enabled: Boolean, preset: String, preampDb: Float, bandsDb: List<Float>) {
        AudioPlaybackController.updateEq(enabled, preampDb, bandsDb)
        viewModelScope.launch { prefsRepo.saveEqSettings(enabled, preset, preampDb, bandsDb) }
    }

    fun saveCrossfadeSeconds(seconds: Int) {
        AudioPlaybackController.updateCrossfade(seconds)
        viewModelScope.launch {
            prefsRepo.setCrossfadeSeconds(seconds)
            _events.tryEmit(UiEvent.Snackbar(if (seconds == 0) "Crossfade disabled" else "Crossfade set to ${seconds}s"))
        }
    }

    fun saveSubtitleScale(scale: Float) {
        viewModelScope.launch { prefsRepo.setSubtitleFontScale(scale) }
    }

    fun loadTagsForActiveTrack(node: FileNode) {
        viewModelScope.launch {
            _activeTrackTags.value = mediaMetadata.readMetadata(node)
        }
    }

    fun openMetadataEditorForSelected() {
        val node = selectedNodes(_activePaneId.value).firstOrNull() ?: return
        openMetadataEditor(node, lyricsMode = false)
    }

    fun openMetadataEditor(node: FileNode, lyricsMode: Boolean = false) {
        viewModelScope.launch {
            val data = mediaMetadata.readMetadata(node)
            _editingMetadataLyricsMode.value = lyricsMode
            _editingMetadata.value = node to data
        }
    }

    fun dismissMetadataEditor() {
        _editingMetadata.value = null
        _editingMetadataLyricsMode.value = false
    }

    fun saveEditedMetadata(node: FileNode, updated: MediaTagData) {
        viewModelScope.launch {
            mediaMetadata.saveMetadata(node, updated).fold(
                onSuccess = { msg ->
                    _editingMetadata.value = null
                    _activeTrackTags.value = updated.copy(isOfflineSaved = mediaMetadata.isSavedOffline(node))
                    AudioPlaybackController.refreshCurrentTags()
                    if (_showMusicLibrary.value) scanMusicLibrary()
                    _events.tryEmit(UiEvent.Snackbar(msg))
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Failed to save metadata", isError = true))
                }
            )
        }
    }

    fun toggleTrackOffline(node: FileNode, currentlyOffline: Boolean) {
        viewModelScope.launch {
            if (currentlyOffline) {
                if (node.path.startsWith(getApplication<Application>().filesDir.absolutePath)) {
                    _events.tryEmit(UiEvent.Snackbar("Already stored locally for offline listening"))
                    return@launch
                }
                mediaMetadata.removeOfflineTrack(node)
                _events.tryEmit(UiEvent.Snackbar("Removed from offline cache"))
            } else {
                mediaMetadata.saveTrackOffline(node).fold(
                    onSuccess = { _events.tryEmit(UiEvent.Snackbar("Saved \"${node.name}\" for offline listening")) },
                    onFailure = { _events.tryEmit(UiEvent.Snackbar(it.message ?: "Offline save failed", isError = true)) }
                )
            }
            loadTagsForActiveTrack(node)
            if (_showMusicLibrary.value) scanMusicLibrary()
        }
    }

    fun openMusicLibrary() {
        _showMusicLibrary.value = true
        scanMusicLibrary()
    }

    fun closeMusicLibrary() {
        _showMusicLibrary.value = false
    }

    fun updateMusicSort(sortBy: MusicSortBy, ascending: Boolean) {
        _musicSortBy.value = sortBy
        _musicAscending.value = ascending
        scanMusicLibrary()
    }

    fun toggleMusicOfflineOnly(offlineOnly: Boolean) {
        _musicOfflineOnly.value = offlineOnly
        scanMusicLibrary()
    }

    fun scanMusicLibrary() {
        viewModelScope.launch {
            _musicLoading.value = true
            val tracks = mediaMetadata.scanMusicLibrary(
                appMediaDir = repository.mediaDir,
                sortBy = _musicSortBy.value,
                ascending = _musicAscending.value,
                offlineOnly = _musicOfflineOnly.value
            )
            _musicTracks.value = tracks
            _musicLoading.value = false
        }
    }

    fun playFromMusicLibrary(
        playlist: List<FileNode>,
        index: Int,
        startShuffled: Boolean = false,
        playlistLabel: String = ""
    ) {
        if (playlist.isEmpty()) return
        val safeIdx = index.coerceIn(0, playlist.lastIndex)
        val prefs = preferences.value
        AudioPlaybackController.playQueue(
            context = getApplication<Application>(),
            items = playlist,
            initialIndex = safeIdx,
            startShuffled = startShuffled,
            playlistLabel = playlistLabel,
            eqEnabled = prefs.eqEnabled,
            eqPreampDb = prefs.eqPreampDb,
            eqBandsDb = prefs.eqBandsDb,
            crossfadeSeconds = prefs.crossfadeSeconds
        )
        _showMusicLibrary.value = false
        _viewerTarget.value = ViewerTarget.AudioPlayer(
            initialIndex = safeIdx,
            items = playlist,
            startShuffled = startShuffled,
            playlistLabel = playlistLabel
        )
    }

    fun playVideoPlaylist(playlist: List<FileNode>, index: Int = 0) {
        if (playlist.isEmpty()) return
        val safeIdx = index.coerceIn(0, playlist.lastIndex)
        _showMusicLibrary.value = false
        _viewerTarget.value = ViewerTarget.VideoPlayer(
            node = playlist[safeIdx],
            playlist = playlist,
            initialIndex = safeIdx
        )
    }

    fun stopAudioPlayback() {
        AudioPlaybackController.stopAndDismiss()
        if (_viewerTarget.value is ViewerTarget.AudioPlayer) {
            _viewerTarget.value = null
        }
    }

    fun playFolderAudio(paneId: PaneId, folderNode: FileNode? = null, shuffle: Boolean = false) {
        val pane = getPane(paneId)
        val selectedFolder = if (folderNode == null) {
            selectedNodes(paneId).singleOrNull()?.takeIf { it.isDirectory }
        } else null
        val effectiveFolder = folderNode ?: selectedFolder
        val targetPath = effectiveFolder?.path ?: pane.currentPath
        val targetUri = effectiveFolder?.uri ?: pane.currentUri
        val targetBackend = effectiveFolder?.backend ?: pane.backend
        val targetLabel = effectiveFolder?.name ?: pane.currentLabel
        viewModelScope.launch {
            val result = repository.listDirectory(
                path = targetPath,
                uri = targetUri,
                backend = targetBackend,
                rootEnabled = effectiveRootEnabled()
            )
            result.fold(
                onSuccess = { list ->
                    val audio = list.filter { !it.isDirectory && it.category == FileCategory.AUDIO }
                        .sortedBy { it.name.lowercase(Locale.ROOT) }
                    if (audio.isEmpty()) {
                        _events.tryEmit(UiEvent.Snackbar("No audio files found in $targetLabel"))
                    } else {
                        clearSelection(paneId)
                        playFromMusicLibrary(
                            playlist = audio,
                            index = 0,
                            startShuffled = shuffle,
                            playlistLabel = targetLabel
                        )
                    }
                },
                onFailure = {
                    _events.tryEmit(UiEvent.Snackbar(it.message ?: "Unable to read folder", isError = true))
                }
            )
        }
    }

    fun refreshPlaylists() {
        viewModelScope.launch {
            _audioPlaylists.value = playlistRepository.loadPlaylists(MediaPlaylistKind.AUDIO)
            _videoPlaylists.value = playlistRepository.loadPlaylists(MediaPlaylistKind.VIDEO)
        }
    }

    fun createPlaylist(name: String, kind: MediaPlaylistKind, initial: List<FileNode> = emptyList()) {
        viewModelScope.launch {
            val created = playlistRepository.createPlaylist(name, kind, initial)
            if (kind == MediaPlaylistKind.AUDIO) {
                _audioPlaylists.value = playlistRepository.loadPlaylists(MediaPlaylistKind.AUDIO)
            } else {
                _videoPlaylists.value = playlistRepository.loadPlaylists(MediaPlaylistKind.VIDEO)
            }
            _events.tryEmit(UiEvent.Snackbar("Created playlist \"${created.name}\""))
        }
    }

    fun renamePlaylist(playlistId: String, newName: String) {
        viewModelScope.launch {
            playlistRepository.renamePlaylist(playlistId, newName)
            refreshPlaylists()
            _events.tryEmit(UiEvent.Snackbar("Renamed playlist"))
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            playlistRepository.deletePlaylist(playlistId)
            refreshPlaylists()
            _events.tryEmit(UiEvent.Snackbar("Deleted playlist"))
        }
    }

    fun addNodesToPlaylist(playlistId: String, nodes: List<FileNode>) {
        viewModelScope.launch {
            val addedCount = playlistRepository.addNodesToPlaylist(playlistId, nodes)
            refreshPlaylists()
            _events.tryEmit(
                UiEvent.Snackbar(
                    if (addedCount > 0) "Added $addedCount item(s) to playlist"
                    else "Already in playlist"
                )
            )
        }
    }

    fun removeFromPlaylist(playlistId: String, entryId: String) {
        viewModelScope.launch {
            playlistRepository.removeEntryFromPlaylist(playlistId, entryId)
            refreshPlaylists()
        }
    }

    fun moveInPlaylist(playlistId: String, fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            playlistRepository.moveEntryInPlaylist(playlistId, fromIndex, toIndex)
            refreshPlaylists()
        }
    }

    fun exportPlaylistM3u8(playlist: MediaPlaylist) {
        viewModelScope.launch {
            playlistRepository.exportPlaylistAsM3u8(playlist).fold(
                onSuccess = { outFile ->
                    refreshBoth()
                    _events.tryEmit(UiEvent.Snackbar("Exported Playlists/${outFile.name}"))
                },
                onFailure = {
                    _events.tryEmit(UiEvent.Snackbar(it.message ?: "M3U8 export failed", isError = true))
                }
            )
        }
    }

    fun importM3uFromNode(node: FileNode) {
        viewModelScope.launch {
            repository.materializeLocalCacheFile(node, effectiveRootEnabled()).fold(
                onSuccess = { file ->
                    playlistRepository.importM3uPlaylist(file, MediaPlaylistKind.AUDIO).fold(
                        onSuccess = { pl ->
                            _audioPlaylists.value = playlistRepository.loadPlaylists(MediaPlaylistKind.AUDIO)
                            _showMusicLibrary.value = true
                            _events.tryEmit(UiEvent.Snackbar("Imported playlist \"${pl.name}\" (${pl.entries.size} tracks)"))
                        },
                        onFailure = {
                            _events.tryEmit(UiEvent.Snackbar(it.message ?: "Invalid playlist file", isError = true))
                        }
                    )
                },
                onFailure = {
                    _events.tryEmit(UiEvent.Snackbar(it.message ?: "Could not read playlist", isError = true))
                }
            )
        }
    }

    fun toggleFavorite(node: FileNode) {
        viewModelScope.launch {
            val isNowFav = playlistRepository.toggleFavorite(node.id)
            _favoriteIds.value = playlistRepository.loadFavoriteIds()
            _events.tryEmit(UiEvent.Snackbar(if (isNowFav) "Added to Favorites" else "Removed from Favorites"))
        }
    }

    fun updateNowPlaying(snapshot: NowPlayingSnapshot?) {
        _nowPlaying.value = snapshot
    }

    fun reopenNowPlaying() {
        val snap = _nowPlaying.value ?: return
        if (snap.items.isEmpty()) return
        _showMusicLibrary.value = false
        _viewerTarget.value = ViewerTarget.AudioPlayer(
            initialIndex = snap.currentIndex.coerceIn(0, snap.items.lastIndex),
            items = snap.items,
            playlistLabel = snap.playlistLabel
        )
    }

    fun saveVideoPosition(nodeId: String, positionMs: Long, durationMs: Long) {
        viewModelScope.launch {
            playlistRepository.saveVideoPosition(nodeId, positionMs, durationMs)
        }
    }

    suspend fun getVideoResumePosition(nodeId: String): Long =
        playlistRepository.getVideoResumePosition(nodeId)

    /**
     * Handles native Android ACTION_VIEW intents when PaneVault is selected as
     * the default or "Open with" music player, video player, or M3U/M3U8 playlist handler.
     */
    fun handleExternalMediaIntent(intent: Intent) {
        val uri = intent.data ?: return
        viewModelScope.launch {
            val displayName = repository.queryDisplayName(uri)
                ?: uri.lastPathSegment?.substringAfterLast('/')
                ?: "media_item"
            val ext = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            val mime = (intent.type
                ?: getApplication<Application>().contentResolver.getType(uri)
                ?: FileClassifier.mimeTypeForExtension(ext)).lowercase(Locale.ROOT)
            val sizeBytes = repository.queryFileSize(uri).coerceAtLeast(0L)
            val isLocalFileUri = uri.scheme.equals("file", ignoreCase = true)
            val path = if (isLocalFileUri) uri.path ?: displayName else uri.toString()
            val backend = if (isLocalFileUri) BackendType.LOCAL else BackendType.SAF

            val isPlaylist = ext == "m3u" || ext == "m3u8" || mime.contains("mpegurl")
            val isVideo = mime.startsWith("video/") || FileClassifier.classifyExtension(ext) == FileCategory.VIDEO
            val category = when {
                isVideo -> FileCategory.VIDEO
                isPlaylist -> FileCategory.TEXT_CODE
                else -> FileCategory.AUDIO
            }

            val externalNode = FileNode(
                id = "ext:$uri",
                name = displayName,
                path = path,
                uri = uri,
                isDirectory = false,
                sizeBytes = sizeBytes,
                lastModifiedMillis = System.currentTimeMillis(),
                mimeType = mime,
                extension = ext,
                category = category,
                backend = backend
            )

            _showMusicLibrary.value = false
            _showAddonManager.value = false
            _showThemeStudio.value = false

            when {
                isPlaylist -> importM3uFromNode(externalNode)
                isVideo -> _viewerTarget.value = ViewerTarget.VideoPlayer(
                    node = externalNode,
                    playlist = listOf(externalNode),
                    initialIndex = 0
                )
                else -> playFromMusicLibrary(
                    playlist = listOf(externalNode),
                    index = 0,
                    startShuffled = false,
                    playlistLabel = "External Audio"
                )
            }
        }
    }

    fun shareFile(file: File) {
        val node = repository.fileNodeFromLocal(file)
        shareNode(node)
    }

    fun onClipExported(file: File) {
        refreshBoth()
        _events.tryEmit(UiEvent.Snackbar("Exported clip: ${file.name}"))
    }

    // -------------------------------------------------------------------------
    // Add-on Packages Management & Execution
    // -------------------------------------------------------------------------

    fun openAddonManager() {
        _showAddonManager.value = true
        viewModelScope.launch {
            _addons.value = addonRepository.loadInstalledAddons()
        }
    }

    fun closeAddonManager() {
        _showAddonManager.value = false
    }

    fun getAddonsReadmeText(): String {
        val file = File(addonRepository.workspaceAddonsDir, "ADDONS_README.md")
        return if (file.exists()) {
            runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("ADDONS_README.md unavailable.")
        } else {
            "Place .pvaddon packages inside Addons/ or tap Import Package to load custom tools."
        }
    }

    fun installAddonFromNode(node: FileNode) {
        viewModelScope.launch {
            repository.materializeLocalCacheFile(node, effectiveRootEnabled()).fold(
                onSuccess = { localFile ->
                    addonRepository.installFromLocalFile(localFile).fold(
                        onSuccess = { pkg ->
                            _addons.value = addonRepository.loadInstalledAddons()
                            _showAddonManager.value = true
                            _events.tryEmit(UiEvent.Snackbar("Installed add-on \"${pkg.name}\" v${pkg.version}"))
                        },
                        onFailure = { err ->
                            _events.tryEmit(UiEvent.Snackbar(err.message ?: "Invalid add-on package", isError = true))
                        }
                    )
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Could not read package", isError = true))
                }
            )
        }
    }

    fun installAddonFromUri(uri: Uri) {
        viewModelScope.launch {
            val displayName = repository.queryDisplayName(uri) ?: "imported.pvaddon"
            addonRepository.installFromUri(uri, displayName).fold(
                onSuccess = { pkg ->
                    _addons.value = addonRepository.loadInstalledAddons()
                    _events.tryEmit(UiEvent.Snackbar("Installed add-on \"${pkg.name}\" v${pkg.version}"))
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Failed to install add-on", isError = true))
                }
            )
        }
    }

    fun toggleAddonEnabled(pkg: AddonPackage, enabled: Boolean) {
        viewModelScope.launch {
            addonRepository.setAddonEnabled(pkg.id, enabled)
            _addons.value = addonRepository.loadInstalledAddons()
        }
    }

    fun uninstallAddon(pkg: AddonPackage) {
        viewModelScope.launch {
            addonRepository.uninstallAddon(pkg.id).fold(
                onSuccess = {
                    _addons.value = addonRepository.loadInstalledAddons()
                    _events.tryEmit(UiEvent.Snackbar("Uninstalled \"${pkg.name}\""))
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Uninstall failed", isError = true))
                }
            )
        }
    }

    fun createAddonTemplate() {
        viewModelScope.launch {
            addonRepository.createStarterTemplateInWorkspace().fold(
                onSuccess = { outFile ->
                    refreshBoth()
                    _events.tryEmit(UiEvent.Snackbar("Created Addons/${outFile.name}"))
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Failed to create template", isError = true))
                }
            )
        }
    }

    fun openAddonsFolder() {
        _showAddonManager.value = false
        val loc = currentLocations().firstOrNull { it.id == "app_addons" } ?: return
        navigateToLocation(_activePaneId.value, loc)
    }

    fun requestRunAddonAction(pkg: AddonPackage, action: AddonAction) {
        if (action.inputs.isNotEmpty()) {
            _pendingAddonInput.value = pkg to action
        } else {
            executeAddonAction(pkg, action, emptyMap())
        }
    }

    fun dismissAddonInput() {
        _pendingAddonInput.value = null
    }

    fun executeAddonAction(pkg: AddonPackage, action: AddonAction, inputs: Map<String, String>) {
        _pendingAddonInput.value = null
        val activePane = getActivePane()
        val selected = selectedNodes(activePane.id)
        viewModelScope.launch {
            addonExecutor.execute(
                addon = pkg,
                action = action,
                selected = selected,
                activeDirPath = activePane.currentPath,
                inputValues = inputs,
                rootEnabled = effectiveRootEnabled(),
                onApplyEqPreset = { preset ->
                    saveEqSettings(
                        enabled = true,
                        preset = preset.presetName,
                        preampDb = preset.preampDb,
                        bandsDb = preset.bandsDb
                    )
                    preset.crossfadeSeconds?.let { saveCrossfadeSeconds(it) }
                }
            ).fold(
                onSuccess = { result ->
                    if (result is AddonExecutionResult.TextPreview && result.savedPath != null) {
                        refreshBoth()
                    } else if (result is AddonExecutionResult.StatusMessage && result.refreshPanes) {
                        refreshBoth()
                    }
                    _addonResult.value = result
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Add-on action failed", isError = true))
                }
            )
        }
    }

    fun dismissAddonResult() {
        _addonResult.value = null
    }

    fun saveAddonTextOutput(fileName: String, content: String, toOpposite: Boolean) {
        val targetPane = if (toOpposite) getOppositePane() else getActivePane()
        viewModelScope.launch {
            if (targetPane.backend == BackendType.LOCAL) {
                runCatching {
                    val dir = File(targetPane.currentPath).takeIf { it.exists() && it.canWrite() }
                        ?: repository.documentsDir
                    val safeName = fileName.replace(Regex("[/\\\\:*?\"<>|]"), "_").trim().trim('.')
                        .ifBlank { "addon_output.txt" }
                    val outFile = File(dir, safeName)
                    if (!outFile.canonicalPath.startsWith(dir.canonicalPath + File.separator)) {
                        throw SecurityException("Blocked invalid output path")
                    }
                    outFile.writeText(content, Charsets.UTF_8)
                    outFile
                }.fold(
                    onSuccess = { outFile ->
                        _addonResult.value = null
                        refreshBoth()
                        _events.tryEmit(UiEvent.Snackbar("Saved ${outFile.name} to ${targetPane.currentLabel}"))
                    },
                    onFailure = { err ->
                        _events.tryEmit(UiEvent.Snackbar(err.message ?: "Save failed", isError = true))
                    }
                )
            } else {
                _events.tryEmit(UiEvent.Snackbar("Switch target pane to a writable local folder to save", isError = true))
            }
        }
    }

    fun applyBatchRename(items: List<RenamePreviewItem>) {
        _addonResult.value = null
        val activePane = getActivePane()
        val nodesById = selectedNodes(activePane.id).associateBy { it.id }
        viewModelScope.launch {
            var count = 0
            items.forEach { item ->
                val node = nodesById[item.nodeId] ?: return@forEach
                if (item.newName != item.oldName) {
                    if (repository.renameNode(node, item.newName, effectiveRootEnabled()).isSuccess) {
                        count++
                    }
                }
            }
            clearSelection(activePane.id)
            refreshBoth()
            _events.tryEmit(UiEvent.Snackbar("Renamed $count item(s)"))
        }
    }

    // -------------------------------------------------------------------------
    // Custom Theme Studio (.pvtheme) Management
    // -------------------------------------------------------------------------

    fun openThemeStudio() {
        _showThemeStudio.value = true
        viewModelScope.launch {
            _installedThemes.value = themeRepository.loadInstalledThemes()
        }
    }

    fun closeThemeStudio() {
        _showThemeStudio.value = false
    }

    fun openThemesFolder() {
        _showThemeStudio.value = false
        val loc = currentLocations().firstOrNull { it.id == "app_themes" } ?: return
        navigateToLocation(_activePaneId.value, loc)
    }

    fun openFontsFolder() {
        _showThemeStudio.value = false
        val loc = currentLocations().firstOrNull { it.id == "app_fonts" } ?: return
        navigateToLocation(_activePaneId.value, loc)
    }

    fun applyCustomTheme(spec: CustomThemeSpec) {
        viewModelScope.launch {
            prefsRepo.setActiveCustomThemeId(spec.id)
            prefsRepo.setThemeMode(if (spec.isDark) ThemeMode.DARK else ThemeMode.LIGHT)
            prefsRepo.setActiveUiFontId(spec.uiFontId)
            prefsRepo.setActiveMonoFontId(spec.monoFontId)
            _events.tryEmit(UiEvent.Snackbar("Applied theme \"${spec.name}\""))
        }
    }

    fun saveAndApplyCustomTheme(spec: CustomThemeSpec) {
        viewModelScope.launch {
            themeRepository.saveCustomTheme(spec).fold(
                onSuccess = { saved ->
                    _installedThemes.value = themeRepository.loadInstalledThemes()
                    prefsRepo.setActiveCustomThemeId(saved.id)
                    prefsRepo.setThemeMode(if (saved.isDark) ThemeMode.DARK else ThemeMode.LIGHT)
                    prefsRepo.setActiveUiFontId(saved.uiFontId)
                    prefsRepo.setActiveMonoFontId(saved.monoFontId)
                    _events.tryEmit(UiEvent.Snackbar("Saved & applied \"${saved.name}\""))
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Failed to save theme", isError = true))
                }
            )
        }
    }

    fun exportThemeToWorkspace(spec: CustomThemeSpec) {
        viewModelScope.launch {
            themeRepository.exportThemeToWorkspace(spec).fold(
                onSuccess = { file ->
                    refreshBoth()
                    _events.tryEmit(UiEvent.Snackbar("Exported Themes/${file.name}"))
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Export failed", isError = true))
                }
            )
        }
    }

    fun exportThemeToUri(spec: CustomThemeSpec, destUri: Uri) {
        viewModelScope.launch {
            themeRepository.exportThemeToUri(spec, destUri).fold(
                onSuccess = {
                    _events.tryEmit(UiEvent.Snackbar("Exported \"${spec.name}.pvtheme\""))
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Export failed", isError = true))
                }
            )
        }
    }

    fun shareTheme(spec: CustomThemeSpec) {
        viewModelScope.launch {
            themeRepository.exportThemeToWorkspace(spec).fold(
                onSuccess = { file ->
                    val node = repository.fileNodeFromLocal(file)
                    shareNode(node)
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Share failed", isError = true))
                }
            )
        }
    }

    fun importThemeFromNode(node: FileNode) {
        viewModelScope.launch {
            repository.materializeLocalCacheFile(node, effectiveRootEnabled()).fold(
                onSuccess = { file ->
                    themeRepository.importThemeFromFile(file).fold(
                        onSuccess = { spec ->
                            _installedThemes.value = themeRepository.loadInstalledThemes()
                            prefsRepo.setActiveCustomThemeId(spec.id)
                            prefsRepo.setThemeMode(if (spec.isDark) ThemeMode.DARK else ThemeMode.LIGHT)
                            prefsRepo.setActiveUiFontId(spec.uiFontId)
                            prefsRepo.setActiveMonoFontId(spec.monoFontId)
                            _showThemeStudio.value = true
                            _events.tryEmit(UiEvent.Snackbar("Installed & applied \"${spec.name}\""))
                        },
                        onFailure = { err ->
                            _events.tryEmit(UiEvent.Snackbar(err.message ?: "Invalid .pvtheme file", isError = true))
                        }
                    )
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Could not read theme file", isError = true))
                }
            )
        }
    }

    fun importThemeFromUri(uri: Uri) {
        viewModelScope.launch {
            themeRepository.importThemeFromUri(uri).fold(
                onSuccess = { spec ->
                    _installedThemes.value = themeRepository.loadInstalledThemes()
                    prefsRepo.setActiveCustomThemeId(spec.id)
                    prefsRepo.setThemeMode(if (spec.isDark) ThemeMode.DARK else ThemeMode.LIGHT)
                    prefsRepo.setActiveUiFontId(spec.uiFontId)
                    prefsRepo.setActiveMonoFontId(spec.monoFontId)
                    _events.tryEmit(UiEvent.Snackbar("Installed & applied \"${spec.name}\""))
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Failed to import .pvtheme", isError = true))
                }
            )
        }
    }

    fun deleteCustomTheme(spec: CustomThemeSpec) {
        viewModelScope.launch {
            themeRepository.deleteTheme(spec.id).fold(
                onSuccess = {
                    if (preferences.value.activeCustomThemeId == spec.id) {
                        prefsRepo.setActiveCustomThemeId("")
                    }
                    _installedThemes.value = themeRepository.loadInstalledThemes()
                    _events.tryEmit(UiEvent.Snackbar("Deleted theme \"${spec.name}\""))
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Delete failed", isError = true))
                }
            )
        }
    }

    fun importWallpaperForTheme(uri: Uri, themeIdHint: String, onReady: (String) -> Unit) {
        viewModelScope.launch {
            themeRepository.importWallpaperFromUri(uri, themeIdHint).fold(
                onSuccess = { path ->
                    onReady(path)
                    _events.tryEmit(UiEvent.Snackbar("Loaded custom background image"))
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Could not import image", isError = true))
                }
            )
        }
    }

    fun installFontFromNode(node: FileNode) {
        viewModelScope.launch {
            repository.materializeLocalCacheFile(node, effectiveRootEnabled()).fold(
                onSuccess = { file ->
                    fontRepository.installFontFromFile(file).fold(
                        onSuccess = { info ->
                            _installedFonts.value = fontRepository.loadInstalledFonts()
                            prefsRepo.setActiveUiFontId(info.id)
                            _showThemeStudio.value = true
                            _events.tryEmit(UiEvent.Snackbar("Installed & applied font \"${info.displayName}\" (${info.format})"))
                        },
                        onFailure = { err ->
                            _events.tryEmit(UiEvent.Snackbar(err.message ?: "Invalid font file", isError = true))
                        }
                    )
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Could not read font file", isError = true))
                }
            )
        }
    }

    fun installFontFromUri(uri: Uri) {
        viewModelScope.launch {
            val name = repository.queryDisplayName(uri) ?: "custom_font.ttf"
            fontRepository.installFontFromUri(uri, name).fold(
                onSuccess = { info ->
                    _installedFonts.value = fontRepository.loadInstalledFonts()
                    _events.tryEmit(UiEvent.Snackbar("Installed font \"${info.displayName}\" (${info.format})"))
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Font install failed", isError = true))
                }
            )
        }
    }

    fun setActiveUiFont(fontId: String) {
        viewModelScope.launch {
            prefsRepo.setActiveUiFontId(fontId)
            _events.tryEmit(UiEvent.Snackbar("Updated UI font"))
        }
    }

    fun setActiveMonoFont(fontId: String) {
        viewModelScope.launch {
            prefsRepo.setActiveMonoFontId(fontId)
            _events.tryEmit(UiEvent.Snackbar("Updated monospace font"))
        }
    }

    fun deleteInstalledFont(fontInfo: InstalledFontInfo) {
        viewModelScope.launch {
            fontRepository.deleteFont(fontInfo).fold(
                onSuccess = {
                    if (preferences.value.activeUiFontId == fontInfo.id) prefsRepo.setActiveUiFontId("")
                    if (preferences.value.activeMonoFontId == fontInfo.id) prefsRepo.setActiveMonoFontId("")
                    _installedFonts.value = fontRepository.loadInstalledFonts()
                    _events.tryEmit(UiEvent.Snackbar("Removed font \"${fontInfo.displayName}\""))
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Could not remove font", isError = true))
                }
            )
        }
    }

    // -------------------------------------------------------------------------
    // Background Full-Storage Media Auto-Scan & Video Library
    // -------------------------------------------------------------------------

    fun autoScanMediaBackground() {
        viewModelScope.launch {
            _musicLoading.value = true
            _videoLoading.value = true
            val tracks = mediaMetadata.scanMusicLibrary(
                appMediaDir = repository.mediaDir,
                sortBy = _musicSortBy.value,
                ascending = _musicAscending.value,
                offlineOnly = _musicOfflineOnly.value
            )
            _musicTracks.value = tracks
            _musicLoading.value = false

            val videos = mediaMetadata.scanVideoLibrary(repository.mediaDir)
            _videoItems.value = videos
            _videoLoading.value = false
        }
    }

    fun openVideoLibrary() {
        _showVideoLibrary.value = true
        scanVideoLibrary()
    }

    fun closeVideoLibrary() {
        _showVideoLibrary.value = false
    }

    fun scanVideoLibrary() {
        viewModelScope.launch {
            _videoLoading.value = true
            _videoItems.value = mediaMetadata.scanVideoLibrary(repository.mediaDir)
            _videoLoading.value = false
        }
    }

    fun playFromVideoLibrary(videos: List<FileNode>, index: Int) {
        if (videos.isEmpty()) return
        val safeIdx = index.coerceIn(0, videos.lastIndex)
        _showVideoLibrary.value = false
        _viewerTarget.value = ViewerTarget.VideoPlayer(
            node = videos[safeIdx],
            playlist = videos,
            initialIndex = safeIdx
        )
    }

    // -------------------------------------------------------------------------
    // App & Package Manager (.APK / .APKM / .XAPK / Installed Apps)
    // -------------------------------------------------------------------------

    fun openAppManager() {
        _showAppManager.value = true
        refreshInstalledApps()
    }

    fun closeAppManager() {
        _showAppManager.value = false
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            _appsLoading.value = true
            _installedApps.value = appPackageRepository.loadLaunchableApps()
            _appsLoading.value = false
        }
    }

    fun inspectPackageNode(node: FileNode) {
        viewModelScope.launch {
            repository.materializeLocalCacheFile(node, effectiveRootEnabled()).fold(
                onSuccess = { localFile ->
                    appPackageRepository.inspectPackageFile(localFile).fold(
                        onSuccess = { result -> _inspectingPackage.value = result },
                        onFailure = { err ->
                            _events.tryEmit(UiEvent.Snackbar(err.message ?: "Failed to parse package", isError = true))
                        }
                    )
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Cannot read package", isError = true))
                }
            )
        }
    }

    fun dismissPackageInspector() {
        _inspectingPackage.value = null
    }

    fun exportInstalledAppToActivePane(app: InstalledAppInfo, format: String) {
        val destPane = getActivePane()
        val destDir = File(destPane.currentPath).takeIf { it.exists() && it.canWrite() }
            ?: repository.archivesDir
        viewModelScope.launch {
            appPackageRepository.exportInstalledApp(app, destDir, format).fold(
                onSuccess = { file ->
                    refreshBoth()
                    _events.tryEmit(UiEvent.Snackbar("Exported ${file.name} → ${destPane.currentLabel}"))
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Export failed", isError = true))
                }
            )
        }
    }

    fun openSystemAppInfo(packageName: String) {
        _events.tryEmit(UiEvent.LaunchIntent(appPackageRepository.openSystemAppInfoIntent(packageName), "App Info"))
    }

    fun requestUninstallApp(packageName: String) {
        _events.tryEmit(UiEvent.LaunchIntent(appPackageRepository.openSystemUninstallIntent(packageName), "Uninstall App"))
    }

    fun openApkExternally(file: File) {
        _events.tryEmit(UiEvent.LaunchIntent(appPackageRepository.openExternalFileViewIntent(file), "Open Package"))
    }

    fun clearAppCacheRoot(app: InstalledAppInfo) {
        viewModelScope.launch {
            appPackageRepository.clearAppCacheRoot(app.packageName).fold(
                onSuccess = { _events.tryEmit(UiEvent.Snackbar("Cleared cache for ${app.appName}")) },
                onFailure = { _events.tryEmit(UiEvent.Snackbar(it.message ?: "Root cache clear failed", isError = true)) }
            )
        }
    }

    fun clearAppDataRoot(app: InstalledAppInfo) {
        viewModelScope.launch {
            appPackageRepository.clearAppDataRoot(app.packageName).fold(
                onSuccess = { _events.tryEmit(UiEvent.Snackbar("Wiped data for ${app.appName}")) },
                onFailure = { _events.tryEmit(UiEvent.Snackbar(it.message ?: "Root data wipe failed", isError = true)) }
            )
        }
    }

    // -------------------------------------------------------------------------
    // Touch-and-Hold Context Menu, Clipboard (Cut/Copy/Paste) & Opposite Info
    // -------------------------------------------------------------------------

    fun openContextMenu(paneId: PaneId, node: FileNode, anchorX: Int? = null, anchorY: Int? = null) {
        _activePaneId.value = paneId
        _contextMenuTarget.value = ContextMenuRequest(
            paneId = paneId,
            node = node,
            anchorX = anchorX,
            anchorY = anchorY
        )
    }

    fun dismissContextMenu() {
        _contextMenuTarget.value = null
    }

    fun setClipboard(paneId: PaneId, nodes: List<FileNode>, isCut: Boolean) {
        if (nodes.isEmpty()) return
        _clipboard.value = ClipboardState(paneId = paneId, nodes = nodes, isCut = isCut)
        _events.tryEmit(
            UiEvent.Snackbar("${if (isCut) "Cut" else "Copied"} ${nodes.size} item(s) to clipboard")
        )
    }

    fun pasteClipboardIntoPane(destPaneId: PaneId) {
        val clip = _clipboard.value ?: return
        val destPane = getPane(destPaneId)
        val items = clip.nodes
        val move = clip.isCut
        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            val tracker = TransferTracker(
                title = "${if (move) "Moving" else "Pasting"} into ${destPane.currentLabel}",
                totalFiles = items.size
            )
            var successCount = 0
            var cancelled = false
            try {
                val plan = repository.estimateTransferPlan(items) { n, f, b -> tracker.emitScanning(n, f, b) }
                tracker.updateTotals(plan.totalFiles, plan.totalBytes)
                val rootOn = effectiveRootEnabled()
                items.forEach { src ->
                    val res = repository.copyOrMoveNode(src, destPane, move, rootOn) { n, d, f ->
                        tracker.onDelta(n, d, f)
                    }
                    if (res.isSuccess) successCount++
                }
                if (move && successCount > 0) _clipboard.value = null
            } catch (_: CancellationException) {
                cancelled = true
            } finally {
                _transferProgress.value = null
                transferJob = null
                followArchiveRedirectIfNeeded(destPaneId)
                refreshBoth()
                if (!cancelled) {
                    _events.tryEmit(UiEvent.Snackbar("${if (move) "Moved" else "Pasted"} $successCount/${items.size} item(s)"))
                }
            }
        }
    }

    fun displayInfoInOppositePane(sourcePaneId: PaneId, node: FileNode) {
        val oppId = sourcePaneId.opposite()
        viewModelScope.launch {
            repository.inspectProperties(node, effectiveRootEnabled()).fold(
                onSuccess = { info ->
                    paneFlow(oppId).update { it.copy(pinnedInfo = info) }
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Unable to read info", isError = true))
                }
            )
        }
    }

    fun clearPinnedInfo(paneId: PaneId) {
        paneFlow(paneId).update { it.copy(pinnedInfo = null) }
    }

    fun selectSingleNode(paneId: PaneId, nodeId: String) {
        _activePaneId.value = paneId
        paneFlow(paneId).update { it.copy(selectedIds = setOf(nodeId)) }
    }

    // -------------------------------------------------------------------------
    // Windows 11 Settings & Workspace Visibility Controls
    // -------------------------------------------------------------------------

    fun setUiFontScale(scale: Float) {
        viewModelScope.launch { prefsRepo.setUiFontScale(scale) }
    }

    fun setFileListFontScale(scale: Float) {
        viewModelScope.launch { prefsRepo.setFileListFontScale(scale) }
    }

    fun setHideBottomActionBar(hide: Boolean) {
        viewModelScope.launch { prefsRepo.setHideBottomActionBar(hide) }
    }

    fun setShowTopQuickActions(show: Boolean) {
        viewModelScope.launch { prefsRepo.setShowTopQuickActions(show) }
    }

    fun setShowMiniPlayerBar(show: Boolean) {
        viewModelScope.launch { prefsRepo.setShowMiniPlayerBar(show) }
    }

    fun setShowPaneFooter(show: Boolean) {
        viewModelScope.launch { prefsRepo.setShowPaneFooter(show) }
    }

    fun setShowPathBar(show: Boolean) {
        viewModelScope.launch { prefsRepo.setShowPathBar(show) }
    }

    fun setShowFuturisticHud(show: Boolean) {
        viewModelScope.launch { prefsRepo.setShowFuturisticHud(show) }
    }

    fun setKeepVideoScreenOn(keepOn: Boolean) {
        viewModelScope.launch { prefsRepo.setKeepVideoScreenOn(keepOn) }
    }

    fun setAutoBackgroundMediaScan(auto: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoBackgroundMediaScan(auto) }
    }

    fun setConfirmDelete(confirm: Boolean) {
        viewModelScope.launch { prefsRepo.setConfirmDelete(confirm) }
    }

    // -------------------------------------------------------------------------
    // Desktop Keyboard, Drag-Drop & Multi-Window Support
    // -------------------------------------------------------------------------

    fun importUrisIntoPane(paneId: PaneId, uris: List<Uri>) {
        if (uris.isEmpty()) return
        _activePaneId.value = paneId
        importUrisIntoActivePane(uris)
    }

    fun transferDraggedNodeToPane(sourcePaneName: String, nodeId: String, destPaneId: PaneId) {
        val sourceId = runCatching { PaneId.valueOf(sourcePaneName) }.getOrNull() ?: return
        if (sourceId == destPaneId) return
        val sourcePane = getPane(sourceId)
        val sourceList = if (sourcePane.viewMode == PaneViewMode.TREE) {
            sourcePane.treeRows.filter { !it.isDriveRoot }.map { it.node }
        } else {
            sourcePane.files
        }
        val items = if (nodeId in sourcePane.selectedIds && sourcePane.selectedIds.size > 1) {
            selectedNodes(sourceId)
        } else {
            listOfNotNull(sourceList.firstOrNull { it.id == nodeId })
        }
        if (items.isEmpty()) return
        _clipboard.value = ClipboardState(paneId = sourceId, nodes = items, isCut = false)
        pasteClipboardIntoPane(destPaneId)
    }

    fun openActiveOrSelectedInEditor() {
        val pane = getActivePane()
        val node = selectedNodes(pane.id).firstOrNull { !it.isDirectory }
            ?: pane.files.firstOrNull { !it.isDirectory }
            ?: return
        when (node.category) {
            FileCategory.TEXT_CODE -> openNodeViewer(pane, node)
            FileCategory.BINARY -> openHexEditor(node)
            FileCategory.AUDIO, FileCategory.VIDEO, FileCategory.IMAGE -> openMetadataEditor(node, false)
            else -> openNodeViewer(pane, node)
        }
    }

    // -------------------------------------------------------------------------
    // Disk Map Analyzer, Advanced Search & Duplicate Finder/Fixer
    // -------------------------------------------------------------------------

    fun openDiskMap(
        paneId: PaneId = _activePaneId.value,
        overridePath: String? = null,
        overrideUri: Uri? = null,
        overrideLabel: String? = null
    ) {
        val pane = getPane(paneId)
        val targetPath = overridePath ?: pane.currentPath
        val targetUri = overrideUri ?: pane.currentUri
        val targetLabel = overrideLabel ?: pane.currentLabel
        _showDiskMap.value = true
        diskMapJob?.cancel()
        diskMapJob = viewModelScope.launch {
            _diskMapLoading.value = true
            _diskMapStatus.value = "Scanning $targetLabel…"
            WorkspaceToolsEngine.analyzeDiskMap(
                context = getApplication(),
                repository = repository,
                path = targetPath,
                uri = targetUri,
                backend = pane.backend,
                label = targetLabel,
                rootEnabled = effectiveRootEnabled(),
                onProgress = { name, items, bytes ->
                    _diskMapStatus.value = "Scanning $name ($items entries • ${FileClassifier.formatBytes(bytes)})"
                }
            ).fold(
                onSuccess = { analysis ->
                    _diskMapAnalysis.value = analysis
                    _diskMapStatus.value = ""
                },
                onFailure = { err ->
                    if (err !is CancellationException) {
                        _events.tryEmit(UiEvent.Snackbar(err.message ?: "Disk Map failed", isError = true))
                    }
                }
            )
            _diskMapLoading.value = false
        }
    }

    fun closeDiskMap() {
        diskMapJob?.cancel()
        _showDiskMap.value = false
    }

    fun openAdvancedSearch() {
        _showAdvancedSearch.value = true
    }

    fun runAdvancedSearch(paneId: PaneId, criteria: AdvancedSearchCriteria) {
        val pane = getPane(paneId)
        advSearchJob?.cancel()
        advSearchJob = viewModelScope.launch {
            _advSearchRunning.value = true
            _advSearchResults.value = emptyList()
            _advSearchProgress.value = AdvancedSearchProgress(pane.currentLabel, 0, 0)
            WorkspaceToolsEngine.advancedSearch(
                context = getApplication(),
                repository = repository,
                rootPath = pane.currentPath,
                rootUri = pane.currentUri,
                backend = pane.backend,
                criteria = criteria,
                rootEnabled = effectiveRootEnabled(),
                onProgress = { prog -> _advSearchProgress.value = prog }
            ).fold(
                onSuccess = { list ->
                    _advSearchResults.value = list
                },
                onFailure = { err ->
                    if (err !is CancellationException) {
                        _events.tryEmit(UiEvent.Snackbar(err.message ?: "Search failed", isError = true))
                    }
                }
            )
            _advSearchRunning.value = false
        }
    }

    fun cancelAdvancedSearch() {
        advSearchJob?.cancel()
        _advSearchRunning.value = false
    }

    fun closeAdvancedSearch() {
        advSearchJob?.cancel()
        _showAdvancedSearch.value = false
    }

    fun navigateAndSelectNode(paneId: PaneId, node: FileNode) {
        val pane = getPane(paneId)
        val vp = repository.parseArchiveVirtualPath(node.path)
        val parentPath: String?
        val parentLabel: String
        if (vp != null) {
            val parentSub = vp.second.substringBeforeLast('/', "")
            parentPath = if (parentSub.isEmpty()) "${vp.first}!/" else "${vp.first}!/$parentSub"
            parentLabel = parentSub.substringAfterLast('/').ifBlank { File(vp.first).name }
        } else if (node.backend == BackendType.LOCAL || node.backend == BackendType.ROOT) {
            parentPath = File(node.path).parent
            parentLabel = parentPath?.substringAfterLast('/')?.ifBlank { "/" } ?: pane.currentLabel
        } else {
            parentPath = null
            parentLabel = pane.currentLabel
        }
        if (parentPath != null) {
            if (pane.viewMode == PaneViewMode.TREE) {
                paneFlow(paneId).update { it.copy(viewMode = PaneViewMode.LIST, isGridView = false) }
            }
            loadDirectory(paneId, parentPath, node.uri ?: pane.currentUri, parentLabel, node.backend, pane.safTreeUri)
        }
        paneFlow(paneId).update { it.copy(selectedIds = setOf(node.id)) }
        _showAdvancedSearch.value = false
        _showDiskMap.value = false
    }

    fun openDuplicateFinder() {
        _showDuplicateFinder.value = true
    }

    fun startDuplicateScan(paneId: PaneId, minSizeBytes: Long = 1L) {
        val pane = getPane(paneId)
        duplicateScanJob?.cancel()
        duplicateScanJob = viewModelScope.launch {
            _dupRunning.value = true
            _dupReport.value = null
            _dupSelectedPaths.value = emptySet()
            _dupProgress.value = DuplicateProgress("Initializing…", pane.currentLabel, 0, 0, 0)
            DuplicateFinderEngine.scanForDuplicates(
                context = getApplication(),
                repository = repository,
                rootPath = pane.currentPath,
                rootUri = pane.currentUri,
                backend = pane.backend,
                rootLabel = pane.currentLabel,
                minSizeBytes = minSizeBytes,
                includeHidden = preferences.value.showHiddenFiles,
                onProgress = { prog -> _dupProgress.value = prog }
            ).fold(
                onSuccess = { report ->
                    _dupReport.value = report
                    if (report.groups.isNotEmpty()) {
                        selectDuplicatePreset(DuplicateSelectionMode.KEEP_OLDEST)
                    }
                },
                onFailure = { err ->
                    if (err !is CancellationException) {
                        _events.tryEmit(UiEvent.Snackbar(err.message ?: "Duplicate scan failed", isError = true))
                    }
                }
            )
            _dupRunning.value = false
        }
    }

    fun cancelDuplicateScan() {
        duplicateScanJob?.cancel()
        _dupRunning.value = false
    }

    fun toggleDuplicatePath(path: String) {
        _dupSelectedPaths.update { set ->
            if (path in set) set - path else set + path
        }
    }

    fun selectDuplicatePreset(mode: DuplicateSelectionMode) {
        val report = _dupReport.value ?: return
        if (mode == DuplicateSelectionMode.CLEAR) {
            _dupSelectedPaths.value = emptySet()
            return
        }
        val selected = buildSet {
            report.groups.forEach { group ->
                val sorted = when (mode) {
                    DuplicateSelectionMode.KEEP_OLDEST -> group.files.sortedBy { it.lastModifiedMillis }
                    DuplicateSelectionMode.KEEP_NEWEST -> group.files.sortedByDescending { it.lastModifiedMillis }
                    DuplicateSelectionMode.KEEP_SHORTEST_PATH -> group.files.sortedBy { it.path.length }
                    DuplicateSelectionMode.CLEAR -> group.files
                }
                sorted.drop(1).forEach { add(it.path) }
            }
        }
        _dupSelectedPaths.value = selected
    }

    fun applyDuplicateFix(deletePermanently: Boolean) {
        val report = _dupReport.value ?: return
        val selectedPaths = _dupSelectedPaths.value
        if (selectedPaths.isEmpty()) return
        val nodesToFix = report.groups.flatMap { it.files }.filter { it.path in selectedPaths }
        if (nodesToFix.isEmpty()) return

        viewModelScope.launch {
            _dupRunning.value = true
            val quarantineDir = if (deletePermanently) null else File(repository.workspaceDir, "DuplicateQuarantine")
            DuplicateFinderEngine.removeOrQuarantineDuplicates(
                context = getApplication(),
                repository = repository,
                toRemove = nodesToFix,
                quarantineDir = quarantineDir,
                rootEnabled = effectiveRootEnabled()
            ).fold(
                onSuccess = { (count, reclaimed) ->
                    val remainingGroups = report.groups.mapNotNull { g ->
                        val remFiles = g.files.filterNot { it.path in selectedPaths }
                        if (remFiles.size > 1) g.copy(files = remFiles) else null
                    }
                    _dupReport.value = report.copy(
                        groups = remainingGroups,
                        totalDuplicateFiles = remainingGroups.sumOf { it.files.size },
                        totalWastedBytes = remainingGroups.sumOf { it.wastedBytes }
                    )
                    _dupSelectedPaths.value = emptySet()
                    refreshBoth()
                    val action = if (deletePermanently) "Deleted" else "Quarantined"
                    _events.tryEmit(
                        UiEvent.Snackbar("$action $count duplicate(s), reclaimed ${FileClassifier.formatBytes(reclaimed)}")
                    )
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Failed to remove duplicates", isError = true))
                }
            )
            _dupRunning.value = false
        }
    }

    fun closeDuplicateFinder() {
        duplicateScanJob?.cancel()
        _showDuplicateFinder.value = false
    }
}
