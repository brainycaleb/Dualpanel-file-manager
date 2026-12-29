package com.example.spflash

import android.content.Intent
import android.hardware.usb.UsbManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.spflash.ui.SpFlashScreen
import com.example.spflash.ui.SpFlashViewModel
import com.example.ui.theme.PaneVaultSyncedTheme
import java.io.File
import kotlinx.coroutines.launch

class SpFlashActivity : ComponentActivity() {

    private val viewModel: SpFlashViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            PaneVaultSyncedTheme {
                com.example.ui.components.WorkstationAccessGate(
                    toolName = "SP Flash Tool",
                    requiredDescription = "All flashing tools in PaneVault (including SP Flash Tool) are accessible only in Workstation Mode.",
                    allowsTool = { it.allowsSpFlashTool() },
                    onExit = { finish() }
                ) {
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    SpFlashScreen(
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
        const val EXTRA_INITIAL_FILE_PATH = "com.example.spflash.EXTRA_INITIAL_FILE_PATH"
        const val EXTRA_INITIAL_FILE_URI = "com.example.spflash.EXTRA_INITIAL_FILE_URI"
    }
}
