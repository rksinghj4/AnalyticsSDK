package com.raj.analytics.config

/**
 * Immutable SDK configuration. Built once at [com.raj.analytics.Analytics.initialize] time.
 *
 * Use [Builder] from Java; in Kotlin you can construct directly with named args.
 */
data class AnalyticsConfig(
    val writeKey: String,//appKey//Authentication token - which app/work space this event belongs to
    val endpoint: String,//On which server
    val batchSize: Int = 50,
    val flushIntervalMs: Long = 30_000L,//
    val sessionTimeoutMs: Long = 30 * 60_000L,
    val samplingRate: Double = 1.0,
    val maxQueueSize: Int = 10_000, //
    val maxEventBytes: Int = 32 * 1024,//32 KB
    val dataResidency: Region = Region.US,
    val autoTrackScreens: Boolean = true,
    val debug: Boolean = false,
    val deadEventRetentionMs: Long = 7 * 24 * 60 * 60_000L, //7 Days in ms
) {
    init {
        require(writeKey.isNotBlank()) { "writeKey must not be blank" }
        require(endpoint.isNotBlank()) { "endpoint must not be blank" }
        require(batchSize in 1..10_000) { "batchSize out of range" }
        require(flushIntervalMs >= 1_000L) { "flushIntervalMs too small" }
        require(samplingRate in 0.0..1.0) { "samplingRate must be 0..1" }
        require(maxQueueSize >= 100) { "maxQueueSize too small" }
        require(maxEventBytes in 1024..1_000_000) { "maxEventBytes out of range" }
    }

    enum class Region(val baseUrl: String) {
        US("https://api.us.example.com/"),
        EU("https://api.eu.example.com/"),
        APAC("https://api.apac.example.com/"),
    }
    //To work with java code we need Builder otherwise not required.
    class Builder(private val writeKey: String, private val endpoint: String) {
        private var batchSize: Int = 50
        private var flushIntervalMs: Long = 30_000L
        private var sessionTimeoutMs: Long = 30 * 60_000L
        private var samplingRate: Double = 1.0
        private var maxQueueSize: Int = 10_000
        private var maxEventBytes: Int = 32 * 1024
        private var region: Region = Region.US
        private var autoTrackScreens: Boolean = true
        private var debug: Boolean = false

        fun batchSize(v: Int) = apply { batchSize = v }
        fun flushIntervalMs(v: Long) = apply { flushIntervalMs = v }
        fun sessionTimeoutMs(v: Long) = apply { sessionTimeoutMs = v }
        fun samplingRate(v: Double) = apply { samplingRate = v }
        fun maxQueueSize(v: Int) = apply { maxQueueSize = v }
        fun maxEventBytes(v: Int) = apply { maxEventBytes = v }
        fun region(v: Region) = apply { region = v }
        fun autoTrackScreens(v: Boolean) = apply { autoTrackScreens = v }
        fun debug(v: Boolean) = apply { debug = v }

        fun build(): AnalyticsConfig = AnalyticsConfig(
            writeKey = writeKey,
            endpoint = endpoint,
            batchSize = batchSize,
            flushIntervalMs = flushIntervalMs,
            sessionTimeoutMs = sessionTimeoutMs,
            samplingRate = samplingRate,
            maxQueueSize = maxQueueSize,
            maxEventBytes = maxEventBytes,
            dataResidency = region,
            autoTrackScreens = autoTrackScreens,
            debug = debug,
        )
    }
}