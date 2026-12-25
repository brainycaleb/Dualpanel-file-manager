package com.example.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PaneVaultMode(val label: String, val description: String) {
    EVERYDAY("Everyday Mode", "Fast, clean, intuitive file management for daily tasks."),
    POWER_USER("Power-User Mode", "Root explorer, archives, networking, and advanced batch operations."),
    WORKSTATION("Workstation Mode", "Full IDE, hex & firmware engineering, APK tools, databases, and logs.")
}

object OperatingModeManager {
    private val _currentMode = MutableStateFlow(PaneVaultMode.WORKSTATION)
    val currentMode: StateFlow<PaneVaultMode> = _currentMode.asStateFlow()

    fun setMode(mode: PaneVaultMode) {
        _currentMode.value = mode
    }
}
