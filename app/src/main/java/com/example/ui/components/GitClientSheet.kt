package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.dev.GitClientEngine
import com.example.data.dev.GitFileChangeKind
import com.example.data.dev.GitRepoSnapshot
import com.example.ui.theme.LocalPaneVaultStyle
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GitClientSheet(
    directory: File,
    embedded: Boolean = false,
    onRefreshFiles: () -> Unit = {},
    onDismiss: () -> Unit
) {
    if (!embedded) BackHandler(onBack = onDismiss)
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    val scope = rememberCoroutineScope()

    var repoRoot by remember(directory) { mutableStateOf(GitClientEngine.findRepoRoot(directory)) }
    var snapshot by remember { mutableStateOf<GitRepoSnapshot?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<Pair<String, Boolean>?>(null) } // message, isError
    var activeTab by remember { mutableIntStateOf(0) } // 0=Changes, 1=History, 2=Branches, 3=Remotes

    var showCommitDialog by remember { mutableStateOf(false) }
    var showBranchDialog by remember { mutableStateOf(false) }
    var showCloneDialog by remember { mutableStateOf(false) }
    var showRemoteDialog by remember { mutableStateOf(false) }
    var diffModal by remember { mutableStateOf<Pair<String, String>?>(null) } // title, unifiedDiff
    var syncAuthDialog by remember { mutableStateOf<String?>(null) } // "pull" | "push"

    fun reload() {
        val root = repoRoot ?: return
        isLoading = true
        scope.launch {
            GitClientEngine.loadSnapshot(root).fold(
                onSuccess = { snapshot = it },
                onFailure = { statusBanner = (it.message ?: "Failed to read Git repo") to true }
            )
            isLoading = false
        }
    }

    LaunchedEffect(repoRoot) {
        if (repoRoot != null) reload()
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
                        IconButton(onClick = onDismiss, modifier = Modifier.testTag("git_close_btn")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Git Client", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            Text(
                                repoRoot?.name ?: directory.name,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (repoRoot != null) {
                            IconButton(onClick = { reload() }, modifier = Modifier.testTag("git_refresh_btn")) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh status")
                            }
                        }
                    }
                }
            }

            // Status Banner
            statusBanner?.let { (msg, isErr) ->
                Surface(
                    color = if (isErr) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            msg,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isErr) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { statusBanner = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            if (repoRoot == null) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Rounded.AccountTree, contentDescription = null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("No Git Repository Found", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Text(
                            "Initialize a new repository inside \"${directory.name}\" or clone an existing HTTPS repository.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        GitClientEngine.initRepo(directory).fold(
                                            onSuccess = {
                                                repoRoot = it
                                                statusBanner = "Initialized Git repository" to false
                                                onRefreshFiles()
                                            },
                                            onFailure = { statusBanner = (it.message ?: "Init failed") to true }
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("git_init_btn")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Init Repo")
                            }
                            OutlinedButton(
                                onClick = { showCloneDialog = true },
                                modifier = Modifier.testTag("git_clone_btn")
                            ) {
                                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Clone")
                            }
                        }
                    }
                }
            } else {
                val snap = snapshot
                // Branch & Actions Summary Strip
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistChip(
                            onClick = { activeTab = 2 },
                            leadingIcon = { Icon(Icons.Rounded.AccountTree, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(snap?.branch ?: "HEAD", fontWeight = FontWeight.SemiBold) }
                        )
                        AssistChip(
                            onClick = { showCommitDialog = true },
                            leadingIcon = { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Commit") },
                            modifier = Modifier.testTag("git_commit_btn")
                        )
                        AssistChip(
                            onClick = { syncAuthDialog = "pull" },
                            leadingIcon = { Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Pull") }
                        )
                        AssistChip(
                            onClick = { syncAuthDialog = "push" },
                            leadingIcon = { Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Push") }
                        )
                        AssistChip(
                            onClick = {
                                val root = repoRoot ?: return@AssistChip
                                scope.launch {
                                    GitClientEngine.stashSave(root).fold(
                                        onSuccess = { statusBanner = "Changes stashed" to false; reload() },
                                        onFailure = { statusBanner = (it.message ?: "Stash failed") to true }
                                    )
                                }
                            },
                            label = { Text("Stash (${snap?.stashCount ?: 0})") }
                        )
                        if ((snap?.stashCount ?: 0) > 0) {
                            AssistChip(
                                onClick = {
                                    val root = repoRoot ?: return@AssistChip
                                    scope.launch {
                                        GitClientEngine.stashPop(root).fold(
                                            onSuccess = { statusBanner = "Stash popped" to false; reload() },
                                            onFailure = { statusBanner = (it.message ?: "Pop failed") to true }
                                        )
                                    }
                                },
                                label = { Text("Pop Stash") }
                            )
                        }
                    }
                }

                TabRow(selectedTabIndex = activeTab) {
                    listOf(
                        "Changes (${snap?.changes?.size ?: 0})",
                        "History",
                        "Branches (${snap?.branches?.count { !it.isRemote } ?: 0})",
                        "Remotes"
                    ).forEachIndexed { idx, label ->
                        Tab(
                            selected = activeTab == idx,
                            onClick = { activeTab = idx },
                            text = { Text(label, maxLines = 1, fontSize = 12.sp) }
                        )
                    }
                }

                if (isLoading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (activeTab) {
                        0 -> { // Changes
                            val changes = snap?.changes.orEmpty()
                            Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (changes.isEmpty()) {
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(Icons.Rounded.Verified, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp))
                                            Text("Working tree clean", style = MaterialTheme.typography.titleSmall)
                                            Text("HEAD @ ${snap?.headShortHash ?: "—"}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                } else {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                val root = repoRoot ?: return@OutlinedButton
                                                scope.launch {
                                                    GitClientEngine.stageAll(root).fold(
                                                        onSuccess = { reload() },
                                                        onFailure = { statusBanner = (it.message ?: "Stage all failed") to true }
                                                    )
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Stage All") }
                                        Button(
                                            onClick = { showCommitDialog = true },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Commit Staged") }
                                    }
                                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        itemsIndexed(changes, key = { idx, it -> "${idx}_${it.staged}_${it.kind}_${it.path}" }) { _, item ->
                                            val badgeColor = when (item.kind) {
                                                GitFileChangeKind.ADDED -> Color(0xFF16A34A)
                                                GitFileChangeKind.DELETED, GitFileChangeKind.MISSING -> MaterialTheme.colorScheme.error
                                                GitFileChangeKind.CONFLICT -> Color(0xFFEA580C)
                                                else -> MaterialTheme.colorScheme.primary
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable {
                                                        val root = repoRoot ?: return@clickable
                                                        scope.launch {
                                                            GitClientEngine.getFileDiff(root, item.path, item.staged).fold(
                                                                onSuccess = { diff -> diffModal = item.path to diff },
                                                                onFailure = { statusBanner = (it.message ?: "Diff failed") to true }
                                                            )
                                                        }
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Checkbox(
                                                        checked = item.staged,
                                                        onCheckedChange = { shouldStage ->
                                                            val root = repoRoot ?: return@Checkbox
                                                            scope.launch {
                                                                val res = if (shouldStage) {
                                                                    GitClientEngine.stageFile(root, item.path)
                                                                } else {
                                                                    GitClientEngine.unstageFile(root, item.path)
                                                                }
                                                                res.onFailure { statusBanner = (it.message ?: "Failed") to true }
                                                                reload()
                                                            }
                                                        }
                                                    )
                                                    Surface(shape = RoundedCornerShape(4.dp), color = badgeColor.copy(alpha = 0.16f)) {
                                                        Text(
                                                            item.kind.badge,
                                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                                                            color = badgeColor,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(item.path, style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        Text(if (item.staged) "Staged" else "Unstaged", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                    if (!item.staged) {
                                                        IconButton(
                                                            onClick = {
                                                                val root = repoRoot ?: return@IconButton
                                                                scope.launch {
                                                                    GitClientEngine.discardFileChanges(root, item.path)
                                                                    reload()
                                                                    onRefreshFiles()
                                                                }
                                                            }
                                                        ) {
                                                            Icon(Icons.Rounded.Undo, contentDescription = "Discard changes", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        1 -> { // History
                            val df = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }
                            LazyColumn(
                                modifier = Modifier.fillMaxSize().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(snap?.commits.orEmpty(), key = { it.hash }) { c ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                val root = repoRoot ?: return@clickable
                                                scope.launch {
                                                    GitClientEngine.getCommitDiff(root, c.hash).fold(
                                                        onSuccess = { diff -> diffModal = "${c.shortHash} — ${c.message}" to diff },
                                                        onFailure = { statusBanner = (it.message ?: "Diff failed") to true }
                                                    )
                                                }
                                            }
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                                    Text(c.shortHash, style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                                }
                                                Text(c.author, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1)
                                                Text(df.format(Date(c.timestampMs)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Text(c.message, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }

                        2 -> { // Branches
                            Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { showBranchDialog = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("New Branch")
                                }
                                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(snap?.branches.orEmpty(), key = { it.name }) { br ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (br.isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceContainerLow,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable(enabled = !br.isCurrent && !br.isRemote) {
                                                    val root = repoRoot ?: return@clickable
                                                    scope.launch {
                                                        GitClientEngine.checkoutBranch(root, br.shortName).fold(
                                                            onSuccess = { statusBanner = "Switched to ${br.shortName}" to false; reload(); onRefreshFiles() },
                                                            onFailure = { statusBanner = (it.message ?: "Checkout failed") to true }
                                                        )
                                                    }
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    if (br.isRemote) Icons.Rounded.Cloud else Icons.Rounded.AccountTree,
                                                    contentDescription = null,
                                                    tint = if (br.isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(br.shortName, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = mono), fontWeight = if (br.isCurrent) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
                                                if (br.isCurrent) {
                                                    Text("HEAD", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                                } else if (!br.isRemote) {
                                                    IconButton(
                                                        onClick = {
                                                            val root = repoRoot ?: return@IconButton
                                                            scope.launch {
                                                                GitClientEngine.deleteBranch(root, br.shortName).fold(
                                                                    onSuccess = { reload() },
                                                                    onFailure = { statusBanner = (it.message ?: "Delete failed") to true }
                                                                )
                                                            }
                                                        }
                                                    ) {
                                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete branch", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        3 -> { // Remotes
                            Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { showRemoteDialog = true }, modifier = Modifier.weight(1f)) {
                                        Text("Add Remote")
                                    }
                                    OutlinedButton(onClick = { showCloneDialog = true }, modifier = Modifier.weight(1f)) {
                                        Text("Clone Repo")
                                    }
                                }
                                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(snap?.remotes.orEmpty(), key = { it.name }) { r ->
                                        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(r.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                Text(r.url, style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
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

    // Commit dialog
    if (showCommitDialog) {
        var message by remember { mutableStateOf("") }
        var author by remember { mutableStateOf("PaneVault Developer") }
        var email by remember { mutableStateOf("dev@panevault.local") }
        AlertDialog(
            onDismissRequest = { showCommitDialog = false },
            title = { Text("Commit Changes") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = message, onValueChange = { message = it }, label = { Text("Commit message") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = author, onValueChange = { author = it }, label = { Text("Author name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Author email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = message.isNotBlank() && repoRoot != null,
                    onClick = {
                        val root = repoRoot ?: return@Button
                        val cleanMsg = message.trim()
                        if (cleanMsg.isEmpty()) return@Button
                        showCommitDialog = false
                        scope.launch {
                            GitClientEngine.commit(root, cleanMsg, author.trim().ifBlank { "PaneVault Developer" }, email.trim().ifBlank { "dev@panevault.local" }).fold(
                                onSuccess = { hash -> statusBanner = "Committed $hash" to false; reload() },
                                onFailure = { statusBanner = (it.message ?: "Commit failed") to true }
                            )
                        }
                    }
                ) { Text("Commit") }
            },
            dismissButton = { TextButton(onClick = { showCommitDialog = false }) { Text("Cancel") } }
        )
    }

    if (showBranchDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBranchDialog = false },
            title = { Text("Create & Switch Branch") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Branch name") }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank() && repoRoot != null,
                    onClick = {
                        val root = repoRoot ?: return@Button
                        val cleanName = name.trim()
                        if (cleanName.isEmpty()) return@Button
                        showBranchDialog = false
                        scope.launch {
                            GitClientEngine.createBranch(root, cleanName, checkout = true).fold(
                                onSuccess = { statusBanner = "Created branch $cleanName" to false; reload() },
                                onFailure = { statusBanner = (it.message ?: "Failed") to true }
                            )
                        }
                    }
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showBranchDialog = false }) { Text("Cancel") } }
        )
    }

    if (showRemoteDialog) {
        var rName by remember { mutableStateOf("origin") }
        var rUrl by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRemoteDialog = false },
            title = { Text("Add Remote") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = rName, onValueChange = { rName = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = rUrl, onValueChange = { rUrl = it }, label = { Text("HTTPS URL") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    enabled = rName.isNotBlank() && rUrl.isNotBlank() && repoRoot != null,
                    onClick = {
                        val root = repoRoot ?: return@Button
                        val cleanName = rName.trim()
                        val cleanUrl = rUrl.trim()
                        showRemoteDialog = false
                        scope.launch {
                            GitClientEngine.addRemote(root, cleanName, cleanUrl).fold(
                                onSuccess = { statusBanner = "Added remote $cleanName" to false; reload() },
                                onFailure = { statusBanner = (it.message ?: "Failed") to true }
                            )
                        }
                    }
                ) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showRemoteDialog = false }) { Text("Cancel") } }
        )
    }

    if (showCloneDialog) {
        var url by remember { mutableStateOf("") }
        var folderName by remember { mutableStateOf("cloned_repo") }
        var user by remember { mutableStateOf("") }
        var token by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCloneDialog = false },
            title = { Text("Clone Repository") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("HTTPS Repo URL") }, singleLine = true)
                    OutlinedTextField(value = folderName, onValueChange = { folderName = it }, label = { Text("Target folder name") }, singleLine = true)
                    OutlinedTextField(value = user, onValueChange = { user = it }, label = { Text("Username (optional)") }, singleLine = true)
                    OutlinedTextField(value = token, onValueChange = { token = it }, label = { Text("Personal Access Token (optional)") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                }
            },
            confirmButton = {
                Button(
                    enabled = url.isNotBlank(),
                    onClick = {
                        val safeFolder = folderName.trim().replace("/", "_").replace("\\", "_").ifBlank { "repo" }
                        showCloneDialog = false
                        val dest = File(directory, safeFolder)
                        isLoading = true
                        scope.launch {
                            GitClientEngine.cloneRepo(url.trim(), dest, user, token).fold(
                                onSuccess = { repoRoot = it; statusBanner = "Cloned ${dest.name}" to false; onRefreshFiles() },
                                onFailure = { statusBanner = (it.message ?: "Clone failed") to true }
                            )
                            isLoading = false
                        }
                    }
                ) { Text("Clone") }
            },
            dismissButton = { TextButton(onClick = { showCloneDialog = false }) { Text("Cancel") } }
        )
    }

    syncAuthDialog?.let { mode ->
        var user by remember { mutableStateOf("") }
        var token by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { syncAuthDialog = null },
            title = { Text(if (mode == "pull") "Git Pull" else "Git Push") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Credentials are used in-memory only and never saved.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(value = user, onValueChange = { user = it }, label = { Text("Username (optional)") }, singleLine = true)
                    OutlinedTextField(value = token, onValueChange = { token = it }, label = { Text("Token / Password (optional)") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                }
            },
            confirmButton = {
                Button(
                    enabled = repoRoot != null,
                    onClick = {
                        val root = repoRoot ?: return@Button
                        syncAuthDialog = null
                        isLoading = true
                        scope.launch {
                            val res = if (mode == "pull") GitClientEngine.pull(root, username = user, tokenOrPassword = token)
                            else GitClientEngine.push(root, username = user, tokenOrPassword = token)
                            res.fold(
                                onSuccess = { msg -> statusBanner = msg to false; reload(); onRefreshFiles() },
                                onFailure = { statusBanner = (it.message ?: "$mode failed") to true }
                            )
                            isLoading = false
                        }
                    }
                ) { Text(if (mode == "pull") "Pull" else "Push") }
            },
            dismissButton = { TextButton(onClick = { syncAuthDialog = null }) { Text("Cancel") } }
        )
    }

    diffModal?.let { (title, diff) ->
        ModalBottomSheet(onDismissRequest = { diffModal = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 2)
                HorizontalDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    diff.lines().forEach { line ->
                        val color = when {
                            line.startsWith("+") && !line.startsWith("+++") -> Color(0xFF16A34A)
                            line.startsWith("-") && !line.startsWith("---") -> MaterialTheme.colorScheme.error
                            line.startsWith("@@") -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono, fontSize = 11.sp),
                            color = color
                        )
                    }
                }
            }
        }
    }
}
