package com.raj.analytics.internal.scheduler

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.raj.analytics.internal.util.Logger
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * WorkManager-backed periodic flusher. Runs only when network is connected (constraint),
 * and respects Doze/App Standby — the OS decides when to actually invoke us, which is
 * exactly the battery-efficient behavior we want.
 *
 * Idempotency: if this worker runs while the in-process flush is already executing,
 * row-level claim via [com.raj.analytics.internal.db.EventDao.claimBatch] ensures
 * neither path touches the same rows.
 */
@HiltWorker
internal class FlushWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val scheduler: FlushScheduler,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val sent = scheduler.flushOnce(reason = "worker")
            Logger.d { "FlushWorker drained $sent events" }
            Result.success()
        } catch (t: Throwable) {
            // Let WorkManager apply its own retry policy on transient failure.
            Logger.w("FlushWorker failed", t)
            Result.retry()
        }
    }
}