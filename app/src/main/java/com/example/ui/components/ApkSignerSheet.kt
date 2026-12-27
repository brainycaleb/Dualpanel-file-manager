package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.dev.ApkSignResult
import com.example.data.dev.ApkSignerEngine
import com.example.data.dev.ApkVerificationReport
import com.example.data.dev.KeystoreAliasInfo
import com.example.data.ops.OperationLog
import com.example.ui.theme.LocalPaneVaultStyle
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun ApkSignerSheet(
    initialApk: File? = null,
    defaultDir: File,
    embedded: Boolean = false,
    onRefreshFiles: () -> Unit = {},
    onDismiss: () -> Unit
) {
    if (!embedded) BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

    var activeTab by remember { mutableIntStateOf(0) } // 0=Sign, 1=Generate Key, 2=Verify
    var apkFile by remember(initialApk) { mutableStateOf(initialApk) }
    var keystoreFile by remember { mutableStateOf<File?>(null) }
    var storePassword by remember { mutableStateOf("") }
    var keyAlias by remember { mutableStateOf("") }
    var keyPassword by remember { mutableStateOf("") }
    var aliases by remember { mutableStateOf<List<KeystoreAliasInfo>>(emptyList()) }
    var outputFileName by remember(initialApk) {
        mutableStateOf(
            if (initialApk != null) "${initialApk.nameWithoutExtension}_signed.apk"
            else "signed_output.apk"
        )
    }
    var v1Enabled by remember { mutableStateOf(true) }
    var v2Enabled by remember { mutableStateOf(true) }
    var v3Enabled by remember { mutableStateOf(true) }

    // Keygen state
    var genFileName by remember { mutableStateOf("signing_key.p12") }
    var genAlias by remember { mutableStateOf("release") }
    var genCn by remember { mutableStateOf("PaneVault Developer") }
    var genOrg by remember { mutableStateOf("Independent") }
    var genCountry by remember { mutableStateOf("US") }
    var genPassword by remember { mutableStateOf("") }
    var genKeyBits by remember { mutableIntStateOf(2048) }
    var genYears by remember { mutableStateOf("25") }

    var isBusy by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var signResult by remember { mutableStateOf<ApkSignResult?>(null) }
    var verifyReport by remember { mutableStateOf<ApkVerificationReport?>(null) }

    var showApkBrowser by remember { mutableStateOf(false) }
    var showKeystoreBrowser by remember { mutableStateOf(false) }

    LaunchedEffect(activeTab, apkFile) {
        val target = apkFile
        if (activeTab == 2 && target != null && verifyReport == null) {
            isBusy = true
            ApkSignerEngine.verifyApk(target).fold(
                onSuccess = { verifyReport = it },
                onFailure = { statusMsg = (it.message ?: "Verify failed") to true }
            )
            isBusy = false
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("apk_signer_sheet"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (!embedded) Modifier
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                    else Modifier
                )
        ) {
            if (!embedded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Spacer(Modifier.width(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("APK Signer & Verifier", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                        Text("v1 / v2 / v3 signing • PKCS12 key generator", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            TabRow(selectedTabIndex = activeTab) {
                Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, icon = { Icon(Icons.Rounded.Security, null, Modifier.size(18.dp)) }, text = { Text("Sign APK") })
                Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, icon = { Icon(Icons.Rounded.Key, null, Modifier.size(18.dp)) }, text = { Text("Generate Key") })
                Tab(selected = activeTab == 2, onClick = { activeTab = 2 }, icon = { Icon(Icons.Rounded.Verified, null, Modifier.size(18.dp)) }, text = { Text("Verify") })
            }

            statusMsg?.let { (msg, isErr) ->
                Surface(
                    color = if (isErr) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            if (isErr) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (isErr) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isErr) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            if (isBusy) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Processing…", style = MaterialTheme.typography.bodySmall)
                }
            }

            when (activeTab) {
                0 -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Input APK", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                    Text(
                                        apkFile?.absolutePath ?: "No APK selected",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    OutlinedButton(onClick = { showApkBrowser = true }) {
                                        Icon(Icons.Rounded.FolderOpen, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Pick APK File")
                                    }
                                    OutlinedTextField(
                                        value = outputFileName,
                                        onValueChange = { outputFileName = it },
                                        label = { Text("Output APK filename (new copy)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        item {
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Keystore & Credentials (in-memory only)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                    Text(
                                        keystoreFile?.name ?: "Pick a .p12 / .jks / .keystore or create one in Generate Key",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = { showKeystoreBrowser = true }) {
                                            Icon(Icons.Rounded.Key, null, Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Pick Keystore")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val ks = keystoreFile ?: return@OutlinedButton
                                                isBusy = true
                                                scope.launch {
                                                    ApkSignerEngine.listAliases(ks, storePassword).fold(
                                                        onSuccess = { found ->
                                                            aliases = found
                                                            if (found.isNotEmpty() && keyAlias.isBlank()) {
                                                                keyAlias = found.first().alias
                                                            }
                                                            statusMsg = "Found ${found.size} key alias(es)" to false
                                                        },
                                                        onFailure = { statusMsg = (it.message ?: "Unlock failed") to true }
                                                    )
                                                    isBusy = false
                                                }
                                            },
                                            enabled = keystoreFile != null && !isBusy
                                        ) {
                                            Text("Load Aliases")
                                        }
                                    }
                                    OutlinedTextField(
                                        value = storePassword,
                                        onValueChange = { storePassword = it },
                                        label = { Text("Keystore Password") },
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation(),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (aliases.isNotEmpty()) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            aliases.forEach { a ->
                                                FilterChip(
                                                    selected = keyAlias == a.alias,
                                                    onClick = { keyAlias = a.alias },
                                                    label = { Text(a.alias) }
                                                )
                                            }
                                        }
                                    }
                                    OutlinedTextField(
                                        value = keyAlias,
                                        onValueChange = { keyAlias = it },
                                        label = { Text("Key Alias") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = keyPassword,
                                        onValueChange = { keyPassword = it },
                                        label = { Text("Key Password (blank = same as keystore)") },
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation(),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        item {
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Signature Schemes", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChip(selected = v1Enabled, onClick = { v1Enabled = !v1Enabled }, label = { Text("v1 (JAR)") })
                                        FilterChip(selected = v2Enabled, onClick = { v2Enabled = !v2Enabled }, label = { Text("v2 (APK)") })
                                        FilterChip(selected = v3Enabled, onClick = { v3Enabled = !v3Enabled }, label = { Text("v3 (Rotation)") })
                                    }
                                    Button(
                                        onClick = {
                                            val inApk = apkFile ?: return@Button
                                            val ks = keystoreFile ?: return@Button
                                            val inParent = inApk.parentFile
                                            val targetDir = if (inParent != null && inParent.canWrite() && !inParent.absolutePath.startsWith(context.cacheDir.absolutePath)) inParent else defaultDir
                                            val safeOutName = outputFileName.trim().replace("/", "_").replace("\\", "_").ifBlank { "${inApk.nameWithoutExtension}_signed.apk" }
                                            val outApk = File(targetDir, safeOutName)
                                            isBusy = true
                                            scope.launch {
                                                ApkSignerEngine.signApk(
                                                    inputApk = inApk,
                                                    outputApk = outApk,
                                                    keystoreFile = ks,
                                                    storePassword = storePassword,
                                                    alias = keyAlias,
                                                    keyPassword = keyPassword,
                                                    enableV1 = v1Enabled,
                                                    enableV2 = v2Enabled,
                                                    enableV3 = v3Enabled
                                                ).fold(
                                                    onSuccess = { res ->
                                                        signResult = res
                                                        statusMsg = "Signed APK written to ${res.outputFile.name}" to false
                                                        onRefreshFiles()
                                                    },
                                                    onFailure = { statusMsg = (it.message ?: "Signing failed") to true }
                                                )
                                                isBusy = false
                                            }
                                        },
                                        enabled = !isBusy && apkFile != null && keystoreFile != null,
                                        modifier = Modifier.fillMaxWidth().testTag("sign_apk_execute_btn")
                                    ) {
                                        Icon(Icons.Rounded.Security, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Sign APK Copy")
                                    }
                                }
                            }
                        }

                        signResult?.let { res ->
                            item {
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("Signed Successfully", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                        Text("Output: ${res.outputFile.absolutePath}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono))
                                        Text("Schemes: ${listOfNotNull("v1".takeIf { res.v1Signed }, "v2".takeIf { res.v2Signed }, "v3".takeIf { res.v3Signed }).joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                                        Text("Signer: ${res.signerDn}", style = MaterialTheme.typography.bodySmall)
                                        Text("SHA-256: ${res.sha256Fingerprint}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono))
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Generate Self-Signed PKCS12 Keystore", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                    Text("Saves inside ${defaultDir.name}/ and loads it directly into the Sign APK tab.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    OutlinedTextField(value = genFileName, onValueChange = { genFileName = it }, label = { Text("Filename (.p12)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = genAlias, onValueChange = { genAlias = it }, label = { Text("Key Alias") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = genCn, onValueChange = { genCn = it }, label = { Text("Common Name (CN)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(value = genOrg, onValueChange = { genOrg = it }, label = { Text("Organization (O)") }, singleLine = true, modifier = Modifier.weight(1f))
                                        OutlinedTextField(value = genCountry, onValueChange = { genCountry = it.take(2) }, label = { Text("Country") }, singleLine = true, modifier = Modifier.width(92.dp))
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(value = genYears, onValueChange = { genYears = it.filter(Char::isDigit).take(2) }, label = { Text("Years") }, singleLine = true, modifier = Modifier.width(92.dp))
                                        FilterChip(selected = genKeyBits == 2048, onClick = { genKeyBits = 2048 }, label = { Text("RSA 2048") })
                                        FilterChip(selected = genKeyBits == 4096, onClick = { genKeyBits = 4096 }, label = { Text("RSA 4096") })
                                    }
                                    OutlinedTextField(
                                        value = genPassword,
                                        onValueChange = { genPassword = it },
                                        label = { Text("Password (min 6 chars)") },
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation(),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = {
                                            val safeGenName = genFileName.trim().replace("/", "_").replace("\\", "_").ifBlank { "signing_key.p12" }
                                            val outFile = File(defaultDir, safeGenName)
                                            isBusy = true
                                            scope.launch {
                                                ApkSignerEngine.generateKeystore(
                                                    outputFile = outFile,
                                                    alias = genAlias,
                                                    commonName = genCn,
                                                    organization = genOrg,
                                                    country = genCountry,
                                                    storePassword = genPassword,
                                                    keyPassword = genPassword,
                                                    keySizeBits = genKeyBits,
                                                    validityYears = genYears.toIntOrNull() ?: 25
                                                ).fold(
                                                    onSuccess = { info ->
                                                        keystoreFile = outFile
                                                        keyAlias = info.alias
                                                        storePassword = genPassword
                                                        keyPassword = genPassword
                                                        aliases = listOf(info)
                                                        statusMsg = "Created ${outFile.name} (alias: ${info.alias})" to false
                                                        activeTab = 0
                                                        onRefreshFiles()
                                                    },
                                                    onFailure = { statusMsg = (it.message ?: "Key generation failed") to true }
                                                )
                                                isBusy = false
                                            }
                                        },
                                        enabled = !isBusy && genPassword.length >= 6,
                                        modifier = Modifier.fillMaxWidth().testTag("generate_keystore_btn")
                                    ) {
                                        Icon(Icons.Rounded.Key, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Generate & Select Keystore")
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { showApkBrowser = true }) {
                                    Icon(Icons.Rounded.FolderOpen, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Pick APK")
                                }
                                Button(
                                    onClick = {
                                        val target = apkFile ?: return@Button
                                        isBusy = true
                                        scope.launch {
                                            ApkSignerEngine.verifyApk(target).fold(
                                                onSuccess = { verifyReport = it },
                                                onFailure = { statusMsg = (it.message ?: "Verification failed") to true }
                                            )
                                            isBusy = false
                                        }
                                    },
                                    enabled = !isBusy && apkFile != null
                                ) {
                                    Text("Re-verify")
                                }
                            }
                        }
                        verifyReport?.let { rep ->
                            item {
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (rep.isVerified) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = if (rep.isVerified) "Signature Valid — ${rep.fileName}" else "Verification Failed — ${rep.fileName}",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            FilterChip(selected = rep.v1Verified, onClick = {}, label = { Text("v1 ${if (rep.v1Verified) "OK" else "—"}") })
                                            FilterChip(selected = rep.v2Verified, onClick = {}, label = { Text("v2 ${if (rep.v2Verified) "OK" else "—"}") })
                                            FilterChip(selected = rep.v3Verified, onClick = {}, label = { Text("v3 ${if (rep.v3Verified) "OK" else "—"}") })
                                        }
                                    }
                                }
                            }
                            rep.signers.forEachIndexed { idx, signer ->
                                item {
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("Signer #${idx + 1}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                            Text("Subject: ${signer.subjectDn}", style = MaterialTheme.typography.bodySmall)
                                            Text("Issuer: ${signer.issuerDn}", style = MaterialTheme.typography.bodySmall)
                                            Text("Valid: ${signer.validFrom?.let { dateFmt.format(it) } ?: "?"} → ${signer.validUntil?.let { dateFmt.format(it) } ?: "?"}", style = MaterialTheme.typography.bodySmall)
                                            Text("Serial: ${signer.serialHex}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono))
                                            Text("SHA-1: ${signer.sha1Fingerprint}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono))
                                            Text("SHA-256: ${signer.sha256Fingerprint}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono))
                                        }
                                    }
                                }
                            }
                            if (rep.errors.isNotEmpty() || rep.warnings.isNotEmpty()) {
                                item {
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            rep.errors.forEach { Text("ERROR: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                                            rep.warnings.forEach { Text("WARN: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary) }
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

    if (showApkBrowser) {
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.OPEN_FILE,
            title = "Select APK File",
            subtitle = "Browse PaneVault storage directly",
            extensionFilter = listOf("apk"),
            filterLabel = "APK Files",
            initialFolderPath = defaultDir.absolutePath,
            onFilesSelected = { nodes ->
                showApkBrowser = false
                val pickedNode = nodes.firstOrNull() ?: return@PaneVaultFileBrowserDialog
                scope.launch {
                    isBusy = true
                    val staged = stagePaneVaultNodeToFile(context, pickedNode, "apk_signer_imports")
                    isBusy = false
                    if (staged != null) {
                        apkFile = staged
                        outputFileName = "${staged.nameWithoutExtension}_signed.apk"
                        verifyReport = null
                        statusMsg = "Selected ${staged.name}" to false
                    } else {
                        OperationLog.error("APK_SIGNER", "Failed staging ${pickedNode.name}")
                        statusMsg = "Could not open ${pickedNode.name}" to true
                    }
                }
            },
            onDismiss = { showApkBrowser = false }
        )
    }

    if (showKeystoreBrowser) {
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.OPEN_FILE,
            title = "Select Keystore File",
            subtitle = "Choose a .p12 / .jks / .keystore / .bks file",
            extensionFilter = listOf("p12", "pfx", "jks", "keystore", "bks"),
            filterLabel = "Keystores",
            initialFolderPath = defaultDir.absolutePath,
            onFilesSelected = { nodes ->
                showKeystoreBrowser = false
                val pickedNode = nodes.firstOrNull() ?: return@PaneVaultFileBrowserDialog
                scope.launch {
                    isBusy = true
                    val staged = stagePaneVaultNodeToFile(context, pickedNode, "apk_signer_imports")
                    isBusy = false
                    if (staged != null) {
                        keystoreFile = staged
                        aliases = emptyList()
                        statusMsg = "Loaded keystore ${staged.name}" to false
                    } else {
                        OperationLog.error("APK_SIGNER", "Failed staging keystore ${pickedNode.name}")
                        statusMsg = "Could not open ${pickedNode.name}" to true
                    }
                }
            },
            onDismiss = { showKeystoreBrowser = false }
        )
    }
}
