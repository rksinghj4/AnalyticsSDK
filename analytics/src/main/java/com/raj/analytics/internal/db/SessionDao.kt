package com.raj.analytics.internal.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
internal interface SessionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: SessionEntity)

    @Query("SELECT * FROM sessions ORDER BY startedAt DESC LIMIT 1")
    suspend fun latest(): SessionEntity?

    @Query("UPDATE sessions SET endedAt = :endedAt, lastActivityAt = :endedAt WHERE sessionId = :id")
    suspend fun close(id: String, endedAt: Long)

    @Query("UPDATE sessions SET lastActivityAt = :ts WHERE sessionId = :id")
    suspend fun touch(id: String, ts: Long)

    @Query("DELETE FROM sessions")
    suspend fun deleteAll()
}