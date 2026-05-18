package com.raj.analytics.internal.meta

import com.raj.analytics.internal.ingestion.EventCollector
import com.raj.analytics.internal.ingestion.RawEvent
import com.raj.analytics.internal.util.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Reports SDK self-health on a long interval. Routes through the same EventCollector as
 * user events but uses a reserved name prefix `sdk_` that the backend can route to a
 * separate destination if desired.
 *
 * Anti-recursion guarantee: this emits at most one event per [intervalMs] and never inside
 * the ingestion loop. The meta event itself increments `events_received`, which is fine —
 * the next snapshot just includes it. No exponential growth.
 */
internal class MetaReporter(
    private val collector: EventCollector,
    private val counters: MetaCounters,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val intervalMs: Long = 15 * 60_000L,
) {
    fun start() {
        scope.launch(Dispatchers.Default) {
            // Stagger so all devices don't report at the same wall-clock moment.
            delay((intervalMs / 2) + (clock.now() % intervalMs))
            while (true) {
                val snap: Map<String, Any?> = counters.snapshot()
                collector.offer(
                    RawEvent.Track(
                        name = "sdk_health",
                        properties = snap,
                        capturedAt = clock.now(),
                    )
                )
                delay(intervalMs)
            }
        }
    }
}