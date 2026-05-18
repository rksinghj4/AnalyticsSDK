package com.raj.analytics.internal.network

import android.content.Context
import com.raj.analytics.config.AnalyticsConfig
import com.raj.analytics.internal.serialization.AnalyticsJson
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit

internal object NetworkFactory {

    fun okHttp(context: Context, config: AnalyticsConfig): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .callTimeout(30, TimeUnit.SECONDS)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false) // our scheduler owns retry
            .addInterceptor(AuthInterceptor(config.writeKey))
            .addInterceptor(UserAgentInterceptor(context))
            .addInterceptor(GzipRequestInterceptor())

        if (config.debug) {
            builder.addInterceptor(
                HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BODY }
            )
        }
        return builder.build()
    }

    fun retrofit(client: OkHttpClient, config: AnalyticsConfig): Retrofit {
        val contentType = "application/json".toMediaType()
        return Retrofit.Builder()
            .baseUrl(config.endpoint.ensureTrailingSlash())
            .client(client)
            .addConverterFactory(AnalyticsJson.asConverterFactory(contentType))
            .build()
    }

    private fun String.ensureTrailingSlash(): String =
        if (endsWith("/")) this else "$this/"
}