package com.raj.analytics.internal.network

import android.content.Context
import android.os.Build
import com.raj.analytics.BuildConfig
import okhttp3.Interceptor
import okhttp3.Response

internal class UserAgentInterceptor(context: Context) : Interceptor {
    private val userAgent: String = buildString {
        append("raj-analytics/").append(BuildConfig.SDK_VERSION)
        append(" (").append(context.packageName).append("; android ")
        append(Build.VERSION.RELEASE ?: Build.VERSION.SDK_INT.toString()).append(")")
    }

    override fun intercept(chain: Interceptor.Chain): Response =
        chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build())
}