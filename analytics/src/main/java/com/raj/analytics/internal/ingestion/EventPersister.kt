package com.raj.analytics.internal.ingestion

import com.raj.analytics.config.AnalyticsConfig
import com.raj.analytics.internal.db.EventDao
import com.raj.analytics.internal.db.EventEntity
import com.raj.analytics.internal.meta.MetaCounters
import com.raj.analytics.internal.model.AnalyticsEvent
import com.raj.analytics.internal.serialization.AnalyticsJson
import com.raj.analytics.internal.util.Clock
import com.raj.analytics.internal.util.Logger
import kotlinx.serialization.encodeToString

/**
 * Final stage of the ingestion pipeline. Writes the enriched event to Room. After this
 * returns, the event is durable — surviving crash, kill, and reboot.
 *
 * Enforces:
 *  - Per-event size ceiling (defends against a misbehaving caller stuffing 10MB into a property)
 *  - Total queue size ceiling (defends against an extended backend outage)
 */
internal class EventPersister(
    private val config: AnalyticsConfig,
    private val dao: EventDao,
    private val meta: MetaCounters,
    private val clock: Clock,
) {

    suspend fun persist(event: AnalyticsEvent) {
        val json = AnalyticsJson.encodeToString<AnalyticsEvent>(event)
        val sizeBytes = json.length // approximation; exact byte count costs a UTF-8 encode

        if (sizeBytes > config.maxEventBytes) {
            meta.eventsOversized.incrementAndGet()
            Logger.w("Dropping oversized event ($sizeBytes B > ${config.maxEventBytes}) name=${event.summaryName()}")
            return
        }

        enforceQueueCap()

        val entity = EventEntity(
            eventId = event.eventId,
            name = event.summaryName(),
            sessionId = event.sessionId,
            userId = event.userId,
            anonymousId = event.anonymousId,
            payloadJson = json,
            schemaVersion = EventEntity.CURRENT_SCHEMA_VERSION,
            createdAt = clock.now(),
            status = EventEntity.STATUS_PENDING,
            attemptCount = 0,
            nextAttemptAt = clock.now(),
            sizeBytes = sizeBytes,
        )
        dao.insert(entity)
        meta.eventsPersisted.incrementAndGet()
    }

    /**
     * If the queue is at the cap, drop the oldest 5% to make room. We drop oldest (not newest)
     * because recent events are usually more actionable, and the alternative — refusing new
     * events — silently breaks analytics for the live user.
     */
    private suspend fun enforceQueueCap() {
        val total = dao.totalCount()
        val cap = config.maxQueueSize
        if (total >= cap) {
            val dropTarget = (cap / 20).coerceAtLeast(1)
            val dropped = dao.dropOldest(dropTarget)
            meta.eventsDropped.addAndGet(dropped.toLong())
            Logger.w("Queue cap reached ($total/$cap); dropped $dropped oldest events")
        }
    }

    private fun AnalyticsEvent.summaryName(): String = when (this) {
        is AnalyticsEvent.Track -> name
        is AnalyticsEvent.Screen -> "screen:$name"
        is AnalyticsEvent.Identify -> "identify"
    }
}