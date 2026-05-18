package com.raj.analytics.internal.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.ColumnInfo

/**
 * One row per logged event. [eventId] doubles as the idempotency key sent to the backend;
 * if a retry slips through, the server dedups on it.
 *
 * [status] state machine:
 *   PENDING(0) → IN_FLIGHT(1) → (deleted on 2xx) | FAILED(2) → IN_FLIGHT | DEAD(3)
 */
@Entity(
    tableName = "events",
    //composite indices
    indices = [Index("status"), Index("next_attempt_at"), Index("created_at")]
)
internal data class EventEntity(
    @PrimaryKey val eventId: String,
    val name: String,
    val sessionId: String,
    val userId: String?,
    val anonymousId: String,
    val payloadJson: String,
    val schemaVersion: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    val status: Int,
    @ColumnInfo(name = "attempt_count") val attemptCount: Int,
    @ColumnInfo(name = "next_attempt_at") val nextAttemptAt: Long,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Int,
) {
    companion object {
        const val STATUS_PENDING = 0
        const val STATUS_IN_FLIGHT = 1
        const val STATUS_FAILED = 2
        const val STATUS_DEAD = 3
        const val CURRENT_SCHEMA_VERSION = 1
    }
}