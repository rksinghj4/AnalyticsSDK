package com.raj.analytics.internal.serialization

import kotlinx.serialization.json.Json

/**
 * Centralized [Json] instance. Settings here drive schema evolution:
 *
 * - `ignoreUnknownKeys = true`  → older SDK reading newer payloads (unlikely but free)
 *                                  AND newer SDK reading queued payloads from an older
 *                                  version that had extra fields we've since removed.
 * - `encodeDefaults = false`    → smaller payloads on the wire.
 * - `classDiscriminator = "type"` → matches @SerialName on the AnalyticsEvent sealed hierarchy.
 */
internal val AnalyticsJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = false
    isLenient = false
    explicitNulls = false
    classDiscriminator = "type"
}