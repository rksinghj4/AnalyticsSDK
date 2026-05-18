package com.raj.analytics.internal

import com.raj.analytics.api.AnalyticsClient
import com.raj.analytics.internal.db.EventDao
import com.raj.analytics.internal.db.SessionDao
import com.raj.analytics.internal.db.UserPropertyDao
import com.raj.analytics.internal.db.UserPropertyEntity
import com.raj.analytics.internal.identity.IdentityManager
import com.raj.analytics.internal.ingestion.EventCollector
import com.raj.analytics.internal.ingestion.RawEvent
import com.raj.analytics.internal.meta.MetaCounters
import com.raj.analytics.internal.scheduler.FlushScheduler
import com.raj.analytics.internal.serialization.AnalyticsJson
import com.raj.analytics.internal.serialization.PropertyConverter
import com.raj.analytics.internal.util.Clock
import com.raj.analytics.internal.util.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonElement

/**
 * The real [AnalyticsClient]. Every method is non-suspending and offloads work to the
 * pipeline. The hot path (track/screen) does one map allocation and one tryEmit — well
 * under the 1ms budget.
 */
internal class AnalyticsClientImpl(
    private val collector: EventCollector,
    private val identity: IdentityManager,
    private val scheduler: FlushScheduler,
    private val eventDao: EventDao,
    private val sessionDao: SessionDao,
    private val propertyDao: UserPropertyDao,
    private val scope: CoroutineScope,
    private val clock: Clock,
    private val meta: MetaCounters,
) : AnalyticsClient {

    override fun track(name: String, properties: Map<String, Any?>) {
        if (identity.optedOut.value) return
        meta.eventsReceived.incrementAndGet()
        collector.offer(RawEvent.Track(name, properties, clock.now()))
    }

    override fun screen(name: String, properties: Map<String, Any?>) {
        if (identity.optedOut.value) return
        meta.eventsReceived.incrementAndGet()
        collector.offer(RawEvent.Screen(name, properties, clock.now()))
    }

    override fun identify(userId: String, traits: Map<String, Any?>) {
        if (identity.optedOut.value) return
        identity.identify(userId)
        meta.eventsReceived.incrementAndGet()
        collector.offer(RawEvent.Identify(userId, traits, clock.now()))
    }

    override fun setUserProperty(key: String, value: Any?) {
        if (identity.optedOut.value) return
        val jsonVal: JsonElement = PropertyConverter.convert(mapOf(key to value))[key]
            ?: return
        scope.launch(Dispatchers.IO) {
            propertyDao.upsert(
                UserPropertyEntity(
                    key = key,
                    valueJson = AnalyticsJson.encodeToString<JsonElement>(jsonVal),
                    updatedAt = clock.now(),
                )
            )
        }
    }

    override fun reset() {
        identity.reset()
        scope.launch(Dispatchers.IO) {
            // Clear traits on logout. Events already queued keep their original userId —
            // intentional: those events were *generated* by that user.
            propertyDao.deleteAll()
        }
    }

    override fun flush() {
        scheduler.requestImmediateFlush()
    }

    override fun optOut(optedOut: Boolean) {
        identity.setOptOut(optedOut)
        if (optedOut) {
            // Optional: also delete already-queued events. We do — opt-out should be
            // immediate, not eventually consistent.
            deleteAllData()
        }
    }

    override fun deleteAllData() {
        scope.launch(Dispatchers.IO) {
            runCatching {
                eventDao.deleteAll()
                sessionDao.deleteAll()
                propertyDao.deleteAll()
                identity.reset()
                Logger.d { "All analytics data deleted" }
            }.onFailure { Logger.w("deleteAllData failed", it) }
        }
    }

    override fun setDebugMode(enabled: Boolean) {
        Logger.setDebug(enabled)
    }
}