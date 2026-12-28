package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.IncomingProcessTextRequest
import com.example.data.IncomingShareMode
import com.example.data.IncomingShareRequest
import com.example.data.ebook.DictionaryDefinition
import com.example.data.ebook.IntelligenceEngine
import com.example.data.ebook.TranslationResult
import kotlinx.coroutines.launch

/**
 * Shown when content is shared into PaneVault's generic Share target so the user can
 * pick any PaneVault action: Archive, Save to Storage, Music Player, Video Player, or Documents.
 */
@Composable
fun NativeShareChooserDialog(
    request: IncomingShareRequest,
    onSelectMode: (IncomingShareMode) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (request.uris.size > 1) "PaneVault • ${request.uris.size} Shared Items" else "PaneVault • Shared Item",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Choose how PaneVault should handle this content:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ShareActionRow(Icons.Rounded.Archive, "Archive with PaneVault", "Pack into a ZIP / 7Z / TAR archive") {
                    onSelectMode(IncomingShareMode.ARCHIVE)
                }
                ShareActionRow(Icons.Rounded.Save, "Save to Storage", "Import into your active PaneVault folder") {
                    onSelectMode(IncomingShareMode.SAVE_TO_STORAGE)
                }
                ShareActionRow(Icons.Rounded.LibraryMusic, "Open via Music Player", "Play audio with DSP, EQ & queue") {
                    onSelectMode(IncomingShareMode.MUSIC_PLAYER)
                }
                ShareActionRow(Icons.Rounded.VideoLibrary, "Open via Video Player", "Play video with glassy subtitles & FFmpeg") {
                    onSelectMode(IncomingShareMode.VIDEO_PLAYER)
                }
                ShareActionRow(Icons.AutoMirrored.Rounded.MenuBook, "Read in Documents", "Open in the native eBook & PDF reader") {
                    onSelectMode(IncomingShareMode.DOCUMENTS_READER)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ShareActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * Handles native Android ACTION_PROCESS_TEXT when the user highlights text in any app
 * and chooses PaneVault for Dictionary lookup, Translation, Read Aloud, or Save Note.
 */
@Composable
fun ProcessTextLookupDialog(
    request: IncomingProcessTextRequest,
    intelligenceEngine: IntelligenceEngine,
    onSaveAsNote: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var targetLang by remember { mutableStateOf("es") }
    var dictResult by remember { mutableStateOf<DictionaryDefinition?>(null) }
    var transResult by remember { mutableStateOf<TranslationResult?>(null) }
    var loading by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(request.text) {
        val wordCount = request.text.trim().split(Regex("\\s+")).size
        if (wordCount == 1) {
            loading = true
            intelligenceEngine.lookupWord(request.text).fold(
                onSuccess = { dictResult = it },
                onFailure = { statusMsg = it.message }
            )
            loading = false
        }
    }

    AlertDialog(
        onDismissRequest = {
            intelligenceEngine.stopSpeaking()
            onDismiss()
        },
        title = { Text("PaneVault Text Intelligence") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "\"${request.text.take(240)}\"",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(10.dp),
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (loading) CircularProgressIndicator(modifier = Modifier.size(20.dp))
                dictResult?.let { d ->
                    Text("${d.word} ${d.phonetic}", fontWeight = FontWeight.Bold)
                    d.definitions.take(2).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                }
                HorizontalDivider()
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    intelligenceEngine.supportedLanguages.take(8).forEach { (code, label) ->
                        FilterChip(
                            selected = targetLang == code,
                            onClick = { targetLang = code },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                transResult?.let { t ->
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(t.translated, modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                statusMsg?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = {
                            loading = true
                            scope.launch {
                                intelligenceEngine.translate(request.text, "en", targetLang).fold(
                                    onSuccess = { transResult = it; statusMsg = null },
                                    onFailure = { statusMsg = it.message }
                                )
                                loading = false
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Translate")
                    }
                    OutlinedButton(
                        onClick = { intelligenceEngine.speak(request.text) },
                        modifier = Modifier.weight(1f)
                    ) { Text("Speak") }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSaveAsNote(request.text)
                onDismiss()
            }) { Text("Save Note") }
        },
        dismissButton = {
            TextButton(onClick = {
                intelligenceEngine.stopSpeaking()
                onDismiss()
            }) { Text("Close") }
        }
    )
}
