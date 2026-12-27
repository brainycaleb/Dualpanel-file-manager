package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.ui.media.SUPPORTED_CODE_LANGUAGES
import com.example.ui.media.SupportedCodeLanguage
import com.example.ui.media.detectLanguageLabel
import com.example.ui.theme.LocalPaneVaultColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun IdeModeChooserSheet(
    selectedCandidate: FileNode?,
    paneFiles: List<FileNode>,
    paneLabel: String,
    onOpenInTextIde: (FileNode) -> Unit,
    onOpenUriInTextIde: (Uri) -> Unit,
    onCreateNewLanguageFile: (SupportedCodeLanguage, String) -> Unit,
    onOpenInHexEditor: (FileNode) -> Unit,
    onOpenUriInHexEditor: (Uri) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ext = LocalPaneVaultColors.current
    val nonDirPaneFiles = remember(paneFiles) { paneFiles.filter { !it.isDirectory } }

    var pickForHex by remember { mutableStateOf(false) }
    var showPaneFilePicker by remember { mutableStateOf(false) }
    var showNewLanguagePicker by remember { mutableStateOf(false) }
    var showStorageBrowserForHex by remember { mutableStateOf<Boolean?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("ide_mode_chooser_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Code & Text IDE",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = if (selectedCandidate != null) {
                            "Active selection: ${selectedCandidate.name} (${FileClassifier.formatBytes(selectedCandidate.sizeBytes)})"
                        } else {
                            "Choose an editor, pick a file from $paneLabel, or load a file from storage"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("ide_chooser_close_btn")) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close IDE Chooser")
                }
            }

            // Option 1: Upgraded Text & Code IDE
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ide_choice_text_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Upgraded Text & Code IDE",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Multi-tab editor with syntax highlighting for ${SUPPORTED_CODE_LANGUAGES.size} languages, regex Find & Replace, auto-indent, and line numbers",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("Kotlin", "Java", "Python", "JS / TS", "C / C++", "Rust", "Go", "PHP", "SQL", "HTML / XML", "JSON / YAML", "Shell", "Smali", "Assembly").forEach { lang ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = lang,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (selectedCandidate != null) {
                            Button(
                                onClick = {
                                    onDismiss()
                                    onOpenInTextIde(selectedCandidate)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("ide_open_selected_text_btn")
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Open Selected", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        FilledTonalButton(
                            onClick = { showStorageBrowserForHex = false },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("ide_browse_text_file_btn")
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Load User File", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showNewLanguagePicker = true },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("ide_new_lang_file_btn")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("New File / Language", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (nonDirPaneFiles.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    pickForHex = false
                                    showPaneFilePicker = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("ide_pick_pane_text_btn")
                            ) {
                                Text("Pick in $paneLabel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            // Option 2: Hex & Binary Editor
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, ext.hexEditorAccent.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ide_choice_hex_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ext.hexEditorAccent.copy(alpha = 0.16f),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Memory,
                                contentDescription = null,
                                tint = ext.hexEditorAccent,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Hex & Binary Editor",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Byte/nibble hex + ASCII grid, live Data Inspector (U8/I16/I32/F32/Bin), OVR/INS edit, search, Go-to-Offset & Save Copy As",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (selectedCandidate != null) {
                            Button(
                                onClick = {
                                    onDismiss()
                                    onOpenInHexEditor(selectedCandidate)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ext.hexEditorAccent),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("ide_open_selected_hex_btn")
                            ) {
                                Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Open in Hex", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        FilledTonalButton(
                            onClick = { showStorageBrowserForHex = true },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("ide_browse_hex_file_btn")
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Load User File", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    if (nonDirPaneFiles.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                pickForHex = true
                                showPaneFilePicker = true
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("ide_pick_pane_hex_btn")
                        ) {
                            Text("Choose File from $paneLabel (${nonDirPaneFiles.size} files)")
                        }
                    }
                }
            }
        }
    }

    if (showPaneFilePicker) {
        var filter by remember { mutableStateOf("") }
        val filtered = remember(nonDirPaneFiles, filter) {
            val q = filter.trim()
            if (q.isEmpty()) nonDirPaneFiles
            else nonDirPaneFiles.filter { it.name.contains(q, ignoreCase = true) }
        }
        AlertDialog(
            onDismissRequest = { showPaneFilePicker = false },
            title = { Text(if (pickForHex) "Open File in Hex Editor" else "Open File in Text IDE") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = filter,
                        onValueChange = { filter = it },
                        label = { Text("Filter files in $paneLabel") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filtered, key = { it.id }) { file ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        showPaneFilePicker = false
                                        onDismiss()
                                        if (pickForHex) onOpenInHexEditor(file) else onOpenInTextIde(file)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = file.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${detectLanguageLabel(file.extension)} • ${FileClassifier.formatBytes(file.sizeBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPaneFilePicker = false }) { Text("Close") }
            }
        )
    }

    if (showNewLanguagePicker) {
        var langQuery by remember { mutableStateOf("") }
        var fileNameInput by remember { mutableStateOf("") }
        val filteredLangs = remember(langQuery) {
            val q = langQuery.trim()
            if (q.isEmpty()) SUPPORTED_CODE_LANGUAGES
            else SUPPORTED_CODE_LANGUAGES.filter {
                it.label.contains(q, ignoreCase = true) ||
                    it.category.contains(q, ignoreCase = true) ||
                    it.extensions.any { e -> e.contains(q, ignoreCase = true) }
            }
        }
        AlertDialog(
            onDismissRequest = { showNewLanguagePicker = false },
            title = { Text("New File — Choose Language (${SUPPORTED_CODE_LANGUAGES.size})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = fileNameInput,
                        onValueChange = { fileNameInput = it },
                        label = { Text("Optional filename (e.g. script)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = langQuery,
                        onValueChange = { langQuery = it },
                        label = { Text("Search language (Kotlin, Python, Rust, SQL…)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filteredLangs, key = { it.id }) { lang ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        showNewLanguagePicker = false
                                        onDismiss()
                                        onCreateNewLanguageFile(lang, fileNameInput)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = lang.label,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                        Text(
                                            text = "${lang.category} • .${lang.extensions.joinToString(", .")}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    AssistChip(
                                        onClick = {
                                            showNewLanguagePicker = false
                                            onDismiss()
                                            onCreateNewLanguageFile(lang, fileNameInput)
                                        },
                                        label = { Text(".${lang.defaultExt}") }
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNewLanguagePicker = false }) { Text("Close") }
            }
        )
    }

    showStorageBrowserForHex?.let { openInHex ->
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.OPEN_FILE,
            title = if (openInHex) "Open File in Hex Editor" else "Open File in Text IDE",
            subtitle = "PaneVault built-in storage browser",
            onFilesSelected = { nodes ->
                showStorageBrowserForHex = null
                val picked = nodes.firstOrNull() ?: return@PaneVaultFileBrowserDialog
                onDismiss()
                if (openInHex) onOpenInHexEditor(picked) else onOpenInTextIde(picked)
            },
            onDismiss = { showStorageBrowserForHex = null }
        )
    }
}
