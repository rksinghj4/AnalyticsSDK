package com.raj.analytics.internal.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * Polymorphic event hierarchy serialized with a `type` discriminator. Adding a new
 * variant later (e.g. `Alias`) does not break older queued events because deserializer
 * is configured to ignore unknown keys and the discriminator value is checked at parse.
 *
 * Old SDK versions that don't know a newer variant will fail to deserialize *that one row*
 * and route it to dead-letter — see EventEntity.schemaVersion for the upgrade gate.
 */
@Serializable
internal sealed class AnalyticsEvent {
    abstract val eventId: String
    abstract val timestamp: Long
    abstract val anonymousId: String
    abstract val userId: String?
    abstract val sessionId: String
    abstract val context: EventContext

    @Serializable
    @SerialName("track")
    data class Track(
        override val eventId: String,
        override val timestamp: Long,
        override val anonymousId: String,
        override val userId: String?,
        override val sessionId: String,
        override val context: EventContext,
        val name: String,
        val properties: Map<String, JsonElement> = emptyMap(),
    ) : AnalyticsEvent()

    @Serializable
    @SerialName("screen")
    data class Screen(
        override val eventId: String,
        override val timestamp: Long,
        override val anonymousId: String,
        override val userId: String?,
        override val sessionId: String,
        override val context: EventContext,
        val name: String,
        val properties: Map<String, JsonElement> = emptyMap(),
    ) : AnalyticsEvent()

    @Serializable
    @SerialName("identify")
    data class Identify(
        override val eventId: String,
        override val timestamp: Long,
        override val anonymousId: String,
        override val userId: String?,
        override val sessionId: String,
        override val context: EventContext,
        val traits: Map<String, JsonElement> = emptyMap(),
    ) : AnalyticsEvent()
}

@Serializable
internal data class EventContext(
    val sdkVersion: String,
    val osName: String = "android",
    val osVersion: String,
    val deviceManufacturer: String,
    val deviceModel: String,
    val appPackage: String,
    val appVersion: String,
    val locale: String,
    val timezone: String,
    val networkType: String? = null,
)

@Serializable
internal data class EventBatch(
    val sentAt: Long,
    val events: List<JsonElement>,
)