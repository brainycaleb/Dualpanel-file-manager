package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.theme.LocalPaneVaultStyle
import java.io.File

enum class WorkstationStudioTab(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    APK_SUITE("APK Studio", Icons.Rounded.Android),
    DATABASE_STUDIO("Databases", Icons.Rounded.Storage),
    FIRMWARE_STUDIO("Firmware", Icons.Rounded.Memory),
    LOG_STUDIO("Logs & Debug", Icons.Rounded.BugReport),
    CODE_IDE("Code IDE", Icons.Rounded.Code)
}

@Composable
fun WorkstationStudioHub(
    initialFile: File? = null,
    onDismiss: () -> Unit
) {
    var activeTab by remember {
        mutableStateOf(
            when {
                initialFile?.name?.endsWith(".apk", true) == true -> WorkstationStudioTab.APK_SUITE
                initialFile?.name?.endsWith(".db", true) == true || initialFile?.name?.endsWith(".sqlite", true) == true -> WorkstationStudioTab.DATABASE_STUDIO
                initialFile?.name?.endsWith(".log", true) == true -> WorkstationStudioTab.LOG_STUDIO
                initialFile?.name?.endsWith(".img", true) == true -> WorkstationStudioTab.FIRMWARE_STUDIO
                initialFile != null -> WorkstationStudioTab.CODE_IDE
                else -> WorkstationStudioTab.APK_SUITE
            }
        )
    }

    var selectedFile by remember { mutableStateOf(initialFile) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Column {
                        Text("Developer Workstation Studio", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                        Text(selectedFile?.name ?: "Integrated Engineering Hub", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Studio Tabs Strip
            ScrollableTabRow(
                selectedTabIndex = WorkstationStudioTab.entries.indexOf(activeTab),
                edgePadding = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                WorkstationStudioTab.entries.forEach { tab ->
                    Tab(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        icon = { Icon(tab.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        text = { Text(tab.label) }
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            // Tab Content
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                when (activeTab) {
                    WorkstationStudioTab.APK_SUITE -> {
                        ApkStudioPanel(selectedFile)
                    }
                    WorkstationStudioTab.DATABASE_STUDIO -> {
                        DatabaseStudioPanel(selectedFile)
                    }
                    WorkstationStudioTab.FIRMWARE_STUDIO -> {
                        FirmwareStudioPanel(selectedFile)
                    }
                    WorkstationStudioTab.LOG_STUDIO -> {
                        LogStudioPanel(selectedFile)
                    }
                    WorkstationStudioTab.CODE_IDE -> {
                        CodeIdePanel(selectedFile)
                    }
                }
            }
        }
    }
}

@Composable
private fun ApkStudioPanel(file: File?) {
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("APK Package & Manifest Inspector", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Text(file?.absolutePath ?: "No APK file selected in active pane.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { /* Inspect Manifest */ }) {
                        Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("View Manifest")
                    }
                    OutlinedButton(onClick = { /* View DEX */ }) {
                        Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Inspect DEX")
                    }
                }
            }
        }

        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Package Structure & Resources", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Text("• classes.dex (DEX bytecode)", style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono))
                Text("• AndroidManifest.xml (Decoded binary XML)", style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono))
                Text("• res/ (Compiled resources & drawables)", style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono))
                Text("• META-INF/CERT.RSA (Signing Certificate)", style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono))
                Text("• lib/arm64-v8a/ (Native libraries)", style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono))
            }
        }
    }
}

@Composable
private fun DatabaseStudioPanel(file: File?) {
    if (file != null && file.exists()) {
        SqliteDatabaseBrowserSheet(file = file, onDismiss = {})
    } else {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Select an SQLite database file (.db or .sqlite) to inspect tables and execute queries.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FirmwareStudioPanel(file: File?) {
    if (file != null && file.exists()) {
        FirmwareInspectorSheet(file = file, onDismiss = {})
    } else {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Select a firmware image, boot image, or raw disk image to analyze partitions and checksums.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LogStudioPanel(file: File?) {
    LogcatViewerSheet(file = file, onDismiss = {})
}

@Composable
private fun CodeIdePanel(file: File?) {
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Card(
            shape = RoundedCornerShape(8.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(file?.name ?: "Untitled.kt", style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold))
                Text("UTF-8 • Kotlin IDE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
        OutlinedTextField(
            value = file?.let { try { it.readText() } catch (e: Exception) { "" } } ?: "// Integrated Code Editor & IDE\nfun main() {\n    println(\"Hello PaneVault Workstation\")\n}",
            onValueChange = {},
            modifier = Modifier.fillMaxWidth().weight(1f),
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = mono)
        )
    }
}
