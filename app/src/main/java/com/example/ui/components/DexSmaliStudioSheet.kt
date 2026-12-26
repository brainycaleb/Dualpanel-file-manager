package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FileClassifier
import com.example.data.dev.DexClassSummary
import com.example.data.dev.DexEntryInfo
import com.example.data.dev.DexInspectionReport
import com.example.data.dev.DexSmaliEngine
import com.example.ui.media.SmaliEditorSheet
import com.example.ui.theme.LocalPaneVaultStyle
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun DexSmaliStudioSheet(
    file: File,
    embedded: Boolean = false,
    onRefreshFiles: () -> Unit = {},
    onDismiss: () -> Unit
) {
    if (!embedded) BackHandler(onBack = onDismiss)
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    val scope = rememberCoroutineScope()

    var dexEntries by remember(file) { mutableStateOf<List<DexEntryInfo>>(emptyList()) }
    var selectedDex by remember(file) { mutableStateOf<String?>(null) }
    var report by remember { mutableStateOf<DexInspectionReport?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var apiLevel by remember { mutableIntStateOf(34) }
    var isBusy by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var activeTab by remember { mutableIntStateOf(0) } // 0=Classes, 1=Recompile / Build

    // Active Smali Editor state when user opens a decompiled class
    var editingClass by remember { mutableStateOf<Pair<DexClassSummary, String>?>(null) }
    var signTargetApk by remember { mutableStateOf<File?>(null) }

    signTargetApk?.let { target ->
        ApkSignerSheet(
            initialApk = target,
            defaultDir = target.parentFile ?: file.parentFile ?: file,
            embedded = false,
            onRefreshFiles = onRefreshFiles,
            onDismiss = { signTargetApk = null }
        )
        return
    }

    LaunchedEffect(file) {
        isBusy = true
        DexSmaliEngine.listDexEntries(file).fold(
            onSuccess = { list ->
                dexEntries = list
                selectedDex = list.firstOrNull()?.name
            },
            onFailure = { statusMsg = (it.message ?: "Failed to read DEX entries") to true }
        )
        isBusy = false
    }

    LaunchedEffect(file, selectedDex, apiLevel) {
        val entryName = selectedDex ?: return@LaunchedEffect
        isBusy = true
        DexSmaliEngine.inspectDex(file, entryName, apiLevel).fold(
            onSuccess = { report = it },
            onFailure = { statusMsg = (it.message ?: "Failed to inspect $entryName") to true }
        )
        isBusy = false
    }

    val filteredClasses = remember(report, searchQuery) {
        val all = report?.classes.orEmpty()
        if (searchQuery.isBlank()) all
        else all.filter {
            it.displayName.contains(searchQuery, true) || it.packageName.contains(searchQuery, true)
        }
    }

    // Full-screen Smali Editor overlay for any decompiled class
    editingClass?.let { (cls, source) ->
        SmaliEditorSheet(
            title = cls.displayName.substringAfterLast('.') + ".smali",
            initialContent = source,
            apiLevel = apiLevel,
            onSaveToFile = { updated ->
                val outDir = File(file.parentFile, "${file.nameWithoutExtension}_smali")
                val rel = cls.descriptor.removePrefix("L").removeSuffix(";") + ".smali"
                val outFile = File(outDir, rel)
                outFile.parentFile?.mkdirs()
                outFile.writeText(updated)
                statusMsg = "Saved ${outFile.name} to ${outDir.name}" to false
                onRefreshFiles()
            },
            onRecompileDex = { updated ->
                val dexName = selectedDex ?: "classes.dex"
                val outDex = File(file.parentFile, "${file.nameWithoutExtension}_patched_${dexName.substringAfterLast('/')}")
                isBusy = true
                editingClass = null
                scope.launch {
                    val res = DexSmaliEngine.patchSingleClassInDex(
                        sourceFile = file,
                        dexEntryName = dexName,
                        classDescriptor = cls.descriptor,
                        updatedSmaliSource = updated,
                        outputDexFile = outDex,
                        apiLevel = apiLevel
                    )
                    isBusy = false
                    statusMsg = if (res.success) {
                        onRefreshFiles()
                        res.summary to false
                    } else {
                        (res.diagnostics.firstOrNull()?.message ?: res.summary) to true
                    }
                }
            },
            onDismiss = { editingClass = null }
        )
        return
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (!embedded) Modifier.windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars) else Modifier)
        ) {
            if (!embedded) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("DEX Decompiler & Recompiler", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            Text(
                                "${file.name} • ${report?.classCount ?: 0} classes • ${report?.methodTotal ?: 0} methods",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            statusMsg?.let { (msg, isErr) ->
                Surface(
                    color = if (isErr) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(msg, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                        IconButton(onClick = { statusMsg = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // DEX selector chips
            if (dexEntries.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    dexEntries.forEach { d ->
                        FilterChip(
                            selected = selectedDex == d.name,
                            onClick = { selectedDex = d.name },
                            label = { Text("${d.name} (${FileClassifier.formatBytes(d.sizeBytes)})") }
                        )
                    }
                }
            }

            TabRow(selectedTabIndex = activeTab) {
                Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("Classes (${filteredClasses.size})") })
                Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("Build & Recompile") })
            }

            when (activeTab) {
                0 -> {
                    Column(modifier = Modifier.weight(1f).fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Filter classes or packages...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("dex_class_search")
                        )
                        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(filteredClasses.take(300), key = { it.descriptor }) { cls ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            val entryName = selectedDex ?: return@clickable
                                            isBusy = true
                                            scope.launch {
                                                DexSmaliEngine.decompileClassToSmali(file, entryName, cls.descriptor, apiLevel).fold(
                                                    onSuccess = { smali -> editingClass = cls to smali },
                                                    onFailure = { statusMsg = (it.message ?: "Decompile failed") to true }
                                                )
                                                isBusy = false
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                cls.displayName.substringAfterLast('.'),
                                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = mono, fontWeight = FontWeight.SemiBold),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                cls.packageName,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontSize = 10.sp),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            "${cls.methodCount}M • ${cls.fieldCount}F",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    val smaliFolder = remember(file) { File(file.parentFile, "${file.nameWithoutExtension}_smali") }
                    val rebuiltDex = remember(file, selectedDex) {
                        val dName = (selectedDex ?: "classes.dex").substringAfterLast('/')
                        File(file.parentFile, "${file.nameWithoutExtension}_rebuilt_$dName")
                    }
                    LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("1. Batch Decompile (baksmali)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                    Text("Extract ${selectedDex ?: "DEX"} into editable .smali source files inside ${smaliFolder.name}/.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Button(
                                        onClick = {
                                            val entryName = selectedDex ?: return@Button
                                            isBusy = true
                                            scope.launch {
                                                DexSmaliEngine.decompileDexToDirectory(file, entryName, smaliFolder, apiLevel).fold(
                                                    onSuccess = { count ->
                                                        statusMsg = "Decompiled $count classes into ${smaliFolder.name}/" to false
                                                        onRefreshFiles()
                                                    },
                                                    onFailure = { statusMsg = (it.message ?: "baksmali failed") to true }
                                                )
                                                isBusy = false
                                            }
                                        },
                                        enabled = !isBusy && selectedDex != null,
                                        modifier = Modifier.fillMaxWidth().testTag("dex_baksmali_btn")
                                    ) {
                                        Icon(Icons.Rounded.Unarchive, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Decompile DEX to Smali Folder")
                                    }
                                }
                            }
                        }

                        item {
                            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("2. Recompile Smali to DEX (smali)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                    Text("Assemble .smali files from ${smaliFolder.name}/ back into ${rebuiltDex.name}.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Button(
                                        onClick = {
                                            isBusy = true
                                            scope.launch {
                                                val res = DexSmaliEngine.recompileSmaliDirToDex(smaliFolder, rebuiltDex, apiLevel)
                                                statusMsg = if (res.success) {
                                                    onRefreshFiles()
                                                    res.summary to false
                                                } else {
                                                    (res.diagnostics.firstOrNull()?.message ?: res.summary) to true
                                                }
                                                isBusy = false
                                            }
                                        },
                                        enabled = !isBusy && smaliFolder.exists(),
                                        modifier = Modifier.fillMaxWidth().testTag("dex_smali_btn")
                                    ) {
                                        Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Recompile Smali → DEX")
                                    }
                                }
                            }
                        }

                        if (file.extension.equals("apk", ignoreCase = true)) {
                            item {
                                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("3. Package Rebuilt APK Copy", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                        Text(
                                            "Writes a new unsigned copy with the rebuilt DEX (never modifies the original APK). Sign with your own keystore before installing on a device.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        OutlinedButton(
                                            onClick = {
                                                val entryName = selectedDex ?: return@OutlinedButton
                                                val outApk = File(file.parentFile, "${file.nameWithoutExtension}_rebuilt.apk")
                                                isBusy = true
                                                scope.launch {
                                                    DexSmaliEngine.rebuildApkWithDex(file, entryName, rebuiltDex, outApk).fold(
                                                        onSuccess = {
                                                            statusMsg = "Built ${outApk.name} (unsigned copy)" to false
                                                            onRefreshFiles()
                                                        },
                                                        onFailure = { statusMsg = (it.message ?: "Rebuild failed") to true }
                                                    )
                                                    isBusy = false
                                                }
                                            },
                                            enabled = !isBusy && rebuiltDex.exists(),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Rounded.Android, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Save Updated APK Copy")
                                        }
                                        val builtApk = File(file.parentFile, "${file.nameWithoutExtension}_rebuilt.apk")
                                        Button(
                                            onClick = { signTargetApk = if (builtApk.exists()) builtApk else file },
                                            modifier = Modifier.fillMaxWidth().testTag("dex_open_signer_btn")
                                        ) {
                                            Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (builtApk.exists()) "Sign Rebuilt APK" else "Sign / Verify APK")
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
