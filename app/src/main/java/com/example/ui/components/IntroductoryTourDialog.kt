package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material.icons.rounded.ViewStream
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.LayoutMode
import com.example.data.PaneVaultMode
import com.example.data.PlayStoreHelper
import com.example.ui.theme.LocalPaneVaultColors
import com.example.ui.theme.LocalPaneVaultStyle
import com.example.ui.theme.PaneVaultMotion

private data class AppStrengthItem(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val badge: String
)

/**
 * Interactive introductory tour shown automatically on first launch after install
 * and replayable on-demand from Settings, Help, or the Command Palette.
 */
@Composable
fun IntroductoryTourDialog(
    initialMode: PaneVaultMode,
    initialLayout: LayoutMode,
    onSetMode: (PaneVaultMode) -> Unit,
    onSetLayout: (LayoutMode) -> Unit,
    onFinishTour: () -> Unit,
    onSkipTour: () -> Unit = onFinishTour
) {
    val context = LocalContext.current
    val ext = LocalPaneVaultColors.current
    val style = LocalPaneVaultStyle.current
    val mono = style.monoFontFamily
    val primaryAccent = ext.videoControlsAccent

    var currentStep by remember { mutableIntStateOf(0) }
    var selectedMode by remember { mutableStateOf(initialMode) }
    var selectedLayout by remember { mutableStateOf(initialLayout) }
    var interactiveActivePane by remember { mutableStateOf("A") }

    val totalSteps = 5

    val strengths = remember {
        listOf(
            AppStrengthItem(
                title = "Self-Sufficient Dual-Pane Commander",
                description = "True untethered file manager with built-in selection dialogs, tree/list/grid views, and zero dependence on the stock Android picker.",
                icon = Icons.Rounded.Splitscreen,
                badge = "Untethered"
            ),
            AppStrengthItem(
                title = "Comprehensive Archive Studio & Disc Workstation",
                description = "Inspect, test, repair, and build ZIP, 7Z, TAR, GZ, BZ2, XZ, ZSTD, split volumes, ISO-9660, and FAT12/16/32 disc images.",
                icon = Icons.Rounded.Archive,
                badge = "12+ Formats"
            ),
            AppStrengthItem(
                title = "Multimedia Suite with Free FFmpeg 6.1.1 Engine",
                description = "Media3 ExoPlayer with automatic LGPL-3.0 FFmpeg fallback, GPU video effects, 10-band audio DSP EQ, and editable glassy subtitles.",
                icon = Icons.Rounded.Movie,
                badge = "FFmpeg LGPL"
            ),
            AppStrengthItem(
                title = "Valhalla Hall Hardware Flasher",
                description = "Authentic Samsung Odin3 USB OTG protocol monitor with Advanced Mod God-Mode raw partition and recovery flasher.",
                icon = Icons.Rounded.Usb,
                badge = "Odin3 USB"
            ),
            AppStrengthItem(
                title = "Native Cloud & Remote Network Drives",
                description = "Native SMB2/SMB3, SFTP, WebDAV, Nextcloud, and major clouds with hardware-backed Android Keystore AES-256 encryption.",
                icon = Icons.Rounded.Cloud,
                badge = "SMB & SFTP"
            ),
            AppStrengthItem(
                title = "Linux-Aware POSIX Engine & Recovery",
                description = "Deep Linux permissions (chmod, chown, SELinux chcon), symlink creation, and resumable .pvpart transaction journal.",
                icon = Icons.Rounded.Terminal,
                badge = "POSIX Core"
            ),
            AppStrengthItem(
                title = "Engineering IDE & Developer Hub",
                description = "26-language Code IDE, Hex & binary editor, JGit client, SQLite database browser, DEX/Smali editor, and APK signer.",
                icon = Icons.Rounded.Code,
                badge = "Full IDE"
            )
        )
    }

    Dialog(
        onDismissRequest = onSkipTour,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true)
    ) {
        BackHandler {
            if (currentStep > 0) currentStep-- else onSkipTour()
        }

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                // Header: Step Indicators + Skip / Close
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (i in 0 until totalSteps) {
                            Box(
                                modifier = Modifier
                                    .size(width = if (i == currentStep) 24.dp else 8.dp, height = 8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (i == currentStep) primaryAccent
                                        else if (i < currentStep) primaryAccent.copy(alpha = 0.5f)
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = onSkipTour,
                            modifier = Modifier.testTag("tour_skip_btn")
                        ) {
                            Text(
                                "Skip Tour",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Interactive Content Area
                Box(modifier = Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = currentStep,
                        transitionSpec = { PaneVaultMotion.horizontalStepTransform(forward = targetState >= initialState) },
                        label = "tour_step_animation"
                    ) { step ->
                        when (step) {
                            0 -> TourStepWelcomeStrengths(strengths = strengths, mono = mono)
                            1 -> TourStepInteractivePanes(
                                activePane = interactiveActivePane,
                                onSelectPane = { interactiveActivePane = it },
                                layoutMode = selectedLayout,
                                onSelectLayout = {
                                    selectedLayout = it
                                    onSetLayout(it)
                                },
                                mono = mono
                            )
                            2 -> TourStepOperatingModes(
                                selectedMode = selectedMode,
                                onSelectMode = {
                                    selectedMode = it
                                    onSetMode(it)
                                },
                                mono = mono
                            )
                            3 -> TourStepMediaAndLaunchers(mono = mono)
                            4 -> TourStepUpdatesAndFinish(context = context, mono = mono)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Bottom Navigation Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (currentStep > 0) {
                        OutlinedButton(
                            onClick = { currentStep-- },
                            modifier = Modifier.testTag("tour_prev_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Back")
                        }
                    } else {
                        Spacer(modifier = Modifier.width(48.dp))
                    }

                    if (currentStep < totalSteps - 1) {
                        Button(
                            onClick = { currentStep++ },
                            colors = ButtonDefaults.buttonColors(containerColor = primaryAccent),
                            modifier = Modifier.testTag("tour_next_btn")
                        ) {
                            Text("Next")
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    } else {
                        Button(
                            onClick = onFinishTour,
                            colors = ButtonDefaults.buttonColors(containerColor = primaryAccent),
                            modifier = Modifier.testTag("tour_finish_btn")
                        ) {
                            Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Enter PaneVault")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TourStepWelcomeStrengths(
    strengths: List<AppStrengthItem>,
    mono: androidx.compose.ui.text.font.FontFamily
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        // Hero Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.RocketLaunch,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            "Welcome to PaneVault",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            "Next-Gen Dual-Pane Commander & Workstation Suite",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    "PaneVault is engineered to be fully self-sufficient with zero reliance on the stock Android file picker, integrating desktop-grade file management, high-performance multimedia, hardware flashing, and cloud networking.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            "Core Architectural Strengths",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontFamily = mono),
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            "Tap any capability to explore what makes PaneVault unique:",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(8.dp))

        strengths.forEach { item ->
            var expanded by remember { mutableStateOf(false) }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clickable { expanded = !expanded }
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    item.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                item.title,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                        ) {
                            Text(
                                item.badge,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontSize = 10.sp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                    if (expanded) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            item.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TourStepInteractivePanes(
    activePane: String,
    onSelectPane: (String) -> Unit,
    layoutMode: LayoutMode,
    onSelectLayout: (LayoutMode) -> Unit,
    mono: androidx.compose.ui.text.font.FontFamily
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            "Interactive Dual-Pane Commander",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            "PaneVault runs two independent, synchronized file browsing panes side-by-side or stacked. Try interacting below:",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Interactive Pane Sandbox
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
        ) {
            Column(modifier = Modifier.padding(8.dp)) {
                // Layout indicator bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Active Working Pane: Pane $activePane",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        layoutMode.name.replace('_', ' '),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Pane A Box
                    val isA = activePane == "A"
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isA) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = if (isA) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clickable { onSelectPane("A") }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Pane A (Workspace)", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("• Fonts/\n• Themes/\n• Add-ons/\n• Documents/", style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono))
                            Spacer(modifier = Modifier.weight(1f))
                            Text(if (isA) "● ACTIVE PANE" else "Tap to focus", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, color = if (isA) MaterialTheme.colorScheme.primary else Color.Gray))
                        }
                    }

                    // Pane B Box
                    val isB = activePane == "B"
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isB) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = if (isB) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clickable { onSelectPane("B") }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Pane B (Media)", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("• Music/\n• Movies/\n• Subtitles/\n• Downloads/", style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono))
                            Spacer(modifier = Modifier.weight(1f))
                            Text(if (isB) "● ACTIVE PANE" else "Tap to focus", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, color = if (isB) MaterialTheme.colorScheme.primary else Color.Gray))
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            "Change Commander Layout",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontFamily = mono)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = layoutMode == LayoutMode.SPLIT_VERTICAL,
                onClick = { onSelectLayout(LayoutMode.SPLIT_VERTICAL) },
                label = { Text("Vertical Split") },
                leadingIcon = { Icon(Icons.Rounded.ViewColumn, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = layoutMode == LayoutMode.SPLIT_HORIZONTAL,
                onClick = { onSelectLayout(LayoutMode.SPLIT_HORIZONTAL) },
                label = { Text("Horizontal") },
                leadingIcon = { Icon(Icons.Rounded.ViewStream, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Navigation feature highlights
        Text(
            "Key Navigation Features",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontFamily = mono)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            "• One-Tap Home: Tap the Home icon on either header to immediately return to root.\n" +
            "• Independent Tabs: Open multiple directory tabs per pane just like desktop web browsers.\n" +
            "• Draggable Splitter: Drag the divider between panes to expand whichever pane needs more space.\n" +
            "• Direct Operations: Copy, Move, Compare, and Extract files straight from Pane A into Pane B with zero extra taps.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TourStepOperatingModes(
    selectedMode: PaneVaultMode,
    onSelectMode: (PaneVaultMode) -> Unit,
    mono: androidx.compose.ui.text.font.FontFamily
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            "Tailored Operating Modes",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            "PaneVault eliminates clutter with Mode-Gated Visibility: controls only appear when relevant to your active workflow. Select your starting mode:",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(14.dp))

        val modes = listOf(
            Triple(
                PaneVaultMode.EVERYDAY,
                "Everyday Mode",
                "Fast, streamlined, and distraction-free. Perfect for daily files, music, movies, photos, and everyday operations."
            ),
            Triple(
                PaneVaultMode.POWER_USER,
                "Power-User Mode",
                "Includes Archive Studio, Root mode explorer, Git client, Remote SMB/SFTP drives, disk analyzer, and batch tools."
            ),
            Triple(
                PaneVaultMode.WORKSTATION,
                "Workstation Mode",
                "The complete engineering suite: 26-language Code IDE, Hex editor, Valhalla Hall & SP Flash Tool (Workstation-only USB flashers), DEX/Smali studio, APK signer, and SQL browser."
            )
        )

        modes.forEach { (mode, name, desc) ->
            val isSelected = selectedMode == mode
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(12.dp),
                border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
                    .clickable { onSelectMode(mode) }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.Build,
                        contentDescription = null,
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            "You can switch between Everyday, Power-User, and Workstation modes anytime in Settings or via the Command Palette (F10).",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TourStepMediaAndLaunchers(
    mono: androidx.compose.ui.text.font.FontFamily
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            "Media Suite & Quick Launchers",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            "High-fidelity media playback with customizable glassy subtitles and standalone launcher shortcuts.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Glassy Subtitles Showcase
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Subtitles, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Editable Glassy Subtitle Engine", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Customize subtitle backgrounds and text colors on the fly. Choose from Glassy Dark, Glassy Light, Glassy Cyan, Glassy Amber, Solid Black, or Transparent styles with real-time preview in the player's subtitle drawer.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                // Mini preview banner
                Surface(
                    color = Color(15, 20, 28, 180),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Sample Subtitle: Glassy Frosted Dark Background",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Standalone Launchers & Defaults Showcase
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.RocketLaunch, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Direct App Launcher Shortcuts", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Just like Valhalla Hall, you can enable standalone Home Screen app launcher shortcuts for PaneVault Video Player and PaneVault Music Player under Settings → Sound & Video.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "You can also associate PaneVault as your device's Default Video Player and Default Music Player with one tap in Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TourStepUpdatesAndFinish(
    context: android.content.Context,
    mono: androidx.compose.ui.text.font.FontFamily
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            "Updates & Support",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            "Stay up-to-date with new architecture releases, codecs, and flasher firmware profiles.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Update card with dual options (Play Store app & account-agnostic web page)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Google Play Store Updates", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "You can check for updates at any time. PaneVault supports updating directly via the Google Play app or via standard web browser links irrespective of whether you have an active Google account on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { PlayStoreHelper.openPlayStorePage(context) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Check for Updates on Google Play")
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { PlayStoreHelper.openPlayStoreInBrowser(context) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Play Store Page in Web Browser")
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Ready to Explore", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "You are all set! Tap 'Enter PaneVault' below to start managing your files with maximum speed and freedom.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
