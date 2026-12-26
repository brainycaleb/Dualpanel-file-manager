package com.example.data.dev

import com.example.data.ops.OperationLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.api.ListBranchCommand
import org.eclipse.jgit.diff.DiffFormatter
import org.eclipse.jgit.lib.ObjectId
import org.eclipse.jgit.lib.PersonIdent
import org.eclipse.jgit.lib.Repository
import org.eclipse.jgit.revwalk.RevCommit
import org.eclipse.jgit.revwalk.RevWalk
import org.eclipse.jgit.storage.file.FileRepositoryBuilder
import org.eclipse.jgit.transport.URIish
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider
import org.eclipse.jgit.treewalk.CanonicalTreeParser
import java.io.ByteArrayOutputStream
import java.io.File

enum class GitFileChangeKind(val badge: String) {
    MODIFIED("M"),
    ADDED("A"),
    DELETED("D"),
    UNTRACKED("?"),
    MISSING("!"),
    CONFLICT("U"),
    CHANGED("C")
}

data class GitFileStatusItem(
    val path: String,
    val staged: Boolean,
    val kind: GitFileChangeKind
)

data class GitCommitItem(
    val hash: String,
    val shortHash: String,
    val author: String,
    val email: String,
    val timestampMs: Long,
    val message: String,
    val fullMessage: String
)

data class GitBranchItem(
    val name: String,
    val shortName: String,
    val isCurrent: Boolean,
    val isRemote: Boolean
)

data class GitRemoteItem(
    val name: String,
    val url: String
)

data class GitRepoSnapshot(
    val repoRoot: File,
    val branch: String,
    val headShortHash: String,
    val isClean: Boolean,
    val changes: List<GitFileStatusItem>,
    val commits: List<GitCommitItem>,
    val branches: List<GitBranchItem>,
    val remotes: List<GitRemoteItem>,
    val stashCount: Int
)

/**
 * Pure local + HTTPS JGit client engine.
 * Credentials are passed only in-memory per network operation and are never persisted or logged.
 */
object GitClientEngine {

    fun findRepoRoot(start: File): File? {
        var dir: File? = if (start.isDirectory) start else start.parentFile
        while (dir != null) {
            if (File(dir, ".git").exists()) return dir
            dir = dir.parentFile
        }
        return null
    }

    private fun openRepo(repoRoot: File): Repository =
        FileRepositoryBuilder()
            .setGitDir(File(repoRoot, ".git"))
            .readEnvironment()
            .build()

    private fun safeResolve(repoRoot: File, relativePath: String): File {
        val rootCanonical = repoRoot.canonicalFile
        val target = File(rootCanonical, relativePath).canonicalFile
        val inside = target.path == rootCanonical.path || target.path.startsWith(rootCanonical.path + File.separator)
        require(inside) {
            "Path escapes repository root: $relativePath"
        }
        return target
    }

