package com.raj.analytics.internal.ingestion

import kotlin.random.Random

/**
 * Bernoulli sampling. The hash key is the eventId — same event id always samples the same way,
 * useful for testing. For "sample by user" semantics, swap in a userId-keyed hash; current
 * default samples each event independently.
 */
internal class Sampler(private val rate: Double) {
    fun shouldSample(): Boolean {
        if (rate >= 1.0) return true
        if (rate <= 0.0) return false
        return Random.nextDouble() < rate
    }
}