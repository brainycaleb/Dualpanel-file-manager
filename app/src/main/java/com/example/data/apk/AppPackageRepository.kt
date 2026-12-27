package com.example.data.apk

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import com.example.data.FileClassifier
import com.example.data.RootShellManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

@Immutable
data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val targetSdk: Int,
    val isSystemApp: Boolean,
    val isSplitPackage: Boolean,
    val apkSizeBytes: Long,
    val sourceDir: String,
    val splitSourceDirs: List<String>,
    val permissions: List<String>,
    val certSha256: String,
    val installedTimeMillis: Long,
    val updatedTimeMillis: Long
)

@Immutable
data class SplitApkEntryInfo(
    val entryName: String,
    val sizeBytes: Long,
    val isBase: Boolean
)

@Immutable
data class ExtractedSplitBundleResult(
    val outputDir: File,
    val extractedApks: List<File>,
    val extractedObbs: List<File>
)

@Immutable
data class PackageInspectResult(
    val file: File,
    val bundleType: String, // "APK", "APKM", "XAPK", "APKS"
    val appName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val targetSdk: Int,
    val permissions: List<String>,
    val abis: List<String>,
    val certSha256: String,
    val splitApkEntries: List<String>,
    val obbEntries: List<String>,
    val totalSizeBytes: Long,
    val isInstalledOnDevice: Boolean,
    val installedVersionName: String? = null,
    val splitDetails: List<SplitApkEntryInfo> = emptyList(),
    val isAbiCompatible: Boolean = true,
    val isMinSdkCompatible: Boolean = true
)

/**
 * Play-compliant Package & App Manager repository.
 * Uses manifest <queries> for launcher apps (no QUERY_ALL_PACKAGES) and never declares
 * REQUEST_INSTALL_PACKAGES or invokes PackageInstaller directly. Supports full metadata
 * inspection, APK / APKM / XAPK extraction & split export, System App Info (Cache/Data),
 * System Uninstall, and Root pm clear when Root Mode is enabled.
 */
