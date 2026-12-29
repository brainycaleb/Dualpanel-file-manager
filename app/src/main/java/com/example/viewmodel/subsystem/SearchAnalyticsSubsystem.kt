package com.example.viewmodel.subsystem

import android.content.Context
import com.example.data.BackendType
import com.example.data.DuplicateFinderEngine
import com.example.data.DuplicateScanReport
import com.example.data.FileSystemRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

interface ISearchAnalyticsSubsystem {
    suspend fun scanDuplicates(context: Context, repository: FileSystemRepository, rootDir: File): Result<DuplicateScanReport>
}

class SearchAnalyticsSubsystem : ISearchAnalyticsSubsystem {
    override suspend fun scanDuplicates(context: Context, repository: FileSystemRepository, rootDir: File): Result<DuplicateScanReport> = withContext(Dispatchers.IO) {
        runCatching {
            val res = DuplicateFinderEngine.scanForDuplicates(
                context = context,
                repository = repository,
                rootPath = rootDir.absolutePath,
                rootUri = null,
                backend = BackendType.LOCAL,
                rootLabel = rootDir.name.ifBlank { rootDir.absolutePath },
                onProgress = {}
            )
            res.getOrThrow()
        }
    }
}
