package com.raj.analytics

import android.content.Context
import com.raj.analytics.api.AnalyticsClient
import com.raj.analytics.config.AnalyticsConfig
import com.raj.analytics.internal.AnalyticsBootstrap
import java.util.concurrent.atomic.AtomicReference

/**
 * Static facade. Callers do this once at app start:
 *
 *   Analytics.initialize(context, AnalyticsConfig(writeKey = "...", endpoint = "..."))
 *
 * Then call from anywhere:
 *
 *   Analytics.track("button_clicked", mapOf("screen" to "home"))
 *
 * Thread-safety: every method is safe to call from any thread including the main thread.
 * `track`/`screen`/`identify` complete in <1ms on the caller thread — all work is handed off
 * to a SharedFlow consumed on background dispatchers.
 *
 * Pre-init buffer: events logged before [initialize] are dropped (and counted as meta).
 * We deliberately don't queue them — pre-init events almost always mean a misconfigured
 * Application class, and silently buffering hides the bug.
 */
object Analytics : AnalyticsClient {

    private object NoOpClient : AnalyticsClient {
        override fun track(name: String, properties: Map<String, Any?>) = Unit
        override fun screen(name: String, properties: Map<String, Any?>) = Unit
        override fun identify(userId: String, traits: Map<String, Any?>) = Unit
        override fun setUserProperty(key: String, value: Any?) = Unit
        override fun reset() = Unit
        override fun flush() = Unit
        override fun optOut(optedOut: Boolean) = Unit
        override fun deleteAllData() = Unit
        override fun setDebugMode(enabled: Boolean) = Unit
    }

    private val delegateRef = AtomicReference<AnalyticsClient>(NoOpClient)

    @JvmStatic
    fun initialize(context: Context, config: AnalyticsConfig) {
        val app = context.applicationContext
        val client = AnalyticsBootstrap.create(app, config)
        delegateRef.set(client)
    }

    @JvmStatic
    fun isInitialized(): Boolean = delegateRef.get() !is NoOpClient && delegateRef.get() != null

    override fun track(name: String, properties: Map<String, Any?>) =
        delegateRef.get().track(name, properties)

    override fun screen(name: String, properties: Map<String, Any?>) =
        delegateRef.get().screen(name, properties)

    override fun identify(userId: String, traits: Map<String, Any?>) =
        delegateRef.get().identify(userId, traits)

    override fun setUserProperty(key: String, value: Any?) =
        delegateRef.get().setUserProperty(key, value)

    override fun reset() = delegateRef.get().reset()
    override fun flush() = delegateRef.get().flush()
    override fun optOut(optedOut: Boolean) = delegateRef.get().optOut(optedOut)
    override fun deleteAllData() = delegateRef.get().deleteAllData()
    override fun setDebugMode(enabled: Boolean) = delegateRef.get().setDebugMode(enabled)
}