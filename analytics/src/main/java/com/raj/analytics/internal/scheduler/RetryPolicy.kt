package com.raj.analytics.internal.scheduler

import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

/**
 * Exponential backoff with full jitter.
 *
 * Attempt 0 (first retry): ~5s
 * Attempt 5:               ~2-3 min
 * Attempt 10+:             capped at 1h
 *
 * Full jitter (Random.nextDouble * cap) instead of equal jitter spreads retry load
 * better when many devices fail in lockstep (e.g., a brief backend outage that flips
 * everyone's queue into FAILED at the same moment).
 */
internal object RetryPolicy {
    private const val BASE_MS = 5_000L
    private const val CAP_MS = 60 * 60_000L // 1h
    const val MAX_ATTEMPTS = 10

    fun nextDelayMs(attemptCount: Int): Long {
        val expBackoff = min(CAP_MS.toDouble(), BASE_MS * 2.0.pow(attemptCount))
        return (Random.nextDouble() * expBackoff).toLong().coerceAtLeast(1_000L)
    }

    fun isExhausted(attemptCount: Int): Boolean = attemptCount >= MAX_ATTEMPTS
}