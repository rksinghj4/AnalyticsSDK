package com.raj.analytics.internal.util

import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Tiny logger. Debug logs are gated on a flag set via [com.raj.analytics.Analytics.setDebugMode]
 * or [com.raj.analytics.config.AnalyticsConfig.debug]. Warnings/errors always log so that misuse
 * is visible in production logcat.
 */
internal object Logger {
    private const val TAG = "Analytics"
    private val debug = AtomicBoolean(false)

    fun setDebug(enabled: Boolean) {
        debug.set(enabled)
    }

    fun d(msg: () -> String) {
        if (debug.get()) Log.d(TAG, msg())
    }

    fun w(msg: String, t: Throwable? = null) {
        Log.w(TAG, msg, t)
    }

    fun e(msg: String, t: Throwable? = null) {
        Log.e(TAG, msg, t)
    }
}