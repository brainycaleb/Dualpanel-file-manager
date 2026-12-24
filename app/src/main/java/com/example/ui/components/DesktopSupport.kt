package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalPaneVaultStyle

const val MIME_PANEVAULT_DRAG_NODE = "application/x-panevault-drag-node"

fun Context.findActivityOrNull(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

fun desktopSplitResizeCursor(isVerticalSplit: Boolean, context: Context): PointerIcon {
    val type = if (isVerticalSplit) {
        android.view.PointerIcon.TYPE_HORIZONTAL_DOUBLE_ARROW
    } else {
        android.view.PointerIcon.TYPE_VERTICAL_DOUBLE_ARROW
    }
    return PointerIcon(android.view.PointerIcon.getSystemIcon(context, type))
}

/**
 * Adds desktop-grade pointer support onto any list/tree/grid item:
 * - Mouse hover interaction feedback + Hand cursor
 * - Mouse right-click / two-finger touchpad tap -> secondary context menu
 * - Ctrl+Click / Cmd+Click -> toggle individual selection
 * - Shift+Click -> contiguous range selection
 */
fun Modifier.desktopPointerItem(
    interactionSource: MutableInteractionSource,
    onSecondaryClick: () -> Unit,
    onCtrlClick: () -> Unit = {},
    onShiftClick: () -> Unit = {},
    onSecondaryClickAt: ((Int, Int) -> Unit)? = null,
    key1: Any? = Unit
): Modifier = composed {
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    this
        .onGloballyPositioned { coords = it }
        .hoverable(interactionSource = interactionSource)
        .pointerHoverIcon(PointerIcon.Hand)
        .pointerInput(key1) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.type == PointerEventType.Press) {
                        val change = event.changes.firstOrNull() ?: continue
                        if (event.buttons.isSecondaryPressed) {
                            change.consume()
                            val win = coords?.localToWindow(change.position)
                            if (onSecondaryClickAt != null && win != null) {
                                onSecondaryClickAt(win.x.toInt(), win.y.toInt())
                            } else {
                                onSecondaryClick()
                            }
                        } else if (event.buttons.isPrimaryPressed) {
                            val mods = event.keyboardModifiers
                            when {
                                mods.isShiftPressed -> {
                                    change.consume()
                                    onShiftClick()
                                }
                                mods.isCtrlPressed || mods.isMetaPressed -> {
                                    change.consume()
                                    onCtrlClick()
                                }
                            }
                        }
                    }
                }
            }
        }
}

/**
 * Enables a dual-pane container to act as a Desktop drag-and-drop destination for both:
 * - Cross-app file/content drops (ChromeOS Files app, Android Desktop freeform windows, browsers)
 * - In-app pane-to-pane drags
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.desktopPaneDropTarget(
    onHoverChanged: (Boolean) -> Unit,
    onDropInternalNode: (sourcePaneName: String, nodeId: String) -> Unit,
    onDropExternalUris: (List<Uri>) -> Unit
): Modifier = composed {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivityOrNull() }
    val target = remember(activity, onHoverChanged, onDropInternalNode, onDropExternalUris) {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) {
                onHoverChanged(true)
            }

            override fun onExited(event: DragAndDropEvent) {
                onHoverChanged(false)
            }

            override fun onEnded(event: DragAndDropEvent) {
                onHoverChanged(false)
            }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                onHoverChanged(false)
                val androidEvent = event.toAndroidDragEvent()
                val clip = androidEvent.clipData ?: return false

                // 1) In-app Pane-to-Pane drag transfer
                val localPayload = androidEvent.localState as? Pair<*, *>
                if (localPayload != null) {
                    val sourcePaneName = localPayload.first as? String
                    val nodeId = localPayload.second as? String
                    if (sourcePaneName != null && nodeId != null) {
                        onDropInternalNode(sourcePaneName, nodeId)
                        return true
                    }
                }

                // 2) Cross-app external URIs from ChromeOS Files / Android Desktop multi-window
                val perm = runCatching { activity?.requestDragAndDropPermissions(androidEvent) }.getOrNull()
                val uris = buildList {
                    for (i in 0 until clip.itemCount) {
                        clip.getItemAt(i)?.uri?.let { add(it) }
                    }
                }
                if (uris.isNotEmpty()) {
                    onDropExternalUris(uris)
                    // Release after ViewModel finishes opening streams asynchronously or synchronously
                    runCatching { perm?.release() }
                    return true
                }
                runCatching { perm?.release() }
                return false
            }
        }
    }
    dragAndDropTarget(
        shouldStartDragAndDrop = { true },
        target = target
    )
}

@Composable
fun DesktopShortcutsDialog(
    onDismiss: () -> Unit
) {
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    val abiLabel = remember { Build.SUPPORTED_ABIS.joinToString(", ").ifBlank { "x86_64 / arm64" } }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Keyboard, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Desktop Shortcuts & System Info", modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShortcutSection("NAVIGATION & PANES")
                ShortcutRow("F6 / Alt+1 / Alt+2", "Switch between Pane A and Pane B", mono)
                ShortcutRow("Alt+Up / Backspace", "Go up to parent directory", mono)
                ShortcutRow("Ctrl+F", "Toggle search in active pane", mono)
                ShortcutRow("F5 / Ctrl+R", "Refresh both panes", mono)
                ShortcutRow("F9", "Cycle layout (Vertical / Horizontal / Full)", mono)
                ShortcutRow("F11", "Toggle minimal workspace toolbar", mono)

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ShortcutSection("FILES, MOUSE & SELECTION")
                ShortcutRow("Right-Click / 2-Finger", "Open full Android & file context menu", mono)
                ShortcutRow("Ctrl+Click / Cmd+Click", "Multi-select individual files", mono)
                ShortcutRow("Shift+Click", "Select contiguous range of items", mono)
                ShortcutRow("Ctrl+A", "Select or deselect all in active pane", mono)
                ShortcutRow("Ctrl+C / Ctrl+X / Ctrl+V", "Copy, Cut, or Paste into active pane", mono)
                ShortcutRow("F2 / F7 / Ctrl+N", "Rename / New Folder / New File", mono)
                ShortcutRow("F3 / F4", "Inspect Properties / Edit Tags or Code", mono)
                ShortcutRow("Del / F8", "Delete selected files or folders", mono)

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ShortcutSection("NOTEPAD++ EDITOR & VIDEO PLAYER")
                ShortcutRow("Ctrl+S / Ctrl+Z / Ctrl+Y", "Save / Undo / Redo in text editor", mono)
                ShortcutRow("Ctrl+F / Ctrl+G", "Find & Replace / Go to Line", mono)
                ShortcutRow("Space / J / L / Arrows", "Play-Pause / Seek 10s or 5s in Video", mono)
                ShortcutRow("M / F / F1 / Esc", "Mute / Aspect / Shortcuts / Close", mono)

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text("RUNTIME ARCHITECTURE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "ABIs: $abiLabel",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun ShortcutSection(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun ShortcutRow(keys: String, desc: String, mono: androidx.compose.ui.text.font.FontFamily) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.width(146.dp)
        ) {
            Text(
                text = keys,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = desc,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}
