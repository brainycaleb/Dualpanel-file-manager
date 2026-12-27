package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FileClassifier
import com.example.data.apk.ExtractedSplitBundleResult
import com.example.data.apk.InstalledAppInfo
import com.example.data.apk.PackageInspectResult
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppManagerSheet(
    apps: List<InstalledAppInfo>,
    isLoading: Boolean,
    rootEnabled: Boolean,
    activePaneLabel: String,
    onRefresh: () -> Unit,
    onExportApp: (InstalledAppInfo, String) -> Unit,
    onOpenAppInfo: (InstalledAppInfo) -> Unit,
    onUninstallApp: (InstalledAppInfo) -> Unit,
    onClearCacheRoot: (InstalledAppInfo) -> Unit,
    onClearDataRoot: (InstalledAppInfo) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var search by remember { mutableStateOf("") }
    var splitOnly by remember { mutableStateOf(false) }
    var selectedApp by remember { mutableStateOf<InstalledAppInfo?>(null) }

    val filtered = remember(apps, search, splitOnly) {
        val q = search.trim()
        apps.filter { app ->
            (!splitOnly || app.isSplitPackage) &&
                (q.isEmpty() ||
                    app.appName.contains(q, ignoreCase = true) ||
                    app.packageName.contains(q, ignoreCase = true))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Android, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "App & Package Manager",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Inspect, clear cache/data, uninstall, or backup to $activePaneLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onRefresh, modifier = Modifier.testTag("app_mgr_refresh")) {
                    Icon(Icons.Rounded.Refresh, "Refresh apps")
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, "Close")
                }
            }

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                placeholder = { Text("Filter ${apps.size} launchable packages…") }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !splitOnly,
                    onClick = { splitOnly = false },
                    label = { Text("All (${apps.size})") }
                )
                FilterChip(
                    selected = splitOnly,
                    onClick = { splitOnly = true },
                    label = { Text("Split APKs (${apps.count { it.isSplitPackage }})") }
                )
            }

            if (isLoading) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Scanning installed packages…")
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selectedApp?.packageName == app.packageName) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedApp = if (selectedApp?.packageName == app.packageName) null else app }
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.Android,
                                        null,
                                        tint = if (app.isSplitPackage) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            app.appName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${app.packageName} • v${app.versionName} (${app.versionCode})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            FileClassifier.formatBytes(app.apkSizeBytes),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            if (app.isSplitPackage) "Split (${app.splitSourceDirs.size + 1})" else "Single APK",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                if (selectedApp?.packageName == app.packageName) {
                                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                                    Text(
                                        "Min SDK ${app.minSdk} • Target SDK ${app.targetSdk} • ${app.permissions.size} permissions\nCert SHA-256: ${app.certSha256}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (app.isSplitPackage) {
                                            Button(onClick = { onExportApp(app, "apkm") }) {
                                                Icon(Icons.Rounded.Archive, null, Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Export .APKM")
                                            }
                                            Button(onClick = { onExportApp(app, "xapk") }) {
                                                Icon(Icons.Rounded.Archive, null, Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Export .XAPK")
                                            }
                                        }
                                        OutlinedButton(onClick = { onExportApp(app, "apk") }) {
                                            Icon(Icons.Rounded.Download, null, Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (app.isSplitPackage) "Export Base .APK" else "Backup .APK")
                                        }
                                        OutlinedButton(onClick = { onOpenAppInfo(app) }) {
                                            Icon(Icons.Rounded.Info, null, Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("System Cache/Data")
                                        }
                                        OutlinedButton(onClick = { onUninstallApp(app) }) {
                                            Icon(Icons.Rounded.DeleteForever, null, Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Uninstall")
                                        }
                                        if (rootEnabled) {
                                            OutlinedButton(onClick = { onClearCacheRoot(app) }) {
                                                Icon(Icons.Rounded.CleaningServices, null, Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("SU Clear Cache")
                                            }
                                            OutlinedButton(onClick = { onClearDataRoot(app) }) {
                                                Icon(Icons.Rounded.CleaningServices, null, Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("SU Wipe Data")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackageInspectorSheet(
    result: PackageInspectResult,
    oppositePaneLabel: String,
    onExtractBundle: (Boolean) -> Unit,
    onPrepareSplitBundle: ((onReady: (ExtractedSplitBundleResult) -> Unit) -> Unit)? = null,
    onOpenExtractedApk: ((File) -> Unit)? = null,
    onInspectArchiveEntries: () -> Unit,
    onOpenWithAndroid: () -> Unit,
    onOpenInstalledAppInfo: (String) -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isSplitBundle = result.bundleType != "APK"
    var stagedBundle by remember(result.file.absolutePath) { mutableStateOf<ExtractedSplitBundleResult?>(null) }
    var isStaging by remember(result.file.absolutePath) { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Android, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(result.appName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "${result.bundleType} • ${result.packageName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Close") }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Version: ${result.versionName} (${result.versionCode})", style = MaterialTheme.typography.bodyMedium)
                    Text("SDKs: Min API ${result.minSdk} • Target API ${result.targetSdk}", style = MaterialTheme.typography.bodySmall)
                    Text("Total Size: ${FileClassifier.formatBytes(result.totalSizeBytes)}", style = MaterialTheme.typography.bodySmall)
                    if (result.abis.isNotEmpty()) {
                        Text(
                            "Native ABIs: ${result.abis.joinToString(", ")} • ${if (result.isAbiCompatible) "Compatible" else "ABI mismatch"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (result.isAbiCompatible) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                        )
                    }
                    if (result.minSdk > 0) {
                        Text(
                            "Android API Compatibility: ${if (result.isMinSdkCompatible) "Supported on this device" else "Requires API ${result.minSdk}+"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (result.isMinSdkCompatible) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                        )
                    }
                    if (result.isInstalledOnDevice) {
                        Text(
                            "Device Status: Installed (v${result.installedVersionName ?: "?"})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        "Cert SHA-256: ${result.certSha256}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isSplitBundle) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Split Bundle (${result.bundleType}) — Creator Program Safe Handoff",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            "Direct in-app package installation is disabled for Play Creator Program compliance. Use \"Prepare Splits\" to verify & unpack every APK/OBB safely, then open with Android or your preferred split-bundle installer via system handoff.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Primary actions
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpenWithAndroid,
                    modifier = Modifier.testTag("pkg_open_external_apk")
                ) {
                    Icon(Icons.Rounded.OpenInNew, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isSplitBundle) "Open Bundle Externally" else "Open With System")
                }
                if (isSplitBundle && onPrepareSplitBundle != null) {
                    Button(
                        enabled = !isStaging,
                        onClick = {
                            isStaging = true
                            onPrepareSplitBundle { extracted ->
                                isStaging = false
                                stagedBundle = extracted
                            }
                        },
                        modifier = Modifier.testTag("pkg_prepare_splits_btn")
                    ) {
                        if (isStaging) {
                            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Unarchive, null, Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (stagedBundle != null) "Re-stage Splits" else "Prepare Splits")
                    }
                }
                OutlinedButton(onClick = { onExtractBundle(true) }) {
                    Icon(Icons.Rounded.Unarchive, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Extract → $oppositePaneLabel")
                }
                OutlinedButton(onClick = { onExtractBundle(false) }) {
                    Icon(Icons.Rounded.Unarchive, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Extract Here")
                }
                OutlinedButton(onClick = onInspectArchiveEntries) {
                    Icon(Icons.Rounded.Archive, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Browse Contents")
                }
                if (result.isInstalledOnDevice && result.packageName != "Unknown") {
                    OutlinedButton(onClick = { onOpenInstalledAppInfo(result.packageName) }) {
                        Icon(Icons.Rounded.Info, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("App Info / Cache")
                    }
                }
                OutlinedButton(onClick = onShare) {
                    Icon(Icons.Rounded.Share, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share")
                }
            }

            stagedBundle?.let { staged ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Staged ${staged.extractedApks.size} APK split(s)" +
                                (if (staged.extractedObbs.isNotEmpty()) " + ${staged.extractedObbs.size} OBB(s)" else ""),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            staged.outputDir.absolutePath,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        staged.extractedApks.forEach { apkFile ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${apkFile.name} (${FileClassifier.formatBytes(apkFile.length())})",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (onOpenExtractedApk != null) {
                                    TextButton(onClick = { onOpenExtractedApk(apkFile) }) {
                                        Text("Open")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (result.splitDetails.isNotEmpty()) {
                Text(
                    "Split APKs (${result.splitDetails.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                result.splitDetails.take(30).forEach { entry ->
                    val tag = if (entry.isBase) "BASE" else "SPLIT"
                    val sizeLabel = if (entry.sizeBytes > 0) " • ${FileClassifier.formatBytes(entry.sizeBytes)}" else ""
                    Text(
                        "• [$tag] ${entry.entryName}$sizeLabel",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
                    )
                }
            } else if (result.splitApkEntries.isNotEmpty()) {
                Text(
                    "Split APKs (${result.splitApkEntries.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                result.splitApkEntries.take(20).forEach { entry ->
                    Text("• $entry", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                }
            }

            if (result.obbEntries.isNotEmpty()) {
                Text(
                    "OBB Expansion Files (${result.obbEntries.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                result.obbEntries.forEach { entry ->
                    Text("• $entry", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                }
            }

            if (result.permissions.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Security, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Requested Permissions (${result.permissions.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                result.permissions.take(40).forEach { perm ->
                    Text(
                        perm.removePrefix("android.permission."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
