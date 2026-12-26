package com.example.ui.components

import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.media.SmaliEditorSheet
import com.example.ui.theme.LocalPaneVaultStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class WorkstationStudioTab(val label: String, val icon: ImageVector) {
    GIT("Git", Icons.Rounded.AccountTree),
    DEX_SMALI("DEX / Smali", Icons.Rounded.Android),
    APK_SIGNER("APK Signer", Icons.Rounded.Security),
    SMALI_EDITOR("Smali Editor", Icons.Rounded.Code),
    DATABASE("SQLite", Icons.Rounded.Storage),
    LOGCAT("Logcat", Icons.Rounded.BugReport),
    FIRMWARE("Firmware", Icons.Rounded.Memory)
}

private const val DEFAULT_SMALI_TEMPLATE = """.class public Lexample/Sample;
.super Ljava/lang/Object;
.source "Sample.java"

# virtual methods
.method public greet(Ljava/lang/String;)Ljava/lang/String;
    .registers 4

    const-string v0, "Hello from PaneVault"

    return-object v0
.end method
"""

@Composable
fun WorkstationStudioHub(
    initialDir: File,
    initialFile: File? = null,
    initialTab: WorkstationStudioTab? = null,
    rootEnabled: Boolean = false,
    onRefreshFiles: () -> Unit = {},
    onNotify: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeTab by remember(initialTab, initialFile) {
        mutableStateOf(
            initialTab ?: when {
                initialFile?.name?.endsWith(".apk", true) == true ||
                    initialFile?.name?.endsWith(".dex", true) == true -> WorkstationStudioTab.DEX_SMALI
                initialFile?.name?.endsWith(".smali", true) == true -> WorkstationStudioTab.SMALI_EDITOR
                initialFile?.name?.endsWith(".db", true) == true ||
                    initialFile?.name?.endsWith(".sqlite", true) == true ||
                    initialFile?.name?.endsWith(".sqlite3", true) == true -> WorkstationStudioTab.DATABASE
                initialFile?.name?.endsWith(".log", true) == true -> WorkstationStudioTab.LOGCAT
                initialFile?.name?.endsWith(".img", true) == true ||
                    initialFile?.name?.endsWith(".bin", true) == true -> WorkstationStudioTab.FIRMWARE
                else -> WorkstationStudioTab.GIT
            }
        )
    }

    var launchSmaliEditor by remember { mutableStateOf(false) }
    var activeFile by remember(initialFile) { mutableStateOf(initialFile) }
    var isStagingFile by remember { mutableStateOf(false) }

    val dirEntries = remember(initialDir) {
        runCatching {
            initialDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name.lowercase() }.orEmpty()
        }.getOrDefault(emptyList())
    }

    val openStorageFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isStagingFile = true
            val staged = withContext(Dispatchers.IO) {
                runCatching {
                    val displayName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                        ?.takeIf { it.isNotBlank() }
                        ?: uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null }
                        ?: "studio_input.bin"
                    val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    val cacheDir = File(context.cacheDir, "workstation_inputs").apply { mkdirs() }
                    val out = File(cacheDir, safeName)
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        out.outputStream().use { output -> input.copyTo(output) }
                    }
                    out.takeIf { it.exists() && it.length() > 0L }
                }.getOrNull()
            }
            isStagingFile = false
            if (staged != null) {
                activeFile = staged
                when (staged.extension.lowercase()) {
                    "apk", "dex" -> if (activeTab != WorkstationStudioTab.APK_SIGNER) activeTab = WorkstationStudioTab.DEX_SMALI
                    "smali" -> activeTab = WorkstationStudioTab.SMALI_EDITOR
                    "db", "sqlite", "sqlite3" -> activeTab = WorkstationStudioTab.DATABASE
                    "log", "txt" -> activeTab = WorkstationStudioTab.LOGCAT
                    "img", "bin" -> activeTab = WorkstationStudioTab.FIRMWARE
                }
            } else {
                onNotify("Failed to load selected file for Studio")
            }
        }
    }

    BackHandler(enabled = !launchSmaliEditor, onBack = onDismiss)

    if (launchSmaliEditor) {
        val target = activeFile?.takeIf { it.isFile && it.extension.equals("smali", ignoreCase = true) }
        val initialContent = remember(target) {
            if (target != null) {
                runCatching { target.readText() }.getOrElse { DEFAULT_SMALI_TEMPLATE }
            } else {
                DEFAULT_SMALI_TEMPLATE
            }
        }
        SmaliEditorSheet(
            title = target?.name ?: "Scratch.smali",
            initialContent = initialContent,
            targetFile = target,
            onSaveToFile = if (target != null) {
                { updated ->
                    runCatching {
                        target.writeText(updated)
                        onRefreshFiles()
                        onNotify("Saved ${target.name}")
                    }.onFailure { err ->
                        onNotify(err.message ?: "Failed to save ${target.name}")
                    }
                }
            } else null,
            onDismiss = { launchSmaliEditor = false }
        )
        return
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("workstation_studio_hub"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("workstation_back_btn")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Spacer(Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Developer Workstation",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = activeFile?.name ?: initialDir.name.ifBlank { initialDir.absolutePath },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Studio Tabs Strip
            ScrollableTabRow(
                selectedTabIndex = WorkstationStudioTab.entries.indexOf(activeTab),
                edgePadding = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                WorkstationStudioTab.entries.forEach { tab ->
                    Tab(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        icon = { Icon(tab.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        text = { Text(tab.label, maxLines = 1) },
                        modifier = Modifier.testTag("workstation_tab_${tab.name.lowercase()}")
                    )
                }
            }

            // Tab Content
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when (activeTab) {
                    WorkstationStudioTab.GIT -> {
                        GitClientSheet(
                            directory = initialDir,
                            embedded = true,
                            onRefreshFiles = onRefreshFiles,
                            onDismiss = onDismiss
                        )
                    }
                    WorkstationStudioTab.DEX_SMALI -> {
                        val candidate = activeFile?.takeIf {
                            it.exists() && (it.extension.equals("apk", true) || it.extension.equals("dex", true))
                        }
                        if (candidate != null) {
                            DexSmaliStudioSheet(
                                file = candidate,
                                embedded = true,
                                onRefreshFiles = onRefreshFiles,
                                onDismiss = onDismiss
                            )
                        } else {
                            val dexMatches = remember(dirEntries) {
                                dirEntries.filter { it.extension.equals("apk", true) || it.extension.equals("dex", true) }
                            }
                            WorkstationEmptyState(
                                icon = Icons.Rounded.Android,
                                title = "Select an APK or DEX file",
                                description = "Pick an .apk or .dex file from storage or select one in the active folder to inspect classes, disassemble bytecode, and edit Smali.",
                                isLoading = isStagingFile,
                                quickFiles = dexMatches,
                                onPickFromStorage = { openStorageFileLauncher.launch(arrayOf("*/*")) },
                                onSelectQuickFile = { activeFile = it }
                            )
                        }
                    }
                    WorkstationStudioTab.APK_SIGNER -> {
                        val apkCandidate = activeFile?.takeIf {
                            it.exists() && it.extension.equals("apk", true)
                        }
                        ApkSignerSheet(
                            initialApk = apkCandidate,
                            defaultDir = initialDir,
                            embedded = true,
                            onRefreshFiles = onRefreshFiles,
                            onDismiss = onDismiss
                        )
                    }
                    WorkstationStudioTab.SMALI_EDITOR -> {
                        SmaliLauncherPanel(
                            file = activeFile?.takeIf { it.isFile && it.extension.equals("smali", true) },
                            onPickFile = { openStorageFileLauncher.launch(arrayOf("*/*")) },
                            onOpenEditor = { launchSmaliEditor = true }
                        )
                    }
                    WorkstationStudioTab.DATABASE -> {
                        val candidate = activeFile?.takeIf {
                            it.exists() && (
                                it.extension.equals("db", true) ||
                                    it.extension.equals("sqlite", true) ||
                                    it.extension.equals("sqlite3", true)
                                )
                        }
                        if (candidate != null) {
                            SqliteDatabaseBrowserSheet(
                                file = candidate,
                                embedded = true,
                                onDismiss = onDismiss
                            )
                        } else {
                            val dbMatches = remember(dirEntries) {
                                dirEntries.filter {
                                    it.extension.equals("db", true) ||
                                        it.extension.equals("sqlite", true) ||
                                        it.extension.equals("sqlite3", true)
                                }
                            }
                            WorkstationEmptyState(
                                icon = Icons.Rounded.Storage,
                                title = "Select an SQLite database",
                                description = "Load any .db, .sqlite, or .sqlite3 file to inspect schemas, edit rows safely, or execute SQL queries.",
                                isLoading = isStagingFile,
                                quickFiles = dbMatches,
                                onPickFromStorage = { openStorageFileLauncher.launch(arrayOf("*/*")) },
                                onSelectQuickFile = { activeFile = it }
                            )
                        }
                    }
                    WorkstationStudioTab.LOGCAT -> {
                        val candidate = activeFile?.takeIf { it.exists() && it.isFile }
                        LogcatViewerSheet(
                            file = candidate?.takeIf { it.extension.equals("log", true) || it.extension.equals("txt", true) },
                            useRoot = rootEnabled,
                            embedded = true,
                            onRefreshFiles = onRefreshFiles,
                            onDismiss = onDismiss
                        )
                    }
                    WorkstationStudioTab.FIRMWARE -> {
                        val candidate = activeFile?.takeIf { it.exists() && it.isFile }
                        if (candidate != null) {
                            FirmwareInspectorSheet(file = candidate, onDismiss = onDismiss)
                        } else {
                            val fwMatches = remember(dirEntries) {
                                dirEntries.filter {
                                    it.extension.equals("img", true) ||
                                        it.extension.equals("bin", true) ||
                                        it.extension.equals("pit", true) ||
                                        it.extension.equals("tar", true)
                                }
                            }
                            WorkstationEmptyState(
                                icon = Icons.Rounded.Memory,
                                title = "Select a firmware or disk image",
                                description = "Load a .img, .bin, .pit, or .tar firmware file to inspect partition headers, magic signatures, and cryptographic checksums.",
                                isLoading = isStagingFile,
                                quickFiles = fwMatches,
                                onPickFromStorage = { openStorageFileLauncher.launch(arrayOf("*/*")) },
                                onSelectQuickFile = { activeFile = it }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmaliLauncherPanel(
    file: File?,
    onPickFile: () -> Unit,
    onOpenEditor: () -> Unit
) {
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Smali Bytecode Editor",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = if (file != null) {
                        "Ready to edit ${file.name} with syntax highlighting, exact line numbers, ANTLR syntax validation, outline navigation, regex find & replace, and quick opcode insertion."
                    } else {
                        "Open a .smali scratchpad template or load any .smali file from storage to edit with real syntax validation, outline navigation, and opcode snippets."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenEditor,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("workstation_launch_smali_btn")
                    ) {
                        Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (file != null) "Open ${file.name}" else "Launch Scratchpad", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onPickFile,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Load .smali")
                    }
                }
            }
        }

        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Editor Capabilities",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                listOf(
                    "• Zero-drift Smali syntax highlighting",
                    "• Exact font-synced line numbers with error gutter",
                    "• Real AOSP smali/ANTLR diagnostics",
                    "• Method / Field / Label outline jump sheet",
                    "• Regex Find & Replace and Undo/Redo stack",
                    "• Quick opcode & snippet bar"
                ).forEach { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkstationEmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    isLoading: Boolean = false,
    quickFiles: List<File> = emptyList(),
    onPickFromStorage: () -> Unit = {},
    onSelectQuickFile: (File) -> Unit = {}
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onPickFromStorage,
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("workstation_pick_file_btn")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(if (isLoading) "Loading file…" else "Browse Device Storage")
                }
                if (quickFiles.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Matching files in active folder:",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth()
                    )
                    quickFiles.take(6).forEach { file ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectQuickFile(file) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = file.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
