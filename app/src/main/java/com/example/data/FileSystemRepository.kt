package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.ArrayDeque
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import com.example.data.archive.ArchiveCreateOptions
import com.example.data.archive.ArchiveEngine
import com.example.data.archive.ArchiveFormat
import com.example.data.ops.FileEngineSafety
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

fun interface TransferProgressCallback {
    fun onProgress(currentFile: String, bytesDelta: Long, filesCompletedDelta: Int)
}

/**
 * Cooperative pause gate shared by active file, archive, and media operations so users can
 * pause/resume long-running jobs cleanly while keeping cancellation instantaneous.
 */
object OperationPauseGate {
    private val paused = AtomicBoolean(false)

    val isPaused: Boolean get() = paused.get()

    fun setPaused(value: Boolean) {
        paused.set(value)
    }

    fun reset() {
        paused.set(false)
    }

    fun awaitIfPausedBlocking(ctx: kotlin.coroutines.CoroutineContext) {
        while (paused.get()) {
            ctx.ensureActive()
            try {
                Thread.sleep(60L)
            } catch (_: InterruptedException) {
                ctx.ensureActive()
            }
        }
    }

    suspend fun awaitIfPaused() {
        while (paused.get()) {
            currentCoroutineContext().ensureActive()
            kotlinx.coroutines.delay(60L)
        }
    }
}

