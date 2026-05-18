package com.raj.analytics.internal.di

import com.raj.analytics.api.AnalyticsClient
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Hilt-enabled hosts can grab the client from the SingletonComponent without needing to
 * call [com.raj.analytics.Analytics.initialize] — provided they bind [AnalyticsClient]
 * via a Hilt module that uses our internal providers. See [AnalyticsModule].
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface AnalyticsEntryPoint {
    fun analyticsClient(): AnalyticsClient
}