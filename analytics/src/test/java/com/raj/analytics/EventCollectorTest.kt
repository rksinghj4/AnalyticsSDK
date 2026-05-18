package com.raj.analytics

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.raj.analytics.internal.ingestion.EventCollector
import com.raj.analytics.internal.ingestion.RawEvent
import com.raj.analytics.internal.meta.MetaCounters
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EventCollectorTest {

    @Test fun `offer emits to subscribers`() = runTest {
        val meta = MetaCounters()
        val collector = EventCollector(meta, bufferCapacity = 8)

        collector.events.test {
            collector.offer(RawEvent.Track("e1", emptyMap(), 1L))
            collector.offer(RawEvent.Track("e2", emptyMap(), 2L))

            assertThat((awaitItem() as RawEvent.Track).name).isEqualTo("e1")
            assertThat((awaitItem() as RawEvent.Track).name).isEqualTo("e2")
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun `offer never blocks on saturation`() = runTest {
        val meta = MetaCounters()
        val collector = EventCollector(meta, bufferCapacity = 2)
        // No subscriber → DROP_OLDEST kicks in, but offer always returns quickly.
        repeat(1000) {
            collector.offer(RawEvent.Track("e$it", emptyMap(), it.toLong()))
        }
        // No assertion on counter — DROP_OLDEST drops via SharedFlow's internal policy,
        // which doesn't count via tryEmit's return. The check here is that we don't hang.
    }
}