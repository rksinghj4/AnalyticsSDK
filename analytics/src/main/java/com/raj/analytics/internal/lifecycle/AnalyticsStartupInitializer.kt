package com.raj.analytics.internal.lifecycle

import android.content.Context
import androidx.startup.Initializer

/**
 * Reserves an androidx.startup slot so we *could* auto-initialize once Analytics.initialize()
 * has been called and we have a config available. In the current design, initialize() is
 * explicit (host app calls it from Application.onCreate), so this initializer is mostly a
 * placeholder that ensures our startup ordering is correct relative to WorkManager.
 *
 * If a host wants zero-touch init via Manifest meta-data (writeKey/endpoint), this is where
 * we'd read it and call AnalyticsBootstrap.create.
 */
class AnalyticsStartupInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        // No-op by design — initialization is explicit. Hook left so future versions can
        // support manifest-driven auto-init without breaking app startup ordering.
    }

    override fun dependencies(): List<Class<out Initializer<*>>> = emptyList()
}