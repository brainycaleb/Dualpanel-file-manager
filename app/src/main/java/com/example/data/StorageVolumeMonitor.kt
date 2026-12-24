package com.example.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.io.File

/**
 * Monitors mounted external SD cards, USB OTG drives, and secondary volumes in real time
 * using StorageManager.storageVolumes (API 28+) and system mount/USB broadcasts.
 */
class StorageVolumeMonitor(private val context: Context) {

    data class ExternalVolumeEvent(
        val action: String,
        val path: String? = null
    )

    private val _events = MutableSharedFlow<ExternalVolumeEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<ExternalVolumeEvent> = _events.asSharedFlow()

    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            val path = intent.data?.path
            _events.tryEmit(ExternalVolumeEvent(action = action, path = path))
        }
    }

    fun start() {
        if (registered) return
        val mediaFilter = IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_MOUNTED)
            addAction(Intent.ACTION_MEDIA_UNMOUNTED)
            addAction(Intent.ACTION_MEDIA_REMOVED)
            addAction(Intent.ACTION_MEDIA_EJECT)
            addAction(Intent.ACTION_MEDIA_BAD_REMOVAL)
            addDataScheme("file")
        }
        val usbFilter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        runCatching {
            ContextCompat.registerReceiver(context, receiver, mediaFilter, ContextCompat.RECEIVER_EXPORTED)
            ContextCompat.registerReceiver(context, receiver, usbFilter, ContextCompat.RECEIVER_EXPORTED)
            registered = true
        }
    }

    fun stop() {
        if (!registered) return
        runCatching { context.unregisterReceiver(receiver) }
        registered = false
    }

    fun enumerateExternalStorageLocations(): List<StorageLocation> {
        val result = mutableListOf<StorageLocation>()
        val primaryRootPath = runCatching { Environment.getExternalStorageDirectory().canonicalPath }
            .getOrElse { Environment.getExternalStorageDirectory().absolutePath }
        val seenPaths = HashSet<String>().apply { add(primaryRootPath) }

        val sm = context.getSystemService(StorageManager::class.java)
        val volumes: List<StorageVolume> = sm?.storageVolumes ?: emptyList()

        for (vol in volumes) {
            if (vol.isPrimary) continue
            val state = vol.state
            if (state != Environment.MEDIA_MOUNTED && state != Environment.MEDIA_MOUNTED_READ_ONLY) continue
            val dir = resolveVolumeDirectory(vol) ?: continue
            val canonical = runCatching { dir.canonicalPath }.getOrElse { dir.absolutePath }
            if (!seenPaths.add(canonical)) continue

            val stat = runCatching { StatFs(canonical) }.getOrNull()
            val label = vol.getDescription(context)?.takeIf { it.isNotBlank() }
                ?: if (vol.isRemovable) "External Storage (${vol.uuid ?: dir.name})" else dir.name
            val roTag = if (state == Environment.MEDIA_MOUNTED_READ_ONLY) " • Read-Only" else " • External"
            result.add(
                StorageLocation(
                    id = "extvol:${vol.uuid ?: canonical}",
                    label = label,
                    subtitle = "$canonical$roTag",
                    path = canonical,
                    backend = BackendType.LOCAL,
                    isRemovableOrSaf = true,
                    totalBytes = stat?.totalBytes ?: 0L,
                    freeBytes = stat?.availableBytes ?: 0L
                )
            )
        }

        // Also scan /storage/<uuid> and /mnt/media_rw/<uuid> for USB OTG / SD mounts not yet reported via StorageVolume
        val mountRoots = listOf(File("/storage"), File("/mnt/media_rw"))
        for (parent in mountRoots) {
            if (!parent.exists() || !parent.canRead()) continue
            parent.listFiles()?.forEach { child ->
                if (!child.isDirectory) return@forEach
                val name = child.name
                if (name == "emulated" || name == "self") return@forEach
                val canonical = runCatching { child.canonicalPath }.getOrElse { child.absolutePath }
                if (!seenPaths.add(canonical)) return@forEach
                val stat = runCatching { StatFs(canonical) }.getOrNull()
                if ((stat?.totalBytes ?: 0L) <= 0L && !child.canRead()) return@forEach
                val isUsb = name.contains("usb", ignoreCase = true) ||
                    parent.name == "media_rw" || name.length >= 4
                result.add(
                    StorageLocation(
                        id = "extdir:$canonical",
                        label = if (parent.name == "media_rw") "USB / Media ($name)" else "External ($name)",
                        subtitle = canonical,
                        path = canonical,
                        backend = if (child.canRead()) BackendType.LOCAL else BackendType.ROOT,
                        isRemovableOrSaf = true,
                        totalBytes = stat?.totalBytes ?: 0L,
                        freeBytes = stat?.availableBytes ?: 0L
                    )
                )
            }
        }
        return result
    }

    private fun resolveVolumeDirectory(volume: StorageVolume): File? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            volume.directory?.let { return it }
        }
        volume.uuid?.let { uuid ->
            val candidate = File("/storage/$uuid")
            if (candidate.exists()) return candidate
        }
        return runCatching {
            val method = volume.javaClass.getMethod("getPathFile")
            method.invoke(volume) as? File
        }.getOrNull()
    }
}
