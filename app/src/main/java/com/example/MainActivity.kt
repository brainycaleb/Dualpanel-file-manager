package com.example

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.Coil
import coil.ImageLoader
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.imageLoader
import coil.memory.MemoryCache
import com.example.data.ThemeMode
import com.example.data.ops.OperationLog
import com.example.ui.MainScreen
import com.example.ui.theme.PaneVaultTheme
import com.example.viewmodel.FileManagerViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

class MainActivity : ComponentActivity() {

    private val viewModel: FileManagerViewModel by viewModels()

    private val _inPipMode = MutableStateFlow(false)
    val inPipMode: StateFlow<Boolean> = _inPipMode.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val versionName = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrNull().orEmpty().ifBlank { BuildConfig.VERSION_NAME }
        OperationLog.init(this, versionName)
        OperationLog.action("Lifecycle", "MainActivity onCreate", detail = "hasSavedState=${savedInstanceState != null}")
        ensureLowRamCoilConfigured()
        enableEdgeToEdge()
        handleIncomingIntent(intent)
        setContent {
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()
            val activeCustomTheme by viewModel.activeCustomTheme.collectAsStateWithLifecycle()
            val installedFonts by viewModel.installedFonts.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val woodParchment = activeCustomTheme == null && preferences.themeMode == ThemeMode.WOOD_PARCHMENT
            val darkWood = activeCustomTheme == null && preferences.themeMode == ThemeMode.DARK_WOOD
            val amoledBlack = activeCustomTheme == null && preferences.themeMode == ThemeMode.AMOLED
            val darkTheme = activeCustomTheme?.isDark ?: when (preferences.themeMode) {
                ThemeMode.DARK, ThemeMode.AMOLED, ThemeMode.DARK_WOOD -> true
                ThemeMode.LIGHT, ThemeMode.WOOD_PARCHMENT -> false
                ThemeMode.SYSTEM -> systemDark
            }
            val effectiveUiFontId = preferences.activeUiFontId.ifBlank { activeCustomTheme?.uiFontId.orEmpty() }
            val effectiveMonoFontId = preferences.activeMonoFontId.ifBlank { activeCustomTheme?.monoFontId.orEmpty() }
            val uiFontFamily = androidx.compose.runtime.remember(effectiveUiFontId, installedFonts) {
                viewModel.fontRepository.resolveFontFamily(
                    effectiveUiFontId,
                    com.example.ui.theme.InterFontFamily
                )
            }
            val monoFontFamily = androidx.compose.runtime.remember(effectiveMonoFontId, installedFonts) {
                viewModel.fontRepository.resolveFontFamily(
                    effectiveMonoFontId,
                    com.example.ui.theme.JetBrainsMonoFontFamily
                )
            }

            // Keep status & navigation bar icon contrast crisp across theme switches
            LaunchedEffect(darkTheme) {
                val style = if (darkTheme) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            PaneVaultTheme(
                darkTheme = darkTheme,
                amoledBlack = amoledBlack,
                woodParchment = woodParchment,
                darkWood = darkWood,
                customTheme = activeCustomTheme,
                uiFontFamily = uiFontFamily,
                monoFontFamily = monoFontFamily,
                uiFontScale = preferences.uiFontScale,
                fileListFontScale = preferences.fileListFontScale
            ) {
                MainScreen(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        OperationLog.debug("Lifecycle", "MainActivity onResume")
    }

    override fun onPause() {
        OperationLog.debug("Lifecycle", "MainActivity onPause")
        super.onPause()
    }

    override fun onDestroy() {
        OperationLog.info("Lifecycle", "MainActivity onDestroy", detail = "isFinishing=$isFinishing")
        OperationLog.flushSync(400L)
        super.onDestroy()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        OperationLog.warn("Memory", "onTrimMemory", detail = "level=$level")
        viewModel.trimMemory(level)
        applicationContext.imageLoader.memoryCache?.trimMemory(level)
    }

    private fun ensureLowRamCoilConfigured() {
        if (coilConfigured) return
        coilConfigured = true
        val appCtx = applicationContext
        Coil.setImageLoader {
            ImageLoader.Builder(appCtx)
                .allowRgb565(true)
                .bitmapFactoryMaxParallelism(2)
                .memoryCache {
                    MemoryCache.Builder(appCtx)
                        .maxSizePercent(0.10)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(File(appCtx.cacheDir, "image_cache"))
                        .maxSizeBytes(32L * 1024L * 1024L)
                        .build()
                }
                .components {
                    add(VideoFrameDecoder.Factory())
                }
                .build()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                android.view.KeyEvent.KEYCODE_VOLUME_UP -> {
                    if (com.example.data.ebook.VolumeKeyDispatcher.dispatch(isVolumeUp = true)) return true
                }
                android.view.KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    if (com.example.data.ebook.VolumeKeyDispatcher.dispatch(isVolumeUp = false)) return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        _inPipMode.value = isInPictureInPictureMode
        OperationLog.action("Video", "PiP mode changed", target = if (isInPictureInPictureMode) "ENTER" else "EXIT")
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val comp = intent?.component?.className ?: ""
        val action = intent?.action ?: ""
        when {
            comp.endsWith("VideoPlayerLauncherAlias") -> viewModel.openVideoLibrary()
            comp.endsWith("MusicPlayerLauncherAlias") -> viewModel.openMusicLibrary()
            comp.endsWith("DocumentsLauncherAlias") -> viewModel.openDocumentsLibrary()
            comp.endsWith("ShareArchiveAlias") -> {
                OperationLog.action("Intent", "Share to Archive", target = intent?.type ?: "*/*")
                intent?.let { viewModel.handleIncomingShareIntent(it, com.example.data.IncomingShareMode.ARCHIVE) }
            }
            comp.endsWith("ShareSaveStorageAlias") -> {
                OperationLog.action("Intent", "Share to Storage", target = intent?.type ?: "*/*")
                intent?.let { viewModel.handleIncomingShareIntent(it, com.example.data.IncomingShareMode.SAVE_TO_STORAGE) }
            }
            comp.endsWith("ShareMusicAlias") -> {
                OperationLog.action("Intent", "Share to Music Player", target = intent?.type ?: "audio/*")
                intent?.let { viewModel.handleIncomingShareIntent(it, com.example.data.IncomingShareMode.MUSIC_PLAYER) }
            }
            comp.endsWith("ShareVideoAlias") -> {
                OperationLog.action("Intent", "Share to Video Player", target = intent?.type ?: "video/*")
                intent?.let { viewModel.handleIncomingShareIntent(it, com.example.data.IncomingShareMode.VIDEO_PLAYER) }
            }
            comp.endsWith("ShareDocumentsAlias") -> {
                OperationLog.action("Intent", "Share to Documents Reader", target = intent?.type ?: "*/*")
                intent?.let { viewModel.handleIncomingShareIntent(it, com.example.data.IncomingShareMode.DOCUMENTS_READER) }
            }
            action == Intent.ACTION_SEND || action == Intent.ACTION_SEND_MULTIPLE -> {
                OperationLog.action("Intent", "Incoming SHARE intent", target = intent?.type ?: "*/*")
                intent?.let { viewModel.handleIncomingShareIntent(it, com.example.data.IncomingShareMode.CHOOSER) }
            }
            action == Intent.ACTION_PROCESS_TEXT -> {
                OperationLog.action("Intent", "Incoming PROCESS_TEXT intent")
                intent?.let { viewModel.handleProcessTextIntent(it) }
            }
            action == Intent.ACTION_GET_CONTENT || action == Intent.ACTION_OPEN_DOCUMENT -> {
                OperationLog.action("Intent", "Incoming file picker intent", target = action)
                viewModel.enterSystemFilePickerMode()
            }
            intent?.hasExtra(EXTRA_NAVIGATE_PATH) == true -> {
                val targetPath = intent.getStringExtra(EXTRA_NAVIGATE_PATH).orEmpty()
                val targetLabel = intent.getStringExtra(EXTRA_NAVIGATE_LABEL).orEmpty().ifBlank { "Folder" }
                OperationLog.action("Intent", "Cross-module navigate", target = targetPath)
                viewModel.openPathInActivePane(targetPath, targetLabel)
            }
            intent?.hasExtra(EXTRA_OPEN_HEX_PATH) == true -> {
                val hexPath = intent.getStringExtra(EXTRA_OPEN_HEX_PATH).orEmpty()
                OperationLog.action("Intent", "Cross-module open hex", target = hexPath)
                viewModel.openFileInHexEditorByPath(hexPath)
            }
            (action == Intent.ACTION_VIEW || action == Intent.ACTION_EDIT) && intent?.data != null -> {
                OperationLog.action("Intent", "Incoming $action intent", target = intent.type ?: "unknown", detail = intent.data?.toString())
                viewModel.handleExternalMediaIntent(intent)
            }
        }
    }

    companion object {
        const val EXTRA_NAVIGATE_PATH = "com.example.NAVIGATE_PATH"
        const val EXTRA_NAVIGATE_LABEL = "com.example.NAVIGATE_LABEL"
        const val EXTRA_OPEN_HEX_PATH = "com.example.OPEN_HEX_PATH"

        @Volatile
        private var coilConfigured = false
    }

    fun enterVideoPipMode(aspectWidth: Int, aspectHeight: Int) {
        val safeW = aspectWidth.coerceAtLeast(1)
        val safeH = aspectHeight.coerceAtLeast(1)
        // Android clamps PiP aspect ratio to [1/2.39, 2.39]
        val ratioValue = (safeW.toFloat() / safeH.toFloat()).coerceIn(0.42f, 2.39f)
        val rational = Rational((ratioValue * 1000).toInt().coerceAtLeast(420), 1000)
        runCatching {
            enterPictureInPictureMode(
                PictureInPictureParams.Builder()
                    .setAspectRatio(rational)
                    .build()
            )
        }.onFailure { err ->
            OperationLog.error("Video", "Failed to enter PiP mode", err, detail = "aspect=${safeW}x$safeH")
        }
    }
}
