package com.raj.analytics.sample

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.raj.analytics.Analytics
import com.raj.analytics.config.AnalyticsConfig
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class SampleApplication : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        Analytics.initialize(
            this,
            AnalyticsConfig(
                writeKey = "demo-write-key",
                endpoint = "https://api.example.com/",
                batchSize = 20,
                flushIntervalMs = 15_000L,
                debug = BuildConfig.DEBUG,
            ),
        )
        Analytics.track("app_started", mapOf("source" to "cold_start"))
    }
}