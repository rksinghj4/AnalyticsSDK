package com.raj.analytics.internal.network

import okhttp3.Interceptor
import okhttp3.Response

internal class AuthInterceptor(private val writeKey: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val req = chain.request().newBuilder()
            .header("Authorization", "Bearer $writeKey")
            .build()
        return chain.proceed(req)
    }
}