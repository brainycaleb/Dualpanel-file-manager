package com.example.valhalla.ui

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ops.OperationLog
import com.example.valhalla.data.FirmwarePackageParser
import com.example.valhalla.data.FirmwareSlotState
import com.example.valhalla.data.Md5Status
import com.example.valhalla.data.OdinBannerState
import com.example.valhalla.data.OdinFlashProgress
import com.example.valhalla.data.OdinLogKind
import com.example.valhalla.data.OdinLogLine
import com.example.valhalla.data.OdinOptions
import com.example.valhalla.data.OdinProtocolEngine
import com.example.valhalla.data.OdinSlotType
import com.example.valhalla.data.OdinUiState
import com.example.valhalla.data.PitParser
import com.example.valhalla.data.PitTable
import com.example.valhalla.data.PitEntry
import com.example.valhalla.data.PortConnectionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

class ValhallaHallViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(
        OdinUiState(
            usbHostSupported = application.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)
        )
    )
    val state: StateFlow<OdinUiState> = _state.asStateFlow()

    private val logSeq = AtomicLong(0L)
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    private var flashJob: Job? = null
    private var receiverRegistered = false

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    val dev = extractUsbDevice(intent)
                    if (dev?.vendorId == OdinProtocolEngine.SAMSUNG_VENDOR_ID) {
                        addPortLog("Added!! (VID:0x${dev.vendorId.toString(16).uppercase()} PID:0x${dev.productId.toString(16).uppercase()})", OdinLogKind.SUCCESS)
                        scanUsbDevices(requestPermissionIfNeeded = true)
                    } else {
                        scanUsbDevices(requestPermissionIfNeeded = false)
                    }
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    val dev = extractUsbDevice(intent)
                    if (dev?.vendorId == OdinProtocolEngine.SAMSUNG_VENDOR_ID) {
                        addPortLog("Removed!!", OdinLogKind.WARN)
                    }
                    scanUsbDevices(requestPermissionIfNeeded = false)
                }
                OdinProtocolEngine.ACTION_USB_PERMISSION -> {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    val dev = extractUsbDevice(intent)
                    if (granted && dev != null) {
                        addPortLog("USB OTG permission granted (${dev.deviceName})", OdinLogKind.SUCCESS)
                    } else {
                        addPortLog("USB OTG permission denied by user", OdinLogKind.ERROR)
                    }
                    scanUsbDevices(requestPermissionIfNeeded = false)
                }
            }
        }
    }

    init {
        addOsmLog("Valhalla Hall initialized — Odin3 OTG Engine v(ID:4.000)", OdinLogKind.OSM)
        if (!_state.value.usbHostSupported) {
            addOsmLog("Warning: USB Host (OTG) hardware feature not reported by this device.", OdinLogKind.WARN)
        }
        registerUsbReceiver()
        scanUsbDevices(requestPermissionIfNeeded = false)
    }

    private fun extractUsbDevice(intent: Intent): UsbDevice? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
        }

    private fun registerUsbReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(OdinProtocolEngine.ACTION_USB_PERMISSION)
        }
        runCatching {
            ContextCompat.registerReceiver(
                getApplication(),
                usbReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverRegistered = true
        }.onFailure { err ->
            OperationLog.error("Valhalla", "Failed registering USB receiver", throwable = err)
        }
    }

    fun scanUsbDevices(requestPermissionIfNeeded: Boolean = false) {
        val ctx = getApplication<Application>()
        val ports = OdinProtocolEngine.scanPorts(ctx)
        val firstReady = ports.firstOrNull { it.status == PortConnectionStatus.READY_DOWNLOAD_MODE }?.index
            ?: ports.firstOrNull { it.status != PortConnectionStatus.EMPTY }?.index
            ?: 0

        _state.update { current ->
            val summary = ports.firstOrNull { it.status == PortConnectionStatus.READY_DOWNLOAD_MODE }?.let {
                "Samsung Download Mode (VID:0x04E8 PID:0x${it.productId.toString(16).uppercase()})"
            }
            current.copy(
                ports = ports,
                selectedPortIndex = firstReady,
                lastDeviceSummary = summary ?: current.lastDeviceSummary
            )
        }

        val pending = ports.firstOrNull { it.status == PortConnectionStatus.NEEDS_PERMISSION }?.usbDevice
        if (requestPermissionIfNeeded && pending != null) {
            OdinProtocolEngine.requestPermission(ctx, pending)
        }
    }

    fun requestActivePortPermission() {
        val dev = _state.value.activePort?.usbDevice
        if (dev == null) {
            addOsmLog("No Samsung USB OTG device detected. Boot into Download Mode and attach cable.", OdinLogKind.WARN)
            return
        }
        OdinProtocolEngine.requestPermission(getApplication(), dev)
    }

    fun selectPort(index: Int) {
        _state.update { it.copy(selectedPortIndex = index.coerceIn(0, 7)) }
    }

    fun setActiveTab(tab: Int) {
        _state.update { it.copy(activeTab = tab.coerceIn(0, 3)) }
    }

    fun updateOptions(transform: (OdinOptions) -> OdinOptions) {
        _state.update { it.copy(options = transform(it.options)) }
    }

    fun toggleSlotEnabled(slot: OdinSlotType, enabled: Boolean) {
        _state.update { st ->
            val existing = st.slots[slot] ?: FirmwareSlotState(slot)
            st.copy(slots = st.slots + (slot to existing.copy(enabled = enabled)))
        }
    }

    fun loadSlotFromUri(slot: OdinSlotType, uri: Uri) {
        analyzeAndStoreSlot(slot, uri = uri, localFile = null)
    }

    fun loadSlotFromFile(slot: OdinSlotType, file: File) {
        analyzeAndStoreSlot(slot, uri = null, localFile = file)
    }

    fun autoLoadFirmwareUris(uris: List<Uri>) {
        val ctx = getApplication<Application>()
        var loadedCount = 0
        uris.forEach { uri ->
            val name = FirmwarePackageParser.resolveDisplayName(ctx, uri)
            if (name.endsWith(".pit", ignoreCase = true)) {
                loadPitFromUri(uri)
                loadedCount++
            } else {
                val detected = FirmwarePackageParser.detectSlotFromFilename(name)
                if (detected != null) {
                    analyzeAndStoreSlot(detected, uri = uri, localFile = null)
                    loadedCount++
                } else {
                    addOsmLog("Skipped unrecognized archive: $name", OdinLogKind.WARN)
                }
            }
        }
        if (loadedCount == 0) {
            addOsmLog("No matching BL_/AP_/CP_/CSC_/USERDATA_/.pit files found.", OdinLogKind.WARN)
        }
    }

    fun loadInitialFile(file: File) {
        if (!file.exists()) return
        if (file.extension.equals("pit", ignoreCase = true)) {
            loadPitFromFile(file)
            return
        }
        val detected = FirmwarePackageParser.detectSlotFromFilename(file.name) ?: OdinSlotType.AP
        analyzeAndStoreSlot(detected, uri = null, localFile = file)
    }

    private fun analyzeAndStoreSlot(slot: OdinSlotType, uri: Uri?, localFile: File?) {
        val ctx = getApplication<Application>()
        val skipMd5 = _state.value.options.skipMd5Check
        _state.update { st ->
            val cur = st.slots[slot] ?: FirmwareSlotState(slot)
            st.copy(
                banner = OdinBannerState.ANALYZING,
                bannerSubtext = slot.code,
                isAnalyzing = true,
                slots = st.slots + (slot to cur.copy(
                    uri = uri,
                    localPath = localFile?.absolutePath,
                    fileName = localFile?.name ?: uri?.let { FirmwarePackageParser.resolveDisplayName(ctx, it) },
                    isBusy = true,
                    md5Status = Md5Status.CHECKING,
                    error = null
                ))
            )
        }

        viewModelScope.launch {
            val result = FirmwarePackageParser.analyzeFirmware(
                context = ctx,
                slot = slot,
                uri = uri,
                localFile = localFile,
                skipMd5 = skipMd5,
                pitTable = _state.value.pitTable,
                onStatus = { msg -> addOsmLog(msg, OdinLogKind.OSM) },
                onProgress = { frac ->
                    _state.update {
                        it.copy(
                            progress = OdinFlashProgress(
                                active = true,
                                phaseLabel = "MD5 ${slot.code}",
                                currentFile = localFile?.name ?: slot.code,
                                fraction = frac
                            )
                        )
                    }
                }
            )
            result.fold(
                onSuccess = { analyzed ->
                    when (analyzed.md5Status) {
                        Md5Status.VERIFIED -> addOsmLog("Checking MD5 finished Sucessfully.. (${analyzed.fileName})", OdinLogKind.SUCCESS)
                        Md5Status.UNSIGNED_TAR -> addOsmLog("Loaded unsigned TAR: ${analyzed.fileName} (${analyzed.entries.size} entries)", OdinLogKind.OSM)
                        Md5Status.SKIPPED -> addOsmLog("MD5 check skipped for ${analyzed.fileName}", OdinLogKind.WARN)
                        Md5Status.MISMATCH -> addOsmLog("MD5 hash value is invalid! (${analyzed.fileName})", OdinLogKind.ERROR)
                        else -> Unit
                    }
                    if (analyzed.isHomeCsc) {
                        addOsmLog("Detected HOME_CSC — user data will be preserved.", OdinLogKind.OSM)
                    }
                    addOsmLog("Leave CS.. (${analyzed.entries.size} partition image(s) mapped)", OdinLogKind.OSM)
                    _state.update { st ->
                        st.copy(
                            banner = if (analyzed.md5Status == Md5Status.MISMATCH) OdinBannerState.FAIL else OdinBannerState.IDLE,
                            bannerSubtext = if (analyzed.md5Status == Md5Status.MISMATCH) "MD5 ERR" else "",
                            isAnalyzing = false,
                            progress = OdinFlashProgress(),
                            slots = st.slots + (slot to FirmwareSlotState(
                                slot = slot,
                                enabled = analyzed.md5Status != Md5Status.MISMATCH,
                                uri = uri,
                                localPath = localFile?.absolutePath,
                                fileName = analyzed.fileName,
                                sizeBytes = analyzed.sizeBytes,
                                isHomeCsc = analyzed.isHomeCsc,
                                md5Status = analyzed.md5Status,
                                expectedMd5 = analyzed.expectedMd5,
                                computedMd5 = analyzed.computedMd5,
                                entries = analyzed.entries,
                                isBusy = false
                            ))
                        )
                    }
                },
                onFailure = { err ->
                    addOsmLog("Failed loading ${slot.code}: ${err.message}", OdinLogKind.ERROR)
                    _state.update { st ->
                        st.copy(
                            banner = OdinBannerState.FAIL,
                            bannerSubtext = "LOAD ERR",
                            isAnalyzing = false,
                            progress = OdinFlashProgress(),
                            slots = st.slots + (slot to FirmwareSlotState(
                                slot = slot,
                                enabled = false,
                                isBusy = false,
                                md5Status = Md5Status.ERROR,
                                error = err.message
                            ))
                        )
                    }
                }
            )
        }
    }

    fun loadPitFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            FirmwarePackageParser.readPitFile(getApplication(), uri = uri).fold(
                onSuccess = { pit -> applyPitTable(pit) },
                onFailure = { err -> addOsmLog("PIT load failed: ${err.message}", OdinLogKind.ERROR) }
            )
        }
    }

    fun loadPitFromFile(file: File) {
        viewModelScope.launch(Dispatchers.IO) {
            FirmwarePackageParser.readPitFile(getApplication(), localFile = file).fold(
                onSuccess = { pit -> applyPitTable(pit) },
                onFailure = { err -> addOsmLog("PIT load failed: ${err.message}", OdinLogKind.ERROR) }
            )
        }
    }

    fun readPitFromConnectedDevice() {
        val port = _state.value.activePort
        val dev = port?.usbDevice
        if (dev == null) {
            addOsmLog("No Samsung device connected via OTG.", OdinLogKind.WARN)
            return
        }
        if (port.status == PortConnectionStatus.NEEDS_PERMISSION) {
            OdinProtocolEngine.requestPermission(getApplication(), dev)
            return
        }
        _state.update { it.copy(isReadingPit = true, banner = OdinBannerState.PIT_DUMP, bannerSubtext = "READING") }
        viewModelScope.launch(Dispatchers.IO) {
            OdinProtocolEngine.readDevicePit(
                context = getApplication(),
                device = dev,
                onLog = { msg, kind -> addPortLog(msg, kind) }
            ).fold(
                onSuccess = { pit ->
                    applyPitTable(pit)
                    _state.update { it.copy(isReadingPit = false, banner = OdinBannerState.IDLE, bannerSubtext = "", activeTab = 2) }
                },
                onFailure = { err ->
                    addPortLog("PIT dump failed: ${err.message}", OdinLogKind.ERROR)
                    _state.update { it.copy(isReadingPit = false, banner = OdinBannerState.FAIL, bannerSubtext = "PIT ERR") }
                }
            )
        }
    }

    private fun applyPitTable(pit: PitTable) {
        addOsmLog("PIT loaded: ${pit.sourceLabel} (${pit.entryCount} partitions)", OdinLogKind.SUCCESS)
        _state.update { st ->
            // Re-map loaded firmware entries against the newly acquired PIT table
            val updatedSlots = st.slots.mapValues { (_, slotState) ->
                slotState.copy(
                    entries = slotState.entries.map { entry ->
                        val m = pit.findMatchForFilename(entry.entryName)
                        entry.copy(matchedPitId = m?.identifier, matchedPitName = m?.partitionName)
                    }
                )
            }
            st.copy(pitTable = pit, pitFileName = pit.sourceLabel, slots = updatedSlots)
        }
    }

    fun backupPartition(pitEntry: PitEntry, onResult: (String) -> Unit) {
        val dev = _state.value.activePort?.usbDevice ?: run {
            onResult("No connected Samsung device in Download Mode.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val dir = File(getApplication<Application>().filesDir, "DPF/Backups").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val cleanName = pitEntry.partitionName.ifBlank { "part_${pitEntry.identifier}" }
            val out = File(dir, "backup_${cleanName}_$stamp.img")
            _state.update { it.copy(banner = OdinBannerState.FLASHING, bannerSubtext = "BACKUP") }
            OdinProtocolEngine.backupSinglePartition(
                context = getApplication(),
                device = dev,
                pitEntry = pitEntry,
                outputFile = out,
                onLog = { msg, kind -> addPortLog(msg, kind) },
                onProgress = { prog -> _state.update { it.copy(progress = prog) } }
            ).fold(
                onSuccess = {
                    writeBackupManifest(dir, stamp, cleanName, pitEntry, dev, out)
                    _state.update { it.copy(banner = OdinBannerState.PASS, bannerSubtext = "SAVED", progress = OdinFlashProgress()) }
                    withContext(Dispatchers.Main) { onResult("Backed up partition & manifest to DPF/Backups/") }
                },
                onFailure = { err ->
                    _state.update { it.copy(banner = OdinBannerState.FAIL, bannerSubtext = "ERR", progress = OdinFlashProgress()) }
                    withContext(Dispatchers.Main) { onResult("Backup failed: ${err.message}") }
                }
            )
        }
    }

    private fun writeBackupManifest(
        dir: File,
        stamp: String,
        cleanName: String,
        pitEntry: PitEntry,
        dev: UsbDevice,
        outputFile: File
    ) {
        val manifestFile = File(dir, "backup_${cleanName}_${stamp}_manifest.txt")
        val manifestText = buildString {
            appendLine("========================================================================")
            appendLine("Valhalla Hall — Samsung Device Partition Backup Documentation")
            appendLine("Generated Timestamp : ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
            appendLine("========================================================================")
            appendLine("[DEVICE IDENTIFICATION]")
            appendLine("Make                : Samsung")
            appendLine("Manufacturer        : ${runCatching { dev.manufacturerName }.getOrNull() ?: "Samsung Electronics"}")
            appendLine("Product Name        : ${runCatching { dev.productName }.getOrNull() ?: "Galaxy Download Mode"}")
            appendLine("USB Path            : ${dev.deviceName}")
            appendLine("Vendor ID (VID)     : 0x${dev.vendorId.toString(16).uppercase().padStart(4, '0')}")
            appendLine("Product ID (PID)    : 0x${dev.productId.toString(16).uppercase().padStart(4, '0')}")
            appendLine("Interfaces Count    : ${dev.interfaceCount}")
            appendLine("")
            appendLine("[PARTITION DETAILS]")
            appendLine("Partition Name      : ${pitEntry.partitionName}")
            appendLine("Partition ID        : ${pitEntry.identifier}")
            appendLine("Binary Type         : ${pitEntry.binaryType}")
            appendLine("Device Type         : ${pitEntry.typeLabel}")
            appendLine("Flash Filename      : ${pitEntry.flashFilename}")
            appendLine("Block Count         : ${pitEntry.blockCount}")
            appendLine("Block Size / Offset : ${pitEntry.blockSizeOrOffset}")
            appendLine("Expected Size       : ${pitEntry.fileSize} bytes (${pitEntry.blockCount * 512L} bytes raw blocks)")
            appendLine("")
            appendLine("[BACKUP FILE]")
            appendLine("Image Filename      : ${outputFile.name}")
            appendLine("Actual Size         : ${outputFile.length()} bytes")
            appendLine("Storage Path        : DPF/Backups/${outputFile.name}")
            appendLine("Engine Protocol     : Valhalla Hall Odin3 OTG v(ID:4.000)")
            appendLine("========================================================================")
        }
        runCatching { manifestFile.writeText(manifestText, Charsets.UTF_8) }
    }

    fun dismissSafetyNotice() {
        _state.update { it.copy(hasDismissedSafetyNotice = true) }
    }

    fun prepareRestoreImageFromUri(
        pitEntry: PitEntry,
        uri: Uri,
        onReady: (File) -> Unit,
        onError: (String) -> Unit
    ) {
        val ctx = getApplication<Application>()
        val cleanName = pitEntry.partitionName.ifBlank { "part_${pitEntry.identifier}" }
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
        _state.update {
            it.copy(
                banner = OdinBannerState.ANALYZING,
                bannerSubtext = "STAGE",
                isAnalyzing = true,
                progress = OdinFlashProgress(
                    active = true,
                    phaseLabel = "STAGE",
                    currentFile = cleanName
                )
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching {
                val cacheFile = File(ctx.cacheDir, "restore_${cleanName}.img")
                ctx.contentResolver.openInputStream(uri)?.use { input ->
                    cacheFile.outputStream().use { output -> input.copyTo(output) }
                } ?: error("Unable to open selected backup image stream")
                require(cacheFile.exists() && cacheFile.length() > 0L) {
                    "Selected partition backup image is empty"
                }
                cacheFile
            }
            result.fold(
                onSuccess = { cacheFile ->
                    addOsmLog("Staged restore image: ${cacheFile.name} (${cacheFile.length()} bytes)", OdinLogKind.OSM)
                    _state.update {
                        it.copy(
                            banner = OdinBannerState.IDLE,
                            bannerSubtext = "",
                            isAnalyzing = false,
                            progress = OdinFlashProgress()
                        )
                    }
                    withContext(Dispatchers.Main) { onReady(cacheFile) }
                },
                onFailure = { err ->
                    val msg = err.message ?: "Failed to read selected partition backup image"
                    addOsmLog("Restore staging failed: $msg", OdinLogKind.ERROR)
                    _state.update {
                        it.copy(
                            banner = OdinBannerState.FAIL,
                            bannerSubtext = "STAGE ERR",
                            isAnalyzing = false,
                            progress = OdinFlashProgress()
                        )
                    }
                    withContext(Dispatchers.Main) { onError(msg) }
                }
            )
        }
    }

    fun restorePartition(pitEntry: PitEntry, sourceFile: File, onResult: (String) -> Unit) {
        val dev = _state.value.activePort?.usbDevice ?: run {
            onResult("No connected Samsung device in Download Mode.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(banner = OdinBannerState.FLASHING, bannerSubtext = "RESTORE") }
            OdinProtocolEngine.restoreSinglePartition(
                context = getApplication(),
                device = dev,
                pitEntry = pitEntry,
                sourceFile = sourceFile,
                onLog = { msg, kind -> addPortLog(msg, kind) },
                onProgress = { prog -> _state.update { it.copy(progress = prog) } }
            ).fold(
                onSuccess = {
                    _state.update { it.copy(banner = OdinBannerState.PASS, bannerSubtext = "RESTORED", progress = OdinFlashProgress()) }
                    withContext(Dispatchers.Main) { onResult("Successfully restored ${pitEntry.partitionName}!") }
                },
                onFailure = { err ->
                    _state.update { it.copy(banner = OdinBannerState.FAIL, bannerSubtext = "ERR", progress = OdinFlashProgress()) }
                    withContext(Dispatchers.Main) { onResult("Restore failed: ${err.message}") }
                }
            )
        }
    }

    fun requestStartFlash() {
        val st = _state.value
        if (st.isFlashing) return
        if (st.selectedSlots.isEmpty()) {
            addOsmLog("Select at least one firmware slot (BL, AP, CP, CSC, or USERDATA) first.", OdinLogKind.WARN)
            return
        }
        val badMd5 = st.selectedSlots.firstOrNull { it.md5Status == Md5Status.MISMATCH }
        if (badMd5 != null) {
            addOsmLog("Blocked: ${badMd5.slot.code} failed MD5 integrity check!", OdinLogKind.ERROR)
            _state.update { it.copy(banner = OdinBannerState.FAIL, bannerSubtext = "MD5 ERR") }
            return
        }
        val port = st.activePort
        if (port?.usbDevice == null) {
            addOsmLog("No Samsung device connected in Download Mode via USB OTG.", OdinLogKind.ERROR)
            return
        }
        if (port.status == PortConnectionStatus.NEEDS_PERMISSION) {
            addOsmLog("Grant USB OTG permission first to communicate with device.", OdinLogKind.WARN)
            OdinProtocolEngine.requestPermission(getApplication(), port.usbDevice)
            return
        }
        _state.update { it.copy(showConfirmFlashDialog = true) }
    }

    fun dismissConfirmFlashDialog() {
        _state.update { it.copy(showConfirmFlashDialog = false) }
    }

    fun confirmAndStartFlash() {
        val st = _state.value
        val dev = st.activePort?.usbDevice ?: return
        _state.update {
            it.copy(
                showConfirmFlashDialog = false,
                isFlashing = true,
                activeTab = 0,
                banner = OdinBannerState.CONNECTING,
                bannerSubtext = "INIT",
                progress = OdinFlashProgress(active = true, phaseLabel = "SETUP")
            )
        }

        flashJob?.cancel()
        flashJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                OdinProtocolEngine.flashFirmware(
                    context = getApplication(),
                    device = dev,
                    slots = st.selectedSlots,
                    options = st.options,
                    customPit = st.pitTable,
                    onLog = { msg, kind -> addPortLog(msg, kind) },
                    onBanner = { banner, sub ->
                        _state.update { it.copy(banner = banner, bannerSubtext = sub) }
                    },
                    onPitLoaded = { pit -> applyPitTable(pit) },
                    onProgress = { prog ->
                        _state.update { it.copy(progress = prog) }
                    }
                ).fold(
                    onSuccess = {
                        _state.update {
                            it.copy(
                                isFlashing = false,
                                banner = OdinBannerState.PASS,
                                bannerSubtext = if (st.options.dryRunOnly) "DRY-RUN" else formatElapsed(it.progress.elapsedMs)
                            )
                        }
                    },
                    onFailure = { err ->
                        addPortLog("FAIL! ${err.message ?: "Unknown USB/protocol error"}", OdinLogKind.ERROR)
                        _state.update {
                            it.copy(
                                isFlashing = false,
                                banner = OdinBannerState.FAIL,
                                bannerSubtext = "ERROR",
                                progress = it.progress.copy(active = false)
                            )
                        }
                    }
                )
            } catch (_: CancellationException) {
                addPortLog("Flashing aborted by user.", OdinLogKind.WARN)
                _state.update {
                    it.copy(
                        isFlashing = false,
                        banner = OdinBannerState.FAIL,
                        bannerSubtext = "ABORT",
                        progress = OdinFlashProgress()
                    )
                }
            }
        }
    }

    fun abortFlash() {
        flashJob?.cancel()
    }

    fun resetSession() {
        if (_state.value.isFlashing) {
            addOsmLog("Cannot reset while flashing is active. Abort first.", OdinLogKind.WARN)
            return
        }
        _state.update {
            it.copy(
                banner = OdinBannerState.RESET,
                bannerSubtext = "",
                progress = OdinFlashProgress(),
                slots = OdinSlotType.entries.associateWith { t -> FirmwareSlotState(t) },
                pitTable = null,
                pitFileName = null,
                showConfirmFlashDialog = false
            )
        }
        addOsmLog("Session reset — all firmware slots cleared.", OdinLogKind.OSM)
        scanUsbDevices(requestPermissionIfNeeded = false)
    }

    fun exportLogAsPlainText(): String = buildString {
        appendLine("========================================================================")
        appendLine("Valhalla Hall (Odin3 OTG Replica) — Plain-Text Log")
        appendLine("Generated : ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
        appendLine("Status    : ${_state.value.banner.label} ${_state.value.bannerSubtext}")
        appendLine("Protocol  : ${_state.value.protocolVersion}")
        _state.value.pitTable?.let {
            appendLine("PIT       : ${it.sourceLabel} (${it.entryCount} entries)")
        }
        appendLine("========================================================================")
        _state.value.logs.forEach { line ->
            appendLine("[${line.timestamp}] ${line.prefix} ${line.text}")
        }
    }

    fun saveLogToDisk(onResult: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val dir = File(getApplication<Application>().filesDir, "DPF/Logs").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val out = File(dir, "valhalla_odin_$stamp.txt")
            val text = exportLogAsPlainText()
            runCatching { out.writeText(text, Charsets.UTF_8) }
                .onSuccess {
                    OperationLog.info("Valhalla", "Saved Odin session log: ${out.name}")
                    withContext(Dispatchers.Main) { onResult("Saved DPF/Logs/${out.name}") }
                }
                .onFailure { err ->
                    withContext(Dispatchers.Main) { onResult("Save failed: ${err.message}") }
                }
        }
    }

    fun dumpPitSummaryToLog() {
        val pit = _state.value.pitTable ?: run {
            addOsmLog("No PIT table loaded yet.", OdinLogKind.WARN)
            return
        }
        addOsmLog(PitParser.formatSummaryText(pit), OdinLogKind.OSM)
    }

    private fun addOsmLog(text: String, kind: OdinLogKind) {
        appendLog("<OSM>", text, kind)
        when (kind) {
            OdinLogKind.ERROR -> OperationLog.error("Valhalla", text)
            OdinLogKind.WARN -> OperationLog.warn("Valhalla", text)
            else -> OperationLog.info("Valhalla", text)
        }
    }

    private fun addPortLog(text: String, kind: OdinLogKind) {
        val p = _state.value.activePort
        val idTag = if (p != null) "<ID:${p.index}/00${p.comNumber}>" else "<ID:0/000>"
        appendLog(idTag, text, kind)
        when (kind) {
            OdinLogKind.ERROR -> OperationLog.error("Valhalla", "$idTag $text")
            OdinLogKind.WARN -> OperationLog.warn("Valhalla", "$idTag $text")
            else -> OperationLog.info("Valhalla", "$idTag $text")
        }
    }

    private fun appendLog(prefix: String, text: String, kind: OdinLogKind) {
        val entry = OdinLogLine(
            id = logSeq.incrementAndGet(),
            timestamp = timeFmt.format(Date()),
            prefix = prefix,
            text = text,
            kind = kind
        )
        _state.update { st ->
            val next = (st.logs + entry).takeLast(600)
            st.copy(logs = next)
        }
    }

    private fun formatElapsed(ms: Long): String {
        val sec = (ms / 1000L).coerceAtLeast(0L)
        return String.format(Locale.US, "%02d:%02d", sec / 60L, sec % 60L)
    }

    override fun onCleared() {
        flashJob?.cancel()
        if (receiverRegistered) {
            runCatching { getApplication<Application>().unregisterReceiver(usbReceiver) }
            receiverRegistered = false
        }
        super.onCleared()
    }
}