    suspend fun initRepo(directory: File): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (!directory.exists()) directory.mkdirs()
            Git.init().setDirectory(directory).call().use { }
            OperationLog.action("Git", "Initialized repository", target = directory.name)
            directory
        }.onFailure { err ->
            OperationLog.error("Git", "Init failed in ${directory.name}", err)
        }
    }

    suspend fun cloneRepo(
        remoteUrl: String,
        targetDir: File,
        username: String = "",
        tokenOrPassword: String = ""
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedUrl = remoteUrl.trim()
            require(
                trimmedUrl.startsWith("https://") ||
                    trimmedUrl.startsWith("http://") ||
                    trimmedUrl.startsWith("file://")
            ) { "Only HTTPS, HTTP, or local file:// repository URLs are supported." }
            if (!targetDir.exists()) targetDir.mkdirs()
            val cmd = Git.cloneRepository()
                .setURI(trimmedUrl)
                .setDirectory(targetDir)
            if (username.isNotBlank() || tokenOrPassword.isNotBlank()) {
                cmd.setCredentialsProvider(
                    UsernamePasswordCredentialsProvider(username.trim(), tokenOrPassword)
                )
            }
            cmd.call().use { }
            OperationLog.action("Git", "Cloned repository", target = targetDir.name, detail = "url=$trimmedUrl")
            targetDir
        }.onFailure { err ->
            OperationLog.error("Git", "Clone failed: $remoteUrl", err)
        }
    }

    suspend fun loadSnapshot(repoRoot: File, maxCommits: Int = 50): Result<GitRepoSnapshot> =
        withContext(Dispatchers.IO) {
            runCatching {
                openRepo(repoRoot).use { repo ->
                    Git(repo).use { git ->
                        val branch = repo.branch ?: "HEAD"
                        val headId = repo.resolve("HEAD")
                        val headShort = headId?.name()?.take(7) ?: "no commits"

                        val status = git.status().call()
                        val changes = buildList {
                            status.added.sorted().forEach { add(GitFileStatusItem(it, true, GitFileChangeKind.ADDED)) }
                            status.changed.sorted().forEach { add(GitFileStatusItem(it, true, GitFileChangeKind.CHANGED)) }
                            status.removed.sorted().forEach { add(GitFileStatusItem(it, true, GitFileChangeKind.DELETED)) }
                            status.conflicting.sorted().forEach { add(GitFileStatusItem(it, false, GitFileChangeKind.CONFLICT)) }
                            status.modified.sorted().forEach { add(GitFileStatusItem(it, false, GitFileChangeKind.MODIFIED)) }
                            status.missing.sorted().forEach { add(GitFileStatusItem(it, false, GitFileChangeKind.MISSING)) }
                            status.untracked.sorted().forEach { add(GitFileStatusItem(it, false, GitFileChangeKind.UNTRACKED)) }
                        }

                        val commits = if (headId != null) {
                            runCatching {
                                git.log().setMaxCount(maxCommits).call().map { c ->
                                    GitCommitItem(
                                        hash = c.name,
                                        shortHash = c.name.take(7),
                                        author = c.authorIdent?.name.orEmpty().ifBlank { "Unknown" },
                                        email = c.authorIdent?.emailAddress.orEmpty(),
                                        timestampMs = (c.commitTime.toLong()) * 1000L,
                                        message = c.shortMessage.orEmpty(),
                                        fullMessage = c.fullMessage.orEmpty()
                                    )
                                }
                            }.getOrDefault(emptyList())
                        } else emptyList()

                        val branches = runCatching {
                            git.branchList()
                                .setListMode(ListBranchCommand.ListMode.ALL)
                                .call()
                                .map { ref ->
                                    val full = ref.name
                                    val isRemote = full.startsWith("refs/remotes/")
                                    val shortName = when {
                                        full.startsWith("refs/heads/") -> full.removePrefix("refs/heads/")
                                        full.startsWith("refs/remotes/") -> full.removePrefix("refs/remotes/")
                                        else -> full
                                    }
                                    GitBranchItem(
                                        name = full,
                                        shortName = shortName,
                                        isCurrent = !isRemote && shortName == branch,
                                        isRemote = isRemote
                                    )
                                }
                                .sortedWith(compareBy<GitBranchItem> { it.isRemote }.thenByDescending { it.isCurrent }.thenBy { it.shortName })
                        }.getOrDefault(emptyList())

                        val remotes = runCatching {
                            git.remoteList().call().map { rc ->
                                GitRemoteItem(
                                    name = rc.name,
                                    url = rc.urIs.firstOrNull()?.toString().orEmpty()
                                )
                            }
                        }.getOrDefault(emptyList())

                        val stashCount = runCatching { git.stashList().call().size }.getOrDefault(0)

                        GitRepoSnapshot(
                            repoRoot = repoRoot,
                            branch = branch,
                            headShortHash = headShort,
                            isClean = status.isClean && changes.isEmpty(),
                            changes = changes,
                            commits = commits,
                            branches = branches,
                            remotes = remotes,
                            stashCount = stashCount
                        )
                    }
                }
            }
        }

    suspend fun stageFile(repoRoot: File, relativePath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolved = safeResolve(repoRoot, relativePath)
                openRepo(repoRoot).use { repo ->
                    Git(repo).use { git ->
                        if (resolved.exists()) {
                            git.add().addFilepattern(relativePath).call()
                        } else {
                            git.rm().addFilepattern(relativePath).call()
                        }
                    }
                }
                Unit
            }
        }

    suspend fun stageAll(repoRoot: File): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            openRepo(repoRoot).use { repo ->
                Git(repo).use { git ->
                    git.add().addFilepattern(".").call()
                    git.add().setUpdate(true).addFilepattern(".").call()
                }
            }
            Unit
        }
    }

    suspend fun unstageFile(repoRoot: File, relativePath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                safeResolve(repoRoot, relativePath)
                openRepo(repoRoot).use { repo ->
                    Git(repo).use { git ->
                        if (repo.resolve("HEAD") != null) {
                            git.reset().addPath(relativePath).call()
                        } else {
                            git.rm().setCached(true).addFilepattern(relativePath).call()
                        }
                    }
                }
                Unit
            }
        }

    suspend fun discardFileChanges(repoRoot: File, relativePath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolved = safeResolve(repoRoot, relativePath)
                openRepo(repoRoot).use { repo ->
                    Git(repo).use { git ->
                        val status = git.status().addPath(relativePath).call()
                        if (relativePath in status.untracked) {
                            if (resolved.exists()) resolved.deleteRecursively()
                        } else {
                            git.checkout().addPath(relativePath).call()
                        }
                    }
                }
                Unit
            }
        }

    suspend fun commit(
        repoRoot: File,
        message: String,
        authorName: String = "PaneVault Developer",
        authorEmail: String = "dev@panevault.local"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(message.isNotBlank()) { "Commit message cannot be empty." }
            openRepo(repoRoot).use { repo ->
                Git(repo).use { git ->
                    val person = PersonIdent(
                        authorName.trim().ifBlank { "PaneVault Developer" },
                        authorEmail.trim().ifBlank { "dev@panevault.local" }
                    )
                    val commit = git.commit()
                        .setMessage(message.trim())
                        .setAuthor(person)
                        .setCommitter(person)
                        .call()
                    val hash = commit.name.take(7)
                    OperationLog.action("Git", "Committed $hash", target = repoRoot.name, detail = message.trim().take(120))
                    hash
                }
            }
        }.onFailure { err ->
            OperationLog.error("Git", "Commit failed in ${repoRoot.name}", err)
        }
    }

    suspend fun createBranch(repoRoot: File, branchName: String, checkout: Boolean = true): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = branchName.trim()
                require(clean.isNotBlank() && !clean.contains(" ")) { "Invalid branch name." }
                openRepo(repoRoot).use { repo ->
                    Git(repo).use { git ->
                        git.branchCreate().setName(clean).call()
                        if (checkout) {
                            git.checkout().setName(clean).call()
                        }
                    }
                }
                Unit
            }
        }

    suspend fun checkoutBranch(repoRoot: File, shortName: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                openRepo(repoRoot).use { repo ->
                    Git(repo).use { git ->
                        git.checkout().setName(shortName).call()
                    }
                }
                Unit
            }
        }

    suspend fun deleteBranch(repoRoot: File, shortName: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                openRepo(repoRoot).use { repo ->
                    Git(repo).use { git ->
                        git.branchDelete().setBranchNames(shortName).setForce(false).call()
                    }
                }
                Unit
            }
        }

    suspend fun stashSave(repoRoot: File, message: String = "Workstation stash"): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                openRepo(repoRoot).use { repo ->
                    Git(repo).use { git ->
                        git.stashCreate().setWorkingDirectoryMessage(message).call()
                    }
                }
                Unit
            }
        }

    suspend fun stashPop(repoRoot: File): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            openRepo(repoRoot).use { repo ->
                Git(repo).use { git ->
                    val stashes = git.stashList().call()
                    require(stashes.isNotEmpty()) { "No stashes available." }
                    git.stashApply().call()
                    git.stashDrop().setStashRef(0).call()
                }
            }
            Unit
        }
    }

    suspend fun getFileDiff(repoRoot: File, relativePath: String, staged: Boolean): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                safeResolve(repoRoot, relativePath)
                openRepo(repoRoot).use { repo ->
                    Git(repo).use { git ->
                        val out = ByteArrayOutputStream()
                        val diffs = git.diff()
                            .setCached(staged)
                            .setPathFilter(org.eclipse.jgit.treewalk.filter.PathFilter.create(relativePath))
                            .setOutputStream(out)
                            .call()
                        if (diffs.isEmpty() && !staged) {
                            val f = safeResolve(repoRoot, relativePath)
                            if (f.exists() && f.isFile && f.length() < 256_000L) {
                                return@runCatching f.readLines().take(200).joinToString("\n") { "+ $it" }
                            }
                        }
                        out.toString(Charsets.UTF_8.name()).ifBlank { "(No textual diff available)" }
                    }
                }
            }
        }

    suspend fun getCommitDiff(repoRoot: File, commitHash: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                openRepo(repoRoot).use { repo ->
                    RevWalk(repo).use { revWalk ->
                        val commitId: ObjectId = repo.resolve(commitHash)
                            ?: throw IllegalArgumentException("Commit not found: $commitHash")
                        val commit: RevCommit = revWalk.parseCommit(commitId)
                        val out = ByteArrayOutputStream()
                        DiffFormatter(out).use { df ->
                            df.setRepository(repo)
                            val newTree = CanonicalTreeParser().apply {
                                repo.newObjectReader().use { r -> reset(r, commit.tree.id) }
                            }
                            val oldTree = CanonicalTreeParser().apply {
                                if (commit.parentCount > 0) {
                                    val parent = revWalk.parseCommit(commit.getParent(0).id)
                                    repo.newObjectReader().use { r -> reset(r, parent.tree.id) }
                                }
                            }
                            val entries = df.scan(oldTree, newTree)
                            entries.take(30).forEach { df.format(it) }
                        }
                        out.toString(Charsets.UTF_8.name()).ifBlank { "(Empty commit diff)" }
                    }
                }
            }.onFailure { err ->
                OperationLog.error("Git", "Commit diff failed: $commitHash", err)
            }
        }

    suspend fun addRemote(repoRoot: File, name: String, url: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(name.isNotBlank() && url.isNotBlank()) { "Remote name and URL are required." }
                openRepo(repoRoot).use { repo ->
                    Git(repo).use { git ->
                        git.remoteAdd()
                            .setName(name.trim())
                            .setUri(URIish(url.trim()))
                            .call()
                    }
                }
                Unit
            }
        }

    suspend fun pull(
        repoRoot: File,
        remote: String = "origin",
        username: String = "",
        tokenOrPassword: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            openRepo(repoRoot).use { repo ->
                Git(repo).use { git ->
                    val cmd = git.pull().setRemote(remote)
                    if (username.isNotBlank() || tokenOrPassword.isNotBlank()) {
                        cmd.setCredentialsProvider(
                            UsernamePasswordCredentialsProvider(username.trim(), tokenOrPassword)
                        )
                    }
                    val res = cmd.call()
                    val msg = if (res.isSuccessful) "Pull complete (${res.mergeResult?.mergeStatus ?: "up to date"})"
                    else "Pull finished with status: ${res.mergeResult?.mergeStatus ?: "unknown"}"
                    OperationLog.action("Git", msg, target = "$remote (${repoRoot.name})")
                    msg
                }
            }
        }.onFailure { err ->
            OperationLog.error("Git", "Pull failed from $remote", err)
        }
    }

    suspend fun push(
        repoRoot: File,
        remote: String = "origin",
        username: String = "",
        tokenOrPassword: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            openRepo(repoRoot).use { repo ->
                Git(repo).use { git ->
                    val cmd = git.push().setRemote(remote)
                    if (username.isNotBlank() || tokenOrPassword.isNotBlank()) {
                        cmd.setCredentialsProvider(
                            UsernamePasswordCredentialsProvider(username.trim(), tokenOrPassword)
                        )
                    }
                    val results = cmd.call().toList()
                    val summary = results.flatMap { it.remoteUpdates }
                        .joinToString(", ") { "${it.remoteName}: ${it.status}" }
                    val msg = if (summary.isBlank()) "Push completed" else "Push: $summary"
                    OperationLog.action("Git", msg, target = "$remote (${repoRoot.name})")
                    msg
                }
            }
        }.onFailure { err ->
            OperationLog.error("Git", "Push failed to $remote", err)
        }
    }
}
