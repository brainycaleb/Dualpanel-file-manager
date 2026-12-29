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
    WORKSTATION("Workstation Mode", "Full IDE, hex & firmware engineering, APK tools, databases, logs, and USB flashing/imaging tools (Valhalla Hall, SP Flash Tool & Imager).");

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
    fun allowsFlashingTools(): Boolean = isWorkstation
    fun allowsValhallaHall(): Boolean = allowsFlashingTools()
    fun allowsSpFlashTool(): Boolean = allowsFlashingTools()
    fun allowsImager(): Boolean = allowsFlashingTools()
}

object OperatingModeManager {
    const val VALHALLA_LAUNCHER_ALIAS = "com.example.valhalla.ValhallaHallLauncherAlias"
    const val SPFLASH_LAUNCHER_ALIAS = "com.example.spflash.SpFlashLauncherAlias"
    const val IMAGER_LAUNCHER_ALIAS = "com.example.imager.ImagerLauncherAlias"

    private val _currentMode = MutableStateFlow(PaneVaultMode.EVERYDAY)
    val currentMode: StateFlow<PaneVaultMode> = _currentMode.asStateFlow()

    fun setMode(mode: PaneVaultMode) {
        _currentMode.value = mode
    }

    fun shouldPermitToolAccess(
        mode: PaneVaultMode?,
        predicate: (PaneVaultMode) -> Boolean
    ): Boolean = mode != null && predicate(mode)

    /**
     * Shows Valhalla Hall in the Android app launcher ONLY when both Workstation Mode
     * and the user's launcher icon toggle are enabled.
     */
    fun syncValhallaLauncherVisibility(context: Context, mode: PaneVaultMode, userEnabled: Boolean) {
        runCatching {
            val component = ComponentName(context.packageName, VALHALLA_LAUNCHER_ALIAS)
            val desired = if (mode.allowsValhallaHall() && userEnabled) {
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

    /**
     * Shows SP Flash Tool in the Android app launcher ONLY when both Workstation Mode
     * and the user's launcher icon toggle are enabled.
     */
    fun syncSpFlashLauncherVisibility(context: Context, mode: PaneVaultMode, userEnabled: Boolean) {
        runCatching {
            val component = ComponentName(context.packageName, SPFLASH_LAUNCHER_ALIAS)
            val desired = if (mode.allowsSpFlashTool() && userEnabled) {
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

    /**
     * Shows Imager in the Android app launcher ONLY when both Workstation Mode
     * and the user's launcher icon toggle are enabled.
     */
    fun syncImagerLauncherVisibility(context: Context, mode: PaneVaultMode, userEnabled: Boolean) {
        runCatching {
            val component = ComponentName(context.packageName, IMAGER_LAUNCHER_ALIAS)
            val desired = if (mode.allowsImager() && userEnabled) {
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

    const val VIDEO_LAUNCHER_ALIAS = "com.example.ui.media.VideoPlayerLauncherAlias"
    const val MUSIC_LAUNCHER_ALIAS = "com.example.ui.media.MusicPlayerLauncherAlias"

    fun syncVideoPlayerLauncherVisibility(context: Context, enabled: Boolean) {
        runCatching {
            val component = ComponentName(context.packageName, VIDEO_LAUNCHER_ALIAS)
            val desired = if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            val pm = context.packageManager
            if (pm.getComponentEnabledSetting(component) != desired) {
                pm.setComponentEnabledSetting(component, desired, PackageManager.DONT_KILL_APP)
            }
        }
    }

    fun syncMusicPlayerLauncherVisibility(context: Context, enabled: Boolean) {
        runCatching {
            val component = ComponentName(context.packageName, MUSIC_LAUNCHER_ALIAS)
            val desired = if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            val pm = context.packageManager
            if (pm.getComponentEnabledSetting(component) != desired) {
                pm.setComponentEnabledSetting(component, desired, PackageManager.DONT_KILL_APP)
            }
        }
    }
}
