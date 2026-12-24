package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.archive.ArchiveFormat

enum class CreateItemKind(val label: String) {
    FOLDER("Folder"),
    TEXT_FILE("Text File"),
    ARCHIVE("Archive / ISO")
}

@Composable
fun CreateItemDialog(
    targetLocationLabel: String,
    initialKind: CreateItemKind = CreateItemKind.FOLDER,
    onCreateFolder: (String) -> Unit,
    onCreateFile: (String) -> Unit,
    onCreateArchive: (String, ArchiveFormat) -> Unit,
    onDismiss: () -> Unit
) {
    var kind by remember { mutableStateOf(initialKind) }
    var nameInput by remember(initialKind) {
        mutableStateOf(
            when (initialKind) {
                CreateItemKind.FOLDER -> "New Folder"
                CreateItemKind.TEXT_FILE -> "untitled.txt"
                CreateItemKind.ARCHIVE -> "archive"
            }
        )
    }
    var selectedFormat by remember { mutableStateOf(ArchiveFormat.ZIP) }

    val archiveFormats = remember {
        listOf(
            ArchiveFormat.ZIP,
            ArchiveFormat.SEVEN_Z,
            ArchiveFormat.TAR,
            ArchiveFormat.TAR_GZ,
            ArchiveFormat.TAR_XZ,
            ArchiveFormat.TAR_BZ2,
            ArchiveFormat.ISO
        )
    }
    val textPresets = remember { listOf(".txt", ".md", ".json", ".xml", ".kt", ".py", ".sh", ".html") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = when (kind) {
                    CreateItemKind.FOLDER -> Icons.Rounded.CreateNewFolder
                    CreateItemKind.TEXT_FILE -> Icons.Rounded.NoteAdd
                    CreateItemKind.ARCHIVE -> Icons.Rounded.FolderZip
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Create in $targetLocationLabel") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CreateItemKind.entries.forEach { k ->
                        FilterChip(
                            selected = kind == k,
                            onClick = {
                                kind = k
                                nameInput = when (k) {
                                    CreateItemKind.FOLDER -> "New Folder"
                                    CreateItemKind.TEXT_FILE -> "untitled.txt"
                                    CreateItemKind.ARCHIVE -> "archive"
                                }
                            },
                            label = { Text(k.label) },
                            leadingIcon = {
                                Icon(
                                    imageVector = when (k) {
                                        CreateItemKind.FOLDER -> Icons.Rounded.CreateNewFolder
                                        CreateItemKind.TEXT_FILE -> Icons.Rounded.NoteAdd
                                        CreateItemKind.ARCHIVE -> Icons.Rounded.FolderZip
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("create_kind_${k.name.lowercase()}")
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = {
                        Text(
                            when (kind) {
                                CreateItemKind.FOLDER -> "Folder name"
                                CreateItemKind.TEXT_FILE -> "File name (e.g. notes.md)"
                                CreateItemKind.ARCHIVE -> "Archive base name"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_name_input")
                )

                if (kind == CreateItemKind.TEXT_FILE) {
                    Spacer(Modifier.height(8.dp))
                    Text("Extension:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        textPresets.forEach { ext ->
                            FilterChip(
                                selected = nameInput.endsWith(ext, ignoreCase = true),
                                onClick = {
                                    val base = nameInput.substringBeforeLast('.', nameInput).ifBlank { "untitled" }
                                    nameInput = base + ext
                                },
                                label = { Text(ext) }
                            )
                        }
                    }
                }

                if (kind == CreateItemKind.ARCHIVE) {
                    Spacer(Modifier.height(8.dp))
                    Text("Container format:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        archiveFormats.forEach { fmt ->
                            FilterChip(
                                selected = selectedFormat == fmt,
                                onClick = { selectedFormat = fmt },
                                label = { Text(fmt.displayName) }
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    val previewName = if (nameInput.endsWith(".${selectedFormat.extension}", ignoreCase = true)) {
                        nameInput
                    } else {
                        "${nameInput.trim().ifBlank { "archive" }}.${selectedFormat.extension}"
                    }
                    Text(
                        text = "Output: $previewName",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = nameInput.trim()
                    if (trimmed.isNotEmpty()) {
                        when (kind) {
                            CreateItemKind.FOLDER -> onCreateFolder(trimmed)
                            CreateItemKind.TEXT_FILE -> onCreateFile(trimmed)
                            CreateItemKind.ARCHIVE -> onCreateArchive(trimmed, selectedFormat)
                        }
                    }
                },
                modifier = Modifier.testTag("create_confirm_btn")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
