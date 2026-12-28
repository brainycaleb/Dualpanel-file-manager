package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import kotlin.math.abs
import com.example.R
import com.example.data.BackendType
import com.example.data.FileCategory
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.InlineTelemetry
import com.example.data.PaneId
import com.example.data.PaneState
import com.example.data.PaneViewMode
import com.example.data.TreeRow
import com.example.ui.theme.LocalPaneVaultColors
import com.example.ui.theme.LocalPaneVaultStyle
import com.example.ui.theme.PaneVaultMotion
import com.example.ui.theme.sublimePressScale
import java.io.File
import java.util.Locale

@Composable
fun PaneView(
    state: PaneState,
    isActive: Boolean,
    isCompactSideBySide: Boolean,
    onActivate: () -> Unit,
    onNavigateUp: () -> Unit,
    onSwipeBackFolder: () -> Unit = onNavigateUp,
    onBreadcrumbClick: (String, android.net.Uri?) -> Unit,
    onOpenStorageSheet: () -> Unit,
    onOpenSortSheet: () -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleGridView: () -> Unit,
    onCollapseAll: () -> Unit,
    onTreeRowClick: (TreeRow) -> Unit,
    onTreeRowLongClick: (TreeRow) -> Unit,
    onItemClick: (FileNode) -> Unit,
    onItemLongClick: (FileNode) -> Unit,
    onToggleSelect: (String) -> Unit,
    onRangeSelect: (String) -> Unit = {},
    onTreeRowLongClickAt: ((TreeRow, Int?, Int?) -> Unit)? = null,
    onItemLongClickAt: ((FileNode, Int?, Int?) -> Unit)? = null,
    onDropExternalUris: (List<android.net.Uri>) -> Unit = {},
    onDropInternalNode: (String, String) -> Unit = { _, _ -> },
    onPlayFolder: () -> Unit = {},
    showPathBar: Boolean = true,
    showPaneFooter: Boolean = true,
    onDismissPinnedInfo: () -> Unit = {},
    isBookmarked: Boolean = false,
    onToggleBookmark: (() -> Unit)? = null,
    onSelectTab: ((Int) -> Unit)? = null,
    onAddTab: (() -> Unit)? = null,
    onCloseTab: ((Int) -> Unit)? = null,
    inlineTelemetry: Map<String, InlineTelemetry> = emptyMap(),
    showInlineInfoToggle: Boolean = true,
    onToggleInlineInfo: ((String, FileNode, Boolean, Long, Long) -> Unit)? = null,
    onCopyTelemetryText: ((String, String) -> Unit)? = null,
    onNavigateHome: (() -> Unit)? = null,
    rootGranted: Boolean = false,
    modifier: Modifier = Modifier
) {
    val ext = LocalPaneVaultColors.current
    val style = LocalPaneVaultStyle.current
    val shape = RoundedCornerShape(style.cornerRadius)
    var isDragOver by remember { mutableStateOf(false) }
    val borderWidth by animateDpAsState(
        targetValue = when {
            isDragOver -> 2.dp
            isActive -> 1.5.dp
            else -> 1.dp
        },
        animationSpec = spring(),
        label = "paneBorder"
    )
    val isPaneRootLocked = state.backend == BackendType.ROOT && !rootGranted
    val borderColor = when {
        isDragOver -> MaterialTheme.colorScheme.tertiary
        isActive && state.backend == BackendType.ROOT && rootGranted -> ext.rootAccent
        isActive && isPaneRootLocked -> MaterialTheme.colorScheme.outline
        isActive -> ext.activePaneBorder
        style.isGlassEnabled -> style.glassBorderColor
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val headerBgBase = when {
        isActive && state.backend == BackendType.ROOT && rootGranted -> ext.rootContainer
        isActive && isPaneRootLocked -> MaterialTheme.colorScheme.surfaceContainerHigh
        isActive -> ext.activePaneHeader
        else -> ext.inactivePaneHeader
    }
    val headerBg = if (style.isGlassEnabled) headerBgBase.copy(alpha = style.headerAlpha) else headerBgBase
    val paneSurfaceColor = if (style.isGlassEnabled) {
        MaterialTheme.colorScheme.surface.copy(alpha = style.surfaceAlpha)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val paneLabel = if (state.id == PaneId.LEFT) {
        stringResource(R.string.pane_left_label)
    } else {
        stringResource(R.string.pane_right_label)
    }
    val tagPrefix = if (state.id == PaneId.LEFT) "pane_left" else "pane_right"
    val haptics = LocalHapticFeedback.current
    val paneFocusInteraction = remember { MutableInteractionSource() }

    Surface(
        modifier = modifier
            .clip(shape)
            .border(borderWidth, borderColor, shape)
            .desktopPaneDropTarget(
                onHoverChanged = { isDragOver = it },
                onDropInternalNode = onDropInternalNode,
                onDropExternalUris = onDropExternalUris
            )
            .clickable(
                interactionSource = paneFocusInteraction,
                indication = null,
                onClick = onActivate
            )
            .testTag(tagPrefix),
        color = paneSurfaceColor,
        tonalElevation = if (isActive && !style.isGlassEnabled) 2.dp else 0.dp
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val paneWidthDp = maxWidth
            val paneHeightDp = maxHeight
            val isNarrowPane = paneWidthDp < 340.dp || isCompactSideBySide
            val isUltraNarrowPane = paneWidthDp < 205.dp
            val isShortPane = paneHeightDp < 360.dp
            var showPaneOverflowMenu by remember { mutableStateOf(false) }

            Column(modifier = Modifier.fillMaxSize()) {
            // Pane Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .padding(
                        start = if (isUltraNarrowPane) 6.dp else 8.dp,
                        end = 2.dp,
                        top = 1.dp,
                        bottom = 1.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isActive && state.backend == BackendType.ROOT -> ext.rootAccent
                                isActive -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.outline
                            }
                        )
                )
                Spacer(modifier = Modifier.width(if (isUltraNarrowPane) 4.dp else 6.dp))
                Text(
                    text = if (isUltraNarrowPane) {
                        if (state.id == PaneId.LEFT) "A" else "B"
                    } else {
                        paneLabel
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = when {
                        isActive && state.backend == BackendType.ROOT -> ext.onRootContainer
                        isActive -> MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (state.backend == BackendType.ROOT) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = if (rootGranted) Icons.Rounded.Security else Icons.Rounded.Lock,
                        contentDescription = if (rootGranted) "Root unlocked" else "Root locked (read-only)",
                        tint = if (rootGranted) ext.rootAccent else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(13.dp)
                    )
                    if (!rootGranted && !isUltraNarrowPane) {
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "RO",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = style.monoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                if (state.selectedIds.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "${state.selectedIds.size}✓",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                }
                if (!isNarrowPane) {
                    if (state.viewMode == PaneViewMode.TREE) {
                        IconButton(
                            onClick = onCollapseAll,
                            modifier = Modifier.testTag("${tagPrefix}_collapse_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.UnfoldLess,
                                contentDescription = "Collapse all folders",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onPlayFolder,
                        modifier = Modifier.testTag("${tagPrefix}_play_folder_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play audio in folder",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenStorageSheet,
                        modifier = Modifier.testTag("${tagPrefix}_storage_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = stringResource(R.string.cd_storage_drawer),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = onToggleSearch,
                        modifier = Modifier.testTag("${tagPrefix}_search_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.cd_search),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = onToggleGridView,
                        modifier = Modifier.testTag("${tagPrefix}_view_btn")
                    ) {
                        Icon(
                            imageVector = when (state.viewMode) {
                                PaneViewMode.TREE -> Icons.Rounded.AccountTree
                                PaneViewMode.GRID -> Icons.Rounded.GridView
                                PaneViewMode.LIST -> Icons.AutoMirrored.Rounded.Sort
                            },
                            contentDescription = stringResource(R.string.cd_toggle_view),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenSortSheet,
                        modifier = Modifier.testTag("${tagPrefix}_sort_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = "View and sort options",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    if (!isUltraNarrowPane) {
                        IconButton(
                            onClick = onOpenStorageSheet,
                            modifier = Modifier.testTag("${tagPrefix}_storage_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Storage,
                                contentDescription = stringResource(R.string.cd_storage_drawer),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onToggleSearch,
                        modifier = Modifier.testTag("${tagPrefix}_search_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.cd_search),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    if (!isUltraNarrowPane) {
                        IconButton(
                            onClick = onOpenSortSheet,
                            modifier = Modifier.testTag("${tagPrefix}_sort_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Sort,
                                contentDescription = "View and sort options",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Box {
                        IconButton(
                            onClick = { showPaneOverflowMenu = true },
                            modifier = Modifier.testTag("${tagPrefix}_more_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Pane actions",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showPaneOverflowMenu,
                            onDismissRequest = { showPaneOverflowMenu = false }
                        ) {
                            if (isUltraNarrowPane) {
                                DropdownMenuItem(
                                    text = { Text("Storage & Drives") },
                                    leadingIcon = { Icon(Icons.Rounded.Storage, contentDescription = null) },
                                    onClick = { showPaneOverflowMenu = false; onOpenStorageSheet() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Sort & View Options") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null) },
                                    onClick = { showPaneOverflowMenu = false; onOpenSortSheet() }
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        when (state.viewMode) {
                                            PaneViewMode.TREE -> "Switch to List / Grid"
                                            PaneViewMode.LIST -> "Switch to Grid"
                                            PaneViewMode.GRID -> "Switch to Tree"
                                        }
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = when (state.viewMode) {
                                            PaneViewMode.TREE -> Icons.Rounded.AccountTree
                                            PaneViewMode.GRID -> Icons.Rounded.GridView
                                            PaneViewMode.LIST -> Icons.AutoMirrored.Rounded.Sort
                                        },
                                        contentDescription = null
                                    )
                                },
                                onClick = { showPaneOverflowMenu = false; onToggleGridView() }
                            )
                            DropdownMenuItem(
                                text = { Text("Play Folder Audio") },
                                leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                                onClick = { showPaneOverflowMenu = false; onPlayFolder() }
                            )
                            if (state.viewMode == PaneViewMode.TREE) {
                                DropdownMenuItem(
                                    text = { Text("Collapse All Folders") },
                                    leadingIcon = { Icon(Icons.Rounded.UnfoldLess, contentDescription = null) },
                                    onClick = { showPaneOverflowMenu = false; onCollapseAll() }
                                )
                            }
                        }
                    }
                }
                if (onNavigateHome != null) {
                    IconButton(
                        onClick = onNavigateHome,
                        modifier = Modifier.testTag("${tagPrefix}_home_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Home,
                            contentDescription = "Go to ${if (state.id == PaneId.LEFT) "Pane A" else "Pane B"} home",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Compact Browser-Style Folder Tab Strip (slimmer profile with pinned actions)
            if (state.tabs.isNotEmpty() && onSelectTab != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = if (style.isGlassEnabled) 0.78f else 1f))
                        .padding(start = 4.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        state.tabs.forEachIndexed { idx, tab ->
                            val isSelected = idx == state.activeTabIndex
                            val tabBg by animateColorAsState(
                                targetValue = if (isSelected) ext.workingFolderHighlight.copy(alpha = if (ext.isDark) 0.22f else 0.14f)
                                else MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = if (style.isGlassEnabled) 0.55f else 0.75f),
                                animationSpec = PaneVaultMotion.colorTween(160),
                                label = "tab_bg"
                            )
                            val tabBorder by animateColorAsState(
                                targetValue = if (isSelected) ext.workingFolderHighlight.copy(alpha = 0.75f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                animationSpec = PaneVaultMotion.colorTween(160),
                                label = "tab_border"
                            )
                            val tabInteraction = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .sublimePressScale(tabInteraction, pressedScale = 0.96f)
                                    .clickable(
                                        interactionSource = tabInteraction,
                                        indication = null
                                    ) { onSelectTab(idx) }
                                    .testTag("${tagPrefix}_tab_$idx"),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    modifier = Modifier
                                        .height(24.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(tabBg)
                                        .border(
                                            width = if (isSelected) 0.85.dp else 0.5.dp,
                                            color = tabBorder,
                                            shape = RoundedCornerShape(5.dp)
                                        ),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(
                                                start = 6.dp,
                                                end = if (state.tabs.size > 1 && onCloseTab != null) 4.dp else 6.dp
                                            ),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(if (isSelected) 5.dp else 4.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isSelected) ext.workingFolderHighlight
                                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                                )
                                        )
                                        Text(
                                            text = tab.label.ifBlank { "Folder" },
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.sp,
                                                lineHeight = 12.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 112.dp)
                                        )
                                        if (state.tabs.size > 1 && onCloseTab != null) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .clickable { onCloseTab(idx) }
                                                    .padding(horizontal = 2.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "×",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = 11.sp,
                                                        lineHeight = 11.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    ),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(1.8.dp)
                                                .background(ext.workingFolderHighlight)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Hairline divider separating scrolling tabs from pinned controls
                    if (onAddTab != null || (onToggleBookmark != null && state.currentPath.isNotBlank())) {
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .width(1.dp)
                                .height(16.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        )
                    }

                    if (state.tabs.size > 1) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = ext.workingFolderHighlight.copy(alpha = 0.14f),
                            modifier = Modifier.padding(end = 2.dp)
                        ) {
                            Text(
                                text = "${state.tabs.size}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = style.monoFontFamily
                                ),
                                color = ext.workingFolderHighlight,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }

                    if (onAddTab != null) {
                        val addInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .sublimePressScale(addInteraction, pressedScale = 0.90f)
                                .clip(RoundedCornerShape(5.dp))
                                .clickable(interactionSource = addInteraction, indication = null, onClick = onAddTab)
                                .testTag("${tagPrefix}_add_tab_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = ext.badgeAccent.copy(alpha = 0.12f),
                                border = BorderStroke(0.5.dp, ext.badgeAccent.copy(alpha = 0.35f)),
                                modifier = Modifier.size(22.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "+",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 13.sp,
                                            lineHeight = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = ext.badgeAccent
                                    )
                                }
                            }
                        }
                    }

                    if (onToggleBookmark != null && state.currentPath.isNotBlank()) {
                        val starInteraction = remember { MutableInteractionSource() }
                        val starColor by animateColorAsState(
                            targetValue = if (isBookmarked) ext.badgeAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = PaneVaultMotion.colorTween(160),
                            label = "tab_star_color"
                        )
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .sublimePressScale(starInteraction, pressedScale = 0.90f)
                                .clip(RoundedCornerShape(5.dp))
                                .clickable(interactionSource = starInteraction, indication = null, onClick = onToggleBookmark)
                                .testTag("${tagPrefix}_bookmark_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = if (isBookmarked) ext.badgeAccent.copy(alpha = 0.16f) else Color.Transparent,
                                border = if (isBookmarked) BorderStroke(0.5.dp, ext.badgeAccent.copy(alpha = 0.45f)) else null,
                                modifier = Modifier.size(22.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = if (isBookmarked) "★" else "☆",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 12.sp,
                                            lineHeight = 12.sp
                                        ),
                                        color = starColor
                                    )
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), thickness = 0.5.dp)
            }

            // Target Path Bar (shows exact focused folder or archive destination with glowing highlight)
            if (showPathBar) {
                val wfAccent = ext.workingFolderHighlight
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (isActive) wfAccent.copy(alpha = if (style.isGlassEnabled) 0.14f else 0.08f)
                            else MaterialTheme.colorScheme.surfaceContainerLow
                        )
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.viewMode != PaneViewMode.TREE) {
                        IconButton(
                            onClick = onNavigateUp,
                            enabled = state.canNavigateUp,
                            modifier = Modifier.testTag("${tagPrefix}_up_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_parent_dir),
                                tint = if (state.canNavigateUp) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .padding(start = 6.dp, end = 6.dp)
                                .size(if (isActive) 8.dp else 6.dp)
                                .clip(CircleShape)
                                .background(if (isActive) wfAccent else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                        )
                    }

                    val breadcrumbScrollState = rememberScrollState()
                    LaunchedEffect(state.currentPath, state.breadcrumbs.size) {
                        breadcrumbScrollState.animateScrollTo(breadcrumbScrollState.maxValue)
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(breadcrumbScrollState),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (state.viewMode == PaneViewMode.TREE) {
                            // Show compact clickable parent trail + glowing active working folder pill
                            val crumbs = state.breadcrumbs
                            if (crumbs.size > 1) {
                                crumbs.dropLast(1).takeLast(2).forEach { parent ->
                                    Text(
                                        text = parent.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.84f),
                                        maxLines = 1,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable { onBreadcrumbClick(parent.path, parent.uri) }
                                            .padding(horizontal = 4.dp, vertical = 4.dp)
                                    )
                                    Text(
                                        text = "›",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (isActive) wfAccent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
                                border = BorderStroke(
                                    width = if (isActive) 1.dp else 0.75.dp,
                                    color = if (isActive) wfAccent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FolderOpen,
                                        contentDescription = null,
                                        tint = if (isActive) wfAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = state.currentLabel,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = style.monoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (isActive) wfAccent else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                }
                            }
                        } else {
                            state.breadcrumbs.forEachIndexed { idx, seg ->
                                val isLast = idx == state.breadcrumbs.lastIndex
                                if (isLast) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (isActive) wfAccent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
                                        border = BorderStroke(
                                            width = if (isActive) 1.dp else 0.75.dp,
                                            color = if (isActive) wfAccent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(50))
                                            .clickable { onBreadcrumbClick(seg.path, seg.uri) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isActive) wfAccent else MaterialTheme.colorScheme.outline)
                                            )
                                            Text(
                                                text = seg.label,
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontFamily = style.monoFontFamily,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = if (isActive) wfAccent else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        text = seg.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable { onBreadcrumbClick(seg.path, seg.uri) }
                                            .padding(horizontal = 3.dp, vertical = 4.dp),
                                        maxLines = 1
                                    )
                                    Text("›", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                                }
                            }
                        }
                    }

                    if (isCompactSideBySide && !isUltraNarrowPane) {
                        IconButton(
                            onClick = onOpenStorageSheet,
                            modifier = Modifier.testTag("${tagPrefix}_storage_compact_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Storage,
                                contentDescription = stringResource(R.string.cd_storage_drawer),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Optional Search Filter Strip with auto-focus, clear query button, and match counter
            val searchFocusRequester = remember { FocusRequester() }
            LaunchedEffect(state.isSearchVisible) {
                if (state.isSearchVisible) {
                    runCatching { searchFocusRequester.requestFocus() }
                }
            }
            AnimatedVisibility(visible = state.isSearchVisible) {
                val matchCount = if (state.viewMode == PaneViewMode.TREE) {
                    state.treeRows.count { it.isSearchMatch }
                } else {
                    state.files.size
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (state.searchQuery.isEmpty()) {
                            Text(
                                text = "Filter folder items…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        BasicTextField(
                            value = state.searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(searchFocusRequester)
                                .testTag("${tagPrefix}_search_input")
                        )
                    }
                    if (state.searchQuery.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            modifier = Modifier.padding(end = 4.dp)
                        ) {
                            Text(
                                text = "$matchCount",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = style.monoFontFamily),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        IconButton(
                            onClick = { onSearchQueryChange("") },
                            modifier = Modifier.testTag("${tagPrefix}_search_clear_btn")
                        ) {
                            Icon(Icons.Rounded.UnfoldLess, contentDescription = "Clear filter text", modifier = Modifier.size(15.dp))
                        }
                    }
                    IconButton(onClick = onToggleSearch) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close), modifier = Modifier.size(16.dp))
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Opposite-Pane File Info Inspector Panel (when user requests "Info in Opposite Pane")
            state.pinnedInfo?.let { info ->
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "INFO • ${info.node.name}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = onDismissPinnedInfo,
                                modifier = Modifier.testTag("${tagPrefix}_close_pinned_info")
                            ) {
                                Icon(Icons.Rounded.Close, "Close info", modifier = Modifier.size(16.dp))
                            }
                        }
                        Text(
                            text = if (info.node.isDirectory) {
                                "Folder • ${info.itemCount ?: 0} items • ${FileClassifier.formatBytes(info.totalDirSize ?: 0L)}"
                            } else {
                                "${FileClassifier.formatBytes(info.node.sizeBytes)} • ${info.node.mimeType}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "Path: ${info.node.path}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Modified: ${FileClassifier.formatDateFull(info.node.lastModifiedMillis)} • Perm: ${info.node.permissions}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        if (info.md5.isNotBlank() && info.md5 != "—") {
                            Text(
                                text = "MD5: ${info.md5.take(18)}…",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = style.monoFontFamily),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1
                            )
                        }
                        if (info.sha256.isNotBlank() && info.sha256 != "—") {
                            Text(
                                text = "SHA256: ${info.sha256.take(18)}…",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = style.monoFontFamily),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Main Folder Body: Hierarchical Tree View / Flat List / Grid View
            val bodyDensity = LocalDensity.current
            val paneWidthPx = with(bodyDensity) { paneWidthDp.toPx() }
            val swipeThresholdPx = computeSwipeBackThresholdPx(paneWidthPx, bodyDensity.density)
            val canSwipeBack = state.historyBackStack.isNotEmpty() ||
                state.canNavigateUp ||
                (state.viewMode == PaneViewMode.TREE && state.expandedKeys.isNotEmpty())
            val swipeBackLabel = state.historyBackStack.lastOrNull()?.label?.ifBlank { null } ?: "Previous"
            var swipeBackDx by remember(state.id) { mutableFloatStateOf(0f) }
            val latestOnSwipeBack by rememberUpdatedState(onSwipeBackFolder)

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(state.id, canSwipeBack, swipeThresholdPx) {
                        if (!canSwipeBack) return@pointerInput
                        val touchSlop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val pointerId = down.id
                            var totalDx = 0f
                            var totalDy = 0f
                            var horizontalLocked = false
                            var aborted = false
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                    if (!change.pressed) break
                                    val delta = change.positionChange()
                                    totalDx += delta.x
                                    totalDy += delta.y
                                    if (!horizontalLocked) {
                                        if (abs(totalDy) > touchSlop && abs(totalDy) >= abs(totalDx)) {
                                            aborted = true
                                            break
                                        }
                                        if (totalDx < -touchSlop && abs(totalDx) > abs(totalDy) * 1.35f) {
                                            horizontalLocked = true
                                        } else if (totalDx > touchSlop * 1.5f) {
                                            aborted = true
                                            break
                                        }
                                    }
                                    if (horizontalLocked) {
                                        change.consume()
                                        swipeBackDx = (-totalDx).coerceIn(0f, swipeThresholdPx * 1.35f)
                                    }
                                }
                            } finally {
                                val triggered = horizontalLocked && !aborted && swipeBackDx >= swipeThresholdPx
                                swipeBackDx = 0f
                                if (triggered) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    latestOnSwipeBack()
                                }
                            }
                        }
                    }
            ) {
                AnimatedContent(
                    targetState = state.viewMode,
                    transitionSpec = { PaneVaultMotion.viewModeTransform() },
                    label = "pane_view_mode_transition"
                ) { activeViewMode ->
                when (activeViewMode) {
                    PaneViewMode.TREE -> {
                        val highlightSets = remember(state.treeRows, state.selectedIds, state.focusedDirKey) {
                            computeDescendantHighlightSets(
                                rows = state.treeRows,
                                selectedIds = state.selectedIds,
                                focusedDirKey = state.focusedDirKey
                            )
                        }
                        LazyColumn(
                            contentPadding = PaddingValues(vertical = 4.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("${tagPrefix}_tree_list")
                        ) {
                            items(
                                items = state.treeRows,
                                key = { "${it.parentKey ?: "root"}|${it.key}|${it.depth}" },
                                contentType = { row ->
                                    when {
                                        row.isDriveRoot -> "drive"
                                        row.node.isDirectory -> "dir"
                                        row.isArchiveContainer -> "archive"
                                        else -> "file"
                                    }
                                }
                            ) { row ->
                                val infoKey = if (row.isDriveRoot) "drive:${row.key}" else "node:${row.node.id}"
                                val isInfoExpanded = infoKey in state.expandedInfoKeys
                                val isDirectlySelected = !row.isDriveRoot && row.node.id in state.selectedIds
                                val isFocusedDir = row.key == state.focusedDirKey
                                val isDescendantOfSelected = row.key in highlightSets.descendantsOfSelected
                                val isDescendantOfFocusedDir = row.key in highlightSets.descendantsOfFocusedDir
                                VaultTreeRow(
                                    row = row,
                                    isSelected = isDirectlySelected,
                                    isFocusedDir = isFocusedDir,
                                    isDescendantOfSelected = isDescendantOfSelected,
                                    isDescendantOfFocusedDir = isDescendantOfFocusedDir,
                                    searchQuery = state.searchQuery,
                                    isActivePane = isActive,
                                    isLastFocusedNode = !row.isDriveRoot && row.node.id == state.lastFocusedNodeId,
                                    selectionMode = state.selectedIds.isNotEmpty(),
                                    isCompact = isNarrowPane,
                                    isUltraNarrow = isUltraNarrowPane,
                                    isLockedRoot = row.node.backend == BackendType.ROOT && !rootGranted,
                                    showInfoToggle = showInlineInfoToggle && onToggleInlineInfo != null,
                                    isInfoExpanded = isInfoExpanded,
                                    telemetry = inlineTelemetry[infoKey],
                                    onToggleInfo = {
                                        onToggleInlineInfo?.invoke(
                                            infoKey,
                                            row.node,
                                            row.isDriveRoot,
                                            row.totalBytes,
                                            row.freeBytes
                                        )
                                    },
                                    onCopyTelemetryText = onCopyTelemetryText,
                                    onClick = { onTreeRowClick(row) },
                                    onLongClickAt = { ax, ay ->
                                        if (onTreeRowLongClickAt != null) onTreeRowLongClickAt(row, ax, ay)
                                        else onTreeRowLongClick(row)
                                    },
                                    onToggleSelect = { onToggleSelect(row.node.id) },
                                    onRangeSelect = { onRangeSelect(row.node.id) }
                                )
                            }
                        }
                    }

                    PaneViewMode.GRID -> {
                        if (state.isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(26.dp).align(Alignment.Center))
                        } else if (state.files.isEmpty()) {
                            EmptyPaneState(
                                isCompactSideBySide = isNarrowPane || isShortPane,
                                isFiltered = state.searchQuery.isNotBlank(),
                                searchQuery = state.searchQuery,
                                canGoUp = state.canNavigateUp,
                                onClearSearch = { onSearchQueryChange("") },
                                onNavigateUp = onNavigateUp,
                                onOpenStorageSheet = onOpenStorageSheet,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = adaptiveGridMinCellSizeDp(paneWidthDp.value).dp),
                                contentPadding = PaddingValues(if (isUltraNarrowPane) 4.dp else 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(if (isUltraNarrowPane) 4.dp else 5.dp),
                                verticalArrangement = Arrangement.spacedBy(if (isUltraNarrowPane) 4.dp else 5.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = state.files,
                                    key = { it.id },
                                    contentType = { if (it.isDirectory) "dir" else "file" }
                                ) { node ->
                                    val infoKey = "node:${node.id}"
                                    val isInfoExpanded = infoKey in state.expandedInfoKeys
                                    FileGridCard(
                                        node = node,
                                        isSelected = node.id in state.selectedIds,
                                        isFocused = node.id == state.lastFocusedNodeId,
                                        isLockedRoot = node.backend == BackendType.ROOT && !rootGranted,
                                        showInfoToggle = showInlineInfoToggle && onToggleInlineInfo != null,
                                        isInfoExpanded = isInfoExpanded,
                                        telemetry = inlineTelemetry[infoKey],
                                        onToggleInfo = {
                                            onToggleInlineInfo?.invoke(infoKey, node, false, 0L, 0L)
                                        },
                                        onCopyTelemetryText = onCopyTelemetryText,
                                        onClick = { onItemClick(node) },
                                        onLongClickAt = { ax, ay ->
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            if (onItemLongClickAt != null) onItemLongClickAt(node, ax, ay)
                                            else onItemLongClick(node)
                                        },
                                        onToggleSelect = { onToggleSelect(node.id) },
                                        onRangeSelect = { onRangeSelect(node.id) }
                                    )
                                }
                            }
                        }
                    }

                    PaneViewMode.LIST -> {
                        if (state.isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(26.dp).align(Alignment.Center))
                        } else if (state.errorMessage != null) {
                            Text(
                                text = state.errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.align(Alignment.Center).padding(16.dp)
                            )
                        } else if (state.files.isEmpty()) {
                            EmptyPaneState(
                                isCompactSideBySide = isNarrowPane || isShortPane,
                                isFiltered = state.searchQuery.isNotBlank(),
                                searchQuery = state.searchQuery,
                                canGoUp = state.canNavigateUp,
                                onClearSearch = { onSearchQueryChange("") },
                                onNavigateUp = onNavigateUp,
                                onOpenStorageSheet = onOpenStorageSheet,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(vertical = 2.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = state.files,
                                    key = { it.id },
                                    contentType = { if (it.isDirectory) "dir" else "file" }
                                ) { node ->
                                    val infoKey = "node:${node.id}"
                                    val isInfoExpanded = infoKey in state.expandedInfoKeys
                                    FileListRow(
                                        node = node,
                                        isSelected = node.id in state.selectedIds,
                                        isFocused = node.id == state.lastFocusedNodeId,
                                        selectionMode = state.selectedIds.isNotEmpty(),
                                        isCompact = isNarrowPane,
                                        isUltraNarrow = isUltraNarrowPane,
                                        isLockedRoot = node.backend == BackendType.ROOT && !rootGranted,
                                        showInfoToggle = showInlineInfoToggle && onToggleInlineInfo != null,
                                        isInfoExpanded = isInfoExpanded,
                                        telemetry = inlineTelemetry[infoKey],
                                        onToggleInfo = {
                                            onToggleInlineInfo?.invoke(infoKey, node, false, 0L, 0L)
                                        },
                                        onCopyTelemetryText = onCopyTelemetryText,
                                        onClick = { onItemClick(node) },
                                        onLongClickAt = { ax, ay ->
                                            if (onItemLongClickAt != null) onItemLongClickAt(node, ax, ay)
                                            else onItemLongClick(node)
                                        },
                                        onToggleSelect = { onToggleSelect(node.id) },
                                        onRangeSelect = { onRangeSelect(node.id) }
                                    )
                                }
                            }
                        }
                    }
                }
                }

                if (swipeBackDx > 6f) {
                    val ready = swipeBackDx >= swipeThresholdPx
                    val progress = (swipeBackDx / swipeThresholdPx).coerceIn(0f, 1f)
                    Surface(
                        color = if (ready) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = if (ready) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp),
                        tonalElevation = 6.dp,
                        shadowElevation = 6.dp,
                        border = BorderStroke(
                            1.dp,
                            if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .graphicsLayer { alpha = (0.35f + progress * 0.65f).coerceIn(0f, 1f) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Revert to $swipeBackLabel",
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = swipeBackLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Compact Pane Footer Status Strip
            if (showPaneFooter && !isShortPane) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val count = state.files.size
                    val selectedCount = state.selectedIds.size
                    val totalBytes = remember(state.files) {
                        state.files.sumOf { if (it.isDirectory) 0L else it.sizeBytes }
                    }
                    val selectedBytes = remember(state.files, state.selectedIds) {
                        if (selectedCount == 0) 0L
                        else state.files.sumOf { if (it.id in state.selectedIds && !it.isDirectory) it.sizeBytes else 0L }
                    }
                    val leftStatus = buildString {
                        append(if (state.viewMode == PaneViewMode.TREE) "TREE • $count" else "$count items")
                        if (selectedCount > 0) {
                            append(" • $selectedCount sel")
                        }
                    }
                    val rightStatus = if (selectedCount > 0 && selectedBytes > 0L) {
                        "${FileClassifier.formatBytes(selectedBytes)} / ${FileClassifier.formatBytes(totalBytes)}"
                    } else {
                        FileClassifier.formatBytes(totalBytes)
                    }
                    Text(
                        text = leftStatus,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = LocalPaneVaultStyle.current.monoFontFamily),
                        color = if (selectedCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = rightStatus,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = LocalPaneVaultStyle.current.monoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
        }
    }
}

private data class TreeDescendantHighlights(
    val descendantsOfSelected: Set<String> = emptySet(),
    val descendantsOfFocusedDir: Set<String> = emptySet()
)

/**
 * Computes separate descendant highlight sets for normal selection and active focused folder
 * without ever mutating [selectedIds]. Works recursively to arbitrary nesting depth.
 */
private fun computeDescendantHighlightSets(
    rows: List<TreeRow>,
    selectedIds: Set<String>,
    focusedDirKey: String?
): TreeDescendantHighlights {
    if (rows.isEmpty() || (selectedIds.isEmpty() && focusedDirKey == null)) {
        return TreeDescendantHighlights()
    }
    val parentByKey = HashMap<String, String?>(rows.size)
    val idByKey = HashMap<String, String>(rows.size)
    val keyIsContainer = HashMap<String, Boolean>(rows.size)
    rows.forEach { row ->
        parentByKey[row.key] = row.parentKey
        idByKey[row.key] = row.node.id
        keyIsContainer[row.key] = row.isDriveRoot || row.node.isDirectory || row.isArchiveContainer
    }
    val descSelected = HashSet<String>()
    val descFocused = HashSet<String>()
    rows.forEach { row ->
        var cursor = row.parentKey
        var hops = 0
        var matchedSelected = false
        var matchedFocused = false
        while (cursor != null && hops < 64 && (!matchedSelected || !matchedFocused)) {
            val isContainer = keyIsContainer[cursor] == true
            if (isContainer) {
                val ancestorNodeId = idByKey[cursor]
                if (!matchedSelected && selectedIds.isNotEmpty() && ancestorNodeId != null && ancestorNodeId in selectedIds) {
                    matchedSelected = true
                }
                if (!matchedFocused && focusedDirKey != null && cursor == focusedDirKey) {
                    matchedFocused = true
                }
            }
            cursor = parentByKey[cursor]
            hops++
        }
        if (matchedSelected) descSelected.add(row.key)
        if (matchedFocused) descFocused.add(row.key)
    }
    return TreeDescendantHighlights(
        descendantsOfSelected = descSelected,
        descendantsOfFocusedDir = descFocused
    )
}

/**
 * Shifts a color's HSV hue so a selected folder containing children gets a distinct luminous hue
 * relative to idle or empty folders while harmonizing with the active theme palette.
 */
private fun shiftColorHue(
    color: Color,
    hueShiftDegrees: Float,
    saturationBoost: Float = 1.15f,
    valueFloor: Float = 0f
): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(color.toArgb(), hsv)
    hsv[0] = (hsv[0] + hueShiftDegrees + 360f) % 360f
    hsv[1] = (hsv[1] * saturationBoost).coerceIn(0.28f, 0.92f)
    if (valueFloor > 0f && hsv[2] < valueFloor) hsv[2] = valueFloor
    return Color(android.graphics.Color.HSVToColor((color.alpha * 255f).toInt().coerceIn(0, 255), hsv))
}

private fun buildHighlightedNodeName(
    name: String,
    query: String,
    highlightBg: Color,
    highlightFg: Color
): AnnotatedString {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return AnnotatedString(name)
    return buildAnnotatedString {
        append(name)
        var start = 0
        while (start < name.length) {
            val idx = name.indexOf(trimmed, startIndex = start, ignoreCase = true)
            if (idx < 0) break
            val end = (idx + trimmed.length).coerceAtMost(name.length)
            addStyle(
                style = SpanStyle(
                    background = highlightBg,
                    color = highlightFg,
                    fontWeight = FontWeight.Bold
                ),
                start = idx,
                end = end
            )
            start = end
        }
    }
}

/**
 * Modern PaneVault hierarchical tree row featuring:
 * - Three cleanly separated highlight states:
 *   1. Selected (direct click/multi-select & focused current directory)
 *   2. Descendant (recursive subtree highlight from a selected/focused ancestor without mutating selectedIds)
 *   3. Search Match (direct matches & ancestor propagation from deep matches)
 * - Hue-shifted background with diagonal glossy shine on selected folders containing files/folders
 * - Soft curved Canvas branch connectors colored by highlight state
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultTreeRow(
    row: TreeRow,
    isSelected: Boolean,
    isFocusedDir: Boolean,
    isDescendantOfSelected: Boolean,
    isDescendantOfFocusedDir: Boolean,
    searchQuery: String,
    isActivePane: Boolean,
    isLastFocusedNode: Boolean,
    selectionMode: Boolean,
    isCompact: Boolean,
    isUltraNarrow: Boolean = false,
    isLockedRoot: Boolean = false,
    showInfoToggle: Boolean,
    isInfoExpanded: Boolean,
    telemetry: InlineTelemetry?,
    onToggleInfo: () -> Unit,
    onCopyTelemetryText: ((String, String) -> Unit)?,
    onClick: () -> Unit,
    onLongClickAt: (Int?, Int?) -> Unit,
    onToggleSelect: () -> Unit,
    onRangeSelect: () -> Unit
) {
    val ext = LocalPaneVaultColors.current
    val style = LocalPaneVaultStyle.current
    val listScale = style.fileListFontScale
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var rowCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val baseHeightDp = ((if (row.isDriveRoot) 48f else 40f) * listScale).coerceIn(36f, 68f).dp
    val rowCorner = RoundedCornerShape(if (row.isDriveRoot) 10.dp else 8.dp)

    // Semantic highlight palettes for the three separate states:
    val wfAccent = ext.workingFolderHighlight
    val currentDirPopulated = isFocusedDir && (row.node.isDirectory || row.isArchiveContainer || row.isDriveRoot) && row.hasChildren
    val currentDirHueAccent = remember(wfAccent, ext.isDark) {
        shiftColorHue(
            color = wfAccent,
            hueShiftDegrees = -38f,
            saturationBoost = if (ext.isDark) 1.18f else 1.12f,
            valueFloor = if (ext.isDark) 0.78f else 0.56f
        )
    }
    val activeDirAccent = if (currentDirPopulated) currentDirHueAccent else wfAccent
    val descendantDirAccent = remember(wfAccent, ext.isDark) {
        shiftColorHue(
            color = wfAccent,
            hueShiftDegrees = -38f,
            saturationBoost = 1.05f,
            valueFloor = if (ext.isDark) 0.70f else 0.52f
        )
    }
    val searchAccent = ext.archiveColor
    val isDirectSearchMatch = row.isSearchMatch && searchQuery.isNotBlank()
    val isSearchAncestor = row.hasSearchMatchDescendant && !isDirectSearchMatch && searchQuery.isNotBlank()

    // Direct selection & current directory states always stay distinct from Descendant and Search Match
    val showAsSelected = isSelected
    val showAsFocusedDir = isFocusedDir
    val showAsDescendant = !showAsSelected && !showAsFocusedDir && (isDescendantOfSelected || isDescendantOfFocusedDir)
    val showAsIndependentFile = !row.node.isDirectory && !row.isDriveRoot && !showAsSelected && isLastFocusedNode

    val guideColor = when {
        isDirectSearchMatch || isSearchAncestor -> searchAccent.copy(alpha = 0.78f)
        isDescendantOfSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
        showAsFocusedDir && isActivePane -> activeDirAccent.copy(alpha = 0.88f)
        isDescendantOfFocusedDir -> descendantDirAccent.copy(alpha = if (isActivePane) 0.70f else 0.45f)
        showAsFocusedDir -> activeDirAccent.copy(alpha = 0.70f)
        else -> ext.treeLineColor.copy(alpha = 0.40f)
    }

    val indentWidthDp = when {
        isUltraNarrow -> 10.dp
        isCompact -> 14.dp
        else -> 18.dp
    }
    val folderTint = when {
        row.isVirtualArchiveEntry -> ext.archiveColor.copy(alpha = 0.9f)
        currentDirPopulated -> currentDirHueAccent
        isDescendantOfFocusedDir && !showAsSelected -> descendantDirAccent.copy(alpha = 0.90f)
        isSearchAncestor -> searchAccent
        else -> ext.folderColor
    }
    val infoAccent = when {
        row.isDriveRoot && row.node.backend == BackendType.ROOT -> ext.rootAccent
        row.isArchiveContainer -> ext.archiveColor
        showAsFocusedDir -> activeDirAccent
        isDirectSearchMatch || isSearchAncestor -> searchAccent
        row.node.isDirectory -> folderTint
        else -> ext.badgeAccent
    }

    // Background brush gives selected populated folders a distinct shifted hue + aesthetic luminous shine
    val rowBgBrush: Brush = when {
        showAsSelected -> Brush.horizontalGradient(
            colors = listOf(
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (style.isGlassEnabled) 0.72f else 0.88f),
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (style.isGlassEnabled) 0.50f else 0.68f)
            )
        )
        currentDirPopulated && isActivePane -> Brush.linearGradient(
            colors = listOf(
                currentDirHueAccent.copy(alpha = if (ext.isDark) 0.30f else 0.22f),
                activeDirAccent.copy(alpha = if (ext.isDark) 0.16f else 0.11f),
                wfAccent.copy(alpha = if (ext.isDark) 0.22f else 0.15f)
            )
        )
        currentDirPopulated -> Brush.linearGradient(
            colors = listOf(
                currentDirHueAccent.copy(alpha = if (ext.isDark) 0.18f else 0.13f),
                wfAccent.copy(alpha = if (ext.isDark) 0.10f else 0.07f)
            )
        )
        showAsFocusedDir && isActivePane -> Brush.horizontalGradient(
            colors = listOf(
                wfAccent.copy(alpha = if (style.isGlassEnabled) 0.26f else 0.18f),
                wfAccent.copy(alpha = if (style.isGlassEnabled) 0.14f else 0.09f)
            )
        )
        showAsFocusedDir -> SolidColor(wfAccent.copy(alpha = if (style.isGlassEnabled) 0.12f else 0.08f))
        isDirectSearchMatch -> Brush.horizontalGradient(
            colors = listOf(
                searchAccent.copy(alpha = if (ext.isDark) 0.24f else 0.18f),
                searchAccent.copy(alpha = if (ext.isDark) 0.10f else 0.07f)
            )
        )
        showAsDescendant && isDescendantOfSelected -> SolidColor(
            MaterialTheme.colorScheme.primary.copy(alpha = if (style.isGlassEnabled) 0.13f else 0.085f)
        )
        showAsDescendant && isDescendantOfFocusedDir -> SolidColor(
            descendantDirAccent.copy(alpha = if (style.isGlassEnabled) 0.11f else 0.07f)
        )
        isSearchAncestor -> SolidColor(searchAccent.copy(alpha = if (ext.isDark) 0.09f else 0.06f))
        showAsIndependentFile -> SolidColor(wfAccent.copy(alpha = 0.10f))
        isHovered -> SolidColor(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f))
        row.isDriveRoot -> SolidColor(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = if (style.isGlassEnabled) 0.56f else 0.92f))
        else -> SolidColor(Color.Transparent)
    }

    val borderBrush: Brush? = when {
        showAsSelected -> SolidColor(MaterialTheme.colorScheme.primary.copy(alpha = 0.68f))
        currentDirPopulated && isActivePane -> Brush.linearGradient(
            colors = listOf(
                currentDirHueAccent.copy(alpha = 0.85f),
                Color.White.copy(alpha = if (ext.isDark) 0.45f else 0.65f),
                wfAccent.copy(alpha = 0.60f)
            )
        )
        currentDirPopulated -> SolidColor(currentDirHueAccent.copy(alpha = 0.46f))
        showAsFocusedDir && isActivePane -> SolidColor(wfAccent.copy(alpha = 0.55f))
        showAsFocusedDir -> SolidColor(wfAccent.copy(alpha = 0.28f))
        isDirectSearchMatch -> SolidColor(searchAccent.copy(alpha = 0.68f))
        isSearchAncestor -> SolidColor(searchAccent.copy(alpha = 0.30f))
        showAsDescendant && isDescendantOfSelected -> SolidColor(MaterialTheme.colorScheme.primary.copy(alpha = 0.20f))
        showAsDescendant && isDescendantOfFocusedDir && isHovered -> SolidColor(descendantDirAccent.copy(alpha = 0.28f))
        showAsIndependentFile -> SolidColor(wfAccent.copy(alpha = 0.30f))
        row.isDriveRoot -> SolidColor(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        else -> null
    }
    val borderWidth = when {
        showAsSelected || (currentDirPopulated && isActivePane) -> 1.15.dp
        showAsFocusedDir && isActivePane -> 1.dp
        isDirectSearchMatch -> 0.95.dp
        else -> 0.75.dp
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isLockedRoot) 0.50f else 1f)
            .padding(
                horizontal = if (row.isDriveRoot) 6.dp else 4.dp,
                vertical = if (row.isDriveRoot) 3.dp else 1.dp
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .sublimePressScale(interactionSource, pressedScale = 0.988f)
                .clip(rowCorner)
                .background(rowBgBrush)
                .then(
                    if (borderBrush != null) {
                        Modifier.border(borderWidth, borderBrush, rowCorner)
                    } else {
                        Modifier
                    }
                )
        ) {
            // Aesthetic diagonal top sheen & luminous glow strictly for the selected/current folder containing items
            if (currentDirPopulated) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (ext.isDark) 0.14f else 0.38f),
                                    Color.Transparent,
                                    currentDirHueAccent.copy(alpha = if (ext.isDark) 0.08f else 0.05f)
                                )
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    currentDirHueAccent.copy(alpha = if (isActivePane) 0.85f else 0.45f),
                                    Color.White.copy(alpha = if (ext.isDark) 0.60f else 0.85f),
                                    currentDirHueAccent.copy(alpha = if (isActivePane) 0.75f else 0.40f),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = baseHeightDp)
                    .onGloballyPositioned { rowCoords = it }
                    .desktopPointerItem(
                        interactionSource = interactionSource,
                        onSecondaryClick = {
                            val pos = rowCoords?.positionInWindow()
                            onLongClickAt(pos?.x?.plus(80)?.toInt(), pos?.y?.plus(24)?.toInt())
                        },
                        onSecondaryClickAt = { wx, wy -> onLongClickAt(wx, wy) },
                        onCtrlClick = { if (!row.isDriveRoot) onToggleSelect() },
                        onShiftClick = { if (!row.isDriveRoot) onRangeSelect() },
                        key1 = row.key
                    )
                    .combinedClickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(),
                        onClick = onClick,
                        onLongClick = {
                            val pos = rowCoords?.positionInWindow()
                            onLongClickAt(pos?.x?.plus(96)?.toInt(), pos?.y?.plus(28)?.toInt())
                        }
                    )
                    .padding(end = 8.dp)
                    .testTag("tree_row_${row.node.name}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left edge indicator distinguishes Selected, Current Dir, Descendant, and Search Match cleanly
                val stripColor = when {
                    showAsSelected -> MaterialTheme.colorScheme.primary
                    showAsFocusedDir && isActivePane -> activeDirAccent
                    showAsFocusedDir -> activeDirAccent.copy(alpha = 0.60f)
                    isDirectSearchMatch -> searchAccent
                    showAsIndependentFile -> wfAccent.copy(alpha = 0.72f)
                    showAsDescendant && isDescendantOfSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    showAsDescendant && isDescendantOfFocusedDir -> descendantDirAccent.copy(alpha = 0.40f)
                    isSearchAncestor -> searchAccent.copy(alpha = 0.50f)
                    else -> Color.Transparent
                }
                if (stripColor != Color.Transparent && !row.isDriveRoot) {
                    val animatedStripColor by animateColorAsState(
                        targetValue = stripColor,
                        animationSpec = PaneVaultMotion.colorTween(160),
                        label = "tree_strip_color"
                    )
                    val stripWidth = when {
                        showAsSelected || (currentDirPopulated && isActivePane) -> 3.5.dp
                        showAsFocusedDir || isDirectSearchMatch -> 3.dp
                        showAsDescendant || isSearchAncestor -> 2.dp
                        else -> 2.5.dp
                    }
                    val stripHeightFraction = when {
                        showAsSelected || currentDirPopulated -> 0.72f
                        showAsFocusedDir || isDirectSearchMatch -> 0.62f
                        showAsDescendant -> 0.85f
                        else -> 0.48f
                    }
                    Box(
                        modifier = Modifier
                            .width(stripWidth)
                            .height(baseHeightDp * stripHeightFraction)
                            .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                            .background(
                                if (currentDirPopulated && isActivePane) {
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = if (ext.isDark) 0.70f else 0.85f),
                                            currentDirHueAccent,
                                            wfAccent
                                        )
                                    )
                                } else {
                                    SolidColor(animatedStripColor)
                                }
                            )
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                }

                // Smooth curved branch guides drawn with Canvas
                if (row.depth > 0) {
                    Row(modifier = Modifier.height(baseHeightDp)) {
                        for (col in 0 until row.depth) {
                            val isCurrentConnector = col == row.depth - 1
                            val ancestorContinues = if (!isCurrentConnector) {
                                row.ancestorContinues.getOrElse(col) { false }
                            } else {
                                false
                            }
                            Canvas(
                                modifier = Modifier
                                    .width(indentWidthDp)
                                    .fillMaxHeight()
                            ) {
                                val cx = size.width * 0.5f
                                val cy = size.height * 0.5f
                                val strokeW = if (isDirectSearchMatch || isSearchAncestor || (isDescendantOfFocusedDir && isActivePane)) 1.35.dp.toPx() else 1.15.dp.toPx()
                                val curveRadius = minOf(size.width * 0.42f, cy * 0.55f)
                                if (isCurrentConnector) {
                                    val elbowPath = Path().apply {
                                        moveTo(cx, 0f)
                                        lineTo(cx, (cy - curveRadius).coerceAtLeast(0f))
                                        quadraticTo(
                                            cx, cy,
                                            (cx + curveRadius).coerceAtMost(size.width), cy
                                        )
                                        lineTo(size.width - 1.dp.toPx(), cy)
                                    }
                                    drawPath(
                                        path = elbowPath,
                                        color = guideColor,
                                        style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                    )
                                    if (!row.isLastChild) {
                                        drawLine(
                                            color = guideColor,
                                            start = Offset(cx, (cy - curveRadius).coerceAtLeast(0f)),
                                            end = Offset(cx, size.height),
                                            strokeWidth = strokeW,
                                            cap = StrokeCap.Round
                                        )
                                    }
                                } else if (ancestorContinues) {
                                    drawLine(
                                        color = guideColor.copy(alpha = 0.55f),
                                        start = Offset(cx, 0f),
                                        end = Offset(cx, size.height),
                                        strokeWidth = strokeW,
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.width(8.dp))
                }

                // Rounded animated chevron disclosure indicator on drives, folders, and archives
                if (row.isDriveRoot || row.node.isDirectory || row.isArchiveContainer) {
                    Box(
                        modifier = Modifier.size(18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (row.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(12.dp),
                                strokeWidth = 1.6.dp,
                                color = if (currentDirPopulated) currentDirHueAccent else MaterialTheme.colorScheme.primary
                            )
                        } else {
                            TreeDisclosureChevron(
                                expanded = row.isExpanded,
                                isActive = showAsFocusedDir || row.isExpanded || isSearchAncestor,
                                accentColor = when {
                                    row.isArchiveContainer -> ext.archiveColor
                                    currentDirPopulated -> currentDirHueAccent
                                    isSearchAncestor -> searchAccent
                                    else -> MaterialTheme.colorScheme.primary
                                },
                                idleColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(if (showInfoToggle) 2.dp else 5.dp))
                } else if (!showInfoToggle) {
                    Spacer(modifier = Modifier.width(6.dp))
                }

                if (showInfoToggle) {
                    InlineInfoTogglePoint(
                        expanded = isInfoExpanded,
                        isLoading = telemetry?.isLoading == true,
                        accentColor = infoAccent,
                        itemName = row.node.name,
                        onClick = onToggleInfo,
                        tag = "info_toggle_tree_${row.node.name}"
                    )
                }

                val iconSizeDp = ((if (isCompact) 19f else 21f) * listScale).coerceIn(16f, 34f)
                // Node Icon (Drive badge / Open-Closed Folder / Archive Container / Thumbnail)
                when {
                    row.isDriveRoot -> {
                        val driveIcon = when {
                            row.node.backend == BackendType.ROOT && isLockedRoot -> Icons.Rounded.Lock
                            row.node.backend == BackendType.ROOT -> Icons.Rounded.Security
                            row.node.backend == BackendType.SAF -> Icons.Rounded.PhoneAndroid
                            else -> Icons.Rounded.Storage
                        }
                        val driveColor = when {
                            isLockedRoot -> MaterialTheme.colorScheme.outline
                            isSearchAncestor -> searchAccent
                            currentDirPopulated -> currentDirHueAccent
                            row.node.backend == BackendType.ROOT -> ext.rootAccent
                            row.node.backend == BackendType.SAF -> MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.primary
                        }
                        Box(
                            modifier = Modifier
                                .size((iconSizeDp + 7f).dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(driveColor.copy(alpha = if (currentDirPopulated || isSearchAncestor) 0.22f else 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = driveIcon,
                                contentDescription = null,
                                tint = driveColor,
                                modifier = Modifier.size((iconSizeDp - 2f).dp)
                            )
                        }
                    }
                    row.isArchiveContainer -> {
                        val archTint = if (currentDirPopulated) currentDirHueAccent else ext.archiveColor
                        Box(
                            modifier = Modifier
                                .size((iconSizeDp + 5f).dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(archTint.copy(alpha = if (row.isExpanded || currentDirPopulated) 0.24f else 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (row.isExpanded) Icons.Rounded.FolderOpen else Icons.Rounded.FolderZip,
                                contentDescription = null,
                                tint = archTint,
                                modifier = Modifier.size((iconSizeDp - 2f).dp)
                            )
                        }
                    }
                    row.node.isDirectory -> {
                        val showHalo = currentDirPopulated || isSearchAncestor || isDirectSearchMatch
                        if (showHalo) {
                            Box(
                                modifier = Modifier
                                    .size((iconSizeDp + 6f).dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(
                                        when {
                                            currentDirPopulated -> currentDirHueAccent.copy(alpha = if (ext.isDark) 0.26f else 0.18f)
                                            else -> searchAccent.copy(alpha = if (ext.isDark) 0.22f else 0.15f)
                                        }
                                    )
                                    .border(
                                        0.75.dp,
                                        when {
                                            currentDirPopulated -> currentDirHueAccent.copy(alpha = 0.60f)
                                            else -> searchAccent.copy(alpha = 0.50f)
                                        },
                                        RoundedCornerShape(7.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (row.isExpanded) Icons.Rounded.FolderOpen else Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = if (currentDirPopulated) currentDirHueAccent else searchAccent,
                                    modifier = Modifier.size((iconSizeDp - 2f).dp)
                                )
                            }
                        } else {
                            Icon(
                                imageVector = if (row.isExpanded) Icons.Rounded.FolderOpen else Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = folderTint,
                                modifier = Modifier.size(iconSizeDp.dp)
                            )
                        }
                    }
                    else -> {
                        FileThumbnail(node = row.node, sizeDp = iconSizeDp.toInt())
                    }
                }

                Spacer(modifier = Modifier.width(if (isUltraNarrow) 4.dp else 8.dp))

                // Node Name + Optional Substring Search Highlight + Drive Capacity Bar / Inline Error
                Column(modifier = Modifier.weight(1f)) {
                    val baseTitleStyle = when {
                        row.isDriveRoot -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        row.node.isDirectory || row.isArchiveContainer || showAsSelected || isDirectSearchMatch ->
                            MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                        else -> MaterialTheme.typography.bodyMedium
                    }
                    val titleColor = when {
                        isLockedRoot -> MaterialTheme.colorScheme.onSurfaceVariant
                        showAsSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                        row.isDriveRoot && row.node.backend == BackendType.ROOT -> ext.rootAccent
                        currentDirPopulated -> currentDirHueAccent
                        showAsFocusedDir -> wfAccent
                        isDirectSearchMatch -> searchAccent
                        showAsIndependentFile -> wfAccent
                        isSearchAncestor -> searchAccent.copy(alpha = 0.92f)
                        row.isArchiveContainer && row.isExpanded -> ext.archiveColor
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    val displayName = if (isDirectSearchMatch) {
                        buildHighlightedNodeName(
                            name = row.node.name,
                            query = searchQuery,
                            highlightBg = searchAccent.copy(alpha = if (ext.isDark) 0.36f else 0.28f),
                            highlightFg = if (ext.isDark) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                    } else {
                        AnnotatedString(row.node.name)
                    }
                    Text(
                        text = displayName,
                        style = baseTitleStyle.copy(
                            fontSize = baseTitleStyle.fontSize * listScale,
                            lineHeight = baseTitleStyle.lineHeight * listScale
                        ),
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (row.isDriveRoot && row.totalBytes > 0L) {
                        val usedFraction = ((row.totalBytes - row.freeBytes).toFloat() / row.totalBytes.toFloat()).coerceIn(0f, 1f)
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LinearProgressIndicator(
                                progress = { usedFraction },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = if (currentDirPopulated) currentDirHueAccent else MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            )
                            if (!isCompact) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${FileClassifier.formatBytes(row.freeBytes)} free",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = LocalPaneVaultStyle.current.monoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    } else if (row.errorText != null) {
                        Text(
                            text = row.errorText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Independent Search Match / Ancestor badge stays visible even alongside selection!
                if (!row.isDriveRoot && (isDirectSearchMatch || isSearchAncestor)) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = searchAccent.copy(alpha = if (isDirectSearchMatch) 0.24f else 0.14f),
                        border = BorderStroke(0.6.dp, searchAccent.copy(alpha = if (isDirectSearchMatch) 0.55f else 0.30f))
                    ) {
                        Text(
                            text = if (isDirectSearchMatch) "MATCH" else "• HIT",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = style.monoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = searchAccent,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                } else if (row.isDriveRoot && isSearchAncestor) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = searchAccent.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "• HIT",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = style.monoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = searchAccent,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }

                // Right-aligned metadata pill + hover/multi-select checkbox (strictly for direct selection!)
                if (!row.isDriveRoot && (selectionMode || isSelected || isHovered)) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable(onClick = onToggleSelect),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = "Select ${row.node.name}",
                            tint = when {
                                isSelected -> MaterialTheme.colorScheme.primary
                                isDescendantOfSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                else -> MaterialTheme.colorScheme.outline
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else if (!row.isDriveRoot) {
                    val metaText = when {
                        row.isArchiveContainer -> {
                            val badge = row.node.extension.uppercase(Locale.ROOT).ifBlank { "ARC" }
                            if (row.isExpanded) "OPEN" else badge
                        }
                        row.node.isDirectory -> if (row.node.childCount != null) "${row.node.childCount}" else "DIR"
                        else -> FileClassifier.formatBytes(row.node.sizeBytes)
                    }
                    val isPill = row.isArchiveContainer || row.node.isDirectory || showAsDescendant
                    if (isPill) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = when {
                                currentDirPopulated && isActivePane -> currentDirHueAccent.copy(alpha = 0.24f)
                                showAsFocusedDir && isActivePane -> wfAccent.copy(alpha = 0.22f)
                                isDescendantOfSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                isDescendantOfFocusedDir -> descendantDirAccent.copy(alpha = 0.14f)
                                row.isArchiveContainer -> ext.archiveColor.copy(alpha = if (row.isExpanded) 0.22f else 0.12f)
                                else -> ext.badgeAccent.copy(alpha = 0.12f)
                            }
                        ) {
                            Text(
                                text = when {
                                    currentDirPopulated && isActivePane && (row.node.isDirectory || row.isArchiveContainer) -> "CURRENT"
                                    showAsFocusedDir && isActivePane && row.node.isDirectory && !row.isArchiveContainer -> "ACTIVE"
                                    isDescendantOfSelected && !row.node.isDirectory -> "SUB"
                                    else -> metaText
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = LocalPaneVaultStyle.current.monoFontFamily,
                                    fontWeight = if (row.isArchiveContainer || (showAsFocusedDir && isActivePane)) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = when {
                                    currentDirPopulated && isActivePane -> currentDirHueAccent
                                    showAsFocusedDir && isActivePane -> wfAccent
                                    isDescendantOfSelected -> MaterialTheme.colorScheme.primary
                                    isDescendantOfFocusedDir -> descendantDirAccent
                                    row.isArchiveContainer -> ext.archiveColor
                                    else -> ext.badgeAccent
                                },
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    } else {
                        Text(
                            text = metaText,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = LocalPaneVaultStyle.current.monoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                } else if (row.isDriveRoot && isLockedRoot) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Locked read-only",
                                tint = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(10.dp)
                            )
                            Text(
                                text = "LOCKED",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = style.monoFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 9.sp
                                ),
                                color = MaterialTheme.colorScheme.outline,
                                maxLines = 1
                            )
                        }
                    }
                } else if (isCompact && row.freeBytes > 0L) {
                    Text(
                        text = FileClassifier.formatBytes(row.freeBytes),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = LocalPaneVaultStyle.current.monoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = showInfoToggle && isInfoExpanded && telemetry != null,
            enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
            exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut()
        ) {
            telemetry?.let { info ->
                val startIndent = if (row.depth > 0) indentWidthDp * row.depth.coerceAtMost(3) else 0.dp
                HighDensityInfoRow(
                    telemetry = info,
                    accentColor = infoAccent,
                    compact = isCompact,
                    onCopyHash = onCopyTelemetryText,
                    modifier = Modifier.padding(start = startIndent)
                )
            }
        }
    }
}

/**
 * Spring-animated chevron pill disclosure control for PaneVault's tree view.
 */
@Composable
private fun TreeDisclosureChevron(
    expanded: Boolean,
    isActive: Boolean,
    accentColor: Color,
    idleColor: Color
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "tree_chevron_rotation"
    )
    Box(
        modifier = Modifier
            .size(16.dp)
            .clip(CircleShape)
            .background(
                if (isActive) accentColor.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = if (expanded) "Collapse" else "Expand",
            tint = if (isActive) accentColor else idleColor,
            modifier = Modifier
                .size(13.dp)
                .graphicsLayer { rotationZ = rotation }
        )
    }
}

@Composable
private fun EmptyPaneState(
    isCompactSideBySide: Boolean,
    isFiltered: Boolean = false,
    searchQuery: String = "",
    canGoUp: Boolean = false,
    onClearSearch: () -> Unit = {},
    onNavigateUp: () -> Unit = {},
    onOpenStorageSheet: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = if (isFiltered) Icons.Rounded.Search else Icons.Rounded.FolderOpen,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(34.dp)
        )
        Text(
            text = if (isFiltered) "No matches for \"$searchQuery\"" else stringResource(R.string.empty_folder_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!isCompactSideBySide) {
            Text(
                text = if (isFiltered) {
                    "Try a shorter keyword or clear the folder filter."
                } else {
                    stringResource(R.string.empty_folder_subtitle)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isFiltered) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onClearSearch)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Clear Filter",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            } else {
                if (canGoUp) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onNavigateUp)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Go Up",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                if (!isCompactSideBySide) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenStorageSheet)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Locations",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileListRow(
    node: FileNode,
    isSelected: Boolean,
    isFocused: Boolean,
    selectionMode: Boolean,
    isCompact: Boolean,
    isUltraNarrow: Boolean = false,
    isLockedRoot: Boolean = false,
    showInfoToggle: Boolean,
    isInfoExpanded: Boolean,
    telemetry: InlineTelemetry?,
    onToggleInfo: () -> Unit,
    onCopyTelemetryText: ((String, String) -> Unit)?,
    onClick: () -> Unit,
    onLongClickAt: (Int?, Int?) -> Unit,
    onToggleSelect: () -> Unit,
    onRangeSelect: () -> Unit
) {
    val ext = LocalPaneVaultColors.current
    val listScale = LocalPaneVaultStyle.current.fileListFontScale
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var rowCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val wfAccent = ext.workingFolderHighlight
    val infoAccent = if (node.isDirectory) ext.folderColor else ext.badgeAccent
    val bgColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        isFocused -> wfAccent.copy(alpha = 0.13f)
        isHovered -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.surface
    }
    val thumbSize = ((when { isUltraNarrow -> 26f; isCompact -> 30f; else -> 36f }) * listScale).coerceIn(24f, 54f).toInt()
    val titleStyle = if (isCompact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
    Column(modifier = Modifier.fillMaxWidth().alpha(if (isLockedRoot) 0.50f else 1f)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { rowCoords = it }
                .background(bgColor)
                .desktopPointerItem(
                    interactionSource = interactionSource,
                    onSecondaryClick = {
                        val pos = rowCoords?.positionInWindow()
                        onLongClickAt(pos?.x?.plus(80)?.toInt(), pos?.y?.plus(24)?.toInt())
                    },
                    onSecondaryClickAt = { wx, wy -> onLongClickAt(wx, wy) },
                    onCtrlClick = onToggleSelect,
                    onShiftClick = onRangeSelect,
                    key1 = node.id
                )
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    onClick = onClick,
                    onLongClick = {
                        val pos = rowCoords?.positionInWindow()
                        onLongClickAt(pos?.x?.plus(96)?.toInt(), pos?.y?.plus(28)?.toInt())
                    }
                )
                .padding(
                    start = if (showInfoToggle) 0.dp else if (isCompact) 4.dp else 10.dp,
                    end = if (isUltraNarrow) 4.dp else if (isCompact) 6.dp else 10.dp,
                    top = (6f * listScale).dp,
                    bottom = (6f * listScale).dp
                )
                .testTag("file_row_${node.name}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isFocused && !isSelected) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(24.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(wfAccent)
                )
                if (!showInfoToggle) Spacer(modifier = Modifier.width(6.dp))
            }
            if (showInfoToggle) {
                InlineInfoTogglePoint(
                    expanded = isInfoExpanded,
                    isLoading = telemetry?.isLoading == true,
                    accentColor = infoAccent,
                    itemName = node.name,
                    onClick = onToggleInfo,
                    tag = "info_toggle_list_${node.name}"
                )
            }
            FileThumbnail(node = node, sizeDp = thumbSize)
            Spacer(modifier = Modifier.width(if (isUltraNarrow) 5.dp else if (isCompact) 7.dp else 10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = node.name,
                    style = titleStyle.copy(
                        fontSize = titleStyle.fontSize * listScale,
                        lineHeight = titleStyle.lineHeight * listScale
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = if (node.isDirectory) {
                    if (node.childCount != null) "${node.childCount} items" else node.permissions.ifBlank { "DIR" }
                } else {
                    val sizeStr = FileClassifier.formatBytes(node.sizeBytes)
                    if (isCompact) sizeStr else "$sizeStr • ${FileClassifier.formatDate(node.lastModifiedMillis)}"
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = LocalPaneVaultStyle.current.monoFontFamily,
                        fontSize = MaterialTheme.typography.labelSmall.fontSize * listScale
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isLockedRoot) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Read-only — acquire Root to unlock",
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(end = 4.dp).size(14.dp)
                )
            } else if (selectionMode || isSelected || isHovered) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onToggleSelect),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = "Select ${node.name}",
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = showInfoToggle && isInfoExpanded && telemetry != null,
            enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
            exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut()
        ) {
            telemetry?.let { info ->
                HighDensityInfoRow(
                    telemetry = info,
                    accentColor = infoAccent,
                    compact = isCompact,
                    onCopyHash = onCopyTelemetryText
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileGridCard(
    node: FileNode,
    isSelected: Boolean,
    isFocused: Boolean,
    isLockedRoot: Boolean = false,
    showInfoToggle: Boolean,
    isInfoExpanded: Boolean,
    telemetry: InlineTelemetry?,
    onToggleInfo: () -> Unit,
    onCopyTelemetryText: ((String, String) -> Unit)?,
    onClick: () -> Unit,
    onLongClickAt: (Int?, Int?) -> Unit,
    onToggleSelect: () -> Unit,
    onRangeSelect: () -> Unit
) {
    val ext = LocalPaneVaultColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var cardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val wfAccent = ext.workingFolderHighlight
    val infoAccent = if (node.isDirectory) ext.folderColor else ext.badgeAccent
    val borderColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isFocused -> wfAccent.copy(alpha = 0.72f)
        isHovered -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val bgColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        isFocused -> wfAccent.copy(alpha = 0.14f)
        isHovered -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isLockedRoot) 0.50f else 1f)
            .onGloballyPositioned { cardCoords = it }
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(if (isSelected || isFocused) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(8.dp))
            .desktopPointerItem(
                interactionSource = interactionSource,
                onSecondaryClick = {
                    val pos = cardCoords?.positionInWindow()
                    onLongClickAt(pos?.x?.plus(48)?.toInt(), pos?.y?.plus(48)?.toInt())
                },
                onSecondaryClickAt = { wx, wy -> onLongClickAt(wx, wy) },
                onCtrlClick = onToggleSelect,
                onShiftClick = onRangeSelect,
                key1 = node.id
            )
            .combinedClickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
                onLongClick = {
                    val pos = cardCoords?.positionInWindow()
                    onLongClickAt(pos?.x?.plus(48)?.toInt(), pos?.y?.plus(48)?.toInt())
                }
            )
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val narrowCard = maxWidth < 96.dp
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    FileThumbnail(node = node, sizeDp = 64, fillBox = true)
                    if (showInfoToggle && narrowCard) {
                        InlineInfoTogglePoint(
                            expanded = isInfoExpanded,
                            isLoading = telemetry?.isLoading == true,
                            accentColor = infoAccent,
                            itemName = node.name,
                            onClick = onToggleInfo,
                            tag = "info_toggle_grid_${node.name}",
                            modifier = Modifier.align(Alignment.TopStart)
                        )
                    }
                    if (isLockedRoot) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Read-only — acquire Root to unlock",
                            tint = MaterialTheme.colorScheme.outline,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(14.dp)
                        )
                    } else if (isSelected || isHovered) {
                        IconButton(
                            onClick = onToggleSelect,
                            modifier = Modifier.align(Alignment.TopEnd)
                        ) {
                            Icon(
                                imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = "Selected",
                                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showInfoToggle && !narrowCard) {
                        InlineInfoTogglePoint(
                            expanded = isInfoExpanded,
                            isLoading = telemetry?.isLoading == true,
                            accentColor = infoAccent,
                            itemName = node.name,
                            onClick = onToggleInfo,
                            tag = "info_toggle_grid_${node.name}"
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = node.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (node.isDirectory) "DIR" else FileClassifier.formatBytes(node.sizeBytes),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = LocalPaneVaultStyle.current.monoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = showInfoToggle && isInfoExpanded && telemetry != null,
            enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
            exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut()
        ) {
            telemetry?.let { info ->
                HighDensityInfoRow(
                    telemetry = info,
                    accentColor = infoAccent,
                    compact = true,
                    onCopyHash = onCopyTelemetryText,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
fun FileThumbnail(
    node: FileNode,
    sizeDp: Int,
    fillBox: Boolean = false
) {
    val tint = colorForCategory(node.category)
    val boxModifier = if (fillBox) {
        Modifier.fillMaxSize()
    } else {
        Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(if (sizeDp <= 24) 4.dp else 8.dp))
    }

    val isVisualMedia = node.category == FileCategory.IMAGE || node.category == FileCategory.VIDEO
    if (isVisualMedia && node.backend != BackendType.ROOT && !node.isVirtualArchiveEntry) {
        val context = LocalContext.current
        val targetPx = with(LocalDensity.current) { sizeDp.dp.roundToPx().coerceIn(32, 240) }
        val modelData: Any = when {
            node.backend == BackendType.SAF && node.uri != null -> node.uri
            else -> File(node.path)
        }
        Box(
            modifier = boxModifier.background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(modelData)
                    .size(targetPx)
                    .allowRgb565(true)
                    .apply {
                        if (node.category == FileCategory.VIDEO) {
                            videoFrameMillis(500)
                        }
                    }
                    .crossfade(false)
                    .build(),
                contentDescription = node.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (node.category == FileCategory.VIDEO) {
                Box(
                    modifier = Modifier
                        .size(if (sizeDp <= 24) 12.dp else 20.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(if (sizeDp <= 24) 9.dp else 14.dp)
                    )
                }
            }
        }
    } else {
        Box(
            modifier = boxModifier.background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = iconForCategory(node.category),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size((sizeDp * 0.68f).dp.coerceIn(14.dp, 34.dp))
            )
        }
    }
}
