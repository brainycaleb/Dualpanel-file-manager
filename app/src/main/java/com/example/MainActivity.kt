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
        }.getOrNull().orEmpty().ifBlank { "9.0" }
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
            val amoledBlack = activeCustomTheme == null && preferences.themeMode == ThemeMode.AMOLED
            val darkTheme = activeCustomTheme?.isDark ?: when (preferences.themeMode) {
                ThemeMode.DARK, ThemeMode.AMOLED -> true
                ThemeMode.LIGHT -> false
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

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        _inPipMode.value = isInPictureInPictureMode
        OperationLog.action("Video", "PiP mode changed", target = if (isInPictureInPictureMode) "ENTER" else "EXIT")
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW && intent.data != null) {
            OperationLog.action("Intent", "Incoming VIEW intent", target = intent.type ?: "unknown", detail = intent.data?.toString())
            viewModel.handleExternalMediaIntent(intent)
        }
    }

    companion object {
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