class FileSystemRepository(
    private val context: Context,
    val rootShell: RootShellManager
) {
    val storageMonitor = StorageVolumeMonitor(context)

    companion object {
        private const val TRANSFER_BUFFER_SIZE = 256 * 1024 // 256 KB reusable buffer
        private const val ZIP_BUFFER_SIZE = 128 * 1024      // 128 KB ZIP stream buffer
        private const val CHANNEL_CHUNK_BYTES = 2L * 1024L * 1024L // 2 MB zero-copy slices

        inline fun computeStreamDigestsWithSample(
            input: InputStream,
            sampleLimit: Int = 128,
            crossinline onTick: () -> Unit = {}
        ): Triple<StreamDigestSummary, Int, ByteArray> {
            val md5Digest = MessageDigest.getInstance("MD5")
            val sha1Digest = MessageDigest.getInstance("SHA-1")
            val shaDigest = MessageDigest.getInstance("SHA-256")
            val crc32 = CRC32()
            val hexSample = ByteArray(sampleLimit)
            var hexLen = 0
            var totalRead = 0L
            input.use { stream ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    onTick()
                    val read = stream.read(buf)
                    if (read <= 0) break
                    if (hexLen < hexSample.size) {
                        val take = (hexSample.size - hexLen).coerceAtMost(read)
                        System.arraycopy(buf, 0, hexSample, hexLen, take)
                        hexLen += take
                    }
                    md5Digest.update(buf, 0, read)
                    sha1Digest.update(buf, 0, read)
                    shaDigest.update(buf, 0, read)
                    crc32.update(buf, 0, read)
                    totalRead += read
                }
            }
            val summary = StreamDigestSummary(
                md5Hex = md5Digest.digest().joinToString("") { "%02x".format(it) },
                sha1Hex = sha1Digest.digest().joinToString("") { "%02x".format(it) },
                sha256Hex = shaDigest.digest().joinToString("") { "%02x".format(it) },
                crc32Hex = String.format(Locale.US, "%08X", crc32.value),
                totalBytes = totalRead
            )
            return Triple(summary, hexLen, hexSample)
        }
    }

    data class StreamDigestSummary(
        val md5Hex: String,
        val sha1Hex: String,
        val sha256Hex: String,
        val crc32Hex: String,
        val totalBytes: Long
    )

    val dpfDir: File
        get() = File(context.filesDir, "DPF").apply { mkdirs() }

    val workspaceDir: File
        get() = File(dpfDir, "Workspace").apply { mkdirs() }

    val mediaDir: File
        get() = File(context.filesDir, "Media").apply { mkdirs() }

    val documentsDir: File
        get() = File(context.filesDir, "Documents").apply { mkdirs() }

    val archivesDir: File
        get() = File(context.filesDir, "Archives").apply { mkdirs() }

    val addonsDir: File
        get() = File(dpfDir, "Add-ons").apply { mkdirs() }

    val themesDir: File
        get() = File(dpfDir, "Themes").apply { mkdirs() }

    val fontsDir: File
        get() = File(dpfDir, "Fonts").apply { mkdirs() }

    /**
     * Migrates legacy top-level Workspace/Addons/Themes/Fonts directories into DPF/
     * and deletes empty unnecessary folders so the home workspace stays clean.
     */
    private fun migrateAndSanitizeWorkspace() {
        val migrations = listOf(
            "Workspace" to File(dpfDir, "Workspace"),
            "Addons" to File(dpfDir, "Add-ons"),
            "Themes" to File(dpfDir, "Themes"),
            "Fonts" to File(dpfDir, "Fonts")
        )
        for ((legacyName, targetDir) in migrations) {
            val legacyDir = File(context.filesDir, legacyName)
            if (legacyDir.exists() && legacyDir.isDirectory && legacyDir.canonicalPath != targetDir.canonicalPath) {
                targetDir.mkdirs()
                legacyDir.listFiles()?.forEach { child ->
                    val dest = File(targetDir, child.name)
                    if (!dest.exists()) {
                        val moved = child.renameTo(dest)
                        if (!moved) {
                            runCatching {
                                child.copyRecursively(dest, overwrite = false)
                                child.deleteRecursively()
                            }
                        }
                    }
                }
                if (legacyDir.listFiles().isNullOrEmpty()) {
                    legacyDir.delete()
                }
            }
        }
        // Remove duplicate ADDONS_README.md copy in Documents/ if present inside DPF/Add-ons
        val dupReadme = File(context.filesDir, "Documents/ADDONS_README.md")
        if (dupReadme.exists() && File(addonsDir, "ADDONS_README.md").exists()) {
            runCatching { dupReadme.delete() }
        }
        // Prune empty non-essential folders created by optional features
        listOf("DuplicateQuarantine", "OfflineMusic", "Playlists", "Media/Clips", "Media/Artwork").forEach { rel ->
            val dir = File(context.filesDir, rel)
            if (dir.isDirectory && dir.listFiles().isNullOrEmpty()) {
                runCatching { dir.delete() }
            }
        }
        // Ensure the 4 DPF subfolders always exist cleanly inside DPF/
        workspaceDir
        fontsDir
        addonsDir
        themesDir
    }

    /**
     * Seeds real local starter files inside app storage on first launch so users can immediately
     * test dual-pane copy/move, image zoom, audio playback, code editing, and ZIP extraction
     * without requesting prohibited broad storage permissions.
     */
    suspend fun ensureStarterWorkspace() = withContext(Dispatchers.IO) {
        migrateAndSanitizeWorkspace()
        val marker = File(context.filesDir, ".panevault_seeded_v1")
        if (marker.exists()) return@withContext

        val ws = workspaceDir
        val media = mediaDir
        val docs = documentsDir
        val archives = archivesDir

        File(docs, "README.md").writeText(
            """
            # PaneVault — Dual-Pane Commander

            Welcome to your zero-permission dual-pane workspace.

            ## Quick Tips
            - Tap **Pane A** or **Pane B** to set the active pane (glowing cobalt border).
            - Use **Copy →** or **Move →** in the bottom bar to transfer directly across panes.
            - Long-press any item to enter multi-select mode for batch Copy, Move, Zip, or Delete.
            - Open **Storage → Mount Folder** to browse real device directories via Storage Access Framework.
            - Use **Import Media** (Android Photo Picker) to bring photos & videos into any pane.
            - Toggle **Root Mode** in Settings or the top bar on rooted devices to elevate shell operations.

            ## Built-in Multimedia
            - Zoomable Image Viewer (pinch, pan, rotate, gallery prev/next)
            - Media3 ExoPlayer 1.5 + Free-Licensed FFmpeg 6.1 (LGPL) Video & Audio Engine
            - Code / Markdown Viewer & Live Editor
            - Native PDF Renderer & ZIP Archive Inspector
            """.trimIndent()
        )

        File(ws, "commander_config.json").writeText(
            """
            {
              "app": "PaneVault",
              "engine": "DualPane-POSIX-SAF",
              "multimedia": {
                "videoEngine": "Media3 ExoPlayer 1.5 + FFmpeg 6.1 (LGPL-3.0)",
                "imageLoader": "Coil 2.7",
                "pdfEngine": "Android PdfRenderer",
                "archiveEngine": "java.util.zip"
              },
              "rootSupport": {
                "safeShellEscaping": true,
                "supportedModes": ["ls", "cp", "mv", "rm", "mkdir", "chmod", "cat"]
              }
            }
            """.trimIndent()
        )

        File(ws, "diagnostics.sh").writeText(
            """
            #!/system/bin/sh
            # Quick device storage & environment check
            echo "=== Mounts ==="
            df -h /data 2>/dev/null || df /data
            echo "=== Identity ==="
            id
            echo "=== Kernel ==="
            uname -a
            """.trimIndent()
        )

        File(docs, "release_notes.txt").writeText(
            "PaneVault 1.0\n" +
                "----------------\n" +
                "• True side-by-side dual-pane file management\n" +
                "• Cross-backend copy/move (App Storage <-> SAF <-> Root)\n" +
                "• User-switchable Dark, Light, and System themes\n" +
                "• Real ZIP archive inspection, creation, and extraction\n" +
                "• Integrated Photo, Video, Audio, PDF, and Code viewers\n"
        )

        // Copy generated high-res artwork drawables into Media folder as real JPG files
        saveDrawableAsJpg(R.drawable.sample_studio_landscape_1798106314624, File(media, "Coastal_Twilight.jpg"))
        saveDrawableAsJpg(R.drawable.audio_cover_default_1798106329335, File(media, "Pulse_Waveform_Art.jpg"))

        // Synthesize a real playable 4-second ambient harmonic chime WAV for Media3 audio playback test
        val chimeFile = File(media, "Ambient_Chime.wav")
        if (!chimeFile.exists()) {
            writeAmbientWav(chimeFile)
        }

        // Create a real ZIP archive bundle in Archives/
        val sampleZip = File(archives, "starter_bundle.zip")
        if (!sampleZip.exists()) {
            runCatching {
                createZip(
                    sources = listOfNotNull(
                        fileNodeFromLocal(File(docs, "README.md")),
                        fileNodeFromLocal(File(ws, "commander_config.json")),
                        fileNodeFromLocal(File(ws, "diagnostics.sh"))
                    ),
                    destZip = sampleZip
                )
            }
        }

        marker.writeText("ok")
    }

    private fun saveDrawableAsJpg(resId: Int, target: File) {
        if (target.exists()) return
        runCatching {
            val bitmap = BitmapFactory.decodeResource(context.resources, resId) ?: return
            FileOutputStream(target).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            bitmap.recycle()
        }
    }

    private fun writeAmbientWav(target: File) {
        val sampleRate = 44100
        val durationSeconds = 4.0
        val totalSamples = (sampleRate * durationSeconds).toInt()
        val numChannels = 1
        val bitsPerSample = 16
        val byteRate = sampleRate * numChannels * bitsPerSample / 8
        val dataSize = totalSamples * numChannels * bitsPerSample / 8

        val buffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray())
        buffer.putInt(36 + dataSize)
        buffer.put("WAVE".toByteArray())
        buffer.put("fmt ".toByteArray())
        buffer.putInt(16)
        buffer.putShort(1) // PCM
        buffer.putShort(numChannels.toShort())
        buffer.putInt(sampleRate)
        buffer.putInt(byteRate)
        buffer.putShort((numChannels * bitsPerSample / 8).toShort())
        buffer.putShort(bitsPerSample.toShort())
        buffer.put("data".toByteArray())
        buffer.putInt(dataSize)

        val chordFreqs = doubleArrayOf(261.63, 329.63, 392.00, 493.88) // Cmaj7
        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val env = sin(PI * (i.toDouble() / totalSamples)).coerceAtLeast(0.0) * exp(-t * 0.45)
            var sample = 0.0
            for (f in chordFreqs) {
                sample += sin(2.0 * PI * f * t)
            }
            val value = (sample / chordFreqs.size * env * 0.65 * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            buffer.putShort(value.toShort())
        }

        FileOutputStream(target).use { it.write(buffer.array()) }
    }

    fun isAllFilesAccessGranted(): Boolean {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            runCatching { android.os.Environment.isExternalStorageManager() }.getOrDefault(false)
        } else {
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.READ_EXTERNAL_STORAGE
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }

    fun androidDataSafInitialUri(): Uri {
        return Uri.parse("content://com.android.externalstorage.documents/document/primary%3AAndroid%2Fdata")
    }

    fun buildStorageLocations(
        safBookmarks: List<Pair<String, String>>,
        rootGranted: Boolean
    ): List<StorageLocation> {
        val list = mutableListOf<StorageLocation>()
        val internalStat = runCatching { StatFs(context.filesDir.absolutePath) }.getOrNull()
        val total = internalStat?.totalBytes ?: 0L
        val free = internalStat?.availableBytes ?: 0L
        val extRoot = android.os.Environment.getExternalStorageDirectory()
        val extStat = runCatching { StatFs(extRoot.absolutePath) }.getOrNull()
        val allFilesOk = isAllFilesAccessGranted()

        // 1. Internal Storage & always-visible Root right next to it (greyed out read-only until Root is granted)
        list.add(
            StorageLocation(
                id = "internal_shared",
                label = "Internal Storage",
                subtitle = if (allFilesOk) extRoot.absolutePath else "Grant All Files Access for R/W",
                path = extRoot.absolutePath,
                backend = BackendType.LOCAL,
                totalBytes = extStat?.totalBytes ?: total,
                freeBytes = extStat?.availableBytes ?: free
            )
        )
        list.add(
            StorageLocation(
                id = "system_root",
                label = "Root",
                subtitle = if (rootGranted) "Elevated superuser access (R/W)" else "Read-only browse • Acquire Root to unlock",
                path = "/",
                backend = BackendType.ROOT
            )
        )
        list.addAll(storageMonitor.enumerateExternalStorageLocations())

        // 2. Documents
        list.add(
            StorageLocation(
                id = "app_docs",
                label = "Documents",
                subtitle = "Notes, Code & PDFs",
                path = documentsDir.absolutePath,
                backend = BackendType.LOCAL,
                totalBytes = total,
                freeBytes = free
            )
        )

        // 3. Media files
        list.add(
            StorageLocation(
                id = "app_media",
                label = "Media Files",
                subtitle = "Photos, Audio & Videos",
                path = mediaDir.absolutePath,
                backend = BackendType.LOCAL,
                totalBytes = total,
                freeBytes = free
            )
        )

        // 4. Archives
        list.add(
            StorageLocation(
                id = "app_archives",
                label = "Archives",
                subtitle = "ZIP, 7Z, TAR & Packages",
                path = archivesDir.absolutePath,
                backend = BackendType.LOCAL,
                totalBytes = total,
                freeBytes = free
            )
        )

        // Single sanitized DPF folder grouping Workspace, Fonts, Add-ons & Themes
        list.add(
            StorageLocation(
                id = "dpf_root",
                label = "DPF",
                subtitle = "Workspace • Fonts • Add-ons • Themes",
                path = dpfDir.absolutePath,
                backend = BackendType.LOCAL,
                totalBytes = total,
                freeBytes = free
            )
        )

        safBookmarks.forEach { (uriStr, label) ->
            val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return@forEach
            list.add(
                StorageLocation(
                    id = "saf:$uriStr",
                    label = label,
                    subtitle = "Mounted SAF Folder",
                    path = uriStr,
                    uri = uri,
                    backend = BackendType.SAF,
                    isRemovableOrSaf = true
                )
            )
        }
        return list
    }

    private val containerRedirects = ConcurrentHashMap<String, String>()

    fun consumeContainerRedirect(oldContainerPath: String): String? =
        containerRedirects.remove(oldContainerPath)

    fun parseArchiveVirtualPath(path: String): Pair<String, String>? {
        val idx = path.indexOf("!/")
        if (idx <= 0) return null
        val container = path.substring(0, idx)
        val sub = path.substring(idx + 2).trim('/')
        return container to sub
    }

    private suspend fun obtainContainerLocalFile(
        containerPath: String,
        containerUri: Uri?,
        backend: BackendType,
        rootEnabled: Boolean
    ): Pair<File, Boolean> {
        if (backend == BackendType.LOCAL) {
            val f = File(containerPath)
            if (f.exists() && f.canRead()) return f to false
        }
        val cacheDir = File(context.cacheDir, "arch_vfs_cache").apply { mkdirs() }
        val safeName = containerPath.substringAfterLast('/').ifBlank { "archive.zip" }
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val outFile = File(cacheDir, "${containerPath.hashCode().toUInt()}_$safeName")
        if (backend == BackendType.ROOT && rootEnabled) {
            val res = rootShell.execRoot(
                "cp -f ${rootShell.escapeArg(containerPath)} ${rootShell.escapeArg(outFile.absolutePath)} && chmod 644 ${rootShell.escapeArg(outFile.absolutePath)}"
            )
            if (!res.isSuccess) error(res.stderr.ifBlank { "Root read failed for archive" })
        } else if (containerUri != null) {
            context.contentResolver.openInputStream(containerUri)?.use { inp ->
                FileOutputStream(outFile).use { out -> inp.copyTo(out) }
            } ?: error("Cannot read archive stream")
        } else {
            val f = File(containerPath)
            if (!f.exists()) error("Archive not found: $containerPath")
            f.copyTo(outFile, overwrite = true)
        }
        return outFile to true
    }

    private suspend fun commitModifiedContainerFile(
        containerPath: String,
        containerUri: Uri?,
        backend: BackendType,
        localFile: File,
        isTempCopy: Boolean,
        rootEnabled: Boolean
    ) {
        if (!isTempCopy) return
        when {
            backend == BackendType.SAF && containerUri != null -> {
                context.contentResolver.openOutputStream(containerUri, "wt")?.use { out ->
                    FileInputStream(localFile).use { inp -> inp.copyTo(out) }
                } ?: error("Cannot write changes back to SAF archive")
            }
            backend == BackendType.ROOT && rootEnabled -> {
                val res = rootShell.execRoot(
                    "cp -f ${rootShell.escapeArg(localFile.absolutePath)} ${rootShell.escapeArg(containerPath)}"
                )
                if (!res.isSuccess) error(res.stderr.ifBlank { "Failed to write modified archive with Root" })
            }
        }
    }

    private fun performArchiveMutationWithAutoFallback(
        containerPath: String,
        localContainer: File,
        rootEnabled: Boolean,
        mutateFn: (File) -> Unit
    ): String? {
        val fmt = ArchiveEngine.detectFormat(localContainer).format
        if (fmt.supportsEdit) {
            mutateFn(localContainer)
            return null
        }
        // Read-only format (.rar, .img, .deb, .br, .lz4, .sz, etc.): convert seamlessly to sibling .zip
        val base = FileClassifier.stripArchiveExtension(localContainer.name).ifBlank { "archive" }
        val siblingZip = resolveUniqueLocalTarget(localContainer.parentFile ?: archivesDir, "$base.zip")
        val stageDir = File(context.cacheDir, "pv_upg_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            runCatching { ArchiveEngine.extract(localContainer, stageDir) }
            val existing = stageDir.listFiles()?.toList().orEmpty()
            ArchiveEngine.createArchive(
                sources = existing,
                outputFile = siblingZip,
                options = ArchiveCreateOptions(archiveName = siblingZip.name, format = ArchiveFormat.ZIP)
            )
            mutateFn(siblingZip)
            val newPath = if (containerPath.startsWith("/")) {
                File(File(containerPath).parentFile, siblingZip.name).absolutePath
            } else siblingZip.absolutePath
            containerRedirects[containerPath] = newPath
            return newPath
        } finally {
            stageDir.deleteRecursively()
        }
    }

    suspend fun listDirectory(
        path: String,
        uri: Uri?,
        backend: BackendType,
        rootEnabled: Boolean
    ): Result<List<FileNode>> = withContext(Dispatchers.IO) {
        parseArchiveVirtualPath(path)?.let {
            return@withContext listArchiveDirectory(path, uri, backend, rootEnabled)
        }
        when {
            backend == BackendType.SAF && uri != null -> listSafDirectory(uri)
            backend == BackendType.ROOT && rootEnabled -> rootShell.listDirectory(path)
            backend == BackendType.ROOT -> listLocalDirectory(path, asLockedRoot = true)
            else -> {
                val localRes = listLocalDirectory(path)
                if (localRes.isFailure && rootEnabled) {
                    rootShell.listDirectory(path)
                } else {
                    localRes
                }
            }
        }
    }

    suspend fun listArchiveDirectory(
        virtualPath: String,
        containerUri: Uri?,
        backend: BackendType,
        rootEnabled: Boolean
    ): Result<List<FileNode>> = withContext(Dispatchers.IO) {
        runCatching {
            val (containerPath, subPrefix) = parseArchiveVirtualPath(virtualPath)
                ?: error("Invalid archive path")
            val (localContainer, isTemp) = obtainContainerLocalFile(containerPath, containerUri, backend, rootEnabled)
            try {
                val details = ArchiveEngine.inspect(localContainer)
                val cleanSub = subPrefix.trim('/')
                val folderMap = LinkedHashMap<String, FileNode>()
                val fileList = mutableListOf<FileNode>()
                val containerTime = localContainer.lastModified()

                for (entry in details.entries) {
                    val clean = entry.name.replace('\\', '/').trim('/')
                    if (clean.isEmpty()) continue
                    if (cleanSub.isNotEmpty() && clean != cleanSub && !clean.startsWith("$cleanSub/")) continue
                    if (clean == cleanSub) continue

                    val rel = if (cleanSub.isEmpty()) clean else clean.removePrefix("$cleanSub/")
                    if (rel.isEmpty()) continue
                    val firstSeg = rel.substringBefore('/')
                    val fullEntryPath = if (cleanSub.isEmpty()) firstSeg else "$cleanSub/$firstSeg"
                    val isNested = rel.contains('/')
                    if (isNested || entry.isDirectory) {
                        if (!folderMap.containsKey(firstSeg)) {
                            folderMap[firstSeg] = FileNode(
                                id = "archdir:$containerPath|$fullEntryPath",
                                name = firstSeg,
                                path = "$containerPath!/$fullEntryPath",
                                uri = containerUri,
                                isDirectory = true,
                                sizeBytes = 0L,
                                lastModifiedMillis = if (entry.modifiedMillis > 0L) entry.modifiedMillis else containerTime,
                                mimeType = "inode/directory",
                                extension = "",
                                category = FileCategory.FOLDER,
                                permissions = "drwx",
                                isHidden = firstSeg.startsWith("."),
                                isReadable = true,
                                isWritable = true,
                                backend = backend,
                                archiveContainerPath = containerPath,
                                archiveEntryPath = fullEntryPath
                            )
                        }
                    } else {
                        val ext = firstSeg.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        fileList.add(
                            FileNode(
                                id = "archfile:$containerPath|$fullEntryPath",
                                name = firstSeg,
                                path = "$containerPath!/$fullEntryPath",
                                uri = containerUri,
                                isDirectory = false,
                                sizeBytes = entry.sizeBytes,
                                lastModifiedMillis = if (entry.modifiedMillis > 0L) entry.modifiedMillis else containerTime,
                                mimeType = FileClassifier.mimeTypeForExtension(ext),
                                extension = ext,
                                category = FileClassifier.classifyExtension(ext),
                                permissions = if (entry.encrypted) "-r-e" else "-rw-",
                                isHidden = firstSeg.startsWith("."),
                                isReadable = true,
                                isWritable = true,
                                backend = backend,
                                archiveContainerPath = containerPath,
                                archiveEntryPath = fullEntryPath
                            )
                        )
                    }
                }
                folderMap.values.toList() + fileList
            } finally {
                if (isTemp) runCatching { localContainer.delete() }
            }
        }
    }

    private fun listLocalDirectory(path: String, asLockedRoot: Boolean = false): Result<List<FileNode>> {
        val dir = File(path)
        if (!dir.exists()) return Result.failure(IllegalStateException("Directory does not exist: $path"))
        val files = dir.listFiles()
        if (files == null || (!dir.canRead() && files.isEmpty())) {
            if (asLockedRoot) {
                return Result.failure(IllegalStateException("Permission denied — acquire Root access to browse this folder"))
            }
            val docFile = runCatching { DocumentFile.fromFile(dir) }.getOrNull()
            if (docFile != null && docFile.canRead()) {
                val docChildren = docFile.listFiles()
                if (docChildren.isNotEmpty()) {
                    return Result.success(docChildren.map { child ->
                        val name = child.name ?: "Unnamed"
                        val isDir = child.isDirectory
                        val ext = if (isDir) "" else name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        FileNode(
                            id = "doc:${child.uri}",
                            name = name,
                            path = child.uri.toString(),
                            uri = child.uri,
                            isDirectory = isDir,
                            sizeBytes = if (isDir) 0L else child.length(),
                            lastModifiedMillis = child.lastModified(),
                            mimeType = if (isDir) "inode/directory" else FileClassifier.mimeTypeForExtension(ext),
                            extension = ext,
                            category = if (isDir) FileCategory.FOLDER else FileClassifier.classifyExtension(ext),
                            permissions = if (child.canWrite()) "rwx" else "r-x",
                            isHidden = name.startsWith("."),
                            isReadable = child.canRead(),
                            isWritable = child.canWrite(),
                            backend = BackendType.SAF
                        )
                    })
                }
            }
            return Result.failure(IllegalStateException("Cannot read external storage or OTG path. Please mount this folder via SAF folder picker (+) for full access."))
        }
        return Result.success(
            files.map { file ->
                val node = fileNodeFromLocal(file)
                if (asLockedRoot) {
                    node.copy(
                        id = "root:${node.path}",
                        isWritable = false,
                        backend = BackendType.ROOT
                    )
                } else {
                    node
                }
            }
        )
    }

    private fun listSafDirectory(uri: Uri): Result<List<FileNode>> {
        return runCatching {
            val doc = DocumentFile.fromTreeUri(context, uri)
                ?: DocumentFile.fromSingleUri(context, uri)
                ?: throw IllegalStateException("Unable to open mounted folder")
            if (!doc.canRead()) throw IllegalStateException("Permission lost — please re-mount this folder")
            doc.listFiles().map { child ->
                val name = child.name ?: "Unnamed"
                val isDir = child.isDirectory
                val ext = if (isDir) "" else name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                FileNode(
                    id = "saf:${child.uri}",
                    name = name,
                    path = child.uri.toString(),
                    uri = child.uri,
                    isDirectory = isDir,
                    sizeBytes = if (isDir) 0L else child.length(),
                    lastModifiedMillis = child.lastModified(),
                    mimeType = child.type ?: if (isDir) "inode/directory" else FileClassifier.mimeTypeForExtension(ext),
                    extension = ext,
                    category = if (isDir) FileCategory.FOLDER else FileClassifier.classifyExtension(ext),
                    permissions = buildString {
                        append(if (isDir) 'd' else '-')
                        append(if (child.canRead()) 'r' else '-')
                        append(if (child.canWrite()) 'w' else '-')
                        append('-')
                    },
                    isHidden = name.startsWith("."),
                    isReadable = child.canRead(),
                    isWritable = child.canWrite(),
                    backend = BackendType.SAF
                )
            }
        }
    }

    fun fileNodeFromLocal(file: File): FileNode {
        val quick = LinuxPosixMetadataEngine.quickLstatSummary(file)
        val isDir = if (quick.modeBits >= 0) quick.isDirectory else file.isDirectory
        val name = file.name.ifBlank { file.absolutePath }
        val ext = if (isDir) "" else name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val perms = quick.symbolicMode.ifBlank {
            buildString {
                append(if (isDir) 'd' else '-')
                append(if (file.canRead()) 'r' else '-')
                append(if (file.canWrite()) 'w' else '-')
                append(if (file.canExecute()) 'x' else '-')
            }
        }
        val size = when {
            isDir -> 0L
            quick.sizeBytes >= 0L -> quick.sizeBytes
            else -> file.length()
        }
        val mtime = if (quick.modifyMillis > 0L) quick.modifyMillis else file.lastModified()
        val ownerText = when {
            quick.uid == 0 -> "root"
            quick.uid == 1000 -> "system"
            file.absolutePath.startsWith(context.filesDir.absolutePath) -> "app"
            quick.uid > 0 -> "u${quick.uid}"
            else -> "sys"
        }
        return FileNode(
            id = "local:${file.absolutePath}",
            name = name,
            path = file.absolutePath,
            uri = Uri.fromFile(file),
            isDirectory = isDir,
            sizeBytes = size,
            lastModifiedMillis = mtime,
            mimeType = if (isDir) "inode/directory" else FileClassifier.mimeTypeForExtension(ext),
            extension = ext,
            category = if (isDir) FileCategory.FOLDER else FileClassifier.classifyExtension(ext),
            permissions = perms,
            owner = ownerText,
            isHidden = name.startsWith(".") || (!quick.isSymlink && file.isHidden),
            isReadable = file.canRead(),
            isWritable = file.canWrite(),
            isSymlink = quick.isSymlink,
            backend = BackendType.LOCAL,
            // Avoid blocking opendir/readdir syscalls for every subdirectory during listing
            childCount = null,
            posixOctal = quick.octalMode
        )
    }

    suspend fun createSymlink(
        parentDir: String,
        linkName: String,
        targetPath: String,
        rootEnabled: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanName = linkName.trim()
        if (cleanName.isEmpty() || cleanName.contains('/')) {
            return@withContext Result.failure(IllegalArgumentException("Invalid symbolic link name"))
        }
        val linkFile = File(parentDir, cleanName)
        if (linkFile.exists() || FileEngineSafety.isSymbolicLink(linkFile)) {
            return@withContext Result.failure(IllegalStateException("An entry named '$cleanName' already exists"))
        }
        LinuxPosixMetadataEngine.createSymlink(
            targetPath = targetPath,
            linkPath = linkFile.absolutePath,
            rootShell = rootShell,
            rootEnabled = rootEnabled
        )
    }

    suspend fun createFolder(pane: PaneState, folderName: String, rootEnabled: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            val clean = folderName.trim()
            if (clean.isEmpty() || clean.contains('/')) {
                return@withContext Result.failure(IllegalArgumentException("Invalid folder name"))
            }
            parseArchiveVirtualPath(pane.currentPath)?.let { (containerPath, subPrefix) ->
                return@withContext runCatching {
                    val (localArch, isTemp) = obtainContainerLocalFile(containerPath, pane.currentUri, pane.backend, rootEnabled)
                    try {
                        val relTarget = if (subPrefix.isEmpty()) clean else "$subPrefix/$clean"
                        val redirected = performArchiveMutationWithAutoFallback(containerPath, localArch, rootEnabled) { f ->
                            ArchiveEngine.createFolderInArchive(f, relTarget)
                        }
                        if (redirected == null) {
                            commitModifiedContainerFile(containerPath, pane.currentUri, pane.backend, localArch, isTemp, rootEnabled)
                        }
                    } finally {
                        if (isTemp) runCatching { localArch.delete() }
                    }
                }
            }
            when {
                pane.backend == BackendType.SAF && pane.currentUri != null -> {
                    runCatching {
                        val parent = DocumentFile.fromTreeUri(context, pane.currentUri)
                            ?: error("Cannot access target folder")
                        parent.createDirectory(clean) ?: error("Failed to create folder")
                    }.map { }
                }
                pane.backend == BackendType.ROOT && rootEnabled -> rootShell.mkdir(pane.currentPath, clean)
                else -> {
                    val target = File(pane.currentPath, clean)
                    if (target.exists()) return@withContext Result.failure(IllegalStateException("Folder already exists"))
                    if (target.mkdirs()) Result.success(Unit)
                    else if (rootEnabled) rootShell.mkdir(pane.currentPath, clean)
                    else Result.failure(IllegalStateException("Permission denied creating folder"))
                }
            }
        }

    suspend fun createTextFile(pane: PaneState, fileName: String, rootEnabled: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            val clean = fileName.trim()
            if (clean.isEmpty() || clean.contains('/')) {
                return@withContext Result.failure(IllegalArgumentException("Invalid file name"))
            }
            parseArchiveVirtualPath(pane.currentPath)?.let { (containerPath, subPrefix) ->
                return@withContext runCatching {
                    val (localArch, isTemp) = obtainContainerLocalFile(containerPath, pane.currentUri, pane.backend, rootEnabled)
                    val tmpDir = File(context.cacheDir, "pv_new_${System.currentTimeMillis()}").apply { mkdirs() }
                    try {
                        val emptyFile = File(tmpDir, clean).apply { createNewFile() }
                        val redirected = performArchiveMutationWithAutoFallback(containerPath, localArch, rootEnabled) { f ->
                            ArchiveEngine.addFilesToArchive(f, listOf(emptyFile), targetSubFolder = subPrefix)
                        }
                        if (redirected == null) {
                            commitModifiedContainerFile(containerPath, pane.currentUri, pane.backend, localArch, isTemp, rootEnabled)
                        }
                    } finally {
                        tmpDir.deleteRecursively()
                        if (isTemp) runCatching { localArch.delete() }
                    }
                }
            }
            when {
                pane.backend == BackendType.SAF && pane.currentUri != null -> {
                    val ext = clean.substringAfterLast('.', "txt")
                    val mime = FileClassifier.mimeTypeForExtension(ext)
                    runCatching {
                        val parent = DocumentFile.fromTreeUri(context, pane.currentUri)
                            ?: error("Cannot access target folder")
                        parent.createFile(mime, clean) ?: error("Failed to create file")
                    }.map { }
                }
                pane.backend == BackendType.ROOT && rootEnabled -> rootShell.createFile(pane.currentPath, clean)
                else -> {
                    val target = File(pane.currentPath, clean)
                    if (target.exists()) return@withContext Result.failure(IllegalStateException("File already exists"))
                    runCatching {
                        target.createNewFile()
                    }.fold(
                        onSuccess = {
                            if (it) Result.success(Unit)
                            else if (rootEnabled) rootShell.createFile(pane.currentPath, clean)
                            else Result.failure(IllegalStateException("Permission denied creating file"))
                        },
                        onFailure = {
                            if (rootEnabled) rootShell.createFile(pane.currentPath, clean)
                            else Result.failure(it)
                        }
                    )
                }
            }
        }

    suspend fun createNewArchive(
        pane: PaneState,
        archiveName: String,
        format: ArchiveFormat,
        rootEnabled: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val rawName = archiveName.trim().ifBlank { "new_archive" }
            val ext = format.extension
            val cleanName = if (rawName.lowercase(Locale.ROOT).endsWith(".$ext")) rawName
            else "${FileClassifier.stripArchiveExtension(rawName)}.$ext"
            val options = ArchiveCreateOptions(
                archiveName = cleanName,
                format = format,
                saveToOppositePane = false
            )
            val tmpDir = File(context.cacheDir, "pv_mkarch_${System.currentTimeMillis()}").apply { mkdirs() }
            try {
                val archiveVirtual = parseArchiveVirtualPath(pane.currentPath)
                val created = when {
                    archiveVirtual != null -> {
                        val staged = File(tmpDir, cleanName)
                        ArchiveEngine.createArchive(emptyList(), staged, options)
                        val (containerPath, subPrefix) = archiveVirtual
                        val (localArch, isTemp) = obtainContainerLocalFile(containerPath, pane.currentUri, pane.backend, rootEnabled)
                        try {
                            val redirected = performArchiveMutationWithAutoFallback(containerPath, localArch, rootEnabled) { f ->
                                ArchiveEngine.addFilesToArchive(f, listOf(staged), targetSubFolder = subPrefix)
                            }
                            if (redirected == null) {
                                commitModifiedContainerFile(containerPath, pane.currentUri, pane.backend, localArch, isTemp, rootEnabled)
                            }
                        } finally {
                            if (isTemp) runCatching { localArch.delete() }
                        }
                        cleanName
                    }
                    pane.backend == BackendType.SAF && pane.currentUri != null -> {
                        val staged = File(tmpDir, cleanName)
                        ArchiveEngine.createArchive(emptyList(), staged, options)
                        val destDoc = DocumentFile.fromTreeUri(context, pane.currentUri) ?: error("Cannot access target folder")
                        val doc = destDoc.createFile(FileClassifier.mimeTypeForExtension(ext), cleanName) ?: error("Failed to create archive")
                        context.contentResolver.openOutputStream(doc.uri)?.use { out ->
                            FileInputStream(staged).use { inp -> inp.copyTo(out) }
                        }
                        cleanName
                    }
                    else -> {
                        val destDir = File(pane.currentPath)
                        val target = resolveUniqueLocalTarget(destDir, cleanName)
                        if (destDir.canWrite()) {
                            ArchiveEngine.createArchive(emptyList(), target, options)
                            target.name
                        } else if (rootEnabled) {
                            val staged = File(tmpDir, cleanName)
                            ArchiveEngine.createArchive(emptyList(), staged, options)
                            val res = rootShell.execRoot(
                                "cp -f ${rootShell.escapeArg(staged.absolutePath)} ${rootShell.escapeArg(target.absolutePath)}"
                            )
                            if (!res.isSuccess) error(res.stderr.ifBlank { "Root write failed" })
                            target.name
                        } else {
                            error("Permission denied creating archive here")
                        }
                    }
                }
                created
            } finally {
                tmpDir.deleteRecursively()
            }
        }
    }

    suspend fun renameNode(node: FileNode, newName: String, rootEnabled: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            val clean = newName.trim()
            if (clean.isEmpty() || clean.contains('/')) {
                return@withContext Result.failure(IllegalArgumentException("Invalid name"))
            }
            if (node.isVirtualArchiveEntry) {
                val containerPath = node.archiveContainerPath ?: return@withContext Result.failure(IllegalStateException("Missing archive path"))
                val entryRel = node.archiveEntryPath ?: return@withContext Result.failure(IllegalStateException("Missing entry path"))
                return@withContext runCatching {
                    val parentRel = entryRel.substringBeforeLast('/', "")
                    val newRel = if (parentRel.isEmpty()) clean else "$parentRel/$clean"
                    val (localArch, isTemp) = obtainContainerLocalFile(containerPath, node.uri, node.backend, rootEnabled)
                    try {
                        val oldKey = if (node.isDirectory && !entryRel.endsWith("/")) "$entryRel/" else entryRel
                        val redirected = performArchiveMutationWithAutoFallback(containerPath, localArch, rootEnabled) { f ->
                            ArchiveEngine.renameEntry(f, oldKey, newRel)
                        }
                        if (redirected == null) {
                            commitModifiedContainerFile(containerPath, node.uri, node.backend, localArch, isTemp, rootEnabled)
                        }
                    } finally {
                        if (isTemp) runCatching { localArch.delete() }
                    }
                }
            }
            when {
                node.backend == BackendType.SAF && node.uri != null -> {
                    runCatching {
                        val doc = DocumentFile.fromSingleUri(context, node.uri)
                            ?: error("File not accessible")
                        if (!doc.renameTo(clean)) error("Rename failed on SAF provider")
                    }
                }
                node.backend == BackendType.ROOT && rootEnabled -> rootShell.rename(node.path, clean)
                else -> {
                    val src = File(node.path)
                    val dst = File(src.parentFile, clean)
                    if (dst.exists()) return@withContext Result.failure(IllegalStateException("Target name already exists"))
                    if (src.renameTo(dst)) Result.success(Unit)
                    else if (rootEnabled) rootShell.rename(node.path, clean)
                    else Result.failure(IllegalStateException("Rename failed (permission denied)"))
                }
            }
        }

    suspend fun deleteNode(node: FileNode, rootEnabled: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (node.isVirtualArchiveEntry) {
                val containerPath = node.archiveContainerPath ?: return@withContext Result.failure(IllegalStateException("Missing archive path"))
                val entryRel = node.archiveEntryPath ?: return@withContext Result.failure(IllegalStateException("Missing entry path"))
                return@withContext runCatching {
                    val (localArch, isTemp) = obtainContainerLocalFile(containerPath, node.uri, node.backend, rootEnabled)
                    try {
                        val redirected = performArchiveMutationWithAutoFallback(containerPath, localArch, rootEnabled) { f ->
                            ArchiveEngine.deleteEntries(f, setOf(entryRel))
                        }
                        if (redirected == null) {
                            commitModifiedContainerFile(containerPath, node.uri, node.backend, localArch, isTemp, rootEnabled)
                        }
                    } finally {
                        if (isTemp) runCatching { localArch.delete() }
                    }
                }
            }
            when {
                node.backend == BackendType.SAF && node.uri != null -> {
                    runCatching {
                        val doc = if (node.isDirectory) {
                            DocumentFile.fromTreeUri(context, node.uri)
                        } else {
                            DocumentFile.fromSingleUri(context, node.uri)
                        } ?: error("Item unavailable")
                        if (!doc.delete()) error("Could not delete ${node.name}")
                    }
                }
                node.backend == BackendType.ROOT && rootEnabled -> rootShell.delete(node.path)
                else -> {
                    val target = File(node.path)
                    val deleted = safeDeleteLocal(target)
                    if (deleted) Result.success(Unit)
                    else if (rootEnabled) rootShell.delete(node.path)
                    else Result.failure(IllegalStateException("Cannot delete ${node.name}"))
                }
            }
        }

    private fun safeDeleteLocal(target: File): Boolean {
        if (!target.exists() && !FileEngineSafety.isSymbolicLink(target)) return true
        // Never descend into symlinked directories when deleting! Delete the link itself.
        if (FileEngineSafety.isSymbolicLink(target)) {
            return target.delete()
        }
        if (target.isDirectory) {
            target.listFiles()?.forEach { child ->
                safeDeleteLocal(child)
            }
        }
        return target.delete()
    }

    suspend fun estimateTransferPlan(
        sources: List<FileNode>,
        onScanning: (String, Int, Long) -> Unit = { _, _, _ -> }
    ): TransferPlan = withContext(Dispatchers.IO) {
        var totalFiles = 0
        var totalBytes = 0L
        var lastEmit = 0L
        val ctx = currentCoroutineContext()

        for (src in sources) {
            ctx.ensureActive()
            if (src.isVirtualArchiveEntry) {
                if (!src.isDirectory) {
                    totalFiles++
                    totalBytes += src.sizeBytes.coerceAtLeast(0L)
                } else {
                    val containerPath = src.archiveContainerPath
                    val entryPrefix = src.archiveEntryPath?.trim('/')
                    if (containerPath != null && entryPrefix != null) {
                        val details = runCatching { ArchiveEngine.inspect(File(containerPath)) }.getOrNull()
                        if (details != null) {
                            for (e in details.entries) {
                                val clean = e.name.replace('\\', '/').trim('/')
                                if (!e.isDirectory && (clean == entryPrefix || clean.startsWith("$entryPrefix/"))) {
                                    totalFiles++
                                    totalBytes += e.sizeBytes.coerceAtLeast(0L)
                                }
                            }
                        } else {
                            totalFiles++
                        }
                    }
                }
                continue
            }
            if (!src.isDirectory) {
                totalFiles++
                val size = if (src.sizeBytes > 0L) src.sizeBytes else {
                    if (src.backend == BackendType.LOCAL) File(src.path).length() else 0L
                }
                totalBytes += size.coerceAtLeast(0L)
                continue
            }
            when (src.backend) {
                BackendType.LOCAL -> {
                    val rootDir = File(src.path)
                    val stack = ArrayDeque<File>()
                    stack.push(rootDir)
                    while (stack.isNotEmpty()) {
                        ctx.ensureActive()
                        val dir = stack.pop()
                        val children = dir.listFiles() ?: continue
                        for (child in children) {
                            if (FileEngineSafety.isSymbolicLink(child)) continue
                            if (child.isDirectory) {
                                stack.push(child)
                            } else {
                                totalFiles++
                                totalBytes += child.length().coerceAtLeast(0L)
                            }
                            val now = System.nanoTime() / 1_000_000L
                            if (now - lastEmit > 80L) {
                                lastEmit = now
                                onScanning(child.name, totalFiles, totalBytes)
                            }
                        }
                    }
                }
                BackendType.SAF -> {
                    val srcUri = src.uri ?: continue
                    val rootDoc = DocumentFile.fromTreeUri(context, srcUri) ?: continue
                    val stack = ArrayDeque<DocumentFile>()
                    stack.push(rootDoc)
                    while (stack.isNotEmpty()) {
                        ctx.ensureActive()
                        val dir = stack.pop()
                        for (child in dir.listFiles()) {
                            if (child.isDirectory) {
                                stack.push(child)
                            } else {
                                totalFiles++
                                totalBytes += child.length().coerceAtLeast(0L)
                            }
                            val now = System.nanoTime() / 1_000_000L
                            if (now - lastEmit > 80L) {
                                lastEmit = now
                                onScanning(child.name ?: "item", totalFiles, totalBytes)
                            }
                        }
                    }
                }
                BackendType.ROOT -> {
                    // Avoid expensive recursive root stat storms; count top-level item
                    totalFiles++
                    totalBytes += src.sizeBytes.coerceAtLeast(0L)
                }
            }
        }
        TransferPlan(totalFiles = totalFiles.coerceAtLeast(sources.size), totalBytes = totalBytes)
    }

    suspend fun copyOrMoveNode(
        source: FileNode,
        destPane: PaneState,
        move: Boolean,
        rootEnabled: Boolean,
        onProgress: TransferProgressCallback? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val ctx = currentCoroutineContext()
        ctx.ensureActive()

        // 1) Destination is inside a virtual archive (<archive>!/sub): works seamlessly from ANY source!
        val destArchive = parseArchiveVirtualPath(destPane.currentPath)
        if (destArchive != null) {
            return@withContext runCatching {
                val (destContainerPath, destSubPath) = destArchive
                val stageRoot = File(context.cacheDir, "pv_stage_in_${System.currentTimeMillis()}").apply { mkdirs() }
                try {
                    val stagedTarget = stageNodeToLocalDir(source, stageRoot, rootEnabled, ctx, onProgress)
                    val (localDestArch, isTemp) = obtainContainerLocalFile(
                        destContainerPath,
                        destPane.currentUri,
                        destPane.backend,
                        rootEnabled
                    )
                    try {
                        val redirected = performArchiveMutationWithAutoFallback(destContainerPath, localDestArch, rootEnabled) { f ->
                            ArchiveEngine.addFilesToArchive(
                                archiveFile = f,
                                sources = listOf(stagedTarget),
                                targetSubFolder = destSubPath,
                                ctx = ctx,
                                onProgress = { n, d, fDone -> onProgress?.onProgress(n, d, fDone) }
                            )
                        }
                        if (redirected == null) {
                            commitModifiedContainerFile(
                                destContainerPath,
                                destPane.currentUri,
                                destPane.backend,
                                localDestArch,
                                isTemp,
                                rootEnabled
                            )
                        }
                    } finally {
                        if (isTemp) runCatching { localDestArch.delete() }
                    }
                    if (move) {
                        ctx.ensureActive()
                        deleteNode(source, rootEnabled).getOrThrow()
                    }
                } finally {
                    stageRoot.deleteRecursively()
                }
            }
        }

        // 2) Source is inside a virtual archive (<archive>!/entry) copied/moved out to LOCAL / SAF / ROOT!
        if (source.isVirtualArchiveEntry) {
            return@withContext runCatching {
                val stageRoot = File(context.cacheDir, "pv_stage_out_${System.currentTimeMillis()}").apply { mkdirs() }
                try {
                    val stagedTarget = stageNodeToLocalDir(source, stageRoot, rootEnabled, ctx, onProgress)
                    val localStageNode = fileNodeFromLocal(stagedTarget)
                    copyOrMoveNode(localStageNode, destPane, move = false, rootEnabled = rootEnabled, onProgress = onProgress).getOrThrow()
                    if (move) {
                        ctx.ensureActive()
                        deleteNode(source, rootEnabled).getOrThrow()
                    }
                } finally {
                    stageRoot.deleteRecursively()
                }
            }
        }

        // Fast path: root to root
        if ((source.backend == BackendType.ROOT || destPane.backend == BackendType.ROOT) && rootEnabled) {
            if (source.backend != BackendType.SAF && destPane.backend != BackendType.SAF) {
                onProgress?.onProgress(source.name, 0L, 0)
                val res = if (move) {
                    rootShell.move(source.path, destPane.currentPath, source.name)
                } else {
                    rootShell.copy(source.path, destPane.currentPath, source.name)
                }
                if (res.isSuccess) onProgress?.onProgress(source.name, source.sizeBytes.coerceAtLeast(0L), 1)
                return@withContext res
            }
        }

        // Fast path: local to local
        if (source.backend == BackendType.LOCAL && destPane.backend == BackendType.LOCAL) {
            val srcFile = File(source.path)
            val dstDir = File(destPane.currentPath)
            val srcParent = srcFile.parentFile
            if (srcParent != null && srcParent.absolutePath == dstDir.absolutePath && move) {
                onProgress?.onProgress(source.name, source.sizeBytes.coerceAtLeast(0L), 1)
                return@withContext Result.success(Unit)
            }
            if (move && srcParent?.canonicalPath == dstDir.canonicalPath) {
                onProgress?.onProgress(source.name, source.sizeBytes.coerceAtLeast(0L), 1)
                return@withContext Result.success(Unit)
            }
            val uniqueTarget = resolveUniqueLocalTarget(dstDir, source.name)
            return@withContext runCatching {
                val srcSnap = FileEngineSafety.capturePermissions(srcFile)
                FileEngineSafety.assertSafeWithinBoundary(srcFile, srcFile.parentFile ?: srcFile, allowRootSymlink = true)
                // O(1) instant atomic rename on same volume — zero bytes copied!
                if (move && srcFile.renameTo(uniqueTarget)) {
                    FileEngineSafety.applyPermissions(uniqueTarget, srcSnap)
                    onProgress?.onProgress(source.name, source.sizeBytes.coerceAtLeast(0L), 1)
                    return@runCatching
                }
                val buffer = ByteArray(TRANSFER_BUFFER_SIZE)
                copyLocalRecursive(srcFile, uniqueTarget, buffer, ctx, onProgress, boundaryRoot = srcFile.parentFile ?: srcFile)
                if (move) {
                    ctx.ensureActive()
                    val verified = if (srcFile.isDirectory) uniqueTarget.exists() && uniqueTarget.isDirectory
                    else uniqueTarget.exists() && uniqueTarget.length() == srcFile.length()
                    if (!verified) error("Move verification failed before deleting source: ${source.name}")
                    safeDeleteLocal(srcFile)
                }
            }
        }

        // Cross-backend (SAF <-> Local or SAF <-> SAF)
        val buffer = ByteArray(TRANSFER_BUFFER_SIZE)
        val copyResult = when {
            destPane.backend == BackendType.SAF && destPane.currentUri != null -> {
                val destDoc = DocumentFile.fromTreeUri(context, destPane.currentUri)
                    ?: return@withContext Result.failure(IllegalStateException("Target SAF folder unavailable"))
                copyNodeToSaf(source, destDoc, buffer, ctx, onProgress)
            }
            destPane.backend == BackendType.LOCAL -> {
                val dstDir = File(destPane.currentPath)
                copyNodeFromSafToLocal(source, dstDir, buffer, ctx, onProgress)
            }
            else -> Result.failure(IllegalStateException("Unsupported cross-backend transfer"))
        }

        if (copyResult.isSuccess && move) {
            ctx.ensureActive()
            deleteNode(source, rootEnabled)
        } else {
            copyResult
        }
    }

    private suspend fun stageNodeToLocalDir(
        source: FileNode,
        stageRoot: File,
        rootEnabled: Boolean,
        ctx: kotlin.coroutines.CoroutineContext,
        onProgress: TransferProgressCallback?
    ): File {
        if (source.isVirtualArchiveEntry) {
            val containerPath = source.archiveContainerPath ?: error("Missing archive path")
            val entryRel = source.archiveEntryPath?.trim('/') ?: error("Missing entry path")
            val extractDir = File(stageRoot, "extract").apply { mkdirs() }
            val (localArch, isTemp) = obtainContainerLocalFile(containerPath, source.uri, source.backend, rootEnabled)
            try {
                ArchiveEngine.extract(
                    archiveFile = localArch,
                    destDir = extractDir,
                    onlyEntries = setOf(entryRel),
                    ctx = ctx,
                    onProgress = { n, d, f -> onProgress?.onProgress(n, d, f) }
                )
            } finally {
                if (isTemp) runCatching { localArch.delete() }
            }
            val extracted = File(extractDir, entryRel.replace('/', File.separatorChar))
            val target = File(stageRoot, source.name)
            if (extracted.exists()) {
                if (!extracted.renameTo(target)) {
                    if (extracted.isDirectory) extracted.copyRecursively(target, overwrite = true)
                    else extracted.copyTo(target, overwrite = true)
                }
            } else if (source.isDirectory) {
                target.mkdirs()
            } else {
                error("Could not extract archive item: ${source.name}")
            }
            extractDir.deleteRecursively()
            return target
        }

        val buffer = ByteArray(TRANSFER_BUFFER_SIZE)
        return when {
            source.backend == BackendType.SAF && source.uri != null -> {
                val dest = File(stageRoot, source.name)
                if (source.isDirectory) {
                    dest.mkdirs()
                    val doc = DocumentFile.fromTreeUri(context, source.uri) ?: error("Cannot traverse SAF folder")
                    copySafTreeToLocal(doc, dest, buffer, ctx, onProgress)
                } else {
                    context.contentResolver.openInputStream(source.uri)?.use { inp ->
                        FileOutputStream(dest).use { out ->
                            copyStreamCancellable(inp, out, buffer, source.name, ctx, onProgress)
                        }
                    } ?: error("Cannot read SAF source")
                }
                dest
            }
            source.backend == BackendType.ROOT && rootEnabled -> {
                val dest = File(stageRoot, source.name)
                val res = rootShell.execRoot(
                    "cp -r ${rootShell.escapeArg(source.path)} ${rootShell.escapeArg(dest.absolutePath)} && chmod -R a+r ${rootShell.escapeArg(dest.absolutePath)}"
                )
                if (!res.isSuccess) error(res.stderr.ifBlank { "Root copy failed" })
                dest
            }
            else -> {
                val src = File(source.path)
                val dest = File(stageRoot, source.name)
                copyLocalRecursive(src, dest, buffer, ctx, onProgress)
                dest
            }
        }
    }

    fun resolveUniqueLocalTargetPublic(dir: File, originalName: String): File =
        resolveUniqueLocalTarget(dir, originalName)

    fun isLocalDirectoryAccessible(path: String): Boolean {
        if (path.isBlank()) return false
        val dir = File(path)
        return dir.exists() && dir.isDirectory && dir.canRead()
    }

    fun copyLocalNodeTransactional(
        src: File,
        dst: File,
        boundaryRoot: File,
        ctx: kotlin.coroutines.CoroutineContext,
        onProgress: TransferProgressCallback?
    ) {
        copyLocalRecursive(src, dst, ByteArray(TRANSFER_BUFFER_SIZE), ctx, onProgress, boundaryRoot = boundaryRoot)
    }

    private fun resolveUniqueLocalTarget(dir: File, originalName: String): File {
        val candidate = File(dir, originalName)
        if (!candidate.exists()) return candidate
        val dotIdx = originalName.lastIndexOf('.')
        val base = if (dotIdx > 0) originalName.substring(0, dotIdx) else originalName
        val ext = if (dotIdx > 0) originalName.substring(dotIdx + 1) else ""
        var counter = 1
        while (true) {
            val name = if (ext.isNotEmpty()) "${base}_($counter).$ext" else "${base}_($counter)"
            val next = File(dir, name)
            if (!next.exists()) return next
            counter++
        }
    }

    private fun copyStreamCancellable(
        input: InputStream,
        output: OutputStream,
        buffer: ByteArray,
        fileName: String,
        ctx: kotlin.coroutines.CoroutineContext,
        onProgress: TransferProgressCallback?
    ) {
        while (true) {
            ctx.ensureActive()
            OperationPauseGate.awaitIfPausedBlocking(ctx)
            val read = input.read(buffer)
            if (read <= 0) break
            output.write(buffer, 0, read)
            onProgress?.onProgress(fileName, read.toLong(), 0)
        }
    }

    private fun copyLocalFileFast(
        src: File,
        dst: File,
        buffer: ByteArray,
        ctx: kotlin.coroutines.CoroutineContext,
        onProgress: TransferProgressCallback?
    ) {
        val fileName = src.name
        val snap = FileEngineSafety.capturePermissions(src)
        onProgress?.onProgress(fileName, 0L, 0)
        dst.parentFile?.mkdirs()
        val staging = FileEngineSafety.buildPartialStagingFile(dst)
        var completed = false
        try {
            FileInputStream(src).use { fis ->
                FileOutputStream(staging).use { fos ->
                    val inCh = fis.channel
                    val outCh = fos.channel
                    val totalSize = inCh.size()
                    if (totalSize > 0L) {
                        var pos = 0L
                        while (pos < totalSize) {
                            ctx.ensureActive()
                            OperationPauseGate.awaitIfPausedBlocking(ctx)
                            val remaining = totalSize - pos
                            val transferred = inCh.transferTo(pos, remaining.coerceAtMost(CHANNEL_CHUNK_BYTES), outCh)
                            if (transferred <= 0L) {
                                inCh.position(pos)
                                outCh.position(pos)
                                copyStreamCancellable(fis, fos, buffer, fileName, ctx, onProgress)
                                break
                            }
                            pos += transferred
                            onProgress?.onProgress(fileName, transferred, 0)
                        }
                    } else {
                        copyStreamCancellable(fis, fos, buffer, fileName, ctx, onProgress)
                    }
                    fos.fd.sync()
                }
            }
            if (dst.exists()) dst.delete()
            if (!staging.renameTo(dst)) {
                staging.copyTo(dst, overwrite = true)
                staging.delete()
            }
            FileEngineSafety.applyPermissions(dst, snap)
            completed = true
            onProgress?.onProgress(fileName, 0L, 1)
        } finally {
            if (!completed && staging.exists()) {
                runCatching { staging.delete() }
            }
        }
    }

    private fun copyLocalRecursive(
        src: File,
        dst: File,
        buffer: ByteArray,
        ctx: kotlin.coroutines.CoroutineContext,
        onProgress: TransferProgressCallback?,
        boundaryRoot: File = src.parentFile ?: src
    ) {
        ctx.ensureActive()
        FileEngineSafety.assertSafeWithinBoundary(src, boundaryRoot, allowRootSymlink = true)
        val snap = FileEngineSafety.capturePermissions(src)
        if (src.isDirectory) {
            dst.mkdirs()
            src.listFiles()?.forEach { child ->
                FileEngineSafety.assertSafeWithinBoundary(child, boundaryRoot, allowRootSymlink = false)
                copyLocalRecursive(child, File(dst, child.name), buffer, ctx, onProgress, boundaryRoot = boundaryRoot)
            }
            FileEngineSafety.applyPermissions(dst, snap)
        } else {
            copyLocalFileFast(src, dst, buffer, ctx, onProgress)
        }
    }

    private fun copyNodeToSaf(
        source: FileNode,
        destDirDoc: DocumentFile,
        buffer: ByteArray,
        ctx: kotlin.coroutines.CoroutineContext,
        onProgress: TransferProgressCallback?
    ): Result<Unit> = runCatching {
        ctx.ensureActive()
        if (source.isDirectory) {
            val targetSub = destDirDoc.createDirectory(source.name)
                ?: error("Failed to create ${source.name}")
            if (source.backend == BackendType.SAF && source.uri != null) {
                val srcDoc = DocumentFile.fromTreeUri(context, source.uri) ?: return@runCatching
                srcDoc.listFiles().forEach { child ->
                    copyDocToSaf(child, targetSub, buffer, ctx, onProgress)
                }
            } else {
                File(source.path).listFiles()?.forEach { child ->
                    copyLocalToSaf(child, targetSub, buffer, ctx, onProgress)
                }
            }
        } else {
            onProgress?.onProgress(source.name, 0L, 0)
            val created = destDirDoc.createFile(source.mimeType, source.name)
                ?: error("Failed to create ${source.name}")
            var completed = false
            try {
                val out: OutputStream = context.contentResolver.openOutputStream(created.uri)
                    ?: error("Cannot open output stream for ${source.name}")
                out.use { output ->
                    openInputStream(source).use { input ->
                        copyStreamCancellable(input, output, buffer, source.name, ctx, onProgress)
                    }
                }
                completed = true
                onProgress?.onProgress(source.name, 0L, 1)
            } finally {
                if (!completed) runCatching { created.delete() }
            }
        }
    }

    private fun copyLocalToSaf(
        src: File,
        destDirDoc: DocumentFile,
        buffer: ByteArray,
        ctx: kotlin.coroutines.CoroutineContext,
        onProgress: TransferProgressCallback?
    ) {
        ctx.ensureActive()
        if (src.isDirectory) {
            val sub = destDirDoc.createDirectory(src.name) ?: return
            src.listFiles()?.forEach { copyLocalToSaf(it, sub, buffer, ctx, onProgress) }
        } else {
            val ext = src.extension.lowercase(Locale.ROOT)
            val created = destDirDoc.createFile(FileClassifier.mimeTypeForExtension(ext), src.name) ?: return
            onProgress?.onProgress(src.name, 0L, 0)
            var completed = false
            try {
                context.contentResolver.openOutputStream(created.uri)?.use { out ->
                    FileInputStream(src).use { input ->
                        copyStreamCancellable(input, out, buffer, src.name, ctx, onProgress)
                    }
                }
                completed = true
                onProgress?.onProgress(src.name, 0L, 1)
            } finally {
                if (!completed) runCatching { created.delete() }
            }
        }
    }

    private fun copyDocToSaf(
        srcDoc: DocumentFile,
        destDirDoc: DocumentFile,
        buffer: ByteArray,
        ctx: kotlin.coroutines.CoroutineContext,
        onProgress: TransferProgressCallback?
    ) {
        ctx.ensureActive()
        val name = srcDoc.name ?: return
        if (srcDoc.isDirectory) {
            val sub = destDirDoc.createDirectory(name) ?: return
            srcDoc.listFiles().forEach { copyDocToSaf(it, sub, buffer, ctx, onProgress) }
        } else {
            val created = destDirDoc.createFile(srcDoc.type ?: "application/octet-stream", name) ?: return
            onProgress?.onProgress(name, 0L, 0)
            var completed = false
            try {
                context.contentResolver.openOutputStream(created.uri)?.use { out ->
                    context.contentResolver.openInputStream(srcDoc.uri)?.use { input ->
                        copyStreamCancellable(input, out, buffer, name, ctx, onProgress)
                    }
                }
                completed = true
                onProgress?.onProgress(name, 0L, 1)
            } finally {
                if (!completed) runCatching { created.delete() }
            }
        }
    }

    private fun copyNodeFromSafToLocal(
        source: FileNode,
        destDir: File,
        buffer: ByteArray,
        ctx: kotlin.coroutines.CoroutineContext,
        onProgress: TransferProgressCallback?
    ): Result<Unit> = runCatching {
        ctx.ensureActive()
        val srcUri = source.uri ?: error("Missing source URI")
        if (source.isDirectory) {
            val targetSub = resolveUniqueLocalTarget(destDir, source.name).apply { mkdirs() }
            val srcDoc = DocumentFile.fromTreeUri(context, srcUri) ?: error("Cannot traverse source folder")
            copySafTreeToLocal(srcDoc, targetSub, buffer, ctx, onProgress)
        } else {
            onProgress?.onProgress(source.name, 0L, 0)
            val targetFile = resolveUniqueLocalTarget(destDir, source.name)
            val staging = FileEngineSafety.buildPartialStagingFile(targetFile)
            var completed = false
            try {
                context.contentResolver.openInputStream(srcUri)?.use { input ->
                    FileOutputStream(staging).use { out ->
                        copyStreamCancellable(input, out, buffer, source.name, ctx, onProgress)
                        out.fd.sync()
                    }
                } ?: error("Cannot read source stream")
                if (!staging.renameTo(targetFile)) {
                    staging.copyTo(targetFile, overwrite = true)
                    staging.delete()
                }
                if (source.lastModifiedMillis > 0L) {
                    runCatching { targetFile.setLastModified(source.lastModifiedMillis) }
                }
                completed = true
                onProgress?.onProgress(source.name, 0L, 1)
            } finally {
                if (!completed && staging.exists()) runCatching { staging.delete() }
            }
        }
    }

    private fun copySafTreeToLocal(
        srcDoc: DocumentFile,
        dstDir: File,
        buffer: ByteArray,
        ctx: kotlin.coroutines.CoroutineContext,
        onProgress: TransferProgressCallback?
    ) {
        srcDoc.listFiles().forEach { child ->
            ctx.ensureActive()
            val name = child.name ?: return@forEach
            if (child.isDirectory) {
                val sub = File(dstDir, name).apply { mkdirs() }
                copySafTreeToLocal(child, sub, buffer, ctx, onProgress)
                if (child.lastModified() > 0L) runCatching { sub.setLastModified(child.lastModified()) }
            } else {
                val outFile = File(dstDir, name)
                val staging = FileEngineSafety.buildPartialStagingFile(outFile)
                onProgress?.onProgress(name, 0L, 0)
                var completed = false
                try {
                    context.contentResolver.openInputStream(child.uri)?.use { input ->
                        FileOutputStream(staging).use { out ->
                            copyStreamCancellable(input, out, buffer, name, ctx, onProgress)
                            out.fd.sync()
                        }
                    }
                    if (!staging.renameTo(outFile)) {
                        staging.copyTo(outFile, overwrite = true)
                        staging.delete()
                    }
                    if (child.lastModified() > 0L) runCatching { outFile.setLastModified(child.lastModified()) }
                    completed = true
                    onProgress?.onProgress(name, 0L, 1)
                } finally {
                    if (!completed && staging.exists()) runCatching { staging.delete() }
                }
            }
        }
    }

    suspend fun importUrisIntoPane(
        uris: List<Uri>,
        pane: PaneState,
        onProgress: TransferProgressCallback? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val ctx = currentCoroutineContext()
            val buffer = ByteArray(TRANSFER_BUFFER_SIZE)
            var count = 0
            for (uri in uris) {
                ctx.ensureActive()
                val displayName = queryDisplayName(uri) ?: "imported_${System.currentTimeMillis()}_$count"
                onProgress?.onProgress(displayName, 0L, 0)
                val mime = context.contentResolver.getType(uri)
                    ?: FileClassifier.mimeTypeForExtension(displayName.substringAfterLast('.', ""))
                if (pane.backend == BackendType.SAF && pane.currentUri != null) {
                    val destDoc = DocumentFile.fromTreeUri(context, pane.currentUri) ?: continue
                    val created = destDoc.createFile(mime, displayName) ?: continue
                    var completed = false
                    try {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            context.contentResolver.openOutputStream(created.uri)?.use { out ->
                                copyStreamCancellable(input, out, buffer, displayName, ctx, onProgress)
                            }
                        }
                        completed = true
                    } finally {
                        if (!completed) runCatching { created.delete() }
                    }
                } else {
                    val targetDir = File(pane.currentPath).takeIf { it.canWrite() } ?: workspaceDir
                    val target = resolveUniqueLocalTarget(targetDir, displayName)
                    val staging = FileEngineSafety.buildPartialStagingFile(target)
                    var completed = false
                    try {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(staging).use { out ->
                                copyStreamCancellable(input, out, buffer, displayName, ctx, onProgress)
                                out.fd.sync()
                            }
                        }
                        if (!staging.renameTo(target)) {
                            staging.copyTo(target, overwrite = true)
                            staging.delete()
                        }
                        completed = true
                    } finally {
                        if (!completed && staging.exists()) runCatching { staging.delete() }
                    }
                }
                count++
                onProgress?.onProgress(displayName, 0L, 1)
            }
            count
        }
    }

    fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    fun queryFileSize(uri: Uri): Long {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else 0L
                } ?: 0L
        }.getOrDefault(0L)
    }

    private fun openInputStream(node: FileNode): InputStream {
        return if (node.backend == BackendType.SAF && node.uri != null) {
            context.contentResolver.openInputStream(node.uri)
                ?: throw IllegalStateException("Cannot open SAF stream for ${node.name}")
        } else {
            FileInputStream(File(node.path))
        }
    }

    suspend fun readTextFile(node: FileNode, rootEnabled: Boolean): Result<String> =
        withContext(Dispatchers.IO) {
            if (node.isVirtualArchiveEntry) {
                return@withContext runCatching {
                    val file = materializeLocalCacheFile(node, rootEnabled).getOrThrow()
                    file.inputStream().use { inp ->
                        val maxBytes = 512 * 1024
                        val buf = ByteArray(maxBytes)
                        val read = inp.read(buf)
                        if (read <= 0) "" else String(buf, 0, read, Charsets.UTF_8)
                    }
                }
            }
            if (node.backend == BackendType.ROOT && rootEnabled) {
                return@withContext rootShell.readText(node.path)
            }
            runCatching {
                val maxBytes = 512 * 1024 // 512 KB editor cap for snappy UI
                openInputStream(node).use { input ->
                    val buffer = ByteArrayOutputStream()
                    val chunk = ByteArray(8192)
                    var total = 0
                    while (total < maxBytes) {
                        val read = input.read(chunk)
                        if (read <= 0) break
                        buffer.write(chunk, 0, read)
                        total += read
                    }
                    val text = buffer.toString(Charsets.UTF_8.name())
                    if (total >= maxBytes) "$text\n\n/* … truncated at 512 KB for editing performance … */"
                    else text
                }
            }.recoverCatching { err ->
                if (rootEnabled && node.backend != BackendType.SAF) {
                    rootShell.readText(node.path).getOrThrow()
                } else {
                    throw err
                }
            }
        }

    suspend fun writeTextFile(node: FileNode, content: String, rootEnabled: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            writeBinaryBytes(node, content.toByteArray(Charsets.UTF_8), rootEnabled)
        }

    suspend fun readBinaryForHex(
        node: FileNode,
        rootEnabled: Boolean,
        maxBytes: Int = 8 * 1024 * 1024
    ): Result<Pair<ByteArray, Boolean>> = withContext(Dispatchers.IO) {
        runCatching {
            val fileToRead = if (node.isVirtualArchiveEntry || node.backend == BackendType.ROOT) {
                materializeLocalCacheFile(node, rootEnabled).getOrThrow()
            } else null

            val inp: InputStream = if (fileToRead != null) FileInputStream(fileToRead) else openInputStream(node)
            inp.use { stream ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(64 * 1024)
                var total = 0
                var truncated = false
                while (true) {
                    val toRead = (maxBytes - total).coerceAtMost(buf.size)
                    if (toRead <= 0) {
                        if (stream.read() >= 0) truncated = true
                        break
                    }
                    val r = stream.read(buf, 0, toRead)
                    if (r <= 0) break
                    out.write(buf, 0, r)
                    total += r
                }
                out.toByteArray() to truncated
            }
        }
    }

    suspend fun writeBinaryBytes(
        node: FileNode,
        bytes: ByteArray,
        rootEnabled: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (node.isVirtualArchiveEntry) {
            val containerPath = node.archiveContainerPath ?: return@withContext Result.failure(IllegalStateException("Missing archive container"))
            val entryRel = node.archiveEntryPath?.trim('/') ?: return@withContext Result.failure(IllegalStateException("Missing entry path"))
            return@withContext runCatching {
                val (localArch, isTemp) = obtainContainerLocalFile(containerPath, node.uri, node.backend, rootEnabled)
                val tmpDir = File(context.cacheDir, "pv_write_entry_${System.currentTimeMillis()}").apply { mkdirs() }
                try {
                    val entryFileName = entryRel.substringAfterLast('/')
                    val parentSub = entryRel.substringBeforeLast('/', "")
                    val staged = File(tmpDir, entryFileName).apply { writeBytes(bytes) }
                    val redirected = performArchiveMutationWithAutoFallback(containerPath, localArch, rootEnabled) { f ->
                        runCatching { ArchiveEngine.deleteEntries(f, setOf(entryRel)) }
                        ArchiveEngine.addFilesToArchive(f, listOf(staged), targetSubFolder = parentSub)
                    }
                    if (redirected == null) {
                        commitModifiedContainerFile(containerPath, node.uri, node.backend, localArch, isTemp, rootEnabled)
                    }
                } finally {
                    tmpDir.deleteRecursively()
                    if (isTemp) runCatching { localArch.delete() }
                }
            }
        }
        if (node.backend == BackendType.ROOT && rootEnabled) {
            return@withContext runCatching {
                val tmp = File(context.cacheDir, "pv_root_wr_${System.currentTimeMillis()}").apply { writeBytes(bytes) }
                try {
                    val res = rootShell.execRoot(
                        "cp -f ${rootShell.escapeArg(tmp.absolutePath)} ${rootShell.escapeArg(node.path)}"
                    )
                    if (!res.isSuccess) error(res.stderr.ifBlank { "Root write failed" })
                } finally {
                    tmp.delete()
                }
            }
        }
        runCatching {
            if (node.backend == BackendType.SAF && node.uri != null) {
                context.contentResolver.openOutputStream(node.uri, "wt")?.use { out ->
                    out.write(bytes)
                } ?: error("Cannot write SAF document")
            } else {
                val target = File(node.path)
                target.parentFile?.takeIf { !it.exists() }?.mkdirs()
                target.writeBytes(bytes)
            }
        }.recoverCatching { err ->
            if (rootEnabled && node.backend != BackendType.SAF) {
                val tmp = File(context.cacheDir, "pv_root_wr2_${System.currentTimeMillis()}").apply { writeBytes(bytes) }
                try {
                    val res = rootShell.execRoot(
                        "cp -f ${rootShell.escapeArg(tmp.absolutePath)} ${rootShell.escapeArg(node.path)}"
                    )
                    if (!res.isSuccess) throw err
                } finally {
                    tmp.delete()
                }
            } else {
                throw err
            }
        }
    }

    suspend fun materializeLocalCacheFile(node: FileNode, rootEnabled: Boolean): Result<File> =
        withContext(Dispatchers.IO) {
            if (node.isVirtualArchiveEntry && !node.isDirectory) {
                return@withContext runCatching {
                    val containerPath = node.archiveContainerPath ?: error("Missing archive path")
                    val entryRel = node.archiveEntryPath ?: error("Missing entry path")
                    val (localArch, isTemp) = obtainContainerLocalFile(containerPath, node.uri, node.backend, rootEnabled)
                    val outDir = File(context.cacheDir, "viewer_arch_${System.currentTimeMillis()}").apply { mkdirs() }
                    try {
                        ArchiveEngine.extract(
                            archiveFile = localArch,
                            destDir = outDir,
                            onlyEntries = setOf(entryRel)
                        )
                        val extracted = File(outDir, entryRel.replace('/', File.separatorChar))
                        if (!extracted.exists()) error("Could not extract archive entry: ${node.name}")
                        extracted
                    } finally {
                        if (isTemp) runCatching { localArch.delete() }
                    }
                }
            }
            if (node.backend == BackendType.LOCAL) {
                val f = File(node.path)
                if (f.exists() && f.canRead()) return@withContext Result.success(f)
            }
            runCatching {
                val cacheDir = File(context.cacheDir, "viewer_cache").apply { mkdirs() }
                val safeName = node.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val outFile = File(cacheDir, "${System.currentTimeMillis()}_$safeName")
                if (node.backend == BackendType.ROOT && rootEnabled) {
                    val res = rootShell.execRoot(
                        "cp -f ${rootShell.escapeArg(node.path)} ${rootShell.escapeArg(outFile.absolutePath)} && chmod 644 ${rootShell.escapeArg(outFile.absolutePath)}"
                    )
                    if (!res.isSuccess) error(res.stderr.ifBlank { "Root read failed" })
                } else {
                    openInputStream(node).use { input ->
                        FileOutputStream(outFile).use { out -> input.copyTo(out) }
                    }
                }
                outFile
            }
        }

    suspend fun createZipFromNodes(
        sources: List<FileNode>,
        destPane: PaneState,
        archiveName: String,
        onProgress: TransferProgressCallback? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanName = if (archiveName.endsWith(".zip", ignoreCase = true)) archiveName else "$archiveName.zip"
        runCatching {
            val ctx = currentCoroutineContext()
            val targetDir = if (destPane.backend == BackendType.LOCAL) File(destPane.currentPath)
            else File(context.cacheDir, "zip_tmp").apply { mkdirs() }
            val tempZip = resolveUniqueLocalTarget(targetDir, cleanName)
            var completed = false
            try {
                createZip(sources, tempZip, ctx, onProgress)
                if (destPane.backend == BackendType.SAF && destPane.currentUri != null) {
                    val destDoc = DocumentFile.fromTreeUri(context, destPane.currentUri) ?: error("Cannot access SAF folder")
                    val created = destDoc.createFile("application/zip", cleanName) ?: error("Failed to create ZIP")
                    val buffer = ByteArray(TRANSFER_BUFFER_SIZE)
                    context.contentResolver.openOutputStream(created.uri)?.use { out ->
                        FileInputStream(tempZip).use { input ->
                            copyStreamCancellable(input, out, buffer, cleanName, ctx, null)
                        }
                    }
                    tempZip.delete()
                }
                completed = true
            } finally {
                if (!completed && tempZip.exists()) runCatching { tempZip.delete() }
            }
            cleanName
        }
    }

    private fun createZip(
        sources: List<FileNode>,
        destZip: File,
        ctx: kotlin.coroutines.CoroutineContext = kotlin.coroutines.EmptyCoroutineContext,
        onProgress: TransferProgressCallback? = null
    ) {
        val buffer = ByteArray(ZIP_BUFFER_SIZE)
        ZipOutputStream(BufferedOutputStream(FileOutputStream(destZip), ZIP_BUFFER_SIZE)).use { zos ->
            for (src in sources) {
                ctx.ensureActive()
                if (src.backend == BackendType.LOCAL) {
                    addFileToZip(File(src.path), src.name, zos, buffer, ctx, onProgress)
                } else if (src.backend == BackendType.SAF && src.uri != null && !src.isDirectory) {
                    onProgress?.onProgress(src.name, 0L, 0)
                    val entry = ZipEntry(src.name)
                    zos.putNextEntry(entry)
                    openInputStream(src).use { input ->
                        copyStreamCancellable(input, zos, buffer, src.name, ctx, onProgress)
                    }
                    zos.closeEntry()
                    onProgress?.onProgress(src.name, 0L, 1)
                }
            }
        }
    }

    private fun addFileToZip(
        file: File,
        entryName: String,
        zos: ZipOutputStream,
        buffer: ByteArray,
        ctx: kotlin.coroutines.CoroutineContext,
        onProgress: TransferProgressCallback?
    ) {
        ctx.ensureActive()
        if (!file.exists()) return
        if (file.isDirectory) {
            val dirEntry = if (entryName.endsWith("/")) entryName else "$entryName/"
            zos.putNextEntry(ZipEntry(dirEntry))
            zos.closeEntry()
            file.listFiles()?.forEach { child ->
                addFileToZip(child, "$dirEntry${child.name}", zos, buffer, ctx, onProgress)
            }
        } else {
            onProgress?.onProgress(file.name, 0L, 0)
            zos.putNextEntry(ZipEntry(entryName))
            FileInputStream(file).use { input ->
                copyStreamCancellable(input, zos, buffer, file.name, ctx, onProgress)
            }
            zos.closeEntry()
            onProgress?.onProgress(file.name, 0L, 1)
        }
    }

    private fun resolveArchiveLocalFile(node: FileNode, rootEnabled: Boolean): File {
        if (node.backend == BackendType.LOCAL) {
            val f = File(node.path)
            if (f.exists() && f.canRead()) return f
        }
        error("Archive requires local access")
    }

    private suspend fun obtainReadableArchiveFile(node: FileNode, rootEnabled: Boolean): File =
        if (node.backend == BackendType.LOCAL && File(node.path).let { it.exists() && it.canRead() }) {
            File(node.path)
        } else {
            materializeLocalCacheFile(node, rootEnabled).getOrThrow()
        }

    suspend fun inspectArchive(node: FileNode, rootEnabled: Boolean): Result<List<ArchiveEntryInfo>> =
        inspectArchiveDetails(node, rootEnabled).map { it.entries }

    suspend fun inspectArchiveDetails(
        node: FileNode,
        rootEnabled: Boolean,
        password: String = ""
    ): Result<com.example.data.archive.ArchiveDetails> = withContext(Dispatchers.IO) {
        runCatching {
            val localFile = obtainReadableArchiveFile(node, rootEnabled)
            com.example.data.archive.ArchiveEngine.inspect(localFile, password)
        }
    }

    suspend fun createArchiveFromNodes(
        sources: List<FileNode>,
        destPane: PaneState,
        options: com.example.data.archive.ArchiveCreateOptions,
        rootEnabled: Boolean,
        onProgress: TransferProgressCallback? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val ctx = currentCoroutineContext()
            val stagedTemp = mutableListOf<File>()
            val localSources = mutableListOf<File>()
            val stageDir = File(context.cacheDir, "arch_stage_${System.currentTimeMillis()}")
            try {
                for (src in sources) {
                    ctx.ensureActive()
                    if (src.backend == BackendType.LOCAL) {
                        val f = File(src.path)
                        if (f.exists()) localSources.add(f)
                    } else {
                        stageDir.mkdirs()
                        if (!src.isDirectory) {
                            val tmp = File(stageDir, src.name)
                            if (src.backend == BackendType.ROOT && rootEnabled) {
                                val res = rootShell.execRoot(
                                    "cp -f ${rootShell.escapeArg(src.path)} ${rootShell.escapeArg(tmp.absolutePath)} && chmod 644 ${rootShell.escapeArg(tmp.absolutePath)}"
                                )
                                if (!res.isSuccess) error(res.stderr.ifBlank { "Root read failed for ${src.name}" })
                            } else {
                                openInputStream(src).use { inp -> FileOutputStream(tmp).use { out -> inp.copyTo(out) } }
                            }
                            localSources.add(tmp)
                            stagedTemp.add(tmp)
                        }
                    }
                }
                if (localSources.isEmpty()) error("No readable files selected.")

                val effectiveFormat = if (
                    options.format.category == com.example.data.archive.ArchiveCategory.COMPRESSION_ONLY &&
                    (localSources.size > 1 || localSources.first().isDirectory)
                ) {
                    when (options.format) {
                        com.example.data.archive.ArchiveFormat.GZIP -> com.example.data.archive.ArchiveFormat.TAR_GZ
                        com.example.data.archive.ArchiveFormat.BZIP2 -> com.example.data.archive.ArchiveFormat.TAR_BZ2
                        com.example.data.archive.ArchiveFormat.XZ -> com.example.data.archive.ArchiveFormat.TAR_XZ
                        com.example.data.archive.ArchiveFormat.LZMA -> com.example.data.archive.ArchiveFormat.TAR_LZMA
                        else -> com.example.data.archive.ArchiveFormat.TAR_GZ
                    }
                } else options.format

                val rawName = options.archiveName.trim().ifBlank { "archive" }
                val ext = effectiveFormat.extension
                val cleanName = if (rawName.lowercase().endsWith(".$ext")) rawName
                else "${FileClassifier.stripArchiveExtension(rawName)}.$ext"

                val targetDir = if (destPane.backend == BackendType.LOCAL) File(destPane.currentPath)
                else File(context.cacheDir, "arch_out_${System.currentTimeMillis()}").apply { mkdirs() }
                val outTarget = resolveUniqueLocalTarget(targetDir, cleanName)
                val finalOut = com.example.data.archive.ArchiveEngine.createArchive(
                    sources = localSources,
                    outputFile = outTarget,
                    options = options.copy(archiveName = outTarget.name),
                    ctx = ctx,
                    onProgress = { name, delta, filesDone -> onProgress?.onProgress(name, delta, filesDone) }
                )

                val createdParts = com.example.data.archive.SplitArchiveHelper.findVolumeSet(finalOut).parts
                if (destPane.backend == BackendType.SAF && destPane.currentUri != null) {
                    val destDoc = DocumentFile.fromTreeUri(context, destPane.currentUri)
                        ?: error("Cannot access SAF folder")
                    val buf = ByteArray(TRANSFER_BUFFER_SIZE)
                    for (part in createdParts) {
                        val mime = FileClassifier.mimeTypeForExtension(part.extension)
                        val doc = destDoc.createFile(mime, part.name) ?: error("Failed to create ${part.name}")
                        context.contentResolver.openOutputStream(doc.uri)?.use { out ->
                            FileInputStream(part).use { inp ->
                                copyStreamCancellable(inp, out, buf, part.name, ctx, null)
                            }
                        }
                    }
                    targetDir.deleteRecursively()
                }

                if (createdParts.size > 1) "${finalOut.name} (${createdParts.size} volumes)"
                else finalOut.name
            } finally {
                if (stageDir.exists()) stageDir.deleteRecursively()
            }
        }
    }

    suspend fun extractArchive(
        node: FileNode,
        destPane: PaneState,
        rootEnabled: Boolean,
        onProgress: TransferProgressCallback? = null
    ): Result<String> = extractArchiveAdvanced(node, destPane, null, "", rootEnabled, onProgress)

    suspend fun extractArchiveAdvanced(
        node: FileNode,
        destPane: PaneState,
        onlyEntries: Set<String>?,
        password: String = "",
        rootEnabled: Boolean,
        onProgress: TransferProgressCallback? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val ctx = currentCoroutineContext()
            val stripped = com.example.data.archive.SplitArchiveHelper.stripSplitSuffix(node.name)
            val folderName = FileClassifier.stripArchiveExtension(stripped).ifBlank { "extracted" }
            val localArchive = obtainReadableArchiveFile(node, rootEnabled)
            val extractRoot = if (destPane.backend == BackendType.LOCAL) {
                if (onlyEntries != null) File(destPane.currentPath).apply { mkdirs() }
                else resolveUniqueLocalTarget(File(destPane.currentPath), folderName).apply { mkdirs() }
            } else {
                File(context.cacheDir, "unzip_${System.currentTimeMillis()}").apply { mkdirs() }
            }
            com.example.data.archive.ArchiveEngine.extract(
                archiveFile = localArchive,
                destDir = extractRoot,
                onlyEntries = onlyEntries,
                password = password,
                ctx = ctx,
                onProgress = { name, delta, filesDone -> onProgress?.onProgress(name, delta, filesDone) }
            )
            if (destPane.backend == BackendType.SAF && destPane.currentUri != null) {
                val destDoc = DocumentFile.fromTreeUri(context, destPane.currentUri)
                    ?: error("Target SAF folder unavailable")
                copyLocalToSaf(extractRoot, destDoc, ByteArray(TRANSFER_BUFFER_SIZE), ctx, null)
                extractRoot.deleteRecursively()
            }
            if (onlyEntries != null) "${onlyEntries.size} selected item(s)" else extractRoot.name
        }
    }

    suspend fun addNodesToArchive(
        archiveNode: FileNode,
        sources: List<FileNode>,
        targetSubFolder: String = "",
        password: String = "",
        rootEnabled: Boolean,
        onProgress: TransferProgressCallback? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val ctx = currentCoroutineContext()
            val localArchive = resolveArchiveLocalFile(archiveNode, rootEnabled)
            val localSources = sources.mapNotNull { s ->
                if (s.backend == BackendType.LOCAL) File(s.path).takeIf { it.exists() } else null
            }
            if (localSources.isEmpty()) error("Select local files to add into the archive.")
            com.example.data.archive.ArchiveEngine.addFilesToArchive(
                archiveFile = localArchive,
                sources = localSources,
                targetSubFolder = targetSubFolder,
                password = password,
                ctx = ctx,
                onProgress = { name, delta, filesDone -> onProgress?.onProgress(name, delta, filesDone) }
            )
        }
    }

    suspend fun deleteArchiveEntries(
        archiveNode: FileNode,
        entryNames: Set<String>,
        password: String = "",
        rootEnabled: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val localArchive = resolveArchiveLocalFile(archiveNode, rootEnabled)
            com.example.data.archive.ArchiveEngine.deleteEntries(
                archiveFile = localArchive,
                entryNames = entryNames,
                password = password,
                ctx = currentCoroutineContext()
            )
        }
    }

    suspend fun renameArchiveEntry(
        archiveNode: FileNode,
        oldName: String,
        newName: String,
        password: String = "",
        rootEnabled: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val localArchive = resolveArchiveLocalFile(archiveNode, rootEnabled)
            com.example.data.archive.ArchiveEngine.renameEntry(
                archiveFile = localArchive,
                oldName = oldName,
                newName = newName,
                password = password,
                ctx = currentCoroutineContext()
            )
        }
    }

    suspend fun createArchiveFolder(
        archiveNode: FileNode,
        folderPath: String,
        password: String = "",
        rootEnabled: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val localArchive = resolveArchiveLocalFile(archiveNode, rootEnabled)
            com.example.data.archive.ArchiveEngine.createFolderInArchive(
                archiveFile = localArchive,
                folderPath = folderPath,
                password = password,
                ctx = currentCoroutineContext()
            )
        }
    }

    suspend fun convertArchiveNode(
        archiveNode: FileNode,
        destPane: PaneState,
        options: com.example.data.archive.ArchiveCreateOptions,
        sourcePassword: String = "",
        rootEnabled: Boolean,
        onProgress: TransferProgressCallback? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val ctx = currentCoroutineContext()
            val localArchive = obtainReadableArchiveFile(archiveNode, rootEnabled)
            val destDir = if (destPane.backend == BackendType.LOCAL) File(destPane.currentPath)
            else File(context.cacheDir, "conv_out_${System.currentTimeMillis()}").apply { mkdirs() }
            val ext = options.format.extension
            val base = FileClassifier.stripArchiveExtension(
                com.example.data.archive.SplitArchiveHelper.stripSplitSuffix(archiveNode.name)
            ).ifBlank { "converted" }
            val outFile = resolveUniqueLocalTarget(destDir, "$base.$ext")
            val created = com.example.data.archive.ArchiveEngine.convertArchive(
                sourceFile = localArchive,
                destFile = outFile,
                options = options,
                sourcePassword = sourcePassword,
                ctx = ctx,
                onProgress = { name, delta, filesDone -> onProgress?.onProgress(name, delta, filesDone) }
            )
            if (destPane.backend == BackendType.SAF && destPane.currentUri != null) {
                val destDoc = DocumentFile.fromTreeUri(context, destPane.currentUri) ?: error("SAF target unavailable")
                val parts = com.example.data.archive.SplitArchiveHelper.findVolumeSet(created).parts
                val buf = ByteArray(TRANSFER_BUFFER_SIZE)
                for (p in parts) {
                    val doc = destDoc.createFile(FileClassifier.mimeTypeForExtension(p.extension), p.name) ?: continue
                    context.contentResolver.openOutputStream(doc.uri)?.use { out ->
                        FileInputStream(p).use { inp -> copyStreamCancellable(inp, out, buf, p.name, ctx, null) }
                    }
                }
                destDir.deleteRecursively()
            }
            created.name
        }
    }

    suspend fun verifyArchiveNode(
        archiveNode: FileNode,
        password: String = "",
        rootEnabled: Boolean,
        onProgress: TransferProgressCallback? = null
    ): Result<com.example.data.archive.ArchiveIntegrityReport> = withContext(Dispatchers.IO) {
        runCatching {
            val localArchive = obtainReadableArchiveFile(archiveNode, rootEnabled)
            com.example.data.archive.ArchiveRepairEngine.verifyIntegrity(
                file = localArchive,
                password = password,
                ctx = currentCoroutineContext(),
                onProgress = { name, delta, filesDone -> onProgress?.onProgress(name, delta, filesDone) }
            )
        }
    }

    suspend fun repairArchiveNode(
        archiveNode: FileNode,
        destPane: PaneState,
        password: String = "",
        rootEnabled: Boolean,
        onProgress: TransferProgressCallback? = null
    ): Result<com.example.data.archive.ArchiveRepairReport> = withContext(Dispatchers.IO) {
        runCatching {
            val localArchive = obtainReadableArchiveFile(archiveNode, rootEnabled)
            val destDir = if (destPane.backend == BackendType.LOCAL) File(destPane.currentPath)
            else (localArchive.parentFile ?: context.cacheDir)
            com.example.data.archive.ArchiveRepairEngine.repairArchive(
                file = localArchive,
                destDir = destDir,
                password = password,
                ctx = currentCoroutineContext(),
                onProgress = { name, delta, filesDone -> onProgress?.onProgress(name, delta, filesDone) }
            )
        }
    }

    suspend fun inspectZipUncompressedStats(node: FileNode, rootEnabled: Boolean): TransferPlan =
        withContext(Dispatchers.IO) {
            runCatching {
                val localFile = obtainReadableArchiveFile(node, rootEnabled)
                val details = com.example.data.archive.ArchiveEngine.inspect(localFile)
                TransferPlan(
                    totalFiles = details.entryCount.coerceAtLeast(1),
                    totalBytes = if (details.uncompressedTotalBytes > 0L) details.uncompressedTotalBytes else details.compressedTotalBytes
                )
            }.getOrDefault(TransferPlan(1, node.sizeBytes.coerceAtLeast(0L)))
        }

    suspend fun inspectProperties(node: FileNode, rootEnabled: Boolean): Result<FilePropertiesInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (node.isDirectory) {
                    var count = 0
                    var fCount = 0
                    var dCount = 0
                    var totalSize = 0L
                    var largestName: String? = null
                    var largestBytes = 0L
                    val breakdown = HashMap<FileCategory, Pair<Int, Long>>()

                    fun addFileStat(name: String, ext: String, size: Long) {
                        fCount++
                        count++
                        totalSize += size
                        if (size >= largestBytes) {
                            largestBytes = size
                            largestName = name
                        }
                        val cat = FileClassifier.classifyExtension(ext)
                        val cur = breakdown[cat] ?: (0 to 0L)
                        breakdown[cat] = (cur.first + 1) to (cur.second + size)
                    }

                    when {
                        node.isVirtualArchiveEntry -> {
                            val containerPath = node.archiveContainerPath
                            val subPrefix = node.archiveEntryPath?.trim('/').orEmpty()
                            if (containerPath != null) {
                                val details = ArchiveEngine.inspect(File(containerPath))
                                for (e in details.entries) {
                                    val clean = e.name.replace('\\', '/').trim('/')
                                    if (clean.isEmpty() || clean == subPrefix) continue
                                    if (subPrefix.isNotEmpty() && !clean.startsWith("$subPrefix/")) continue
                                    if (e.isDirectory) {
                                        dCount++
                                        count++
                                    } else {
                                        val nm = clean.substringAfterLast('/')
                                        addFileStat(nm, nm.substringAfterLast('.', ""), e.sizeBytes)
                                    }
                                }
                            }
                        }
                        node.backend == BackendType.SAF && node.uri != null -> {
                            DocumentFile.fromTreeUri(context, node.uri)?.let { rootDoc ->
                                val stack = ArrayDeque<DocumentFile>()
                                stack.push(rootDoc)
                                while (stack.isNotEmpty()) {
                                    val dir = stack.pop()
                                    for (child in dir.listFiles()) {
                                        if (child.isDirectory) {
                                            dCount++
                                            count++
                                            stack.push(child)
                                        } else {
                                            val nm = child.name ?: "item"
                                            addFileStat(nm, nm.substringAfterLast('.', ""), child.length().coerceAtLeast(0L))
                                        }
                                    }
                                }
                            }
                        }
                        node.backend == BackendType.LOCAL -> {
                            File(node.path).walkTopDown().maxDepth(8).forEach {
                                if (it.absolutePath != node.path) {
                                    if (it.isDirectory) {
                                        dCount++
                                        count++
                                    } else {
                                        addFileStat(it.name, it.extension, it.length().coerceAtLeast(0L))
                                    }
                                }
                            }
                        }
                    }

                    val posixMeta = if (!node.isVirtualArchiveEntry && node.backend != BackendType.SAF) {
                        LinuxPosixMetadataEngine.inspect(node.path, rootShell, rootEnabled)
                    } else null
                    val enrichedNode = if (posixMeta != null) {
                        node.copy(
                            permissions = posixMeta.symbolicMode.ifBlank { node.permissions },
                            posixOctal = posixMeta.octalMode.ifBlank { node.posixOctal },
                            owner = posixMeta.ownerLabel.ifBlank { node.owner },
                            isSymlink = posixMeta.isSymlink,
                            symlinkTarget = posixMeta.symlinkTarget
                        )
                    } else node

                    return@runCatching FilePropertiesInfo(
                        node = enrichedNode,
                        md5 = "— (Directory)",
                        sha256 = "— (Directory)",
                        hexPreview = "Directory container • $fCount files across $dCount subfolders",
                        itemCount = count,
                        totalDirSize = totalSize,
                        sha1 = "— (Directory)",
                        crc32 = "—",
                        magicDescription = if (node.isVirtualArchiveEntry) "Virtual Archive Directory" else "Filesystem Directory",
                        folderCount = dCount,
                        fileCount = fCount,
                        largestItemName = largestName,
                        largestItemBytes = largestBytes.takeIf { fCount > 0 },
                        categoryBreakdown = breakdown,
                        posixMetadata = posixMeta,
                        symlinkTarget = posixMeta?.symlinkTarget.orEmpty(),
                        isBrokenSymlink = posixMeta?.isBrokenSymlink == true
                    )
                }

                val posixMeta = if (!node.isVirtualArchiveEntry && node.backend != BackendType.SAF) {
                    LinuxPosixMetadataEngine.inspect(node.path, rootShell, rootEnabled)
                } else null
                val enrichedNode = if (posixMeta != null) {
                    node.copy(
                        permissions = posixMeta.symbolicMode.ifBlank { node.permissions },
                        posixOctal = posixMeta.octalMode.ifBlank { node.posixOctal },
                        owner = posixMeta.ownerLabel.ifBlank { node.owner },
                        isSymlink = posixMeta.isSymlink,
                        symlinkTarget = posixMeta.symlinkTarget
                    )
                } else node

                if (posixMeta?.isBrokenSymlink == true) {
                    return@runCatching FilePropertiesInfo(
                        node = enrichedNode,
                        md5 = "— (Broken Symlink)",
                        sha256 = "— (Broken Symlink)",
                        hexPreview = "Symbolic link points to missing target: ${posixMeta.symlinkTarget}",
                        sha1 = "—",
                        crc32 = "—",
                        magicDescription = "Broken Symbolic Link -> ${posixMeta.symlinkTarget}",
                        posixMetadata = posixMeta,
                        symlinkTarget = posixMeta.symlinkTarget,
                        isBrokenSymlink = true
                    )
                }

                val localForRead = if (node.isVirtualArchiveEntry || (node.backend == BackendType.ROOT && rootEnabled)) {
                    materializeLocalCacheFile(node, rootEnabled).getOrThrow()
                } else null

                val stream: InputStream = if (localForRead != null) FileInputStream(localForRead) else openInputStream(node)
                val (digestResult, hexLen, hexSample) = computeStreamDigestsWithSample(
                    input = stream,
                    sampleLimit = 128,
                    onTick = {}
                )

                FilePropertiesInfo(
                    node = enrichedNode,
                    md5 = digestResult.md5Hex,
                    sha256 = digestResult.sha256Hex,
                    hexPreview = buildHexDump(hexSample, hexLen),
                    sha1 = digestResult.sha1Hex,
                    crc32 = digestResult.crc32Hex,
                    magicDescription = WorkspaceToolsEngine.detectMagicDescription(hexSample, hexLen, node.extension),
                    posixMetadata = posixMeta,
                    symlinkTarget = posixMeta?.symlinkTarget.orEmpty(),
                    isBrokenSymlink = posixMeta?.isBrokenSymlink == true
                )
            }
        }

    private fun buildHexDump(bytes: ByteArray, length: Int): String {
        if (length == 0) return "(empty file)"
        val sb = StringBuilder()
        var offset = 0
        while (offset < length) {
            sb.append(String.format(Locale.US, "%04X  ", offset))
            val lineEnd = (offset + 8).coerceAtMost(length)
            for (i in offset until lineEnd) {
                sb.append(String.format(Locale.US, "%02X ", bytes[i]))
            }
            for (i in lineEnd until offset + 8) sb.append("   ")
            sb.append(" ")
            for (i in offset until lineEnd) {
                val c = bytes[i].toInt() and 0xFF
                sb.append(if (c in 32..126) c.toChar() else '.')
            }
            sb.append('\n')
            offset += 8
        }
        return sb.toString().trimEnd()
    }

    fun buildShareIntent(node: FileNode): Intent? {
        return runCatching {
            val uri = resolveExternalShareUri(node, stagingPrefix = "share")
            Intent(Intent.ACTION_SEND).apply {
                type = node.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.getOrNull()
    }

    fun buildOpenWithIntent(node: FileNode): Intent? {
        return runCatching {
            val uri = resolveExternalShareUri(node, stagingPrefix = "open")
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, node.mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.getOrNull()
    }

    private fun resolveExternalShareUri(node: FileNode, stagingPrefix: String): Uri {
        val authority = "${context.packageName}.fileprovider"
        if (node.isVirtualArchiveEntry) {
            val container = node.archiveContainerPath ?: error("Missing archive")
            val entryRel = node.archiveEntryPath ?: error("Missing entry")
            val outDir = File(context.cacheDir, "${stagingPrefix}_arch_${System.currentTimeMillis()}").apply { mkdirs() }
            ArchiveEngine.extract(File(container), outDir, setOf(entryRel))
            val staged = ArchiveEngine.resolveSafeChild(outDir, entryRel)
            return FileProvider.getUriForFile(context, authority, staged)
        }
        if (node.backend == BackendType.SAF && node.uri != null) {
            return node.uri
        }
        val candidate = File(node.path)
        assertNotPrivateInternalStore(candidate)
        if (node.backend == BackendType.ROOT) {
            val staged = stageRootFileIntoCache(candidate, stagingPrefix)
            return FileProvider.getUriForFile(context, authority, staged)
        }
        return runCatching {
            FileProvider.getUriForFile(context, authority, candidate)
        }.getOrElse {
            // If file sits in an external/custom mount not covered by narrow FileProvider roots,
            // stage safely into cacheDir rather than exposing broad root-path access.
            val stagedDir = File(context.cacheDir, "${stagingPrefix}_staged").apply { mkdirs() }
            val safeName = candidate.name.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "shared_file" }
            val stagedFile = File(stagedDir, "${System.currentTimeMillis()}_$safeName")
            candidate.inputStream().use { inp ->
                FileOutputStream(stagedFile).use { out -> inp.copyTo(out) }
            }
            FileProvider.getUriForFile(context, authority, stagedFile)
        }
    }

    private fun assertNotPrivateInternalStore(candidate: File) {
        val filesRoot = context.filesDir.canonicalFile
        val canonical = candidate.canonicalFile
        val insidePrivateFiles = canonical.path == filesRoot.path ||
            canonical.path.startsWith(filesRoot.path + File.separator)
        if (insidePrivateFiles) {
            val dpfDir = File(filesRoot, "DPF").canonicalPath
            val addonsDir = File(filesRoot, "Addons").canonicalPath
            val allowedPublicAppSubdir =
                canonical.path == dpfDir || canonical.path.startsWith(dpfDir + File.separator) ||
                    canonical.path == addonsDir || canonical.path.startsWith(addonsDir + File.separator)
            if (!allowedPublicAppSubdir) {
                throw SecurityException("Blocked external sharing of private app configuration or credential store")
            }
        }
    }

    private fun stageRootFileIntoCache(candidate: File, stagingPrefix: String): File {
        val outDir = File(context.cacheDir, "${stagingPrefix}_root").apply { mkdirs() }
        val safeName = candidate.name.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "root_file" }
        val outFile = File(outDir, "${System.currentTimeMillis()}_$safeName")
        val res = kotlinx.coroutines.runBlocking {
            rootShell.execRoot(
                "cp -f ${rootShell.escapeArg(candidate.absolutePath)} ${rootShell.escapeArg(outFile.absolutePath)} && chmod 644 ${rootShell.escapeArg(outFile.absolutePath)}"
            )
        }
        if (!res.isSuccess || !outFile.exists()) {
            if (candidate.exists() && candidate.canRead()) {
                candidate.inputStream().use { inp ->
                    FileOutputStream(outFile).use { out -> inp.copyTo(out) }
                }
            } else {
                error(res.stderr.ifBlank { "Unable to stage root file for sharing" })
            }
        }
        return outFile
    }
}
