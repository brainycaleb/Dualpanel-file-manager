package com.example.spflash.ui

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
import android.os.Environment
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BackendType
import com.example.data.FileNode
import com.example.data.FileSystemRepository
import com.example.data.PreferencesRepository
import com.example.data.RootShellManager
import com.example.data.StorageLocation
import com.example.data.ops.OperationLog
import com.example.data.trash.BookmarksRepository
import com.example.spflash.data.AuxSecurityFile
import com.example.spflash.data.DaAgentInfo
import com.example.spflash.data.MtkBannerState
import com.example.spflash.data.MtkDownloadMode
import com.example.spflash.data.MtkFormatConfig
import com.example.spflash.data.MtkLogKind
import com.example.spflash.data.MtkLogLine
import com.example.spflash.data.MtkMemoryTestConfig
import com.example.spflash.data.MtkOperationProgress
import com.example.spflash.data.MtkProtocolEngine
import com.example.spflash.data.MtkReadbackItem
import com.example.spflash.data.MtkSpOptions
import com.example.spflash.data.MtkSpTab
import com.example.spflash.data.MtkUsbMode
import com.example.spflash.data.MtkWriteMemoryConfig
import com.example.spflash.data.ScatterDocument
import com.example.spflash.data.ScatterParser
import com.example.spflash.data.ScatterPartition
import com.example.spflash.data.SpFlashUiState
import com.example.valhalla.ui.PaneVaultPickerData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

class SpFlashViewModel(application: Application) : AndroidViewModel(application) {

    private val rootShell = RootShellManager()
    private val paneVaultRepo = FileSystemRepository(application.applicationContext, rootShell)
    private val prefsRepo = PreferencesRepository(application.applicationContext)
    private val bookmarksRepo = BookmarksRepository(application.applicationContext)

