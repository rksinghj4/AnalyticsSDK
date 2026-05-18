package com.raj.analytics.internal.ingestion

import android.content.Context
import android.os.Build
import com.raj.analytics.BuildConfig
import com.raj.analytics.internal.identity.IdentityManager
import com.raj.analytics.internal.model.AnalyticsEvent
import com.raj.analytics.internal.model.EventContext
import com.raj.analytics.internal.serialization.PropertyConverter
import com.raj.analytics.internal.session.SessionManager
import com.raj.analytics.internal.util.IdGen
import java.util.Locale
import java.util.TimeZone

/**
 * Converts a [RawEvent] (caller-supplied, untyped) into a fully-formed [AnalyticsEvent]
 * with identity, session, and device context stamped on. Runs on Dispatchers.Default
 * since it's CPU-bound and touches no I/O beyond reading cached identity state.
 */
internal class EventEnricher(
    context: Context,
    private val identity: IdentityManager,
    private val session: SessionManager,
) {
    private val staticContext = buildStaticContext(context)

    suspend fun enrich(raw: RawEvent): AnalyticsEvent {
        val sessionId = session.touch()
        val anonId = identity.anonymousId.value
        val userId = identity.userId.value
        val eventId = IdGen.newEventId()
        val context = staticContext

        return when (raw) {
            is RawEvent.Track -> AnalyticsEvent.Track(
                eventId = eventId,
                timestamp = raw.capturedAt,
                anonymousId = anonId,
                userId = userId,
                sessionId = sessionId,
                context = context,
                name = raw.name,
                properties = PropertyConverter.convert(raw.properties),
            )
            is RawEvent.Screen -> AnalyticsEvent.Screen(
                eventId = eventId,
                timestamp = raw.capturedAt,
                anonymousId = anonId,
                userId = userId,
                sessionId = sessionId,
                context = context,
                name = raw.name,
                properties = PropertyConverter.convert(raw.properties),
            )
            is RawEvent.Identify -> AnalyticsEvent.Identify(
                eventId = eventId,
                timestamp = raw.capturedAt,
                anonymousId = anonId,
                userId = userId ?: raw.userId,
                sessionId = sessionId,
                context = context,
                traits = PropertyConverter.convert(raw.traits),
            )
        }
    }

    private companion object {
        fun buildStaticContext(context: Context): EventContext {
            val pkg = context.packageName
            val versionName = try {
                context.packageManager.getPackageInfo(pkg, 0).versionName ?: "unknown"
            } catch (_: Throwable) {
                "unknown"
            }
            return EventContext(
                sdkVersion = BuildConfig.SDK_VERSION,
                osVersion = Build.VERSION.RELEASE ?: Build.VERSION.SDK_INT.toString(),
                deviceManufacturer = Build.MANUFACTURER ?: "unknown",
                deviceModel = Build.MODEL ?: "unknown",
                appPackage = pkg,
                appVersion = versionName,
                locale = Locale.getDefault().toLanguageTag(),
                timezone = TimeZone.getDefault().id,
            )
        }
    }
}