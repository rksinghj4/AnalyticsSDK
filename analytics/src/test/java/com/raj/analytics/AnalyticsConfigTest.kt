package com.raj.analytics

import com.raj.analytics.config.AnalyticsConfig
import org.junit.Test
import org.junit.Assert.assertThrows

class AnalyticsConfigTest {

    @Test fun `valid config builds`() {
        AnalyticsConfig(writeKey = "k", endpoint = "https://x/")
    }

    @Test fun `blank writeKey rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            AnalyticsConfig(writeKey = "", endpoint = "https://x/")
        }
    }

    @Test fun `sampling rate must be in range`() {
        assertThrows(IllegalArgumentException::class.java) {
            AnalyticsConfig(writeKey = "k", endpoint = "https://x/", samplingRate = 1.5)
        }
    }

    @Test fun `batchSize must be positive`() {
        assertThrows(IllegalArgumentException::class.java) {
            AnalyticsConfig(writeKey = "k", endpoint = "https://x/", batchSize = 0)
        }
    }
}