    private val _state = MutableStateFlow(
        SpFlashUiState(
            usbHostSupported = application.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)
        )
    )
    val state: StateFlow<SpFlashUiState> = _state.asStateFlow()

    private val logSeq = AtomicLong(0L)
    private val rbSeq = AtomicLong(1L)
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    private var activeJob: Job? = null
    private var receiverRegistered = false

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    val dev = extractUsbDevice(intent)
                    if (dev != null) {
                        addLog(
                            "USB Attached: VID=0x${dev.vendorId.toString(16).uppercase()} PID=0x${dev.productId.toString(16).uppercase()}",
                            if (dev.vendorId == MtkProtocolEngine.MEDIATEK_VENDOR_ID) MtkLogKind.BROM else MtkLogKind.INFO
                        )
                    }
                    scanUsbDevices(requestPermissionIfNeeded = true)
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    val dev = extractUsbDevice(intent)
                    if (dev?.vendorId == MtkProtocolEngine.MEDIATEK_VENDOR_ID) {
                        addLog("MediaTek USB device disconnected.", MtkLogKind.WARN)
                    }
                    scanUsbDevices(requestPermissionIfNeeded = false)
                }
                MtkProtocolEngine.ACTION_USB_PERMISSION -> {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    val dev = extractUsbDevice(intent)
                    if (granted && dev != null) {
                        addLog("USB OTG permission granted (${dev.deviceName})", MtkLogKind.SUCCESS)
                    } else {
                        addLog("USB OTG permission denied by user", MtkLogKind.ERROR)
                    }
                    scanUsbDevices(requestPermissionIfNeeded = false)
                }
            }
        }
    }

    init {
        addLog("PaneVault SP Flash Tool initialized — MediaTek BROM/Preloader/DA OTG Engine", MtkLogKind.INFO)
        if (!_state.value.usbHostSupported) {
            addLog("Warning: USB Host (OTG) hardware feature not reported by this device.", MtkLogKind.WARN)
        }
        registerUsbReceiver()
        scanUsbDevices(requestPermissionIfNeeded = false)
        viewModelScope.launch {
            prefsRepo.preferencesFlow
                .map { it.showSimulationTestKits }
                .distinctUntilChanged()
                .collect { show ->
                    _state.update { st ->
                        st.copy(
                            showSimulationTestKits = show,
                            options = if (!show && st.options.dryRunSimulateOnly) {
                                st.options.copy(dryRunSimulateOnly = false)
                            } else {
                                st.options
                            }
                        )
                    }
                }
        }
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
            addAction(MtkProtocolEngine.ACTION_USB_PERMISSION)
        }
        runCatching {
            ContextCompat.registerReceiver(
                getApplication(),
                usbReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
            receiverRegistered = true
        }.onFailure { err ->
            OperationLog.error("SPFlash", "Failed registering USB receiver", throwable = err)
        }
    }

    fun scanUsbDevices(requestPermissionIfNeeded: Boolean = false) {
        val ctx = getApplication<Application>()
        val ports = MtkProtocolEngine.scanPorts(ctx)
        val firstReady = ports.firstOrNull { it.isConnected }?.index
            ?: ports.firstOrNull { it.status != MtkUsbMode.EMPTY }?.index
            ?: 0

        _state.update { it.copy(ports = ports, selectedPortIndex = firstReady) }
        val pending = ports.firstOrNull { it.status == MtkUsbMode.NEEDS_PERMISSION }?.usbDevice
        if (requestPermissionIfNeeded && pending != null) {
            MtkProtocolEngine.requestPermission(ctx, pending)
        }
    }

    fun requestActivePortPermission() {
        val dev = _state.value.activePort?.usbDevice
        if (dev == null) {
            addLog("No MediaTek USB OTG device detected. Power off target and attach USB OTG cable.", MtkLogKind.WARN)
            return
        }
        MtkProtocolEngine.requestPermission(getApplication(), dev)
    }

    fun selectPort(index: Int) {
        _state.update { it.copy(selectedPortIndex = index.coerceIn(0, 5)) }
    }

    fun setActiveTab(tab: MtkSpTab) {
        _state.update { it.copy(activeTab = tab) }
    }

    fun setPartitionSearchQuery(query: String) {
        _state.update { it.copy(partitionSearchQuery = query) }
    }

    fun setDownloadMode(mode: MtkDownloadMode) {
        _state.update { st ->
            val updatedScatter = st.scatter?.let { doc ->
                if (mode == MtkDownloadMode.FIRMWARE_UPGRADE || mode == MtkDownloadMode.FORMAT_ALL_DOWNLOAD) {
                    doc.copy(
                        partitions = doc.partitions.map { p ->
                            if (p.expectsFile && p.hasResolvedImage) p.copy(enabled = true) else p
                        }
                    )
                } else doc
            }
            st.copy(downloadMode = mode, scatter = updatedScatter)
        }
        addLog("Download Mode switched to: ${mode.label}", MtkLogKind.INFO)
    }

    fun updateOptions(transform: (MtkSpOptions) -> MtkSpOptions) {
        _state.update { it.copy(options = transform(it.options)) }
    }

    fun setShowSimulationTestKits(show: Boolean) {
        viewModelScope.launch {
            prefsRepo.setShowSimulationTestKits(show)
            addLog(
                if (show) "Simulation test kits shown."
                else "Simulation test kits hidden (Dry-Run disabled).",
                MtkLogKind.INFO
            )
        }
    }

    fun updateFormatConfig(transform: (MtkFormatConfig) -> MtkFormatConfig) {
        _state.update { it.copy(formatConfig = transform(it.formatConfig)) }
    }

    fun updateMemoryTestConfig(transform: (MtkMemoryTestConfig) -> MtkMemoryTestConfig) {
        _state.update { it.copy(memoryTestConfig = transform(it.memoryTestConfig)) }
    }

    fun setWriteMemoryAddress(hex: String) {
        _state.update { it.copy(writeMemoryConfig = it.writeMemoryConfig.copy(beginAddressHex = hex)) }
    }

    fun setWriteMemoryRegion(region: String) {
        _state.update { it.copy(writeMemoryConfig = it.writeMemoryConfig.copy(region = region)) }
    }

    fun probeConnectedChip() {
        val port = _state.value.activePort
        val dev = port?.usbDevice
        if (dev == null) {
            addLog("No USB OTG device attached. Connect powered-off MediaTek device while holding Vol+/Vol-.", MtkLogKind.WARN)
            return
        }
        if (port.status == MtkUsbMode.NEEDS_PERMISSION) {
            MtkProtocolEngine.requestPermission(getApplication(), dev)
            return
        }
        activeJob?.cancel()
        _state.update { it.copy(isBusy = true, banner = MtkBannerState.BROM_HANDSHAKE, bannerSubtext = "PROBE") }
        activeJob = viewModelScope.launch(Dispatchers.IO) {
            MtkProtocolEngine.probeChipInfo(
                context = getApplication(),
                device = dev,
                usbModeLabel = port.status.label,
                disableWdt = _state.value.options.disableWdtAfterBrom,
                onLog = { msg, kind -> addLog(msg, kind) }
            ).fold(
                onSuccess = { info ->
                    _state.update {
                        it.copy(
                            isBusy = false,
                            chipInfo = info,
                            banner = MtkBannerState.COMPLETE,
                            bannerSubtext = info.hwCodeHex
                        )
                    }
                },
                onFailure = { err ->
                    addLog("Chip probe failed: ${MtkProtocolEngine.formatHumanReadableError(err)}", MtkLogKind.ERROR)
                    _state.update { it.copy(isBusy = false, banner = MtkBannerState.FAIL, bannerSubtext = "PROBE ERR") }
                }
            )
        }
    }

    // ---- Safety Notice & God-Mode ----

    fun dismissSafetyNotice() {
        _state.update { it.copy(hasDismissedSafetyNotice = true) }
    }

    fun openGodModeSheet() {
        _state.update { it.copy(showGodModeSheet = true) }
    }

    fun dismissGodModeSheet() {
        _state.update { it.copy(showGodModeSheet = false) }
    }

    fun requestToggleGodMode(enable: Boolean) {
        if (!enable) {
            _state.update { st ->
                st.copy(
                    godModeEnabled = false,
                    showGodModeEnableConfirm = false,
                    options = st.options.copy(
                        allowUnsignedDa = false,
                        skipScatterStrictness = false,
                        allowAllPartitionsFlash = false,
                        forceBypassHostAuthGate = false,
                        ignoreDaChecksumMismatch = false
                    )
                )
            }
            addLog("God-Mode disabled — standard security checks and signed DA verification restored.", MtkLogKind.INFO)
        } else {
            _state.update { it.copy(showGodModeEnableConfirm = true) }
        }
    }

    fun dismissGodModeConfirm() {
        _state.update { it.copy(showGodModeEnableConfirm = false) }
    }

    fun confirmEnableGodMode() {
        _state.update { st ->
            st.copy(
                godModeEnabled = true,
                showGodModeEnableConfirm = false,
                options = st.options.copy(
                    allowUnsignedDa = true,
                    skipScatterStrictness = true,
                    allowAllPartitionsFlash = true,
                    forceBypassHostAuthGate = true,
                    ignoreDaChecksumMismatch = true
                )
            )
        }
        addLog(
            "GOD-MODE ACTIVE: Software security restrictions disabled. Unsigned / custom DA binaries, scatter strictness bypass, and host Auth gate bypass are now enabled.",
            MtkLogKind.WARN
        )
    }

    // ---- File Loaders via Pane Vault ----

    fun loadInitialFile(file: File) {
        if (!file.exists()) return
        val lower = file.name.lowercase(Locale.ROOT)
        when {
            lower.endsWith(".auth") -> loadAuthFile(file, null)
            lower.endsWith(".cert") -> loadCertFile(file, null)
            lower.contains("da") && lower.endsWith(".bin") -> loadDaFile(file, null)
            lower.contains("scatter") || lower.endsWith(".txt") || lower.endsWith(".xml") -> loadScatterFile(file, null)
            else -> addLog("Loaded file hint '${file.name}' — use Download Agent or Scatter selector.", MtkLogKind.INFO)
        }
    }

    fun loadInitialUri(uri: Uri) {
        val name = ScatterParser.resolveDisplayName(getApplication(), uri).lowercase(Locale.ROOT)
        when {
            name.endsWith(".auth") -> loadAuthFile(null, uri)
            name.endsWith(".cert") -> loadCertFile(null, uri)
            name.contains("da") && name.endsWith(".bin") -> loadDaFile(null, uri)
            name.contains("scatter") || name.endsWith(".txt") || name.endsWith(".xml") -> loadScatterFile(null, uri)
        }
    }

    fun loadSlotFromNode(request: SpFlashPickerRequest, node: FileNode) {
        viewModelScope.launch {
            val localFile: File?
            val uri: Uri?
            when (node.backend) {
                BackendType.LOCAL -> {
                    localFile = File(node.path)
                    uri = null
                }
                BackendType.SAF -> {
                    localFile = null
                    uri = node.uri
                }
                BackendType.ROOT -> {
                    addLog("Staging ${node.name} from root storage via Pane Vault…", MtkLogKind.INFO)
                    val staged = stageRootNodeToCache(node).getOrElse { err ->
                        addLog("Could not read file from root storage: ${MtkProtocolEngine.formatHumanReadableError(err)}", MtkLogKind.ERROR)
                        return@launch
                    }
                    localFile = staged
                    uri = null
                }
            }
            when (request) {
                is SpFlashPickerRequest.DownloadAgent -> loadDaFile(localFile, uri)
                is SpFlashPickerRequest.ScatterFile -> loadScatterFile(localFile, uri)
                is SpFlashPickerRequest.AuthFile -> loadAuthFile(localFile, uri)
                is SpFlashPickerRequest.CertFile -> loadCertFile(localFile, uri)
                is SpFlashPickerRequest.PartitionImage -> assignPartitionImage(request.partition, localFile, uri, node.sizeBytes)
                is SpFlashPickerRequest.WriteMemoryFile -> assignWriteMemoryFile(node.name, localFile, uri, node.sizeBytes)
            }
        }
    }

    private fun loadDaFile(localFile: File?, uri: Uri?) {
        viewModelScope.launch(Dispatchers.IO) {
            val allowUnsigned = _state.value.godModeEnabled && _state.value.options.allowUnsignedDa
            ScatterParser.parseDownloadAgent(
                context = getApplication(),
                localFile = localFile,
                uri = uri,
                allowUnsignedDa = allowUnsigned
            ).fold(
                onSuccess = { da ->
                    _state.update { it.copy(downloadAgent = da) }
                    val warnTag = if (!da.isValidHeader) " [UNSIGNED / CUSTOM DA]" else ""
                    addLog(
                        "DA loaded: ${da.fileName} (${da.formatLabel}, ${da.sizeBytes} bytes)$warnTag",
                        if (!da.isValidHeader) MtkLogKind.WARN else MtkLogKind.SUCCESS
                    )
                },
                onFailure = { err ->
                    addLog("Download Agent error: ${MtkProtocolEngine.formatHumanReadableError(err)}", MtkLogKind.ERROR)
                }
            )
        }
    }

    private fun loadScatterFile(localFile: File?, uri: Uri?) {
        viewModelScope.launch(Dispatchers.IO) {
            ScatterParser.parseScatterFile(getApplication(), localFile, uri).fold(
                onSuccess = { doc ->
                    val defaultRegion = doc.partitions.firstOrNull {
                        it.region.contains("USER", true) || it.region.contains("LU2", true)
                    }?.region ?: doc.storageType.let {
                        if (it == com.example.spflash.data.MtkStorageType.UFS) "UFS_LU2" else "EMMC_USER"
                    }
                    _state.update { st ->
                        st.copy(
                            scatter = doc,
                            formatConfig = st.formatConfig.copy(region = defaultRegion),
                            writeMemoryConfig = st.writeMemoryConfig.copy(region = defaultRegion)
                        )
                    }
                    addLog(
                        "Scatter loaded: ${doc.fileName} [${doc.platform} · ${doc.storageType.label}] (${doc.resolvedCount}/${doc.downloadableCount} images auto-matched, ${doc.partitions.size} partitions total)",
                        MtkLogKind.SUCCESS
                    )
                },
                onFailure = { err ->
                    addLog("Scatter file error: ${MtkProtocolEngine.formatHumanReadableError(err)}", MtkLogKind.ERROR)
                }
            )
        }
    }

    private fun loadAuthFile(localFile: File?, uri: Uri?) {
        val ctx = getApplication<Application>()
        val name = localFile?.name ?: uri?.let { ScatterParser.resolveDisplayName(ctx, it) }.orEmpty()
        val size = localFile?.length() ?: uri?.let { ScatterParser.resolveUriSize(ctx, it) } ?: 0L
        _state.update { it.copy(authFile = AuxSecurityFile(name, localFile?.absolutePath, uri, size)) }
        addLog("Auth file loaded: $name ($size bytes)", MtkLogKind.INFO)
    }

    private fun loadCertFile(localFile: File?, uri: Uri?) {
        val ctx = getApplication<Application>()
        val name = localFile?.name ?: uri?.let { ScatterParser.resolveDisplayName(ctx, it) }.orEmpty()
        val size = localFile?.length() ?: uri?.let { ScatterParser.resolveUriSize(ctx, it) } ?: 0L
        _state.update { it.copy(certFile = AuxSecurityFile(name, localFile?.absolutePath, uri, size)) }
        addLog("Cert file loaded: $name ($size bytes)", MtkLogKind.INFO)
    }

    fun clearAuthFile() {
        _state.update { it.copy(authFile = null) }
    }

    fun clearCertFile() {
        _state.update { it.copy(certFile = null) }
    }

    private fun assignPartitionImage(
        target: ScatterPartition,
        localFile: File?,
        uri: Uri?,
        reportedSize: Long
    ) {
        val ctx = getApplication<Application>()
        val name = localFile?.name ?: uri?.let { ScatterParser.resolveDisplayName(ctx, it) } ?: target.fileName
        val actualSize = localFile?.length()
            ?: uri?.let { ScatterParser.resolveUriSize(ctx, it) }
            ?: reportedSize
        _state.update { st ->
            val doc = st.scatter ?: return@update st
            val updated = doc.partitions.map { p ->
                if (p.partitionIndex == target.partitionIndex && p.partitionName == target.partitionName) {
                    p.copy(
                        fileName = name,
                        resolvedLocalPath = localFile?.absolutePath,
                        resolvedUri = uri,
                        resolvedSizeBytes = actualSize,
                        enabled = true
                    )
                } else p
            }
            st.copy(scatter = doc.copy(partitions = updated))
        }
        addLog("Mapped ${target.partitionName} <- $name ($actualSize bytes)", MtkLogKind.SUCCESS)
    }

    private fun assignWriteMemoryFile(name: String, localFile: File?, uri: Uri?, reportedSize: Long) {
        val ctx = getApplication<Application>()
        val actualSize = localFile?.length()
            ?: uri?.let { ScatterParser.resolveUriSize(ctx, it) }
            ?: reportedSize
        _state.update { st ->
            st.copy(
                writeMemoryConfig = st.writeMemoryConfig.copy(
                    fileName = name,
                    localPath = localFile?.absolutePath,
                    uri = uri,
                    fileSizeBytes = actualSize
                )
            )
        }
        addLog("Write Memory image loaded: $name ($actualSize bytes)", MtkLogKind.INFO)
    }

    fun togglePartitionEnabled(partition: ScatterPartition, enabled: Boolean) {
        _state.update { st ->
            val doc = st.scatter ?: return@update st
            val updated = doc.partitions.map { p ->
                if (p.partitionIndex == partition.partitionIndex && p.partitionName == partition.partitionName) {
                    p.copy(enabled = enabled)
                } else p
            }
            st.copy(scatter = doc.copy(partitions = updated))
        }
    }

    fun setAllDownloadableChecked(checked: Boolean) {
        _state.update { st ->
            val doc = st.scatter ?: return@update st
            val updated = doc.partitions.map { p ->
                if (checked) {
                    if (p.hasResolvedImage) p.copy(enabled = true) else p
                } else {
                    p.copy(enabled = false)
                }
            }
            st.copy(scatter = doc.copy(partitions = updated))
        }
    }

    // ---- Readback Management ----

    fun addReadbackItem(name: String, region: String, startHex: String, lengthHex: String) {
        val id = "rb_${rbSeq.getAndIncrement()}"
        val outDir = File(getApplication<Application>().filesDir, "DPF/SPFlash_Readbacks").apply { mkdirs() }
        val cleanName = name.ifBlank { "ROM_${id}" }.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val outPath = File(outDir, "$cleanName.img").absolutePath
        val item = MtkReadbackItem(
            id = id,
            name = cleanName,
            region = region,
            startAddressHex = startHex.ifBlank { "0x0000000000000000" },
            lengthHex = lengthHex.ifBlank { "0x0000000001000000" },
            outputPath = outPath,
            enabled = true
        )
        _state.update { it.copy(readbackItems = it.readbackItems + item) }
        addLog("Queued Readback: $cleanName [$region @ ${item.startAddressHex}, len=${item.lengthHex}]", MtkLogKind.INFO)
    }

    fun addReadbackFromPartition(part: ScatterPartition) {
        addReadbackItem(
            name = part.partitionName,
            region = part.region,
            startHex = part.linearStartHex,
            lengthHex = part.sizeHex
        )
        _state.update { it.copy(activeTab = MtkSpTab.READBACK) }
    }

    fun toggleReadbackItem(id: String, enabled: Boolean) {
        _state.update { st ->
            st.copy(readbackItems = st.readbackItems.map { if (it.id == id) it.copy(enabled = enabled) else it })
        }
    }

    fun removeReadbackItem(id: String) {
        _state.update { st ->
            st.copy(readbackItems = st.readbackItems.filterNot { it.id == id })
        }
    }

    // ---- Execution Actions ----

    fun requestExecuteCurrentTab() {
        val st = _state.value
        if (st.isBusy) return
        when (st.activeTab) {
            MtkSpTab.DOWNLOAD -> {
                if (st.scatter == null) {
                    addLog("Load a MediaTek scatter file first.", MtkLogKind.WARN)
                    return
                }
                if (st.downloadMode == MtkDownloadMode.FORMAT_ALL_DOWNLOAD && !st.options.dryRunSimulateOnly) {
                    _state.update {
                        it.copy(
                            showConfirmDangerDialog = true,
                            pendingDangerActionLabel = "Format All + Download",
                            pendingDangerWarning = "Format All + Download erases the entire flash memory (including NVRAM, IMEI calibration, and userdata) before writing all partitions. Continue?"
                        )
                    }
                    return
                }
                startDownloadJob()
            }
            MtkSpTab.FORMAT -> {
                if (!st.options.dryRunSimulateOnly) {
                    _state.update {
                        it.copy(
                            showConfirmDangerDialog = true,
                            pendingDangerActionLabel = "Confirm Flash Format",
                            pendingDangerWarning = "Formatting flash regions permanently erases data on the target MediaTek device (${st.formatConfig.mode.label}). Continue?"
                        )
                    }
                    return
                }
                startFormatJob()
            }
            MtkSpTab.READBACK -> startReadbackJob()
            MtkSpTab.WRITE_MEMORY -> {
                if (!st.writeMemoryConfig.isReady) {
                    addLog("Select an image file and begin address in Write Memory tab first.", MtkLogKind.WARN)
                    return
                }
                startWriteMemoryJob()
            }
            MtkSpTab.MEMORY_TEST -> startMemoryTestJob()
            MtkSpTab.CONSOLE -> probeConnectedChip()
        }
    }

    fun dismissDangerDialog() {
        _state.update { it.copy(showConfirmDangerDialog = false) }
    }

    fun confirmDangerAction() {
        _state.update { it.copy(showConfirmDangerDialog = false) }
        when (_state.value.activeTab) {
            MtkSpTab.DOWNLOAD -> startDownloadJob()
            MtkSpTab.FORMAT -> startFormatJob()
            else -> Unit
        }
    }

    fun stopActiveOperation() {
        activeJob?.cancel()
    }

    private fun startDownloadJob() {
        val st = _state.value
        val doc = st.scatter ?: return
        val port = st.activePort
        if (!st.options.dryRunSimulateOnly) {
            if (port?.usbDevice == null) {
                addLog("No MediaTek USB device attached via OTG.", MtkLogKind.ERROR)
                return
            }
            if (port.status == MtkUsbMode.NEEDS_PERMISSION) {
                MtkProtocolEngine.requestPermission(getApplication(), port.usbDevice)
                return
            }
        }
        _state.update {
            it.copy(
                isBusy = true,
                banner = MtkBannerState.BROM_HANDSHAKE,
                bannerSubtext = "INIT",
                progress = MtkOperationProgress(active = true, phaseLabel = "INIT")
            )
        }
        activeJob?.cancel()
        activeJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                MtkProtocolEngine.runDownload(
                    context = getApplication(),
                    device = port?.usbDevice,
                    usbModeLabel = port?.status?.label ?: "USB OTG",
                    da = st.downloadAgent,
                    scatter = doc,
                    partitions = doc.partitions,
                    downloadMode = st.downloadMode,
                    authFile = st.authFile,
                    options = st.options,
                    onBanner = { b, s -> _state.update { it.copy(banner = b, bannerSubtext = s) } },
                    onChipInfo = { info -> _state.update { it.copy(chipInfo = info) } },
                    onLog = { m, k -> addLog(m, k) },
                    onProgress = { p -> _state.update { it.copy(progress = p) } }
                ).fold(
                    onSuccess = {
                        _state.update {
                            it.copy(
                                isBusy = false,
                                banner = MtkBannerState.COMPLETE,
                                bannerSubtext = if (st.options.dryRunSimulateOnly) "DRY-RUN" else "OK"
                            )
                        }
                    },
                    onFailure = { err ->
                        addLog("Download failed: ${MtkProtocolEngine.formatHumanReadableError(err)}", MtkLogKind.ERROR)
                        _state.update {
                            it.copy(
                                isBusy = false,
                                banner = MtkBannerState.FAIL,
                                bannerSubtext = "ERR",
                                progress = it.progress.copy(active = false)
                            )
                        }
                    }
                )
            } catch (_: CancellationException) {
                addLog("Operation aborted by user.", MtkLogKind.WARN)
                _state.update {
                    it.copy(
                        isBusy = false,
                        banner = MtkBannerState.ABORTED,
                        bannerSubtext = "STOPPED",
                        progress = MtkOperationProgress()
                    )
                }
            }
        }
    }

    private fun startFormatJob() {
        val st = _state.value
        val port = st.activePort
        if (!st.options.dryRunSimulateOnly && port?.status == MtkUsbMode.NEEDS_PERMISSION && port.usbDevice != null) {
            MtkProtocolEngine.requestPermission(getApplication(), port.usbDevice)
            return
        }
        _state.update { it.copy(isBusy = true, banner = MtkBannerState.FORMATTING, bannerSubtext = "FORMAT") }
        activeJob?.cancel()
        activeJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                MtkProtocolEngine.runFormat(
                    context = getApplication(),
                    device = port?.usbDevice,
                    usbModeLabel = port?.status?.label ?: "USB OTG",
                    da = st.downloadAgent,
                    authFile = st.authFile,
                    scatter = st.scatter,
                    config = st.formatConfig,
                    options = st.options,
                    onBanner = { b, s -> _state.update { it.copy(banner = b, bannerSubtext = s) } },
                    onChipInfo = { info -> _state.update { it.copy(chipInfo = info) } },
                    onLog = { m, k -> addLog(m, k) },
                    onProgress = { p -> _state.update { it.copy(progress = p) } }
                ).fold(
                    onSuccess = { _state.update { it.copy(isBusy = false, banner = MtkBannerState.COMPLETE, bannerSubtext = "FMT OK") } },
                    onFailure = { err ->
                        addLog("Format failed: ${MtkProtocolEngine.formatHumanReadableError(err)}", MtkLogKind.ERROR)
                        _state.update { it.copy(isBusy = false, banner = MtkBannerState.FAIL, bannerSubtext = "FMT ERR") }
                    }
                )
            } catch (_: CancellationException) {
                addLog("Format stopped by user.", MtkLogKind.WARN)
                _state.update { it.copy(isBusy = false, banner = MtkBannerState.ABORTED, bannerSubtext = "STOPPED") }
            }
        }
    }

    private fun startReadbackJob() {
        val st = _state.value
        val port = st.activePort
        val outDir = File(getApplication<Application>().filesDir, "DPF/SPFlash_Readbacks").apply { mkdirs() }
        if (!st.options.dryRunSimulateOnly && port?.status == MtkUsbMode.NEEDS_PERMISSION && port.usbDevice != null) {
            MtkProtocolEngine.requestPermission(getApplication(), port.usbDevice)
            return
        }
        _state.update { it.copy(isBusy = true, banner = MtkBannerState.READING_BACK, bannerSubtext = "READBACK") }
        activeJob?.cancel()
        activeJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                MtkProtocolEngine.runReadback(
                    context = getApplication(),
                    device = port?.usbDevice,
                    usbModeLabel = port?.status?.label ?: "USB OTG",
                    da = st.downloadAgent,
                    authFile = st.authFile,
                    items = st.readbackItems,
                    outputDir = outDir,
                    options = st.options,
                    onBanner = { b, s -> _state.update { it.copy(banner = b, bannerSubtext = s) } },
                    onChipInfo = { info -> _state.update { it.copy(chipInfo = info) } },
                    onLog = { m, k -> addLog(m, k) },
                    onProgress = { p -> _state.update { it.copy(progress = p) } }
                ).fold(
                    onSuccess = { files ->
                        _state.update { it.copy(isBusy = false, banner = MtkBannerState.COMPLETE, bannerSubtext = "SAVED ${files.size}") }
                    },
                    onFailure = { err ->
                        addLog("Readback failed: ${MtkProtocolEngine.formatHumanReadableError(err)}", MtkLogKind.ERROR)
                        _state.update { it.copy(isBusy = false, banner = MtkBannerState.FAIL, bannerSubtext = "RB ERR") }
                    }
                )
            } catch (_: CancellationException) {
                addLog("Readback stopped by user.", MtkLogKind.WARN)
                _state.update { it.copy(isBusy = false, banner = MtkBannerState.ABORTED, bannerSubtext = "STOPPED") }
            }
        }
    }

    private fun startWriteMemoryJob() {
        val st = _state.value
        val port = st.activePort
        if (!st.options.dryRunSimulateOnly && port?.status == MtkUsbMode.NEEDS_PERMISSION && port.usbDevice != null) {
            MtkProtocolEngine.requestPermission(getApplication(), port.usbDevice)
            return
        }
        _state.update { it.copy(isBusy = true, banner = MtkBannerState.WRITING_MEM, bannerSubtext = "WRITE MEM") }
        activeJob?.cancel()
        activeJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                MtkProtocolEngine.runWriteMemory(
                    context = getApplication(),
                    device = port?.usbDevice,
                    usbModeLabel = port?.status?.label ?: "USB OTG",
                    da = st.downloadAgent,
                    authFile = st.authFile,
                    config = st.writeMemoryConfig,
                    options = st.options,
                    onBanner = { b, s -> _state.update { it.copy(banner = b, bannerSubtext = s) } },
                    onChipInfo = { info -> _state.update { it.copy(chipInfo = info) } },
                    onLog = { m, k -> addLog(m, k) },
                    onProgress = { p -> _state.update { it.copy(progress = p) } }
                ).fold(
                    onSuccess = { _state.update { it.copy(isBusy = false, banner = MtkBannerState.COMPLETE, bannerSubtext = "WM OK") } },
                    onFailure = { err ->
                        addLog("Write Memory failed: ${MtkProtocolEngine.formatHumanReadableError(err)}", MtkLogKind.ERROR)
                        _state.update { it.copy(isBusy = false, banner = MtkBannerState.FAIL, bannerSubtext = "WM ERR") }
                    }
                )
            } catch (_: CancellationException) {
                addLog("Write Memory stopped by user.", MtkLogKind.WARN)
                _state.update { it.copy(isBusy = false, banner = MtkBannerState.ABORTED, bannerSubtext = "STOPPED") }
            }
        }
    }

    private fun startMemoryTestJob() {
        val st = _state.value
        val port = st.activePort
        if (port?.status == MtkUsbMode.NEEDS_PERMISSION && port.usbDevice != null) {
            MtkProtocolEngine.requestPermission(getApplication(), port.usbDevice)
            return
        }
        _state.update { it.copy(isBusy = true, banner = MtkBannerState.MEM_TESTING, bannerSubtext = "MEM TEST") }
        activeJob?.cancel()
        activeJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                MtkProtocolEngine.runMemoryTest(
                    context = getApplication(),
                    device = port?.usbDevice,
                    usbModeLabel = port?.status?.label ?: "USB OTG",
                    da = st.downloadAgent,
                    authFile = st.authFile,
                    config = st.memoryTestConfig,
                    options = st.options,
                    onBanner = { b, s -> _state.update { it.copy(banner = b, bannerSubtext = s) } },
                    onChipInfo = { info -> _state.update { it.copy(chipInfo = info) } },
                    onLog = { m, k -> addLog(m, k) },
                    onProgress = { p -> _state.update { it.copy(progress = p) } }
                ).fold(
                    onSuccess = { res ->
                        _state.update {
                            it.copy(
                                isBusy = false,
                                memoryTestConfig = it.memoryTestConfig.copy(results = res),
                                banner = MtkBannerState.COMPLETE,
                                bannerSubtext = "TEST OK"
                            )
                        }
                    },
                    onFailure = { err ->
                        addLog("Memory Test failed: ${MtkProtocolEngine.formatHumanReadableError(err)}", MtkLogKind.ERROR)
                        _state.update { it.copy(isBusy = false, banner = MtkBannerState.FAIL, bannerSubtext = "TEST ERR") }
                    }
                )
            } catch (_: CancellationException) {
                addLog("Memory Test stopped.", MtkLogKind.WARN)
                _state.update { it.copy(isBusy = false, banner = MtkBannerState.ABORTED, bannerSubtext = "STOPPED") }
            }
        }
    }

    // ---- Pane Vault File Browser Support ----

    suspend fun loadPaneVaultPickerRoots(): PaneVaultPickerData = withContext(Dispatchers.IO) {
        val prefs = runCatching { prefsRepo.preferencesFlow.first() }.getOrNull()
        val safBookmarks = prefs?.safBookmarks.orEmpty()
        val rootEnabled = prefs?.rootModeEnabled == true
        val showHidden = prefs?.showHiddenFiles ?: true

        val baseLocations = paneVaultRepo.buildStorageLocations(
            safBookmarks = safBookmarks,
            rootGranted = rootEnabled
        )
        val result = mutableListOf<StorageLocation>()
        val seen = HashSet<String>()

        val downloadsDir = runCatching {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        }.getOrNull()
        if (downloadsDir != null && downloadsDir.exists() && seen.add("${BackendType.LOCAL}:${downloadsDir.absolutePath}")) {
            result.add(
                StorageLocation(
                    id = "device_downloads",
                    label = "Download",
                    subtitle = downloadsDir.absolutePath,
                    path = downloadsDir.absolutePath,
                    backend = BackendType.LOCAL
                )
            )
        }

        val readbacksDir = File(getApplication<Application>().filesDir, "DPF/SPFlash_Readbacks").apply { mkdirs() }
        if (seen.add("${BackendType.LOCAL}:${readbacksDir.absolutePath}")) {
            result.add(
                StorageLocation(
                    id = "spflash_readbacks",
                    label = "SP Readbacks",
                    subtitle = "DPF/SPFlash_Readbacks",
                    path = readbacksDir.absolutePath,
                    backend = BackendType.LOCAL
                )
            )
        }

        baseLocations.forEach { loc ->
            if (seen.add("${loc.backend}:${loc.path}")) {
                result.add(loc)
            }
        }

        val pinned = runCatching { bookmarksRepo.loadBookmarks() }.getOrDefault(emptyList())
        pinned.forEach { bm ->
            val uri = bm.uriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
            if (seen.add("${bm.backend}:${bm.path}")) {
                result.add(
                    StorageLocation(
                        id = "bookmark:${bm.id}",
                        label = bm.label,
                        subtitle = bm.path,
                        path = bm.path,
                        uri = uri,
                        backend = bm.backend,
                        isRemovableOrSaf = bm.backend == BackendType.SAF
                    )
                )
            }
        }

        PaneVaultPickerData(
            locations = result,
            showHiddenDefault = showHidden,
            rootEnabled = rootEnabled
        )
    }

    suspend fun listPaneVaultDirectory(
        path: String,
        uri: Uri?,
        backend: BackendType,
        rootEnabled: Boolean
    ): Result<List<FileNode>> = paneVaultRepo.listDirectory(
        path = path,
        uri = uri,
        backend = backend,
        rootEnabled = rootEnabled
    )

    private suspend fun stageRootNodeToCache(node: FileNode): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val cacheDir = File(getApplication<Application>().cacheDir, "spflash_staged").apply { mkdirs() }
            val safeName = node.name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "staged.bin" }
            val outFile = File(cacheDir, "${node.path.hashCode().toUInt()}_$safeName")
            val res = rootShell.execRoot(
                "cp -f ${rootShell.escapeArg(node.path)} ${rootShell.escapeArg(outFile.absolutePath)} && chmod 644 ${rootShell.escapeArg(outFile.absolutePath)}"
            )
            if (!res.isSuccess || !outFile.exists()) {
                error(res.stderr.ifBlank { "Failed reading root-protected file: ${node.name}" })
            }
            outFile
        }
    }

    // ---- Logs ----

    fun addLog(message: String, kind: MtkLogKind) {
        val line = MtkLogLine(
            id = logSeq.incrementAndGet(),
            timestamp = timeFmt.format(Date()),
            message = message,
            kind = kind
        )
        _state.update { it.copy(logs = (it.logs + line).takeLast(600)) }
    }

    fun exportLogAsPlainText(): String = _state.value.logs.joinToString("\n") {
        "[${it.timestamp}] [${it.kind.name}] ${it.message}"
    }

    fun saveLogToDisk(onResult: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val dir = File(getApplication<Application>().filesDir, "DPF/Logs").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val out = File(dir, "SPFlash_Log_$stamp.txt")
            val res = runCatching {
                out.writeText(exportLogAsPlainText(), Charsets.UTF_8)
                out.absolutePath
            }
            withContext(Dispatchers.Main) {
                res.fold(
                    onSuccess = { onResult("Saved log to DPF/Logs/${out.name}") },
                    onFailure = { err -> onResult("Failed saving log: ${MtkProtocolEngine.formatHumanReadableError(err)}") }
                )
            }
        }
    }

    fun clearLogs() {
        _state.update { it.copy(logs = emptyList()) }
    }

    override fun onCleared() {
        if (receiverRegistered) {
            runCatching { getApplication<Application>().unregisterReceiver(usbReceiver) }
            receiverRegistered = false
        }
        activeJob?.cancel()
        super.onCleared()
    }
}
