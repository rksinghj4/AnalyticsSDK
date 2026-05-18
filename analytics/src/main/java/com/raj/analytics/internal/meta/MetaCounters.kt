package com.raj.analytics.internal.meta

import java.util.concurrent.atomic.AtomicLong

/**
 * In-memory counters for SDK self-instrumentation. These are reported as a single
 * `sdk_health` event on a slow cadence — never per-occurrence — to avoid the recursion
 * problem where instrumentation generates more instrumentation.
 *
 * All counters are monotonic and lock-free.
 */
internal class MetaCounters {
    val eventsReceived = AtomicLong(0)
    val eventsPersisted = AtomicLong(0)
    val eventsSent = AtomicLong(0)
    val eventsDropped = AtomicLong(0)
    val eventsSampledOut = AtomicLong(0)
    val eventsOversized = AtomicLong(0)
    val eventsDead = AtomicLong(0)

    /** Snapshot for reporting; values may shift between reads of different counters,
     *  which is acceptable — these are coarse health signals. */
    fun snapshot(): Map<String, Long> = mapOf(
        "events_received" to eventsReceived.get(),
        "events_persisted" to eventsPersisted.get(),
        "events_sent" to eventsSent.get(),
        "events_dropped" to eventsDropped.get(),
        "events_sampled_out" to eventsSampledOut.get(),
        "events_oversized" to eventsOversized.get(),
        "events_dead" to eventsDead.get(),
    )
}