package com.raj.analytics.internal.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
internal interface EventDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(event: EventEntity): Long

    @Query("SELECT COUNT(*) FROM events WHERE status IN (:s1, :s2)")
    suspend fun countPending(
        s1: Int = EventEntity.STATUS_PENDING,
        s2: Int = EventEntity.STATUS_FAILED,
    ): Int

    @Query("SELECT COUNT(*) FROM events WHERE status IN (:s1, :s2)")
    fun observePending(
        s1: Int = EventEntity.STATUS_PENDING,
        s2: Int = EventEntity.STATUS_FAILED,
    ): Flow<Int>

    /**
     * Atomically claims up to [limit] eligible events by flipping them to IN_FLIGHT and
     * returns the claimed rows. Concurrent flushers cannot grab the same row.
     */
    @Transaction
    suspend fun claimBatch(limit: Int, now: Long): List<EventEntity> {
        val rows = selectEligible(limit, now)
        if (rows.isEmpty()) return rows
        markInFlight(rows.map { it.eventId }, now)
        return rows.map { it.copy(status = EventEntity.STATUS_IN_FLIGHT) }
    }

    /**
     * [EventEntity.STATUS_PENDING]= 0
     * [EventEntity.STATUS_FAILED] = 2
     */
    @Query(
        """
        SELECT * FROM events
        WHERE status IN (0, 2) AND next_attempt_at <= :now
        ORDER BY created_at ASC
        LIMIT :limit
        """
    )
    suspend fun selectEligible(limit: Int, now: Long): List<EventEntity>
    /**
     * [EventEntity.STATUS_IN_FLIGHT] = 1
     */
    @Query("UPDATE events SET status = 1, next_attempt_at = :now WHERE eventId IN (:ids)")
    suspend fun markInFlight(ids: List<String>, now: Long)

    @Query("DELETE FROM events WHERE eventId IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)
    /**
     * [EventEntity.STATUS_FAILED] = 2
     */
    @Query(
        """
        UPDATE events SET status = 2, attempt_count = attempt_count + 1, next_attempt_at = :nextAt
        WHERE eventId IN (:ids)
        """
    )
    suspend fun markFailed(ids: List<String>, nextAt: Long)

    /**
     * [EventEntity.STATUS_DEAD] = 3
     */
    @Query("UPDATE events SET status = 3 WHERE eventId IN (:ids)")
    suspend fun markDead(ids: List<String>)

    /**
     * [EventEntity.STATUS_DEAD] = 3
     * purge - clear out, remove, sack, get rid of, sweep out
     */
    @Query("DELETE FROM events WHERE status = 3 AND created_at < :olderThan")
    suspend fun purgeDeadOlderThan(olderThan: Long): Int

    @Query("DELETE FROM events")
    suspend fun deleteAll()

    /**
     * Recovery: anything left in IN_FLIGHT at process start was interrupted. Re-queue it
     * as PENDING with a fresh next_attempt_at so the new process retries it.
     * [EventEntity.STATUS_PENDING] = 0,  [EventEntity.STATUS_IN_FLIGHT]
     * resurrection -  पुनरुज्जीवन
     */
    @Query(
        "UPDATE events SET status = 0, next_attempt_at = :now WHERE status = 1"
    )
    suspend fun resurrectInFlight(now: Long): Int

    @Query("SELECT COUNT(*) FROM events")
    suspend fun totalCount(): Int

    @Query("DELETE FROM events WHERE eventId IN (SELECT eventId FROM events ORDER BY created_at ASC LIMIT :n)")
    suspend fun dropOldest(n: Int): Int
}