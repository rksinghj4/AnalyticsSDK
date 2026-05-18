package com.raj.analytics.internal.ingestion

/**
 * Lightweight envelope produced by the public API and consumed by the ingestion coroutine.
 * Kept as a sealed class (not a sealed interface of AnalyticsEvent) so the caller never
 * pays for context enrichment or id generation on their thread — those happen downstream.
 */
internal sealed class RawEvent {
    abstract val capturedAt: Long
    abstract val properties: Map<String, Any?>

    data class Track(
        val name: String,
        override val properties: Map<String, Any?>,
        override val capturedAt: Long,
    ) : RawEvent()

    data class Screen(
        val name: String,
        override val properties: Map<String, Any?>,
        override val capturedAt: Long,
    ) : RawEvent()

    data class Identify(
        val userId: String,
        val traits: Map<String, Any?>,
        override val capturedAt: Long,
    ) : RawEvent() {
        override val properties: Map<String, Any?> get() = traits
    }
}