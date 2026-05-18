package com.raj.analytics.internal.network

import com.raj.analytics.internal.model.EventBatch
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

internal interface AnalyticsApi {
    /**
     * Upload a batch. We tolerate 2xx as success and let interceptors handle 5xx/429 retry
     * decisions in the [Uploader] (not at the Retrofit level — we need access to the response
     * code to distinguish dead vs retryable).
     */
    @POST("v1/batch")
    suspend fun upload(@Body batch: EventBatch): Response<Unit>
}