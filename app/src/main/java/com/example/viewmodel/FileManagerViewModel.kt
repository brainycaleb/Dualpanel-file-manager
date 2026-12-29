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
import com.example.data.InlineTelemetry
import com.example.data.LayoutMode
import com.example.data.LinuxPosixMetadataEngine
import com.example.data.OpenAsMode
import com.example.data.OperatingModeManager
import com.example.data.OperationPauseGate
import com.example.data.PaneId
import com.example.data.PaneState
import com.example.data.PaneTab
import com.example.data.PaneVaultMode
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
import com.example.data.IncomingProcessTextRequest
import com.example.data.IncomingShareMode
import com.example.data.IncomingShareRequest
import com.example.data.ebook.AnnotationEngine
import com.example.data.ebook.BookRecord
import com.example.data.ebook.IntelligenceEngine
import com.example.data.ebook.LibraryEngine
import com.example.data.ebook.ReadingEngine
import com.example.data.ebook.SyncEngine
import com.example.data.WorkspaceToolsEngine
import com.example.data.audio.AudioDspManager
import com.example.data.audio.DspPreset
import com.example.data.ops.FileOperationService
import com.example.data.ops.OperationJobItem
import com.example.data.ops.OperationJobStatus
import com.example.data.ops.LogLevel
import com.example.data.ops.OperationLog
import com.example.data.ops.OperationLogEntry
import com.example.data.ops.OperationQueueManager
import androidx.documentfile.provider.DocumentFile
import com.example.data.remote.RemoteConnectionsRepository
import com.example.data.remote.RemoteEntry
import com.example.data.remote.RemoteProfile
import com.example.data.remote.RemoteStorageClient
import com.example.data.remote.RemoteTransferProgress
import com.example.data.trash.BookmarksRepository
import com.example.data.trash.FolderBookmark
import com.example.data.trash.RecycleBinItem
import com.example.data.trash.RecycleBinRepository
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
import java.util.concurrent.ConcurrentHashMap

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
    val recycleBinRepository = RecycleBinRepository(application.applicationContext)
    val bookmarksRepository = BookmarksRepository(application.applicationContext)
    val remoteConnectionsRepository = RemoteConnectionsRepository(application.applicationContext)

    val preferences: StateFlow<AppPreferences> = prefsRepo.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppPreferences()
    )

    private val _preferencesLoaded = MutableStateFlow(false)
    val preferencesLoaded: StateFlow<Boolean> = _preferencesLoaded.asStateFlow()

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

    private val _progressDialogHidden = MutableStateFlow(false)
    val progressDialogHidden: StateFlow<Boolean> = _progressDialogHidden.asStateFlow()

    private val _transferPaused = MutableStateFlow(false)
    val transferPaused: StateFlow<Boolean> = _transferPaused.asStateFlow()

    private var activeTracker: TransferTracker? = null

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

    private val _inlineTelemetry = MutableStateFlow<Map<String, InlineTelemetry>>(emptyMap())
    val inlineTelemetry: StateFlow<Map<String, InlineTelemetry>> = _inlineTelemetry.asStateFlow()

    private val _expandedStorageLocationIds = MutableStateFlow<Set<String>>(emptySet())
    val expandedStorageLocationIds: StateFlow<Set<String>> = _expandedStorageLocationIds.asStateFlow()

    private val inlineTelemetryJobs = ConcurrentHashMap<String, Job>()
    private val inlineTelemetryStamps = ConcurrentHashMap<String, String>()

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

    val operationJobs: StateFlow<List<OperationJobItem>> = OperationQueueManager.jobs
    val operationLogs: StateFlow<List<OperationLogEntry>> = OperationLog.entries

    private val _recycleBinItems = MutableStateFlow<List<RecycleBinItem>>(emptyList())
    val recycleBinItems: StateFlow<List<RecycleBinItem>> = _recycleBinItems.asStateFlow()

    private val _bookmarks = MutableStateFlow<List<FolderBookmark>>(emptyList())
    val bookmarks: StateFlow<List<FolderBookmark>> = _bookmarks.asStateFlow()

    private val _remoteProfiles = MutableStateFlow<List<RemoteProfile>>(emptyList())
    val remoteProfiles: StateFlow<List<RemoteProfile>> = _remoteProfiles.asStateFlow()

    private val _showRecycleBin = MutableStateFlow(false)
    val showRecycleBin: StateFlow<Boolean> = _showRecycleBin.asStateFlow()

    private val _showOperationCenter = MutableStateFlow(false)
    val showOperationCenter: StateFlow<Boolean> = _showOperationCenter.asStateFlow()

    private val _showRemoteSheet = MutableStateFlow(false)
    val showRemoteSheet: StateFlow<Boolean> = _showRemoteSheet.asStateFlow()

    private val _showCommandPalette = MutableStateFlow(false)
    val showCommandPalette: StateFlow<Boolean> = _showCommandPalette.asStateFlow()

    // Native eBook & Documents Suite Engines
    val ebookLibraryEngine = LibraryEngine(application)
    val ebookReadingEngine = ReadingEngine(application)
    val ebookAnnotationEngine = AnnotationEngine(application)
    val ebookIntelligenceEngine = IntelligenceEngine(application)
    val ebookSyncEngine = SyncEngine(application, ebookLibraryEngine, ebookReadingEngine, ebookAnnotationEngine)

    private val _showDocumentsLibrary = MutableStateFlow(false)
    val showDocumentsLibrary: StateFlow<Boolean> = _showDocumentsLibrary.asStateFlow()

    private val _incomingShareRequest = MutableStateFlow<IncomingShareRequest?>(null)
    val incomingShareRequest: StateFlow<IncomingShareRequest?> = _incomingShareRequest.asStateFlow()

    private val _incomingProcessText = MutableStateFlow<IncomingProcessTextRequest?>(null)
    val incomingProcessText: StateFlow<IncomingProcessTextRequest?> = _incomingProcessText.asStateFlow()

    private val _systemFilePickerMode = MutableStateFlow(false)
    val systemFilePickerMode: StateFlow<Boolean> = _systemFilePickerMode.asStateFlow()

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

    // Per-pane cached children for instant inline tree expansion & refresh
    private val leftChildrenCache = mutableMapOf<String, List<FileNode>>()
    private val rightChildrenCache = mutableMapOf<String, List<FileNode>>()
    private val leftErrors = mutableMapOf<String, String>()
    private val rightErrors = mutableMapOf<String, String>()
    private val leftForcedArchiveIds = mutableSetOf<String>()
    private val rightForcedArchiveIds = mutableSetOf<String>()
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
            _recycleBinItems.value = recycleBinRepository.listItems()
            _bookmarks.value = bookmarksRepository.loadBookmarks()
            _remoteProfiles.value = remoteConnectionsRepository.loadProfiles()
            OperationLog.info("App", "PaneVault workspace initialized")
            AudioPlaybackController.nodeMaterializer = { node ->
                repository.materializeLocalCacheFile(node, effectiveRootEnabled())
            }
            AudioPlaybackController.metadataReader = { node ->
                mediaMetadata.readMetadata(node)
            }
            val status = rootShell.checkAvailability()
            _rootStatus.value = status
            val currentPrefs = prefsRepo.preferencesFlow.first()
            _preferencesLoaded.value = true
            if (currentPrefs.activeCustomThemeId == "ios_27_glassy") {
                prefsRepo.setActiveCustomThemeId("")
            }
            OperatingModeManager.setMode(currentPrefs.operatingMode)
            OperatingModeManager.syncValhallaLauncherVisibility(
                getApplication(),
                currentPrefs.operatingMode,
                currentPrefs.showValhallaLauncherShortcut
            )
            OperatingModeManager.syncSpFlashLauncherVisibility(
                getApplication(),
                currentPrefs.operatingMode,
                currentPrefs.showSpFlashLauncherShortcut
            )
            OperatingModeManager.syncImagerLauncherVisibility(
                getApplication(),
                currentPrefs.operatingMode,
                currentPrefs.showImagerLauncherShortcut
            )
            OperatingModeManager.syncVideoPlayerLauncherVisibility(getApplication(), currentPrefs.showVideoLauncherShortcut)
            OperatingModeManager.syncMusicPlayerLauncherVisibility(getApplication(), currentPrefs.showMusicLauncherShortcut)
            syncLoggerConfigFromPrefs(currentPrefs)
            if (currentPrefs.rootModeEnabled && status.availability != RootAvailability.AVAILABLE) {
                prefsRepo.setRootModeEnabled(false)
                OperationLog.warn("Root", "Root unavailable at startup; disabled Root Mode preference")
            }

            // Pane A opens with sanitized DPF folder expanded (Workspace, Fonts, Add-ons, Themes); Pane B opens with Media!
            val locs = repository.buildStorageLocations(
                safBookmarks = currentPrefs.safBookmarks,
                rootGranted = currentPrefs.rootModeEnabled && status.availability == RootAvailability.GRANTED
            )
            val dpfNode = locs.firstOrNull { it.id == "dpf_root" }?.toDriveNode()
            val mediaNode = locs.firstOrNull { it.id == "app_media" }?.toDriveNode()

            _leftPane.update {
                val initPath = repository.dpfDir.absolutePath
                it.copy(
                    currentPath = initPath,
                    currentLabel = "DPF",
                    backend = BackendType.LOCAL,
                    focusedDirKey = dpfNode?.id,
                    expandedKeys = setOfNotNull(dpfNode?.id),
                    breadcrumbs = buildBreadcrumbs(initPath, null, "DPF", BackendType.LOCAL),
                    tabs = listOf(PaneTab(id = "left_tab_init", label = "DPF", path = initPath, backend = BackendType.LOCAL, viewMode = PaneViewMode.TREE, focusedDirKey = dpfNode?.id)),
                    activeTabIndex = 0
                )
            }
            _rightPane.update {
                val initPath = repository.mediaDir.absolutePath
                it.copy(
                    currentPath = initPath,
                    currentLabel = "Media Files",
                    backend = BackendType.LOCAL,
                    focusedDirKey = mediaNode?.id,
                    expandedKeys = setOfNotNull(mediaNode?.id),
                    breadcrumbs = buildBreadcrumbs(initPath, null, "Media Files", BackendType.LOCAL),
                    tabs = listOf(PaneTab(id = "right_tab_init", label = "Media Files", path = initPath, backend = BackendType.LOCAL, viewMode = PaneViewMode.TREE, focusedDirKey = mediaNode?.id)),
                    activeTabIndex = 0
                )
            }

            // Rebuild initial tree skeletons and asynchronously load expanded drive roots
            rebuildTree(PaneId.LEFT, locs)
            rebuildTree(PaneId.RIGHT, locs)
            dpfNode?.let { fetchTreeChildren(PaneId.LEFT, it, locs) }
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
        ebookIntelligenceEngine.release()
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

    private fun StorageLocation.toDriveNode(): FileNode {
        val rootOk = effectiveRootEnabled()
        return FileNode(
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
            permissions = when {
                backend == BackendType.ROOT && rootOk -> "drwx"
                backend == BackendType.ROOT -> "dr-x"
                else -> "drw-"
            },
            owner = if (backend == BackendType.ROOT) "root" else "app",
            isHidden = false,
            isReadable = true,
            isWritable = if (backend == BackendType.ROOT) rootOk else (backend != BackendType.LOCAL || path != "/"),
            backend = backend
        )
    }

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
        val safeMode = if (!preferences.value.featureDualPaneEnabled) LayoutMode.SINGLE_EXPANDED else mode
        viewModelScope.launch { prefsRepo.setLayoutMode(safeMode) }
    }

    fun cycleLayoutMode() {
        if (!preferences.value.featureDualPaneEnabled) {
            _events.tryEmit(UiEvent.Snackbar("Dual-Pane Split View is disabled in Settings"))
            return
        }
        val next = when (preferences.value.layoutMode) {
            LayoutMode.SPLIT_VERTICAL -> LayoutMode.SPLIT_HORIZONTAL
            LayoutMode.SPLIT_HORIZONTAL -> LayoutMode.SINGLE_EXPANDED
            LayoutMode.SINGLE_EXPANDED -> LayoutMode.SPLIT_VERTICAL
        }
        setLayoutMode(next)
    }

    private fun guardFeature(enabled: Boolean, label: String): Boolean {
        if (!enabled) {
            _events.tryEmit(UiEvent.Snackbar("$label is disabled in Settings"))
            return false
        }
        return true
    }

    fun setFeatureEnabled(key: String, enabled: Boolean) {
        OperationLog.action("Settings", "Feature toggle", target = "$key=$enabled")
        viewModelScope.launch {
            prefsRepo.setFeatureEnabled(key, enabled)
            if (key == "dual_pane" && !enabled) {
                prefsRepo.setLayoutMode(LayoutMode.SINGLE_EXPANDED)
            }
            if (key == "bg_ops_service" && !enabled) {
                FileOperationService.syncWithQueue(getApplication(), enabled = false)
            }
            if (key == "inline_archive") {
                val locs = currentLocations()
                rebuildTree(PaneId.LEFT, locs)
                rebuildTree(PaneId.RIGHT, locs)
            }
        }
    }

    fun setAllFeaturesEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setAllFeaturesEnabled(enabled)
            if (!enabled) prefsRepo.setLayoutMode(LayoutMode.SINGLE_EXPANDED)
            _events.tryEmit(UiEvent.Snackbar(if (enabled) "All features enabled" else "All optional features disabled"))
        }
    }

    fun applyCoreOnlyFeatures() {
        viewModelScope.launch {
            prefsRepo.applyCoreOnlyPreset()
            _events.tryEmit(UiEvent.Snackbar("Applied Core Only feature preset"))
        }
    }

    fun setEqEnabled(enabled: Boolean) {
        val p = preferences.value
        saveEqSettings(enabled, p.eqPreset, p.eqPreampDb, p.eqBandsDb)
    }

    fun setOperatingMode(mode: PaneVaultMode) {
        OperatingModeManager.setMode(mode)
        val prefs = preferences.value
        OperatingModeManager.syncValhallaLauncherVisibility(getApplication(), mode, prefs.showValhallaLauncherShortcut)
        OperatingModeManager.syncSpFlashLauncherVisibility(getApplication(), mode, prefs.showSpFlashLauncherShortcut)
        OperatingModeManager.syncImagerLauncherVisibility(getApplication(), mode, prefs.showImagerLauncherShortcut)
        OperationLog.action("Settings", "Operating mode switched", target = mode.name)
        viewModelScope.launch {
            prefsRepo.setOperatingMode(mode)
            _events.tryEmit(UiEvent.Snackbar("Switched to ${mode.label}"))
        }
    }

    fun updateSplitRatio(ratio: Float) {
        viewModelScope.launch { prefsRepo.setSplitRatio(ratio) }
    }

    fun setShowHiddenFiles(show: Boolean) {
        OperationLog.action("Settings", "Show hidden files", target = show.toString())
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
        OperationLog.action("Root", if (enable) "Enable Root Mode requested" else "Disable Root Mode requested")
        viewModelScope.launch {
            if (!enable) {
                prefsRepo.setRootModeEnabled(false)
                _rootStatus.value = rootShell.checkAvailability()
                leftChildrenCache.clear()
                rightChildrenCache.clear()
                errorCache(PaneId.LEFT).clear()
                errorCache(PaneId.RIGHT).clear()
                _events.tryEmit(UiEvent.Snackbar("Root Mode disabled — Root (/) is now read-only"))
                refreshBoth()
                return@launch
            }
            _rootStatus.update { it.copy(availability = RootAvailability.CHECKING, message = "Requesting superuser access…") }
            val result = rootShell.requestRootAccess()
            _rootStatus.value = result
            if (result.availability == RootAvailability.GRANTED) {
                prefsRepo.setRootModeEnabled(true)
                leftChildrenCache.clear()
                rightChildrenCache.clear()
                errorCache(PaneId.LEFT).clear()
                errorCache(PaneId.RIGHT).clear()
                OperationLog.info("Root", "Root access granted", detail = result.identityOutput)
                _events.tryEmit(UiEvent.Snackbar("Root privileges granted — Root (/) unlocked"))
                refreshBoth()
            } else {
                prefsRepo.setRootModeEnabled(false)
                OperationLog.warn("Root", "Root access denied/unavailable", detail = result.message)
                _events.tryEmit(UiEvent.Snackbar(result.message, isError = true))
            }
        }
    }

    private fun effectiveRootEnabled(): Boolean =
        preferences.value.rootModeEnabled && _rootStatus.value.availability == RootAvailability.GRANTED

    private fun isLockedRootNode(node: FileNode): Boolean =
        node.backend == BackendType.ROOT && !effectiveRootEnabled()

    private fun isLockedRootPane(pane: PaneState): Boolean =
        pane.backend == BackendType.ROOT && !effectiveRootEnabled()

    private fun blockLockedRootAction(): Boolean {
        _events.tryEmit(UiEvent.Snackbar("Root permission required — browse-only until Root is granted", isError = true))
        return true
    }

    private fun forcedArchiveIds(paneId: PaneId): MutableSet<String> =
        if (paneId == PaneId.LEFT) leftForcedArchiveIds else rightForcedArchiveIds

    private fun isExpandableArchiveNode(node: FileNode, paneId: PaneId? = null): Boolean {
        if (isLockedRootNode(node)) return false
        if (!preferences.value.featureInlineArchiveBrowseEnabled) return false
        if (node.isDirectory) return false
        val ext = node.extension.lowercase(Locale.ROOT)
        if (paneId != null && node.id in forcedArchiveIds(paneId)) return true
        if (AddonRepository.isAddonFileName(node.name) ||
            ThemeRepository.isThemeFileName(node.name) ||
            FontRepository.isFontFileName(node.name) ||
            ext == "m3u" || ext == "m3u8"
        ) {
            return false
        }
        return node.category == FileCategory.ARCHIVE || FileClassifier.isPureArchiveFileName(node.name)
    }

    private fun appendTreeHistoryIfChanged(state: PaneState, nextPath: String, nextFocusedKey: String?): List<HistoryEntry> {
        if (state.currentPath.isBlank()) return state.historyBackStack
        if (state.currentPath == nextPath && state.focusedDirKey == nextFocusedKey) return state.historyBackStack
        val last = state.historyBackStack.lastOrNull()
        if (last != null && last.path == state.currentPath && last.focusedDirKey == state.focusedDirKey) {
            return state.historyBackStack
        }
        return (state.historyBackStack + HistoryEntry(
            path = state.currentPath,
            uri = state.currentUri,
            label = state.currentLabel,
            backend = state.backend,
            safTreeUri = state.safTreeUri,
            focusedDirKey = state.focusedDirKey,
            expandedKeys = state.expandedKeys
        )).takeLast(30)
    }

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
        val isArch = isExpandableArchiveNode(node, paneId)

        // Update the active folder target so Create / Copy / Paste also work inside expanded archives
        if (!node.isVirtualArchiveEntry && !isArch) {
            val targetSafTree = if (node.backend == BackendType.SAF) row.safTreeUri ?: node.uri else null
            flow.update { state ->
                val nextExpanded = if (isCurrentlyExpanded) state.expandedKeys - row.key else state.expandedKeys + row.key
                val nextHistory = if (!isCurrentlyExpanded) {
                    appendTreeHistoryIfChanged(state, node.path, row.key)
                } else {
                    state.historyBackStack
                }
                state.copy(
                    expandedKeys = nextExpanded,
                    focusedDirKey = row.key,
                    currentPath = node.path,
                    currentUri = node.uri,
                    currentLabel = node.name,
                    backend = node.backend,
                    safTreeUri = targetSafTree,
                    historyBackStack = nextHistory,
                    breadcrumbs = buildBreadcrumbs(node.path, node.uri, node.name, node.backend)
                )
            }
        } else {
            val targetVirtualPath = if (isArch && !node.isVirtualArchiveEntry) "${node.path}!/" else node.path
            val targetSafTree = if (node.backend == BackendType.SAF) row.safTreeUri ?: node.uri else null
            flow.update { state ->
                val nextExpanded = if (isCurrentlyExpanded) state.expandedKeys - row.key else state.expandedKeys + row.key
                val nextHistory = if (!isCurrentlyExpanded) {
                    appendTreeHistoryIfChanged(state, targetVirtualPath, row.key)
                } else {
                    state.historyBackStack
                }
                state.copy(
                    expandedKeys = nextExpanded,
                    focusedDirKey = row.key,
                    currentPath = targetVirtualPath,
                    currentUri = node.uri ?: state.currentUri,
                    currentLabel = node.name,
                    backend = node.backend,
                    safTreeUri = targetSafTree ?: state.safTreeUri,
                    historyBackStack = nextHistory,
                    breadcrumbs = buildBreadcrumbs(targetVirtualPath, node.uri, node.name, node.backend)
                )
            }
        }

        if (!isCurrentlyExpanded) {
            if (isArch) {
                fetchArchiveTreeChildren(paneId, node, locs)
            } else if (node.isVirtualArchiveEntry) {
                rebuildTree(paneId, locs)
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

    private suspend fun populateArchiveTreeCache(
        paneId: PaneId,
        archiveNode: FileNode
    ) {
        val cache = childrenCache(paneId)
        val errs = errorCache(paneId)
        val rootEnabled = effectiveRootEnabled()

        val inspectNodeResult = if (archiveNode.isVirtualArchiveEntry) {
            repository.materializeLocalCacheFile(archiveNode, rootEnabled).map { localFile ->
                repository.fileNodeFromLocal(localFile)
            }
        } else {
            Result.success(archiveNode)
        }

        inspectNodeResult.fold(
            onSuccess = { inspectTarget ->
                val effectiveContainerPath = inspectTarget.path
                val res = repository.inspectArchiveDetails(inspectTarget, rootEnabled)
                res.fold(
                    onSuccess = { details ->
                        val folderChildren = HashMap<String, MutableList<FileNode>>()
                        val seenFolders = HashSet<String>()
                        val rootKey = archiveNode.id
                        fun keyForParent(parentRel: String): String =
                            if (parentRel.isEmpty()) rootKey else "archdir:${effectiveContainerPath}|$parentRel"

                        fun ensureFolderChain(relDir: String) {
                            if (relDir.isEmpty()) return
                            val parts = relDir.split('/').filter { it.isNotEmpty() }
                            var accum = ""
                            for (part in parts) {
                                val parent = accum
                                accum = if (accum.isEmpty()) part else "$accum/$part"
                                if (seenFolders.add(accum)) {
                                    val fNode = FileNode(
                                        id = "archdir:${effectiveContainerPath}|$accum",
                                        name = part,
                                        path = "${effectiveContainerPath}!/$accum",
                                        isDirectory = true,
                                        sizeBytes = 0L,
                                        lastModifiedMillis = inspectTarget.lastModifiedMillis,
                                        mimeType = "inode/directory",
                                        extension = "",
                                        category = FileCategory.FOLDER,
                                        isReadable = true,
                                        isWritable = true,
                                        backend = inspectTarget.backend,
                                        archiveContainerPath = effectiveContainerPath,
                                        archiveEntryPath = accum,
                                        uri = inspectTarget.uri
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
                                    id = "archfile:${effectiveContainerPath}|$cleaned",
                                    name = fName,
                                    path = "${effectiveContainerPath}!/$cleaned",
                                    uri = inspectTarget.uri,
                                    isDirectory = false,
                                    sizeBytes = entry.sizeBytes,
                                    lastModifiedMillis = if (entry.modifiedMillis > 0L) entry.modifiedMillis else inspectTarget.lastModifiedMillis,
                                    mimeType = FileClassifier.mimeTypeForExtension(ext),
                                    extension = ext,
                                    category = FileClassifier.classifyExtension(ext),
                                    isReadable = true,
                                    isWritable = true,
                                    backend = inspectTarget.backend,
                                    archiveContainerPath = effectiveContainerPath,
                                    archiveEntryPath = cleaned
                                )
                                folderChildren.getOrPut(keyForParent(parentRel)) { mutableListOf() }.add(fileNode)
                            }
                        }
                        cache[rootKey] = folderChildren[rootKey].orEmpty()
                        folderChildren.forEach { (k, list) -> cache[k] = list }
                        if (details.isPasswordRequired && details.entries.isEmpty()) {
                            errs[archiveNode.id] = "Encrypted — long-press → Verify / Repair / Convert… to unlock"
                        } else {
                            errs.remove(archiveNode.id)
                        }
                    },
                    onFailure = { error ->
                        cache[archiveNode.id] = emptyList()
                        val msg = error.message ?: "Could not inspect archive"
                        errs[archiveNode.id] = if (msg.contains("password", ignoreCase = true) || msg.contains("encrypt", ignoreCase = true)) {
                            "Encrypted — long-press → Verify / Repair / Convert… to unlock"
                        } else {
                            msg
                        }
                    }
                )
            },
            onFailure = { error ->
                cache[archiveNode.id] = emptyList()
                errs[archiveNode.id] = error.message ?: "Could not read nested archive"
            }
        )
    }

    private fun fetchArchiveTreeChildren(
        paneId: PaneId,
        archiveNode: FileNode,
        locs: List<StorageLocation> = currentLocations()
    ) {
        val flow = paneFlow(paneId)
        flow.update { it.copy(loadingKeys = it.loadingKeys + archiveNode.id) }
        rebuildTree(paneId, locs)

        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                populateArchiveTreeCache(paneId, archiveNode)
            }
            trimChildrenCache(paneId)
            flow.update { it.copy(loadingKeys = it.loadingKeys - archiveNode.id) }
            rebuildTree(paneId, currentLocations())
        }
    }

    private fun trimChildrenCache(paneId: PaneId, maxEntries: Int = 64) {
        val cache = childrenCache(paneId)
        val errs = errorCache(paneId)
        if (cache.size <= maxEntries) return
        val expanded = paneFlow(paneId).value.expandedKeys
        val removable = cache.keys.filter { it !in expanded }
        var overflow = cache.size - maxEntries
        for (key in removable) {
            if (overflow <= 0) break
            cache.remove(key)
            errs.remove(key)
            overflow--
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
            trimChildrenCache(paneId)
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
            if (query.isNotBlank()) {
                kotlinx.coroutines.delay(80L)
            }
            val rows = ArrayList<TreeRow>(locations.size + expandedKeys.size * 8)
            val flatVisibleFiles = ArrayList<FileNode>(expandedKeys.size * 8)

            val matchDescendantMemo = HashMap<String, Boolean>()
            val visitingKeys = HashSet<String>()

            fun containsSearchMatchRecursive(parentKey: String): Boolean {
                if (query.isBlank()) return false
                matchDescendantMemo[parentKey]?.let { return it }
                if (!visitingKeys.add(parentKey)) return false
                val children = cacheSnapshot[parentKey].orEmpty()
                val found = children.any { child ->
                    val visible = showHidden || !child.isHidden
                    visible && (
                        child.name.contains(query, ignoreCase = true) ||
                            ((child.isDirectory || isExpandableArchiveNode(child, paneId)) &&
                                containsSearchMatchRecursive(child.id))
                        )
                }
                visitingKeys.remove(parentKey)
                matchDescendantMemo[parentKey] = found
                return found
            }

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
                // When searching, keep direct matches plus any ancestor folder/archive containing a nested match
                // or currently expanded so deep search matches and ancestor propagation remain visible.
                val visibleItems = if (query.isBlank()) {
                    baseSorted
                } else {
                    baseSorted.filter { child ->
                        val isMatch = child.name.contains(query, ignoreCase = true)
                        val isContainer = child.isDirectory || isExpandableArchiveNode(child, paneId)
                        isMatch || (isContainer && (child.id in expandedKeys || containsSearchMatchRecursive(child.id)))
                    }
                }

                visibleItems.forEachIndexed { idx, child ->
                    val isLast = idx == visibleItems.lastIndex
                    val isArch = isExpandableArchiveNode(child, paneId)
                    val canExpand = child.isDirectory || isArch
                    val isExpanded = canExpand && child.id in expandedKeys
                    val isLoading = child.id in loadingKeys
                    val isDirectMatch = query.isNotBlank() && child.name.contains(query, ignoreCase = true)
                    val hasMatchDesc = query.isNotBlank() && canExpand && containsSearchMatchRecursive(child.id)
                    val cachedChildren = cacheSnapshot[child.id]
                    val hasChildren = canExpand && (
                        (cachedChildren != null && cachedChildren.isNotEmpty()) ||
                            ((child.childCount ?: 0) > 0)
                        )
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
                            isVirtualArchiveEntry = child.isVirtualArchiveEntry,
                            isSearchMatch = isDirectMatch,
                            hasSearchMatchDescendant = hasMatchDesc,
                            hasChildren = hasChildren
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
                val hasMatchDesc = query.isNotBlank() && containsSearchMatchRecursive(driveNode.id)
                val cachedChildren = cacheSnapshot[driveNode.id]
                val hasChildren = (cachedChildren != null && cachedChildren.isNotEmpty())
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
                        errorText = errsSnapshot[driveNode.id],
                        isSearchMatch = query.isNotBlank() && driveNode.name.contains(query, ignoreCase = true),
                        hasSearchMatchDescendant = hasMatchDesc,
                        hasChildren = hasChildren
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
        val newHistory = if (pushHistory && previous.currentPath.isNotBlank() && previous.currentPath != path) {
            val last = previous.historyBackStack.lastOrNull()
            if (last != null && last.path == previous.currentPath && last.backend == previous.backend) {
                previous.historyBackStack
            } else {
                (previous.historyBackStack + HistoryEntry(
                    path = previous.currentPath,
                    uri = previous.currentUri,
                    label = previous.currentLabel,
                    backend = previous.backend,
                    safTreeUri = previous.safTreeUri,
                    focusedDirKey = previous.focusedDirKey,
                    expandedKeys = if (previous.viewMode == PaneViewMode.TREE) previous.expandedKeys else null
                )).takeLast(30)
            }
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

    /**
     * Reverts the active or swiped pane to the previously visited folder across TREE, LIST, and GRID views.
     * Falls back to stepping up to the parent folder if history stack is empty.
     */
    fun navigateBackFolder(paneId: PaneId) {
        val state = getPane(paneId)
        _activePaneId.value = paneId
        val prev = state.historyBackStack.lastOrNull()
        if (prev != null) {
            if (state.viewMode == PaneViewMode.TREE) {
                val targetExpanded = prev.expandedKeys ?: state.expandedKeys
                val locs = currentLocations()
                paneFlow(paneId).update {
                    it.copy(
                        historyBackStack = it.historyBackStack.dropLast(1),
                        expandedKeys = targetExpanded,
                        focusedDirKey = prev.focusedDirKey,
                        currentPath = prev.path,
                        currentUri = prev.uri,
                        currentLabel = prev.label,
                        backend = prev.backend,
                        safTreeUri = prev.safTreeUri,
                        selectedIds = emptySet(),
                        breadcrumbs = buildBreadcrumbs(prev.path, prev.uri, prev.label, prev.backend)
                    )
                }
                rebuildTree(paneId, locs)
                return
            } else {
                paneFlow(paneId).update { it.copy(historyBackStack = it.historyBackStack.dropLast(1)) }
                loadDirectory(
                    paneId = paneId,
                    path = prev.path,
                    uri = prev.uri,
                    label = prev.label,
                    backend = prev.backend,
                    safTreeUri = prev.safTreeUri,
                    pushHistory = false
                )
                return
            }
        }

        // No history stack entries left: step cleanly to parent row/directory
        if (state.viewMode == PaneViewMode.TREE) {
            val focusedKey = state.focusedDirKey
            val focusedRow = focusedKey?.let { fk -> state.treeRows.firstOrNull { it.key == fk } }
            val parentRow = focusedRow?.parentKey?.let { pk -> state.treeRows.firstOrNull { it.key == pk } }
            val locs = currentLocations()
            if (parentRow != null) {
                paneFlow(paneId).update {
                    it.copy(
                        expandedKeys = it.expandedKeys - focusedKey,
                        focusedDirKey = parentRow.key,
                        currentPath = parentRow.node.path,
                        currentUri = parentRow.node.uri,
                        currentLabel = parentRow.node.name,
                        backend = parentRow.node.backend,
                        safTreeUri = parentRow.safTreeUri ?: it.safTreeUri,
                        selectedIds = emptySet(),
                        breadcrumbs = buildBreadcrumbs(parentRow.node.path, parentRow.node.uri, parentRow.node.name, parentRow.node.backend)
                    )
                }
                rebuildTree(paneId, locs)
            } else if (state.expandedKeys.isNotEmpty()) {
                val nextExpanded = if (focusedKey != null && focusedKey in state.expandedKeys) {
                    state.expandedKeys - focusedKey
                } else {
                    emptySet()
                }
                paneFlow(paneId).update {
                    it.copy(
                        expandedKeys = nextExpanded,
                        focusedDirKey = if (nextExpanded.isEmpty()) null else it.focusedDirKey,
                        selectedIds = emptySet()
                    )
                }
                rebuildTree(paneId, locs)
            }
            return
        }
        navigateUp(paneId)
    }

    fun navigateToLocation(paneId: PaneId, location: StorageLocation) {
        OperationLog.action("Navigate", "Open location (${paneId.name})", target = location.label, detail = "backend=${location.backend} path=${location.path}")
        _activePaneId.value = paneId
        val flow = paneFlow(paneId)
        if (flow.value.viewMode == PaneViewMode.TREE) {
            val driveNode = location.toDriveNode()
            val locs = currentLocations()
            flow.update { state ->
                val nextHistory = appendTreeHistoryIfChanged(state, location.path, driveNode.id)
                state.copy(
                    expandedKeys = state.expandedKeys + driveNode.id,
                    focusedDirKey = driveNode.id,
                    currentPath = location.path,
                    currentUri = location.uri,
                    currentLabel = location.label,
                    backend = location.backend,
                    safTreeUri = if (location.backend == BackendType.SAF) location.uri else null,
                    historyBackStack = nextHistory,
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

    fun navigateHome(paneId: PaneId) {
        val locs = currentLocations()
        val targetId = if (paneId == PaneId.LEFT) "dpf_root" else "app_media"
        val homeLoc = locs.firstOrNull { it.id == targetId }
            ?: if (paneId == PaneId.LEFT) {
                StorageLocation(
                    id = "dpf_root",
                    label = "DPF",
                    subtitle = "PaneVault Workspace",
                    path = repository.dpfDir.absolutePath,
                    backend = BackendType.LOCAL
                )
            } else {
                StorageLocation(
                    id = "app_media",
                    label = "Media Files",
                    subtitle = "App Media",
                    path = repository.mediaDir.absolutePath,
                    backend = BackendType.LOCAL
                )
            }
        paneFlow(paneId).update { it.copy(searchQuery = "", isSearchVisible = false, selectedIds = emptySet()) }
        navigateToLocation(paneId, homeLoc)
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
                    val vanishedIds = HashSet<String>()
                    expandedRows.forEach { row ->
                        when {
                            isExpandableArchiveNode(row.node, paneId) -> {
                                populateArchiveTreeCache(paneId, row.node)
                            }
                            row.node.isVirtualArchiveEntry && row.node.isDirectory -> {
                                // Handled when its owning archive container above is refreshed
                            }
                            else -> {
                                val previousIds = cache[row.node.id]?.mapTo(HashSet()) { it.id }.orEmpty()
                                val res = repository.listDirectory(
                                    path = row.node.path,
                                    uri = row.node.uri,
                                    backend = row.node.backend,
                                    rootEnabled = rootOn
                                )
                                res.fold(
                                    onSuccess = { children ->
                                        val nextIds = children.mapTo(HashSet()) { it.id }
                                        previousIds.forEach { oldId ->
                                            if (oldId !in nextIds) vanishedIds.add(oldId)
                                        }
                                        cache[row.node.id] = children
                                        errs.remove(row.node.id)
                                    },
                                    onFailure = { error ->
                                        vanishedIds.addAll(previousIds)
                                        cache[row.node.id] = emptyList()
                                        errs[row.node.id] = error.message ?: "Access denied"
                                    }
                                )
                            }
                        }
                    }
                    if (vanishedIds.isNotEmpty()) {
                        vanishedIds.forEach { staleId ->
                            cache.remove(staleId)
                            errs.remove(staleId)
                        }
                        flow.update { current ->
                            current.copy(
                                selectedIds = current.selectedIds - vanishedIds,
                                expandedKeys = current.expandedKeys - vanishedIds,
                                lastFocusedNodeId = current.lastFocusedNodeId?.takeUnless { it in vanishedIds },
                                focusedDirKey = current.focusedDirKey?.takeUnless { it in vanishedIds }
                            )
                        }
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
            // Make sure expanded items are fetched using the right backend/archive loader
            flow.value.expandedKeys.forEach { key ->
                flow.value.treeRows.firstOrNull { it.key == key }?.let { row ->
                    if (!childrenCache(paneId).containsKey(key)) {
                        if (isExpandableArchiveNode(row.node, paneId)) {
                            fetchArchiveTreeChildren(paneId, row.node, locs)
                        } else if (!row.node.isVirtualArchiveEntry) {
                            fetchTreeChildren(paneId, row.node, locs)
                        }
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
        if (!row.isDriveRoot) {
            paneFlow(paneId).update { it.copy(lastFocusedNodeId = row.node.id) }
        }
        val pane = getPane(paneId)
        if (pane.selectedIds.isNotEmpty() && !row.isDriveRoot) {
            toggleSelection(paneId, row.node.id)
            return
        }
        if (row.node.isDirectory || row.isDriveRoot || isExpandableArchiveNode(row.node, paneId)) {
            toggleTreeExpand(paneId, row)
        } else {
            openNodeViewer(pane, row.node)
        }
    }

    fun onTreeRowLongClicked(paneId: PaneId, row: TreeRow, anchorX: Int? = null, anchorY: Int? = null) {
        _activePaneId.value = paneId
        if (isLockedRootNode(row.node)) {
            blockLockedRootAction()
            return
        }
        if (row.isDriveRoot) {
            inspectProperties(row.node)
        } else {
            openContextMenu(paneId, row.node, anchorX, anchorY)
        }
    }

    fun openNodeFromContextMenu(paneId: PaneId, node: FileNode) {
        val pane = getPane(paneId)
        if (pane.viewMode == PaneViewMode.TREE) {
            val matchingRow = pane.treeRows.firstOrNull { it.node.id == node.id || it.key == node.id }
            if (matchingRow != null) {
                onTreeRowClicked(paneId, matchingRow)
                return
            }
            if (isExpandableArchiveNode(node, paneId)) {
                openNodeAs(paneId, node, OpenAsMode.ARCHIVE)
                return
            }
        }
        onItemClicked(paneId, node)
    }

    fun onItemClicked(paneId: PaneId, node: FileNode) {
        _activePaneId.value = paneId
        paneFlow(paneId).update { it.copy(lastFocusedNodeId = node.id) }
        val pane = getPane(paneId)
        if (pane.selectedIds.isNotEmpty()) {
            toggleSelection(paneId, node.id)
            return
        }
        if (pane.viewMode == PaneViewMode.TREE) {
            val matchingRow = pane.treeRows.firstOrNull { it.node.id == node.id || it.key == node.id }
            if (matchingRow != null) {
                onTreeRowClicked(paneId, matchingRow)
                return
            }
        }
        val lowerExt = node.extension.lowercase(Locale.ROOT)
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
            !isLockedRootNode(node) &&
            !AddonRepository.isAddonFileName(node.name) &&
            !ThemeRepository.isThemeFileName(node.name) &&
            !FontRepository.isFontFileName(node.name) &&
            lowerExt != "m3u" && lowerExt != "m3u8" &&
            (node.category == FileCategory.ARCHIVE || FileClassifier.isPureArchiveFileName(node.name))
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
        val stateNow = getPane(paneId)
        val node = stateNow.treeRows.firstOrNull { it.node.id == nodeId || it.key == nodeId }?.node
            ?: stateNow.files.firstOrNull { it.id == nodeId }
        if (node != null && isLockedRootNode(node)) {
            blockLockedRootAction()
            return
        }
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
        val cur = getPane(paneId)
        val targetNode = cur.treeRows.firstOrNull { it.node.id == targetNodeId || it.key == targetNodeId }?.node
            ?: cur.files.firstOrNull { it.id == targetNodeId }
        if (targetNode != null && isLockedRootNode(targetNode)) {
            blockLockedRootAction()
            return
        }
        paneFlow(paneId).update { state ->
            val orderedIds = if (state.viewMode == PaneViewMode.TREE) {
                state.treeRows.filter { !it.isDriveRoot && !isLockedRootNode(it.node) }.map { it.node.id }
            } else {
                state.files.filter { !isLockedRootNode(it) }.map { it.id }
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
        val jobId = activeTracker?.queueJobId
        activeTracker = null
        OperationPauseGate.reset()
        _transferPaused.value = false
        _progressDialogHidden.value = false
        transferJob?.cancel()
        transferJob = null
        if (jobId != null) {
            OperationQueueManager.finishJob(jobId, OperationJobStatus.CANCELLED, detail = "Cancelled")
            FileOperationService.syncWithQueue(getApplication(), preferences.value.featureBackgroundOpsServiceEnabled)
        }
    }

    fun hideProgressDialog() {
        _progressDialogHidden.value = true
    }

    fun showProgressDialog() {
        _progressDialogHidden.value = false
    }

    fun togglePauseTransfer() {
        val current = _transferProgress.value ?: return
        if (!current.canPause) return
        val next = !_transferPaused.value
        _transferPaused.value = next
        OperationPauseGate.setPaused(next)
        activeTracker?.onPauseChanged(next)
        if (activeTracker == null) {
            _transferProgress.value = current.copy(isPaused = next)
        }
    }

    private fun clearTransferState(
        expectedTracker: TransferTracker? = null,
        finalStatus: OperationJobStatus = OperationJobStatus.COMPLETED,
        finalDetail: String = "Finished"
    ) {
        if (expectedTracker != null && activeTracker != null && activeTracker !== expectedTracker) {
            // A newer transfer has already taken over; only finalize the old queue entry.
            OperationQueueManager.finishJob(expectedTracker.queueJobId, OperationJobStatus.CANCELLED, detail = "Superseded")
            return
        }
        val jobId = expectedTracker?.queueJobId ?: activeTracker?.queueJobId
        if (jobId != null) {
            OperationQueueManager.finishJob(jobId, finalStatus, detail = finalDetail)
            FileOperationService.syncWithQueue(getApplication(), preferences.value.featureBackgroundOpsServiceEnabled)
        }
        OperationPauseGate.reset()
        _transferPaused.value = false
        _progressDialogHidden.value = false
        activeTracker = null
        _transferProgress.value = null
        transferJob = null
    }

    /**
     * Monotonic-clock transfer tracker with pause-aware elapsed timing, EMA throughput smoothing,
     * and throttled UI emissions (~14 Hz) so large operations never jitter ETA or spam recompositions.
     */
    private inner class TransferTracker(
        private val title: String,
        var totalFiles: Int = 0,
        var totalBytes: Long = 0L,
        private val canCancel: Boolean = true,
        private val canPause: Boolean = true,
        private val operationKind: String = "Operation"
    ) {
        private val startMs = SystemClock.elapsedRealtime()
        private var lastEmitMs = 0L
        private var lastSampleMs = startMs
        private var lastSampleBytes = 0L
        private var smoothedBps = 0.0
        private var completedFiles = 0
        private var processedBytes = 0L
        private var currentFile = "Preparing…"
        private var pausedAtMs: Long? = null
        private var pausedTotalMs = 0L

        val queueJobId: String = OperationQueueManager.registerJob(
            title = title,
            kind = operationKind,
            detail = "Preparing…",
            canPause = canPause,
            canCancel = canCancel,
            onCancel = { cancelActiveTransfer() },
            onPauseToggle = { paused ->
                OperationPauseGate.setPaused(paused)
                _transferPaused.value = paused
                this.onPauseChanged(paused)
            }
        )

        init {
            OperationPauseGate.reset()
            _transferPaused.value = false
            _progressDialogHidden.value = false
            activeTracker = this
            FileOperationService.syncWithQueue(getApplication(), preferences.value.featureBackgroundOpsServiceEnabled)
        }

        private fun activeElapsed(now: Long): Long {
            val currentPause = pausedAtMs?.let { (now - it).coerceAtLeast(0L) } ?: 0L
            return (now - startMs - pausedTotalMs - currentPause).coerceAtLeast(0L)
        }

        val elapsedMillis: Long get() = activeElapsed(SystemClock.elapsedRealtime())
        val bytesDone: Long get() = processedBytes

        fun onPauseChanged(paused: Boolean) {
            val now = SystemClock.elapsedRealtime()
            if (paused) {
                if (pausedAtMs == null) pausedAtMs = now
            } else {
                pausedAtMs?.let { pausedTotalMs += (now - it).coerceAtLeast(0L) }
                pausedAtMs = null
                lastSampleMs = now
                lastSampleBytes = processedBytes
            }
            OperationQueueManager.updateJob(
                id = queueJobId,
                status = if (paused) OperationJobStatus.PAUSED else OperationJobStatus.RUNNING
            )
            emit(force = true)
        }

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
                elapsedMillis = activeElapsed(now),
                isScanning = true,
                isIndeterminate = true,
                canCancel = canCancel,
                isPaused = pausedAtMs != null,
                canPause = canPause,
                operationKind = operationKind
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

            val isPausedNow = pausedAtMs != null
            val elapsed = activeElapsed(now).coerceAtLeast(1L)
            if (!isPausedNow) {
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
            }

            val etaMs: Long?
            val isExact: Boolean
            when {
                isPausedNow -> {
                    etaMs = null
                    isExact = false
                }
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
                speedBytesPerSec = if (isPausedNow) 0L else smoothedBps.toLong().coerceAtLeast(0L),
                elapsedMillis = elapsed,
                etaMillis = etaMs,
                isScanning = false,
                isIndeterminate = totalBytes == 0L && totalFiles <= 1,
                isExactEta = isExact,
                canCancel = canCancel,
                isPaused = isPausedNow,
                canPause = canPause,
                operationKind = operationKind
            )
            val fraction = when {
                totalBytes > 0L -> (processedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                totalFiles > 0 -> (completedFiles.toFloat() / totalFiles.toFloat()).coerceIn(0f, 1f)
                else -> 0f
            }
            OperationQueueManager.updateJob(
                id = queueJobId,
                detail = currentFile,
                progressFraction = fraction,
                isIndeterminate = totalBytes == 0L && totalFiles <= 1,
                status = if (isPausedNow) OperationJobStatus.PAUSED else OperationJobStatus.RUNNING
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
        if (isLockedRootPane(destPane) || items.any { isLockedRootNode(it) }) {
            blockLockedRootAction()
            return
        }
        val verb = if (move) "Moving" else "Copying"
        val destLabel = "${if (destPane.id == PaneId.LEFT) "Pane A" else "Pane B"}/${destPane.currentLabel}"
        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            val tracker = TransferTracker(
                title = "$verb to $destLabel",
                totalFiles = items.size,
                operationKind = if (move) "Move" else "Copy"
            )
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
                val finalStatus = when {
                    cancelled -> OperationJobStatus.CANCELLED
                    successCount == items.size -> OperationJobStatus.COMPLETED
                    else -> OperationJobStatus.FAILED
                }
                val finalDetail = when {
                    cancelled -> "Cancelled after $elapsed"
                    successCount == items.size -> "Finished in $elapsed"
                    else -> "Transferred $successCount/${items.size}"
                }
                clearTransferState(tracker, finalStatus = finalStatus, finalDetail = finalDetail)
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

    private fun filesToLocalNodes(files: List<File>): List<FileNode> = files.mapNotNull { file ->
        if (!file.exists()) null
        else {
            val ext = if (file.isDirectory) "" else file.extension
            FileNode(
                id = "local:${file.absolutePath}",
                name = file.name,
                path = file.absolutePath,
                uri = null,
                isDirectory = file.isDirectory,
                sizeBytes = if (file.isFile) file.length() else 0L,
                lastModifiedMillis = file.lastModified(),
                mimeType = if (file.isDirectory) "resource/folder" else FileClassifier.mimeTypeForExtension(ext),
                extension = ext,
                category = if (file.isDirectory) FileCategory.FOLDER else FileClassifier.classifyExtension(ext),
                isReadable = file.canRead(),
                isWritable = file.canWrite(),
                backend = BackendType.LOCAL
            )
        }
    }

    fun transferBasketFiles(files: List<File>, move: Boolean) {
        val items = filesToLocalNodes(files)
        if (items.isEmpty()) {
            _events.tryEmit(UiEvent.Snackbar("No accessible files in selection basket", isError = true))
            return
        }
        val destPane = getActivePane()
        val verb = if (move) "Moving" else "Copying"
        val destLabel = destPane.currentLabel
        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            val tracker = TransferTracker(
                title = "$verb basket to $destLabel",
                totalFiles = items.size,
                operationKind = if (move) "Move" else "Copy"
            )
            var successCount = 0
            var lastError: String? = null
            var cancelled = false
            try {
                val plan = repository.estimateTransferPlan(items) { name, f, b ->
                    tracker.emitScanning(name, f, b)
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
                clearTransferState(
                    tracker,
                    finalStatus = when {
                        cancelled -> OperationJobStatus.CANCELLED
                        successCount == items.size -> OperationJobStatus.COMPLETED
                        else -> OperationJobStatus.FAILED
                    },
                    finalDetail = "Basket $successCount/${items.size} in $elapsed"
                )
                if (!cancelled && successCount > 0) {
                    com.example.data.SelectionBasketManager.clear()
                }
                followArchiveRedirectIfNeeded(destPane.id)
                refreshBoth()
                when {
                    cancelled -> _events.tryEmit(UiEvent.Snackbar("Basket $verb cancelled"))
                    successCount == items.size -> _events.tryEmit(
                        UiEvent.Snackbar("${if (move) "Moved" else "Copied"} $successCount basket item(s) to $destLabel")
                    )
                    else -> _events.tryEmit(
                        UiEvent.Snackbar("Basket transferred $successCount/${items.size}: ${lastError ?: "Error"}", isError = true)
                    )
                }
            }
        }
    }

    fun deleteBasketFiles(files: List<File>) {
        val items = filesToLocalNodes(files)
        if (items.isEmpty()) return
        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            val tracker = TransferTracker(
                title = "Deleting basket items",
                totalFiles = items.size,
                operationKind = "Delete"
            )
            tracker.emit(force = true)
            var count = 0
            var lastErr: String? = null
            var cancelled = false
            try {
                val rootOn = effectiveRootEnabled()
                items.forEach { node ->
                    OperationPauseGate.awaitIfPaused()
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
                clearTransferState(tracker)
                if (!cancelled && count > 0) {
                    com.example.data.SelectionBasketManager.clear()
                }
                refreshBoth()
                when {
                    cancelled -> _events.tryEmit(UiEvent.Snackbar("Basket delete cancelled"))
                    count == items.size -> _events.tryEmit(UiEvent.Snackbar("Deleted $count basket item(s)"))
                    else -> _events.tryEmit(UiEvent.Snackbar("Deleted $count/${items.size}: ${lastErr ?: "Error"}", isError = true))
                }
            }
        }
    }

    fun zipBasketFiles(files: List<File>) {
        val items = filesToLocalNodes(files)
        if (items.isEmpty()) return
        val destPane = getActivePane()
        val archiveName = "basket_${System.currentTimeMillis() / 1000}.zip"
        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            val tracker = TransferTracker(
                title = "Archiving basket",
                totalFiles = items.size,
                operationKind = "Archive"
            )
            tracker.emit(force = true)
            val result = try {
                repository.createArchiveFromNodes(
                    sources = items,
                    destPane = destPane,
                    options = ArchiveCreateOptions(
                        archiveName = archiveName,
                        format = ArchiveFormat.ZIP,
                        saveToOppositePane = false
                    ),
                    rootEnabled = effectiveRootEnabled(),
                    onProgress = { name, bytesDelta, filesDone ->
                        tracker.onDelta(name, bytesDelta, filesDone)
                    }
                )
            } catch (e: CancellationException) {
                clearTransferState(tracker)
                _events.tryEmit(UiEvent.Snackbar("Basket archive cancelled"))
                return@launch
            }
            clearTransferState(tracker)
            result.fold(
                onSuccess = { created ->
                    com.example.data.SelectionBasketManager.clear()
                    refreshBoth()
                    _events.tryEmit(UiEvent.Snackbar("Archived basket to $created"))
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Basket archive failed", isError = true))
                }
            )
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
        if (isLockedRootPane(pane)) {
            blockLockedRootAction()
            return
        }
        OperationLog.action("FileOp", "Create folder", target = name, detail = "in=${pane.currentPath}")
        viewModelScope.launch {
            repository.createFolder(pane, name, effectiveRootEnabled()).fold(
                onSuccess = {
                    followArchiveRedirectIfNeeded(pane.id)
                    refreshBoth()
                    _events.tryEmit(UiEvent.Snackbar("Created folder \"$name\" in ${pane.currentLabel}"))
                },
                onFailure = {
                    OperationLog.error("FileOp", "Create folder failed: $name", it)
                    _events.tryEmit(UiEvent.Snackbar(it.message ?: "Failed to create folder", isError = true))
                }
            )
        }
    }

    fun createFile(name: String) {
        val pane = getActivePane()
        if (isLockedRootPane(pane)) {
            blockLockedRootAction()
            return
        }
        OperationLog.action("FileOp", "Create file", target = name, detail = "in=${pane.currentPath}")
        viewModelScope.launch {
            repository.createTextFile(pane, name, effectiveRootEnabled()).fold(
                onSuccess = {
                    followArchiveRedirectIfNeeded(pane.id)
                    refreshBoth()
                    _events.tryEmit(UiEvent.Snackbar("Created file \"$name\" in ${pane.currentLabel}"))
                },
                onFailure = {
                    OperationLog.error("FileOp", "Create file failed: $name", it)
                    _events.tryEmit(UiEvent.Snackbar(it.message ?: "Failed to create file", isError = true))
                }
            )
        }
    }

    fun createNewArchive(archiveName: String, format: ArchiveFormat) {
        val pane = getActivePane()
        if (isLockedRootPane(pane)) {
            blockLockedRootAction()
            return
        }
        OperationLog.action("Archive", "Create archive (${format.name})", target = archiveName, detail = "in=${pane.currentPath}")
        viewModelScope.launch {
            repository.createNewArchive(pane, archiveName, format, effectiveRootEnabled()).fold(
                onSuccess = { createdName ->
                    followArchiveRedirectIfNeeded(pane.id)
                    refreshBoth()
                    _events.tryEmit(UiEvent.Snackbar("Created archive \"$createdName\" in ${pane.currentLabel}"))
                },
                onFailure = {
                    OperationLog.error("Archive", "Create archive failed: $archiveName", it)
                    _events.tryEmit(UiEvent.Snackbar(it.message ?: "Failed to create archive", isError = true))
                }
            )
        }
    }

    fun renameSelected(newName: String) {
        val pane = getActivePane()
        val node = selectedNodes(pane.id).firstOrNull() ?: return
        if (isLockedRootNode(node)) {
            blockLockedRootAction()
            return
        }
        OperationLog.action("FileOp", "Rename", target = "${node.name} -> $newName")
        viewModelScope.launch {
            repository.renameNode(node, newName, effectiveRootEnabled()).fold(
                onSuccess = {
                    clearSelection(pane.id)
                    followArchiveRedirectIfNeeded(pane.id)
                    refreshBoth()
                    _events.tryEmit(UiEvent.Snackbar("Renamed to \"$newName\""))
                },
                onFailure = {
                    OperationLog.error("FileOp", "Rename failed: ${node.name} -> $newName", it)
                    _events.tryEmit(UiEvent.Snackbar(it.message ?: "Rename failed", isError = true))
                }
            )
        }
    }

    fun deleteSelected(moveToTrash: Boolean = false) {
        val pane = getActivePane()
        val items = selectedNodes(pane.id)
        if (items.isEmpty()) return
        if (items.any { isLockedRootNode(it) }) {
            blockLockedRootAction()
            return
        }
        OperationLog.action(if (moveToTrash) "Trash" else "Delete", "Start batch", target = "${items.size} item(s)")
        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            val tracker = TransferTracker(
                title = if (moveToTrash) "Moving to Recycle Bin" else "Deleting items",
                totalFiles = items.size,
                totalBytes = 0L,
                operationKind = if (moveToTrash) "Trash" else "Delete"
            )
            tracker.emit(force = true)
            var count = 0
            var lastErr: String? = null
            var cancelled = false
            try {
                val rootOn = effectiveRootEnabled()
                items.forEach { node ->
                    OperationPauseGate.awaitIfPaused()
                    tracker.onDelta(node.name, 0L, 0)
                    val res: Result<Any?> = if (moveToTrash && node.backend == BackendType.LOCAL && !node.isVirtualArchiveEntry) {
                        recycleBinRepository.moveToTrash(File(node.path))
                    } else {
                        repository.deleteNode(node, rootOn)
                    }
                    if (res.isSuccess) count++
                    else {
                        val err = res.exceptionOrNull()
                        if (err is CancellationException) throw err
                        lastErr = err?.message
                        OperationLog.error(if (moveToTrash) "Trash" else "Delete", "Failed on ${node.name}", err)
                    }
                    tracker.onDelta(node.name, 0L, 1)
                }
            } catch (_: CancellationException) {
                cancelled = true
            } finally {
                val elapsed = com.example.data.FileClassifier.formatElapsedCompact(tracker.elapsedMillis)
                if (moveToTrash) _recycleBinItems.value = recycleBinRepository.listItems()
                clearTransferState(tracker)
                clearSelection(pane.id)
                followArchiveRedirectIfNeeded(pane.id)
                refreshBoth()
                val verb = if (moveToTrash) "Moved to Recycle Bin" else "Deleted"
                when {
                    cancelled -> _events.tryEmit(UiEvent.Snackbar("Operation cancelled after $elapsed"))
                    count == items.size -> _events.tryEmit(UiEvent.Snackbar("$verb: $count item(s) in $elapsed"))
                    else -> _events.tryEmit(UiEvent.Snackbar("$verb $count/${items.size}: ${lastErr ?: "Error"}", isError = true))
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
        if (!guardFeature(preferences.value.featureArchiveStudioEnabled, "Archive Studio")) return
        val sourcePane = getActivePane()
        val destPane = if (options.saveToOppositePane) getOppositePane() else sourcePane
        val items = selectedNodes(sourcePane.id)
        if (items.isEmpty()) {
            _events.tryEmit(UiEvent.Snackbar("Select one or more files or folders first.", isError = true))
            return
        }
        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            val tracker = TransferTracker(
                title = "Creating ${options.format.displayName}",
                totalFiles = items.size,
                operationKind = "Archive"
            )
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
                clearTransferState(tracker)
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
        if (isLockedRootNode(node)) {
            blockLockedRootAction()
            return
        }
        if (!guardFeature(preferences.value.featureArchiveStudioEnabled, "Archive Studio")) return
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
        if (isLockedRootNode(node) || isLockedRootPane(destPane)) {
            blockLockedRootAction()
            return
        }
        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            val tracker = TransferTracker(
                title = if (onlyEntries != null) "Extracting ${onlyEntries.size} items" else "Extracting Archive",
                totalFiles = onlyEntries?.size ?: 1,
                operationKind = "Extract"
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
                clearTransferState(tracker)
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
            val tracker = TransferTracker(
                title = "Converting → ${options.format.displayName}",
                totalFiles = 1,
                operationKind = "Convert"
            )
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
                clearTransferState(tracker)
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
        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            _archiveBusy.value = true
            val tracker = TransferTracker(
                title = "Verifying ${archiveNode.name}",
                totalFiles = 1,
                totalBytes = archiveNode.sizeBytes.coerceAtLeast(0L),
                operationKind = "Verify"
            )
            tracker.emit(force = true)
            val opContext = kotlin.coroutines.coroutineContext
            try {
                repository.verifyArchiveNode(
                    archiveNode = archiveNode,
                    password = password,
                    rootEnabled = effectiveRootEnabled(),
                    onProgress = { name, delta, filesDone ->
                        OperationPauseGate.awaitIfPausedBlocking(opContext)
                        tracker.onDelta(name, delta, filesDone)
                    }
                ).fold(
                    onSuccess = { report -> _archiveIntegrityReport.value = report },
                    onFailure = { err ->
                        if (err !is CancellationException) {
                            _events.tryEmit(UiEvent.Snackbar(err.message ?: "Integrity check failed", isError = true))
                        }
                    }
                )
            } finally {
                _archiveBusy.value = false
                clearTransferState(tracker)
            }
        }
    }

    fun repairDamagedArchive(archiveNode: FileNode, password: String) {
        val destPane = getActivePane()
        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            _archiveBusy.value = true
            val tracker = TransferTracker(
                title = "Repairing ${archiveNode.name}",
                totalFiles = 1,
                totalBytes = archiveNode.sizeBytes.coerceAtLeast(0L),
                operationKind = "Repair"
            )
            tracker.emit(force = true)
            try {
                repository.repairArchiveNode(
                    archiveNode = archiveNode,
                    destPane = destPane,
                    password = password,
                    rootEnabled = effectiveRootEnabled(),
                    onProgress = { name, delta, filesDone ->
                        tracker.onDelta(name, delta, filesDone)
                    }
                ).fold(
                    onSuccess = { report ->
                        _archiveRepairReport.value = report
                        if (report.success) refreshBoth()
                    },
                    onFailure = { err ->
                        if (err !is CancellationException) {
                            _events.tryEmit(UiEvent.Snackbar(err.message ?: "Repair failed", isError = true))
                        }
                    }
                )
            } finally {
                _archiveBusy.value = false
                clearTransferState(tracker)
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
        if (!guardFeature(preferences.value.featurePropertiesHashesEnabled, "Properties & Checksums")) return
        viewModelScope.launch {
            repository.inspectProperties(node, effectiveRootEnabled()).fold(
                onSuccess = { info -> _viewerTarget.value = ViewerTarget.PropertiesSheet(info) },
                onFailure = { _events.tryEmit(UiEvent.Snackbar(it.message ?: "Unable to read properties", isError = true)) }
            )
        }
    }

    fun applyChmod(node: FileNode, octalMode: String, recursive: Boolean = false) {
        viewModelScope.launch {
            LinuxPosixMetadataEngine.applyChmod(
                path = node.path,
                octalMode = octalMode,
                recursive = recursive,
                rootShell = rootShell,
                rootEnabled = effectiveRootEnabled()
            ).fold(
                onSuccess = { normalized ->
                    _events.tryEmit(UiEvent.Snackbar("Updated mode to $normalized"))
                    refreshBoth()
                    if (_viewerTarget.value is ViewerTarget.PropertiesSheet) {
                        inspectProperties(node)
                    }
                },
                onFailure = { _events.tryEmit(UiEvent.Snackbar(it.message ?: "chmod failed", isError = true)) }
            )
        }
    }

    fun applyChown(node: FileNode, ownerGroup: String, recursive: Boolean = false) {
        viewModelScope.launch {
            if (!effectiveRootEnabled()) {
                _events.tryEmit(UiEvent.Snackbar("Enable Root Mode to change UID/GID ownership", isError = true))
                return@launch
            }
            LinuxPosixMetadataEngine.applyChown(node.path, ownerGroup, recursive, rootShell).fold(
                onSuccess = {
                    _events.tryEmit(UiEvent.Snackbar("Updated ownership to $ownerGroup"))
                    refreshBoth()
                    if (_viewerTarget.value is ViewerTarget.PropertiesSheet) {
                        inspectProperties(node)
                    }
                },
                onFailure = { _events.tryEmit(UiEvent.Snackbar(it.message ?: "chown failed", isError = true)) }
            )
        }
    }

    fun applySelinuxContext(node: FileNode, seContext: String, recursive: Boolean = false) {
        viewModelScope.launch {
            if (!effectiveRootEnabled()) {
                _events.tryEmit(UiEvent.Snackbar("Enable Root Mode to modify SELinux context", isError = true))
                return@launch
            }
            LinuxPosixMetadataEngine.applySelinuxContext(node.path, seContext, recursive, rootShell).fold(
                onSuccess = {
                    _events.tryEmit(UiEvent.Snackbar("Updated SELinux context"))
                    refreshBoth()
                    if (_viewerTarget.value is ViewerTarget.PropertiesSheet) {
                        inspectProperties(node)
                    }
                },
                onFailure = { _events.tryEmit(UiEvent.Snackbar(it.message ?: "chcon failed", isError = true)) }
            )
        }
    }

    fun createSymlinkForNode(targetNode: FileNode, destDirPath: String, linkName: String) {
        viewModelScope.launch {
            repository.createSymlink(
                parentDir = destDirPath,
                linkName = linkName,
                targetPath = targetNode.path,
                rootEnabled = effectiveRootEnabled()
            ).fold(
                onSuccess = {
                    _events.tryEmit(UiEvent.Snackbar("Created symlink $linkName → ${targetNode.name}"))
                    refreshBoth()
                },
                onFailure = { _events.tryEmit(UiEvent.Snackbar(it.message ?: "Symlink failed", isError = true)) }
            )
        }
    }

    fun openNodeViewer(pane: PaneState, node: FileNode) {
        if (isLockedRootNode(node)) {
            blockLockedRootAction()
            return
        }
        OperationLog.action("Open", "Open item", target = node.name, detail = "cat=${node.category} size=${node.sizeBytes}B path=${node.path}")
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
            if (!node.isDirectory && !node.isVirtualArchiveEntry && FileClassifier.isDirectEbookExtension(lowerExt)) {
                openBookInReader(node)
                return@launch
            }
            if (!node.isDirectory && !node.isVirtualArchiveEntry &&
                (node.category == FileCategory.ARCHIVE || FileClassifier.isPureArchiveFileName(node.name))
            ) {
                if (pane.viewMode == PaneViewMode.TREE) {
                    openNodeAs(pane.id, node, OpenAsMode.ARCHIVE)
                } else {
                    loadDirectory(
                        paneId = pane.id,
                        path = "${node.path}!/",
                        uri = if (node.backend == BackendType.SAF) node.uri else pane.currentUri,
                        label = node.name,
                        backend = node.backend,
                        safTreeUri = pane.safTreeUri
                    )
                }
                return@launch
            }
            when (node.category) {
                FileCategory.IMAGE -> {
                    if (!guardFeature(preferences.value.featureImageGalleryEnabled, "Image Gallery Viewer")) return@launch
                    val images = pane.files.filter { it.category == FileCategory.IMAGE }.distinctBy { it.id }
                    val index = images.indexOfFirst { it.id == node.id }.coerceAtLeast(0)
                    _viewerTarget.value = ViewerTarget.ImageGallery(index, if (images.isEmpty()) listOf(node) else images)
                }
                FileCategory.VIDEO -> {
                    if (!guardFeature(preferences.value.featureVideoLibraryEnabled, "Video Player")) return@launch
                    val videos = pane.files.filter { it.category == FileCategory.VIDEO }.distinctBy { it.id }
                    val list = if (videos.isEmpty()) listOf(node) else videos
                    val index = list.indexOfFirst { it.id == node.id }.coerceAtLeast(0)
                    _viewerTarget.value = ViewerTarget.VideoPlayer(node = node, playlist = list, initialIndex = index)
                }
                FileCategory.AUDIO -> {
                    if (!guardFeature(preferences.value.featureMusicLibraryEnabled, "Music Player")) return@launch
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
                FileCategory.PDF -> {
                    if (!guardFeature(preferences.value.featurePdfViewerEnabled, "PDF & Documents Reader")) return@launch
                    openBookInReader(node)
                }
                FileCategory.TEXT_CODE -> {
                    if (!guardFeature(preferences.value.featureTextEditorEnabled, "Text & Code Editor")) return@launch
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
                    if (!guardFeature(preferences.value.featureInlineArchiveBrowseEnabled, "Inline Archive Browsing")) return@launch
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
        if (isLockedRootNode(node)) {
            blockLockedRootAction()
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
                        if (!node.isDirectory) {
                            forcedArchiveIds(paneId).add(node.id)
                        }
                        val locs = currentLocations()
                        val matchingRow = pane.treeRows.firstOrNull { it.node.id == node.id || it.key == node.id }
                        if (matchingRow != null) {
                            if (matchingRow.key !in pane.expandedKeys) {
                                toggleTreeExpand(paneId, matchingRow)
                            } else {
                                fetchArchiveTreeChildren(paneId, node, locs)
                            }
                        } else {
                            paneFlow(paneId).update { state ->
                                state.copy(
                                    expandedKeys = state.expandedKeys + node.id,
                                    focusedDirKey = node.id,
                                    currentPath = if (node.isVirtualArchiveEntry) node.path else targetPath,
                                    currentUri = node.uri ?: state.currentUri,
                                    currentLabel = node.name,
                                    backend = node.backend,
                                    safTreeUri = state.safTreeUri,
                                    breadcrumbs = buildBreadcrumbs(
                                        if (node.isVirtualArchiveEntry) node.path else targetPath,
                                        node.uri,
                                        node.name,
                                        node.backend
                                    )
                                )
                            }
                            fetchArchiveTreeChildren(paneId, node, locs)
                        }
                    } else {
                        loadDirectory(
                            paneId = paneId,
                            path = targetPath,
                            uri = node.uri ?: pane.currentUri,
                            label = node.name,
                            backend = node.backend,
                            safTreeUri = pane.safTreeUri
                        )
                    }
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

    fun buildFileNodeFromUri(uri: Uri): FileNode {
        val ctx = getApplication<Application>()
        runCatching {
            ctx.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        val displayName = (repository.queryDisplayName(uri) ?: "document.bin")
            .replace('/', '_')
            .ifBlank { "document.bin" }
        val sizeBytes = repository.queryFileSize(uri).coerceAtLeast(0L)
        val ext = displayName.substringAfterLast('.', "")
        val mime = ctx.contentResolver.getType(uri)?.takeIf { it.isNotBlank() }
            ?: FileClassifier.mimeTypeForExtension(ext)
        val category = FileClassifier.classifyExtension(ext)
        return FileNode(
            id = "saf_doc_${uri.toString().hashCode()}_${displayName}",
            name = displayName,
            path = uri.toString(),
            uri = uri,
            isDirectory = false,
            sizeBytes = sizeBytes,
            lastModifiedMillis = System.currentTimeMillis(),
            mimeType = mime,
            extension = ext,
            category = category,
            permissions = "rw-",
            owner = "SAF",
            isReadable = true,
            isWritable = true,
            backend = BackendType.SAF
        )
    }

    fun openFileInTextEditor(node: FileNode) {
        if (!guardFeature(preferences.value.featureTextEditorEnabled, "Text & Code Editor")) return
        if (node.isDirectory) {
            _events.tryEmit(UiEvent.Snackbar("Select a file to open in the Text IDE"))
            return
        }
        viewModelScope.launch {
            repository.readTextFile(node, effectiveRootEnabled()).fold(
                onSuccess = { content ->
                    openTextEditorTab(
                        node = node,
                        content = content,
                        isReadOnly = !node.isWritable && !node.isVirtualArchiveEntry && !effectiveRootEnabled()
                    )
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Cannot open file as text", isError = true))
                }
            )
        }
    }

    fun openUriInTextEditor(uri: Uri) {
        if (!guardFeature(preferences.value.featureTextEditorEnabled, "Text & Code Editor")) return
        val node = buildFileNodeFromUri(uri)
        openFileInTextEditor(node)
    }

    fun openUriInHexEditor(uri: Uri) {
        if (!guardFeature(preferences.value.featureHexEditorEnabled, "Hex Binary Editor")) return
        val node = buildFileNodeFromUri(uri)
        openHexEditor(node)
    }

    private fun resolveActiveLocalWorkingDir(): File {
        val activePane = getActivePane()
        if (activePane.backend == BackendType.LOCAL &&
            activePane.currentPath.isNotBlank() &&
            !activePane.currentPath.contains("::")
        ) {
            val candidate = File(activePane.currentPath)
            if (candidate.exists() && candidate.isDirectory && candidate.canWrite()) {
                return candidate
            }
        }
        return repository.workspaceDir
    }

    fun createNewIdeFile(
        defaultExt: String,
        starterContent: String,
        customFileName: String? = null
    ) {
        if (!guardFeature(preferences.value.featureTextEditorEnabled, "Text & Code Editor")) return
        viewModelScope.launch {
            val cleanExt = defaultExt.trimStart('.').ifBlank { "txt" }
            val targetDir = resolveActiveLocalWorkingDir()
            val rawName = customFileName?.trim()?.takeIf { it.isNotEmpty() }
            val (targetFile, alreadyExists) = withContext(Dispatchers.IO) {
                val baseName = if (rawName != null) {
                    if (rawName.contains('.')) rawName else "$rawName.$cleanExt"
                } else {
                    var idx = 1
                    var candidate = File(targetDir, "untitled_$idx.$cleanExt")
                    while (candidate.exists() || _editorTabs.value.any { it.node.path == candidate.absolutePath }) {
                        idx++
                        candidate = File(targetDir, "untitled_$idx.$cleanExt")
                    }
                    candidate.name
                }
                val sanitized = baseName.replace('/', '_').replace('\\', '_')
                val file = File(targetDir, sanitized)
                file to file.exists()
            }
            val ext = targetFile.extension.ifBlank { cleanExt }
            val content = if (alreadyExists) {
                runCatching {
                    withContext(Dispatchers.IO) { targetFile.readText(Charsets.UTF_8) }
                }.getOrDefault(starterContent)
            } else {
                starterContent
            }
            val node = FileNode(
                id = "local_${targetFile.absolutePath}",
                name = targetFile.name,
                path = targetFile.absolutePath,
                isDirectory = false,
                sizeBytes = if (alreadyExists) targetFile.length() else content.toByteArray(Charsets.UTF_8).size.toLong(),
                lastModifiedMillis = if (alreadyExists) targetFile.lastModified() else System.currentTimeMillis(),
                mimeType = FileClassifier.mimeTypeForExtension(ext),
                extension = ext,
                category = FileCategory.TEXT_CODE,
                isReadable = true,
                isWritable = true,
                backend = BackendType.LOCAL
            )
            openTextEditorTab(
                node = node,
                content = content,
                isReadOnly = false,
                isNewUnsaved = !alreadyExists
            )
            if (!alreadyExists) {
                val folderLabel = targetDir.name.ifBlank { "current folder" }
                _events.tryEmit(UiEvent.Snackbar("New draft ready — tap Save to create in $folderLabel"))
            }
        }
    }

    fun saveBytesToNewUri(uri: Uri, bytes: ByteArray, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.use { out ->
                        out.write(bytes)
                    } ?: error("Cannot open output stream for destination URI")
                }
            }
            res.fold(
                onSuccess = {
                    val name = repository.queryDisplayName(uri) ?: "binary.bin"
                    _events.tryEmit(UiEvent.Snackbar("Saved copy (${bytes.size} bytes) to $name"))
                    onComplete(true)
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Failed to save binary copy", isError = true))
                    onComplete(false)
                }
            )
        }
    }

    fun openHexEditor(node: FileNode) {
        if (!guardFeature(preferences.value.featureHexEditorEnabled, "Hex Binary Editor")) return
        if (node.isDirectory) {
            _events.tryEmit(UiEvent.Snackbar("Select a file to open in the Hex Editor"))
            return
        }
        val readOnly = !node.isWritable && !node.isVirtualArchiveEntry && !effectiveRootEnabled()
        _viewerTarget.value = ViewerTarget.HexEditor(node = node, isReadOnly = readOnly)
    }

    fun openFileInHexEditorByPath(path: String) {
        if (path.isBlank()) return
        val f = File(path).canonicalFile
        if (f.exists() && f.isFile) {
            val node = repository.fileNodeFromLocal(f)
            openHexEditor(node)
        } else {
            _events.tryEmit(UiEvent.Snackbar("Target binary file not found: ${f.name}", isError = true))
        }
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

    fun openTextEditorTab(
        node: FileNode,
        content: String,
        isReadOnly: Boolean,
        isNewUnsaved: Boolean = false
    ) {
        if (!guardFeature(preferences.value.featureTextEditorEnabled, "Text & Code Editor")) return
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
                    useCrlf = useCrlf,
                    isNewUnsaved = isNewUnsaved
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
                    val savedBytes = newContent.toByteArray(Charsets.UTF_8).size.toLong()
                    val updatedNode = if (node.backend == BackendType.LOCAL) {
                        val f = File(node.path)
                        node.copy(
                            sizeBytes = if (f.exists()) f.length() else savedBytes,
                            lastModifiedMillis = if (f.exists()) f.lastModified() else System.currentTimeMillis()
                        )
                    } else {
                        node.copy(sizeBytes = savedBytes, lastModifiedMillis = System.currentTimeMillis())
                    }
                    _editorTabs.update { tabs ->
                        tabs.map {
                            if (it.id == node.id) {
                                it.copy(
                                    node = updatedNode,
                                    content = newContent,
                                    originalContent = newContent,
                                    isNewUnsaved = false
                                )
                            } else {
                                it
                            }
                        }
                    }
                    val activeTarget = _viewerTarget.value
                    if (activeTarget is ViewerTarget.TextEditor && activeTarget.node.id == node.id) {
                        _viewerTarget.value = ViewerTarget.TextEditor(updatedNode, newContent, activeTarget.isReadOnly)
                    }
                    followArchiveRedirectIfNeeded(_activePaneId.value)
                    val folderLabel = if (node.backend == BackendType.LOCAL) {
                        File(node.path).parentFile?.name?.takeIf { it.isNotBlank() }
                    } else {
                        null
                    }
                    val msg = if (folderLabel != null) "Saved ${node.name} in $folderLabel" else "Saved ${node.name}"
                    _events.tryEmit(UiEvent.Snackbar(msg))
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
            val tracker = TransferTracker(
                title = "Importing into ${pane.currentLabel}",
                totalFiles = uris.size,
                operationKind = "Import"
            )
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
                clearTransferState(tracker)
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

    fun saveEqSettings(
        enabled: Boolean,
        preset: String,
        preampDb: Float,
        bandsDb: List<Float>,
        stereoWidth: Float? = null,
        tubeHarmonics: Float? = null
    ) {
        val matchedDsp = AudioDspManager.PRESETS.firstOrNull {
            it.name.equals(preset, ignoreCase = true) || it.id.equals(preset, ignoreCase = true)
        }
        val effectiveWidth = stereoWidth ?: matchedDsp?.spatialStereoWidth ?: AudioDspManager.activePreset.value.spatialStereoWidth
        val effectiveTube = tubeHarmonics ?: matchedDsp?.tubeHarmonics ?: AudioDspManager.activePreset.value.tubeHarmonics
        AudioDspManager.toggleDsp(enabled)
        if (matchedDsp != null) AudioDspManager.selectPreset(matchedDsp)
        AudioPlaybackController.updateEq(enabled, preampDb, bandsDb, effectiveWidth, effectiveTube)
        viewModelScope.launch { prefsRepo.saveEqSettings(enabled, preset, preampDb, bandsDb) }
    }

    fun applyDspPreset(preset: DspPreset) {
        AudioDspManager.toggleDsp(true)
        AudioDspManager.selectPreset(preset)
        AudioPlaybackController.updateEq(
            enabled = true,
            preampDb = preset.preampDb,
            bandsDb = preset.bandsDb,
            stereoWidth = preset.spatialStereoWidth,
            tubeHarmonics = preset.tubeHarmonics
        )
        viewModelScope.launch {
            prefsRepo.saveEqSettings(true, preset.name, preset.preampDb, preset.bandsDb)
        }
    }

    fun toggleDspEngine(enabled: Boolean) {
        AudioDspManager.toggleDsp(enabled)
        val active = AudioDspManager.activePreset.value
        AudioPlaybackController.updateEq(
            enabled = enabled,
            preampDb = active.preampDb,
            bandsDb = active.bandsDb,
            stereoWidth = active.spatialStereoWidth,
            tubeHarmonics = active.tubeHarmonics
        )
        viewModelScope.launch {
            prefsRepo.saveEqSettings(enabled, active.name, active.preampDb, active.bandsDb)
        }
    }

    fun saveCrossfadeSeconds(seconds: Int) {
        AudioPlaybackController.updateCrossfade(seconds)
        viewModelScope.launch {
            prefsRepo.setCrossfadeSeconds(seconds)
            _events.tryEmit(UiEvent.Snackbar(if (seconds == 0) "Crossfade disabled" else "Crossfade set to ${seconds}s"))
        }
    }

    fun saveLyricsFontSize(sizeSp: Float) {
        viewModelScope.launch { prefsRepo.setLyricsFontSizeSp(sizeSp.coerceIn(12f, 36f)) }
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

    fun replaceMediaArtwork(node: FileNode, imageUri: Uri) {
        viewModelScope.launch {
            mediaMetadata.replaceArtwork(node, imageUri).fold(
                onSuccess = { msg ->
                    val refreshed = mediaMetadata.readMetadata(node)
                    _editingMetadata.value = node to refreshed
                    _activeTrackTags.value = refreshed.copy(isOfflineSaved = mediaMetadata.isSavedOffline(node))
                    AudioPlaybackController.refreshCurrentArtwork()
                    AudioPlaybackController.refreshCurrentTags()
                    if (_showMusicLibrary.value) scanMusicLibrary()
                    _events.tryEmit(UiEvent.Snackbar(msg))
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Failed to replace artwork", isError = true))
                }
            )
        }
    }

    fun batchUpdateMediaMetadata(
        nodes: List<FileNode>,
        artist: String?,
        album: String?,
        albumArtist: String?,
        composer: String?,
        discNumber: String?,
        genre: String?,
        year: String?,
        mood: String?,
        comment: String?
    ) {
        viewModelScope.launch {
            mediaMetadata.batchUpdateMetadata(
                nodes = nodes,
                artist = artist,
                album = album,
                albumArtist = albumArtist,
                composer = composer,
                discNumber = discNumber,
                genre = genre,
                year = year,
                mood = mood,
                comment = comment
            ).fold(
                onSuccess = { count ->
                    AudioPlaybackController.refreshCurrentTags()
                    if (_showMusicLibrary.value) scanMusicLibrary()
                    _events.tryEmit(UiEvent.Snackbar("Updated metadata for $count track(s)"))
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Batch tag edit failed", isError = true))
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
        if (!guardFeature(preferences.value.featureMusicLibraryEnabled, "Music Library")) return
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
        val activeDsp = AudioDspManager.activePreset.value
        val dspOn = AudioDspManager.dspEnabled.value
        AudioPlaybackController.playQueue(
            context = getApplication<Application>(),
            items = playlist,
            initialIndex = safeIdx,
            startShuffled = startShuffled,
            playlistLabel = playlistLabel,
            eqEnabled = dspOn || prefs.eqEnabled,
            eqPreampDb = if (dspOn) activeDsp.preampDb else prefs.eqPreampDb,
            eqBandsDb = if (dspOn) activeDsp.bandsDb else prefs.eqBandsDb,
            crossfadeSeconds = prefs.crossfadeSeconds,
            stereoWidth = if (dspOn) activeDsp.spatialStereoWidth else 1.0f,
            tubeHarmonics = if (dspOn) activeDsp.tubeHarmonics else 0.0f
        )
        _showMusicLibrary.value = false
        _viewerTarget.value = ViewerTarget.AudioPlayer(
            initialIndex = safeIdx,
            items = playlist,
            startShuffled = startShuffled,
            playlistLabel = playlistLabel
        )
    }

    fun playNextFromMusicLibrary(nodes: List<FileNode>, playlistLabel: String = "") {
        if (nodes.isEmpty()) return
        val prefs = preferences.value
        val activeDsp = AudioDspManager.activePreset.value
        val dspOn = AudioDspManager.dspEnabled.value
        AudioPlaybackController.enqueueNext(
            context = getApplication<Application>(),
            nodes = nodes,
            playlistLabel = playlistLabel.ifBlank { "Now Playing" },
            eqEnabled = dspOn || prefs.eqEnabled,
            eqPreampDb = if (dspOn) activeDsp.preampDb else prefs.eqPreampDb,
            eqBandsDb = if (dspOn) activeDsp.bandsDb else prefs.eqBandsDb,
            crossfadeSeconds = prefs.crossfadeSeconds,
            stereoWidth = if (dspOn) activeDsp.spatialStereoWidth else 1.0f,
            tubeHarmonics = if (dspOn) activeDsp.tubeHarmonics else 0.0f
        )
        val label = if (nodes.size == 1) {
            "Playing next: ${nodes.first().name.substringBeforeLast('.')}"
        } else {
            "Playing next: ${nodes.size} tracks"
        }
        notifyMessage(label)
    }

    fun addToQueueFromMusicLibrary(nodes: List<FileNode>, playlistLabel: String = "") {
        if (nodes.isEmpty()) return
        val prefs = preferences.value
        val activeDsp = AudioDspManager.activePreset.value
        val dspOn = AudioDspManager.dspEnabled.value
        AudioPlaybackController.enqueueLast(
            context = getApplication<Application>(),
            nodes = nodes,
            playlistLabel = playlistLabel.ifBlank { "Now Playing" },
            eqEnabled = dspOn || prefs.eqEnabled,
            eqPreampDb = if (dspOn) activeDsp.preampDb else prefs.eqPreampDb,
            eqBandsDb = if (dspOn) activeDsp.bandsDb else prefs.eqBandsDb,
            crossfadeSeconds = prefs.crossfadeSeconds,
            stereoWidth = if (dspOn) activeDsp.spatialStereoWidth else 1.0f,
            tubeHarmonics = if (dspOn) activeDsp.tubeHarmonics else 0.0f
        )
        val label = if (nodes.size == 1) {
            "Added to queue: ${nodes.first().name.substringBeforeLast('.')}"
        } else {
            "Added ${nodes.size} tracks to queue"
        }
        notifyMessage(label)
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

    fun openDocumentsLibrary() {
        _showMusicLibrary.value = false
        _showVideoLibrary.value = false
        _showDocumentsLibrary.value = true
    }

    fun closeDocumentsLibrary() {
        _showDocumentsLibrary.value = false
    }

    fun openBookInReader(node: FileNode, initialPage: Int = -1) {
        _showDocumentsLibrary.value = false
        _viewerTarget.value = ViewerTarget.EbookReader(node = node, initialPage = initialPage)
    }

    fun openBookRecordInReader(book: BookRecord, initialPage: Int = -1) {
        val uri = book.uriString.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
        val file = File(book.path)
        val ext = file.extension.ifBlank { book.format.extensions.first() }
        val node = FileNode(
            id = book.id,
            name = file.name.ifBlank { "${book.title}.$ext" },
            path = book.path,
            uri = uri,
            isDirectory = false,
            sizeBytes = if (file.exists()) file.length() else book.sizeBytes,
            lastModifiedMillis = if (file.exists()) file.lastModified() else book.lastModifiedMillis,
            mimeType = FileClassifier.mimeTypeForExtension(ext),
            extension = ext,
            category = if (book.format == com.example.data.ebook.BookFormat.PDF) FileCategory.PDF else FileCategory.ARCHIVE,
            backend = if (uri?.scheme == "content" && !file.exists()) BackendType.SAF else BackendType.LOCAL
        )
        openBookInReader(node, initialPage)
    }

    fun enterSystemFilePickerMode() {
        _systemFilePickerMode.value = true
        notifyMessage("Select a file to return to the requesting app")
    }

    fun clearSystemFilePickerMode() {
        _systemFilePickerMode.value = false
    }

    fun dismissIncomingShareRequest() {
        _incomingShareRequest.value = null
    }

    fun dismissIncomingProcessText() {
        _incomingProcessText.value = null
    }

    fun handleProcessTextIntent(intent: Intent) {
        val text = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim().orEmpty()
        if (text.isNotBlank()) {
            val readOnly = intent.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
            _incomingProcessText.value = IncomingProcessTextRequest(text = text, readOnly = readOnly)
        }
    }

    fun saveProcessTextAsNote(text: String) {
        viewModelScope.launch {
            ebookAnnotationEngine.ensureLoaded()
            ebookAnnotationEngine.addNote(
                bookId = "quick_notes",
                chapterIndex = 0,
                pageIndex = 0,
                excerpt = "",
                noteText = text
            )
            notifyMessage("Saved text note to Documents")
        }
    }

    fun handleIncomingShareIntent(intent: Intent, mode: IncomingShareMode) {
        val uris = buildList {
            if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
                @Suppress("DEPRECATION")
                val list = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                if (list != null) addAll(list)
            } else {
                @Suppress("DEPRECATION")
                val single = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                if (single != null) add(single)
            }
        }.distinct()
        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val mime = intent.type ?: "*/*"

        if (uris.isEmpty() && sharedText.isNotBlank()) {
            _incomingProcessText.value = IncomingProcessTextRequest(text = sharedText)
            return
        }
        if (uris.isEmpty()) return

        val req = IncomingShareRequest(uris = uris, mode = mode, sharedText = sharedText, mimeType = mime)
        if (mode == IncomingShareMode.CHOOSER) {
            _incomingShareRequest.value = req
        } else {
            executeShareAction(req, mode)
        }
    }

    fun executeShareAction(request: IncomingShareRequest, mode: IncomingShareMode) {
        _incomingShareRequest.value = null
        val uris = request.uris
        if (uris.isEmpty()) return
        when (mode) {
            IncomingShareMode.SAVE_TO_STORAGE -> {
                importUrisIntoActivePane(uris)
            }
            IncomingShareMode.ARCHIVE -> {
                viewModelScope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            val activeDir = File(getActivePane().currentPath).takeIf { it.exists() && it.isDirectory && it.canWrite() }
                                ?: File(android.os.Environment.getExternalStorageDirectory(), "DPF/Archives").apply { mkdirs() }
                            val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(java.util.Date())
                            val zipFile = File(activeDir, "Shared_Archive_$stamp.zip")
                            val usedNames = HashSet<String>()
                            java.util.zip.ZipOutputStream(java.io.FileOutputStream(zipFile)).use { zos ->
                                uris.forEachIndexed { idx, uri ->
                                    val baseName = (repository.queryDisplayName(uri)
                                        ?: uri.lastPathSegment?.substringAfterLast('/')
                                        ?: "shared_item_${idx + 1}")
                                        .replace("/", "_").replace("..", "")
                                    var entryName = baseName
                                    var dup = 1
                                    while (!usedNames.add(entryName)) {
                                        val dot = baseName.lastIndexOf('.')
                                        entryName = if (dot > 0) "${baseName.substring(0, dot)}_$dup${baseName.substring(dot)}" else "${baseName}_$dup"
                                        dup++
                                    }
                                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                                        zos.putNextEntry(java.util.zip.ZipEntry(entryName))
                                        input.copyTo(zos)
                                        zos.closeEntry()
                                    }
                                }
                            }
                            zipFile
                        }
                    }
                    refreshPane(getActivePane().id)
                    result.fold(
                        onSuccess = { f -> notifyMessage("Archived ${uris.size} item(s) to ${f.name}") },
                        onFailure = { err -> notifyMessage(err.message ?: "Failed to archive shared items", isError = true) }
                    )
                }
            }
            IncomingShareMode.MUSIC_PLAYER -> {
                viewModelScope.launch {
                    val nodes = uris.map { buildExternalNode(it, request.mimeType, FileCategory.AUDIO) }
                    playFromMusicLibrary(nodes, 0, false, "Shared Audio")
                }
            }
            IncomingShareMode.VIDEO_PLAYER -> {
                viewModelScope.launch {
                    val nodes = uris.map { buildExternalNode(it, request.mimeType, FileCategory.VIDEO) }
                    _showMusicLibrary.value = false
                    _showDocumentsLibrary.value = false
                    _viewerTarget.value = ViewerTarget.VideoPlayer(node = nodes.first(), playlist = nodes, initialIndex = 0)
                }
            }
            IncomingShareMode.DOCUMENTS_READER -> {
                viewModelScope.launch {
                    val node = buildExternalNode(uris.first(), request.mimeType, FileCategory.PDF)
                    openBookInReader(node)
                }
            }
            IncomingShareMode.CHOOSER -> _incomingShareRequest.value = request
        }
    }

    private suspend fun buildExternalNode(uri: Uri, fallbackMime: String, fallbackCat: FileCategory): FileNode {
        val displayName = repository.queryDisplayName(uri)
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "shared_item"
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val mime = (getApplication<Application>().contentResolver.getType(uri)
            ?: fallbackMime.takeIf { it != "*/*" }
            ?: FileClassifier.mimeTypeForExtension(ext)).lowercase(Locale.ROOT)
        val sizeBytes = repository.queryFileSize(uri).coerceAtLeast(0L)
        val isLocalFileUri = uri.scheme.equals("file", ignoreCase = true)
        val path = if (isLocalFileUri) uri.path ?: displayName else uri.toString()
        val backend = if (isLocalFileUri) BackendType.LOCAL else BackendType.SAF
        return FileNode(
            id = "ext:$uri",
            name = displayName,
            path = path,
            uri = uri,
            isDirectory = false,
            sizeBytes = sizeBytes,
            lastModifiedMillis = System.currentTimeMillis(),
            mimeType = mime,
            extension = ext,
            category = if (ext.isNotBlank()) FileClassifier.classifyExtension(ext) else fallbackCat,
            backend = backend
        )
    }

    /**
     * Handles native Android ACTION_VIEW and ACTION_EDIT intents across ALL supported formats:
     * audio, video, M3U/M3U8 playlists, EPUB/PDF/FB2/CBZ/MOBI eBooks, images, archives,
     * APKs, and text/code files.
     */
    fun handleExternalMediaIntent(intent: Intent) {
        val uri = intent.data ?: return
        viewModelScope.launch {
            val externalNode = buildExternalNode(uri, intent.type ?: "*/*", FileCategory.BINARY)
            val ext = externalNode.extension
            val mime = externalNode.mimeType
            val isPlaylist = ext == "m3u" || ext == "m3u8" || mime.contains("mpegurl")
            val isVideo = mime.startsWith("video/") || externalNode.category == FileCategory.VIDEO
            val isAudio = mime.startsWith("audio/") || externalNode.category == FileCategory.AUDIO
            val isImage = mime.startsWith("image/") || externalNode.category == FileCategory.IMAGE
            val isEbookOrPdf = FileClassifier.isDirectEbookExtension(ext) ||
                ext == "pdf" ||
                mime == "application/pdf" ||
                mime == "application/epub+zip" ||
                mime == "application/x-fictionbook+xml" ||
                mime == "application/vnd.comicbook+zip" ||
                mime == "application/x-mobipocket-ebook"
            val isArchive = externalNode.category == FileCategory.ARCHIVE || FileClassifier.isPureArchiveFileName(externalNode.name)
            val isText = mime.startsWith("text/") || externalNode.category == FileCategory.TEXT_CODE

            _showMusicLibrary.value = false
            _showVideoLibrary.value = false
            _showDocumentsLibrary.value = false
            _showAddonManager.value = false
            _showThemeStudio.value = false

            when {
                isPlaylist -> importM3uFromNode(externalNode)
                isEbookOrPdf -> openBookInReader(externalNode)
                isVideo -> _viewerTarget.value = ViewerTarget.VideoPlayer(
                    node = externalNode,
                    playlist = listOf(externalNode),
                    initialIndex = 0
                )
                isAudio -> playFromMusicLibrary(
                    playlist = listOf(externalNode),
                    index = 0,
                    startShuffled = false,
                    playlistLabel = "External Audio"
                )
                isImage -> _viewerTarget.value = ViewerTarget.ImageGallery(0, listOf(externalNode))
                isArchive -> openNodeAs(getActivePane().id, externalNode, OpenAsMode.ARCHIVE)
                isText -> {
                    repository.readTextFile(externalNode, effectiveRootEnabled()).fold(
                        onSuccess = { content -> openTextEditorTab(externalNode, content, isReadOnly = false) },
                        onFailure = { openBookInReader(externalNode) }
                    )
                }
                else -> openHexEditor(externalNode)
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
        if (!guardFeature(preferences.value.featureAddonsEnabled, "Add-ons & Extensions")) return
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
        navigateToLocation(
            _activePaneId.value,
            StorageLocation(
                id = "dpf_addons",
                label = "Add-ons",
                subtitle = "DPF / Add-ons",
                path = repository.addonsDir.absolutePath,
                backend = BackendType.LOCAL
            )
        )
    }

    fun openPathInActivePane(path: String, label: String = "Storage") {
        if (path.isBlank()) return
        val f = File(path).canonicalFile
        val filesRoot = getApplication<Application>().filesDir.canonicalPath
        if (!f.exists() && f.path.startsWith(filesRoot)) {
            f.mkdirs()
        }
        if (!f.exists() || !f.isDirectory) {
            _events.tryEmit(UiEvent.Snackbar("Folder not found: ${f.name}", isError = true))
            return
        }
        navigateToLocation(
            _activePaneId.value,
            StorageLocation(
                id = "cross_${f.name}_${f.hashCode()}",
                label = if (label.isNotBlank()) label else f.name,
                subtitle = f.parent ?: f.absolutePath,
                path = f.absolutePath,
                backend = BackendType.LOCAL
            )
        )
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
                    val matched = AudioDspManager.PRESETS.firstOrNull {
                        it.name.equals(preset.presetName, ignoreCase = true) ||
                            it.name.contains(preset.presetName, ignoreCase = true)
                    }
                    saveEqSettings(
                        enabled = true,
                        preset = matched?.name ?: preset.presetName,
                        preampDb = preset.preampDb,
                        bandsDb = preset.bandsDb,
                        stereoWidth = matched?.spatialStereoWidth ?: 1.0f,
                        tubeHarmonics = matched?.tubeHarmonics ?: 0.0f
                    )
                    preset.crossfadeSeconds?.let { saveCrossfadeSeconds(it) }
                    _events.tryEmit(UiEvent.Snackbar("DSP active in Music & Video: ${matched?.name ?: preset.presetName}"))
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
        if (!guardFeature(preferences.value.featureThemeStudioEnabled, "Theme Studio")) return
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
        navigateToLocation(
            _activePaneId.value,
            StorageLocation(
                id = "dpf_themes",
                label = "Themes",
                subtitle = "DPF / Themes",
                path = repository.themesDir.absolutePath,
                backend = BackendType.LOCAL
            )
        )
    }

    fun openFontsFolder() {
        _showThemeStudio.value = false
        navigateToLocation(
            _activePaneId.value,
            StorageLocation(
                id = "dpf_fonts",
                label = "Fonts",
                subtitle = "DPF / Fonts",
                path = repository.fontsDir.absolutePath,
                backend = BackendType.LOCAL
            )
        )
    }

    fun openLocationById(id: String) {
        val loc = currentLocations().firstOrNull { it.id == id } ?: return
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
        if (!guardFeature(preferences.value.featureVideoLibraryEnabled, "Video Library")) return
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
        if (!guardFeature(preferences.value.featureVideoLibraryEnabled, "Video Player")) return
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
        if (!guardFeature(preferences.value.featureAppManagerEnabled, "App & Package Manager")) return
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
        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            val tracker = TransferTracker(
                title = "Exporting ${app.appName} ($format)",
                totalFiles = 1,
                totalBytes = app.apkSizeBytes.coerceAtLeast(0L),
                canPause = false,
                operationKind = "Export App"
            )
            tracker.emit(force = true)
            tracker.onDelta(app.packageName, 0L, 0)
            try {
                appPackageRepository.exportInstalledApp(app, destDir, format).fold(
                    onSuccess = { file ->
                        tracker.onDelta(file.name, app.apkSizeBytes.coerceAtLeast(0L), 1)
                        refreshBoth()
                        _events.tryEmit(UiEvent.Snackbar("Exported ${file.name} → ${destPane.currentLabel}"))
                    },
                    onFailure = { err ->
                        if (err !is CancellationException) {
                            _events.tryEmit(UiEvent.Snackbar(err.message ?: "Export failed", isError = true))
                        }
                    }
                )
            } finally {
                clearTransferState(tracker)
            }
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

    fun prepareSplitBundle(
        result: com.example.data.apk.PackageInspectResult,
        onReady: (com.example.data.apk.ExtractedSplitBundleResult) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            val safeDirName = "${result.appName}_v${result.versionName}_splits"
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "bundle_splits" }
            val outDir = File(File(repository.archivesDir, "ExtractedBundles"), safeDirName)
            appPackageRepository.extractAndVerifySplitBundle(result.file, outDir).fold(
                onSuccess = { extracted ->
                    refreshBoth()
                    _events.tryEmit(
                        UiEvent.Snackbar(
                            "Prepared ${extracted.extractedApks.size} APK split(s) in ${outDir.name}"
                        )
                    )
                    onReady(extracted)
                },
                onFailure = { err ->
                    val msg = err.message ?: "Failed to extract split bundle"
                    _events.tryEmit(UiEvent.Snackbar(msg, isError = true))
                    onError(msg)
                }
            )
        }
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
        if (isLockedRootNode(node)) {
            blockLockedRootAction()
            return
        }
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
        if (nodes.any { isLockedRootNode(it) }) {
            blockLockedRootAction()
            return
        }
        _clipboard.value = ClipboardState(paneId = paneId, nodes = nodes, isCut = isCut)
        _events.tryEmit(
            UiEvent.Snackbar("${if (isCut) "Cut" else "Copied"} ${nodes.size} item(s) to clipboard")
        )
    }

    fun pasteClipboardIntoPane(destPaneId: PaneId) {
        val clip = _clipboard.value ?: return
        val destPane = getPane(destPaneId)
        if (isLockedRootPane(destPane)) {
            blockLockedRootAction()
            return
        }
        val items = clip.nodes
        val move = clip.isCut
        OperationLog.action("Transfer", if (move) "Paste (Move)" else "Paste (Copy)", target = "${items.size} item(s) -> ${destPane.currentLabel}")
        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            val tracker = TransferTracker(
                title = "${if (move) "Moving" else "Pasting"} into ${destPane.currentLabel}",
                totalFiles = items.size,
                operationKind = if (move) "Move" else "Paste"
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
                clearTransferState(tracker)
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

    fun toggleInlineInfo(
        paneId: PaneId,
        key: String,
        node: FileNode,
        isDriveRoot: Boolean = false,
        totalBytes: Long = 0L,
        freeBytes: Long = 0L
    ) {
        if (!preferences.value.featureInlineTelemetryEnabled) return
        val currentlyExpanded = key in paneFlow(paneId).value.expandedInfoKeys
        paneFlow(paneId).update { state ->
            val next = if (currentlyExpanded) state.expandedInfoKeys - key else state.expandedInfoKeys + key
            state.copy(expandedInfoKeys = next)
        }
        if (currentlyExpanded) {
            inlineTelemetryJobs.remove(key)?.cancel()
            return
        }
        loadInlineTelemetry(
            key = key,
            node = node,
            isDriveRoot = isDriveRoot,
            totalBytes = totalBytes,
            freeBytes = freeBytes
        )
    }

    fun toggleStorageLocationInfo(location: StorageLocation) {
        if (!preferences.value.featureInlineTelemetryEnabled) return
        val key = "storage:${location.id}"
        val currentlyExpanded = location.id in _expandedStorageLocationIds.value
        _expandedStorageLocationIds.update { set ->
            if (currentlyExpanded) set - location.id else set + location.id
        }
        if (currentlyExpanded) {
            inlineTelemetryJobs.remove(key)?.cancel()
            return
        }
        val storageNode = FileNode(
            id = key,
            name = location.label,
            path = location.path,
            uri = location.uri,
            isDirectory = true,
            sizeBytes = location.totalBytes,
            lastModifiedMillis = 0L,
            mimeType = "inode/directory",
            extension = "",
            category = FileCategory.FOLDER,
            permissions = if (location.backend == BackendType.ROOT) "rwx" else "rw-",
            isReadable = true,
            isWritable = location.backend != BackendType.ROOT || effectiveRootEnabled(),
            backend = location.backend
        )
        loadInlineTelemetry(
            key = key,
            node = storageNode,
            isDriveRoot = true,
            totalBytes = location.totalBytes,
            freeBytes = location.freeBytes
        )
    }

    private fun loadInlineTelemetry(
        key: String,
        node: FileNode,
        isDriveRoot: Boolean,
        totalBytes: Long,
        freeBytes: Long
    ) {
        val hashesAllowed = preferences.value.featurePropertiesHashesEnabled
        val stamp = "${node.path}|${node.lastModifiedMillis}|${node.sizeBytes}|$totalBytes|$freeBytes|$isDriveRoot|$hashesAllowed|${effectiveRootEnabled()}"
        val cached = _inlineTelemetry.value[key]
        if (cached != null && !cached.isLoading && inlineTelemetryStamps[key] == stamp) {
            return
        }

        val initial = buildBaselineInlineTelemetry(
            key = key,
            node = node,
            isDriveRoot = isDriveRoot,
            totalBytes = totalBytes,
            freeBytes = freeBytes,
            hashesAllowed = hashesAllowed
        )
        _inlineTelemetry.update { it + (key to initial) }
        if (!initial.isLoading) {
            inlineTelemetryStamps[key] = stamp
            return
        }

        inlineTelemetryJobs.remove(key)?.cancel()
        inlineTelemetryJobs[key] = viewModelScope.launch {
            if (isDriveRoot) {
                val resolved = withContext(Dispatchers.IO) {
                    val f = if (node.backend == BackendType.LOCAL && node.path.isNotBlank()) File(node.path) else null
                    val mod = f?.lastModified()?.takeIf { it > 0L } ?: node.lastModifiedMillis
                    val perm = if (f != null) {
                        val r = if (f.canRead()) "r" else "-"
                        val w = if (f.canWrite()) "w" else "-"
                        val x = if (f.canExecute()) "x" else "-"
                        "${node.backend.name} ($r$w$x)"
                    } else {
                        initial.permissionsText
                    }
                    initial.copy(
                        isLoading = false,
                        modifiedText = if (mod > 0L) FileClassifier.formatDateFull(mod) else "Live Volume",
                        permissionsText = perm
                    )
                }
                inlineTelemetryStamps[key] = stamp
                _inlineTelemetry.update { it + (key to resolved) }
            } else {
                repository.inspectProperties(node, effectiveRootEnabled()).fold(
                    onSuccess = { info ->
                        val resolved = if (node.isDirectory) {
                            val items = info.itemCount ?: 0
                            val files = info.fileCount ?: 0
                            val dirs = info.folderCount ?: 0
                            val totalSz = info.totalDirSize ?: 0L
                            initial.copy(
                                isLoading = false,
                                sizeText = "${FileClassifier.formatBytes(totalSz)} • $items items (${files}F/${dirs}D)",
                                fileTypeText = info.magicDescription.ifBlank { initial.fileTypeText },
                                sha256 = "— (Directory)",
                                md5 = "— (Directory)"
                            )
                        } else {
                            val typeSummary = if (info.magicDescription.isNotBlank() && info.magicDescription != "Unknown Binary") {
                                "${node.mimeType} • ${info.magicDescription}"
                            } else {
                                initial.fileTypeText
                            }
                            initial.copy(
                                isLoading = false,
                                fileTypeText = typeSummary,
                                sha256 = info.sha256,
                                md5 = info.md5
                            )
                        }
                        inlineTelemetryStamps[key] = stamp
                        _inlineTelemetry.update { it + (key to resolved) }
                    },
                    onFailure = { err ->
                        _inlineTelemetry.update {
                            it + (key to initial.copy(
                                isLoading = false,
                                sha256 = "Unavailable",
                                md5 = "Unavailable",
                                errorText = err.message ?: "Inspect failed"
                            ))
                        }
                    }
                )
            }
            trimInlineTelemetryCache()
        }
    }

    private fun trimInlineTelemetryCache(maxEntries: Int = 120) {
        val current = _inlineTelemetry.value
        if (current.size <= maxEntries) return
        val keepKeys = _leftPane.value.expandedInfoKeys +
            _rightPane.value.expandedInfoKeys +
            _expandedStorageLocationIds.value
        val trimmed = LinkedHashMap<String, InlineTelemetry>(maxEntries)
        current.forEach { (k, v) ->
            if (k in keepKeys) trimmed[k] = v
        }
        val remainingSlots = (maxEntries - trimmed.size).coerceAtLeast(0)
        if (remainingSlots > 0) {
            current.entries
                .asSequence()
                .filter { it.key !in keepKeys }
                .toList()
                .takeLast(remainingSlots)
                .forEach { trimmed[it.key] = it.value }
        }
        _inlineTelemetry.value = trimmed
        inlineTelemetryStamps.keys.retainAll(trimmed.keys)
    }

    /**
     * Releases transient background caches and closed overlay data under Android memory pressure
     * while keeping active panes, expanded tree nodes, and any open text/hex editor tabs intact.
     */
    @Suppress("UNUSED_PARAMETER")
    fun trimMemory(level: Int) {
        inlineTelemetryJobs.values.forEach { it.cancel() }
        inlineTelemetryJobs.clear()

        listOf(PaneId.LEFT, PaneId.RIGHT).forEach { paneId ->
            val expanded = paneFlow(paneId).value.expandedKeys
            val cache = childrenCache(paneId)
            val errs = errorCache(paneId)
            cache.keys.retainAll(expanded)
            errs.keys.retainAll(expanded)
            if (paneFlow(paneId).value.viewMode == PaneViewMode.TREE) {
                flatRawCache(paneId).clear()
            }
        }

        val activeTelemetryKeys = _leftPane.value.expandedInfoKeys +
            _rightPane.value.expandedInfoKeys +
            _expandedStorageLocationIds.value
        _inlineTelemetry.update { map -> map.filterKeys { it in activeTelemetryKeys } }
        inlineTelemetryStamps.keys.retainAll(activeTelemetryKeys)

        if (!_showMusicLibrary.value && _nowPlaying.value == null) {
            _musicTracks.value = emptyList()
        }
        if (!_showVideoLibrary.value) {
            _videoItems.value = emptyList()
        }
        if (!_showAppManager.value) {
            _installedApps.value = emptyList()
        }
        if (!_showDiskMap.value) {
            _diskMapAnalysis.value = null
        }
        if (!_showAdvancedSearch.value) {
            _advSearchResults.value = emptyList()
        }
        if (!_showDuplicateFinder.value) {
            _dupReport.value = null
            _dupSelectedPaths.value = emptySet()
        }
        if (!_showRecycleBin.value) {
            _recycleBinItems.value = emptyList()
        }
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

    fun setShowVideoLauncherShortcut(show: Boolean) {
        viewModelScope.launch {
            prefsRepo.setShowVideoLauncherShortcut(show)
            OperatingModeManager.syncVideoPlayerLauncherVisibility(getApplication(), show)
        }
    }

    fun setShowMusicLauncherShortcut(show: Boolean) {
        viewModelScope.launch {
            prefsRepo.setShowMusicLauncherShortcut(show)
            OperatingModeManager.syncMusicPlayerLauncherVisibility(getApplication(), show)
        }
    }

    fun setShowValhallaLauncherShortcut(show: Boolean) {
        val mode = preferences.value.operatingMode
        if (show && !mode.allowsValhallaHall()) {
            _events.tryEmit(UiEvent.Snackbar("Switch to Workstation Mode to enable the Valhalla Hall launcher icon"))
            return
        }
        viewModelScope.launch {
            prefsRepo.setShowValhallaLauncherShortcut(show)
            OperatingModeManager.syncValhallaLauncherVisibility(getApplication(), mode, show)
        }
    }

    fun setShowSpFlashLauncherShortcut(show: Boolean) {
        val mode = preferences.value.operatingMode
        if (show && !mode.allowsSpFlashTool()) {
            _events.tryEmit(UiEvent.Snackbar("Switch to Workstation Mode to enable the SP Flash Tool launcher icon"))
            return
        }
        viewModelScope.launch {
            prefsRepo.setShowSpFlashLauncherShortcut(show)
            OperatingModeManager.syncSpFlashLauncherVisibility(getApplication(), mode, show)
        }
    }

    fun setShowImagerLauncherShortcut(show: Boolean) {
        val mode = preferences.value.operatingMode
        if (show && !mode.allowsImager()) {
            _events.tryEmit(UiEvent.Snackbar("Switch to Workstation Mode to enable the Imager launcher icon"))
            return
        }
        viewModelScope.launch {
            prefsRepo.setShowImagerLauncherShortcut(show)
            OperatingModeManager.syncImagerLauncherVisibility(getApplication(), mode, show)
        }
    }

    fun setShowSimulationTestKits(show: Boolean) {
        viewModelScope.launch {
            prefsRepo.setShowSimulationTestKits(show)
            _events.tryEmit(
                UiEvent.Snackbar(
                    if (show) "Simulation test kits shown across flashing tools"
                    else "Simulation test kits hidden across flashing tools"
                )
            )
        }
    }

    fun setPromptAdminFullName(name: String) {
        viewModelScope.launch {
            prefsRepo.setPromptAdminFullName(name)
        }
    }

    fun setSubtitleBgStyle(style: String) {
        viewModelScope.launch { prefsRepo.setSubtitleBgStyle(style) }
    }

    fun setSubtitleTextColor(color: String) {
        viewModelScope.launch { prefsRepo.setSubtitleTextColor(color) }
    }

    fun setHasCompletedIntroTour(completed: Boolean) {
        viewModelScope.launch { prefsRepo.setHasCompletedIntroTour(completed) }
    }

    // -------------------------------------------------------------------------
    // Desktop Keyboard, Drag-Drop & Multi-Window Support
    // -------------------------------------------------------------------------

    fun importUrisIntoPane(paneId: PaneId, uris: List<Uri>) {
        if (!guardFeature(preferences.value.featureDragAndDropEnabled, "Drag & Drop Transfers")) return
        if (uris.isEmpty()) return
        _activePaneId.value = paneId
        importUrisIntoActivePane(uris)
    }

    fun transferDraggedNodeToPane(sourcePaneName: String, nodeId: String, destPaneId: PaneId) {
        if (!guardFeature(preferences.value.featureDragAndDropEnabled, "Drag & Drop Transfers")) return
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
        if (!guardFeature(preferences.value.featureDiskMapEnabled, "Disk Map Analyzer")) return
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
        if (!guardFeature(preferences.value.featureAdvancedSearchEnabled, "Advanced Search")) return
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
        if (!guardFeature(preferences.value.featureDuplicateFinderEnabled, "Duplicate Finder")) return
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

        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            _dupRunning.value = true
            val tracker = TransferTracker(
                title = if (deletePermanently) "Deleting duplicates" else "Quarantining duplicates",
                totalFiles = nodesToFix.size,
                totalBytes = nodesToFix.sumOf { it.sizeBytes.coerceAtLeast(0L) },
                canPause = false,
                operationKind = "Cleanup"
            )
            tracker.emit(force = true)
            val quarantineDir = if (deletePermanently) null else File(repository.workspaceDir, "DuplicateQuarantine")
            try {
                DuplicateFinderEngine.removeOrQuarantineDuplicates(
                    context = getApplication(),
                    repository = repository,
                    toRemove = nodesToFix,
                    quarantineDir = quarantineDir,
                    rootEnabled = effectiveRootEnabled()
                ).fold(
                    onSuccess = { (count, reclaimed) ->
                        tracker.onDelta("Completed", reclaimed, count)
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
                        if (err !is CancellationException) {
                            _events.tryEmit(UiEvent.Snackbar(err.message ?: "Failed to remove duplicates", isError = true))
                        }
                    }
                )
            } finally {
                _dupRunning.value = false
                clearTransferState(tracker)
            }
        }
    }

    fun closeDuplicateFinder() {
        duplicateScanJob?.cancel()
        _showDuplicateFinder.value = false
    }

    // ─── Recycle Bin, Queue/Logs, Command Palette, Remote, Bookmarks & Pane Tabs ───

    fun openRecycleBin() {
        if (!guardFeature(preferences.value.featureRecycleBinEnabled, "Recycle Bin")) return
        viewModelScope.launch { _recycleBinItems.value = recycleBinRepository.listItems() }
        _showRecycleBin.value = true
    }

    fun closeRecycleBin() { _showRecycleBin.value = false }

    fun restoreFromRecycleBin(item: RecycleBinItem) {
        viewModelScope.launch {
            recycleBinRepository.restoreItem(item.id).fold(
                onSuccess = { dest ->
                    _recycleBinItems.value = recycleBinRepository.listItems()
                    refreshBoth()
                    _events.tryEmit(UiEvent.Snackbar("Restored ${dest.name}"))
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Restore failed", isError = true))
                }
            )
        }
    }

    fun deleteRecycleBinItemForever(item: RecycleBinItem) {
        viewModelScope.launch {
            recycleBinRepository.deletePermanently(item.id).fold(
                onSuccess = {
                    _recycleBinItems.value = recycleBinRepository.listItems()
                    _events.tryEmit(UiEvent.Snackbar("Permanently deleted ${item.name}"))
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Delete failed", isError = true))
                }
            )
        }
    }

    fun emptyRecycleBin() {
        viewModelScope.launch {
            recycleBinRepository.emptyTrash().fold(
                onSuccess = { count ->
                    _recycleBinItems.value = recycleBinRepository.listItems()
                    _events.tryEmit(UiEvent.Snackbar("Emptied Recycle Bin ($count item(s))"))
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.Snackbar(err.message ?: "Empty trash failed", isError = true))
                }
            )
        }
    }

    fun openOperationCenter() {
        OperationLog.action("Logger", "Opened Queue & Diagnostics Center")
        _showOperationCenter.value = true
    }
    fun closeOperationCenter() { _showOperationCenter.value = false }
    fun toggleQueueJobPause(jobId: String) {
        OperationLog.action("Queue", "Toggle pause job", target = jobId)
        OperationQueueManager.togglePause(jobId)
    }
    fun cancelQueueJob(jobId: String) {
        OperationLog.action("Queue", "Cancel job", target = jobId)
        OperationQueueManager.cancelJob(jobId)
    }
    fun clearFinishedQueueJobs() {
        OperationLog.action("Queue", "Clear finished jobs")
        OperationQueueManager.clearFinished()
    }
    fun clearOperationLogs() { OperationLog.clear() }

    private fun parseLogLevelPref(name: String): LogLevel =
        LogLevel.entries.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) } ?: LogLevel.DEBUG

    private fun syncLoggerConfigFromPrefs(prefs: AppPreferences) {
        OperationLog.updateConfig {
            it.copy(
                enabled = prefs.loggingEnabled,
                persistToFile = prefs.loggingPersistToFile,
                minLevel = parseLogLevelPref(prefs.loggingMinLevel),
                maxFileSizeKb = prefs.loggingMaxFileSizeKb,
                captureStackTraces = prefs.loggingCaptureStackTraces,
                captureCrashes = prefs.loggingCaptureCrashes
            )
        }
    }

    fun setLoggingEnabled(enabled: Boolean) {
        OperationLog.setEnabled(enabled)
        viewModelScope.launch { prefsRepo.setLoggingEnabled(enabled) }
    }

    fun setLoggingPersistToFile(persist: Boolean) {
        OperationLog.setPersistToFile(persist)
        viewModelScope.launch { prefsRepo.setLoggingPersistToFile(persist) }
    }

    fun setLoggingMinLevel(level: LogLevel) {
        OperationLog.setMinLevel(level)
        viewModelScope.launch { prefsRepo.setLoggingMinLevel(level.name) }
    }

    fun setLoggingMaxFileSizeKb(kb: Int) {
        OperationLog.setMaxFileSizeKb(kb)
        viewModelScope.launch { prefsRepo.setLoggingMaxFileSizeKb(kb) }
    }

    fun setLoggingCaptureStackTraces(capture: Boolean) {
        OperationLog.setCaptureStackTraces(capture)
        viewModelScope.launch { prefsRepo.setLoggingCaptureStackTraces(capture) }
    }

    fun setLoggingCaptureCrashes(capture: Boolean) {
        OperationLog.setCaptureCrashes(capture)
        viewModelScope.launch { prefsRepo.setLoggingCaptureCrashes(capture) }
    }

    fun toggleLoggingPaused() {
        val next = !OperationLog.config.value.isPaused
        OperationLog.setPaused(next)
        notifyMessage(if (next) "Live logging paused" else "Live logging resumed")
    }

    fun addLogMarker(label: String = "User Checkpoint") {
        OperationLog.recordMarker(label)
        notifyMessage("Added checkpoint marker to plain-text log")
    }

    fun rotateSessionLog() {
        OperationLog.rotateSessionFile()
        notifyMessage("Started a new plain-text session log file")
    }

    fun exportActivityLogToText(
        filter: LogLevel? = null,
        categoryFilter: String? = null,
        searchQuery: String = "",
        onDone: ((Result<File>) -> Unit)? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = OperationLog.exportCurrentLogToTextFile(
                filter = filter,
                categoryFilter = categoryFilter,
                searchQuery = searchQuery
            )
            withContext(Dispatchers.Main) {
                result.onSuccess { f ->
                    notifyMessage("Saved plain-text log: DPF/Logs/${f.name}")
                }.onFailure { err ->
                    notifyMessage("Export failed: ${err.message}", isError = true)
                }
                onDone?.invoke(result)
            }
        }
    }

    fun exportMergedLogsToText(onDone: ((Result<File>) -> Unit)? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = OperationLog.exportAllSessionFilesMergedToText()
            withContext(Dispatchers.Main) {
                result.onSuccess { f ->
                    notifyMessage("Merged all logs to DPF/Logs/${f.name}")
                }.onFailure { err ->
                    notifyMessage("Merge failed: ${err.message}", isError = true)
                }
                onDone?.invoke(result)
            }
        }
    }

    fun deleteActivityLogFile(file: File, onDone: () -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = OperationLog.deleteLogFile(file)
            withContext(Dispatchers.Main) {
                result.onSuccess { notifyMessage("Deleted ${file.name}") }
                    .onFailure { notifyMessage("Delete failed: ${it.message}", isError = true) }
                onDone()
            }
        }
    }

    fun deleteAllActivityLogs(onDone: () -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = OperationLog.deleteAllLogFiles()
            withContext(Dispatchers.Main) {
                result.onSuccess { count -> notifyMessage("Deleted $count log file(s)") }
                    .onFailure { notifyMessage("Delete failed: ${it.message}", isError = true) }
                onDone()
            }
        }
    }

    fun toggleCommandPalette() {
        if (!guardFeature(preferences.value.featureCommandPaletteEnabled, "Command Palette")) return
        _showCommandPalette.update { !it }
    }
    fun openCommandPalette() {
        if (!guardFeature(preferences.value.featureCommandPaletteEnabled, "Command Palette")) return
        _showCommandPalette.value = true
    }
    fun closeCommandPalette() { _showCommandPalette.value = false }

    fun openRemoteSheet() {
        if (!guardFeature(preferences.value.featureRemoteStorageEnabled, "Remote Storage")) return
        OperationLog.action("Remote", "Opened Remote Storage Manager")
        _showRemoteSheet.value = true
    }
    fun closeRemoteSheet() { _showRemoteSheet.value = false }

    fun saveRemoteProfile(
        profile: RemoteProfile,
        sessionPassword: String,
        sshPrivateKey: String? = null
    ) {
        OperationLog.action("Remote", "Saved remote profile", target = "${profile.label} (${profile.protocol})")
        if (profile.safTreeUri.isNotBlank()) {
            runCatching {
                getApplication<Application>().contentResolver.takePersistableUriPermission(
                    Uri.parse(profile.safTreeUri),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        }
        viewModelScope.launch {
            _remoteProfiles.value = remoteConnectionsRepository.saveProfile(
                profile = profile,
                sessionPassword = sessionPassword,
                sessionSshPrivateKey = sshPrivateKey
            )
        }
    }

    fun updateRemoteSshFingerprint(profileId: String, fingerprint: String) {
        viewModelScope.launch {
            _remoteProfiles.value = remoteConnectionsRepository.updateSshHostFingerprint(profileId, fingerprint)
        }
    }

    fun touchRemoteProfileConnected(profileId: String) {
        viewModelScope.launch {
            _remoteProfiles.value = remoteConnectionsRepository.touchLastConnected(profileId)
        }
    }

    fun signOutRemoteProfile(profileId: String) {
        OperationLog.action("Remote", "Signed out remote profile", target = profileId)
        viewModelScope.launch {
            _remoteProfiles.value = remoteConnectionsRepository.signOutProfile(profileId)
            _events.tryEmit(UiEvent.Snackbar("Signed out and cleared saved credentials"))
        }
    }

    fun deleteRemoteProfile(profileId: String) {
        OperationLog.action("Remote", "Deleted remote profile", target = profileId)
        viewModelScope.launch {
            _remoteProfiles.value = remoteConnectionsRepository.deleteProfile(profileId)
        }
    }

    fun getRemoteSessionPassword(profileId: String): String =
        remoteConnectionsRepository.getSessionPassword(profileId)

    fun getRemoteSshPrivateKey(profileId: String): String =
        remoteConnectionsRepository.getSshPrivateKey(profileId)

    fun hasRemoteSavedLogin(profile: RemoteProfile): Boolean =
        remoteConnectionsRepository.hasSavedLogin(profile)

    fun resolveActiveLocalDownloadDir(): File {
        val pane = getActivePane()
        val path = pane.currentPath
        if (pane.backend == BackendType.LOCAL && path.isNotBlank() && !path.contains("!/")) {
            val dir = File(path)
            if (dir.isDirectory && dir.canWrite()) return dir
        }
        return repository.workspaceDir
    }

    fun checkRemoteDownloadConflictInActivePane(desiredFileName: String): Boolean {
        val cleanName = RemoteStorageClient.sanitizeFileName(desiredFileName)
        val pane = getActivePane()
        if (pane.backend == BackendType.SAF && pane.currentUri != null && !pane.currentPath.contains("!/")) {
            val doc = DocumentFile.fromTreeUri(getApplication(), pane.currentUri)
            return doc?.findFile(cleanName) != null
        }
        val dir = resolveActiveLocalDownloadDir()
        return File(dir, cleanName).exists()
    }

    fun downloadRemoteEntryToActivePane(
        profile: RemoteProfile,
        password: String,
        entry: RemoteEntry,
        overwrite: Boolean,
        onProgress: (RemoteTransferProgress) -> Unit,
        onComplete: (Result<String>) -> Unit
    ) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val pane = getActivePane()
            val cleanName = RemoteStorageClient.sanitizeFileName(entry.name)
            val result = runCatching {
                if (pane.backend == BackendType.SAF && pane.currentUri != null && !pane.currentPath.contains("!/")) {
                    val parentDoc = DocumentFile.fromTreeUri(ctx, pane.currentUri)
                        ?: error("Active SAF folder is not writable")
                    val sshKey = getRemoteSshPrivateKey(profile.id)
                    val staged = File(ctx.cacheDir, "pv_dl_${profile.id}_${cleanName.hashCode()}.pvpart")
                    try {
                        RemoteStorageClient.downloadEntryToFile(
                            profile = profile,
                            password = password,
                            entry = entry,
                            destFile = staged,
                            context = ctx,
                            sshPrivateKey = sshKey,
                            allowResume = true
                        ) { done, total ->
                            onProgress(RemoteTransferProgress("Downloading", cleanName, done, total))
                        }.getOrThrow()

                        val existing = parentDoc.findFile(cleanName)
                        val targetDoc = if (existing != null && existing.isFile && overwrite) {
                            existing
                        } else {
                            val finalName = if (existing != null) {
                                val base = cleanName.substringBeforeLast('.', cleanName)
                                val ext = cleanName.substringAfterLast('.', "")
                                var idx = 1
                                var candidate = if (ext.isNotEmpty()) "$base ($idx).$ext" else "$base ($idx)"
                                while (parentDoc.findFile(candidate) != null && idx < 200) {
                                    idx++
                                    candidate = if (ext.isNotEmpty()) "$base ($idx).$ext" else "$base ($idx)"
                                }
                                candidate
                            } else cleanName
                            val mime = entry.mimeType.ifBlank {
                                FileClassifier.mimeTypeForExtension(cleanName.substringAfterLast('.', ""))
                            }
                            parentDoc.createFile(mime, finalName) ?: error("Could not create $finalName in target folder")
                        }
                        withContext(Dispatchers.IO) {
                            ctx.contentResolver.openOutputStream(targetDoc.uri, "wt")?.use { out ->
                                staged.inputStream().use { inp -> inp.copyTo(out) }
                            } ?: error("Cannot write to target folder")
                        }
                        targetDoc.name ?: cleanName
                    } finally {
                        runCatching { staged.delete() }
                    }
                } else {
                    val targetDir = resolveActiveLocalDownloadDir()
                    val destFile = if (overwrite) {
                        File(targetDir, cleanName)
                    } else {
                        RemoteStorageClient.resolveUniqueLocalFile(targetDir, cleanName)
                    }
                    val baseCanon = targetDir.canonicalPath
                    val destCanon = destFile.canonicalPath
                    require(destCanon.startsWith(baseCanon + File.separator)) {
                        "Blocked unsafe download filename"
                    }
                    RemoteStorageClient.downloadEntryToFile(
                        profile = profile,
                        password = password,
                        entry = entry,
                        destFile = destFile,
                        context = ctx,
                        sshPrivateKey = getRemoteSshPrivateKey(profile.id),
                        allowResume = true
                    ) { done, total ->
                        onProgress(RemoteTransferProgress("Downloading", destFile.name, done, total))
                    }.getOrThrow()
                    destFile.name
                }
            }
            if (result.isSuccess) {
                refreshBoth()
            }
            onComplete(result)
        }
    }

    fun downloadRemoteEntryAndOpen(
        profile: RemoteProfile,
        password: String,
        entry: RemoteEntry,
        onProgress: (RemoteTransferProgress) -> Unit,
        onDone: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val cleanName = RemoteStorageClient.sanitizeFileName(entry.name)
            val cacheDir = File(repository.workspaceDir, "CloudDownloads").apply { mkdirs() }
            val destFile = RemoteStorageClient.resolveUniqueLocalFile(cacheDir, cleanName)
            val res = RemoteStorageClient.downloadEntryToFile(
                profile = profile,
                password = password,
                entry = entry,
                destFile = destFile,
                context = ctx,
                sshPrivateKey = getRemoteSshPrivateKey(profile.id),
                allowResume = true
            ) { done, total ->
                onProgress(RemoteTransferProgress("Opening", cleanName, done, total))
            }
            res.fold(
                onSuccess = { file ->
                    val ext = file.extension
                    val node = FileNode(
                        id = "local_${file.absolutePath}",
                        name = file.name,
                        path = file.absolutePath,
                        isDirectory = false,
                        sizeBytes = file.length(),
                        lastModifiedMillis = file.lastModified(),
                        mimeType = entry.mimeType.ifBlank { FileClassifier.mimeTypeForExtension(ext) },
                        extension = ext,
                        category = FileClassifier.classifyExtension(ext),
                        isReadable = true,
                        isWritable = true,
                        backend = BackendType.LOCAL
                    )
                    refreshBoth()
                    _showRemoteSheet.value = false
                    openNodeViewer(getActivePane(), node)
                    onDone(Result.success(Unit))
                },
                onFailure = { err ->
                    onDone(Result.failure(err))
                }
            )
        }
    }

    fun uploadNodesToRemote(
        profile: RemoteProfile,
        password: String,
        remoteDir: String,
        nodes: List<FileNode>,
        onProgress: (RemoteTransferProgress) -> Unit,
        onDone: (Int, String?) -> Unit
    ) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val rootEnabled = effectiveRootEnabled()
            val files = nodes.filter { !it.isDirectory }
            var uploaded = 0
            var firstError: String? = null
            val sshKey = getRemoteSshPrivateKey(profile.id)
            for (node in files) {
                val res = if (node.backend == BackendType.SAF && node.uri != null && !node.isVirtualArchiveEntry) {
                    RemoteStorageClient.uploadFromUri(
                        context = ctx,
                        profile = profile,
                        password = password,
                        remoteDir = remoteDir,
                        sourceUri = node.uri,
                        displayName = node.name,
                        sizeBytes = node.sizeBytes,
                        mimeType = node.mimeType,
                        sshPrivateKey = sshKey
                    ) { done, total ->
                        onProgress(RemoteTransferProgress("Uploading", node.name, done, total))
                    }
                } else {
                    repository.materializeLocalCacheFile(node, rootEnabled).fold(
                        onSuccess = { localFile ->
                            RemoteStorageClient.uploadFile(
                                profile = profile,
                                password = password,
                                remoteDir = remoteDir,
                                sourceFile = localFile,
                                context = ctx,
                                sshPrivateKey = sshKey
                            ) { done, total ->
                                onProgress(RemoteTransferProgress("Uploading", node.name, done, total))
                            }
                        },
                        onFailure = { Result.failure(it) }
                    )
                }
                if (res.isSuccess) {
                    uploaded++
                } else if (firstError == null) {
                    firstError = res.exceptionOrNull()?.message ?: "Upload failed for ${node.name}"
                }
            }
            onDone(uploaded, firstError)
        }
    }

    fun uploadUrisToRemote(
        profile: RemoteProfile,
        password: String,
        remoteDir: String,
        uris: List<Uri>,
        onProgress: (RemoteTransferProgress) -> Unit,
        onDone: (Int, String?) -> Unit
    ) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val sshKey = getRemoteSshPrivateKey(profile.id)
            var uploaded = 0
            var firstError: String? = null
            for (uri in uris) {
                val displayName = repository.queryDisplayName(uri) ?: "upload_${System.currentTimeMillis()}"
                val sizeBytes = repository.queryFileSize(uri)
                val mime = ctx.contentResolver.getType(uri)?.takeIf { it.isNotBlank() }
                    ?: FileClassifier.mimeTypeForExtension(displayName.substringAfterLast('.', ""))
                val res = RemoteStorageClient.uploadFromUri(
                    context = ctx,
                    profile = profile,
                    password = password,
                    remoteDir = remoteDir,
                    sourceUri = uri,
                    displayName = displayName,
                    sizeBytes = sizeBytes,
                    mimeType = mime,
                    sshPrivateKey = sshKey
                ) { done, total ->
                    onProgress(RemoteTransferProgress("Uploading", displayName, done, total))
                }
                if (res.isSuccess) {
                    uploaded++
                } else if (firstError == null) {
                    firstError = res.exceptionOrNull()?.message ?: "Upload failed for $displayName"
                }
            }
            onDone(uploaded, firstError)
        }
    }

    fun notifyMessage(message: String, isError: Boolean = false) {
        if (isError) {
            OperationLog.warn("UI", "User alert: $message")
        } else {
            OperationLog.debug("UI", "Notice: $message")
        }
        _events.tryEmit(UiEvent.Snackbar(message, isError = isError))
    }

    fun isPaneBookmarked(paneId: PaneId): Boolean {
        val pane = getPane(paneId)
        return _bookmarks.value.any { it.path == pane.currentPath && it.backend == pane.backend }
    }

    fun togglePaneBookmark(paneId: PaneId) {
        if (!guardFeature(preferences.value.featureBookmarksEnabled, "Folder Bookmarks")) return
        val pane = getPane(paneId)
        if (pane.currentPath.isBlank()) return
        viewModelScope.launch {
            val (updated, pinned) = bookmarksRepository.toggleBookmark(
                label = pane.currentLabel,
                path = pane.currentPath,
                backend = pane.backend,
                uriString = pane.currentUri?.toString(),
                safTreeUriString = pane.safTreeUri?.toString()
            )
            _bookmarks.value = updated
            _events.tryEmit(UiEvent.Snackbar(if (pinned) "Pinned ${pane.currentLabel}" else "Removed bookmark"))
        }
    }

    fun openBookmarkInPane(paneId: PaneId, bookmark: FolderBookmark) {
        val loc = StorageLocation(
            id = "bm_${bookmark.id}",
            label = bookmark.label,
            subtitle = bookmark.path,
            path = bookmark.path,
            uri = bookmark.uriString?.let(Uri::parse),
            backend = bookmark.backend
        )
        navigateToLocation(paneId, loc)
    }

    fun addPaneTab(paneId: PaneId) {
        if (!guardFeature(preferences.value.featureFolderTabsEnabled, "Folder Tabs")) return
        val flow = if (paneId == PaneId.LEFT) _leftPane else _rightPane
        flow.update { state ->
            val snapshot = PaneTab(
                id = "${paneId.name}_${System.currentTimeMillis()}",
                label = state.currentLabel.ifBlank { "Folder" },
                path = state.currentPath,
                uri = state.currentUri,
                backend = state.backend,
                safTreeUri = state.safTreeUri,
                viewMode = state.viewMode,
                focusedDirKey = state.focusedDirKey
            )
            val baseTabs = state.tabs.ifEmpty { listOf(snapshot) }
            val nextTabs = baseTabs + snapshot.copy(id = "${paneId.name}_${System.currentTimeMillis()}_n")
            state.copy(tabs = nextTabs, activeTabIndex = nextTabs.lastIndex)
        }
    }

    fun switchPaneTab(paneId: PaneId, index: Int) {
        val pane = getPane(paneId)
        if (index !in pane.tabs.indices || index == pane.activeTabIndex) return
        val flow = if (paneId == PaneId.LEFT) _leftPane else _rightPane
        val curTab = PaneTab(
            id = pane.tabs.getOrNull(pane.activeTabIndex)?.id ?: "tab_cur",
            label = pane.currentLabel.ifBlank { "Folder" },
            path = pane.currentPath,
            uri = pane.currentUri,
            backend = pane.backend,
            safTreeUri = pane.safTreeUri,
            viewMode = pane.viewMode,
            focusedDirKey = pane.focusedDirKey
        )
        val target = pane.tabs[index]
        flow.update { state ->
            val updated = state.tabs.toMutableList()
            if (state.activeTabIndex in updated.indices) updated[state.activeTabIndex] = curTab
            state.copy(
                tabs = updated,
                activeTabIndex = index,
                viewMode = target.viewMode
            )
        }
        val loc = StorageLocation(
            id = "tab_${target.id}",
            label = target.label,
            subtitle = target.path,
            path = target.path,
            uri = target.uri,
            backend = target.backend
        )
        navigateToLocation(paneId, loc)
    }

    fun closePaneTab(paneId: PaneId, index: Int) {
        val pane = getPane(paneId)
        if (pane.tabs.size <= 1 || index !in pane.tabs.indices) return
        val nextTabs = pane.tabs.toMutableList().apply { removeAt(index) }
        val nextIndex = index.coerceAtMost(nextTabs.lastIndex)
        val flow = if (paneId == PaneId.LEFT) _leftPane else _rightPane
        val closingActive = index == pane.activeTabIndex
        flow.update { it.copy(tabs = nextTabs, activeTabIndex = nextIndex) }
        if (closingActive) {
            val target = nextTabs[nextIndex]
            navigateToLocation(
                paneId,
                StorageLocation(
                    id = "tab_${target.id}",
                    label = target.label,
                    subtitle = target.path,
                    path = target.path,
                    uri = target.uri,
                    backend = target.backend
                )
            )
        }
    }
}

internal fun buildBaselineInlineTelemetry(
    key: String,
    node: FileNode,
    isDriveRoot: Boolean,
    totalBytes: Long,
    freeBytes: Long,
    hashesAllowed: Boolean
): InlineTelemetry {
    val perm = buildString {
        append(
            node.permissions.ifBlank {
                val r = if (node.isReadable) "r" else "-"
                val w = if (node.isWritable) "w" else "-"
                "$r$w-"
            }
        )
        if (node.isSymlink) append(" →link")
    }
    if (isDriveRoot) {
        val sizeSummary = if (totalBytes > 0L) {
            val used = (totalBytes - freeBytes).coerceAtLeast(0L)
            "${FileClassifier.formatBytes(used)} used • ${FileClassifier.formatBytes(freeBytes)} free / ${FileClassifier.formatBytes(totalBytes)}"
        } else {
            "Storage Volume"
        }
        return InlineTelemetry(
            key = key,
            isLoading = node.backend == BackendType.LOCAL && node.lastModifiedMillis <= 0L,
            sizeText = sizeSummary,
            modifiedText = if (node.lastModifiedMillis > 0L) FileClassifier.formatDateFull(node.lastModifiedMillis) else "Live Volume",
            permissionsText = "${node.backend.name} • ${if (node.isWritable) "RW" else "RO"}",
            fileTypeText = "Storage (${node.backend.name})",
            sha256 = "— (Volume)",
            md5 = "— (Volume)"
        )
    }
    if (node.isDirectory) {
        return InlineTelemetry(
            key = key,
            isLoading = true,
            sizeText = if (node.childCount != null) "Scanning… (${node.childCount} items)" else "Scanning…",
            modifiedText = FileClassifier.formatDateFull(node.lastModifiedMillis),
            permissionsText = perm,
            fileTypeText = if (node.isVirtualArchiveEntry) "Archive Folder" else "Folder",
            sha256 = "— (Directory)",
            md5 = "— (Directory)"
        )
    }
    val typeSummary = buildString {
        append(node.mimeType.ifBlank { "application/octet-stream" })
        if (node.extension.isNotBlank()) {
            append(" (.${node.extension.lowercase(Locale.ROOT)})")
        }
    }
    return InlineTelemetry(
        key = key,
        isLoading = hashesAllowed,
        sizeText = "${FileClassifier.formatBytes(node.sizeBytes)} (${node.sizeBytes} B)",
        modifiedText = FileClassifier.formatDateFull(node.lastModifiedMillis),
        permissionsText = perm,
        fileTypeText = typeSummary,
        sha256 = if (hashesAllowed) "Computing…" else "Off (Settings)",
        md5 = if (hashesAllowed) "Computing…" else "Off (Settings)"
    )
}
