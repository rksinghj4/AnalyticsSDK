package com.raj.analytics.api

/**
 * Internal contract the [com.raj.analytics.Analytics] facade delegates to.
 *
 * Exposed in the public package so host apps that use Hilt can `@Inject` it directly
 * via the published EntryPoint, but most consumers will use the static facade.
 */
interface AnalyticsClient {
    fun track(name: String, properties: Map<String, Any?> = emptyMap())
    fun screen(name: String, properties: Map<String, Any?> = emptyMap())
    fun identify(userId: String, traits: Map<String, Any?> = emptyMap())
    fun setUserProperty(key: String, value: Any?)
    fun reset()
    fun flush()
    fun optOut(optedOut: Boolean)
    fun deleteAllData()
    fun setDebugMode(enabled: Boolean)
}