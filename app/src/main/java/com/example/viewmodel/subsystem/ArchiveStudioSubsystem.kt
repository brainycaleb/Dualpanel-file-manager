package com.example.viewmodel.subsystem

import com.example.data.archive.ArchiveEngine
import com.example.data.archive.ArchiveIntegrityReport
import com.example.data.archive.ArchiveRepairEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

interface IArchiveStudioSubsystem {
    suspend fun verifyArchive(file: File, password: String = ""): Result<ArchiveIntegrityReport>
    suspend fun extractArchive(file: File, destDir: File, password: String = ""): Result<Int>
}

class ArchiveStudioSubsystem : IArchiveStudioSubsystem {
    override suspend fun verifyArchive(file: File, password: String): Result<ArchiveIntegrityReport> = withContext(Dispatchers.IO) {
        runCatching {
            ArchiveRepairEngine.verifyIntegrity(file, password)
        }
    }

    override suspend fun extractArchive(file: File, destDir: File, password: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            ArchiveEngine.extract(file, destDir, password = password)
        }
    }
}
