package com.raj.analytics.internal.ingestion

import com.raj.analytics.internal.meta.MetaCounters
import com.raj.analytics.internal.util.Logger
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Entry point from the public API into the pipeline. The producer side ([offer]) is the
 * hot path called by every `track()` invocation — it must be non-suspending and bounded.
 *
 * Why SharedFlow:
 *  - tryEmit is lock-free and O(1); satisfies the <1ms public-API guarantee.
 *  - BufferOverflow.DROP_OLDEST gives bounded memory without backpressure-suspending callers.
 *  - Single consumer (the pipeline coroutine) — no fan-out needed at this stage; future
 *    multi-destination support adds a downstream split, not a different collector type.
 *
 * Why not Channel:
 *  - SendChannel.trySend can fail on a bounded channel; we'd have to layer our own drop policy.
 *  - Suspending send would block the caller thread, violating the <1ms guarantee.
 */
internal class EventCollector(
    private val meta: MetaCounters,
    bufferCapacity: Int = DEFAULT_BUFFER,
) {
    private val _events = MutableSharedFlow<RawEvent>(
        replay = 0,
        extraBufferCapacity = bufferCapacity,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    val events: SharedFlow<RawEvent> = _events.asSharedFlow()

    /**
     * Non-suspending emit. Returns true if buffered, false if dropped.
     */
    fun offer(event: RawEvent): Boolean {
        val accepted = _events.tryEmit(event)
        if (!accepted) {
            // Should be unreachable given DROP_OLDEST policy, but logged defensively.
            meta.eventsDropped.incrementAndGet()
            Logger.w("EventCollector tryEmit failed — pipeline saturated")
        }
        return accepted
    }

    companion object {
        const val DEFAULT_BUFFER = 1024
    }
}