class AppPackageRepository(
    private val context: Context,
    private val rootShell: RootShellManager
) {
    private val pm: PackageManager = context.packageManager

    suspend fun loadLaunchableApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }
        val pkgNames = resolved.mapNotNull { it.activityInfo?.packageName }.distinct()
        pkgNames.mapNotNull { pkg -> buildInstalledAppInfo(pkg) }
            .sortedBy { it.appName.lowercase(Locale.ROOT) }
    }

    fun buildInstalledAppInfo(packageName: String): InstalledAppInfo? {
        val pkgInfo = getPackageInfoCompat(packageName, includeDetails = true) ?: return null
        val appInfo = pkgInfo.applicationInfo ?: return null
        val label = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrElse { packageName }
        val baseFile = File(appInfo.sourceDir)
        val splits = appInfo.splitSourceDirs?.toList().orEmpty().filter { File(it).exists() }
        val totalSize = (if (baseFile.exists()) baseFile.length() else 0L) +
            splits.sumOf { File(it).length() }
        val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.versionCode.toLong()
        }
        val minSdkVal = appInfo.minSdkVersion
        val perms = pkgInfo.requestedPermissions?.toList().orEmpty()
        val sha256 = extractFirstCertSha256(pkgInfo)
        return InstalledAppInfo(
            packageName = packageName,
            appName = label,
            versionName = pkgInfo.versionName ?: "—",
            versionCode = vCode,
            minSdk = minSdkVal,
            targetSdk = appInfo.targetSdkVersion,
            isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
            isSplitPackage = splits.isNotEmpty(),
            apkSizeBytes = totalSize,
            sourceDir = appInfo.sourceDir,
            splitSourceDirs = splits,
            permissions = perms,
            certSha256 = sha256,
            installedTimeMillis = pkgInfo.firstInstallTime,
            updatedTimeMillis = pkgInfo.lastUpdateTime
        )
    }

    suspend fun inspectPackageFile(file: File): Result<PackageInspectResult> = withContext(Dispatchers.IO) {
        runCatching {
            val ext = file.extension.lowercase(Locale.ROOT)
            when (ext) {
                "apk" -> inspectSingleApk(file)
                "apkm", "xapk", "apks" -> inspectSplitBundle(file, ext.uppercase(Locale.US))
                else -> throw IllegalArgumentException("Unsupported package format: .$ext")
            }
        }
    }

    private fun inspectSingleApk(file: File): PackageInspectResult {
        val pkgInfo = getArchivePackageInfoCompat(file.absolutePath)
            ?: throw IllegalStateException("Could not parse AndroidManifest inside ${file.name}")
        val appInfo = pkgInfo.applicationInfo
        if (appInfo != null) {
            appInfo.sourceDir = file.absolutePath
            appInfo.publicSourceDir = file.absolutePath
        }
        val appLabel = appInfo?.let { runCatching { pm.getApplicationLabel(it).toString() }.getOrNull() }
            ?: file.nameWithoutExtension
        val abis = runCatching {
            ZipFile(file).use { zf ->
                zf.entries().asSequence()
                    .map { it.name }
                    .filter { it.startsWith("lib/") && it.count { c -> c == '/' } >= 2 }
                    .map { it.removePrefix("lib/").substringBefore('/') }
                    .distinct()
                    .sorted()
                    .toList()
            }
        }.getOrDefault(emptyList())

        val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkgInfo.longVersionCode
        else @Suppress("DEPRECATION") pkgInfo.versionCode.toLong()
        val installed = getPackageInfoCompat(pkgInfo.packageName, includeDetails = false)
        val minSdkVal = appInfo?.minSdkVersion ?: 0
        val abiCompat = abis.isEmpty() || abis.any { it in Build.SUPPORTED_ABIS }
        val sdkCompat = minSdkVal == 0 || minSdkVal <= Build.VERSION.SDK_INT
        return PackageInspectResult(
            file = file,
            bundleType = "APK",
            appName = appLabel,
            packageName = pkgInfo.packageName,
            versionName = pkgInfo.versionName ?: "—",
            versionCode = vCode,
            minSdk = minSdkVal,
            targetSdk = appInfo?.targetSdkVersion ?: 0,
            permissions = pkgInfo.requestedPermissions?.toList().orEmpty(),
            abis = abis,
            certSha256 = extractFirstCertSha256(pkgInfo),
            splitApkEntries = listOf(file.name),
            obbEntries = emptyList(),
            totalSizeBytes = file.length(),
            isInstalledOnDevice = installed != null,
            installedVersionName = installed?.versionName,
            splitDetails = listOf(SplitApkEntryInfo(file.name, file.length(), isBase = true)),
            isAbiCompatible = abiCompat,
            isMinSdkCompatible = sdkCompat
        )
    }

    private fun inspectSplitBundle(file: File, type: String): PackageInspectResult {
        var appName = file.nameWithoutExtension
        var pkgName = "Unknown"
        var versionName = "—"
        var versionCode = 0L
        var minSdk = 0
        var targetSdk = 0
        val permissions = mutableSetOf<String>()
        val abis = mutableSetOf<String>()
        val splits = mutableListOf<String>()
        val obbs = mutableListOf<String>()
        var certSha256 = "—"

        val splitDetailsList = mutableListOf<SplitApkEntryInfo>()
        ZipFile(file).use { zf ->
            val entries = zf.entries().asSequence().toList()
            for (e in entries) {
                val n = e.name
                when {
                    n.endsWith(".apk", ignoreCase = true) -> {
                        splits.add(n)
                        val lower = n.substringAfterLast('/').lowercase(Locale.ROOT)
                        val isBase = lower == "base.apk" ||
                            (lower != "config.apk" && !lower.startsWith("split_") && !lower.startsWith("config."))
                        splitDetailsList.add(
                            SplitApkEntryInfo(
                                entryName = n,
                                sizeBytes = e.size.coerceAtLeast(0L),
                                isBase = isBase
                            )
                        )
                        // Collect ABI hints from split filenames (e.g. split_config.arm64_v8a.apk)
                        when {
                            lower.contains("arm64_v8a") || lower.contains("arm64-v8a") -> abis.add("arm64-v8a")
                            lower.contains("armeabi_v7a") || lower.contains("armeabi-v7a") -> abis.add("armeabi-v7a")
                            lower.contains("x86_64") -> abis.add("x86_64")
                            lower.contains("x86") -> abis.add("x86")
                        }
                    }
                    n.endsWith(".obb", ignoreCase = true) -> obbs.add(n)
                    n.equals("manifest.json", ignoreCase = true) || n.equals("info.json", ignoreCase = true) -> {
                        val txt = runCatching { zf.getInputStream(e).bufferedReader().readText() }.getOrNull()
                        if (!txt.isNullOrBlank()) {
                            runCatching {
                                val obj = JSONObject(txt)
                                pkgName = obj.optString("package_name", obj.optString("pname", pkgName))
                                appName = obj.optString("name", obj.optString("app_name", appName))
                                versionName = obj.optString("version_name", obj.optString("release_version", versionName))
                                versionCode = obj.optLong("version_code", obj.optLong("versioncode", versionCode))
                                minSdk = obj.optInt("min_sdk_version", obj.optInt("min_api", minSdk))
                                targetSdk = obj.optInt("target_sdk_version", obj.optInt("target_api", targetSdk))
                                val permArr = obj.optJSONArray("permissions")
                                if (permArr != null) {
                                    for (i in 0 until permArr.length()) {
                                        permArr.optString(i).takeIf { it.isNotBlank() }?.let { permissions.add(it) }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Parse base.apk (or first apk) inside the bundle to extract full manifest, permissions, ABIs, cert
            val baseEntry = entries.firstOrNull {
                it.name.equals("base.apk", true) || it.name.endsWith("/base.apk", true)
            } ?: entries.firstOrNull { it.name.endsWith(".apk", true) }

            if (baseEntry != null) {
                val tmpApk = File(context.cacheDir, ".pv_bundle_probe_${System.currentTimeMillis()}.apk")
                try {
                    zf.getInputStream(baseEntry).use { inp ->
                        FileOutputStream(tmpApk).use { out -> inp.copyTo(out) }
                    }
                    runCatching { inspectSingleApk(tmpApk) }.getOrNull()?.let { parsed ->
                        if (pkgName == "Unknown" && parsed.packageName.isNotBlank()) pkgName = parsed.packageName
                        if (appName == file.nameWithoutExtension && parsed.appName != tmpApk.nameWithoutExtension) {
                            appName = parsed.appName
                        }
                        if (versionName == "—") versionName = parsed.versionName
                        if (versionCode == 0L) versionCode = parsed.versionCode
                        if (minSdk == 0) minSdk = parsed.minSdk
                        if (targetSdk == 0) targetSdk = parsed.targetSdk
                        permissions.addAll(parsed.permissions)
                        abis.addAll(parsed.abis)
                        certSha256 = parsed.certSha256
                    }
                } finally {
                    tmpApk.delete()
                }
            }
        }

        val sortedAbis = abis.sorted()
        val abiCompat = sortedAbis.isEmpty() || sortedAbis.any { it in Build.SUPPORTED_ABIS }
        val sdkCompat = minSdk == 0 || minSdk <= Build.VERSION.SDK_INT
        val installed = if (pkgName != "Unknown") getPackageInfoCompat(pkgName, includeDetails = false) else null
        return PackageInspectResult(
            file = file,
            bundleType = type,
            appName = appName,
            packageName = pkgName,
            versionName = versionName,
            versionCode = versionCode,
            minSdk = minSdk,
            targetSdk = targetSdk,
            permissions = permissions.sorted(),
            abis = sortedAbis,
            certSha256 = certSha256,
            splitApkEntries = splits.sorted(),
            obbEntries = obbs.sorted(),
            totalSizeBytes = file.length(),
            isInstalledOnDevice = installed != null,
            installedVersionName = installed?.versionName,
            splitDetails = splitDetailsList.sortedWith(compareByDescending<SplitApkEntryInfo> { it.isBase }.thenBy { it.entryName }),
            isAbiCompatible = abiCompat,
            isMinSdkCompatible = sdkCompat
        )
    }

    /**
     * Play Creator Program-compliant split-bundle extractor for `.apkm`, `.xapk`, and `.apks`.
     * Safely unpacks all `.apk` splits and `.obb` assets (with strict Zip-Slip path guards) so
     * users can inspect, verify, or hand them off via zero-permission `Intent.ACTION_VIEW`.
     */
    suspend fun extractAndVerifySplitBundle(
        bundleFile: File,
        outputDir: File
    ): Result<ExtractedSplitBundleResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(bundleFile.exists() && bundleFile.isFile) { "Bundle file not found" }
            outputDir.mkdirs()
            val canonicalOut = outputDir.canonicalPath + File.separator
            val extractedApks = mutableListOf<File>()
            val extractedObbs = mutableListOf<File>()
            val buffer = ByteArray(64 * 1024)

            ZipFile(bundleFile).use { zf ->
                val entries = zf.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory) continue
                    val lower = entry.name.lowercase(Locale.ROOT)
                    if (!lower.endsWith(".apk") && !lower.endsWith(".obb")) continue
                    val safeLeaf = entry.name.substringAfterLast('/').replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    val target = File(outputDir, safeLeaf)
                    if (!target.canonicalPath.startsWith(canonicalOut)) {
                        throw SecurityException("Blocked unsafe archive entry: ${entry.name}")
                    }
                    zf.getInputStream(entry).use { inp ->
                        BufferedOutputStream(FileOutputStream(target), 64 * 1024).use { out ->
                            while (true) {
                                val read = inp.read(buffer)
                                if (read <= 0) break
                                out.write(buffer, 0, read)
                            }
                        }
                    }
                    if (lower.endsWith(".apk")) extractedApks.add(target)
                    else extractedObbs.add(target)
                }
            }
            ExtractedSplitBundleResult(
                outputDir = outputDir,
                extractedApks = extractedApks.sortedBy { it.name.lowercase(Locale.ROOT) },
                extractedObbs = extractedObbs.sortedBy { it.name.lowercase(Locale.ROOT) }
            )
        }
    }

    /**
     * Exports an installed app to [destDir].
     * - Single-APK apps export as `<AppName>_v<ver>.apk`
     * - Split-APK apps export as `.apkm` (`exportFormat = "apkm"`) or `.xapk` (`exportFormat = "xapk"`),
     *   or optionally just the base `.apk` if `forceBundleFormat == "apk"`.
     */
    suspend fun exportInstalledApp(
        app: InstalledAppInfo,
        destDir: File,
        exportFormat: String = if (app.isSplitPackage) "apkm" else "apk"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            destDir.mkdirs()
            val safeName = app.appName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { app.packageName }
            val safeVer = app.versionName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val baseSrc = File(app.sourceDir)
            if (!baseSrc.exists() || !baseSrc.canRead()) {
                throw IllegalStateException("Cannot read APK path for ${app.packageName}")
            }

            if (exportFormat.lowercase(Locale.ROOT) == "apk" || !app.isSplitPackage) {
                val outApk = uniqueFile(destDir, "${safeName}_v${safeVer}.apk")
                baseSrc.copyTo(outApk, overwrite = true)
                return@runCatching outApk
            }

            val ext = if (exportFormat.equals("xapk", ignoreCase = true)) "xapk" else "apkm"
            val outBundle = uniqueFile(destDir, "${safeName}_v${safeVer}.$ext")
            val splitFiles = app.splitSourceDirs.map { File(it) }.filter { it.exists() && it.canRead() }
            val buf = ByteArray(64 * 1024)

            ZipOutputStream(BufferedOutputStream(FileOutputStream(outBundle), 64 * 1024)).use { zos ->
                fun writeEntry(name: String, bytes: ByteArray) {
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(bytes)
                    zos.closeEntry()
                }

                fun writeFileEntry(entryName: String, src: File) {
                    zos.putNextEntry(ZipEntry(entryName))
                    FileInputStream(src).use { inp ->
                        while (true) {
                            val n = inp.read(buf)
                            if (n <= 0) break
                            zos.write(buf, 0, n)
                        }
                    }
                    zos.closeEntry()
                }

                if (ext == "apkm") {
                    writeFileEntry("base.apk", baseSrc)
                    splitFiles.forEach { sf -> writeFileEntry(sf.name, sf) }
                    val meta = JSONObject().apply {
                        put("pname", app.packageName)
                        put("app_name", app.appName)
                        put("release_version", app.versionName)
                        put("versioncode", app.versionCode.toString())
                        put("min_api", app.minSdk.toString())
                        put("target_api", app.targetSdk.toString())
                    }
                    writeEntry("info.json", meta.toString(2).toByteArray())
                } else {
                    val baseDestName = "${app.packageName}.apk"
                    writeFileEntry(baseDestName, baseSrc)
                    val splitArray = JSONArray().apply {
                        put(JSONObject().put("file", baseDestName).put("id", "base"))
                        splitFiles.forEach { sf ->
                            writeFileEntry(sf.name, sf)
                            put(JSONObject().put("file", sf.name).put("id", sf.nameWithoutExtension))
                        }
                    }
                    val manifest = JSONObject().apply {
                        put("xapk_version", 2)
                        put("package_name", app.packageName)
                        put("name", app.appName)
                        put("version_code", app.versionCode.toString())
                        put("version_name", app.versionName)
                        put("min_sdk_version", app.minSdk.toString())
                        put("target_sdk_version", app.targetSdk.toString())
                        put("split_apks", splitArray)
                    }
                    writeEntry("manifest.json", manifest.toString(2).toByteArray())
                }

                // Bundle icon.png when available
                runCatching {
                    val drawable = pm.getApplicationIcon(app.packageName)
                    val bmp = if (drawable is BitmapDrawable && drawable.bitmap != null) {
                        drawable.bitmap
                    } else {
                        val b = Bitmap.createBitmap(
                            drawable.intrinsicWidth.coerceAtLeast(96),
                            drawable.intrinsicHeight.coerceAtLeast(96),
                            Bitmap.Config.ARGB_8888
                        )
                        val c = Canvas(b)
                        drawable.setBounds(0, 0, c.width, c.height)
                        drawable.draw(c)
                        b
                    }
                    val iconStream = java.io.ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, iconStream)
                    writeEntry("icon.png", iconStream.toByteArray())
                }
            }
            outBundle
        }
    }

    fun openSystemAppInfoIntent(packageName: String): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun openSystemUninstallIntent(packageName: String): Intent {
        return Intent(Intent.ACTION_DELETE).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun openExternalFileViewIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val mime = FileClassifier.mimeTypeForExtension(file.extension)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    suspend fun clearAppDataRoot(packageName: String): Result<String> {
        val res = rootShell.execRoot("pm clear ${rootShell.escapeArg(packageName)}")
        return if (res.isSuccess) {
            Result.success(res.stdout.trim().ifBlank { "Cleared data" })
        } else {
            Result.failure(
                IllegalStateException(res.stderr.ifBlank { res.stdout }.ifBlank { "Root command failed" })
            )
        }
    }

    suspend fun clearAppCacheRoot(packageName: String): Result<String> {
        val quotedDir = rootShell.escapeArg("/data/data/$packageName/cache")
        val res = rootShell.execRoot("rm -rf $quotedDir/*")
        return if (res.isSuccess) {
            Result.success("Cleared cache")
        } else {
            Result.failure(
                IllegalStateException(res.stderr.ifBlank { res.stdout }.ifBlank { "Root cache clear failed" })
            )
        }
    }

    private fun getPackageInfoCompat(packageName: String, includeDetails: Boolean): PackageInfo? {
        val flags = if (includeDetails) {
            PackageManager.GET_PERMISSIONS or
                @Suppress("DEPRECATION")
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES)
        } else 0
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, flags)
            }
        }.getOrNull()
    }

    private fun getArchivePackageInfoCompat(apkPath: String): PackageInfo? {
        val flags = PackageManager.GET_PERMISSIONS or
            @Suppress("DEPRECATION")
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES)
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apkPath, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkPath, flags)
            }
        }.getOrNull()
    }

    private fun extractFirstCertSha256(pkgInfo: PackageInfo): String {
        val sig: Signature? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.signingInfo?.apkContentsSigners?.firstOrNull()
                ?: pkgInfo.signingInfo?.signingCertificateHistory?.firstOrNull()
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.signatures?.firstOrNull()
        }
        val bytes = sig?.toByteArray() ?: return "Unavailable"
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString(":") { String.format(Locale.US, "%02X", it) }
    }

    private fun uniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val stem = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.', "")
        var idx = 1
        while (candidate.exists()) {
            candidate = File(dir, if (ext.isNotEmpty()) "${stem}_$idx.$ext" else "${stem}_$idx")
            idx++
        }
        return candidate
    }
}
