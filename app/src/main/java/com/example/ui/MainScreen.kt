package com.example.ui

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.example.ui.components.PaneVaultBrowserMode
import com.example.ui.components.PaneVaultFileBrowserDialog
import com.example.ui.components.resolvePaneVaultNodeToUri
import com.example.ui.components.writeBytesToPaneVaultTarget
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.ManageSearch
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.MainActivity
import com.example.R
import com.example.data.FileCategory
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.LayoutMode
import com.example.data.OpenAsMode
import com.example.data.PaneId
import com.example.data.PaneVaultMode
import com.example.data.PlayStoreHelper
import com.example.data.RootAvailability
import com.example.data.ThemeMode
import com.example.data.ViewerTarget
import com.example.data.media.AudioPlaybackController
import com.example.data.media.MediaPlaylistKind
import com.example.data.theme.CustomThemeSpec
import com.example.ui.components.AddonInputDialog
import com.example.ui.components.AddonManagerOverlay
import com.example.ui.components.AddonResultDialog
import com.example.ui.components.AdvancedSearchSheet
import com.example.ui.components.AppManagerSheet
import com.example.ui.components.ArchiveIntegrityReportDialog
import com.example.ui.components.ArchiveRepairReportDialog
import com.example.ui.components.ArchiveStudioSheet
import com.example.ui.components.BackgroundProgressPill
import com.example.ui.components.CommandAction
import com.example.ui.components.CommandPaletteOverlay
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.CreateArchiveStudioDialog
import com.example.ui.components.CreateItemDialog
import com.example.ui.components.CreateItemKind
import com.example.ui.components.DesktopShortcutsDialog
import com.example.ui.components.DexSmaliStudioSheet
import com.example.ui.components.DiskMapSheet
import com.example.ui.components.DuplicateFinderSheet
import com.example.ui.components.FilePropertiesSheet
import com.example.ui.components.FloatingBasketNotification
import com.example.ui.components.GitClientSheet
import com.example.ui.components.ItemContextMenuSheet
import com.example.ui.components.LocalFoldPosture
import com.example.ui.components.ApkSignerSheet
import com.example.ui.components.BatchMetadataEditorSheet
import com.example.ui.components.LogcatViewerSheet
import com.example.ui.components.MetadataEditorSheet
import com.example.ui.components.OperationCenterSheet
import com.example.ui.components.SelectionBasketSheet
import com.example.ui.components.SqliteDatabaseBrowserSheet
import com.example.ui.components.TextDiffViewerSheet
import com.example.ui.components.BinaryDiffViewerSheet
import com.example.ui.components.PackageInspectorSheet
import com.example.ui.components.PaneView
import com.example.ui.components.RecycleBinSheet
import com.example.ui.components.RemoteConnectionsSheet
import com.example.ui.components.SortAndViewSheet
import com.example.ui.components.StorageLocationsSheet
import com.example.ui.components.TextInputDialog
import com.example.ui.components.ThemeStudioOverlay
import com.example.ui.components.TransferActionBar
import com.example.ui.components.TransferProgressDialog
import com.example.data.OperatingModeManager
import com.example.data.SelectionBasketManager
import com.example.data.WorkspaceProductivityEngine
import com.example.data.PaneComparisonResult
import com.example.ui.components.AppHubCallbacks
import com.example.ui.components.BatchRenameSheet
import com.example.ui.components.IdeModeChooserSheet
import com.example.ui.components.IntroductoryTourDialog
import com.example.ui.components.OperatingModeSelectorSheet
import com.example.ui.components.PaneComparisonSheet
import com.example.ui.components.PaneVaultAppsSheet
import com.example.ui.components.Windows11SettingsOverlay
import com.example.ui.components.WorkstationStudioHub
import com.example.ui.components.WorkstationStudioTab
import com.example.ui.components.desktopSplitResizeCursor
import com.example.ui.components.rememberFoldPosture
import com.example.ui.components.resolveEffectiveLayoutMode
import com.example.ui.media.AddToPlaylistSheet
import com.example.ui.media.EnhancedAudioPlayerViewer
import com.example.ui.media.EnhancedVideoPlayerViewer
import com.example.ui.media.HexEditorViewer
import com.example.ui.media.ImageGalleryViewer
import com.example.ui.media.MusicLibraryOverlay
import com.example.ui.media.PdfDocumentViewer
import com.example.ui.media.SmaliEditorSheet
import com.example.ui.media.TextCodeEditorViewer
import com.example.ui.ebook.DocumentsLibraryOverlay
import com.example.ui.ebook.EbookReaderScreen
import com.example.ui.components.NativeShareChooserDialog
import com.example.ui.components.ProcessTextLookupDialog
import com.example.ui.media.VideoLibraryOverlay
import com.example.ui.theme.LocalPaneVaultColors
import com.example.ui.theme.LocalPaneVaultStyle
import com.example.ui.theme.resolveWallpaperModel
import com.example.viewmodel.FileManagerViewModel
import com.example.viewmodel.UiEvent
import kotlinx.coroutines.delay

private enum class ActiveDialog {
    NONE, NEW_FOLDER, NEW_FILE, CREATE_UNIFIED, RENAME, DELETE, ZIP_NAME
}

