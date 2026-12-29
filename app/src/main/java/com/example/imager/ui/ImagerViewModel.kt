package com.example.imager.ui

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
import com.example.data.trash.BookmarksRepository
import com.example.imager.data.BlockDeviceAccess
import com.example.imager.data.DestructiveRepairAction
import com.example.imager.data.DiskFormatEngine
import com.example.imager.data.DriveRecoveryEngine
import com.example.imager.data.DriveRepairEngine
import com.example.imager.data.FileBlockDevice
import com.example.imager.data.ImagerLogKind
import com.example.imager.data.ImagerLogLine
import com.example.imager.data.ImagerPickerData
import com.example.imager.data.ImagerPickerMode
import com.example.imager.data.ImagerTab
import com.example.imager.data.ImagerUiState
import com.example.imager.data.OsIsoAnalyzer
import com.example.imager.data.OsOfficialCatalog
import com.example.imager.data.PartitionScheme
import com.example.imager.data.RecoverCategory
import com.example.imager.data.SafeRepairAction
import com.example.imager.data.TargetFileSystem
import com.example.imager.data.UsbDriveInfo
import com.example.imager.data.UsbMassStorageEngine
import com.example.imager.data.WriteStrategy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

class ImagerViewModel(application: Application) : AndroidViewModel(application) {

    private val rootShell = RootShellManager()
    private val paneVaultRepo = FileSystemRepository(application.applicationContext, rootShell)
    private val prefsRepo = PreferencesRepository(application.applicationContext)
    private val bookmarksRepo = BookmarksRepository(application.applicationContext)

    private val _state = MutableStateFlow(ImagerUiState())
    val state: StateFlow<ImagerUiState> = _state.asStateFlow()

