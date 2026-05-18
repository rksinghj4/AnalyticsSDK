package com.raj.analytics.internal.network

import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.BufferedSink
import okio.GzipSink
import okio.buffer

/**
 * Compresses outgoing request bodies. Batched JSON compresses 5-10x — big bandwidth and
 * battery win for cell radios.
 *
 * Only applied when the caller hasn't already set Content-Encoding (so logging interceptor
 * can see the raw body when registered before us).
 */
internal class GzipRequestInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (original.header("Content-Encoding") != null || original.body == null) {
            return chain.proceed(original)
        }
        val compressed: Request = original.newBuilder()
            .header("Content-Encoding", "gzip")
            .method(original.method, gzip(original.body!!))
            .build()
        return chain.proceed(compressed)
    }

    private fun gzip(body: RequestBody): RequestBody = object : RequestBody() {
        override fun contentType(): MediaType? = body.contentType()
        override fun contentLength(): Long = -1L // unknown after gzip
        override fun writeTo(sink: BufferedSink) {
            val gz = GzipSink(sink).buffer()
            body.writeTo(gz)
            gz.close()
        }
    }
}