package com.example.valhalla

import android.content.Intent
import android.hardware.usb.UsbManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.PaneVaultSyncedTheme
import com.example.valhalla.ui.ValhallaHallScreen
import com.example.valhalla.ui.ValhallaHallViewModel
import java.io.File
import kotlinx.coroutines.launch

class ValhallaHallActivity : ComponentActivity() {

    private val viewModel: ValhallaHallViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            PaneVaultSyncedTheme {
                val prefsRepo = androidx.compose.runtime.remember { com.example.data.PreferencesRepository(applicationContext) }
                val prefs by prefsRepo.preferencesFlow.collectAsStateWithLifecycle(initialValue = null)
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                val mode = prefs?.operatingMode
                if (mode != null && !mode.allowsValhallaHall()) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { finish() },
                        title = { androidx.compose.material3.Text("Workstation Mode Required") },
                        text = {
                            androidx.compose.material3.Text(
                                "All flashing tools in PaneVault (including Valhalla Hall) are accessible only in Workstation Mode."
                            )
                        },
                        confirmButton = {
                            androidx.compose.material3.Button(onClick = {
                                scope.launch {
                                    val newMode = com.example.data.PaneVaultMode.WORKSTATION
                                    prefsRepo.setOperatingMode(newMode)
                                    com.example.data.OperatingModeManager.setMode(newMode)
                                    com.example.data.OperatingModeManager.syncValhallaLauncherVisibility(
                                        applicationContext,
                                        newMode,
                                        prefs?.showValhallaLauncherShortcut == true
                                    )
                                    com.example.data.OperatingModeManager.syncSpFlashLauncherVisibility(
                                        applicationContext,
                                        newMode,
                                        prefs?.showSpFlashLauncherShortcut == true
                                    )
                                    com.example.data.OperatingModeManager.syncImagerLauncherVisibility(
                                        applicationContext,
                                        newMode,
                                        prefs?.showImagerLauncherShortcut == true
                                    )
                                }
                            }) {
                                androidx.compose.material3.Text("Switch to Workstation Mode")
                            }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = { finish() }) {
                                androidx.compose.material3.Text("Exit")
                            }
                        }
                    )
                } else {
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    ValhallaHallScreen(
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
            viewModel.scanUsbDevices(requestPermissionIfNeeded = true)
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
            runCatching { android.net.Uri.parse(initialUriStr) }.getOrNull()?.let { uri ->
                viewModel.loadInitialUri(uri)
            }
        }
    }

    companion object {
        const val EXTRA_INITIAL_FILE_PATH = "com.example.valhalla.EXTRA_INITIAL_FILE_PATH"
        const val EXTRA_INITIAL_FILE_URI = "com.example.valhalla.EXTRA_INITIAL_FILE_URI"
    }
}
