package com.raj.analytics.internal.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sessions")
internal data class SessionEntity(
    @PrimaryKey val sessionId: String,
    val startedAt: Long,
    val endedAt: Long?,
    val anonymousId: String,
    val userId: String?,
    val lastActivityAt: Long,
)