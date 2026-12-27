package com.example.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PaneVaultMode(val label: String, val description: String) {
    EVERYDAY("Everyday Mode", "Fast, clean, intuitive file management for daily tasks."),
    POWER_USER("Power-User Mode", "Root explorer, archives, Git, Workstation Studio, networking, and advanced batch operations."),
    WORKSTATION("Workstation Mode", "Full IDE, hex & firmware engineering, APK tools, databases, logs, and Valhalla Hall.");

    val isPowerOrHigher: Boolean get() = this == POWER_USER || this == WORKSTATION
    val isWorkstation: Boolean get() = this == WORKSTATION

    fun allowsRootExplorer(): Boolean = isPowerOrHigher
    fun allowsArchiveStudio(): Boolean = isPowerOrHigher
    fun allowsAppManager(): Boolean = isPowerOrHigher
    fun allowsFolderCompare(): Boolean = isPowerOrHigher
    fun allowsBatchRename(): Boolean = isPowerOrHigher
    fun allowsRemoteDrives(): Boolean = isPowerOrHigher
    fun allowsDiskMap(): Boolean = isPowerOrHigher
    fun allowsAdvancedSearch(): Boolean = isPowerOrHigher
    fun allowsDuplicateFinder(): Boolean = isPowerOrHigher
    fun allowsOperationCenter(): Boolean = isPowerOrHigher
    fun allowsAddons(): Boolean = isPowerOrHigher
    fun allowsCommandPalette(): Boolean = isPowerOrHigher
    fun allowsShortcuts(): Boolean = isPowerOrHigher
    fun allowsWorkstationHub(): Boolean = isPowerOrHigher
    fun allowsGit(): Boolean = isPowerOrHigher
    fun allowsCodeIde(): Boolean = isWorkstation
    fun allowsHexEditor(): Boolean = isWorkstation
    fun allowsDexSmali(): Boolean = isWorkstation
    fun allowsApkSigner(): Boolean = isWorkstation
    fun allowsSmaliEditor(): Boolean = isWorkstation
    fun allowsSqlite(): Boolean = isWorkstation
    fun allowsLogcat(): Boolean = isWorkstation
    fun allowsValhallaHall(): Boolean = isWorkstation
}

object OperatingModeManager {
    const val VALHALLA_LAUNCHER_ALIAS = "com.example.valhalla.ValhallaHallLauncherAlias"

    private val _currentMode = MutableStateFlow(PaneVaultMode.WORKSTATION)
    val currentMode: StateFlow<PaneVaultMode> = _currentMode.asStateFlow()

    fun setMode(mode: PaneVaultMode) {
        _currentMode.value = mode
    }

    /**
     * Shows Valhalla Hall in the Android app launcher ONLY when Workstation Mode is enabled.
     */
    fun syncValhallaLauncherVisibility(context: Context, mode: PaneVaultMode) {
        runCatching {
            val component = ComponentName(context.packageName, VALHALLA_LAUNCHER_ALIAS)
            val desired = if (mode.allowsValhallaHall()) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            val pm = context.packageManager
            if (pm.getComponentEnabledSetting(component) != desired) {
                pm.setComponentEnabledSetting(component, desired, PackageManager.DONT_KILL_APP)
            }
        }
    }
}
