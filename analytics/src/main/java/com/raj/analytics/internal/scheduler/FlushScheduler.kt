package com.raj.analytics.internal.scheduler

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.raj.analytics.config.AnalyticsConfig
import com.raj.analytics.internal.db.EventDao
import com.raj.analytics.internal.util.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

/**
 * Coordinates two flush paths:
 *  1. In-process flush (signaled by ingestion after a persist; debounced so a burst of N
 *     events triggers one upload, not N).
 *  2. WorkManager periodic flush — survives process death, respects Doze/App Standby,
 *     constrained on network connectivity.
 *
 * Why both:
 *  - In-process is fast: events go out within seconds of being logged, while the app is alive.
 *  - WorkManager is durable: covers the case where the app is killed before flush, or has
 *    been backgrounded for a long time.
 *
 * Mutual exclusion: both paths claim rows by flipping status to IN_FLIGHT atomically, so
 * concurrent execution can't double-send. See EventDao.claimBatch.
 */
internal class FlushScheduler(
    private val context: Context,
    private val config: AnalyticsConfig,
    private val dao: EventDao,
    private val uploader: com.raj.analytics.internal.network.Uploader,
    private val scope: CoroutineScope,
    private val clock: com.raj.analytics.internal.util.Clock,
    private val meta: com.raj.analytics.internal.meta.MetaCounters,
) {
    private val signal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val flushLock = Mutex()
    private var loopJob: Job? = null

    fun start() {
        if (loopJob != null) return
        loopJob = scope.launch(Dispatchers.IO) {
            // Crash recovery: any IN_FLIGHT row from a previous process is now orphaned.
            val n = dao.resurrectInFlight(clock.now())
            if (n > 0) Logger.d { "Resurrected $n in-flight events from previous run" }

            // Coalesce bursts: collectLatest means a fresh signal cancels the in-progress
            // flushOnce only if the previous one is still suspending on I/O — practically
            // we drain to completion since flushOnce loops until the queue is empty.
            signal.collectLatest { flushOnce(reason = "signal") }
        }
        enqueuePeriodicWork()
    }

    /** Called by ingestion after each persist. Lightweight — debounce happens in the consumer. */
    fun onEventPersisted() {
        scope.launch(Dispatchers.IO) {
            val pending = dao.countPending()
            if (pending >= config.batchSize) {
                signal.tryEmit(Unit)
            }
        }
    }

    /** Public flush() — best effort. Enqueues an expedited one-shot Worker too in case
     *  the app is about to be backgrounded. */
    fun requestImmediateFlush() {
        signal.tryEmit(Unit)
        enqueueExpeditedWork()
    }

    /**
     * Drains as many batches as are eligible. Called by both the signal loop and the Worker.
     * Returns count of successfully uploaded events.
     */
    suspend fun flushOnce(reason: String): Int = flushLock.withLock {
        var totalSent = 0
        while (true) {
            val batch = dao.claimBatch(limit = config.batchSize, now = clock.now())
            if (batch.isEmpty()) break

            when (val result = uploader.upload(batch)) {
                is com.raj.analytics.internal.network.Uploader.Result.Success -> {
                    dao.deleteByIds(batch.map { it.eventId })
                    totalSent += batch.size
                    meta.eventsSent.addAndGet(batch.size.toLong())
                    Logger.d { "[$reason] flushed ${batch.size} events" }
                }
                is com.raj.analytics.internal.network.Uploader.Result.Retry -> {
                    val (retryable, dead) = batch.partition {
                        !RetryPolicy.isExhausted(it.attemptCount + 1)
                    }
                    if (retryable.isNotEmpty()) {
                        // Use the highest attempt count in the batch to compute a single delay.
                        val delay = RetryPolicy.nextDelayMs(retryable.maxOf { it.attemptCount } + 1)
                        dao.markFailed(retryable.map { it.eventId }, clock.now() + delay)
                    }
                    if (dead.isNotEmpty()) {
                        dao.markDead(dead.map { it.eventId })
                        meta.eventsDead.addAndGet(dead.size.toLong())
                    }
                    Logger.d { "[$reason] retry: ${result.reason} retryable=${retryable.size} dead=${dead.size}" }
                    break // don't tight-loop on persistent failures
                }
                is com.raj.analytics.internal.network.Uploader.Result.Dead -> {
                    dao.markDead(batch.map { it.eventId })
                    meta.eventsDead.addAndGet(batch.size.toLong())
                    Logger.w("[$reason] batch dead-lettered: ${result.reason}")
                    break
                }
            }
        }
        // Opportunistic purge of long-dead rows.
        val purged = dao.purgeDeadOlderThan(clock.now() - config.deadEventRetentionMs)
        if (purged > 0) Logger.d { "Purged $purged dead events older than retention" }
        totalSent
    }

    fun stop() {
        loopJob?.cancel()
        loopJob = null
    }

    // ─── WorkManager wiring ───────────────────────────────────────────────────

    private fun enqueuePeriodicWork() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val req = PeriodicWorkRequestBuilder<FlushWorker>(
            // OS-enforced 15 min minimum. We default flushIntervalMs to 30s for in-process,
            // but WorkManager only kicks in for the periodic backstop.
            15, TimeUnit.MINUTES,
        )
            .setConstraints(constraints)
            .addTag(TAG_PERIODIC)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC,
            ExistingPeriodicWorkPolicy.KEEP,
            req,
        )
    }

    private fun enqueueExpeditedWork() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val req = OneTimeWorkRequestBuilder<FlushWorker>()
            .setConstraints(constraints)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .addTag(TAG_EXPEDITED)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_EXPEDITED,
            ExistingWorkPolicy.REPLACE,
            req,
        )
    }

    companion object {
        const val UNIQUE_PERIODIC = "raj-analytics-periodic-flush"
        const val UNIQUE_EXPEDITED = "raj-analytics-expedited-flush"
        const val TAG_PERIODIC = "analytics:flush:periodic"
        const val TAG_EXPEDITED = "analytics:flush:expedited"
    }
}