    private val logSeq = AtomicLong(0L)
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)
    private var activeJob: Job? = null
    private var receiverRegistered = false

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    extractUsbDevice(intent)?.let { dev ->
                        addLog("USB device attached: ${dev.productName ?: dev.deviceName}", ImagerLogKind.INFO)
                    }
                    scanUsbDrives(requestPermissionIfNeeded = true)
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    addLog("USB Mass Storage device detached.", ImagerLogKind.WARN)
                    scanUsbDrives(requestPermissionIfNeeded = false)
                }
                UsbMassStorageEngine.ACTION_USB_PERMISSION -> {
                    val dev = extractUsbDevice(intent)
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    if (granted && dev != null) {
                        addLog("USB OTG Mass Storage permission granted (${dev.productName ?: dev.deviceName}).", ImagerLogKind.SUCCESS)
                    } else {
                        addLog("USB OTG permission denied by user.", ImagerLogKind.ERROR)
                    }
                    scanUsbDrives(requestPermissionIfNeeded = false)
                }
            }
        }
    }

    init {
        addLog("Imager initialized — Windows 95–11, Debian Linux Bootable Creator, USB Repair & Read-Only Recovery", ImagerLogKind.INFO)
        if (!application.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)) {
            addLog("Notice: USB Host (OTG) hardware feature is not reported; local .IMG output and .IMG recovery remain active.", ImagerLogKind.WARN)
        }
        registerUsbReceiver()
        scanUsbDrives(requestPermissionIfNeeded = false)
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
            addAction(UsbMassStorageEngine.ACTION_USB_PERMISSION)
        }
        ContextCompat.registerReceiver(
            getApplication(),
            usbReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        receiverRegistered = true
    }

    // ---- Navigation & Basic Actions ----

    fun selectTab(tab: ImagerTab) {
        _state.update { it.copy(activeTab = tab) }
    }

    fun dismissSafetyNotice() {
        _state.update { it.copy(hasDismissedSafetyNotice = true) }
    }

    fun setShowLogsSheet(show: Boolean) {
        _state.update { it.copy(showLogsSheet = show) }
    }

    fun openPicker(mode: ImagerPickerMode) {
        _state.update { it.copy(pickerMode = mode) }
    }

    fun closePicker() {
        _state.update { it.copy(pickerMode = null) }
    }

    fun selectUsbDrive(key: String) {
        _state.update { it.copy(selectedDriveKey = key, useLocalOutputImg = false, repairCannotUnlockFallback = false) }
    }

    fun setUseLocalOutputImg(useLocal: Boolean) {
        _state.update { it.copy(useLocalOutputImg = useLocal) }
    }

    fun setLocalOutputImgName(name: String) {
        _state.update { it.copy(localOutputImgName = name.trim().ifBlank { "imager_bootable_output.img" }) }
    }

    fun setWriteStrategy(strategy: WriteStrategy) {
        _state.update { st ->
            val fs = if (strategy == WriteStrategy.ISOHYBRID_RAW_DD) {
                TargetFileSystem.ISOHYBRID_RAW
            } else if (st.selectedFs == TargetFileSystem.ISOHYBRID_RAW) {
                TargetFileSystem.FAT32
            } else {
                st.selectedFs
            }
            st.copy(selectedStrategy = strategy, selectedFs = fs)
        }
    }

    fun setPartitionScheme(scheme: PartitionScheme) {
        _state.update { it.copy(selectedScheme = scheme) }
    }

    fun setTargetFileSystem(fs: TargetFileSystem) {
        _state.update { st ->
            val strategy = if (fs == TargetFileSystem.ISOHYBRID_RAW) {
                WriteStrategy.ISOHYBRID_RAW_DD
            } else {
                WriteStrategy.FILE_COPY_MBR_GPT
            }
            st.copy(selectedFs = fs, selectedStrategy = strategy)
        }
    }

    fun setVolumeLabel(label: String) {
        _state.update { it.copy(volumeLabel = label.take(16)) }
    }

    fun setVerifyAfterWrite(verify: Boolean) {
        _state.update { it.copy(verifyAfterWrite = verify) }
    }

    fun setRecoveryFilter(cat: RecoverCategory) {
        _state.update { it.copy(recoveryCategoryFilter = cat) }
    }

    fun setDestructiveFormatOptions(scheme: PartitionScheme, fs: TargetFileSystem) {
        _state.update { it.copy(destructiveFormatScheme = scheme, destructiveFormatFs = fs) }
    }

    fun applyGuidePreset(profile: com.example.imager.data.OfficialOsGuideProfile) {
        _state.update {
            it.copy(
                activeTab = ImagerTab.WRITE,
                selectedStrategy = profile.recommendedStrategy,
                selectedScheme = profile.recommendedScheme,
                selectedFs = profile.recommendedFs
            )
        }
        addLog("Applied official preset for ${profile.family.title}: ${profile.recommendedStrategy.label} / ${profile.recommendedScheme.shortLabel} / ${profile.recommendedFs.label}", ImagerLogKind.INFO)
    }

    // ---- USB Scanning & Permissions ----

    fun scanUsbDrives(requestPermissionIfNeeded: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val drives = UsbMassStorageEngine.scanMassStorageDevices(getApplication())
            _state.update { st ->
                val currentKey = st.selectedDriveKey?.takeIf { k -> drives.any { it.deviceKey == k } }
                    ?: drives.firstOrNull()?.deviceKey
                st.copy(attachedDrives = drives, selectedDriveKey = currentKey)
            }
            if (drives.isEmpty()) {
                addLog("No USB OTG Mass Storage drive detected. Connect a flash drive via OTG adapter or use Local .IMG Output / Recovery mode.", ImagerLogKind.WARN)
            } else {
                val first = drives.first()
                addLog("Detected ${drives.size} USB Mass Storage drive(s): ${first.displayName} (${OsIsoAnalyzer.formatSize(first.totalBytes)})", ImagerLogKind.SUCCESS)
                if (requestPermissionIfNeeded && !first.hasPermission) {
                    UsbMassStorageEngine.requestPermission(getApplication(), first.usbDevice)
                }
            }
        }
    }

    fun requestUsbPermission(drive: UsbDriveInfo) {
        UsbMassStorageEngine.requestPermission(getApplication(), drive.usbDevice)
    }

    fun ejectSelectedUsb() {
        val drive = _state.value.selectedDrive ?: return
        viewModelScope.launch(Dispatchers.IO) {
            UsbMassStorageEngine.openBlockDevice(getApplication(), drive).fold(
                onSuccess = { scsi ->
                    scsi.use { it.eject() }
                    addLog("Safely ejected ${drive.displayName} (cache synchronized & unit stopped).", ImagerLogKind.SUCCESS)
                },
                onFailure = { err ->
                    addLog("Eject notice: ${UsbMassStorageEngine.formatHumanReadableError(err)}", ImagerLogKind.WARN)
                }
            )
        }
    }

    // ---- PaneVault Storage Loading & OS Image Analysis ----

    fun loadInitialFile(file: File) {
        if (!file.exists()) return
        loadSourceOsImage(file.name, file, null)
    }

    fun loadInitialUri(uri: Uri) {
        val name = queryUriDisplayName(uri)
        loadSourceOsImage(name, null, uri)
    }

    fun onPaneVaultNodePicked(mode: ImagerPickerMode, node: FileNode) {
        _state.update { it.copy(pickerMode = null) }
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
                    addLog("Staging ${node.name} from root storage…", ImagerLogKind.INFO)
                    localFile = stageRootNode(node).getOrElse { err ->
                        addLog("Root read failed: ${UsbMassStorageEngine.formatHumanReadableError(err)}", ImagerLogKind.ERROR)
                        return@launch
                    }
                    uri = null
                }
            }
            when (mode) {
                ImagerPickerMode.SOURCE_OS_IMAGE -> loadSourceOsImage(node.name, localFile, uri)
                ImagerPickerMode.DAMAGED_IMG_FOR_RECOVERY -> {
                    val resolved = withContext(Dispatchers.IO) {
                        OsIsoAnalyzer.resolveReadableFile(getApplication(), node.name, localFile, uri)
                    }
                    _state.update {
                        it.copy(
                            activeTab = ImagerTab.RECOVER,
                            damagedImgPath = resolved.absolutePath,
                            damagedImgName = node.name
                        )
                    }
                    addLog("Loaded image '${node.name}' (${OsIsoAnalyzer.formatSize(resolved.length())}) for read-only recovery scan.", ImagerLogKind.INFO)
                }
                ImagerPickerMode.RESCUE_OUTPUT_FOLDER -> Unit
            }
        }
    }

    private fun loadSourceOsImage(name: String, localFile: File?, uri: Uri?) {
        activeJob?.cancel()
        _state.update { it.copy(isBusy = true, busyTitle = "Inspecting OS Image ($name)…") }
        activeJob = viewModelScope.launch(Dispatchers.IO) {
            OsIsoAnalyzer.analyzeImage(getApplication(), name, localFile, uri).fold(
                onSuccess = { analysis ->
                    val suggestedLabel = analysis.volumeLabel.take(11).ifBlank { "IMAGER_OS" }
                    _state.update {
                        it.copy(
                            isBusy = false,
                            busyTitle = "",
                            sourceAnalysis = analysis,
                            selectedStrategy = analysis.recommendedStrategy,
                            selectedScheme = analysis.recommendedScheme,
                            selectedFs = analysis.recommendedFs,
                            volumeLabel = suggestedLabel
                        )
                    }
                    addLog(
                        "OS Detected: ${analysis.detectedEditionLabel} [${analysis.containerFormat}] · Recommended: ${analysis.recommendedStrategy.label} / ${analysis.recommendedScheme.shortLabel} / ${analysis.recommendedFs.label}",
                        ImagerLogKind.SUCCESS
                    )
                    analysis.compatibilityWarnings.forEach { w -> addLog("Compatibility note: $w", ImagerLogKind.WARN) }
                },
                onFailure = { err ->
                    addLog("OS image analysis failed: ${UsbMassStorageEngine.formatHumanReadableError(err)}", ImagerLogKind.ERROR)
                    _state.update { it.copy(isBusy = false, busyTitle = "") }
                }
            )
        }
    }

    // ---- Write Bootable OS Image ----

    fun requestStartWrite() {
        val st = _state.value
        if (st.sourceAnalysis == null) {
            addLog("Select an OS ISO or IMG file first.", ImagerLogKind.WARN)
            return
        }
        if (!st.useLocalOutputImg) {
            val drive = st.selectedDrive
            if (drive == null) {
                addLog("No USB OTG drive attached. Plug in a flash drive via OTG or toggle 'Output to Local .IMG' for offline creation.", ImagerLogKind.WARN)
                return
            }
            if (!drive.hasPermission) {
                requestUsbPermission(drive)
                return
            }
            if (drive.isHardwareWriteProtected) {
                addLog("Target USB drive is Hardware/Controller Write-Protected and cannot be flashed. Use Recover Files to salvage its data.", ImagerLogKind.ERROR)
                _state.update { it.copy(repairCannotUnlockFallback = true) }
                return
            }
        }
        _state.update { it.copy(showWriteConfirmDialog = true) }
    }

    fun dismissWriteConfirmDialog() {
        _state.update { it.copy(showWriteConfirmDialog = false) }
    }

    fun confirmExecuteWrite() {
        val st = _state.value
        val analysis = st.sourceAnalysis ?: return
        _state.update {
            it.copy(
                showWriteConfirmDialog = false,
                isBusy = true,
                busyTitle = "Writing ${analysis.detectedEditionLabel}…",
                progressFraction = 0f,
                speedMbps = 0f
            )
        }
        activeJob?.cancel()
        activeJob = viewModelScope.launch(Dispatchers.IO) {
            var openedDevice: BlockDeviceAccess? = null
            try {
                val cachedLocal = (analysis.localPath ?: analysis.resolvedCachePath)?.let { File(it) }?.takeIf { it.exists() && it.canRead() }
                val isoFile = OsIsoAnalyzer.resolveReadableFile(
                    getApplication(),
                    analysis.sourceName,
                    cachedLocal,
                    analysis.uri
                )
                openedDevice = if (st.useLocalOutputImg) {
                    val outDir = File(getApplication<Application>().filesDir, "DPF/Imager_Output").apply { mkdirs() }
                    val outFile = File(outDir, st.localOutputImgName)
                    val targetBytes = maxOf(analysis.sizeBytes + 64L * 1024L * 1024L, 128L * 1024L * 1024L)
                    java.io.RandomAccessFile(outFile, "rw").use { it.setLength(targetBytes) }
                    addLog("Targeting local bootable .IMG file: DPF/Imager_Output/${outFile.name}", ImagerLogKind.INFO)
                    FileBlockDevice(outFile, isReadOnly = false, deviceLabel = outFile.name)
                } else {
                    val drive = st.selectedDrive ?: error("Target USB drive disconnected.")
                    UsbMassStorageEngine.openBlockDevice(getApplication(), drive).getOrThrow()
                }

                val target = openedDevice
                if (st.selectedStrategy == WriteStrategy.ISOHYBRID_RAW_DD) {
                    DiskFormatEngine.writeIsoHybridRaw(
                        sourceFile = isoFile,
                        target = target,
                        verifyAfterWrite = st.verifyAfterWrite,
                        ctx = coroutineContext,
                        onProgress = { done, total, mbps ->
                            _state.update {
                                it.copy(
                                    progressFraction = (done.toFloat() / total.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f),
                                    progressBytesDone = done,
                                    progressBytesTotal = total,
                                    speedMbps = mbps
                                )
                            }
                        },
                        onLog = { m, k -> addLog(m, k) }
                    )
                } else {
                    DiskFormatEngine.writeFormattedOsDrive(
                        sourceFile = isoFile,
                        analysis = analysis,
                        target = target,
                        scheme = st.selectedScheme,
                        fs = st.selectedFs,
                        volumeLabel = st.volumeLabel,
                        ctx = coroutineContext,
                        onProgress = { done, total, mbps ->
                            _state.update {
                                it.copy(
                                    progressFraction = (done.toFloat() / total.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f),
                                    progressBytesDone = done,
                                    progressBytesTotal = total,
                                    speedMbps = mbps
                                )
                            }
                        },
                        onLog = { m, k -> addLog(m, k) }
                    )
                }
                _state.update { it.copy(isBusy = false, busyTitle = "", progressFraction = 1f) }
            } catch (_: CancellationException) {
                addLog("OS image write cancelled by user.", ImagerLogKind.WARN)
                _state.update { it.copy(isBusy = false, busyTitle = "") }
            } catch (err: Throwable) {
                val readable = UsbMassStorageEngine.formatHumanReadableError(err)
                addLog("Write failed: $readable", ImagerLogKind.ERROR)
                val wpBlocked = readable.contains("DATA PROTECT", ignoreCase = true) ||
                    readable.contains("write-protect", ignoreCase = true)
                _state.update {
                    it.copy(
                        isBusy = false,
                        busyTitle = "",
                        repairCannotUnlockFallback = it.repairCannotUnlockFallback || wpBlocked
                    )
                }
            } finally {
                runCatching { openedDevice?.close() }
            }
        }
    }

    // ---- USB Diagnostics, Safe Repair & Destructive Repair ----

    fun runDriveDiagnostics() {
        val drive = _state.value.selectedDrive
        if (drive == null) {
            addLog("Attach a USB OTG drive first to diagnose it.", ImagerLogKind.WARN)
            return
        }
        if (!drive.hasPermission) {
            requestUsbPermission(drive)
            return
        }
        activeJob?.cancel()
        _state.update { it.copy(isBusy = true, busyTitle = "Diagnosing ${drive.displayName}…", repairCannotUnlockFallback = false) }
        activeJob = viewModelScope.launch(Dispatchers.IO) {
            var dev: BlockDeviceAccess? = null
            try {
                dev = UsbMassStorageEngine.openBlockDevice(getApplication(), drive).getOrThrow()
                val report = DriveRepairEngine.diagnoseDrive(dev, coroutineContext) { m, k -> addLog(m, k) }
                _state.update {
                    it.copy(
                        isBusy = false,
                        busyTitle = "",
                        diagnosticReport = report,
                        repairCannotUnlockFallback = report.writeProtected
                    )
                }
            } catch (err: Throwable) {
                addLog("Diagnostic failed: ${UsbMassStorageEngine.formatHumanReadableError(err)}", ImagerLogKind.ERROR)
                _state.update { it.copy(isBusy = false, busyTitle = "") }
            } finally {
                runCatching { dev?.close() }
            }
        }
    }

    fun requestSafeRepair(action: SafeRepairAction) {
        _state.update { it.copy(pendingSafeRepair = action) }
    }

    fun dismissSafeRepairConfirm() {
        _state.update { it.copy(pendingSafeRepair = null) }
    }

    fun confirmSafeRepair() {
        val action = _state.value.pendingSafeRepair ?: return
        val drive = _state.value.selectedDrive
        _state.update { it.copy(pendingSafeRepair = null) }
        if (drive == null || !drive.hasPermission) {
            addLog("Connect and authorize a USB OTG drive before repairing.", ImagerLogKind.WARN)
            return
        }
        activeJob?.cancel()
        _state.update { it.copy(isBusy = true, busyTitle = action.label) }
        activeJob = viewModelScope.launch(Dispatchers.IO) {
            var dev: BlockDeviceAccess? = null
            try {
                dev = UsbMassStorageEngine.openBlockDevice(getApplication(), drive).getOrThrow()
                val ok = DriveRepairEngine.performSafeRepair(dev, action, _state.value.diagnosticReport) { m, k -> addLog(m, k) }
                val updatedReport = DriveRepairEngine.diagnoseDrive(dev, coroutineContext) { m, k -> addLog(m, k) }
                _state.update {
                    it.copy(
                        isBusy = false,
                        busyTitle = "",
                        diagnosticReport = updatedReport,
                        repairCannotUnlockFallback = !ok || updatedReport.writeProtected
                    )
                }
            } catch (err: Throwable) {
                addLog("Repair aborted: ${UsbMassStorageEngine.formatHumanReadableError(err)}", ImagerLogKind.ERROR)
                _state.update { it.copy(isBusy = false, busyTitle = "", repairCannotUnlockFallback = true) }
            } finally {
                runCatching { dev?.close() }
            }
        }
    }

    fun requestDestructiveRepair(action: DestructiveRepairAction) {
        _state.update { it.copy(pendingDestructiveRepair = action) }
    }

    fun dismissDestructiveRepairConfirm() {
        _state.update { it.copy(pendingDestructiveRepair = null) }
    }

    fun confirmDestructiveRepair() {
        val st = _state.value
        val action = st.pendingDestructiveRepair ?: return
        val drive = st.selectedDrive
        _state.update { it.copy(pendingDestructiveRepair = null) }
        if (drive == null || !drive.hasPermission) {
            addLog("Connect and authorize a USB OTG drive before destructive repair.", ImagerLogKind.WARN)
            return
        }
        activeJob?.cancel()
        _state.update { it.copy(isBusy = true, busyTitle = action.label, progressFraction = 0f) }
        activeJob = viewModelScope.launch(Dispatchers.IO) {
            var dev: BlockDeviceAccess? = null
            try {
                dev = UsbMassStorageEngine.openBlockDevice(getApplication(), drive).getOrThrow()
                val ok = DriveRepairEngine.performDestructiveRepair(
                    dev = dev,
                    action = action,
                    scheme = st.destructiveFormatScheme,
                    fs = st.destructiveFormatFs,
                    volumeLabel = st.volumeLabel,
                    ctx = coroutineContext,
                    onProgress = { done, total, mbps ->
                        _state.update {
                            it.copy(
                                progressFraction = (done.toFloat() / total.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f),
                                speedMbps = mbps
                            )
                        }
                    },
                    onLog = { m, k -> addLog(m, k) }
                )
                val report = DriveRepairEngine.diagnoseDrive(dev, coroutineContext) { m, k -> addLog(m, k) }
                _state.update {
                    it.copy(
                        isBusy = false,
                        busyTitle = "",
                        diagnosticReport = report,
                        repairCannotUnlockFallback = !ok || report.writeProtected
                    )
                }
            } catch (_: CancellationException) {
                addLog("Destructive repair cancelled.", ImagerLogKind.WARN)
                _state.update { it.copy(isBusy = false, busyTitle = "") }
            } catch (err: Throwable) {
                addLog("Destructive repair blocked: ${UsbMassStorageEngine.formatHumanReadableError(err)}", ImagerLogKind.ERROR)
                _state.update { it.copy(isBusy = false, busyTitle = "", repairCannotUnlockFallback = true) }
            } finally {
                runCatching { dev?.close() }
            }
        }
    }

    // ---- Read-Only File Recovery (Works on Write-Protected & Damaged Drives) ----

    fun scanDriveForFileRecovery() {
        val st = _state.value
        val drive = st.selectedDrive
        val damagedImg = st.damagedImgPath?.let { File(it) }?.takeIf { it.exists() }
        if (drive == null && damagedImg == null) {
            addLog("Attach a USB OTG drive OR load a damaged .img dump from PaneVault to scan.", ImagerLogKind.WARN)
            return
        }
        if (damagedImg == null && drive != null && !drive.hasPermission) {
            requestUsbPermission(drive)
            return
        }
        activeJob?.cancel()
        _state.update {
            it.copy(
                isBusy = true,
                busyTitle = "Scanning (Read-Only) for Recoverable Files…",
                progressFraction = 0f,
                recoveredFiles = emptyList()
            )
        }
        activeJob = viewModelScope.launch(Dispatchers.IO) {
            var dev: BlockDeviceAccess? = null
            try {
                dev = if (drive != null && damagedImg == null) {
                    UsbMassStorageEngine.openBlockDevice(getApplication(), drive).getOrThrow()
                } else {
                    FileBlockDevice(damagedImg!!, isReadOnly = true, deviceLabel = damagedImg.name)
                }
                val summary = DriveRecoveryEngine.scanRecoverableFiles(
                    dev = dev,
                    ctx = coroutineContext,
                    onProgress = { pct, msg ->
                        _state.update { it.copy(progressFraction = pct, busyTitle = msg, recoveryScannedPercent = pct) }
                    },
                    onLog = { m, k -> addLog(m, k) }
                )
                _state.update {
                    it.copy(
                        isBusy = false,
                        busyTitle = "",
                        recoveredFiles = summary.candidates,
                        recoveryLastBadSectors = summary.badSectorsSkipped,
                        progressFraction = 1f
                    )
                }
            } catch (_: CancellationException) {
                addLog("Recovery scan cancelled.", ImagerLogKind.WARN)
                _state.update { it.copy(isBusy = false, busyTitle = "") }
            } catch (err: Throwable) {
                addLog("Recovery scan error: ${UsbMassStorageEngine.formatHumanReadableError(err)}", ImagerLogKind.ERROR)
                _state.update { it.copy(isBusy = false, busyTitle = "") }
            } finally {
                runCatching { dev?.close() }
            }
        }
    }

    fun toggleRecoveredFileSelection(id: String) {
        _state.update { st ->
            st.copy(
                recoveredFiles = st.recoveredFiles.map { item ->
                    if (item.id == id) item.copy(selected = !item.selected) else item
                }
            )
        }
    }

    fun setAllRecoveredSelected(selected: Boolean) {
        _state.update { st ->
            st.copy(recoveredFiles = st.recoveredFiles.map { it.copy(selected = selected) })
        }
    }

    fun extractSelectedRecoveredFiles() {
        val st = _state.value
        val toExtract = st.recoveredFiles.filter { it.selected }
        if (toExtract.isEmpty()) {
            addLog("Select at least one recovered file to extract.", ImagerLogKind.WARN)
            return
        }
        val drive = st.selectedDrive
        val damagedImg = st.damagedImgPath?.let { File(it) }?.takeIf { it.exists() }
        if (drive == null && damagedImg == null) return

        activeJob?.cancel()
        _state.update { it.copy(isBusy = true, busyTitle = "Saving ${toExtract.size} files to PaneVault…", progressFraction = 0f) }
        activeJob = viewModelScope.launch(Dispatchers.IO) {
            var dev: BlockDeviceAccess? = null
            try {
                dev = if (drive != null && damagedImg == null) {
                    UsbMassStorageEngine.openBlockDevice(getApplication(), drive).getOrThrow()
                } else {
                    FileBlockDevice(damagedImg!!, isReadOnly = true, deviceLabel = damagedImg.name)
                }
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val destDir = File(getApplication<Application>().filesDir, "DPF/Imager_Recovery/$stamp")
                val count = DriveRecoveryEngine.extractRecoveredFiles(
                    dev = dev,
                    files = toExtract,
                    destDir = destDir,
                    ctx = coroutineContext,
                    onProgress = { idx, total, name ->
                        _state.update {
                            it.copy(
                                progressFraction = idx.toFloat() / total.coerceAtLeast(1).toFloat(),
                                busyTitle = "Saving $name ($idx/$total)…"
                            )
                        }
                    },
                    onLog = { m, k -> addLog(m, k) }
                )
                addLog("Recovered $count file(s) saved inside PaneVault -> DPF/Imager_Recovery/$stamp", ImagerLogKind.SUCCESS)
                _state.update {
                    it.copy(
                        isBusy = false,
                        busyTitle = "",
                        progressFraction = 1f,
                        lastExtractedDir = destDir.absolutePath,
                        lastExtractedCount = count
                    )
                }
            } catch (err: Throwable) {
                addLog("Extraction error: ${UsbMassStorageEngine.formatHumanReadableError(err)}", ImagerLogKind.ERROR)
                _state.update { it.copy(isBusy = false, busyTitle = "") }
            } finally {
                runCatching { dev?.close() }
            }
        }
    }

    fun cloneRescueDiskImage() {
        val st = _state.value
        val drive = st.selectedDrive
        if (drive == null) {
            addLog("Connect a USB OTG drive to create a sector-by-sector rescue .img clone.", ImagerLogKind.WARN)
            return
        }
        if (!drive.hasPermission) {
            requestUsbPermission(drive)
            return
        }
        activeJob?.cancel()
        _state.update { it.copy(isBusy = true, busyTitle = "Creating Read-Only Sector Rescue .IMG…", progressFraction = 0f) }
        activeJob = viewModelScope.launch(Dispatchers.IO) {
            var dev: BlockDeviceAccess? = null
            try {
                dev = UsbMassStorageEngine.openBlockDevice(getApplication(), drive).getOrThrow()
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val outImg = File(getApplication<Application>().filesDir, "DPF/Imager_Recovery/Rescue_$stamp.img")
                val bad = DriveRecoveryEngine.cloneRescueImage(
                    dev = dev,
                    outputImgFile = outImg,
                    ctx = coroutineContext,
                    onProgress = { done, total, badCount ->
                        _state.update {
                            it.copy(
                                progressFraction = (done.toFloat() / total.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f),
                                recoveryLastBadSectors = badCount
                            )
                        }
                    },
                    onLog = { m, k -> addLog(m, k) }
                )
                _state.update {
                    it.copy(
                        isBusy = false,
                        busyTitle = "",
                        recoveryLastBadSectors = bad,
                        damagedImgPath = outImg.absolutePath,
                        damagedImgName = outImg.name
                    )
                }
            } catch (err: Throwable) {
                addLog("Rescue clone failed: ${UsbMassStorageEngine.formatHumanReadableError(err)}", ImagerLogKind.ERROR)
                _state.update { it.copy(isBusy = false, busyTitle = "") }
            } finally {
                runCatching { dev?.close() }
            }
        }
    }

    fun cancelActiveOperation() {
        activeJob?.cancel()
        _state.update { it.copy(isBusy = false, busyTitle = "") }
    }

    // ---- PaneVault Storage Picker Helpers ----

    suspend fun loadPaneVaultPickerRoots(): ImagerPickerData = withContext(Dispatchers.IO) {
        val prefs = runCatching { prefsRepo.preferencesFlow.first() }.getOrNull()
        val safBookmarks = prefs?.safBookmarks.orEmpty()
        val rootEnabled = prefs?.rootModeEnabled == true
        val showHidden = prefs?.showHiddenFiles ?: true
        val baseLocations = paneVaultRepo.buildStorageLocations(safBookmarks, rootEnabled)
        val result = mutableListOf<StorageLocation>()
        val seen = HashSet<String>()

        val downloadsDir = runCatching { Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) }.getOrNull()
        if (downloadsDir != null && downloadsDir.exists() && seen.add("${BackendType.LOCAL}:${downloadsDir.absolutePath}")) {
            result.add(
                StorageLocation(
                    id = "dl",
                    label = "Downloads",
                    subtitle = downloadsDir.absolutePath,
                    path = downloadsDir.absolutePath,
                    backend = BackendType.LOCAL
                )
            )
        }
        val rescueDir = File(getApplication<Application>().filesDir, "DPF/Imager_Recovery").apply { mkdirs() }
        if (seen.add("${BackendType.LOCAL}:${rescueDir.absolutePath}")) {
            result.add(
                StorageLocation(
                    id = "imager_rescue",
                    label = "Imager Recovery",
                    subtitle = "DPF/Imager_Recovery",
                    path = rescueDir.absolutePath,
                    backend = BackendType.LOCAL
                )
            )
        }
        baseLocations.forEach { loc ->
            if (seen.add("${loc.backend}:${loc.path}")) result.add(loc)
        }
        runCatching { bookmarksRepo.loadBookmarks() }.getOrDefault(emptyList()).forEach { bm ->
            val uri = bm.uriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
            if (seen.add("${bm.backend}:${bm.path}")) {
                result.add(
                    StorageLocation(
                        id = "bm:${bm.id}",
                        label = bm.label,
                        subtitle = bm.path,
                        path = bm.path,
                        uri = uri,
                        backend = bm.backend
                    )
                )
            }
        }
        ImagerPickerData(result, showHidden, rootEnabled)
    }

    suspend fun listPaneVaultDirectory(
        path: String,
        uri: Uri?,
        backend: BackendType,
        rootEnabled: Boolean
    ): Result<List<FileNode>> = paneVaultRepo.listDirectory(path, uri, backend, rootEnabled)

    private suspend fun stageRootNode(node: FileNode): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val cacheDir = File(getApplication<Application>().cacheDir, "imager_root_stage").apply { mkdirs() }
            val outFile = File(cacheDir, node.name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "image.iso" })
            val res = rootShell.execRoot("cp -f ${rootShell.escapeArg(node.path)} ${rootShell.escapeArg(outFile.absolutePath)} && chmod 644 ${rootShell.escapeArg(outFile.absolutePath)}")
            if (!res.isSuccess || !outFile.exists()) error(res.stderr.ifBlank { "Failed staging root file" })
            outFile
        }
    }

    private fun queryUriDisplayName(uri: Uri): String {
        val resolver = getApplication<Application>().contentResolver
        runCatching {
            resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) return c.getString(0).orEmpty()
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "image.iso"
    }

    fun addLog(message: String, kind: ImagerLogKind) {
        val line = ImagerLogLine(logSeq.incrementAndGet(), LocalTime.now().format(timeFmt), message, kind)
        _state.update { it.copy(logs = (it.logs + line).takeLast(500)) }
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
