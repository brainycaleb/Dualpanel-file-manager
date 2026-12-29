package com.example.viewmodel.subsystem

import android.content.Context
import com.example.data.FileSystemRepository
import com.example.data.PaneState
import com.example.data.TransferPlan
import com.example.data.ops.OverwriteStrategy
import com.example.data.ops.TransactionExecutionSummary
import com.example.data.ops.TransactionJournalRepository
import com.example.data.ops.TransactionalFileEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface IFileTransferSubsystem {
    suspend fun executeTransferPlan(
        sources: List<com.example.data.FileNode>,
        destPane: PaneState,
        move: Boolean,
        strategy: OverwriteStrategy,
        rootEnabled: Boolean,
        plan: TransferPlan
    ): Result<TransactionExecutionSummary>
}

class FileTransferSubsystem(
    private val context: Context,
    private val repository: FileSystemRepository,
    private val journal: TransactionJournalRepository
) : IFileTransferSubsystem {
    private val engine = TransactionalFileEngine(context, repository, journal)

    override suspend fun executeTransferPlan(
        sources: List<com.example.data.FileNode>,
        destPane: PaneState,
        move: Boolean,
        strategy: OverwriteStrategy,
        rootEnabled: Boolean,
        plan: TransferPlan
    ): Result<TransactionExecutionSummary> = withContext(Dispatchers.IO) {
        runCatching {
            engine.executeTransfer(
                sources = sources,
                destPane = destPane,
                move = move,
                strategy = strategy,
                rootEnabled = rootEnabled,
                plan = plan
            )
        }
    }
}
