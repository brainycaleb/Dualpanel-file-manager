package com.example.data.ops

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

enum class OperationJobStatus {
    QUEUED,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

@Immutable
data class OperationJobItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val kind: String,
    val detail: String = "Preparing…",
    val status: OperationJobStatus = OperationJobStatus.RUNNING,
    val progressFraction: Float = 0f,
    val isIndeterminate: Boolean = true,
    val canPause: Boolean = true,
    val canCancel: Boolean = true,
    val startedAtMillis: Long = System.currentTimeMillis(),
    val finishedAtMillis: Long? = null,
    val errorMessage: String? = null
) {
    val isActive: Boolean
        get() = status == OperationJobStatus.QUEUED ||
            status == OperationJobStatus.RUNNING ||
            status == OperationJobStatus.PAUSED
}

/**
 * Coordinates active and recent file/archive/remote/trash jobs across the UI and
 * the optional foreground dataSync service. Supports per-job pause/resume and cancel callbacks.
 */
object OperationQueueManager {
    private const val MAX_RETAINED_JOBS = 40

    private val _jobs = MutableStateFlow<List<OperationJobItem>>(emptyList())
    val jobs: StateFlow<List<OperationJobItem>> = _jobs.asStateFlow()

    private val pauseFlags = ConcurrentHashMap<String, AtomicBoolean>()
    private val cancelCallbacks = ConcurrentHashMap<String, () -> Unit>()
    private val pauseCallbacks = ConcurrentHashMap<String, (Boolean) -> Unit>()

    fun registerJob(
        title: String,
        kind: String,
        detail: String = "Preparing…",
        canPause: Boolean = true,
        canCancel: Boolean = true,
        onCancel: (() -> Unit)? = null,
        onPauseToggle: ((Boolean) -> Unit)? = null
    ): String {
        val id = UUID.randomUUID().toString()
        pauseFlags[id] = AtomicBoolean(false)
        if (onCancel != null) cancelCallbacks[id] = onCancel
        if (onPauseToggle != null) pauseCallbacks[id] = onPauseToggle
        val item = OperationJobItem(
            id = id,
            title = title,
            kind = kind,
            detail = detail,
            status = OperationJobStatus.RUNNING,
            canPause = canPause,
            canCancel = canCancel
        )
        _jobs.update { current ->
            (listOf(item) + current).take(MAX_RETAINED_JOBS)
        }
        OperationLog.info(kind, "Started: $title")
        return id
    }

    fun updateJob(
        id: String,
        detail: String? = null,
        progressFraction: Float? = null,
        isIndeterminate: Boolean? = null,
        status: OperationJobStatus? = null
    ) {
        _jobs.update { current ->
            current.map { job ->
                if (job.id != id) job
                else job.copy(
                    detail = detail ?: job.detail,
                    progressFraction = progressFraction?.coerceIn(0f, 1f) ?: job.progressFraction,
                    isIndeterminate = isIndeterminate ?: job.isIndeterminate,
                    status = status ?: job.status
                )
            }
        }
    }

    fun setPaused(id: String, paused: Boolean) {
        pauseFlags[id]?.set(paused)
        runCatching { pauseCallbacks[id]?.invoke(paused) }
        _jobs.update { current ->
            current.map { job ->
                if (job.id != id || !job.isActive) job
                else job.copy(
                    status = if (paused) OperationJobStatus.PAUSED else OperationJobStatus.RUNNING
                )
            }
        }
    }

    fun togglePause(id: String): Boolean {
        val current = _jobs.value.firstOrNull { it.id == id } ?: return false
        if (!current.canPause || !current.isActive) return false
        val nextPaused = current.status != OperationJobStatus.PAUSED
        setPaused(id, nextPaused)
        OperationLog.info(current.kind, if (nextPaused) "Paused: ${current.title}" else "Resumed: ${current.title}")
        return nextPaused
    }

    fun isPaused(id: String): Boolean = pauseFlags[id]?.get() == true

    fun cancelJob(id: String) {
        val job = _jobs.value.firstOrNull { it.id == id } ?: return
        if (!job.canCancel || !job.isActive) return
        runCatching { cancelCallbacks[id]?.invoke() }
        finishJob(id, OperationJobStatus.CANCELLED, detail = "Cancelled")
        OperationLog.warn(job.kind, "Cancelled: ${job.title}")
    }

    fun finishJob(
        id: String,
        status: OperationJobStatus,
        detail: String? = null,
        errorMessage: String? = null
    ) {
        val existing = _jobs.value.firstOrNull { it.id == id }
        pauseFlags.remove(id)
        cancelCallbacks.remove(id)
        pauseCallbacks.remove(id)
        _jobs.update { current ->
            current.map { job ->
                if (job.id != id) job
                else job.copy(
                    status = status,
                    detail = detail ?: job.detail,
                    progressFraction = if (status == OperationJobStatus.COMPLETED) 1f else job.progressFraction,
                    isIndeterminate = false,
                    finishedAtMillis = System.currentTimeMillis(),
                    errorMessage = errorMessage
                )
            }
        }
        if (existing != null) {
            when (status) {
                OperationJobStatus.COMPLETED -> OperationLog.info(existing.kind, "Completed: ${existing.title}", detail)
                OperationJobStatus.FAILED -> OperationLog.error(existing.kind, "Failed: ${existing.title}", detail = errorMessage ?: detail)
                else -> Unit
            }
        }
    }

    fun clearFinished() {
        _jobs.update { current -> current.filter { it.isActive } }
    }

    fun primaryActiveJob(): OperationJobItem? =
        _jobs.value.firstOrNull { it.status == OperationJobStatus.RUNNING }
            ?: _jobs.value.firstOrNull { it.status == OperationJobStatus.PAUSED }
            ?: _jobs.value.firstOrNull { it.status == OperationJobStatus.QUEUED }

    fun activeCount(): Int = _jobs.value.count { it.isActive }

    fun pauseAllActive() {
        _jobs.value.filter { it.isActive && it.canPause && it.status != OperationJobStatus.PAUSED }.forEach {
            setPaused(it.id, true)
        }
    }

    fun cancelAllActive() {
        _jobs.value.filter { it.isActive && it.canCancel }.forEach {
            cancelJob(it.id)
        }
    }

    /** Testing / reset helper. */
    fun clearAll() {
        pauseFlags.clear()
        cancelCallbacks.clear()
        pauseCallbacks.clear()
        _jobs.value = emptyList()
    }
}
