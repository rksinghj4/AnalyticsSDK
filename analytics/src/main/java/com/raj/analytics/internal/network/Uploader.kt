package com.raj.analytics.internal.network

import com.raj.analytics.internal.db.EventEntity
import com.raj.analytics.internal.model.EventBatch
import com.raj.analytics.internal.serialization.AnalyticsJson
import com.raj.analytics.internal.util.Clock
import com.raj.analytics.internal.util.Logger
import kotlinx.serialization.json.JsonElement
import retrofit2.HttpException
import java.io.IOException

/**
 * Wraps the Retrofit call so the scheduler gets a typed result back. Classifies each HTTP
 * outcome into one of: Success (delete rows), Retry (mark FAILED, schedule), Dead (mark DEAD).
 *
 * Idempotency: every row carries a client-generated eventId. If the network ACK is lost
 * after the server accepted the batch, the retry sends the same eventIds and the server
 * dedupes. No duplicate counts on the backend.
 */
internal class Uploader(
    private val api: AnalyticsApi,
    private val clock: Clock,
) {

    sealed class Result {
        data object Success : Result()
        data class Retry(val reason: String) : Result()
        data class Dead(val reason: String) : Result()
    }

    suspend fun upload(events: List<EventEntity>): Result {
        if (events.isEmpty()) return Result.Success
        val batch = EventBatch(
            sentAt = clock.now(),
            events = events.map { it.toJsonElement() },
        )
        return try {
            val resp = api.upload(batch)
            when {
                resp.isSuccessful -> Result.Success
                resp.code() == 429 -> Result.Retry("rate-limited")
                resp.code() in 500..599 -> Result.Retry("server-${resp.code()}")
                resp.code() in 400..499 -> {
                    Logger.w("Server rejected batch with ${resp.code()} — marking dead")
                    Result.Dead("client-${resp.code()}")
                }
                else -> Result.Retry("unexpected-${resp.code()}")
            }
        } catch (e: IOException) {
            Result.Retry("network: ${e.javaClass.simpleName}")
        } catch (e: HttpException) {
            if (e.code() in 400..499 && e.code() != 429) Result.Dead("http-${e.code()}")
            else Result.Retry("http-${e.code()}")
        } catch (e: Throwable) {
            Logger.w("Unexpected upload failure", e)
            Result.Retry("unexpected: ${e.javaClass.simpleName}")
        }
    }

    private fun EventEntity.toJsonElement(): JsonElement =
        AnalyticsJson.parseToJsonElement(payloadJson)
}