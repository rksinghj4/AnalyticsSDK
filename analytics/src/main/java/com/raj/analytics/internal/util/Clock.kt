package com.raj.analytics.internal.util

/**
 * Single source of "now" so tests can swap in a fake. The real implementation uses
 * `System.currentTimeMillis()`; tests inject [FakeClock].
 */
internal fun interface Clock {
    fun now(): Long
}

internal object SystemClock : Clock {
    override fun now(): Long = System.currentTimeMillis()
}