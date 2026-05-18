package com.raj.analytics.sample

import com.raj.analytics.config.AnalyticsConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SampleAnalyticsModule {

    @Provides
    @Singleton
    fun provideAnalyticsConfig(): AnalyticsConfig = AnalyticsConfig(
        writeKey = "demo-write-key",
        endpoint = "https://api.example.com/",
        batchSize = 20,
        flushIntervalMs = 15_000L,
        debug = BuildConfig.DEBUG,
    )
}