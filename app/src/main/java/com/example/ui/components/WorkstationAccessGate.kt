package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppPreferences
import com.example.data.OperatingModeManager
import com.example.data.PaneVaultMode
import com.example.data.PreferencesRepository
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private sealed interface WorkstationGateState {
    data object Loading : WorkstationGateState
    data class Blocked(val currentMode: PaneVaultMode?, val errorMessage: String? = null) : WorkstationGateState
    data class Allowed(val prefs: AppPreferences) : WorkstationGateState
}

/**
 * Strictly fail-closed Compose gate for Workstation-only tools (Valhalla Hall, SP Flash Tool, Imager).
 * Never composes the protected [content] while preferences are loading, on read errors, or when
 * the active [PaneVaultMode] does not satisfy [allowsTool].
 */
@Composable
fun WorkstationAccessGate(
    toolName: String,
    requiredDescription: String,
    allowsTool: (PaneVaultMode) -> Boolean,
    onExit: () -> Unit,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val prefsRepo = remember(appContext) { PreferencesRepository(appContext) }
    val gateFlow = remember(prefsRepo, allowsTool) {
        prefsRepo.preferencesFlow
            .map<AppPreferences, WorkstationGateState> { prefs ->
                OperatingModeManager.setMode(prefs.operatingMode)
                if (OperatingModeManager.shouldPermitToolAccess(prefs.operatingMode, allowsTool)) {
                    WorkstationGateState.Allowed(prefs)
                } else {
                    WorkstationGateState.Blocked(prefs.operatingMode)
                }
            }
            .catch { err ->
                OperatingModeManager.setMode(PaneVaultMode.EVERYDAY)
                emit(WorkstationGateState.Blocked(PaneVaultMode.EVERYDAY, err.message))
            }
    }
    val gateState by gateFlow.collectAsStateWithLifecycle(initialValue = WorkstationGateState.Loading)
    val scope = rememberCoroutineScope()

    when (val current = gateState) {
        WorkstationGateState.Loading -> {
            Surface(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "Verifying Workstation Mode access for $toolName…",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(4.dp))
                        TextButton(onClick = onExit) {
                            Text("Cancel")
                        }
                    }
                }
            }
        }
        is WorkstationGateState.Blocked -> {
            val message = buildString {
                append(requiredDescription)
                if (!current.errorMessage.isNullOrBlank()) {
                    append("\n\nSafety check prevented opening while settings could not be verified (${current.errorMessage}).")
                }
            }
            AlertDialog(
                onDismissRequest = onExit,
                title = { Text("Workstation Mode Required") },
                text = { Text(message) },
                confirmButton = {
                    Button(onClick = {
                        scope.launch {
                            val newMode = PaneVaultMode.WORKSTATION
                            runCatching { prefsRepo.setOperatingMode(newMode) }
                            OperatingModeManager.setMode(newMode)
                        }
                    }) {
                        Text("Switch to Workstation Mode")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onExit) {
                        Text("Exit")
                    }
                }
            )
        }
        is WorkstationGateState.Allowed -> {
            val prefs = current.prefs
            OperatingModeManager.syncValhallaLauncherVisibility(
                appContext,
                prefs.operatingMode,
                prefs.showValhallaLauncherShortcut
            )
            OperatingModeManager.syncSpFlashLauncherVisibility(
                appContext,
                prefs.operatingMode,
                prefs.showSpFlashLauncherShortcut
            )
            OperatingModeManager.syncImagerLauncherVisibility(
                appContext,
                prefs.operatingMode,
                prefs.showImagerLauncherShortcut
            )
            content()
        }
    }
}