@Composable
fun MainScreen(viewModel: FileManagerViewModel) {
    val context = LocalContext.current
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val preferencesLoaded by viewModel.preferencesLoaded.collectAsStateWithLifecycle()
    val leftPane by viewModel.leftPane.collectAsStateWithLifecycle()
    val rightPane by viewModel.rightPane.collectAsStateWithLifecycle()
    val activePaneId by viewModel.activePaneId.collectAsStateWithLifecycle()
    val rootStatus by viewModel.rootStatus.collectAsStateWithLifecycle()
    val rootAccessGranted = preferences.rootModeEnabled && rootStatus.availability == com.example.data.RootAvailability.GRANTED
    val locations by viewModel.storageLocations.collectAsStateWithLifecycle()
    val viewerTarget by viewModel.viewerTarget.collectAsStateWithLifecycle()
    val transferProgress by viewModel.transferProgress.collectAsStateWithLifecycle()
    val progressDialogHidden by viewModel.progressDialogHidden.collectAsStateWithLifecycle()
    val allFilesAccessGranted by viewModel.allFilesAccessGranted.collectAsStateWithLifecycle()
    val activeTrackTags by viewModel.activeTrackTags.collectAsStateWithLifecycle()
    val editingMetadata by viewModel.editingMetadata.collectAsStateWithLifecycle()
    val showMusicLibrary by viewModel.showMusicLibrary.collectAsStateWithLifecycle()
    val musicTracks by viewModel.musicTracks.collectAsStateWithLifecycle()
    val musicLoading by viewModel.musicLoading.collectAsStateWithLifecycle()
    val musicSortBy by viewModel.musicSortBy.collectAsStateWithLifecycle()
    val musicAscending by viewModel.musicAscending.collectAsStateWithLifecycle()
    val musicOfflineOnly by viewModel.musicOfflineOnly.collectAsStateWithLifecycle()
    val audioPlaylists by viewModel.audioPlaylists.collectAsStateWithLifecycle()
    val videoPlaylists by viewModel.videoPlaylists.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val nowPlaying by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val hostActivity = remember(context) { context as? MainActivity }
    val inPipMode by (hostActivity?.inPipMode ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) })
        .collectAsStateWithLifecycle()
    val addons by viewModel.addons.collectAsStateWithLifecycle()
    val showAddonManager by viewModel.showAddonManager.collectAsStateWithLifecycle()
    val pendingAddonInput by viewModel.pendingAddonInput.collectAsStateWithLifecycle()
    val addonResult by viewModel.addonResult.collectAsStateWithLifecycle()
    val installedThemes by viewModel.installedThemes.collectAsStateWithLifecycle()
    val activeCustomTheme by viewModel.activeCustomTheme.collectAsStateWithLifecycle()
    val showThemeStudio by viewModel.showThemeStudio.collectAsStateWithLifecycle()
    val installedFonts by viewModel.installedFonts.collectAsStateWithLifecycle()
    val archiveIntegrityReport by viewModel.archiveIntegrityReport.collectAsStateWithLifecycle()
    val archiveRepairReport by viewModel.archiveRepairReport.collectAsStateWithLifecycle()
    val archiveBusy by viewModel.archiveBusy.collectAsStateWithLifecycle()
    val videoItems by viewModel.videoItems.collectAsStateWithLifecycle()
    val showVideoLibrary by viewModel.showVideoLibrary.collectAsStateWithLifecycle()
    val videoLoading by viewModel.videoLoading.collectAsStateWithLifecycle()
    val showDocumentsLibrary by viewModel.showDocumentsLibrary.collectAsStateWithLifecycle()
    val ebookBooks by viewModel.ebookLibraryEngine.books.collectAsStateWithLifecycle()
    val incomingShareRequest by viewModel.incomingShareRequest.collectAsStateWithLifecycle()
    val incomingProcessText by viewModel.incomingProcessText.collectAsStateWithLifecycle()
    val systemFilePickerMode by viewModel.systemFilePickerMode.collectAsStateWithLifecycle()
    val showAppManager by viewModel.showAppManager.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val appsLoading by viewModel.appsLoading.collectAsStateWithLifecycle()
    val inspectingPackage by viewModel.inspectingPackage.collectAsStateWithLifecycle()
    val contextMenuTarget by viewModel.contextMenuTarget.collectAsStateWithLifecycle()
    val showDiskMap by viewModel.showDiskMap.collectAsStateWithLifecycle()
    val diskMapLoading by viewModel.diskMapLoading.collectAsStateWithLifecycle()
    val diskMapAnalysis by viewModel.diskMapAnalysis.collectAsStateWithLifecycle()
    val diskMapStatus by viewModel.diskMapStatus.collectAsStateWithLifecycle()
    val showAdvancedSearch by viewModel.showAdvancedSearch.collectAsStateWithLifecycle()
    val advSearchRunning by viewModel.advSearchRunning.collectAsStateWithLifecycle()
    val advSearchProgress by viewModel.advSearchProgress.collectAsStateWithLifecycle()
    val advSearchResults by viewModel.advSearchResults.collectAsStateWithLifecycle()
    val showDuplicateFinder by viewModel.showDuplicateFinder.collectAsStateWithLifecycle()
    val dupRunning by viewModel.dupRunning.collectAsStateWithLifecycle()
    val dupProgress by viewModel.dupProgress.collectAsStateWithLifecycle()
    val dupReport by viewModel.dupReport.collectAsStateWithLifecycle()
    val dupSelectedPaths by viewModel.dupSelectedPaths.collectAsStateWithLifecycle()
    val clipboard by viewModel.clipboard.collectAsStateWithLifecycle()
    val editorTabs by viewModel.editorTabs.collectAsStateWithLifecycle()
    val activeEditorTabId by viewModel.activeEditorTabId.collectAsStateWithLifecycle()
    val editingMetadataLyricsMode by viewModel.editingMetadataLyricsMode.collectAsStateWithLifecycle()
    val operationJobs by viewModel.operationJobs.collectAsStateWithLifecycle()
    val operationLogs by viewModel.operationLogs.collectAsStateWithLifecycle()
    val recycleBinItems by viewModel.recycleBinItems.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val remoteProfiles by viewModel.remoteProfiles.collectAsStateWithLifecycle()
    val showRecycleBin by viewModel.showRecycleBin.collectAsStateWithLifecycle()
    val showOperationCenter by viewModel.showOperationCenter.collectAsStateWithLifecycle()
    val showRemoteSheet by viewModel.showRemoteSheet.collectAsStateWithLifecycle()
    val showCommandPalette by viewModel.showCommandPalette.collectAsStateWithLifecycle()
    var showBasketSheet by remember { mutableStateOf(false) }
    var showAppsHub by remember { mutableStateOf(false) }
    var showIdeChooser by remember { mutableStateOf(false) }
    var showModeSelector by remember { mutableStateOf(false) }
    var showBatchRenameSheet by remember { mutableStateOf(false) }
    var paneCompareResult by remember { mutableStateOf<PaneComparisonResult?>(null) }
    var comparePairFiles by remember { mutableStateOf<Pair<java.io.File, java.io.File>?>(null) }
    var showWorkstationStudio by remember { mutableStateOf(false) }
    var workstationInitialFile by remember { mutableStateOf<java.io.File?>(null) }
    var workstationInitialTab by remember { mutableStateOf<WorkstationStudioTab?>(null) }
    var gitClientDir by remember { mutableStateOf<java.io.File?>(null) }
    var sqliteTargetFile by remember { mutableStateOf<java.io.File?>(null) }
    var logcatTargetState by remember { mutableStateOf<Pair<Boolean, java.io.File?>?>(null) }
    var dexTargetFile by remember { mutableStateOf<java.io.File?>(null) }
    var apkSignerTargetFile by remember { mutableStateOf<java.io.File?>(null) }
    var smaliTargetFile by remember { mutableStateOf<java.io.File?>(null) }
    var batchMetadataTargets by remember { mutableStateOf<List<FileNode>?>(null) }
    val operatingMode by OperatingModeManager.currentMode.collectAsStateWithLifecycle()
    val basketItems by SelectionBasketManager.basketItems.collectAsStateWithLifecycle()
    val inlineTelemetry by viewModel.inlineTelemetry.collectAsStateWithLifecycle()
    val expandedStorageLocationIds by viewModel.expandedStorageLocationIds.collectAsStateWithLifecycle()
    val copyTelemetryText: (String, String) -> Unit = { label, value ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
        cm?.setPrimaryClip(android.content.ClipData.newPlainText(label, value))
        viewModel.notifyMessage("Copied $label")
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshAllFilesAccessStatus()
    }

    val isSystemDark = isSystemInDarkTheme()
    val isDarkActive = when (preferences.themeMode) {
        ThemeMode.DARK, ThemeMode.AMOLED, ThemeMode.DARK_WOOD -> true
        ThemeMode.LIGHT, ThemeMode.WOOD_PARCHMENT -> false
        ThemeMode.SYSTEM -> isSystemDark
    }
    val ext = LocalPaneVaultColors.current
    val snackbarHostState = remember { SnackbarHostState() }

    var activeDialog by remember { mutableStateOf(ActiveDialog.NONE) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showShortcutsDialog by remember { mutableStateOf(false) }
    var showIntroTour by remember { mutableStateOf(false) }
    var introTourIsFirstLaunch by remember { mutableStateOf(false) }
    var introTourAutoChecked by remember { mutableStateOf(false) }
    var storageSheetPane by remember { mutableStateOf<PaneId?>(null) }

    LaunchedEffect(preferencesLoaded, preferences.hasCompletedIntroTour) {
        if (preferencesLoaded && !introTourAutoChecked) {
            introTourAutoChecked = true
            if (!preferences.hasCompletedIntroTour) {
                introTourIsFirstLaunch = true
                showIntroTour = true
            }
        }
    }
    var sortSheetPane by remember { mutableStateOf<PaneId?>(null) }
    var showAddPlaylistNode by remember { mutableStateOf<FileNode?>(null) }

    val primaryAbi = remember { Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "x86_64" } }
    var ramLabel by remember { mutableStateOf("") }
    var storageLabel by remember { mutableStateOf("") }

    val legacyStoragePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshAllFilesAccessStatus()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Gracefully ignored if declined */ }

    var notifPromptedOnce by remember { mutableStateOf(false) }
    LaunchedEffect(showMusicLibrary, viewerTarget) {
        if (!notifPromptedOnce &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            (showMusicLibrary || viewerTarget is ViewerTarget.AudioPlayer)
        ) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPromptedOnce = true
                notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    fun requestFullStorageAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                context.startActivity(intent)
            }.onFailure {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                }
            }
        } else {
            legacyStoragePermissionLauncher.launch(
                arrayOf(
                    android.Manifest.permission.READ_EXTERNAL_STORAGE,
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            )
        }
    }

    // Built-in self-sufficient PaneVault file/folder browser states (zero stock file manager)
    val mainScope = rememberCoroutineScope()
    var showFolderMountBrowser by remember { mutableStateOf(false) }
    var mountBrowserInitialPath by remember { mutableStateOf<String?>(null) }
    var showMediaImportBrowser by remember { mutableStateOf(false) }
    var showDocsImportBrowser by remember { mutableStateOf(false) }
    var showAddonImportBrowser by remember { mutableStateOf(false) }
    var showThemeImportBrowser by remember { mutableStateOf(false) }
    var pendingExportTheme by remember { mutableStateOf<CustomThemeSpec?>(null) }
    var showThemeExportBrowser by remember { mutableStateOf(false) }
    var showFontImportBrowser by remember { mutableStateOf(false) }
    var pendingWallpaperCallback by remember { mutableStateOf<Pair<String, (String) -> Unit>?>(null) }
    var showWallpaperBrowser by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.Snackbar -> snackbarHostState.showSnackbar(event.message)
                is UiEvent.LaunchIntent -> {
                    runCatching {
                        context.startActivity(Intent.createChooser(event.intent, event.chooserTitle))
                    }.onFailure {
                        snackbarHostState.showSnackbar("No compatible app found")
                    }
                }
            }
        }
    }

    val activePane = if (activePaneId == PaneId.LEFT) leftPane else rightPane
    val appHubCallbacks = remember(activePaneId, activePane.currentPath, leftPane.files, rightPane.files) {
        AppHubCallbacks(
            onOpenLocation = { id -> viewModel.openLocationById(id) },
            onOpenMusic = { viewModel.openMusicLibrary() },
            onOpenVideo = { viewModel.openVideoLibrary() },
            onOpenMediaFolder = { viewModel.openLocationById("app_media") },
            onOpenDocumentsFolder = { viewModel.openLocationById("app_docs") },
            onOpenTextEditor = { showIdeChooser = true },
            onOpenThemeStudio = { viewModel.openThemeStudio() },
            onOpenRecycleBin = { viewModel.openRecycleBin() },
            onOpenBasket = { showBasketSheet = true },
            onOpenAppManager = { viewModel.openAppManager() },
            onOpenArchiveStudio = { activeDialog = ActiveDialog.CREATE_UNIFIED },
            onOpenPaneCompare = {
                val engine = WorkspaceProductivityEngine(context)
                paneCompareResult = engine.comparePanes(leftPane.files, rightPane.files)
            },
            onOpenBatchRename = {
                val sel = viewModel.selectedNodes(activePaneId)
                if (sel.isEmpty()) {
                    viewModel.notifyMessage("Select one or more files first to batch rename")
                } else {
                    showBatchRenameSheet = true
                }
            },
            onOpenRemote = { viewModel.openRemoteSheet() },
            onOpenDiskMap = { viewModel.openDiskMap(activePaneId) },
            onOpenAdvancedSearch = { viewModel.openAdvancedSearch() },
            onOpenDuplicateFinder = { viewModel.openDuplicateFinder() },
            onOpenOperationCenter = { viewModel.openOperationCenter() },
            onOpenAddons = { viewModel.openAddonManager() },
            onOpenWorkstationHub = { tab ->
                workstationInitialFile = viewModel.selectedNodes(activePaneId).firstOrNull()?.let { java.io.File(it.path) }
                workstationInitialTab = tab
                showWorkstationStudio = true
            },
            onOpenGit = {
                val dir = activePane.currentPath.takeIf { it.isNotBlank() }?.let { java.io.File(it) } ?: viewModel.repository.workspaceDir
                gitClientDir = if (dir.isDirectory) dir else viewModel.repository.workspaceDir
            },
            onOpenDexSmali = {
                val sel = viewModel.selectedNodes(activePaneId).firstOrNull()?.let { java.io.File(it.path) }
                if (sel != null && (sel.extension.equals("apk", true) || sel.extension.equals("dex", true))) {
                    dexTargetFile = sel
                } else {
                    workstationInitialFile = sel
                    workstationInitialTab = WorkstationStudioTab.DEX_SMALI
                    showWorkstationStudio = true
                }
            },
            onOpenApkSigner = {
                val sel = viewModel.selectedNodes(activePaneId).firstOrNull()?.let { java.io.File(it.path) }
                if (sel != null && sel.extension.equals("apk", true)) {
                    apkSignerTargetFile = sel
                } else {
                    workstationInitialFile = sel
                    workstationInitialTab = WorkstationStudioTab.APK_SIGNER
                    showWorkstationStudio = true
                }
            },
            onOpenSmaliEditor = {
                val sel = viewModel.selectedNodes(activePaneId).firstOrNull()?.let { java.io.File(it.path) }
                if (sel != null && sel.extension.equals("smali", true)) {
                    smaliTargetFile = sel
                } else {
                    workstationInitialFile = sel
                    workstationInitialTab = WorkstationStudioTab.SMALI_EDITOR
                    showWorkstationStudio = true
                }
            },
            onOpenSqlite = {
                val sel = viewModel.selectedNodes(activePaneId).firstOrNull()?.let { java.io.File(it.path) }
                if (sel != null && (sel.extension.equals("db", true) || sel.extension.equals("sqlite", true) || sel.extension.equals("sqlite3", true))) {
                    sqliteTargetFile = sel
                } else {
                    workstationInitialFile = sel
                    workstationInitialTab = WorkstationStudioTab.DATABASE
                    showWorkstationStudio = true
                }
            },
            onOpenLogcat = {
                val sel = viewModel.selectedNodes(activePaneId).firstOrNull()?.let { java.io.File(it.path) }
                logcatTargetState = true to sel?.takeIf { it.isFile && (it.extension.equals("log", true) || it.extension.equals("txt", true)) }
            },
            onOpenHexEditor = {
                val sel = viewModel.selectedNodes(activePaneId).firstOrNull { !it.isDirectory }
                if (sel != null) {
                    viewModel.openHexEditor(sel)
                } else {
                    showIdeChooser = true
                }
            },
            onOpenValhallaHall = {
                if (!operatingMode.allowsValhallaHall()) {
                    android.widget.Toast.makeText(
                        context,
                        "Valhalla Hall is available only in Workstation Mode",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                } else {
                    val sel = viewModel.selectedNodes(activePaneId).firstOrNull()
                    val intent = Intent(context, com.example.valhalla.ValhallaHallActivity::class.java)
                    if (sel != null && !sel.isDirectory) {
                        val lower = sel.name.lowercase()
                        if (lower.endsWith(".tar") || lower.endsWith(".tar.md5") || lower.endsWith(".pit") || lower.endsWith(".md5")) {
                            if (sel.backend == com.example.data.BackendType.SAF && sel.uri != null) {
                                intent.putExtra(com.example.valhalla.ValhallaHallActivity.EXTRA_INITIAL_FILE_URI, sel.uri.toString())
                            } else {
                                intent.putExtra(com.example.valhalla.ValhallaHallActivity.EXTRA_INITIAL_FILE_PATH, sel.path)
                            }
                        }
                    }
                    context.startActivity(intent)
                }
            },
            onOpenSpFlashTool = {
                if (!operatingMode.allowsSpFlashTool()) {
                    android.widget.Toast.makeText(
                        context,
                        "SP Flash Tool is available only in Workstation Mode",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                } else {
                    val sel = viewModel.selectedNodes(activePaneId).firstOrNull()
                    val intent = Intent(context, com.example.spflash.SpFlashActivity::class.java)
                    if (sel != null && !sel.isDirectory) {
                        val lower = sel.name.lowercase()
                        if (lower.contains("scatter") || lower.endsWith(".txt") || lower.endsWith(".xml") ||
                            lower.endsWith(".bin") || lower.endsWith(".auth") || lower.endsWith(".cert")
                        ) {
                            if (sel.backend == com.example.data.BackendType.SAF && sel.uri != null) {
                                intent.putExtra(com.example.spflash.SpFlashActivity.EXTRA_INITIAL_FILE_URI, sel.uri.toString())
                            } else {
                                intent.putExtra(com.example.spflash.SpFlashActivity.EXTRA_INITIAL_FILE_PATH, sel.path)
                            }
                        }
                    }
                    context.startActivity(intent)
                }
            },
            onOpenImager = {
                if (!operatingMode.allowsImager()) {
                    android.widget.Toast.makeText(
                        context,
                        "Imager is available only in Workstation Mode",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                } else {
                    val sel = viewModel.selectedNodes(activePaneId).firstOrNull()
                    val intent = Intent(context, com.example.imager.ImagerActivity::class.java)
                    if (sel != null && !sel.isDirectory) {
                        val lower = sel.name.lowercase()
                        if (lower.endsWith(".iso") || lower.endsWith(".img") || lower.endsWith(".bin")) {
                            if (sel.backend == com.example.data.BackendType.SAF && sel.uri != null) {
                                intent.putExtra(com.example.imager.ImagerActivity.EXTRA_INITIAL_FILE_URI, sel.uri.toString())
                            } else {
                                intent.putExtra(com.example.imager.ImagerActivity.EXTRA_INITIAL_FILE_PATH, sel.path)
                            }
                        }
                    }
                    context.startActivity(intent)
                }
            },
            onOpenCommandPalette = { viewModel.openCommandPalette() },
            onOpenModeSelector = { showModeSelector = true },
            onOpenShortcuts = { showShortcutsDialog = true },
            onOpenSettings = { showSettingsSheet = true }
        )
    }
    val rootActive = preferences.rootModeEnabled && operatingMode.allowsRootExplorer() && rootStatus.availability == RootAvailability.GRANTED
    val visualStyle = LocalPaneVaultStyle.current
    val wallpaperModel = remember(visualStyle.backgroundMode, visualStyle.backgroundImageRef) {
        if (visualStyle.backgroundMode == CustomThemeSpec.BG_MODE_IMAGE) {
            resolveWallpaperModel(visualStyle.backgroundImageRef)
        } else null
    }

    val isTypingInSearch = leftPane.isSearchVisible || rightPane.isSearchVisible
    val isWorkspaceInteractive = viewerTarget == null &&
        !showMusicLibrary &&
        !showVideoLibrary &&
        !showThemeStudio &&
        !showAddonManager &&
        !showSettingsSheet &&
        !showAppManager &&
        !showDiskMap &&
        !showAdvancedSearch &&
        !showDuplicateFinder &&
        !showRecycleBin &&
        !showOperationCenter &&
        !showRemoteSheet &&
        !showCommandPalette &&
        !showAppsHub &&
        !showIdeChooser &&
        !showBasketSheet &&
        !showModeSelector &&
        !showBatchRenameSheet &&
        paneCompareResult == null &&
        comparePairFiles == null &&
        !showWorkstationStudio &&
        gitClientDir == null &&
        sqliteTargetFile == null &&
        logcatTargetState == null &&
        dexTargetFile == null &&
        apkSignerTargetFile == null &&
        smaliTargetFile == null &&
        batchMetadataTargets == null &&
        contextMenuTarget == null &&
        inspectingPackage == null &&
        activeDialog == ActiveDialog.NONE

    LaunchedEffect(preferences.showFuturisticHud, isWorkspaceInteractive) {
        if (!preferences.showFuturisticHud || !isWorkspaceInteractive) return@LaunchedEffect
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        while (true) {
            runCatching {
                val mi = ActivityManager.MemoryInfo()
                am?.getMemoryInfo(mi)
                if (mi.totalMem > 0L) {
                    ramLabel = "RAM ${FileClassifier.formatBytes(mi.availMem)}/${FileClassifier.formatBytes(mi.totalMem)}"
                }
                val stat = StatFs(Environment.getDataDirectory().path)
                storageLabel = "DISK ${FileClassifier.formatBytes(stat.availableBytes)}"
            }
            delay(4000L)
        }
    }

    var autoFoldAdapt by remember { mutableStateOf(true) }
    var showExitConfirmDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = isWorkspaceInteractive) {
        showExitConfirmDialog = true
    }

    if (showExitConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showExitConfirmDialog = false },
            title = { Text("Exit PaneVault") },
            text = { Text("Do you want to push the app to the background or exit immediately?") },
            confirmButton = {
                Button(onClick = {
                    showExitConfirmDialog = false
                    val activity = context as? android.app.Activity
                    activity?.moveTaskToBack(true)
                }) {
                    Text("Push to Background")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = {
                    showExitConfirmDialog = false
                    val activity = context as? android.app.Activity
                    activity?.finishAffinity()
                }) {
                    Text("Kill Immediately")
                }
            }
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (showShortcutsDialog) {
                    if (keyEvent.key == Key.Escape) {
                        showShortcutsDialog = false
                        return@onPreviewKeyEvent true
                    }
                    return@onPreviewKeyEvent false
                }
                if (!isWorkspaceInteractive) return@onPreviewKeyEvent false
                val ctrl = keyEvent.isCtrlPressed || keyEvent.isMetaPressed
                val alt = keyEvent.isAltPressed
                if (keyEvent.key == Key.Escape) {
                    return@onPreviewKeyEvent when {
                        activePane.selectedIds.isNotEmpty() -> {
                            viewModel.clearSelection(activePaneId)
                            true
                        }
                        activePane.isSearchVisible -> {
                            viewModel.toggleSearch(activePaneId)
                            true
                        }
                        else -> false
                    }
                }
                if (!preferences.featureDesktopShortcutsEnabled) return@onPreviewKeyEvent false
                when {
                    ctrl && keyEvent.isShiftPressed && keyEvent.key == Key.P -> {
                        if (!preferences.featureCommandPaletteEnabled) false else {
                            viewModel.toggleCommandPalette()
                            true
                        }
                    }
                    keyEvent.key == Key.F1 || (ctrl && keyEvent.key == Key.K) -> {
                        showShortcutsDialog = true
                        true
                    }
                    keyEvent.key == Key.F2 -> {
                        if (viewModel.selectedNodes(activePaneId).isNotEmpty()) activeDialog = ActiveDialog.RENAME
                        true
                    }
                    keyEvent.key == Key.F3 -> {
                        if (preferences.featurePropertiesHashesEnabled) {
                            viewModel.inspectSelectedProperties()
                            true
                        } else false
                    }
                    keyEvent.key == Key.F4 -> {
                        if (preferences.featureTextEditorEnabled) {
                            if (viewModel.selectedNodes(activePaneId).any { !it.isDirectory }) {
                                viewModel.openActiveOrSelectedInEditor()
                            } else {
                                showIdeChooser = true
                            }
                            true
                        } else false
                    }
                    keyEvent.key == Key.F5 || (ctrl && keyEvent.key == Key.R) -> {
                        viewModel.refreshBoth()
                        true
                    }
                    keyEvent.key == Key.F6 -> {
                        if (preferences.featureDualPaneEnabled) {
                            viewModel.setActivePane(activePaneId.opposite())
                            true
                        } else false
                    }
                    alt && keyEvent.key == Key.One -> {
                        viewModel.setActivePane(PaneId.LEFT)
                        true
                    }
                    alt && keyEvent.key == Key.Two -> {
                        if (preferences.featureDualPaneEnabled) {
                            viewModel.setActivePane(PaneId.RIGHT)
                            true
                        } else false
                    }
                    keyEvent.key == Key.F7 -> {
                        activeDialog = ActiveDialog.NEW_FOLDER
                        true
                    }
                    keyEvent.key == Key.F9 -> {
                        if (preferences.featureDualPaneEnabled) {
                            viewModel.cycleLayoutMode()
                            true
                        } else false
                    }
                    keyEvent.key == Key.F10 -> {
                        showSettingsSheet = true
                        true
                    }
                    keyEvent.key == Key.F11 -> {
                        viewModel.setHideBottomActionBar(!preferences.hideBottomActionBar)
                        true
                    }
                    alt && keyEvent.key == Key.DirectionUp -> {
                        viewModel.navigateUp(activePaneId)
                        true
                    }
                    ctrl && keyEvent.key == Key.F -> {
                        viewModel.toggleSearch(activePaneId)
                        true
                    }
                    ctrl && keyEvent.key == Key.N -> {
                        activeDialog = ActiveDialog.NEW_FILE
                        true
                    }
                    !isTypingInSearch && ctrl && keyEvent.key == Key.A -> {
                        viewModel.selectAll(activePaneId)
                        true
                    }
                    !isTypingInSearch && ctrl && keyEvent.key == Key.C -> {
                        val sel = viewModel.selectedNodes(activePaneId)
                        if (sel.isNotEmpty()) viewModel.setClipboard(activePaneId, sel, isCut = false)
                        sel.isNotEmpty()
                    }
                    !isTypingInSearch && ctrl && keyEvent.key == Key.X -> {
                        val sel = viewModel.selectedNodes(activePaneId)
                        if (sel.isNotEmpty()) viewModel.setClipboard(activePaneId, sel, isCut = true)
                        sel.isNotEmpty()
                    }
                    !isTypingInSearch && ctrl && keyEvent.key == Key.V -> {
                        if (clipboard != null) {
                            viewModel.pasteClipboardIntoPane(activePaneId)
                            true
                        } else false
                    }
                    !isTypingInSearch && (keyEvent.key == Key.Delete || keyEvent.key == Key.F8) -> {
                        if (viewModel.selectedNodes(activePaneId).isNotEmpty()) {
                            if (preferences.confirmDelete) activeDialog = ActiveDialog.DELETE
                            else viewModel.deleteSelected()
                            true
                        } else false
                    }
                    !isTypingInSearch && keyEvent.key == Key.Backspace -> {
                        viewModel.navigateUp(activePaneId)
                        true
                    }
                    else -> false
                }
            }
    ) {
        val foldPosture = rememberFoldPosture(
            windowWidthPx = constraints.maxWidth,
            windowHeightPx = constraints.maxHeight
        )
        val density = LocalDensity.current
        val screenWidthDp = with(density) { constraints.maxWidth.toDp() }
        val screenHeightDp = with(density) { constraints.maxHeight.toDp() }
        val isCompactPhoneBar = screenWidthDp < 460.dp || foldPosture.isCoverOrCompactFlip
        val isUltraNarrowScreen = screenWidthDp < 350.dp
        val isCompactHeight = screenHeightDp < 580.dp
        var showTopOverflowMenu by remember { mutableStateOf(false) }

        CompositionLocalProvider(LocalFoldPosture provides foldPosture) {
            // Optional full-screen wallpaper background with live blur & dim scrim (downsampled for low RAM)
            if (wallpaperModel != null) {
                val wallpaperRequest = remember(wallpaperModel) {
                    coil.request.ImageRequest.Builder(context)
                        .data(wallpaperModel)
                        .size(1080, 1920)
                        .allowRgb565(true)
                        .crossfade(true)
                        .build()
                }
                AsyncImage(
                    model = wallpaperRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && visualStyle.backgroundBlurDp > 0.5.dp) {
                                Modifier.blur(visualStyle.backgroundBlurDp)
                            } else Modifier
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background.copy(alpha = visualStyle.backgroundScrimAlpha))
                )
                if (visualStyle.warmTintAlpha > 0.005f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFFD99A4E).copy(alpha = visualStyle.warmTintAlpha.coerceIn(0f, 0.35f)))
                    )
                }
                if (visualStyle.ambientVignetteAlpha > 0.01f) {
                    val v = visualStyle.ambientVignetteAlpha.coerceIn(0f, 0.65f)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = v * 0.55f),
                                    0.32f to Color.Transparent,
                                    0.72f to Color.Transparent,
                                    1.0f to Color.Black.copy(alpha = v * 0.72f)
                                )
                            )
                    )
                }
            }

            Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
        ) {
            // Top Precision Commander Bar (frosted glass when enabled)
            Surface(
                color = if (visualStyle.isGlassEnabled) {
                    MaterialTheme.colorScheme.surface.copy(alpha = visualStyle.chromeAlpha)
                } else {
                    MaterialTheme.colorScheme.surface
                },
                tonalElevation = if (visualStyle.isGlassEnabled) 0.dp else 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (isUltraNarrowScreen) 8.dp else 12.dp,
                            end = 2.dp,
                            top = if (isCompactHeight) 2.dp else 4.dp,
                            bottom = if (isCompactHeight) 2.dp else 4.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = when {
                            isUltraNarrowScreen || foldPosture.isCoverOrCompactFlip -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            isCompactPhoneBar -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                            else -> MaterialTheme.typography.headlineSmall
                        },
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(if (isUltraNarrowScreen) 4.dp else 8.dp))
                    // Root Status / Quick Toggle Pill
                    Surface(
                        color = if (rootActive) ext.rootContainer else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable { showSettingsSheet = true }
                            .testTag("root_status_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = if (isUltraNarrowScreen) 6.dp else 8.dp,
                                vertical = 4.dp
                            ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.Security,
                                contentDescription = stringResource(R.string.root_mode_label),
                                tint = if (rootActive) ext.rootAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            if (!isUltraNarrowScreen) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (rootActive) "SU" else "STD",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (rootActive) ext.onRootContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (foldPosture.badgeLabel.isNotBlank()) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Surface(
                            color = if (autoFoldAdapt) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .clickable { autoFoldAdapt = !autoFoldAdapt }
                                .testTag("fold_posture_pill")
                        ) {
                            Text(
                                text = foldPosture.badgeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (autoFoldAdapt) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    IconButton(
                        onClick = { showAppsHub = true },
                        modifier = Modifier.testTag("top_all_apps_btn")
                    ) {
                        Icon(
                            Icons.Rounded.Apps,
                            contentDescription = "All PaneVault Apps & Workstation",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    if (preferences.showTopQuickActions) {
                        if (!isCompactPhoneBar) {
                            if (preferences.featureMusicLibraryEnabled) {
                                IconButton(
                                    onClick = { viewModel.openMusicLibrary() },
                                    modifier = Modifier.testTag("top_music_btn")
                                ) {
                                    Icon(Icons.Rounded.LibraryMusic, contentDescription = "Music Library", modifier = Modifier.size(20.dp))
                                }
                            }
                            if (preferences.featureVideoLibraryEnabled) {
                                IconButton(
                                    onClick = { viewModel.openVideoLibrary() },
                                    modifier = Modifier.testTag("top_video_btn")
                                ) {
                                    Icon(Icons.Rounded.VideoLibrary, contentDescription = "Video Library", modifier = Modifier.size(20.dp))
                                }
                            }
                            if (operatingMode.allowsAppManager() && preferences.featureAppManagerEnabled) {
                                IconButton(
                                    onClick = { viewModel.openAppManager() },
                                    modifier = Modifier.testTag("top_apps_btn")
                                ) {
                                    Icon(Icons.Rounded.Android, contentDescription = "App & Package Manager", modifier = Modifier.size(20.dp))
                                }
                            }
                            IconButton(
                                onClick = { viewModel.refreshBoth() },
                                modifier = Modifier.testTag("top_refresh_btn")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.action_refresh), modifier = Modifier.size(20.dp))
                            }
                            if (preferences.featureDualPaneEnabled) {
                                IconButton(
                                    onClick = { viewModel.cycleLayoutMode() },
                                    modifier = Modifier.testTag("top_layout_btn")
                                ) {
                                    Icon(
                                        imageVector = when (preferences.layoutMode) {
                                            LayoutMode.SPLIT_VERTICAL -> Icons.Rounded.ViewColumn
                                            LayoutMode.SPLIT_HORIZONTAL -> Icons.Rounded.ViewAgenda
                                            LayoutMode.SINGLE_EXPANDED -> Icons.Rounded.Fullscreen
                                        },
                                        contentDescription = stringResource(R.string.cd_toggle_layout),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            if (operatingMode.allowsShortcuts() && preferences.featureDesktopShortcutsEnabled) {
                                IconButton(
                                    onClick = { showShortcutsDialog = true },
                                    modifier = Modifier.testTag("top_shortcuts_btn")
                                ) {
                                    Icon(Icons.Rounded.Keyboard, contentDescription = "Desktop Shortcuts (F1)", modifier = Modifier.size(20.dp))
                                }
                            }
                            IconButton(
                                onClick = { viewModel.toggleQuickDarkLight(isDarkActive) },
                                modifier = Modifier.testTag("top_theme_btn")
                            ) {
                                Icon(
                                    imageVector = if (isDarkActive) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                    contentDescription = stringResource(R.string.cd_toggle_theme),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (operatingMode.allowsCommandPalette() && preferences.featureCommandPaletteEnabled) {
                                IconButton(
                                    onClick = { viewModel.openCommandPalette() },
                                    modifier = Modifier.testTag("top_command_palette_btn")
                                ) {
                                    Icon(Icons.Rounded.Terminal, contentDescription = "Command Palette (Ctrl+Shift+P)", modifier = Modifier.size(20.dp))
                                }
                            }
                        } else {
                            // Compact phone & flip cover layout: keep high-priority controls visible + clean overflow menu
                            if (preferences.featureDualPaneEnabled && !foldPosture.isCoverOrCompactFlip) {
                                IconButton(
                                    onClick = { viewModel.cycleLayoutMode() },
                                    modifier = Modifier.testTag("top_layout_btn")
                                ) {
                                    Icon(
                                        imageVector = when (preferences.layoutMode) {
                                            LayoutMode.SPLIT_VERTICAL -> Icons.Rounded.ViewColumn
                                            LayoutMode.SPLIT_HORIZONTAL -> Icons.Rounded.ViewAgenda
                                            LayoutMode.SINGLE_EXPANDED -> Icons.Rounded.Fullscreen
                                        },
                                        contentDescription = stringResource(R.string.cd_toggle_layout),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            if (!isUltraNarrowScreen) {
                                IconButton(
                                    onClick = { viewModel.toggleQuickDarkLight(isDarkActive) },
                                    modifier = Modifier.testTag("top_theme_btn")
                                ) {
                                    Icon(
                                        imageVector = if (isDarkActive) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                        contentDescription = stringResource(R.string.cd_toggle_theme),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Box {
                                IconButton(
                                    onClick = { showTopOverflowMenu = true },
                                    modifier = Modifier.testTag("top_overflow_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = "More tools",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = showTopOverflowMenu,
                                    onDismissRequest = { showTopOverflowMenu = false }
                                ) {
                                    if (preferences.featureMusicLibraryEnabled) {
                                        DropdownMenuItem(
                                            text = { Text("Music Library") },
                                            leadingIcon = { Icon(Icons.Rounded.LibraryMusic, contentDescription = null) },
                                            onClick = { showTopOverflowMenu = false; viewModel.openMusicLibrary() }
                                        )
                                    }
                                    if (preferences.featureVideoLibraryEnabled) {
                                        DropdownMenuItem(
                                            text = { Text("Video Library") },
                                            leadingIcon = { Icon(Icons.Rounded.VideoLibrary, contentDescription = null) },
                                            onClick = { showTopOverflowMenu = false; viewModel.openVideoLibrary() }
                                        )
                                    }
                                    if (operatingMode.allowsAppManager() && preferences.featureAppManagerEnabled) {
                                        DropdownMenuItem(
                                            text = { Text("Apps & Packages") },
                                            leadingIcon = { Icon(Icons.Rounded.Android, contentDescription = null) },
                                            onClick = { showTopOverflowMenu = false; viewModel.openAppManager() }
                                        )
                                    }
                                    if (operatingMode.allowsWorkstationHub()) {
                                        DropdownMenuItem(
                                            text = { Text("Workstation Studio") },
                                            leadingIcon = { Icon(Icons.Rounded.DeveloperMode, contentDescription = null) },
                                            onClick = {
                                                showTopOverflowMenu = false
                                                workstationInitialFile = null
                                                workstationInitialTab = WorkstationStudioTab.GIT
                                                showWorkstationStudio = true
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_refresh)) },
                                        leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                                        onClick = { showTopOverflowMenu = false; viewModel.refreshBoth() }
                                    )
                                    if (preferences.featureDualPaneEnabled && foldPosture.isCoverOrCompactFlip) {
                                        DropdownMenuItem(
                                            text = { Text("Switch Split Layout") },
                                            leadingIcon = { Icon(Icons.Rounded.ViewColumn, contentDescription = null) },
                                            onClick = { showTopOverflowMenu = false; viewModel.cycleLayoutMode() }
                                        )
                                    }
                                    if (isUltraNarrowScreen) {
                                        DropdownMenuItem(
                                            text = { Text(if (isDarkActive) "Light Theme" else "Dark Theme") },
                                            leadingIcon = {
                                                Icon(
                                                    if (isDarkActive) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                                    contentDescription = null
                                                )
                                            },
                                            onClick = { showTopOverflowMenu = false; viewModel.toggleQuickDarkLight(isDarkActive) }
                                        )
                                    }
                                    if (operatingMode.allowsCommandPalette() && preferences.featureCommandPaletteEnabled) {
                                        DropdownMenuItem(
                                            text = { Text("Command Palette") },
                                            leadingIcon = { Icon(Icons.Rounded.Terminal, contentDescription = null) },
                                            onClick = { showTopOverflowMenu = false; viewModel.openCommandPalette() }
                                        )
                                    }
                                    if (operatingMode.allowsShortcuts() && preferences.featureDesktopShortcutsEnabled) {
                                        DropdownMenuItem(
                                            text = { Text("Keyboard Shortcuts") },
                                            leadingIcon = { Icon(Icons.Rounded.Keyboard, contentDescription = null) },
                                            onClick = { showTopOverflowMenu = false; showShortcutsDialog = true }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    IconButton(
                        onClick = { showSettingsSheet = true },
                        modifier = Modifier.testTag("top_settings_btn")
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.cd_settings), modifier = Modifier.size(20.dp))
                    }
                }
            }

            // Root Active Safety Banner
            AnimatedVisibility(visible = rootActive) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ext.rootAccent)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.onError, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.root_active_banner),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onError,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Futuristic Commander Telemetry HUD Strip (auto-hidden on very short/compact screens to preserve list viewport)
            AnimatedVisibility(
                visible = preferences.showFuturisticHud &&
                    !foldPosture.isCoverOrCompactFlip &&
                    !isCompactHeight &&
                    viewerTarget == null &&
                    !showMusicLibrary &&
                    !showVideoLibrary &&
                    !showDocumentsLibrary &&
                    !showSettingsSheet &&
                    !showThemeStudio &&
                    !showAddonManager &&
                    !showDiskMap &&
                    !showAdvancedSearch &&
                    !showDuplicateFinder
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(
                        alpha = if (visualStyle.isGlassEnabled) (visualStyle.chromeAlpha * 0.85f).coerceIn(0.35f, 0.9f) else 0.72f
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(
                                horizontal = if (isCompactPhoneBar) 8.dp else 10.dp,
                                vertical = if (isCompactPhoneBar) 4.dp else 5.dp
                            ),
                        horizontalArrangement = Arrangement.spacedBy(if (isCompactPhoneBar) 6.dp else 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HudActionPill(
                            icon = Icons.Rounded.Apps,
                            label = "Apps & Tools",
                            highlighted = true,
                            onClick = { showAppsHub = true },
                            tag = "hud_all_apps_chip"
                        )
                        if (operatingMode.isWorkstation) {
                            HudActionPill(
                                icon = Icons.Rounded.DeveloperMode,
                                label = "Studio",
                                onClick = {
                                    workstationInitialFile = null
                                    workstationInitialTab = WorkstationStudioTab.GIT
                                    showWorkstationStudio = true
                                },
                                tag = "hud_studio_chip"
                            )
                        }
                        HudActionPill(
                            icon = Icons.Rounded.AddCircleOutline,
                            label = "Create",
                            onClick = { activeDialog = ActiveDialog.CREATE_UNIFIED },
                            tag = "hud_create_chip"
                        )
                        if (preferences.featureMusicLibraryEnabled) {
                            HudActionPill(
                                icon = Icons.Rounded.LibraryMusic,
                                label = "Music (${musicTracks.size})",
                                onClick = { viewModel.openMusicLibrary() },
                                tag = "hud_music_chip"
                            )
                        }
                        if (preferences.featureVideoLibraryEnabled) {
                            HudActionPill(
                                icon = Icons.Rounded.VideoLibrary,
                                label = "Videos (${videoItems.size})",
                                onClick = { viewModel.openVideoLibrary() },
                                tag = "hud_video_chip"
                            )
                        }
                        HudActionPill(
                            icon = Icons.AutoMirrored.Rounded.MenuBook,
                            label = if (ebookBooks.isNotEmpty()) "Documents (${ebookBooks.size})" else "Documents",
                            onClick = { viewModel.openDocumentsLibrary() },
                            tag = "hud_documents_chip"
                        )
                        val clip = clipboard
                        if (clip != null && clip.nodes.isNotEmpty()) {
                            HudActionPill(
                                icon = Icons.Rounded.ContentPaste,
                                label = "Paste (${clip.nodes.size})",
                                highlighted = true,
                                onClick = { viewModel.pasteClipboardIntoPane(activePaneId) },
                                tag = "hud_paste_chip"
                            )
                        }
                        if (ramLabel.isNotBlank()) {
                            HudMetricChip(
                                icon = Icons.Rounded.Memory,
                                label = ramLabel
                            )
                        }
                        if (storageLabel.isNotBlank()) {
                            HudMetricChip(
                                icon = Icons.Rounded.Storage,
                                label = storageLabel
                            )
                        }
                        HudActionPill(
                            icon = Icons.Rounded.DashboardCustomize,
                            label = if (preferences.hideBottomActionBar) "Show Bar" else "Minimal UI",
                            onClick = { viewModel.setHideBottomActionBar(!preferences.hideBottomActionBar) },
                            tag = "hud_minimal_chip"
                        )
                    }
                }
            }

            // Dual-Pane Workspace Container with optional wide-screen Desktop NavigationRail & resize cursor handles
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val boxDensity = LocalDensity.current
                val isDesktopWide = maxWidth >= 840.dp
                val railReserveDp = if (isDesktopWide) 76.dp else 0.dp
                val isNarrowWorkspace = maxWidth < 420.dp
                val outerPadDp = if (isNarrowWorkspace) 3.dp else 6.dp
                val workspaceMaxWidth = (maxWidth - railReserveDp - outerPadDp * 2).coerceAtLeast(100.dp)
                val totalWidthPx = with(boxDensity) { workspaceMaxWidth.toPx() }.coerceAtLeast(1f)
                val totalHeightPx = with(boxDensity) { maxHeight.toPx() }.coerceAtLeast(1f)
                var liveRatio by remember(preferences.splitRatio) { mutableFloatStateOf(preferences.splitRatio) }
                val effectiveLayout = resolveEffectiveLayoutMode(
                    preferred = preferences.layoutMode,
                    dualPaneEnabled = preferences.featureDualPaneEnabled,
                    autoFoldAdapt = autoFoldAdapt,
                    posture = foldPosture,
                    workspaceWidthDp = workspaceMaxWidth.value
                )
                val isHingeSnapActive = autoFoldAdapt && foldPosture.hasPhysicalHinge &&
                    ((effectiveLayout == LayoutMode.SPLIT_VERTICAL && foldPosture.isBook) ||
                        (effectiveLayout == LayoutMode.SPLIT_HORIZONTAL && foldPosture.isTabletop))
                val activeSplitRatio = if (isHingeSnapActive) foldPosture.hingeFraction else liveRatio
                val activeDividerDp = when {
                    isHingeSnapActive -> foldPosture.hingeGapDp
                    isNarrowWorkspace -> 6.dp
                    else -> 10.dp
                }
                val isCompactSideBySide = effectiveLayout == LayoutMode.SPLIT_VERTICAL && workspaceMaxWidth < 520.dp

                Row(modifier = Modifier.fillMaxSize()) {
                    if (isDesktopWide) {
                        NavigationRail(
                            containerColor = if (visualStyle.isGlassEnabled) {
                                MaterialTheme.colorScheme.surface.copy(alpha = visualStyle.chromeAlpha)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            modifier = Modifier
                                .fillMaxHeight()
                                .windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState()),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                NavigationRailItem(
                                    selected = showAppsHub,
                                    onClick = { showAppsHub = true },
                                    icon = { Icon(Icons.Rounded.Apps, contentDescription = "All Apps") },
                                    label = { Text("Apps", maxLines = 1) }
                                )
                                NavigationRailItem(
                                    selected = false,
                                    onClick = { storageSheetPane = activePaneId },
                                    icon = { Icon(Icons.Rounded.FolderSpecial, contentDescription = "Drives & OTG") },
                                    label = { Text("Drives", maxLines = 1) }
                                )
                                if (preferences.featureMusicLibraryEnabled) {
                                    NavigationRailItem(
                                        selected = false,
                                        onClick = { viewModel.openMusicLibrary() },
                                        icon = { Icon(Icons.Rounded.LibraryMusic, contentDescription = "Music") },
                                        label = { Text("Music", maxLines = 1) }
                                    )
                                }
                                if (preferences.featureVideoLibraryEnabled) {
                                    NavigationRailItem(
                                        selected = false,
                                        onClick = { viewModel.openVideoLibrary() },
                                        icon = { Icon(Icons.Rounded.VideoLibrary, contentDescription = "Videos") },
                                        label = { Text("Videos", maxLines = 1) }
                                    )
                                }
                                NavigationRailItem(
                                    selected = showDocumentsLibrary,
                                    onClick = { viewModel.openDocumentsLibrary() },
                                    icon = { Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = "Documents") },
                                    label = { Text("Docs", maxLines = 1) }
                                )
                                if (operatingMode.allowsAppManager() && preferences.featureAppManagerEnabled) {
                                    NavigationRailItem(
                                        selected = false,
                                        onClick = { viewModel.openAppManager() },
                                        icon = { Icon(Icons.Rounded.Android, contentDescription = "Apps") },
                                        label = { Text("Packages", maxLines = 1) }
                                    )
                                }
                                if (operatingMode.allowsAddons() && preferences.featureAddonsEnabled) {
                                    NavigationRailItem(
                                        selected = false,
                                        onClick = { viewModel.openAddonManager() },
                                        icon = { Icon(Icons.Rounded.Extension, contentDescription = "Add-ons") },
                                        label = { Text("Add-ons", maxLines = 1) }
                                    )
                                }
                                if (operatingMode.allowsDiskMap() && preferences.featureDiskMapEnabled) {
                                    NavigationRailItem(
                                        selected = false,
                                        onClick = { viewModel.openDiskMap(activePaneId) },
                                        icon = { Icon(Icons.Rounded.PieChart, contentDescription = "Disk Map") },
                                        label = { Text("Disk Map", maxLines = 1) }
                                    )
                                }
                                if (operatingMode.allowsAdvancedSearch() && preferences.featureAdvancedSearchEnabled) {
                                    NavigationRailItem(
                                        selected = false,
                                        onClick = { viewModel.openAdvancedSearch() },
                                        icon = { Icon(Icons.Rounded.ManageSearch, contentDescription = "Adv Search") },
                                        label = { Text("Search", maxLines = 1) }
                                    )
                                }
                                if (operatingMode.allowsDuplicateFinder() && preferences.featureDuplicateFinderEnabled) {
                                    NavigationRailItem(
                                        selected = false,
                                        onClick = { viewModel.openDuplicateFinder() },
                                        icon = { Icon(Icons.Rounded.FilterNone, contentDescription = "Duplicates") },
                                        label = { Text("Dupes", maxLines = 1) }
                                    )
                                }
                                if (preferences.featureThemeStudioEnabled) {
                                    NavigationRailItem(
                                        selected = false,
                                        onClick = { viewModel.openThemeStudio() },
                                        icon = { Icon(Icons.Rounded.Palette, contentDescription = "Themes") },
                                        label = { Text("Themes", maxLines = 1) }
                                    )
                                }
                                if (operatingMode.allowsWorkstationHub()) {
                                    NavigationRailItem(
                                        selected = showWorkstationStudio,
                                        onClick = {
                                            workstationInitialFile = null
                                            workstationInitialTab = WorkstationStudioTab.GIT
                                            showWorkstationStudio = true
                                        },
                                        icon = { Icon(Icons.Rounded.DeveloperMode, contentDescription = "Workstation") },
                                        label = { Text("Studio", maxLines = 1) }
                                    )
                                }
                            }
                            if (operatingMode.allowsShortcuts() && preferences.featureDesktopShortcutsEnabled) {
                                NavigationRailItem(
                                    selected = showShortcutsDialog,
                                    onClick = { showShortcutsDialog = true },
                                    icon = { Icon(Icons.Rounded.Keyboard, contentDescription = "Shortcuts") },
                                    label = { Text("Keys", maxLines = 1) }
                                )
                            }
                            NavigationRailItem(
                                selected = showSettingsSheet,
                                onClick = { showSettingsSheet = true },
                                icon = { Icon(Icons.Rounded.Settings, contentDescription = "Settings") },
                                label = { Text("Settings", maxLines = 1) }
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = outerPadDp, vertical = outerPadDp)
                    ) {
                        when (effectiveLayout) {
                            LayoutMode.SINGLE_EXPANDED -> {
                                val paneState = if (activePaneId == PaneId.LEFT) leftPane else rightPane
                                Column(modifier = Modifier.fillMaxSize()) {
                                    if (preferences.featureDualPaneEnabled) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(bottom = 3.dp),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            listOf(leftPane to "A", rightPane to "B").forEach { (pane, code) ->
                                                val selected = activePaneId == pane.id
                                                Surface(
                                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                                    else MaterialTheme.colorScheme.surfaceContainerLow,
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .minimumInteractiveComponentSize()
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .clickable { viewModel.setActivePane(pane.id) }
                                                        .testTag("single_pane_switch_${code.lowercase()}")
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                    ) {
                                                        Text(
                                                            text = code,
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                        Text(
                                                            text = pane.currentLabel.ifBlank { "Root" },
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        if (pane.selectedIds.isNotEmpty()) {
                                                            Text(
                                                                text = "${pane.selectedIds.size}✓",
                                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                                color = MaterialTheme.colorScheme.primary
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { viewModel.setActivePane(activePaneId.opposite()) }
                                                    .testTag("single_pane_quick_flip_btn")
                                            ) {
                                                Box(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.SwapHoriz,
                                                        contentDescription = "Switch pane",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    PaneView(
                                        state = paneState,
                                        isActive = true,
                                        isCompactSideBySide = false,
                                        onActivate = { viewModel.setActivePane(paneState.id) },
                                        onNavigateUp = { viewModel.navigateUp(paneState.id) },
                                        onSwipeBackFolder = { viewModel.navigateBackFolder(paneState.id) },
                                        onBreadcrumbClick = { path, uri ->
                                            val segLabel = path.removeSuffix("!/").substringAfterLast('/').ifBlank { "/" }
                                            viewModel.loadDirectory(
                                                paneState.id,
                                                path,
                                                uri,
                                                segLabel,
                                                paneState.backend,
                                                paneState.safTreeUri
                                            )
                                        },
                                        onOpenStorageSheet = { storageSheetPane = paneState.id },
                                        onOpenSortSheet = { sortSheetPane = paneState.id },
                                        onToggleSearch = { viewModel.toggleSearch(paneState.id) },
                                        onSearchQueryChange = { viewModel.updateSearchQuery(paneState.id, it) },
                                        onToggleGridView = { viewModel.toggleGridView(paneState.id) },
                                        onCollapseAll = { viewModel.collapseAllInPane(paneState.id) },
                                        onTreeRowClick = { viewModel.onTreeRowClicked(paneState.id, it) },
                                        onTreeRowLongClick = { viewModel.onTreeRowLongClicked(paneState.id, it) },
                                        onTreeRowLongClickAt = { r, ax, ay -> viewModel.onTreeRowLongClicked(paneState.id, r, ax, ay) },
                                        onItemClick = { viewModel.onItemClicked(paneState.id, it) },
                                        onItemLongClick = { viewModel.onItemLongPressed(paneState.id, it) },
                                        onItemLongClickAt = { n, ax, ay -> viewModel.onItemLongPressed(paneState.id, n, ax, ay) },
                                        onToggleSelect = { viewModel.toggleSelection(paneState.id, it) },
                                        onRangeSelect = { viewModel.selectRange(paneState.id, it) },
                                        onDropExternalUris = { uris -> viewModel.importUrisIntoPane(paneState.id, uris) },
                                        onDropInternalNode = { srcPane, nodeId -> viewModel.transferDraggedNodeToPane(srcPane, nodeId, paneState.id) },
                                        onPlayFolder = { viewModel.playFolderAudio(paneState.id) },
                                        showPathBar = preferences.showPathBar,
                                        showPaneFooter = preferences.showPaneFooter,
                                        onDismissPinnedInfo = { viewModel.clearPinnedInfo(paneState.id) },
                                        isBookmarked = preferences.featureBookmarksEnabled && bookmarks.any { it.path == paneState.currentPath && it.backend == paneState.backend },
                                        onToggleBookmark = if (preferences.featureBookmarksEnabled) ({ viewModel.togglePaneBookmark(paneState.id) }) else null,
                                        onSelectTab = if (preferences.featureFolderTabsEnabled) ({ idx -> viewModel.switchPaneTab(paneState.id, idx) }) else null,
                                        onAddTab = if (preferences.featureFolderTabsEnabled) ({ viewModel.addPaneTab(paneState.id) }) else null,
                                        onCloseTab = if (preferences.featureFolderTabsEnabled) ({ idx -> viewModel.closePaneTab(paneState.id, idx) }) else null,
                                        inlineTelemetry = inlineTelemetry,
                                        showInlineInfoToggle = preferences.featureInlineTelemetryEnabled,
                                        onToggleInlineInfo = { key, node, isDrive, total, free ->
                                            viewModel.toggleInlineInfo(paneState.id, key, node, isDrive, total, free)
                                        },
                                        onCopyTelemetryText = copyTelemetryText,
                                        onNavigateHome = { viewModel.navigateHome(paneState.id) },
                                        rootGranted = rootAccessGranted,
                                        modifier = Modifier.weight(1f).fillMaxWidth()
                                    )
                                }
                            }
                            LayoutMode.SPLIT_VERTICAL -> {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    PaneView(
                                        state = leftPane,
                                        isActive = activePaneId == PaneId.LEFT,
                                        isCompactSideBySide = isCompactSideBySide,
                                        onActivate = { viewModel.setActivePane(PaneId.LEFT) },
                                        onNavigateUp = { viewModel.navigateUp(PaneId.LEFT) },
                                        onSwipeBackFolder = { viewModel.navigateBackFolder(PaneId.LEFT) },
                                        onBreadcrumbClick = { path, uri ->
                                            val segLabel = path.removeSuffix("!/").substringAfterLast('/').ifBlank { "/" }
                                            viewModel.loadDirectory(
                                                PaneId.LEFT,
                                                path,
                                                uri,
                                                segLabel,
                                                leftPane.backend,
                                                leftPane.safTreeUri
                                            )
                                        },
                                        onOpenStorageSheet = { storageSheetPane = PaneId.LEFT },
                                        onOpenSortSheet = { sortSheetPane = PaneId.LEFT },
                                        onToggleSearch = { viewModel.toggleSearch(PaneId.LEFT) },
                                        onSearchQueryChange = { viewModel.updateSearchQuery(PaneId.LEFT, it) },
                                        onToggleGridView = { viewModel.toggleGridView(PaneId.LEFT) },
                                        onCollapseAll = { viewModel.collapseAllInPane(PaneId.LEFT) },
                                        onTreeRowClick = { viewModel.onTreeRowClicked(PaneId.LEFT, it) },
                                        onTreeRowLongClick = { viewModel.onTreeRowLongClicked(PaneId.LEFT, it) },
                                        onTreeRowLongClickAt = { r, ax, ay -> viewModel.onTreeRowLongClicked(PaneId.LEFT, r, ax, ay) },
                                        onItemClick = { viewModel.onItemClicked(PaneId.LEFT, it) },
                                        onItemLongClick = { viewModel.onItemLongPressed(PaneId.LEFT, it) },
                                        onItemLongClickAt = { n, ax, ay -> viewModel.onItemLongPressed(PaneId.LEFT, n, ax, ay) },
                                        onToggleSelect = { viewModel.toggleSelection(PaneId.LEFT, it) },
                                        onRangeSelect = { viewModel.selectRange(PaneId.LEFT, it) },
                                        onDropExternalUris = { uris -> viewModel.importUrisIntoPane(PaneId.LEFT, uris) },
                                        onDropInternalNode = { srcPane, nodeId -> viewModel.transferDraggedNodeToPane(srcPane, nodeId, PaneId.LEFT) },
                                        onPlayFolder = { viewModel.playFolderAudio(PaneId.LEFT) },
                                        showPathBar = preferences.showPathBar,
                                        showPaneFooter = preferences.showPaneFooter,
                                        onDismissPinnedInfo = { viewModel.clearPinnedInfo(PaneId.LEFT) },
                                        isBookmarked = preferences.featureBookmarksEnabled && bookmarks.any { it.path == leftPane.currentPath && it.backend == leftPane.backend },
                                        onToggleBookmark = if (preferences.featureBookmarksEnabled) ({ viewModel.togglePaneBookmark(PaneId.LEFT) }) else null,
                                        onSelectTab = if (preferences.featureFolderTabsEnabled) ({ idx -> viewModel.switchPaneTab(PaneId.LEFT, idx) }) else null,
                                        onAddTab = if (preferences.featureFolderTabsEnabled) ({ viewModel.addPaneTab(PaneId.LEFT) }) else null,
                                        onCloseTab = if (preferences.featureFolderTabsEnabled) ({ idx -> viewModel.closePaneTab(PaneId.LEFT, idx) }) else null,
                                        inlineTelemetry = inlineTelemetry,
                                        showInlineInfoToggle = preferences.featureInlineTelemetryEnabled,
                                        onToggleInlineInfo = { key, node, isDrive, total, free ->
                                            viewModel.toggleInlineInfo(PaneId.LEFT, key, node, isDrive, total, free)
                                        },
                                        onCopyTelemetryText = copyTelemetryText,
                                        onNavigateHome = { viewModel.navigateHome(PaneId.LEFT) },
                                        rootGranted = rootAccessGranted,
                                        modifier = Modifier
                                            .weight(activeSplitRatio)
                                            .fillMaxHeight()
                                    )

                                    // Draggable Split Divider (snaps cleanly to physical hinge in Book posture)
                                    Box(
                                        modifier = Modifier
                                            .width(activeDividerDp)
                                            .fillMaxHeight()
                                            .pointerHoverIcon(desktopSplitResizeCursor(true, context))
                                            .then(
                                                if (!isHingeSnapActive) {
                                                    Modifier.pointerInput(totalWidthPx) {
                                                        detectDragGestures(
                                                            onDrag = { change, dragAmount ->
                                                                change.consume()
                                                                liveRatio = (liveRatio + dragAmount.x / totalWidthPx).coerceIn(0.32f, 0.68f)
                                                            },
                                                            onDragEnd = { viewModel.updateSplitRatio(liveRatio) }
                                                        )
                                                    }
                                                } else Modifier
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(if (isHingeSnapActive) 4.dp else 3.dp)
                                                .height(if (isHingeSnapActive) 64.dp else 44.dp)
                                                .clip(RoundedCornerShape(50))
                                                .background(
                                                    if (isHingeSnapActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                                    else MaterialTheme.colorScheme.outline
                                                )
                                        )
                                    }

                                    PaneView(
                                        state = rightPane,
                                        isActive = activePaneId == PaneId.RIGHT,
                                        isCompactSideBySide = isCompactSideBySide,
                                        onActivate = { viewModel.setActivePane(PaneId.RIGHT) },
                                        onNavigateUp = { viewModel.navigateUp(PaneId.RIGHT) },
                                        onSwipeBackFolder = { viewModel.navigateBackFolder(PaneId.RIGHT) },
                                        onBreadcrumbClick = { path, uri ->
                                            val segLabel = path.removeSuffix("!/").substringAfterLast('/').ifBlank { "/" }
                                            viewModel.loadDirectory(
                                                PaneId.RIGHT,
                                                path,
                                                uri,
                                                segLabel,
                                                rightPane.backend,
                                                rightPane.safTreeUri
                                            )
                                        },
                                        onOpenStorageSheet = { storageSheetPane = PaneId.RIGHT },
                                        onOpenSortSheet = { sortSheetPane = PaneId.RIGHT },
                                        onToggleSearch = { viewModel.toggleSearch(PaneId.RIGHT) },
                                        onSearchQueryChange = { viewModel.updateSearchQuery(PaneId.RIGHT, it) },
                                        onToggleGridView = { viewModel.toggleGridView(PaneId.RIGHT) },
                                        onCollapseAll = { viewModel.collapseAllInPane(PaneId.RIGHT) },
                                        onTreeRowClick = { viewModel.onTreeRowClicked(PaneId.RIGHT, it) },
                                        onTreeRowLongClick = { viewModel.onTreeRowLongClicked(PaneId.RIGHT, it) },
                                        onTreeRowLongClickAt = { r, ax, ay -> viewModel.onTreeRowLongClicked(PaneId.RIGHT, r, ax, ay) },
                                        onItemClick = { viewModel.onItemClicked(PaneId.RIGHT, it) },
                                        onItemLongClick = { viewModel.onItemLongPressed(PaneId.RIGHT, it) },
                                        onItemLongClickAt = { n, ax, ay -> viewModel.onItemLongPressed(PaneId.RIGHT, n, ax, ay) },
                                        onToggleSelect = { viewModel.toggleSelection(PaneId.RIGHT, it) },
                                        onRangeSelect = { viewModel.selectRange(PaneId.RIGHT, it) },
                                        onDropExternalUris = { uris -> viewModel.importUrisIntoPane(PaneId.RIGHT, uris) },
                                        onDropInternalNode = { srcPane, nodeId -> viewModel.transferDraggedNodeToPane(srcPane, nodeId, PaneId.RIGHT) },
                                        onPlayFolder = { viewModel.playFolderAudio(PaneId.RIGHT) },
                                        showPathBar = preferences.showPathBar,
                                        showPaneFooter = preferences.showPaneFooter,
                                        onDismissPinnedInfo = { viewModel.clearPinnedInfo(PaneId.RIGHT) },
                                        isBookmarked = preferences.featureBookmarksEnabled && bookmarks.any { it.path == rightPane.currentPath && it.backend == rightPane.backend },
                                        onToggleBookmark = if (preferences.featureBookmarksEnabled) ({ viewModel.togglePaneBookmark(PaneId.RIGHT) }) else null,
                                        onSelectTab = if (preferences.featureFolderTabsEnabled) ({ idx -> viewModel.switchPaneTab(PaneId.RIGHT, idx) }) else null,
                                        onAddTab = if (preferences.featureFolderTabsEnabled) ({ viewModel.addPaneTab(PaneId.RIGHT) }) else null,
                                        onCloseTab = if (preferences.featureFolderTabsEnabled) ({ idx -> viewModel.closePaneTab(PaneId.RIGHT, idx) }) else null,
                                        inlineTelemetry = inlineTelemetry,
                                        showInlineInfoToggle = preferences.featureInlineTelemetryEnabled,
                                        onToggleInlineInfo = { key, node, isDrive, total, free ->
                                            viewModel.toggleInlineInfo(PaneId.RIGHT, key, node, isDrive, total, free)
                                        },
                                        onCopyTelemetryText = copyTelemetryText,
                                        onNavigateHome = { viewModel.navigateHome(PaneId.RIGHT) },
                                        rootGranted = rootAccessGranted,
                                        modifier = Modifier
                                            .weight(1f - activeSplitRatio)
                                            .fillMaxHeight()
                                    )
                                }
                            }
                            LayoutMode.SPLIT_HORIZONTAL -> {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    PaneView(
                                        state = leftPane,
                                        isActive = activePaneId == PaneId.LEFT,
                                        isCompactSideBySide = false,
                                        onActivate = { viewModel.setActivePane(PaneId.LEFT) },
                                        onNavigateUp = { viewModel.navigateUp(PaneId.LEFT) },
                                        onSwipeBackFolder = { viewModel.navigateBackFolder(PaneId.LEFT) },
                                        onBreadcrumbClick = { path, uri ->
                                            val segLabel = path.removeSuffix("!/").substringAfterLast('/').ifBlank { "/" }
                                            viewModel.loadDirectory(
                                                PaneId.LEFT,
                                                path,
                                                uri,
                                                segLabel,
                                                leftPane.backend,
                                                leftPane.safTreeUri
                                            )
                                        },
                                        onOpenStorageSheet = { storageSheetPane = PaneId.LEFT },
                                        onOpenSortSheet = { sortSheetPane = PaneId.LEFT },
                                        onToggleSearch = { viewModel.toggleSearch(PaneId.LEFT) },
                                        onSearchQueryChange = { viewModel.updateSearchQuery(PaneId.LEFT, it) },
                                        onToggleGridView = { viewModel.toggleGridView(PaneId.LEFT) },
                                        onCollapseAll = { viewModel.collapseAllInPane(PaneId.LEFT) },
                                        onTreeRowClick = { viewModel.onTreeRowClicked(PaneId.LEFT, it) },
                                        onTreeRowLongClick = { viewModel.onTreeRowLongClicked(PaneId.LEFT, it) },
                                        onTreeRowLongClickAt = { r, ax, ay -> viewModel.onTreeRowLongClicked(PaneId.LEFT, r, ax, ay) },
                                        onItemClick = { viewModel.onItemClicked(PaneId.LEFT, it) },
                                        onItemLongClick = { viewModel.onItemLongPressed(PaneId.LEFT, it) },
                                        onItemLongClickAt = { n, ax, ay -> viewModel.onItemLongPressed(PaneId.LEFT, n, ax, ay) },
                                        onToggleSelect = { viewModel.toggleSelection(PaneId.LEFT, it) },
                                        onRangeSelect = { viewModel.selectRange(PaneId.LEFT, it) },
                                        onDropExternalUris = { uris -> viewModel.importUrisIntoPane(PaneId.LEFT, uris) },
                                        onDropInternalNode = { srcPane, nodeId -> viewModel.transferDraggedNodeToPane(srcPane, nodeId, PaneId.LEFT) },
                                        onPlayFolder = { viewModel.playFolderAudio(PaneId.LEFT) },
                                        showPathBar = preferences.showPathBar,
                                        showPaneFooter = preferences.showPaneFooter,
                                        onDismissPinnedInfo = { viewModel.clearPinnedInfo(PaneId.LEFT) },
                                        isBookmarked = preferences.featureBookmarksEnabled && bookmarks.any { it.path == leftPane.currentPath && it.backend == leftPane.backend },
                                        onToggleBookmark = if (preferences.featureBookmarksEnabled) ({ viewModel.togglePaneBookmark(PaneId.LEFT) }) else null,
                                        onSelectTab = if (preferences.featureFolderTabsEnabled) ({ idx -> viewModel.switchPaneTab(PaneId.LEFT, idx) }) else null,
                                        onAddTab = if (preferences.featureFolderTabsEnabled) ({ viewModel.addPaneTab(PaneId.LEFT) }) else null,
                                        onCloseTab = if (preferences.featureFolderTabsEnabled) ({ idx -> viewModel.closePaneTab(PaneId.LEFT, idx) }) else null,
                                        inlineTelemetry = inlineTelemetry,
                                        showInlineInfoToggle = preferences.featureInlineTelemetryEnabled,
                                        onToggleInlineInfo = { key, node, isDrive, total, free ->
                                            viewModel.toggleInlineInfo(PaneId.LEFT, key, node, isDrive, total, free)
                                        },
                                        onCopyTelemetryText = copyTelemetryText,
                                        onNavigateHome = { viewModel.navigateHome(PaneId.LEFT) },
                                        rootGranted = rootAccessGranted,
                                        modifier = Modifier
                                            .weight(activeSplitRatio)
                                            .fillMaxWidth()
                                    )

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(activeDividerDp)
                                            .pointerHoverIcon(desktopSplitResizeCursor(false, context))
                                            .then(
                                                if (!isHingeSnapActive) {
                                                    Modifier.pointerInput(totalHeightPx) {
                                                        detectDragGestures(
                                                            onDrag = { change, dragAmount ->
                                                                change.consume()
                                                                liveRatio = (liveRatio + dragAmount.y / totalHeightPx).coerceIn(0.32f, 0.68f)
                                                            },
                                                            onDragEnd = { viewModel.updateSplitRatio(liveRatio) }
                                                        )
                                                    }
                                                } else Modifier
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(if (isHingeSnapActive) 64.dp else 44.dp)
                                                .height(if (isHingeSnapActive) 4.dp else 3.dp)
                                                .clip(RoundedCornerShape(50))
                                                .background(
                                                    if (isHingeSnapActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                                    else MaterialTheme.colorScheme.outline
                                                )
                                        )
                                    }

                                    PaneView(
                                        state = rightPane,
                                        isActive = activePaneId == PaneId.RIGHT,
                                        isCompactSideBySide = false,
                                        onActivate = { viewModel.setActivePane(PaneId.RIGHT) },
                                        onNavigateUp = { viewModel.navigateUp(PaneId.RIGHT) },
                                        onSwipeBackFolder = { viewModel.navigateBackFolder(PaneId.RIGHT) },
                                        onBreadcrumbClick = { path, uri ->
                                            val segLabel = path.removeSuffix("!/").substringAfterLast('/').ifBlank { "/" }
                                            viewModel.loadDirectory(
                                                PaneId.RIGHT,
                                                path,
                                                uri,
                                                segLabel,
                                                rightPane.backend,
                                                rightPane.safTreeUri
                                            )
                                        },
                                        onOpenStorageSheet = { storageSheetPane = PaneId.RIGHT },
                                        onOpenSortSheet = { sortSheetPane = PaneId.RIGHT },
                                        onToggleSearch = { viewModel.toggleSearch(PaneId.RIGHT) },
                                        onSearchQueryChange = { viewModel.updateSearchQuery(PaneId.RIGHT, it) },
                                        onToggleGridView = { viewModel.toggleGridView(PaneId.RIGHT) },
                                        onCollapseAll = { viewModel.collapseAllInPane(PaneId.RIGHT) },
                                        onTreeRowClick = { viewModel.onTreeRowClicked(PaneId.RIGHT, it) },
                                        onTreeRowLongClick = { viewModel.onTreeRowLongClicked(PaneId.RIGHT, it) },
                                        onTreeRowLongClickAt = { r, ax, ay -> viewModel.onTreeRowLongClicked(PaneId.RIGHT, r, ax, ay) },
                                        onItemClick = { viewModel.onItemClicked(PaneId.RIGHT, it) },
                                        onItemLongClick = { viewModel.onItemLongPressed(PaneId.RIGHT, it) },
                                        onItemLongClickAt = { n, ax, ay -> viewModel.onItemLongPressed(PaneId.RIGHT, n, ax, ay) },
                                        onToggleSelect = { viewModel.toggleSelection(PaneId.RIGHT, it) },
                                        onRangeSelect = { viewModel.selectRange(PaneId.RIGHT, it) },
                                        onDropExternalUris = { uris -> viewModel.importUrisIntoPane(PaneId.RIGHT, uris) },
                                        onDropInternalNode = { srcPane, nodeId -> viewModel.transferDraggedNodeToPane(srcPane, nodeId, PaneId.RIGHT) },
                                        onPlayFolder = { viewModel.playFolderAudio(PaneId.RIGHT) },
                                        showPathBar = preferences.showPathBar,
                                        showPaneFooter = preferences.showPaneFooter,
                                        onDismissPinnedInfo = { viewModel.clearPinnedInfo(PaneId.RIGHT) },
                                        isBookmarked = preferences.featureBookmarksEnabled && bookmarks.any { it.path == rightPane.currentPath && it.backend == rightPane.backend },
                                        onToggleBookmark = if (preferences.featureBookmarksEnabled) ({ viewModel.togglePaneBookmark(PaneId.RIGHT) }) else null,
                                        onSelectTab = if (preferences.featureFolderTabsEnabled) ({ idx -> viewModel.switchPaneTab(PaneId.RIGHT, idx) }) else null,
                                        onAddTab = if (preferences.featureFolderTabsEnabled) ({ viewModel.addPaneTab(PaneId.RIGHT) }) else null,
                                        onCloseTab = if (preferences.featureFolderTabsEnabled) ({ idx -> viewModel.closePaneTab(PaneId.RIGHT, idx) }) else null,
                                        inlineTelemetry = inlineTelemetry,
                                        showInlineInfoToggle = preferences.featureInlineTelemetryEnabled,
                                        onToggleInlineInfo = { key, node, isDrive, total, free ->
                                            viewModel.toggleInlineInfo(PaneId.RIGHT, key, node, isDrive, total, free)
                                        },
                                        onCopyTelemetryText = copyTelemetryText,
                                        onNavigateHome = { viewModel.navigateHome(PaneId.RIGHT) },
                                        rootGranted = rootAccessGranted,
                                        modifier = Modifier
                                            .weight(1f - activeSplitRatio)
                                            .fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live Floating Now Playing Mini-Bar (controls background audio service directly!)
            val np = nowPlaying
            if (np != null && preferences.showMiniPlayerBar && viewerTarget == null && !showMusicLibrary && !showVideoLibrary) {
                val safeDur = np.durationMs.coerceAtLeast(1L)
                val progress = (np.positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (visualStyle.isGlassEnabled) visualStyle.chromeAlpha else 0.96f),
                    shape = RoundedCornerShape(14.dp),
                    tonalElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { viewModel.reopenNowPlaying() }
                        .testTag("main_mini_now_playing")
                ) {
                    Column {
                        LinearProgressIndicator(
                            progress = { progress },
                            color = ext.musicPlayerAccent,
                            trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth().height(2.dp)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = ext.musicPlayerAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = np.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = np.subtitle.ifBlank { np.playlistLabel.ifBlank { "Now Playing" } },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { AudioPlaybackController.skipPrevious() }) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(19.dp))
                            }
                            IconButton(onClick = { AudioPlaybackController.togglePlayPause() }) {
                                Icon(
                                    if (np.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (np.isPlaying) "Pause" else "Play",
                                    tint = ext.musicPlayerAccent
                                )
                            }
                            IconButton(onClick = { AudioPlaybackController.skipNext() }) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Next", modifier = Modifier.size(19.dp))
                            }
                            IconButton(onClick = { viewModel.stopAudioPlayback() }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Stop playback", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Adaptive Transfer Action Bar (optional minimalist mode hides this in favor of touch-and-hold gestures)
            AnimatedVisibility(visible = !preferences.hideBottomActionBar) {
                val singleSelectedNode = if (activePane.selectedIds.size == 1) {
                    viewModel.selectedNodes(activePaneId).firstOrNull()
                } else {
                    null
                }
                val canViewEditAsText = singleSelectedNode != null &&
                    !singleSelectedNode.isDirectory &&
                    com.example.data.FileClassifier.isExtensionlessOrUnpopularExtension(
                        singleSelectedNode.name,
                        singleSelectedNode.extension
                    )
                TransferActionBar(
                    activePaneId = activePaneId,
                    selectedCount = activePane.selectedIds.size,
                    operatingMode = operatingMode,
                    preferences = preferences,
                    appShortcuts = appHubCallbacks,
                    clipboardCount = clipboard?.nodes?.size ?: 0,
                    onCopyToOpposite = { viewModel.transferSelectedToOpposite(move = false) },
                    onMoveToOpposite = { viewModel.transferSelectedToOpposite(move = true) },
                    onPaste = { viewModel.pasteClipboardIntoPane(activePaneId) },
                    onZipToOpposite = { activeDialog = ActiveDialog.ZIP_NAME },
                    onRename = { activeDialog = ActiveDialog.RENAME },
                    onDelete = {
                        if (preferences.confirmDelete) activeDialog = ActiveDialog.DELETE
                        else viewModel.deleteSelected()
                    },
                    onInfo = { viewModel.inspectSelectedProperties() },
                    onEditTags = {
                        val selectedAudio = viewModel.selectedNodes(activePaneId).filter { it.category == FileCategory.AUDIO }
                        if (selectedAudio.size >= 2) {
                            batchMetadataTargets = selectedAudio
                        } else {
                            viewModel.openMetadataEditorForSelected()
                        }
                    },
                    onShare = { viewModel.selectedNodes(activePaneId).firstOrNull()?.let(viewModel::shareNode) },
                    onNewFolder = { activeDialog = ActiveDialog.NEW_FOLDER },
                    onNewFile = { activeDialog = ActiveDialog.NEW_FILE },
                    onImportMedia = { showMediaImportBrowser = true },
                    onSelectAll = { viewModel.selectAll(activePaneId) },
                    onSwapPanes = { viewModel.swapPanes() },
                    onOpenAddons = { viewModel.openAddonManager() },
                    onOpenThemeStudio = { viewModel.openThemeStudio() },
                    onPlayFolder = { viewModel.playFolderAudio(activePaneId) },
                    onOpenCreateMenu = { activeDialog = ActiveDialog.CREATE_UNIFIED },
                    onOpenDiskMap = { viewModel.openDiskMap(activePaneId) },
                    onOpenAdvancedSearch = { viewModel.openAdvancedSearch() },
                    onOpenDuplicateFinder = { viewModel.openDuplicateFinder() },
                    onOpenHexEditor = { viewModel.selectedNodes(activePaneId).firstOrNull()?.let(viewModel::openHexEditor) },
                    showViewEditAsText = canViewEditAsText,
                    onViewEditAsText = {
                        singleSelectedNode?.let { viewModel.openNodeAs(activePaneId, it, OpenAsMode.TEXT_CODE) }
                    },
                    onClearSelection = { viewModel.clearSelection(activePaneId) }
                )
            }
        }

        // Snackbar Host floating cleanly above bottom toolbar and navigation bars
        val dynamicSnackbarBottomPad = (if (preferences.hideBottomActionBar) 16.dp else 78.dp) +
            (if (nowPlaying != null && preferences.showMiniPlayerBar && viewerTarget == null) 60.dp else 0.dp)
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = dynamicSnackbarBottomPad, start = 12.dp, end = 12.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                shape = RoundedCornerShape(12.dp)
            )
        }

        // Full-Screen Multimedia Overlays
        when (val target = viewerTarget) {
            is ViewerTarget.ImageGallery -> ImageGalleryViewer(
                items = target.items,
                initialIndex = target.initialIndex,
                onMaterialize = viewModel::materializeForViewer,
                onShare = viewModel::shareNode,
                onOpenWith = viewModel::openWithExternal,
                onInspectInfo = viewModel::inspectProperties,
                onEditMetadata = { viewModel.openMetadataEditor(it, false) },
                onCopyToOpposite = { node ->
                    viewModel.selectSingleNode(activePaneId, node.id)
                    viewModel.transferSelectedToOpposite(move = false)
                },
                onMoveToOpposite = { node ->
                    viewModel.selectSingleNode(activePaneId, node.id)
                    viewModel.transferSelectedToOpposite(move = true)
                },
                onRename = { node ->
                    viewModel.dismissViewer()
                    viewModel.selectSingleNode(activePaneId, node.id)
                    activeDialog = ActiveDialog.RENAME
                },
                onDelete = { node ->
                    viewModel.dismissViewer()
                    viewModel.selectSingleNode(activePaneId, node.id)
                    if (preferences.confirmDelete) activeDialog = ActiveDialog.DELETE
                    else viewModel.deleteSelected()
                },
                onClose = viewModel::dismissViewer
            )
            is ViewerTarget.VideoPlayer -> EnhancedVideoPlayerViewer(
                node = target.node,
                playlist = target.playlist,
                initialIndex = target.initialIndex,
                siblingSubtitlesProvider = viewModel.mediaMetadata::findSiblingSubtitles,
                clipsExportDir = viewModel.mediaMetadata.clipsExportDir,
                subtitleScale = preferences.subtitleFontScale,
                subtitleBgStyle = preferences.subtitleBgStyle,
                subtitleTextColor = preferences.subtitleTextColor,
                keepScreenOnPref = preferences.keepVideoScreenOn,
                isInPipMode = inPipMode,
                favoriteIds = favoriteIds,
                videoPlaylists = videoPlaylists,
                onSubtitleScaleChange = viewModel::saveSubtitleScale,
                onSubtitleBgStyleChange = viewModel::setSubtitleBgStyle,
                onSubtitleTextColorChange = viewModel::setSubtitleTextColor,
                onGetResumePosition = viewModel::getVideoResumePosition,
                onSaveResumePosition = viewModel::saveVideoPosition,
                onToggleFavorite = viewModel::toggleFavorite,
                onAddNodesToPlaylist = viewModel::addNodesToPlaylist,
                onCreatePlaylist = { name, nodes -> viewModel.createPlaylist(name, MediaPlaylistKind.VIDEO, nodes) },
                onEnterPip = { w, h -> hostActivity?.enterVideoPipMode(w, h) },
                onEditMetadata = { viewModel.openMetadataEditor(it, false) },
                onClipExported = viewModel::onClipExported,
                onShareFile = viewModel::shareFile,
                onMaterialize = viewModel::materializeForViewer,
                onShare = viewModel::shareNode,
                onClose = viewModel::dismissViewer
            )
            is ViewerTarget.AudioPlayer -> EnhancedAudioPlayerViewer(
                preferences = preferences,
                favoriteIds = favoriteIds,
                playlists = audioPlaylists,
                onSaveEq = viewModel::saveEqSettings,
                onSaveCrossfade = viewModel::saveCrossfadeSeconds,
                onToggleOffline = viewModel::toggleTrackOffline,
                onToggleFavorite = viewModel::toggleFavorite,
                onAddNodesToPlaylist = viewModel::addNodesToPlaylist,
                onCreatePlaylist = { name, nodes -> viewModel.createPlaylist(name, MediaPlaylistKind.AUDIO, nodes) },
                onEditMetadata = { viewModel.openMetadataEditor(it, false) },
                onEditLyrics = { viewModel.openMetadataEditor(it, true) },
                onSaveLyricsFontSize = viewModel::saveLyricsFontSize,
                onShare = viewModel::shareNode,
                onStopAndClose = viewModel::stopAudioPlayback,
                onMinimize = viewModel::dismissViewer
            )
            is ViewerTarget.TextEditor -> TextCodeEditorViewer(
                node = target.node,
                initialContent = target.content,
                isReadOnly = target.isReadOnly,
                tabs = editorTabs,
                activeTabId = activeEditorTabId ?: target.node.id,
                onSelectTab = viewModel::switchEditorTab,
                onCloseTab = viewModel::closeEditorTab,
                onTabContentChange = viewModel::updateEditorTabContent,
                onToggleWordWrap = viewModel::toggleEditorTabWrap,
                onSave = { nodeToSave, text -> viewModel.saveTextFile(nodeToSave, text) },
                onShare = viewModel::shareNode,
                onClose = viewModel::dismissViewer,
                workspaceFiles = activePane.files,
                onOpenFileNode = viewModel::openFileInTextEditor,
                onOpenUri = viewModel::openUriInTextEditor,
                onCreateNewLanguageFile = { lang, customName ->
                    viewModel.createNewIdeFile(lang.defaultExt, lang.starterTemplate, customName)
                },
                onSwitchToHex = viewModel::openHexEditor
            )
            is ViewerTarget.HexEditor -> HexEditorViewer(
                node = target.node,
                isReadOnly = target.isReadOnly,
                onLoadBytes = viewModel::loadHexBytes,
                onSaveBytes = viewModel::saveHexBytes,
                onClose = viewModel::dismissViewer,
                workspaceFiles = activePane.files,
                onOpenFileNode = viewModel::openHexEditor,
                onOpenUri = viewModel::openUriInHexEditor,
                onSaveCopyToUri = viewModel::saveBytesToNewUri,
                onSwitchToTextEditor = viewModel::openFileInTextEditor
            )
            is ViewerTarget.PdfViewer -> PdfDocumentViewer(
                node = target.node,
                onMaterialize = viewModel::materializeForViewer,
                onShare = { viewModel.shareNode(target.node) },
                onClose = viewModel::dismissViewer
            )
            is ViewerTarget.EbookReader -> EbookReaderScreen(
                node = target.node,
                initialPage = target.initialPage,
                libraryEngine = viewModel.ebookLibraryEngine,
                readingEngine = viewModel.ebookReadingEngine,
                annotationEngine = viewModel.ebookAnnotationEngine,
                intelligenceEngine = viewModel.ebookIntelligenceEngine,
                onNotify = viewModel::notifyMessage,
                onClose = viewModel::dismissViewer
            )
            is ViewerTarget.ArchiveInspector -> ArchiveStudioSheet(
                node = target.node,
                entries = target.entries,
                details = target.details,
                activePassword = target.password,
                oppositeLabel = viewModel.getOppositePane().currentLabel,
                isBusy = archiveBusy,
                onUnlockWithPassword = { pwd -> viewModel.reloadArchiveInspector(target.node, pwd) },
                onExtractAll = { viewModel.extractArchiveSelection(target.node, null, target.password) },
                onExtractSelected = { sel -> viewModel.extractArchiveSelection(target.node, sel, target.password) },
                onAddFromOpposite = { sub -> viewModel.addOppositeSelectionToArchive(target.node, sub, target.password) },
                onDeleteEntries = { names -> viewModel.deleteEntriesFromArchive(target.node, names, target.password) },
                onRenameEntry = { oldN, newN -> viewModel.renameEntryInArchive(target.node, oldN, newN, target.password) },
                onCreateFolder = { folder -> viewModel.createFolderInsideArchive(target.node, folder, target.password) },
                onVerify = { viewModel.verifyArchiveIntegrity(target.node, target.password) },
                onRepair = { viewModel.repairDamagedArchive(target.node, target.password) },
                onConvert = { opts -> viewModel.convertArchiveToFormat(target.node, opts, target.password) },
                onDismiss = viewModel::dismissViewer
            )
            is ViewerTarget.PropertiesSheet -> FilePropertiesSheet(
                info = target.info,
                rootEnabled = rootActive,
                oppositeDirPath = viewModel.getOppositePane().currentPath,
                onApplyChmod = { mode, rec -> viewModel.applyChmod(target.info.node, mode, rec) },
                onApplyChown = { ownerGrp, rec -> viewModel.applyChown(target.info.node, ownerGrp, rec) },
                onApplySelinux = { seCtx, rec -> viewModel.applySelinuxContext(target.info.node, seCtx, rec) },
                onCreateSymlink = { dir, linkName -> viewModel.createSymlinkForNode(target.info.node, dir, linkName) },
                onOpenHexEditor = viewModel::openHexEditor,
                onOpenAsArchive = { viewModel.openNodeAs(activePaneId, it, OpenAsMode.ARCHIVE) },
                onDismiss = viewModel::dismissViewer
            )
            null -> Unit
        }

        if (showDiskMap && viewerTarget == null) {
            DiskMapSheet(
                analysis = diskMapAnalysis,
                isLoading = diskMapLoading,
                statusText = diskMapStatus,
                onDrillDown = { path, label ->
                    viewModel.openDiskMap(activePaneId, overridePath = path, overrideLabel = label)
                },
                onNavigateParent = { parentPath, label ->
                    viewModel.openDiskMap(activePaneId, overridePath = parentPath, overrideLabel = label)
                },
                onRefresh = { viewModel.openDiskMap(activePaneId) },
                onOpenInPane = { node -> viewModel.navigateAndSelectNode(activePaneId, node) },
                onHexEdit = { node ->
                    viewModel.closeDiskMap()
                    viewModel.openHexEditor(node)
                },
                onInspectNode = viewModel::inspectProperties,
                onClose = viewModel::closeDiskMap
            )
        }

        if (showAdvancedSearch && viewerTarget == null) {
            AdvancedSearchSheet(
                scopeLabel = activePane.currentLabel,
                scopePath = activePane.currentPath,
                isRunning = advSearchRunning,
                progress = advSearchProgress,
                results = advSearchResults,
                onRunSearch = { criteria -> viewModel.runAdvancedSearch(activePaneId, criteria) },
                onCancel = viewModel::cancelAdvancedSearch,
                onOpenResult = { node ->
                    viewModel.closeAdvancedSearch()
                    viewModel.onItemClicked(activePaneId, node)
                },
                onLocateInPane = { node -> viewModel.navigateAndSelectNode(activePaneId, node) },
                onHexEdit = { node ->
                    viewModel.closeAdvancedSearch()
                    viewModel.openHexEditor(node)
                },
                onInspectNode = viewModel::inspectProperties,
                onClose = viewModel::closeAdvancedSearch
            )
        }

        if (showDuplicateFinder && viewerTarget == null) {
            DuplicateFinderSheet(
                scopeLabel = activePane.currentLabel,
                scopePath = activePane.currentPath,
                isRunning = dupRunning,
                progress = dupProgress,
                report = dupReport,
                selectedPaths = dupSelectedPaths,
                onStartScan = { minSize -> viewModel.startDuplicateScan(activePaneId, minSize) },
                onCancelScan = viewModel::cancelDuplicateScan,
                onSelectPreset = viewModel::selectDuplicatePreset,
                onTogglePath = viewModel::toggleDuplicatePath,
                onQuarantineSelected = { viewModel.applyDuplicateFix(deletePermanently = false) },
                onDeleteSelected = { viewModel.applyDuplicateFix(deletePermanently = true) },
                onClose = viewModel::closeDuplicateFinder
            )
        }

        if (showMusicLibrary && viewerTarget == null) {
            MusicLibraryOverlay(
                tracks = musicTracks,
                playlists = audioPlaylists,
                videoPlaylists = videoPlaylists,
                favoriteIds = favoriteIds,
                nowPlaying = nowPlaying,
                isLoading = musicLoading,
                sortBy = musicSortBy,
                ascending = musicAscending,
                offlineOnly = musicOfflineOnly,
                onChangeSort = viewModel::updateMusicSort,
                onToggleOfflineOnly = viewModel::toggleMusicOfflineOnly,
                onRefresh = viewModel::scanMusicLibrary,
                onPlayTrack = viewModel::playFromMusicLibrary,
                onPlayNext = viewModel::playNextFromMusicLibrary,
                onAddToQueue = viewModel::addToQueueFromMusicLibrary,
                onOpenRemoteConnections = {
                    viewModel.closeMusicLibrary()
                    viewModel.openRemoteSheet()
                },
                onPlayVideoPlaylist = viewModel::playVideoPlaylist,
                onOpenNowPlaying = viewModel::reopenNowPlaying,
                onTogglePlayPause = { AudioPlaybackController.togglePlayPause() },
                onSkipNext = { AudioPlaybackController.skipNext() },
                onSkipPrevious = { AudioPlaybackController.skipPrevious() },
                onStopPlayback = viewModel::stopAudioPlayback,
                onToggleFavorite = viewModel::toggleFavorite,
                onCreatePlaylist = { name, nodes -> viewModel.createPlaylist(name, MediaPlaylistKind.AUDIO, nodes) },
                onCreateVideoPlaylist = { name, nodes -> viewModel.createPlaylist(name, MediaPlaylistKind.VIDEO, nodes) },
                onRenamePlaylist = viewModel::renamePlaylist,
                onDeletePlaylist = viewModel::deletePlaylist,
                onAddNodesToPlaylist = viewModel::addNodesToPlaylist,
                onRemoveFromPlaylist = viewModel::removeFromPlaylist,
                onMoveInPlaylist = viewModel::moveInPlaylist,
                onExportPlaylistM3u8 = viewModel::exportPlaylistM3u8,
                onEditTags = viewModel::openMetadataEditor,
                onClose = viewModel::closeMusicLibrary
            )
        }

        if (showVideoLibrary && viewerTarget == null && !showMusicLibrary) {
            VideoLibraryOverlay(
                videos = videoItems,
                videoPlaylists = videoPlaylists,
                favoriteIds = favoriteIds,
                isLoading = videoLoading,
                onRefresh = viewModel::scanVideoLibrary,
                onPlayVideos = viewModel::playFromVideoLibrary,
                onPlayVideoPlaylist = viewModel::playVideoPlaylist,
                onToggleFavorite = viewModel::toggleFavorite,
                onAddNodesToPlaylist = viewModel::addNodesToPlaylist,
                onCreateVideoPlaylist = { name, nodes -> viewModel.createPlaylist(name, MediaPlaylistKind.VIDEO, nodes) },
                onDeletePlaylist = viewModel::deletePlaylist,
                onClose = viewModel::closeVideoLibrary
            )
        }

        if (showDocumentsLibrary && viewerTarget == null && !showMusicLibrary && !showVideoLibrary) {
            DocumentsLibraryOverlay(
                libraryEngine = viewModel.ebookLibraryEngine,
                readingEngine = viewModel.ebookReadingEngine,
                annotationEngine = viewModel.ebookAnnotationEngine,
                syncEngine = viewModel.ebookSyncEngine,
                onOpenBook = { book, page -> viewModel.openBookRecordInReader(book, page) },
                onNotify = viewModel::notifyMessage,
                onClose = viewModel::closeDocumentsLibrary
            )
        }

        incomingShareRequest?.let { req ->
            NativeShareChooserDialog(
                request = req,
                onSelectMode = { mode -> viewModel.executeShareAction(req, mode) },
                onDismiss = viewModel::dismissIncomingShareRequest
            )
        }

        incomingProcessText?.let { pt ->
            ProcessTextLookupDialog(
                request = pt,
                intelligenceEngine = viewModel.ebookIntelligenceEngine,
                onSaveAsNote = viewModel::saveProcessTextAsNote,
                onDismiss = viewModel::dismissIncomingProcessText
            )
        }

        if (systemFilePickerMode) {
            com.example.ui.components.PaneVaultFileBrowserDialog(
                mode = com.example.ui.components.PaneVaultBrowserMode.OPEN_FILE,
                title = "Choose File to Return",
                onFilesSelected = { nodes ->
                    val node = nodes.firstOrNull()
                    viewModel.clearSystemFilePickerMode()
                    val act = context as? android.app.Activity
                    if (act != null && node != null) {
                        val file = java.io.File(node.path)
                        val returnUri = if (file.exists()) {
                            runCatching {
                                androidx.core.content.FileProvider.getUriForFile(
                                    act,
                                    "${act.packageName}.fileprovider",
                                    file
                                )
                            }.getOrNull() ?: node.uri
                        } else node.uri
                        if (returnUri != null) {
                            val resultIntent = android.content.Intent().apply {
                                data = returnUri
                                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            act.setResult(android.app.Activity.RESULT_OK, resultIntent)
                            act.finish()
                        } else {
                            viewModel.notifyMessage("Unable to share selected file URI", isError = true)
                        }
                    }
                },
                onDismiss = {
                    viewModel.clearSystemFilePickerMode()
                    (context as? android.app.Activity)?.setResult(android.app.Activity.RESULT_CANCELED)
                }
            )
        }

        if (showAddonManager && viewerTarget == null && !showMusicLibrary && !showVideoLibrary && !showDocumentsLibrary) {
            AddonManagerOverlay(
                addons = addons,
                selectedNodes = viewModel.selectedNodes(activePaneId),
                activePaneLabel = activePane.currentLabel,
                oppositePaneLabel = viewModel.getOppositePane().currentLabel,
                addonMatchesSelection = viewModel.addonExecutor::actionMatchesSelection,
                readmeText = remember(showAddonManager) { viewModel.getAddonsReadmeText() },
                onImportPackage = { showAddonImportBrowser = true },
                onCreateStarterTemplate = viewModel::createAddonTemplate,
                onOpenAddonsFolder = viewModel::openAddonsFolder,
                onToggleEnabled = viewModel::toggleAddonEnabled,
                onUninstall = viewModel::uninstallAddon,
                onRunAction = viewModel::requestRunAddonAction,
                onClose = viewModel::closeAddonManager
            )
        }

        if (showThemeStudio && viewerTarget == null && !showMusicLibrary && !showVideoLibrary && !showAddonManager) {
            ThemeStudioOverlay(
                currentThemeMode = preferences.themeMode,
                activeCustomThemeId = preferences.activeCustomThemeId,
                activeUiFontId = preferences.activeUiFontId,
                activeMonoFontId = preferences.activeMonoFontId,
                installedThemes = installedThemes,
                installedFonts = installedFonts,
                resolveFontFamily = viewModel.fontRepository::resolveFontFamily,
                onSelectBuiltInMode = viewModel::setThemeMode,
                onApplyCustomTheme = viewModel::applyCustomTheme,
                onSaveAndApplyTheme = viewModel::saveAndApplyCustomTheme,
                onExportThemeToWorkspace = viewModel::exportThemeToWorkspace,
                onExportThemeWithPicker = { spec ->
                    pendingExportTheme = spec
                    showThemeExportBrowser = true
                },
                onShareTheme = viewModel::shareTheme,
                onImportTheme = { showThemeImportBrowser = true },
                onDeleteTheme = viewModel::deleteCustomTheme,
                onPickBackgroundImage = { themeIdHint, onReady ->
                    pendingWallpaperCallback = themeIdHint to onReady
                    showWallpaperBrowser = true
                },
                onImportFont = { showFontImportBrowser = true },
                onSelectUiFont = viewModel::setActiveUiFont,
                onSelectMonoFont = viewModel::setActiveMonoFont,
                onDeleteFont = viewModel::deleteInstalledFont,
                onOpenThemesFolder = viewModel::openThemesFolder,
                onOpenFontsFolder = viewModel::openFontsFolder,
                onClose = viewModel::closeThemeStudio
            )
        }

        if (showSettingsSheet && viewerTarget == null && !showMusicLibrary && !showVideoLibrary && !showAddonManager && !showThemeStudio) {
            Windows11SettingsOverlay(
                preferences = preferences,
                rootStatus = rootStatus,
                allFilesAccessGranted = allFilesAccessGranted,
                storageLocations = locations,
                addonCount = addons.size,
                customThemeCount = installedThemes.size,
                activeThemeName = activeCustomTheme?.name
                    ?: preferences.themeMode.name.lowercase().replaceFirstChar { it.uppercase() },
                installedAppsCount = installedApps.size,
                onSetTheme = viewModel::setThemeMode,
                onSetUiFontScale = viewModel::setUiFontScale,
                onSetFileListFontScale = viewModel::setFileListFontScale,
                onSetLayout = viewModel::setLayoutMode,
                onToggleHideBottomBar = viewModel::setHideBottomActionBar,
                onToggleShowTopQuickActions = viewModel::setShowTopQuickActions,
                onToggleShowMiniPlayerBar = viewModel::setShowMiniPlayerBar,
                onToggleShowPaneFooter = viewModel::setShowPaneFooter,
                onToggleShowPathBar = viewModel::setShowPathBar,
                onToggleShowFuturisticHud = viewModel::setShowFuturisticHud,
                onToggleKeepVideoScreenOn = viewModel::setKeepVideoScreenOn,
                onToggleAutoBackgroundMediaScan = viewModel::setAutoBackgroundMediaScan,
                onToggleShowVideoLauncherShortcut = viewModel::setShowVideoLauncherShortcut,
                onToggleShowMusicLauncherShortcut = viewModel::setShowMusicLauncherShortcut,
                onToggleShowValhallaLauncherShortcut = viewModel::setShowValhallaLauncherShortcut,
                onToggleShowSpFlashLauncherShortcut = viewModel::setShowSpFlashLauncherShortcut,
                onToggleShowImagerLauncherShortcut = viewModel::setShowImagerLauncherShortcut,
                onToggleShowSimulationTestKits = viewModel::setShowSimulationTestKits,
                onSetPromptAdminFullName = viewModel::setPromptAdminFullName,
                onToggleHidden = viewModel::setShowHiddenFiles,
                onToggleConfirmDelete = viewModel::setConfirmDelete,
                onToggleRoot = viewModel::toggleRootMode,
                onOpenThemeStudio = {
                    showSettingsSheet = false
                    viewModel.openThemeStudio()
                },
                onOpenAddons = {
                    showSettingsSheet = false
                    viewModel.openAddonManager()
                },
                onOpenMusicLibrary = {
                    showSettingsSheet = false
                    viewModel.openMusicLibrary()
                },
                onOpenVideoLibrary = {
                    showSettingsSheet = false
                    viewModel.openVideoLibrary()
                },
                onOpenAppManager = {
                    showSettingsSheet = false
                    viewModel.openAppManager()
                },
                onSetDefaultVideoPlayer = {
                    showSettingsSheet = false
                    runCatching {
                        val sampleFile = java.io.File(context.cacheDir, "sample_video.mp4")
                        if (!sampleFile.exists()) sampleFile.writeBytes(ByteArray(32))
                        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", sampleFile)
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "video/*")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(Intent.createChooser(intent, "Choose PaneVault -> tap 'Always' to set as Default Video Player"))
                    }.recoverCatching {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK })
                        }.recoverCatching {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.parse("package:${context.packageName}")
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            })
                        }
                    }
                },
                onSetDefaultMusicPlayer = {
                    showSettingsSheet = false
                    runCatching {
                        val sampleFile = java.io.File(context.cacheDir, "sample_audio.mp3")
                        if (!sampleFile.exists()) sampleFile.writeBytes(ByteArray(32))
                        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", sampleFile)
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "audio/*")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(Intent.createChooser(intent, "Choose PaneVault -> tap 'Always' to set as Default Music Player"))
                    }.recoverCatching {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK })
                        }.recoverCatching {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.parse("package:${context.packageName}")
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            })
                        }
                    }
                },
                onOpenDefaultApps = {
                    showSettingsSheet = false
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        })
                    }.recoverCatching {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.parse("package:${context.packageName}")
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        context.startActivity(intent)
                    }
                },
                onOpenSystemDisplaySettings = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS)) }
                },
                onOpenSystemSoundSettings = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
                },
                onOpenSystemStorageSettings = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) }
                },
                onRequestAllFilesAccess = { requestFullStorageAccess() },
                onMountAndroidDataSaf = {
                    showSettingsSheet = false
                    mountBrowserInitialPath = "/storage/emulated/0/Android/data"
                    showFolderMountBrowser = true
                },
                onSetFeatureEnabled = viewModel::setFeatureEnabled,
                onSetAllFeaturesEnabled = viewModel::setAllFeaturesEnabled,
                onApplyCoreOnlyFeatures = viewModel::applyCoreOnlyFeatures,
                onSetEqEnabled = viewModel::setEqEnabled,
                onOpenIntroTour = {
                    showSettingsSheet = false
                    introTourIsFirstLaunch = false
                    showIntroTour = true
                },
                onClose = { showSettingsSheet = false }
            )
        }
        }
    }

    // Modal Bottom Sheets
    storageSheetPane?.let { paneId ->
        StorageLocationsSheet(
            paneId = paneId,
            locations = locations,
            rootGranted = rootAccessGranted,
            expandedLocationIds = expandedStorageLocationIds,
            inlineTelemetry = inlineTelemetry,
            showInlineInfoToggle = preferences.featureInlineTelemetryEnabled,
            onToggleLocationInfo = viewModel::toggleStorageLocationInfo,
            onCopyTelemetryText = copyTelemetryText,
            onSelectLocation = { loc -> viewModel.navigateToLocation(paneId, loc) },
            onRemoveBookmark = viewModel::removeSafBookmark,
            onMountSafFolder = {
                viewModel.setActivePane(paneId)
                mountBrowserInitialPath = null
                showFolderMountBrowser = true
            },
            onImportMedia = {
                viewModel.setActivePane(paneId)
                showMediaImportBrowser = true
            },
            onImportDocs = {
                viewModel.setActivePane(paneId)
                showDocsImportBrowser = true
            },
            onSyncOpposite = { viewModel.syncOppositeToActive() },
            onDismiss = { storageSheetPane = null }
        )
    }

    sortSheetPane?.let { paneId ->
        val pState = if (paneId == PaneId.LEFT) leftPane else rightPane
        SortAndViewSheet(
            paneId = paneId,
            currentSortBy = pState.sortBy,
            currentOrder = pState.sortOrder,
            viewMode = pState.viewMode,
            onApplySort = { by, order -> viewModel.updateSort(paneId, by, order) },
            onSetViewMode = { mode -> viewModel.setViewMode(paneId, mode) },
            onToggleSearch = { viewModel.toggleSearch(paneId) },
            onDismiss = { sortSheetPane = null }
        )
    }

    contextMenuTarget?.let { req ->
        val cmPaneId = req.paneId
        val cmNode = req.node
        val oppPane = if (cmPaneId == PaneId.LEFT) rightPane else leftPane
        ItemContextMenuSheet(
            paneId = cmPaneId,
            node = cmNode,
            anchorX = req.anchorX,
            anchorY = req.anchorY,
            oppositeLabel = oppPane.currentLabel,
            clipboard = clipboard,
            rootActive = rootActive,
            operatingMode = operatingMode,
            onOpen = { viewModel.openNodeFromContextMenu(cmPaneId, cmNode) },
            onViewAs = { mode -> viewModel.openNodeAs(cmPaneId, cmNode, mode) },
            onHexEdit = { viewModel.openHexEditor(cmNode) },
            onInfoInOppositePane = { viewModel.displayInfoInOppositePane(cmPaneId, cmNode) },
            onFullProperties = { viewModel.inspectProperties(cmNode) },
            onCopyToOpposite = {
                viewModel.selectSingleNode(cmPaneId, cmNode.id)
                viewModel.transferSelectedToOpposite(move = false)
            },
            onMoveToOpposite = {
                viewModel.selectSingleNode(cmPaneId, cmNode.id)
                viewModel.transferSelectedToOpposite(move = true)
            },
            onCut = { viewModel.setClipboard(cmPaneId, listOf(cmNode), isCut = true) },
            onCopy = { viewModel.setClipboard(cmPaneId, listOf(cmNode), isCut = false) },
            onPasteHere = { viewModel.pasteClipboardIntoPane(cmPaneId) },
            onRename = {
                viewModel.selectSingleNode(cmPaneId, cmNode.id)
                activeDialog = ActiveDialog.RENAME
            },
            onDelete = {
                viewModel.selectSingleNode(cmPaneId, cmNode.id)
                if (preferences.confirmDelete) activeDialog = ActiveDialog.DELETE
                else viewModel.deleteSelected()
            },
            onCreateNewItem = { activeDialog = ActiveDialog.CREATE_UNIFIED },
            onCreateFolderQuick = { activeDialog = ActiveDialog.NEW_FOLDER },
            onCreateFileQuick = { activeDialog = ActiveDialog.NEW_FILE },
            onCreateArchive = {
                viewModel.selectSingleNode(cmPaneId, cmNode.id)
                activeDialog = ActiveDialog.ZIP_NAME
            },
            onBrowseArchiveAsFolder = { viewModel.openNodeAs(cmPaneId, cmNode, OpenAsMode.ARCHIVE) },
            onInspectArchive = { viewModel.openArchiveInspector(cmNode) },
            onExtractHere = { viewModel.extractArchiveHere(cmPaneId, cmNode) },
            onExtractToOpposite = { viewModel.extractArchiveToOpposite(cmNode) },
            onInspectPackage = { viewModel.inspectPackageNode(cmNode) },
            onEditTags = { viewModel.openMetadataEditor(cmNode, false) },
            onEditLyrics = { viewModel.openMetadataEditor(cmNode, true) },
            onPlayFolderAudio = { viewModel.playFolderAudio(cmPaneId, cmNode) },
            onAddToPlaylist = { showAddPlaylistNode = cmNode },
            onToggleMultiSelect = { viewModel.toggleSelection(cmPaneId, cmNode.id) },
            onOpenDiskMap = { viewModel.openDiskMap(cmPaneId) },
            onOpenAdvancedSearch = { viewModel.openAdvancedSearch() },
            onOpenDuplicateFinder = { viewModel.openDuplicateFinder() },
            onOpenWith = { viewModel.openWithExternal(cmNode) },
            onShare = { viewModel.shareNode(cmNode) },
            onOpenWorkstation = {
                workstationInitialFile = java.io.File(cmNode.path)
                workstationInitialTab = null
                showWorkstationStudio = true
            },
            onOpenGitClient = {
                val target = java.io.File(cmNode.path)
                gitClientDir = if (target.isDirectory) target else (target.parentFile ?: viewModel.repository.workspaceDir)
            },
            onOpenSqlite = {
                sqliteTargetFile = java.io.File(cmNode.path)
            },
            onOpenLogcat = {
                logcatTargetState = true to java.io.File(cmNode.path)
            },
            onOpenDexSmali = {
                dexTargetFile = java.io.File(cmNode.path)
            },
            onOpenApkSigner = {
                apkSignerTargetFile = java.io.File(cmNode.path)
            },
            onOpenSmaliEditor = {
                smaliTargetFile = java.io.File(cmNode.path)
            },
            onDismiss = viewModel::dismissContextMenu
        )
    }

    if (showAppManager) {
        AppManagerSheet(
            apps = installedApps,
            isLoading = appsLoading,
            rootEnabled = rootActive,
            activePaneLabel = activePane.currentLabel,
            onRefresh = viewModel::refreshInstalledApps,
            onExportApp = viewModel::exportInstalledAppToActivePane,
            onOpenAppInfo = { viewModel.openSystemAppInfo(it.packageName) },
            onUninstallApp = { viewModel.requestUninstallApp(it.packageName) },
            onClearCacheRoot = viewModel::clearAppCacheRoot,
            onClearDataRoot = viewModel::clearAppDataRoot,
            onDismiss = viewModel::closeAppManager
        )
    }

    inspectingPackage?.let { result ->
        PackageInspectorSheet(
            result = result,
            oppositePaneLabel = viewModel.getOppositePane().currentLabel,
            onExtractBundle = { toOpposite ->
                val node = viewModel.repository.fileNodeFromLocal(result.file)
                viewModel.dismissPackageInspector()
                if (toOpposite) viewModel.extractArchiveToOpposite(node)
                else viewModel.extractArchiveHere(activePaneId, node)
            },
            onPrepareSplitBundle = { onReady ->
                viewModel.prepareSplitBundle(
                    result = result,
                    onReady = onReady,
                    onError = { /* error snackbar emitted by ViewModel */ }
                )
            },
            onOpenExtractedApk = { apkFile -> viewModel.openApkExternally(apkFile) },
            onInspectArchiveEntries = {
                val node = viewModel.repository.fileNodeFromLocal(result.file)
                viewModel.dismissPackageInspector()
                viewModel.openNodeAs(activePaneId, node, OpenAsMode.ARCHIVE)
            },
            onOpenWithAndroid = { viewModel.openApkExternally(result.file) },
            onOpenInstalledAppInfo = { pkg -> viewModel.openSystemAppInfo(pkg) },
            onShare = { viewModel.shareFile(result.file) },
            onDismiss = viewModel::dismissPackageInspector
        )
    }

    showAddPlaylistNode?.let { mediaNode ->
        val isVideo = mediaNode.category == FileCategory.VIDEO
        val kind = if (isVideo) MediaPlaylistKind.VIDEO else MediaPlaylistKind.AUDIO
        AddToPlaylistSheet(
            title = "Add \"${mediaNode.name}\" to Playlist",
            playlists = if (isVideo) videoPlaylists else audioPlaylists,
            onSelectPlaylist = { pl ->
                viewModel.addNodesToPlaylist(pl.id, listOf(mediaNode))
                showAddPlaylistNode = null
            },
            onCreateNew = { name ->
                viewModel.createPlaylist(name, kind, listOf(mediaNode))
                showAddPlaylistNode = null
            },
            onDismiss = { showAddPlaylistNode = null }
        )
    }

    editingMetadata?.let { (node, data) ->
        MetadataEditorSheet(
            node = node,
            initial = data,
            initialLyricsMode = editingMetadataLyricsMode,
            onPlayAudioForSync = { audioNode ->
                viewModel.playFromMusicLibrary(listOf(audioNode), 0, false, "Lyrics Studio")
            },
            onReplaceArtwork = { uri -> viewModel.replaceMediaArtwork(node, uri) },
            onSave = { updated -> viewModel.saveEditedMetadata(node, updated) },
            onDismiss = viewModel::dismissMetadataEditor
        )
    }

    pendingAddonInput?.let { (pkg, action) ->
        AddonInputDialog(
            pkg = pkg,
            action = action,
            onSubmit = { inputs -> viewModel.executeAddonAction(pkg, action, inputs) },
            onDismiss = viewModel::dismissAddonInput
        )
    }

    addonResult?.let { result ->
        AddonResultDialog(
            result = result,
            onSaveText = viewModel::saveAddonTextOutput,
            onApplyRename = viewModel::applyBatchRename,
            onDismiss = viewModel::dismissAddonResult
        )
    }

    // Action Dialogs
    when (activeDialog) {
        ActiveDialog.NEW_FOLDER -> TextInputDialog(
            title = "New Folder",
            label = "Folder name",
            confirmLabel = "Create",
            onConfirm = {
                viewModel.createFolder(it)
                activeDialog = ActiveDialog.NONE
            },
            onDismiss = { activeDialog = ActiveDialog.NONE }
        )
        ActiveDialog.NEW_FILE -> TextInputDialog(
            title = "New File",
            label = "File name (e.g. notes.md)",
            initialValue = "untitled.txt",
            confirmLabel = "Create",
            onConfirm = {
                viewModel.createFile(it)
                activeDialog = ActiveDialog.NONE
            },
            onDismiss = { activeDialog = ActiveDialog.NONE }
        )
        ActiveDialog.CREATE_UNIFIED -> CreateItemDialog(
            targetLocationLabel = activePane.currentLabel,
            initialKind = CreateItemKind.FOLDER,
            onCreateFolder = {
                viewModel.createFolder(it)
                activeDialog = ActiveDialog.NONE
            },
            onCreateFile = {
                viewModel.createFile(it)
                activeDialog = ActiveDialog.NONE
            },
            onCreateArchive = { name, format ->
                viewModel.createNewArchive(name, format)
                activeDialog = ActiveDialog.NONE
            },
            onDismiss = { activeDialog = ActiveDialog.NONE }
        )
        ActiveDialog.RENAME -> {
            val currentName = viewModel.selectedNodes(activePaneId).firstOrNull()?.name.orEmpty()
            TextInputDialog(
                title = "Rename Item",
                label = "New name",
                initialValue = currentName,
                confirmLabel = "Rename",
                onConfirm = {
                    viewModel.renameSelected(it)
                    activeDialog = ActiveDialog.NONE
                },
                onDismiss = { activeDialog = ActiveDialog.NONE }
            )
        }
        ActiveDialog.ZIP_NAME -> {
            val selectedItems = viewModel.selectedNodes(activePaneId)
            CreateArchiveStudioDialog(
                selectedCount = selectedItems.size,
                firstItemName = selectedItems.firstOrNull()?.name.orEmpty(),
                oppositeLabel = viewModel.getOppositePane().currentLabel,
                onCreate = { opts ->
                    viewModel.createArchiveAdvanced(opts)
                    activeDialog = ActiveDialog.NONE
                },
                onDismiss = { activeDialog = ActiveDialog.NONE }
            )
        }
        ActiveDialog.DELETE -> {
            val items = viewModel.selectedNodes(activePaneId)
            val canTrash = preferences.featureRecycleBinEnabled &&
                items.isNotEmpty() &&
                items.all { it.backend == com.example.data.BackendType.LOCAL && !it.isVirtualArchiveEntry }
            ConfirmDeleteDialog(
                count = items.size,
                firstName = items.firstOrNull()?.name.orEmpty(),
                canMoveToTrash = canTrash,
                onMoveToTrash = {
                    viewModel.deleteSelected(moveToTrash = true)
                    activeDialog = ActiveDialog.NONE
                },
                onConfirm = {
                    viewModel.deleteSelected(moveToTrash = false)
                    activeDialog = ActiveDialog.NONE
                },
                onDismiss = { activeDialog = ActiveDialog.NONE }
            )
        }
        ActiveDialog.NONE -> Unit
    }

    archiveIntegrityReport?.let { report ->
        val currentArchive = (viewerTarget as? ViewerTarget.ArchiveInspector)
        ArchiveIntegrityReportDialog(
            report = report,
            onRepairNow = {
                currentArchive?.let { viewModel.repairDamagedArchive(it.node, it.password) }
            },
            onDismiss = viewModel::dismissArchiveIntegrityReport
        )
    }

    archiveRepairReport?.let { report ->
        ArchiveRepairReportDialog(
            report = report,
            onDismiss = viewModel::dismissArchiveRepairReport
        )
    }

    transferProgress?.let { progress ->
        if (progressDialogHidden) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 12.dp, end = 12.dp, bottom = 84.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                BackgroundProgressPill(
                    progress = progress,
                    onRestore = viewModel::showProgressDialog,
                    onTogglePause = viewModel::togglePauseTransfer,
                    onCancel = viewModel::cancelActiveTransfer
                )
            }
        } else {
            TransferProgressDialog(
                progress = progress,
                onHide = viewModel::hideProgressDialog,
                onTogglePause = viewModel::togglePauseTransfer,
                onCancel = viewModel::cancelActiveTransfer
            )
        }
    }

    if (showShortcutsDialog) {
        DesktopShortcutsDialog(onDismiss = { showShortcutsDialog = false })
    }

    if (showRecycleBin) {
        RecycleBinSheet(
            items = recycleBinItems,
            onRestore = viewModel::restoreFromRecycleBin,
            onDeleteForever = viewModel::deleteRecycleBinItemForever,
            onEmptyTrash = viewModel::emptyRecycleBin,
            onClose = viewModel::closeRecycleBin
        )
    }

    if (showOperationCenter) {
        OperationCenterSheet(
            jobs = operationJobs,
            logs = operationLogs,
            onTogglePauseJob = viewModel::toggleQueueJobPause,
            onCancelJob = viewModel::cancelQueueJob,
            onClearFinishedJobs = viewModel::clearFinishedQueueJobs,
            onClearLogs = viewModel::clearOperationLogs,
            onNotify = { viewModel.notifyMessage(it) },
            onClose = viewModel::closeOperationCenter,
            onSetLoggingEnabled = viewModel::setLoggingEnabled,
            onSetLoggingPersistToFile = viewModel::setLoggingPersistToFile,
            onSetLoggingMinLevel = viewModel::setLoggingMinLevel,
            onSetLoggingMaxFileSizeKb = viewModel::setLoggingMaxFileSizeKb,
            onSetLoggingCaptureStackTraces = viewModel::setLoggingCaptureStackTraces,
            onSetLoggingCaptureCrashes = viewModel::setLoggingCaptureCrashes,
            onToggleLoggingPaused = viewModel::toggleLoggingPaused,
            onAddLogMarker = viewModel::addLogMarker,
            onRotateSessionLog = viewModel::rotateSessionLog,
            onExportActivityLog = { minLvl, cat, q ->
                viewModel.exportActivityLogToText(filter = minLvl, categoryFilter = cat, searchQuery = q)
            },
            onExportMergedLogs = { viewModel.exportMergedLogsToText() },
            onDeleteLogFile = { file, done -> viewModel.deleteActivityLogFile(file, done) },
            onDeleteAllLogFiles = { done -> viewModel.deleteAllActivityLogs(done) }
        )
    }

    if (showRemoteSheet) {
        val selectedNodes = viewModel.selectedNodes(activePaneId)
        RemoteConnectionsSheet(
            profiles = remoteProfiles,
            activePaneLabel = activePane.currentLabel,
            activePaneFiles = activePane.files,
            selectedPaneNodes = selectedNodes,
            getPassword = viewModel::getRemoteSessionPassword,
            getSshPrivateKey = viewModel::getRemoteSshPrivateKey,
            hasSavedLogin = viewModel::hasRemoteSavedLogin,
            onSaveProfile = viewModel::saveRemoteProfile,
            onUpdateSshFingerprint = viewModel::updateRemoteSshFingerprint,
            onTouchConnected = viewModel::touchRemoteProfileConnected,
            onSignOutProfile = viewModel::signOutRemoteProfile,
            onDeleteProfile = viewModel::deleteRemoteProfile,
            onUploadNodes = viewModel::uploadNodesToRemote,
            onUploadUris = viewModel::uploadUrisToRemote,
            onCheckDownloadConflict = viewModel::checkRemoteDownloadConflictInActivePane,
            onDownloadToActivePane = viewModel::downloadRemoteEntryToActivePane,
            onDownloadAndOpen = viewModel::downloadRemoteEntryAndOpen,
            onNotify = viewModel::notifyMessage,
            onClose = viewModel::closeRemoteSheet
        )
    }

    if (showCommandPalette && operatingMode.allowsCommandPalette() && preferences.featureCommandPaletteEnabled) {
        val paletteActions = remember(activePaneId, activePane.currentLabel, bookmarks, recycleBinItems.size, operationJobs, remoteProfiles.size, preferences, operatingMode) {
            buildList {
                if (preferences.featureRecycleBinEnabled) {
                    add(CommandAction("recycle_bin", "Open Recycle Bin", "Storage", "${recycleBinItems.size} item(s)", icon = Icons.Rounded.DeleteOutline) { viewModel.openRecycleBin() })
                }
                if (operatingMode.allowsOperationCenter() && preferences.featureOperationQueueEnabled) {
                    add(CommandAction("ops_center", "Operation Queue & Diagnostics", "System", "${operationJobs.count { it.isActive }} active job(s)", icon = Icons.Rounded.History) { viewModel.openOperationCenter() })
                }
                if (operatingMode.allowsRemoteDrives() && preferences.featureRemoteStorageEnabled) {
                    add(CommandAction("remote", "Remote & Cloud Drives", "Network", "${remoteProfiles.size} saved drive(s)", icon = Icons.Rounded.Cloud) { viewModel.openRemoteSheet() })
                }
                if (preferences.featureFolderTabsEnabled) {
                    add(CommandAction("new_tab", "New Folder Tab in Active Pane", "Tabs", activePane.currentLabel, icon = Icons.Rounded.Tab) { viewModel.addPaneTab(activePaneId) })
                }
                if (preferences.featureBookmarksEnabled) {
                    add(CommandAction("bookmark", "Pin / Unpin Current Folder", "Bookmarks", activePane.currentLabel, icon = Icons.Rounded.Bookmark) { viewModel.togglePaneBookmark(activePaneId) })
                }
                if (operatingMode.allowsDiskMap() && preferences.featureDiskMapEnabled) {
                    add(CommandAction("disk_map", "Disk Map Analyzer", "Tools", activePane.currentLabel, icon = Icons.Rounded.PieChart) { viewModel.openDiskMap(activePaneId) })
                }
                if (operatingMode.allowsAdvancedSearch() && preferences.featureAdvancedSearchEnabled) {
                    add(CommandAction("adv_search", "Advanced Search", "Tools", "Filter by size, date, extension", "Ctrl+F", icon = Icons.Rounded.ManageSearch) { viewModel.openAdvancedSearch() })
                }
                if (operatingMode.allowsDuplicateFinder() && preferences.featureDuplicateFinderEnabled) {
                    add(CommandAction("dup_finder", "Duplicate Finder & Fixer", "Tools", activePane.currentLabel, icon = Icons.Rounded.FilterNone) { viewModel.openDuplicateFinder() })
                }
                if (preferences.featureThemeStudioEnabled) {
                    add(CommandAction("theme_studio", "Theme Studio", "Appearance", "Customize colors, glass, fonts", icon = Icons.Rounded.Palette) { viewModel.openThemeStudio() })
                }
                if (preferences.featureMusicLibraryEnabled) {
                    add(CommandAction("music", "Music Library", "Media", "Browse & play audio", icon = Icons.Rounded.LibraryMusic) { viewModel.openMusicLibrary() })
                }
                if (preferences.featureVideoLibraryEnabled) {
                    add(CommandAction("video", "Video Library", "Media", "Browse & play video", icon = Icons.Rounded.VideoLibrary) { viewModel.openVideoLibrary() })
                }
                if (operatingMode.allowsAppManager() && preferences.featureAppManagerEnabled) {
                    add(CommandAction("apps", "App & Package Manager", "System", "Inspect, export APKs", icon = Icons.Rounded.Android) { viewModel.openAppManager() })
                }
                if (operatingMode.allowsAddons() && preferences.featureAddonsEnabled) {
                    add(CommandAction("addons", "Add-ons Manager", "Tools", "Extend workspace tools", icon = Icons.Rounded.Extension) { viewModel.openAddonManager() })
                }
                if (operatingMode.allowsWorkstationHub()) {
                    add(CommandAction("workstation_studio", "Developer Workstation Studio", "Dev", "Git, DEX/Smali, SQLite, Logcat", icon = Icons.Rounded.DeveloperMode) {
                        workstationInitialFile = null
                        workstationInitialTab = WorkstationStudioTab.GIT
                        showWorkstationStudio = true
                    })
                }
                if (operatingMode.allowsGit()) {
                    add(CommandAction("git_client", "Git Client", "Dev", activePane.currentLabel, icon = Icons.Rounded.AccountTree) {
                        val dir = activePane.currentPath.takeIf { it.isNotBlank() }?.let { java.io.File(it) } ?: viewModel.repository.workspaceDir
                        gitClientDir = if (dir.isDirectory) dir else viewModel.repository.workspaceDir
                    })
                }
                if (operatingMode.allowsLogcat()) {
                    add(CommandAction("logcat_viewer", "Live Logcat & Issue Finder", "Dev", "Highlight errors & detect issues", icon = Icons.Rounded.BugReport) {
                        logcatTargetState = true to null
                    })
                }
                if (operatingMode.allowsDexSmali()) {
                    add(CommandAction("dex_smali_studio", "DEX Decompiler & Recompiler", "Dev", "Inspect & edit DEX / APK bytecode", icon = Icons.Rounded.Android) {
                        val sel = viewModel.selectedNodes(activePaneId).firstOrNull()?.let { java.io.File(it.path) }
                        if (sel != null && (sel.extension.equals("apk", true) || sel.extension.equals("dex", true))) {
                            dexTargetFile = sel
                        } else {
                            workstationInitialFile = sel
                            workstationInitialTab = WorkstationStudioTab.DEX_SMALI
                            showWorkstationStudio = true
                        }
                    })
                }
                if (operatingMode.allowsApkSigner()) {
                    add(CommandAction("apk_signer", "APK Signer & Verifier", "Dev", "Sign v1/v2/v3, generate keystore, verify", icon = Icons.Rounded.Security) {
                        val sel = viewModel.selectedNodes(activePaneId).firstOrNull()?.let { java.io.File(it.path) }
                        if (sel != null && sel.extension.equals("apk", true)) {
                            apkSignerTargetFile = sel
                        } else {
                            workstationInitialFile = sel
                            workstationInitialTab = WorkstationStudioTab.APK_SIGNER
                            showWorkstationStudio = true
                        }
                    })
                }
                if (operatingMode.allowsSmaliEditor()) {
                    add(CommandAction("smali_editor", "Smali Bytecode Editor", "Dev", "Syntax check, outline & opcodes", icon = Icons.Rounded.Code) {
                        val sel = viewModel.selectedNodes(activePaneId).firstOrNull()?.let { java.io.File(it.path) }
                        if (sel != null && sel.extension.equals("smali", true)) {
                            smaliTargetFile = sel
                        } else {
                            workstationInitialFile = sel
                            workstationInitialTab = WorkstationStudioTab.SMALI_EDITOR
                            showWorkstationStudio = true
                        }
                    })
                }
                if (operatingMode.allowsSqlite()) {
                    add(CommandAction("sqlite_browser", "SQLite Browser & Editor", "Dev", "Browse tables & run SQL", icon = Icons.Rounded.Storage) {
                        val sel = viewModel.selectedNodes(activePaneId).firstOrNull()?.let { java.io.File(it.path) }
                        if (sel != null && (sel.extension.equals("db", true) || sel.extension.equals("sqlite", true) || sel.extension.equals("sqlite3", true))) {
                            sqliteTargetFile = sel
                        } else {
                            workstationInitialFile = sel
                            workstationInitialTab = WorkstationStudioTab.DATABASE
                            showWorkstationStudio = true
                        }
                    })
                }
                if (preferences.featureDualPaneEnabled) {
                    add(CommandAction("layout", "Cycle Layout Mode", "View", "Split vertical / horizontal / single", "F9", icon = Icons.Rounded.ViewColumn) { viewModel.cycleLayoutMode() })
                }
                add(CommandAction("settings", "Settings", "System", "Preferences & permissions", "F10", icon = Icons.Rounded.Settings) { showSettingsSheet = true })
                add(CommandAction("intro_tour", "Interactive App Tour & Strengths", "Help", "Guided walkthrough & capabilities", icon = Icons.Rounded.RocketLaunch) {
                    introTourIsFirstLaunch = false
                    showIntroTour = true
                })
                add(CommandAction("play_store_update", "Check for Updates (Play Store)", "System", "App or account-free web link", icon = Icons.Rounded.SystemUpdate) { PlayStoreHelper.openPlayStorePage(context) })
                if (operatingMode.allowsShortcuts() && preferences.featureDesktopShortcutsEnabled) {
                    add(CommandAction("shortcuts", "Keyboard Shortcuts", "Help", "Desktop keybindings", "F1", icon = Icons.Rounded.Keyboard) { showShortcutsDialog = true })
                }
                if (preferences.featureBookmarksEnabled) {
                    bookmarks.take(8).forEach { bm ->
                        add(CommandAction("bm_${bm.id}", "Go to ${bm.label}", "Bookmark", bm.path, icon = Icons.Rounded.FolderSpecial) { viewModel.openBookmarkInPane(activePaneId, bm) })
                    }
                }
            }
        }
        CommandPaletteOverlay(
            actions = paletteActions,
            onDismiss = viewModel::closeCommandPalette
        )
    }

    if (showIntroTour) {
        IntroductoryTourDialog(
            initialMode = operatingMode,
            initialLayout = preferences.layoutMode,
            onSetMode = viewModel::setOperatingMode,
            onSetLayout = viewModel::setLayoutMode,
            onFinishTour = {
                showIntroTour = false
                introTourIsFirstLaunch = false
                viewModel.setHasCompletedIntroTour(true)
            },
            onSkipTour = {
                val wasFirstLaunch = introTourIsFirstLaunch
                showIntroTour = false
                introTourIsFirstLaunch = false
                if (wasFirstLaunch) {
                    viewModel.setOperatingMode(PaneVaultMode.EVERYDAY)
                }
                viewModel.setHasCompletedIntroTour(true)
            }
        )
    }

    // Non-intrusive floating Selection Basket notification
    if (viewerTarget == null && !showMusicLibrary && !showVideoLibrary && !showBasketSheet && !showSettingsSheet && !showAppsHub && !showWorkstationStudio) {
        val baseClearance = if (preferences.hideBottomActionBar) 16.dp else 82.dp
        val miniBarClearance = if (nowPlaying != null && preferences.showMiniPlayerBar) 58.dp else 0.dp
        val progressClearance = if (transferProgress != null && progressDialogHidden) 68.dp else 0.dp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = baseClearance + miniBarClearance + progressClearance),
            contentAlignment = Alignment.BottomCenter
        ) {
            FloatingBasketNotification(
                onOpenBasket = { showBasketSheet = true }
            )
        }
    }

    if (showBasketSheet) {
        SelectionBasketSheet(
            onDismiss = { showBasketSheet = false },
            onPerformBatchCopy = { files ->
                showBasketSheet = false
                viewModel.transferBasketFiles(files, move = false)
            },
            onPerformBatchMove = { files ->
                showBasketSheet = false
                viewModel.transferBasketFiles(files, move = true)
            },
            onPerformBatchDelete = { files ->
                showBasketSheet = false
                viewModel.deleteBasketFiles(files)
            },
            onPerformBatchZip = { files ->
                showBasketSheet = false
                viewModel.zipBasketFiles(files)
            },
            onPerformBatchRename = { files ->
                showBasketSheet = false
                viewModel.notifyMessage("Opening ${files.size} basket item(s) — select files in pane for regex rename")
            },
            onComparePair = { fileA, fileB ->
                showBasketSheet = false
                comparePairFiles = fileA to fileB
            }
        )
    }

    comparePairFiles?.let { (fileA, fileB) ->
        val isText = remember(fileA.path, fileB.path) {
            val catA = FileClassifier.classifyExtension(fileA.extension)
            val catB = FileClassifier.classifyExtension(fileB.extension)
            catA == FileCategory.TEXT_CODE || catB == FileCategory.TEXT_CODE
        }
        if (isText) {
            TextDiffViewerSheet(
                fileA = fileA,
                fileB = fileB,
                onDismiss = { comparePairFiles = null },
                onSaveMerged = { merged ->
                    runCatching {
                        val out = java.io.File(fileA.parentFile, "merged_${fileA.name}")
                        out.writeText(merged)
                        viewModel.refreshBoth()
                        viewModel.notifyMessage("Saved merged file: ${out.name}")
                    }.onFailure { err ->
                        viewModel.notifyMessage(err.message ?: "Failed to save merged file")
                    }
                    comparePairFiles = null
                }
            )
        } else {
            BinaryDiffViewerSheet(
                fileA = fileA,
                fileB = fileB,
                onDismiss = { comparePairFiles = null }
            )
        }
    }

    if (showWorkstationStudio) {
        val wsDir = activePane.currentPath.takeIf { it.isNotBlank() }?.let { java.io.File(it) }
            ?.takeIf { it.isDirectory }
            ?: viewModel.repository.workspaceDir
        WorkstationStudioHub(
            initialDir = wsDir,
            initialFile = workstationInitialFile,
            initialTab = workstationInitialTab,
            rootEnabled = rootActive,
            onRefreshFiles = viewModel::refreshBoth,
            onNotify = viewModel::notifyMessage,
            onDismiss = { showWorkstationStudio = false }
        )
    }

    gitClientDir?.let { dir ->
        GitClientSheet(
            directory = dir,
            embedded = false,
            onRefreshFiles = viewModel::refreshBoth,
            onDismiss = { gitClientDir = null }
        )
    }

    sqliteTargetFile?.let { dbFile ->
        SqliteDatabaseBrowserSheet(
            file = dbFile,
            embedded = false,
            onDismiss = { sqliteTargetFile = null }
        )
    }

    logcatTargetState?.let { (_, logFile) ->
        LogcatViewerSheet(
            file = logFile,
            useRoot = rootActive,
            embedded = false,
            onRefreshFiles = viewModel::refreshBoth,
            onDismiss = { logcatTargetState = null }
        )
    }

    dexTargetFile?.let { dexOrApk ->
        DexSmaliStudioSheet(
            file = dexOrApk,
            embedded = false,
            onRefreshFiles = viewModel::refreshBoth,
            onDismiss = { dexTargetFile = null }
        )
    }

    apkSignerTargetFile?.let { apkFile ->
        val defaultDir = apkFile.parentFile ?: viewModel.repository.workspaceDir
        ApkSignerSheet(
            initialApk = apkFile,
            defaultDir = defaultDir,
            embedded = false,
            onRefreshFiles = viewModel::refreshBoth,
            onDismiss = { apkSignerTargetFile = null }
        )
    }

    batchMetadataTargets?.let { tracks ->
        BatchMetadataEditorSheet(
            trackCount = tracks.size,
            onApply = { artist, album, albumArtist, composer, discNumber, genre, year, mood, comment ->
                viewModel.batchUpdateMediaMetadata(
                    nodes = tracks,
                    artist = artist,
                    album = album,
                    albumArtist = albumArtist,
                    composer = composer,
                    discNumber = discNumber,
                    genre = genre,
                    year = year,
                    mood = mood,
                    comment = comment
                )
                batchMetadataTargets = null
            },
            onDismiss = { batchMetadataTargets = null }
        )
    }

    smaliTargetFile?.let { smaliFile ->
        val content = remember(smaliFile) {
            runCatching { smaliFile.readText() }.getOrElse { "" }
        }
        SmaliEditorSheet(
            title = smaliFile.name,
            initialContent = content,
            targetFile = smaliFile,
            onSaveToFile = { updated ->
                runCatching {
                    smaliFile.writeText(updated)
                    viewModel.refreshBoth()
                    viewModel.notifyMessage("Saved ${smaliFile.name}")
                }.onFailure { err ->
                    viewModel.notifyMessage(err.message ?: "Failed to save ${smaliFile.name}")
                }
            },
            onDismiss = { smaliTargetFile = null }
        )
    }

    if (showAppsHub) {
        PaneVaultAppsSheet(
            preferences = preferences,
            operatingMode = operatingMode,
            rootGranted = rootActive,
            musicCount = musicTracks.size,
            videoCount = videoItems.size,
            recycleBinCount = recycleBinItems.size,
            basketCount = basketItems.size,
            callbacks = appHubCallbacks,
            onDismiss = { showAppsHub = false }
        )
    }

    if (showIdeChooser) {
        val candidate = remember(activePane.selectedIds, activePane.files) {
            viewModel.selectedNodes(activePaneId).firstOrNull { !it.isDirectory }
                ?: activePane.files.firstOrNull { !it.isDirectory }
        }
        IdeModeChooserSheet(
            selectedCandidate = candidate,
            paneFiles = activePane.files,
            paneLabel = activePane.currentLabel,
            onOpenInTextIde = viewModel::openFileInTextEditor,
            onOpenUriInTextIde = viewModel::openUriInTextEditor,
            onCreateNewLanguageFile = { lang, customName ->
                viewModel.createNewIdeFile(lang.defaultExt, lang.starterTemplate, customName)
            },
            onOpenInHexEditor = viewModel::openHexEditor,
            onOpenUriInHexEditor = viewModel::openUriInHexEditor,
            onDismiss = { showIdeChooser = false }
        )
    }

    if (showModeSelector) {
        OperatingModeSelectorSheet(
            onSelectMode = viewModel::setOperatingMode,
            onDismiss = { showModeSelector = false }
        )
    }

    paneCompareResult?.let { cmp ->
        PaneComparisonSheet(
            leftLabel = leftPane.currentLabel,
            rightLabel = rightPane.currentLabel,
            comparison = cmp,
            onClose = { paneCompareResult = null }
        )
    }

    if (showBatchRenameSheet) {
        val sel = viewModel.selectedNodes(activePaneId)
        BatchRenameSheet(
            selectedNodes = sel,
            onApplyBatchRename = { pairs ->
                val preview = pairs.map { (node, newName) ->
                    com.example.data.addons.RenamePreviewItem(
                        nodeId = node.id,
                        oldName = node.name,
                        newName = newName,
                        path = node.path
                    )
                }
                viewModel.applyBatchRename(preview)
                showBatchRenameSheet = false
            },
            onClose = { showBatchRenameSheet = false }
        )
    }

    // Built-in self-sufficient PaneVault file & folder browser dialogs
    if (showFolderMountBrowser) {
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.PICK_FOLDER,
            title = "Open or Pin Folder",
            subtitle = "Browse PaneVault storage directly",
            initialFolderPath = mountBrowserInitialPath,
            onFolderSelected = { dirPath, dirUri, dirBackend ->
                showFolderMountBrowser = false
                if (dirUri != null && dirBackend == com.example.data.BackendType.SAF) {
                    viewModel.onSafFolderMounted(dirUri)
                } else {
                    val loc = com.example.data.StorageLocation(
                        id = "pv_picked:${dirPath.hashCode()}",
                        label = java.io.File(dirPath).name.ifBlank { "Folder" },
                        subtitle = dirPath,
                        path = dirPath,
                        backend = dirBackend
                    )
                    viewModel.navigateToLocation(activePaneId, loc)
                }
            },
            onDismiss = { showFolderMountBrowser = false }
        )
    }

    if (showMediaImportBrowser) {
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.OPEN_MULTIPLE_FILES,
            title = "Import Photos & Videos",
            subtitle = "Select media from PaneVault storage",
            extensionFilter = listOf("jpg", "jpeg", "png", "webp", "gif", "heic", "mp4", "mkv", "mov", "webm", "avi"),
            filterLabel = "Media",
            onFilesSelected = { nodes ->
                showMediaImportBrowser = false
                if (nodes.isNotEmpty()) {
                    mainScope.launch {
                        val uris = nodes.mapNotNull { resolvePaneVaultNodeToUri(context, it) }
                        if (uris.isNotEmpty()) viewModel.importUrisIntoActivePane(uris)
                    }
                }
            },
            onDismiss = { showMediaImportBrowser = false }
        )
    }

    if (showDocsImportBrowser) {
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.OPEN_MULTIPLE_FILES,
            title = "Import Documents & Files",
            subtitle = "Select files from PaneVault storage",
            onFilesSelected = { nodes ->
                showDocsImportBrowser = false
                if (nodes.isNotEmpty()) {
                    mainScope.launch {
                        val uris = nodes.mapNotNull { resolvePaneVaultNodeToUri(context, it) }
                        if (uris.isNotEmpty()) viewModel.importUrisIntoActivePane(uris)
                    }
                }
            },
            onDismiss = { showDocsImportBrowser = false }
        )
    }

    if (showAddonImportBrowser) {
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.OPEN_FILE,
            title = "Import Add-on Package",
            subtitle = "Choose a .pvaddon, .zip, or .json package",
            extensionFilter = listOf("pvaddon", "zip", "json"),
            filterLabel = "Add-ons",
            onFilesSelected = { nodes ->
                showAddonImportBrowser = false
                val picked = nodes.firstOrNull() ?: return@PaneVaultFileBrowserDialog
                mainScope.launch {
                    resolvePaneVaultNodeToUri(context, picked)?.let(viewModel::installAddonFromUri)
                }
            },
            onDismiss = { showAddonImportBrowser = false }
        )
    }

    if (showThemeImportBrowser) {
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.OPEN_FILE,
            title = "Import Theme File",
            subtitle = "Choose a .pvtheme or .json theme",
            extensionFilter = listOf("pvtheme", "json"),
            filterLabel = "Themes",
            onFilesSelected = { nodes ->
                showThemeImportBrowser = false
                val picked = nodes.firstOrNull() ?: return@PaneVaultFileBrowserDialog
                mainScope.launch {
                    resolvePaneVaultNodeToUri(context, picked)?.let(viewModel::importThemeFromUri)
                }
            },
            onDismiss = { showThemeImportBrowser = false }
        )
    }

    if (showThemeExportBrowser) {
        val spec = pendingExportTheme
        val defaultName = spec?.let { "${viewModel.themeRepository.slugifyFileName(it.name)}.pvtheme" } ?: "theme.pvtheme"
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.SAVE_AS,
            title = "Export Theme File",
            subtitle = "Save directly inside PaneVault storage",
            defaultSaveFileName = defaultName,
            onSaveTargetSelected = { dirPath, dirUri, dirBackend, fileName ->
                showThemeExportBrowser = false
                val exportSpec = pendingExportTheme
                pendingExportTheme = null
                if (exportSpec != null) {
                    mainScope.launch {
                        val json = viewModel.themeRepository.buildPortableJson(exportSpec)
                        writeBytesToPaneVaultTarget(
                            context = context,
                            dirPath = dirPath,
                            dirUri = dirUri,
                            dirBackend = dirBackend,
                            fileName = fileName,
                            bytes = json.toByteArray(Charsets.UTF_8),
                            mimeType = "application/json"
                        ).fold(
                            onSuccess = { saved -> viewModel.notifyMessage("Exported theme to $saved") },
                            onFailure = { err -> viewModel.notifyMessage(err.message ?: "Theme export failed") }
                        )
                    }
                }
            },
            onDismiss = {
                showThemeExportBrowser = false
                pendingExportTheme = null
            }
        )
    }

    if (showFontImportBrowser) {
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.OPEN_FILE,
            title = "Import Custom Font",
            subtitle = "Choose a .ttf or .otf font file",
            extensionFilter = listOf("ttf", "otf"),
            filterLabel = "Fonts",
            onFilesSelected = { nodes ->
                showFontImportBrowser = false
                val picked = nodes.firstOrNull() ?: return@PaneVaultFileBrowserDialog
                mainScope.launch {
                    resolvePaneVaultNodeToUri(context, picked)?.let(viewModel::installFontFromUri)
                }
            },
            onDismiss = { showFontImportBrowser = false }
        )
    }

    if (showWallpaperBrowser) {
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.OPEN_FILE,
            title = "Choose Theme Wallpaper",
            subtitle = "Pick an image from PaneVault storage",
            extensionFilter = listOf("jpg", "jpeg", "png", "webp"),
            filterLabel = "Images",
            onFilesSelected = { nodes ->
                showWallpaperBrowser = false
                val cb = pendingWallpaperCallback
                pendingWallpaperCallback = null
                val picked = nodes.firstOrNull() ?: return@PaneVaultFileBrowserDialog
                if (cb != null) {
                    mainScope.launch {
                        resolvePaneVaultNodeToUri(context, picked)?.let { uri ->
                            viewModel.importWallpaperForTheme(uri, cb.first, cb.second)
                        }
                    }
                }
            },
            onDismiss = {
                showWallpaperBrowser = false
                pendingWallpaperCallback = null
            }
        )
    }
}

@Composable
private fun HudMetricChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String
) {
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    val badgeAccent = LocalPaneVaultColors.current.badgeAccent
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(12.dp), tint = badgeAccent)
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun HudActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlighted: Boolean = false,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1
            )
        }
    }
}
