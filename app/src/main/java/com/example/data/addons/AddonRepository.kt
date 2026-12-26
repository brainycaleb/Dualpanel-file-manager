package com.example.data.addons

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Loads, validates, installs, enables/disables, and exports declarative `.pvaddon` packages.
 *
 * Security model:
 * - Zero dynamic code loading (no DEX/JAR/SO/APK execution).
 * - Rejects archives containing executable or native binary files.
 * - Enforces Zip-Slip canonical path boundary checks, entry limits, and uncompressed byte caps.
 */
class AddonRepository(private val context: Context) {

    companion object {
        const val CURRENT_API_VERSION = 1
        private const val MAX_ARCHIVE_ENTRIES = 64
        private const val MAX_SINGLE_FILE_BYTES = 2L * 1024L * 1024L // 2 MB
        private const val MAX_TOTAL_BYTES = 8L * 1024L * 1024L // 8 MB
        private val ID_REGEX = Regex("^[a-zA-Z0-9][a-zA-Z0-9._-]{2,80}$")
        private val BLOCKED_EXTENSIONS = setOf(
            "dex", "jar", "so", "apk", "aab", "class", "exe", "dll", "dylib", "elf", "bat", "cmd", "ps1", "sh"
        )
        private const val SEED_MARKER = ".panevault_addons_seeded_v1"

        fun isAddonFileName(name: String): Boolean {
            val lower = name.lowercase(Locale.ROOT)
            return lower.endsWith(".pvaddon") ||
                lower.endsWith(".pvaddon.zip") ||
                lower.endsWith(".pvaddon.json")
        }
    }

    /** Public workspace directory where users can drop `.pvaddon` packages and inspect ADDONS_README.md */
    val workspaceAddonsDir: File
        get() = File(context.filesDir, "DPF/Add-ons").apply { mkdirs() }

    /** Internal installed registry directory */
    private val installedRootDir: File
        get() = File(context.filesDir, ".installed_addons").apply { mkdirs() }

    private val stateFile: File
        get() = File(installedRootDir, "registry_state.json")

    suspend fun ensureStarterAddonsAndReadme() = withContext(Dispatchers.IO) {
        val readmeText = buildAddonsReadme()
        val readmeInAddons = File(workspaceAddonsDir, "ADDONS_README.md")
        if (!readmeInAddons.exists()) readmeInAddons.writeText(readmeText, Charsets.UTF_8)

        val marker = File(installedRootDir, SEED_MARKER)
        if (marker.exists()) return@withContext

        val starters = buildStarterPackages()
        for (starter in starters) {
            val pkgFile = File(workspaceAddonsDir, starter.fileName)
            if (!pkgFile.exists()) {
                writeZipPackage(pkgFile, starter.files)
            }
            runCatching {
                installFromLocalFile(pkgFile, isBuiltInStarter = true)
            }
        }
        marker.writeText("ok")
    }

    suspend fun loadInstalledAddons(): List<AddonPackage> = withContext(Dispatchers.IO) {
        val state = readRegistryState()
        val dirs = installedRootDir.listFiles()?.filter { it.isDirectory } ?: return@withContext emptyList()
        dirs.mapNotNull { dir ->
            val manifestFile = File(dir, "manifest.json")
            if (!manifestFile.exists()) return@mapNotNull null
            runCatching {
                val meta = state.optJSONObject(dir.name)
                val readmeFile = File(dir, "README.md")
                parseManifest(
                    jsonText = manifestFile.readText(Charsets.UTF_8),
                    installDir = dir,
                    sourceFileName = meta?.optString("sourceFileName").orEmpty(),
                    isEnabled = meta?.optBoolean("enabled", true) ?: true,
                    isBuiltIn = meta?.optBoolean("builtIn", false) ?: false,
                    installedAt = meta?.optLong("installedAt", manifestFile.lastModified()) ?: manifestFile.lastModified(),
                    readmeText = if (readmeFile.exists()) readmeFile.readText(Charsets.UTF_8) else ""
                )
            }.getOrNull()
        }.sortedWith(compareByDescending<AddonPackage> { it.isEnabled }.thenBy { it.name.lowercase(Locale.ROOT) })
    }

    suspend fun installFromLocalFile(file: File, isBuiltInStarter: Boolean = false): Result<AddonPackage> =
        withContext(Dispatchers.IO) {
            if (!file.exists() || !file.canRead()) {
                return@withContext Result.failure(IllegalArgumentException("Cannot read package file"))
            }
            FileInputStream(file).use { stream ->
                installFromStream(
                    stream = stream,
                    fileName = file.name,
                    isBuiltInStarter = isBuiltInStarter
                )
            }
        }

    suspend fun installFromUri(uri: Uri, displayName: String): Result<AddonPackage> =
        withContext(Dispatchers.IO) {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(IllegalStateException("Unable to open selected package"))
            stream.use { input ->
                installFromStream(input, displayName.ifBlank { "addon.pvaddon" }, isBuiltInStarter = false)
            }
        }

