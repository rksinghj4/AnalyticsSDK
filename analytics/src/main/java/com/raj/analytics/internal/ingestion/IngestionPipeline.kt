package com.raj.analytics.internal.ingestion

import com.raj.analytics.config.AnalyticsConfig
import com.raj.analytics.internal.identity.IdentityManager
import com.raj.analytics.internal.meta.MetaCounters
import com.raj.analytics.internal.scheduler.FlushScheduler
import com.raj.analytics.internal.util.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * Wires the SharedFlow consumer. One coroutine reads RawEvents, enriches them on Default,
 * then persists on IO. After persist, signals the flush scheduler — it decides whether
 * to flush now (batch threshold hit) or rely on the periodic worker.
 *
 * Single consumer = strict ordering of writes to Room (no Mutex needed on the DAO side).
 */
internal class IngestionPipeline(
    private val scope: CoroutineScope,
    private val collector: EventCollector,
    private val enricher: EventEnricher,
    private val persister: EventPersister,
    private val identity: IdentityManager,
    private val sampler: Sampler,
    private val scheduler: FlushScheduler,
    private val config: AnalyticsConfig,
    private val meta: MetaCounters,
) {

    fun start(): Job = scope.launch(Dispatchers.Default) {
        collector.events
            .onEach { raw ->
                runCatching { handle(raw) }
                    .onFailure { Logger.w("Ingestion failure", it) }
            }
            .buffer(capacity = 64)
            .flowOn(Dispatchers.Default)
            .collect { /* terminal: work happened in onEach */ }
    }

    private suspend fun handle(raw: RawEvent) {
        if (identity.optedOut.value) {
            // Silently drop — opt-out is a user-data right, not a sampling decision.
            return
        }
        if (!sampler.shouldSample()) {
            meta.eventsSampledOut.incrementAndGet()
            return
        }
        val enriched = enricher.enrich(raw)
        persister.persist(enriched)
        scheduler.onEventPersisted()
    }
}