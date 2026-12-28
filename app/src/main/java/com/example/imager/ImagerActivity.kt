package com.example.imager

import android.content.Intent
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.OperatingModeManager
import com.example.data.PaneVaultMode
import com.example.data.PreferencesRepository
import com.example.imager.ui.ImagerScreen
import com.example.imager.ui.ImagerViewModel
import com.example.ui.theme.PaneVaultSyncedTheme
import kotlinx.coroutines.launch
import java.io.File

class ImagerActivity : ComponentActivity() {

    private val viewModel: ImagerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            PaneVaultSyncedTheme {
                val prefsRepo = remember { PreferencesRepository(applicationContext) }
                val prefs by prefsRepo.preferencesFlow.collectAsStateWithLifecycle(initialValue = null)
                val scope = rememberCoroutineScope()
                val mode = prefs?.operatingMode
                if (mode != null && !mode.allowsImager()) {
                    AlertDialog(
                        onDismissRequest = { finish() },
                        title = { Text("Workstation Mode Required") },
                        text = {
                            Text(
                                "All flashing and disk imaging tools in PaneVault (including Imager) are accessible only in Workstation Mode."
                            )
                        },
                        confirmButton = {
                            Button(onClick = {
                                scope.launch {
                                    val newMode = PaneVaultMode.WORKSTATION
                                    prefsRepo.setOperatingMode(newMode)
                                    OperatingModeManager.setMode(newMode)
                                    OperatingModeManager.syncValhallaLauncherVisibility(
                                        applicationContext,
                                        newMode,
                                        prefs?.showValhallaLauncherShortcut == true
                                    )
                                    OperatingModeManager.syncSpFlashLauncherVisibility(
                                        applicationContext,
                                        newMode,
                                        prefs?.showSpFlashLauncherShortcut == true
                                    )
                                    OperatingModeManager.syncImagerLauncherVisibility(
                                        applicationContext,
                                        newMode,
                                        prefs?.showImagerLauncherShortcut == true
                                    )
                                }
                            }) {
                                Text("Switch to Workstation Mode")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { finish() }) {
                                Text("Exit")
                            }
                        }
                    )
                } else {
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    ImagerScreen(
                        state = state,
                        viewModel = viewModel,
                        onExit = { finish() }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) {
            viewModel.scanUsbDrives(requestPermissionIfNeeded = true)
        }
        val initialPath = intent.getStringExtra(EXTRA_INITIAL_FILE_PATH)
        if (!initialPath.isNullOrBlank()) {
            val file = File(initialPath)
            if (file.exists() && file.isFile) {
                viewModel.loadInitialFile(file)
                return
            }
        }
        val initialUriStr = intent.getStringExtra(EXTRA_INITIAL_FILE_URI)
        if (!initialUriStr.isNullOrBlank()) {
            runCatching { Uri.parse(initialUriStr) }.getOrNull()?.let { uri ->
                viewModel.loadInitialUri(uri)
            }
        }
    }

    companion object {
        const val EXTRA_INITIAL_FILE_PATH = "com.example.imager.EXTRA_INITIAL_FILE_PATH"
        const val EXTRA_INITIAL_FILE_URI = "com.example.imager.EXTRA_INITIAL_FILE_URI"
    }
}