    private fun installFromStream(
        stream: InputStream,
        fileName: String,
        isBuiltInStarter: Boolean
    ): Result<AddonPackage> = runCatching {
        val lower = fileName.lowercase(Locale.ROOT)
        val stageDir = File(context.cacheDir, "addon_stage_${System.nanoTime()}").apply { mkdirs() }
        try {
            if (lower.endsWith(".json")) {
                val content = readBoundedBytes(stream, MAX_SINGLE_FILE_BYTES).toString(Charsets.UTF_8)
                File(stageDir, "manifest.json").writeText(content, Charsets.UTF_8)
            } else {
                extractSafely(stream, stageDir)
            }

            // Support packages that wrap files inside a single top-level folder
            val manifestDir = findManifestDirectory(stageDir)
                ?: throw IllegalArgumentException("Package is missing manifest.json")
            val manifestJson = File(manifestDir, "manifest.json").readText(Charsets.UTF_8)
            val parsed = parseManifest(
                jsonText = manifestJson,
                installDir = manifestDir,
                sourceFileName = fileName,
                isEnabled = true,
                isBuiltIn = isBuiltInStarter,
                installedAt = System.currentTimeMillis(),
                readmeText = File(manifestDir, "README.md").takeIf { it.exists() }?.readText(Charsets.UTF_8).orEmpty()
            )

            // Final installation directory named strictly by sanitized add-on ID
            val targetDir = File(installedRootDir, parsed.id)
            if (targetDir.exists()) targetDir.deleteRecursively()
            manifestDir.copyRecursively(targetDir, overwrite = true)

            val state = readRegistryState()
            state.put(
                parsed.id,
                JSONObject().apply {
                    put("enabled", true)
                    put("builtIn", isBuiltInStarter)
                    put("sourceFileName", fileName)
                    put("installedAt", parsed.installedAtMillis)
                }
            )
            saveRegistryState(state)

            parsed.copy(installDirPath = targetDir.absolutePath)
        } finally {
            stageDir.deleteRecursively()
        }
    }

    suspend fun setAddonEnabled(addonId: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        val state = readRegistryState()
        val entry = state.optJSONObject(addonId) ?: JSONObject()
        entry.put("enabled", enabled)
        state.put(addonId, entry)
        saveRegistryState(state)
    }

