package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.BackendType
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.FileSystemRepository
import com.example.data.OperatingModeManager
import com.example.data.PaneId
import com.example.data.PaneState
import com.example.data.PaneVaultMode
import com.example.data.TransferPlan
import com.example.data.archive.ArchiveEngine
import com.example.data.ebook.AnnotationEngine
import com.example.data.ebook.LibraryEngine
import com.example.data.ebook.ReadingEngine
import com.example.data.ebook.SyncEngine
import com.example.data.ops.FileEngineSafety
import com.example.data.ops.OverwriteStrategy
import com.example.data.ops.TransactionItemRecord
import com.example.data.ops.TransactionItemStatus
import com.example.data.ops.TransactionJournalRepository
import com.example.data.ops.TransactionKind
import com.example.data.ops.TransactionPhase
import com.example.data.ops.TransactionRecord
import com.example.data.ops.TransactionalFileEngine
import com.example.data.remote.RemoteCredentialVault
import com.example.data.remote.VaultKeyProvider
import com.example.data.remote.VaultStatus
import com.example.imager.data.BlockDeviceAccess
import com.example.imager.data.DiskFormatEngine
import com.example.imager.data.DriveHealthStatus
import com.example.imager.data.DriveRecoveryEngine
import com.example.imager.data.DriveRepairEngine
import com.example.imager.data.FileBlockDevice
import com.example.imager.data.PartitionScheme
import com.example.imager.data.TargetFileSystem
import com.example.imager.data.UsbMassStorageEngine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase2ReliabilityAndSecurityTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    // -------------------------------------------------------------------------
    // Phase 1 & 2: Full-stream SHA-256 verification above old 50 MB cutoff
    // -------------------------------------------------------------------------

    @Test
    fun fullStreamSha256ComputesBeyond50MbWithoutTruncation() {
        val totalSize = 55L * 1024L * 1024L // Exceeds former 50 MB cap
        val chunk = ByteArray(1024 * 1024) { idx -> ((idx * 17) and 0xFF).toByte() }
        val expectedDigest = MessageDigest.getInstance("SHA-256")
        repeat(55) { expectedDigest.update(chunk) }
        val expectedHex = expectedDigest.digest().joinToString("") { "%02x".format(it) }

        val syntheticStream = object : InputStream() {
            private var remaining = totalSize
            private var posInChunk = 0
            override fun read(): Int {
                val b = ByteArray(1)
                return if (read(b, 0, 1) <= 0) -1 else (b[0].toInt() and 0xFF)
            }
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (remaining <= 0L) return -1
                val take = minOf(len.toLong(), remaining, (chunk.size - posInChunk).toLong()).toInt()
                System.arraycopy(chunk, posInChunk, b, off, take)
                posInChunk = (posInChunk + take) % chunk.size
                remaining -= take
                return take
            }
        }

        val (summary, hexLen, _) = FileSystemRepository.computeStreamDigestsWithSample(syntheticStream, 128)
        assertEquals(totalSize, summary.totalBytes)
        assertEquals(128, hexLen)
        assertEquals(expectedHex, summary.sha256Hex)
    }

    // -------------------------------------------------------------------------
    // Phase 1: Workstation fail-closed gating
    // -------------------------------------------------------------------------

    @Test
    fun workstationAccessGateFailsClosedOnNullAndNonWorkstationModes() {
        assertFalse(OperatingModeManager.shouldPermitToolAccess(null) { it.allowsValhallaHall() })
        assertFalse(OperatingModeManager.shouldPermitToolAccess(PaneVaultMode.EVERYDAY) { it.allowsValhallaHall() })
        assertFalse(OperatingModeManager.shouldPermitToolAccess(PaneVaultMode.POWER_USER) { it.allowsSpFlashTool() })
        assertFalse(OperatingModeManager.shouldPermitToolAccess(PaneVaultMode.POWER_USER) { it.allowsImager() })
        assertTrue(OperatingModeManager.shouldPermitToolAccess(PaneVaultMode.WORKSTATION) { it.allowsValhallaHall() })
        assertTrue(OperatingModeManager.shouldPermitToolAccess(PaneVaultMode.WORKSTATION) { it.allowsSpFlashTool() })
        assertTrue(OperatingModeManager.shouldPermitToolAccess(PaneVaultMode.WORKSTATION) { it.allowsImager() })
    }

    // -------------------------------------------------------------------------
    // Phase 1 & 2: Transaction journal & transactional file ops under interruption
    // -------------------------------------------------------------------------

    @Test
    fun transactionJournalRecoversFromInterruptedWriteAndCorruptPrimaryViaBackup() = runTest {
        val journalDir = File(tempFolder.root, "journal_store").apply { mkdirs() }
        val repo1 = TransactionJournalRepository(journalDir)

        val tx1 = TransactionRecord(
            id = "tx-001",
            kind = TransactionKind.COPY,
            strategy = OverwriteStrategy.SAFE_OVERWRITE,
            title = "Copy important.bin",
            sourceRootPath = tempFolder.root.absolutePath,
            destRootPath = tempFolder.root.absolutePath,
            destBackend = BackendType.LOCAL,
            phase = TransactionPhase.PREPARED,
            totalBytesExpected = 1024L,
            items = listOf(
                TransactionItemRecord(
                    index = 0,
                    sourcePath = "/src/a.bin",
                    sourceName = "a.bin",
                    sourceBackend = BackendType.LOCAL,
                    destPath = "/dst/a.bin",
                    destBackend = BackendType.LOCAL,
                    expectedBytes = 1024L
                )
            )
        )
        repo1.recordPrepared(tx1)
        // Second write populates verified .bak of tx-001 before writing RUNNING state
        repo1.updatePhase("tx-001", TransactionPhase.RUNNING, "In flight", bytesCompleted = 512L)
        repo1.updatePhase("tx-001", TransactionPhase.VERIFYING, "Verifying hash", bytesCompleted = 1024L)

        // Simulate abrupt power loss corrupting primary journal file
        val primaryFile = File(journalDir, "panevault_tx_journal.json")
        primaryFile.writeText("{corrupt_truncated_json", Charsets.UTF_8)

        val repo2 = TransactionJournalRepository(journalDir)
        assertTrue(repo2.recoveredFromBackupOnLastLoad)
        val recovered = repo2.getRecord("tx-001")
        assertNotNull(recovered)
        assertEquals(TransactionPhase.INTERRUPTED, recovered?.phase)
        assertTrue(recovered?.diagnosticMessage?.contains("Resume or Roll Back") == true)
    }

    @Test
    fun transactionalEngineExecutesVerifiedCopyAndRollsBackSafeOverwrite() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = FileSystemRepository(app, com.example.data.RootShellManager())
        val journalDir = File(tempFolder.root, "tx_engine_journal").apply { mkdirs() }
        val journal = TransactionJournalRepository(journalDir)
        val engine = TransactionalFileEngine(app, repo, journal)

        val srcDir = File(tempFolder.root, "src").apply { mkdirs() }
        val dstDir = File(tempFolder.root, "dst").apply { mkdirs() }
        val srcFile = File(srcDir, "payload.bin").apply { writeBytes("NEW_VERSION_DATA".toByteArray()) }
        val existingDst = File(dstDir, "payload.bin").apply { writeBytes("ORIGINAL_IMPORTANT_DATA".toByteArray()) }

        val srcNode = FileNode(
            id = srcFile.absolutePath,
            name = srcFile.name,
            path = srcFile.absolutePath,
            isDirectory = false,
            sizeBytes = srcFile.length(),
            lastModifiedMillis = srcFile.lastModified(),
            mimeType = "application/octet-stream",
            extension = "bin",
            category = FileClassifier.classifyExtension("bin"),
            backend = BackendType.LOCAL
        )
        val destPane = PaneState(
            id = PaneId.RIGHT,
            currentPath = dstDir.absolutePath,
            currentLabel = "dst",
            backend = BackendType.LOCAL
        )

        val summary = engine.executeTransfer(
            sources = listOf(srcNode),
            destPane = destPane,
            move = false,
            strategy = OverwriteStrategy.SAFE_OVERWRITE,
            rootEnabled = false,
            plan = TransferPlan(1, srcFile.length())
        )
        assertEquals(TransactionPhase.COMPLETED, summary.phase)
        assertEquals("NEW_VERSION_DATA", existingDst.readText())

        // Roll back SAFE_OVERWRITE restores exact pre-existing destination content
        val rollback = engine.rollbackTransaction(summary.transactionId)
        assertTrue(rollback.isSuccess)
        assertEquals("ORIGINAL_IMPORTANT_DATA", existingDst.readText())
        assertEquals(TransactionPhase.ROLLED_BACK, journal.getRecord(summary.transactionId)?.phase)
    }

    // -------------------------------------------------------------------------
    // Phase 1 & 2: Malicious archives (Zip-Slip & SyncEngine DoS / tampering)
    // -------------------------------------------------------------------------

    @Test
    fun archiveExtractionBlocksZipSlipAndNullBytePayloads() {
        val dir = File(tempFolder.root, "zipslip_test").apply { mkdirs() }
        val dest = File(dir, "extracted").apply { mkdirs() }
        val escapedMarker = File(dir, "escaped_secret.txt")

        val traversalNames = listOf(
            "../../escaped_secret.txt",
            "..\\..\\escaped_secret.txt",
            "C:\\escaped_secret.txt",
            "good\u0000evil.txt"
        )

        for (badName in traversalNames) {
            val badZip = File(dir, "mal_${badName.hashCode()}.zip")
            ZipOutputStream(FileOutputStream(badZip)).use { zos ->
                zos.putNextEntry(ZipEntry(badName))
                zos.write("pwned".toByteArray())
                zos.closeEntry()
            }
            var rejected = false
            try {
                ArchiveEngine.extract(badZip, dest)
            } catch (_: SecurityException) {
                rejected = true
            }
            assertTrue("Expected SecurityException for $badName", rejected)
            assertFalse(escapedMarker.exists())
        }
    }

    @Test
    fun syncEngineBackupRestoreRejectsTraversalTamperingMissingAndOversizedEntries() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val lib = LibraryEngine(app)
        val reading = ReadingEngine(app)
        val ann = AnnotationEngine(app)
        val sync = SyncEngine(app, lib, reading, ann)

        // 1. Valid round-trip backup & restore succeeds
        val backupDir = File(tempFolder.root, "book_backups").apply { mkdirs() }
        val validZip = sync.createBackupZip(backupDir).getOrThrow()
        val okRestore = sync.restoreFromBackupZip(validZip, merge = true)
        assertTrue(okRestore.isSuccess)

        // 2. Rejects tampered payload checksum mismatch
        val tamperedZip = File(backupDir, "tampered.pvbooks.zip")
        val settingsBytes = "{\"theme\":\"DARK\"}".toByteArray()
        val wrongHash = "0".repeat(64)
        val badManifest = """{"schemaVersion":2,"checksums":{"settings.json":"$wrongHash"}}""".toByteArray()
        ZipOutputStream(FileOutputStream(tamperedZip)).use { zos ->
            zos.putNextEntry(ZipEntry("manifest.json")); zos.write(badManifest); zos.closeEntry()
            zos.putNextEntry(ZipEntry("settings.json")); zos.write(settingsBytes); zos.closeEntry()
        }
        val tamperedRes = sync.restoreFromBackupZip(tamperedZip)
        assertTrue(tamperedRes.isFailure)
        assertTrue(tamperedRes.exceptionOrNull() is SecurityException)

        // 3. Rejects missing entry referenced in manifest checksums
        val incompleteZip = File(backupDir, "incomplete.pvbooks.zip")
        ZipOutputStream(FileOutputStream(incompleteZip)).use { zos ->
            zos.putNextEntry(ZipEntry("manifest.json")); zos.write(badManifest); zos.closeEntry()
        }
        assertTrue(sync.restoreFromBackupZip(incompleteZip).isFailure)

        // 4. Rejects traversal entry in backup archive
        val traversalZip = File(backupDir, "traversal.pvbooks.zip")
        ZipOutputStream(FileOutputStream(traversalZip)).use { zos ->
            zos.putNextEntry(ZipEntry("../evil.json")); zos.write("{}".toByteArray()); zos.closeEntry()
        }
        val travRes = sync.restoreFromBackupZip(traversalZip)
        assertTrue(travRes.isFailure)
        assertTrue(travRes.exceptionOrNull() is SecurityException)

        // 5. Rejects decompression bomb exceeding MAX_BACKUP_ENTRY_BYTES while streaming
        val bombZip = File(backupDir, "bomb.pvbooks.zip")
        ZipOutputStream(FileOutputStream(bombZip)).use { zos ->
            zos.putNextEntry(ZipEntry("annotations.json"))
            val chunk = ByteArray(1024 * 1024) { 'A'.code.toByte() }
            repeat(18) { zos.write(chunk) } // 18 MB > 16 MB limit
            zos.closeEntry()
        }
        val bombRes = sync.restoreFromBackupZip(bombZip)
        assertTrue(bombRes.isFailure)
        assertTrue(bombRes.exceptionOrNull() is SecurityException)
    }

    // -------------------------------------------------------------------------
    // Phase 1 & 2: Remote credential vault persistence & recovery
    // -------------------------------------------------------------------------

    @Test
    fun remoteCredentialVaultPersistsRecoversFromBackupAndQuarantinesInvalidKey() {
        val vaultDir = File(tempFolder.root, "vault_test").apply { mkdirs() }
        val vaultFile = File(vaultDir, "remote_credentials.enc")
        val keyA: SecretKey = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")
        val keyB: SecretKey = SecretKeySpec(ByteArray(32) { (it + 99).toByte() }, "AES")

        val providerA = object : VaultKeyProvider {
            override fun getOrCreateKey(): SecretKey = keyA
        }

        // Save 2 persisted entries (creates primary + .bak on 2nd write) and 1 session-only secret
        val vault1 = RemoteCredentialVault(vaultFile, providerA)
        vault1.saveSecret("srv1", "alpha-token", persistToVault = true)
        vault1.saveSecret("srv2", "beta-token", persistToVault = true)
        vault1.setSessionOnlySecret("ephemeral", "ram-only")
        assertTrue(vault1.isPersistedOnDisk("srv1"))
        assertFalse(vault1.isPersistedOnDisk("ephemeral"))

        // Reload fresh instance restores persisted secrets but never session-only ones
        val vault2 = RemoteCredentialVault(vaultFile, providerA)
        assertEquals("alpha-token", vault2.getSecret("srv1"))
        assertEquals("beta-token", vault2.getSecret("srv2"))
        assertEquals("", vault2.getSecret("ephemeral"))
        assertEquals(VaultStatus.HEALTHY, vault2.getHealth().status)

        // Corrupt primary ciphertext -> recovers automatically from .bak
        vaultFile.writeText("!!!corrupted-base64!!!", Charsets.UTF_8)
        val vault3 = RemoteCredentialVault(vaultFile, providerA)
        assertEquals("alpha-token", vault3.getSecret("srv1"))
        assertEquals(VaultStatus.RECOVERED_FROM_BACKUP, vault3.getHealth().status)
        assertTrue(vault3.listQuarantinedBackups().isNotEmpty())

        // Key rotation/invalidation -> quarantines ciphertext cleanly instead of silent data wipe
        val providerB = object : VaultKeyProvider {
            override fun getOrCreateKey(): SecretKey = keyB
        }
        val vaultWrongKey = RemoteCredentialVault(vaultFile, providerB)
        assertEquals("", vaultWrongKey.getSecret("srv1"))
        val health = vaultWrongKey.getHealth()
        assertEquals(VaultStatus.DECRYPT_FAILED_QUARANTINED, health.status)
        assertNotNull(health.quarantinedBackupFile)
        assertTrue(health.quarantinedBackupFile!!.exists())

        // Null keystore keeps session secrets in RAM only without modifying disk
        val nullProvider = object : VaultKeyProvider {
            override fun getOrCreateKey(): SecretKey? = null
        }
        val vaultNoKey = RemoteCredentialVault(File(vaultDir, "nokey.enc"), nullProvider)
        vaultNoKey.saveSecret("mem", "temp-pass", persistToVault = true)
        assertEquals("temp-pass", vaultNoKey.getSecret("mem"))
        assertFalse(vaultNoKey.isPersistedOnDisk("mem"))
        assertEquals(VaultStatus.KEYSTORE_UNAVAILABLE_SESSION_ONLY, vaultNoKey.getHealth().status)
    }

    // -------------------------------------------------------------------------
    // Phase 2: USB disconnection & recovery robustness in Imager
    // -------------------------------------------------------------------------

    @Test
    fun imagerDetectsMidWriteUsbDisconnectAndSupportsRecoveryThroughBadSectors() {
        val dir = File(tempFolder.root, "imager_disconnect").apply { mkdirs() }
        val imgSrc = File(dir, "bootable_test.iso").apply {
            writeBytes(ByteArray(6 * 512) { 0x3C })
        }
        val usbImg = File(dir, "usb_backing.img").apply {
            writeBytes(ByteArray(64 * 512))
        }

        // 1. Mid-write USB disconnect on writeSectors()
        FileBlockDevice(usbImg, isReadOnly = false).use { realDev ->
            val disconnectingDev = object : BlockDeviceAccess by realDev {
                private var writesSeen = 0
                override fun writeSectors(lba: Long, data: ByteArray) {
                    writesSeen++
                    if (writesSeen >= 1) {
                        throw IOException("USB Bulk OUT data write stall at offset 512")
                    }
                    realDev.writeSectors(lba, data)
                }
            }

            var caught: Throwable? = null
            try {
                DiskFormatEngine.writeIsoHybridRaw(
                    sourceFile = imgSrc,
                    target = disconnectingDev,
                    verifyAfterWrite = true,
                    onProgress = { _, _, _ -> },
                    onLog = { _, _ -> }
                )
            } catch (t: Throwable) {
                caught = t
            }
            assertNotNull(caught)
            val humanMsg = UsbMassStorageEngine.formatHumanReadableError(caught)
            assertTrue(humanMsg.contains("USB OTG transfer stalled"))
        }

        // 2. Write-protected + multi-bad-sector drive skips unreadable sectors and salvages PNG
        val raw = ByteArray(2 * 1024 * 1024)
        val pngPayload = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        ) + ByteArray(64) { 0x01 } + byteArrayOf(
            0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44,
            0xAE.toByte(), 0x42, 0x60, 0x82.toByte()
        )
        System.arraycopy(pngPayload, 0, raw, 120 * 512, pngPayload.size)
        usbImg.writeBytes(raw)

        FileBlockDevice(
            file = usbImg,
            isReadOnly = true,
            simulatedBadSectors = setOf(0L, 40L, 41L, 80L)
        ).use { damagedRo ->
            val diag = DriveRepairEngine.diagnoseDrive(damagedRo) { _, _ -> }
            assertEquals(DriveHealthStatus.HARDWARE_WRITE_PROTECTED, diag.healthStatus)

            val scan = DriveRecoveryEngine.scanRecoverableFiles(
                dev = damagedRo,
                onProgress = { _, _ -> },
                onLog = { _, _ -> }
            )
            assertTrue(scan.badSectorsSkipped >= 4)
            assertTrue(scan.candidates.any { it.extension == "png" })

            val outDir = File(dir, "salvaged")
            val extracted = DriveRecoveryEngine.extractRecoveredFiles(
                dev = damagedRo,
                files = scan.candidates,
                destDir = outDir,
                onProgress = { _, _, _ -> },
                onLog = { _, _ -> }
            )
            val rescued = outDir.listFiles()?.firstOrNull { it.extension == "png" }
            assertNotNull(rescued)
            assertTrue(rescued!!.length() >= pngPayload.size.toLong())
        }
    }
}