    suspend fun uninstallAddon(addonId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(ID_REGEX.matches(addonId)) { "Invalid add-on identifier" }
            val dir = File(installedRootDir, addonId)
            val canonicalRoot = installedRootDir.canonicalPath
            if (!dir.canonicalPath.startsWith(canonicalRoot + File.separator)) {
                throw SecurityException("Blocked invalid uninstall path")
            }
            if (dir.exists()) dir.deleteRecursively()
            val state = readRegistryState()
            state.remove(addonId)
            saveRegistryState(state)
        }
    }

    suspend fun readAssetText(addon: AddonPackage, assetPath: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val baseDir = File(addon.installDirPath)
                val target = File(baseDir, assetPath)
                val canonicalBase = baseDir.canonicalPath
                if (!target.canonicalPath.startsWith(canonicalBase + File.separator)) {
                    throw SecurityException("Blocked asset path outside add-on sandbox")
                }
                if (!target.exists() || !target.isFile) {
                    throw IllegalArgumentException("Bundled asset not found: $assetPath")
                }
                if (target.length() > MAX_SINGLE_FILE_BYTES) {
                    throw IllegalArgumentException("Asset exceeds maximum allowed size")
                }
                target.readText(Charsets.UTF_8)
            }
        }

    suspend fun createStarterTemplateInWorkspace(): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val outFile = File(workspaceAddonsDir, "my_custom_addon_template.pvaddon")
            val manifest = """
                {
                  "id": "com.example.my_custom_addon",
                  "name": "My Custom Add-on",
                  "version": "1.0.0",
                  "author": "Your Name",
                  "apiVersion": 1,
                  "category": "Utility",
                  "icon": "auto_fix",
                  "accentColor": "#2BB673",
                  "description": "Starter template demonstrating text transforms, templates, and reports.",
                  "permissions": ["read_selected", "create_files"],
                  "actions": [
                    {
                      "id": "create_brief",
                      "name": "New Project Brief",
                      "description": "Generates a Markdown brief from the bundled template.",
                      "type": "generate_file",
                      "targets": ["none", "directory"],
                      "outputMode": "save_as_new",
                      "outputFileName": "brief_{{slug}}.md",
                      "templateAsset": "assets/brief_template.md",
                      "inputs": [
                        { "key": "title", "label": "Project Title", "defaultValue": "Launch Plan" },
                        { "key": "slug", "label": "File Slug", "defaultValue": "launch_plan" },
                        { "key": "owner", "label": "Owner", "defaultValue": "Alex" },
                        { "key": "status", "label": "Status", "defaultValue": "Draft", "options": ["Draft", "In Review", "Approved"] }
                      ]
                    },
                    {
                      "id": "clean_notes",
                      "name": "Clean & Sort Lines",
                      "description": "Trims whitespace, removes blank and duplicate lines, then sorts A→Z.",
                      "type": "text_transform",
                      "targets": ["text"],
                      "outputMode": "preview",
                      "outputSuffix": "_cleaned",
                      "steps": [
                        { "op": "trim_lines" },
                        { "op": "strip_blank_lines" },
                        { "op": "unique_lines" },
                        { "op": "sort_lines" }
                      ]
                    }
                  ]
                }
            """.trimIndent()
            val template = """
                # {{title}}

                - **Owner**: {{owner}}
                - **Status**: {{status}}
                - **Generated**: {{date}}

                ## Summary
                Describe the goals and deliverables for {{title}} here.

                ## Checklist
                - [ ] Scope confirmed
                - [ ] Implementation complete
                - [ ] Review signed off
            """.trimIndent()
            val readme = "# My Custom Add-on\n\nEdit `manifest.json` and `assets/brief_template.md`, re-zip as `.pvaddon`, and tap it inside PaneVault to install."
            writeZipPackage(
                outFile,
                mapOf(
                    "manifest.json" to manifest,
                    "README.md" to readme,
                    "assets/brief_template.md" to template
                )
            )
            outFile
        }
    }

    private fun extractSafely(stream: InputStream, stageDir: File) {
        val canonicalStage = stageDir.canonicalPath
        var entryCount = 0
        var totalBytes = 0L

        ZipInputStream(stream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entryCount++
                if (entryCount > MAX_ARCHIVE_ENTRIES) {
                    throw SecurityException("Add-on package exceeds maximum of $MAX_ARCHIVE_ENTRIES files")
                }
                val name = entry.name
                val outFile = File(stageDir, name)
                val canonicalOut = outFile.canonicalPath
                if (!canonicalOut.startsWith(canonicalStage + File.separator) && canonicalOut != canonicalStage) {
                    throw SecurityException("Blocked unsafe path in add-on archive: $name")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    if (ext in BLOCKED_EXTENSIONS) {
                        throw SecurityException(
                            "Executable file blocked (.$ext). PaneVault add-ons must be declarative data packages without native/DEX code."
                        )
                    }
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { out ->
                        val buffer = ByteArray(8192)
                        var entryBytes = 0L
                        while (true) {
                            val read = zis.read(buffer)
                            if (read <= 0) break
                            entryBytes += read
                            totalBytes += read
                            if (entryBytes > MAX_SINGLE_FILE_BYTES) {
                                throw SecurityException("File inside add-on exceeds 2 MB limit: $name")
                            }
                            if (totalBytes > MAX_TOTAL_BYTES) {
                                throw SecurityException("Add-on uncompressed size exceeds 8 MB safety limit")
                            }
                            out.write(buffer, 0, read)
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        if (entryCount == 0) {
            throw IllegalArgumentException("Add-on archive is empty or not a valid ZIP/.pvaddon file")
        }
    }

    private fun findManifestDirectory(stageDir: File): File? {
        if (File(stageDir, "manifest.json").exists()) return stageDir
        val children = stageDir.listFiles()?.filter { it.isDirectory } ?: return null
        if (children.size == 1 && File(children.first(), "manifest.json").exists()) {
            return children.first()
        }
        return null
    }

    private fun readBoundedBytes(input: InputStream, limit: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > limit) throw SecurityException("Manifest exceeds size limit")
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun parseManifest(
        jsonText: String,
        installDir: File,
        sourceFileName: String,
        isEnabled: Boolean,
        isBuiltIn: Boolean,
        installedAt: Long,
        readmeText: String
    ): AddonPackage {
        val root = JSONObject(jsonText)
        val id = root.optString("id").trim()
        require(ID_REGEX.matches(id) && !id.contains("..")) {
            "Invalid add-on \"id\". Use 3–80 letters, digits, dots, underscores, or hyphens (e.g. com.author.my_addon)."
        }
        val name = root.optString("name").trim()
        require(name.isNotEmpty()) { "Manifest is missing required field \"name\"" }
        val apiVersion = root.optInt("apiVersion", 1)
        require(apiVersion in 1..CURRENT_API_VERSION) {
            "Unsupported add-on apiVersion ($apiVersion). This app supports apiVersion $CURRENT_API_VERSION."
        }

        val actionsJson = root.optJSONArray("actions") ?: JSONArray()
        require(actionsJson.length() > 0) { "Manifest must declare at least one action in \"actions\"" }

        val actions = buildList {
            for (i in 0 until actionsJson.length().coerceAtMost(32)) {
                val obj = actionsJson.optJSONObject(i) ?: continue
                val type = AddonActionType.fromWire(obj.optString("type"))
                    ?: throw IllegalArgumentException("Unknown action type: ${obj.optString("type")}")
                val actionId = obj.optString("id").trim().ifBlank { "action_$i" }
                val actionName = obj.optString("name").trim().ifBlank { actionId }

                val targets = obj.optJSONArray("targets")?.toStringList()
                    ?.map { AddonTargetType.fromWire(it) }
                    ?.ifEmpty { listOf(AddonTargetType.ANY) }
                    ?: listOf(AddonTargetType.ANY)

                val inputs = obj.optJSONArray("inputs")?.let { arr ->
                    buildList {
                        for (j in 0 until arr.length().coerceAtMost(12)) {
                            val inObj = arr.optJSONObject(j) ?: continue
                            val key = inObj.optString("key").trim()
                            if (key.isEmpty()) continue
                            add(
                                AddonInputField(
                                    key = key,
                                    label = inObj.optString("label").ifBlank { key },
                                    defaultValue = inObj.optString("defaultValue"),
                                    placeholder = inObj.optString("placeholder"),
                                    options = inObj.optJSONArray("options")?.toStringList().orEmpty(),
                                    multiline = inObj.optBoolean("multiline", false)
                                )
                            )
                        }
                    }
                }.orEmpty()

                val steps = obj.optJSONArray("steps")?.let { arr ->
                    buildList {
                        for (j in 0 until arr.length().coerceAtMost(40)) {
                            val sObj = arr.optJSONObject(j) ?: continue
                            val op = sObj.optString("op").trim()
                            if (op.isEmpty()) continue
                            add(
                                AddonStep(
                                    op = op,
                                    arg1 = sObj.optString("arg1", sObj.optString("find", sObj.optString("pattern", sObj.optString("value")))),
                                    arg2 = sObj.optString("arg2", sObj.optString("replace", "")),
                                    ignoreCase = sObj.optBoolean("ignoreCase", false)
                                )
                            )
                        }
                    }
                }.orEmpty()

                val eqPreset = obj.optJSONObject("eqPreset")?.let { eq ->
                    val arr = eq.optJSONArray("bandsDb")
                    val bands = List(10) { idx ->
                        arr?.optDouble(idx, 0.0)?.toFloat()?.coerceIn(-12f, 12f) ?: 0f
                    }
                    AddonEqPreset(
                        presetName = eq.optString("presetName", actionName).ifBlank { actionName },
                        preampDb = eq.optDouble("preampDb", 0.0).toFloat().coerceIn(-12f, 12f),
                        bandsDb = bands,
                        crossfadeSeconds = if (eq.has("crossfadeSeconds")) {
                            eq.optInt("crossfadeSeconds", 5).coerceIn(0, 30)
                        } else null
                    )
                }

                val metaPreset = obj.optJSONObject("metadataPreset")?.let { mp ->
                    AddonMetadataPreset(
                        artist = mp.optStringOrNull("artist"),
                        album = mp.optStringOrNull("album"),
                        genre = mp.optStringOrNull("genre"),
                        mood = mp.optStringOrNull("mood"),
                        bpm = if (mp.has("bpm")) mp.optInt("bpm", 0).takeIf { it > 0 } else null,
                        year = mp.optStringOrNull("year"),
                        comment = mp.optStringOrNull("comment"),
                        copyright = mp.optStringOrNull("copyright")
                    )
                }

                val renameObj = obj.optJSONObject("renameRule")
                add(
                    AddonAction(
                        id = actionId,
                        name = actionName,
                        description = obj.optString("description"),
                        type = type,
                        targets = targets,
                        extensions = obj.optJSONArray("extensions")?.toStringList()
                            ?.map { it.lowercase(Locale.ROOT).trimStart('.') }.orEmpty(),
                        outputMode = AddonOutputMode.fromWire(obj.optString("outputMode")),
                        outputFileName = obj.optString("outputFileName"),
                        outputSuffix = obj.optString("outputSuffix", "_addon"),
                        outputExtension = obj.optString("outputExtension").trimStart('.'),
                        inputs = inputs,
                        steps = steps,
                        template = obj.optString("template"),
                        templateAsset = obj.optString("templateAsset"),
                        reportFormat = obj.optString("reportFormat", "markdown"),
                        includeHashes = obj.optBoolean("includeHashes", false),
                        includeDuplicates = obj.optBoolean("includeDuplicates", false),
                        includeTextStats = obj.optBoolean("includeTextStats", true),
                        renamePattern = renameObj?.optString("pattern", obj.optString("renamePattern", "{name}.{ext}"))
                            ?: obj.optString("renamePattern", "{name}.{ext}"),
                        renameFind = renameObj?.optString("find", obj.optString("renameFind", "")) ?: "",
                        renameReplace = renameObj?.optString("replace", obj.optString("renameReplace", "")) ?: "",
                        renameCase = renameObj?.optString("case", obj.optString("renameCase", "keep")) ?: "keep",
                        eqPreset = eqPreset,
                        metadataPreset = metaPreset
                    )
                )
            }
        }

        return AddonPackage(
            id = id,
            name = name,
            version = root.optString("version", "1.0.0"),
            author = root.optString("author", "Community"),
            description = root.optString("description"),
            apiVersion = apiVersion,
            category = root.optString("category", "Utility"),
            icon = root.optString("icon", "extension"),
            accentHex = root.optString("accentColor", "#4F7CFF"),
            permissions = root.optJSONArray("permissions")?.toStringList().orEmpty(),
            actions = actions,
            readmeContent = readmeText,
            installDirPath = installDir.absolutePath,
            sourceFileName = sourceFileName,
            isEnabled = isEnabled,
            isBuiltInStarter = isBuiltIn,
            installedAtMillis = installedAt
        )
    }

    private fun readRegistryState(): JSONObject {
        if (!stateFile.exists()) return JSONObject()
        return runCatching { JSONObject(stateFile.readText(Charsets.UTF_8)) }.getOrDefault(JSONObject())
    }

    private fun saveRegistryState(obj: JSONObject) {
        runCatching { stateFile.writeText(obj.toString(2), Charsets.UTF_8) }
    }

    private fun JSONArray.toStringList(): List<String> = buildList {
        for (i in 0 until length()) {
            val s = optString(i)
            if (s.isNotBlank()) add(s)
        }
    }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotBlank() } else null

    private fun writeZipPackage(target: File, files: Map<String, String>) {
        ZipOutputStream(FileOutputStream(target)).use { zos ->
            files.forEach { (entryPath, content) ->
                zos.putNextEntry(ZipEntry(entryPath))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
    }

    private data class StarterPkg(val fileName: String, val files: Map<String, String>)

    private fun buildStarterPackages(): List<StarterPkg> = listOf(
        StarterPkg(
            fileName = "text_toolkit.pvaddon",
            files = mapOf(
                "manifest.json" to """
                    {
                      "id": "com.panevault.addon.text_toolkit",
                      "name": "Text Toolkit Pro",
                      "version": "1.1.0",
                      "author": "PaneVault",
                      "apiVersion": 1,
                      "category": "Text & Code",
                      "icon": "code",
                      "accentColor": "#4F7CFF",
                      "description": "Format JSON, sort and deduplicate lines, Base64 encode/decode, and generate clean Markdown checklists.",
                      "permissions": ["read_selected", "create_files"],
                      "actions": [
                        {
                          "id": "prettify_json",
                          "name": "Prettify JSON",
                          "description": "Formats selected JSON file with 2-space indentation.",
                          "type": "text_transform",
                          "targets": ["text"],
                          "extensions": ["json"],
                          "outputMode": "preview",
                          "outputSuffix": "_pretty",
                          "outputExtension": "json",
                          "steps": [{ "op": "prettify_json" }]
                        },
                        {
                          "id": "dedupe_sort",
                          "name": "Trim, Dedupe & Sort",
                          "description": "Cleans whitespace, removes blanks and duplicate lines, and sorts alphabetically.",
                          "type": "text_transform",
                          "targets": ["text"],
                          "outputMode": "preview",
                          "outputSuffix": "_sorted",
                          "steps": [
                            { "op": "trim_lines" },
                            { "op": "strip_blank_lines" },
                            { "op": "unique_lines" },
                            { "op": "sort_lines" }
                          ]
                        },
                        {
                          "id": "base64_encode",
                          "name": "Base64 Encode",
                          "description": "Encodes the selected text file into Base64.",
                          "type": "text_transform",
                          "targets": ["text"],
                          "outputMode": "preview",
                          "outputSuffix": "_b64",
                          "outputExtension": "txt",
                          "steps": [{ "op": "base64_encode" }]
                        },
                        {
                          "id": "find_replace",
                          "name": "Find & Replace",
                          "description": "Runs a custom literal or regex replacement across the selected text file.",
                          "type": "text_transform",
                          "targets": ["text"],
                          "outputMode": "preview",
                          "outputSuffix": "_replaced",
                          "inputs": [
                            { "key": "find", "label": "Find text", "placeholder": "old_value" },
                            { "key": "replace", "label": "Replace with", "placeholder": "new_value" }
                          ],
                          "steps": [{ "op": "find_replace", "arg1": "{{find}}", "arg2": "{{replace}}" }]
                        },
                        {
                          "id": "create_checklist",
                          "name": "New Release Checklist",
                          "description": "Generates a Markdown checklist from a bundled asset template.",
                          "type": "generate_file",
                          "targets": ["none", "directory"],
                          "outputMode": "save_as_new",
                          "outputFileName": "checklist_{{project}}.md",
                          "templateAsset": "assets/release_checklist.md",
                          "inputs": [
                            { "key": "project", "label": "Project Name", "defaultValue": "my_release" },
                            { "key": "version", "label": "Version", "defaultValue": "1.0.0" }
                          ]
                        }
                      ]
                    }
                """.trimIndent(),
                "README.md" to "# Text Toolkit Pro\n\nAdds JSON formatting, line cleanup/dedupe/sorting, Base64 encoding, interactive Find & Replace, and a Markdown release checklist generator.",
                "assets/release_checklist.md" to "# {{project}} v{{version}} — Release Checklist\n\n_Created {{date}}_\n\n- [ ] Verify core features\n- [ ] Check media & metadata\n- [ ] Backup configuration\n- [ ] Tag & publish build\n"
            )
        ),
        StarterPkg(
            fileName = "audio_mastering.pvaddon",
            files = mapOf(
                "manifest.json" to """
                    {
                      "id": "com.panevault.addon.audio_mastering",
                      "name": "Audio Mastering Pack",
                      "version": "1.0.0",
                      "author": "PaneVault",
                      "apiVersion": 1,
                      "category": "Audio & DSP",
                      "icon": "equalizer",
                      "accentColor": "#2BB673",
                      "description": "Adds custom 10-band equalizer + crossfade presets directly into the audio engine plus batch mood/genre metadata tagging.",
                      "permissions": ["audio_eq", "write_metadata"],
                      "actions": [
                        {
                          "id": "eq_club_punch",
                          "name": "EQ: Club Punch (10s fade)",
                          "description": "Deep sub-bass lift, crisp air, and smooth 10-second crossfade.",
                          "type": "audio_eq_preset",
                          "targets": ["none", "audio"],
                          "eqPreset": {
                            "presetName": "Club Punch",
                            "preampDb": -1.5,
                            "bandsDb": [6.5, 5.5, 3.0, 0.5, -1.5, -1.0, 1.5, 3.5, 5.0, 5.5],
                            "crossfadeSeconds": 10
                          }
                        },
                        {
                          "id": "eq_podcast_warmth",
                          "name": "EQ: Podcast Warmth",
                          "description": "Clear vocal presence with low-end rumble cut and zero crossfade.",
                          "type": "audio_eq_preset",
                          "targets": ["none", "audio"],
                          "eqPreset": {
                            "presetName": "Podcast Warmth",
                            "preampDb": 0.5,
                            "bandsDb": [-5.0, -3.0, -0.5, 1.5, 3.5, 4.0, 3.0, 1.5, 0.0, -1.5],
                            "crossfadeSeconds": 0
                          }
                        },
                        {
                          "id": "eq_late_night_vinyl",
                          "name": "EQ: Late Night Vinyl (15s fade)",
                          "description": "Warm relaxed roll-off with lush 15-second transitions.",
                          "type": "audio_eq_preset",
                          "targets": ["none", "audio"],
                          "eqPreset": {
                            "presetName": "Late Night Vinyl",
                            "preampDb": -0.5,
                            "bandsDb": [3.0, 2.5, 1.5, 0.5, 0.0, -0.5, -1.5, -2.5, -3.5, -4.5],
                            "crossfadeSeconds": 15
                          }
                        },
                        {
                          "id": "dsp_tube_warmth",
                          "name": "DSP: Tube Amp Warmth",
                          "description": "Simulates vintage vacuum tube harmonics, warmth, and analog saturation.",
                          "type": "audio_eq_preset",
                          "targets": ["none", "audio"],
                          "eqPreset": {
                            "presetName": "Tube Amp Warmth",
                            "preampDb": -1.0,
                            "bandsDb": [3.5, 3.0, 2.0, 1.0, 0.0, -0.5, -1.0, -1.5, -2.5, -3.5],
                            "crossfadeSeconds": 5
                          }
                        },
                        {
                          "id": "dsp_spatial_3d",
                          "name": "DSP: 3D Spatial Concert Hall",
                          "description": "Binaural 3D stereo expansion with expansive psychoacoustic soundstage.",
                          "type": "audio_eq_preset",
                          "targets": ["none", "audio"],
                          "eqPreset": {
                            "presetName": "3D Spatial Concert Hall",
                            "preampDb": -0.5,
                            "bandsDb": [1.5, 1.0, 0.0, -1.0, 1.5, 2.0, 2.5, 4.0, 5.0, 5.5],
                            "crossfadeSeconds": 8
                          }
                        },
                        {
                          "id": "dsp_bass_impact",
                          "name": "DSP: BASS+ Sub-Woofer Impact",
                          "description": "Deep sub-bass punch and low-end resonance for dynamic club energy.",
                          "type": "audio_eq_preset",
                          "targets": ["none", "audio"],
                          "eqPreset": {
                            "presetName": "BASS+ Sub-Woofer Impact",
                            "preampDb": -2.0,
                            "bandsDb": [8.0, 7.0, 5.5, 3.0, 1.0, -0.5, -1.0, 0.5, 2.0, 2.5],
                            "crossfadeSeconds": 5
                          }
                        },
                        {
                          "id": "dsp_cinema_surround",
                          "name": "DSP: Cinema Surround Immersion",
                          "description": "Explosive cinematic sub-bass with enhanced dialogue intelligibility.",
                          "type": "audio_eq_preset",
                          "targets": ["none", "audio"],
                          "eqPreset": {
                            "presetName": "Cinema Surround Immersion",
                            "preampDb": -1.5,
                            "bandsDb": [6.0, 5.0, 2.5, 0.0, 2.5, 3.5, 2.0, 3.0, 4.5, 5.0],
                            "crossfadeSeconds": 0
                          }
                        },
                        {
                          "id": "tag_lofi_chill",
                          "name": "Tag as Chill Lo-Fi (85 BPM)",
                          "description": "Applies Genre, Mood, and BPM tags to selected audio files for Music Library sorting.",
                          "type": "metadata_preset",
                          "targets": ["audio"],
                          "metadataPreset": {
                            "genre": "Lo-Fi",
                            "mood": "Chill",
                            "bpm": 85,
                            "comment": "Tagged via Audio Mastering Pack"
                          }
                        }
                      ]
                    }
                """.trimIndent(),
                "README.md" to "# Audio Mastering Pack\n\nDemonstrates `audio_eq_preset` (pushing 10-band biquad EQ curves + crossfade directly to PaneVault's real-time DSP engine) and `metadata_preset` (batch tagging audio tracks for BPM/Mood/Genre sorting)."
            )
        ),
        StarterPkg(
            fileName = "vault_auditor.pvaddon",
            files = mapOf(
                "manifest.json" to """
                    {
                      "id": "com.panevault.addon.vault_auditor",
                      "name": "Vault Auditor",
                      "version": "1.0.0",
                      "author": "PaneVault",
                      "apiVersion": 1,
                      "category": "Files & Integrity",
                      "icon": "verified",
                      "accentColor": "#F59E0B",
                      "description": "Audits folders/files with SHA-256 checksums, duplicate detection, and rule-based batch renaming with live preview.",
                      "permissions": ["read_selected", "rename_files", "create_files"],
                      "actions": [
                        {
                          "id": "integrity_report",
                          "name": "SHA-256 & Duplicate Report",
                          "description": "Generates a Markdown audit table with sizes, hashes, and duplicate groups.",
                          "type": "file_report",
                          "targets": ["any", "multi_file", "directory"],
                          "reportFormat": "markdown",
                          "includeHashes": true,
                          "includeDuplicates": true,
                          "includeTextStats": true,
                          "outputMode": "preview",
                          "outputFileName": "audit_report.md"
                        },
                        {
                          "id": "smart_batch_rename",
                          "name": "Smart Batch Rename",
                          "description": "Renames selected files with date stamp, sequence numbers, and custom prefix.",
                          "type": "batch_rename",
                          "targets": ["any", "multi_file"],
                          "inputs": [
                            { "key": "prefix", "label": "Prefix", "defaultValue": "PV_" },
                            { "key": "pattern", "label": "Pattern", "defaultValue": "{prefix}{index:03d}_{name}.{ext}" },
                            { "key": "case", "label": "Case", "defaultValue": "keep", "options": ["keep", "lower", "upper"] }
                          ],
                          "renameRule": {
                            "pattern": "{{pattern}}",
                            "case": "{{case}}"
                          }
                        }
                      ]
                    }
                """.trimIndent(),
                "README.md" to "# Vault Auditor\n\nIncludes SHA-256 integrity auditing with duplicate hash detection and sequential batch renaming (`{prefix}`, `{index:03d}`, `{name}`, `{ext}`, `{date}`)."
            )
        )
    )

    private fun buildAddonsReadme(): String = """
        # PaneVault Add-on Package Developer Guide

        PaneVault supports loadable **`.pvaddon`** add-on packages so you can add new tools,
        batch workflows, templates, 10-band EQ presets, and metadata taggers **without
        rebuilding or rewriting the app**.

        > **Security & Policy Note**: Add-ons are **declarative, sandboxed data packages**
        > (ZIP archives containing JSON + optional text templates). Executable code files
        > (`.dex`, `.jar`, `.so`, `.apk`, `.sh`, `.exe`) are automatically rejected at install
        > time.

        ---

        ## 1. Package Structure

        Create a folder, add `manifest.json` (plus optional `README.md` and `assets/`), and
        zip its contents with the **`.pvaddon`** (or **`.pvaddon.zip`**) extension:

        ```
        my_addon/
        ├── manifest.json       # Required — metadata + action definitions
        ├── README.md           # Optional — shown in Add-on Manager
        └── assets/             # Optional — templates referenced by templateAsset
            └── template.md
        ```

        You can also load a standalone **`my_addon.pvaddon.json`** manifest directly.

        ### Packaging Command
        ```bash
        cd my_addon && zip -r ../my_addon.pvaddon manifest.json README.md assets/
        ```

        ---

        ## 2. How to Load an Add-on

        1. Copy your `.pvaddon` file into any folder visible in PaneVault (for example `Addons/`).
        2. **Either**:
           - **Tap** the `.pvaddon` file directly inside either pane to install it, **or**
           - Open **Add-ons** from the bottom toolbar (or **Settings → Add-on Packages**) and tap **Import Package**.
        3. Enable, disable, inspect actions/README, or uninstall add-ons anytime in the Add-on Manager.
        4. Run actions from **Add-ons → Run**, or select files in Pane A/B and tap **Add-on** on the action bar to show actions matching your selection.

        ---

        ## 3. `manifest.json` Reference

        ```json
        {
          "id": "com.yourname.my_addon",
          "name": "My Custom Add-on",
          "version": "1.0.0",
          "author": "Your Name",
          "apiVersion": 1,
          "category": "Utility",
          "icon": "auto_fix",
          "accentColor": "#4F7CFF",
          "description": "Short summary shown in the Add-on Manager.",
          "permissions": ["read_selected", "create_files"],
          "actions": [ ... ]
        }
        ```

        ### Top-level Fields
        - `id` *(required)*: Unique identifier (`3–80` chars: letters, digits, `.`, `_`, `-`).
        - `name` *(required)*: Human-readable title.
        - `apiVersion`: Currently `1`.
        - `icon`: `extension`, `code`, `equalizer`, `verified`, `auto_fix`, `bolt`, `description`, `palette`, `folder`.
        - `accentColor`: Hex color (e.g. `#2BB673`).
        - `permissions`: Informational labels (`read_selected`, `create_files`, `rename_files`, `write_metadata`, `audio_eq`).

        ---

        ## 4. Supported Action Types

        ### A. `text_transform`
        Runs an ordered pipeline of safe transforms on selected text/code/JSON/Markdown files.

        Supported `steps[].op` values:
        - `trim_lines`, `strip_blank_lines`, `sort_lines`, `sort_lines_desc`, `unique_lines`, `reverse_lines`, `number_lines`
        - `uppercase`, `lowercase`, `titlecase`
        - `prettify_json`, `minify_json`
        - `find_replace` (`arg1` = find, `arg2` = replace, optional `ignoreCase`)
        - `regex_replace` (`arg1` = regex, `arg2` = replacement, optional `ignoreCase`)
        - `add_prefix` (`arg1`), `add_suffix` (`arg1`), `wrap_template` (`arg1` with `{{content}}`)
        - `base64_encode`, `base64_decode`, `url_encode`, `url_decode`

        ### B. `file_report`
        Generates a **Markdown**, **JSON**, or **CSV** audit report for selected files or a folder.
        - `reportFormat`: `"markdown"`, `"json"`, or `"csv"`
        - `includeHashes`: Adds MD5 & SHA-256 checksums (files up to 25 MB)
        - `includeDuplicates`: Groups identical files by SHA-256
        - `includeTextStats`: Adds line & word counts for text files

        ### C. `batch_rename`
        Renames selected files with a **live before → after preview** before applying.
        - Tokens: `{name}`, `{ext}`, `{index}`, `{index:03d}`, `{date}`, `{parent}`, `{prefix}`
        - `renameRule.case`: `"keep"`, `"lower"`, or `"upper"`
        - Optional `renameRule.find` / `renameRule.replace`

        ### D. `generate_file`
        Creates a new file from inline `template` or bundled `templateAsset` (e.g. `"assets/note.md"`).
        Supports interactive `inputs` substituted with `{{input_key}}` plus built-in `{{date}}` and `{{timestamp}}`.

        ### E. `metadata_preset`
        Applies multimedia metadata tags (`artist`, `album`, `genre`, `mood`, `bpm`, `year`, `comment`, `copyright`) to selected audio, video, or image files via PaneVault's real EXIF/ID3v2/index repository.

        ### F. `audio_eq_preset`
        Loads a custom 10-band equalizer curve (`31 Hz .. 16 kHz`, `-12..+12 dB`), preamp gain, and optional crossfade (`0..30s`) directly into PaneVault's real-time audio DSP engine.

        ---

        ## 5. Interactive User Inputs

        Add an `"inputs"` array to any action to prompt users with a clean form before running:
        ```json
        "inputs": [
          { "key": "prefix", "label": "Prefix", "defaultValue": "DOC_" },
          { "key": "mode", "label": "Mode", "defaultValue": "Fast", "options": ["Fast", "Thorough"] }
        ]
        ```
        Reference any input value inside `steps`, `template`, `outputFileName`, or `renameRule` using `{{prefix}}` or `{{mode}}`.

        ---

        ## 6. Limits & Safety Caps
        - Max files per `.pvaddon`: **64**
        - Max single file size: **2 MB**
        - Max total uncompressed size: **8 MB**
        - Blocked executable extensions: `.dex`, `.jar`, `.so`, `.apk`, `.aab`, `.class`, `.exe`, `.dll`, `.elf`, `.bat`, `.cmd`, `.ps1`, `.sh`
        - Path traversal (`../`) and escaping symlinks are always blocked.
    """.trimIndent()
}
