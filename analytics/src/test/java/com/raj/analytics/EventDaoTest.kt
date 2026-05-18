package com.raj.analytics

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.raj.analytics.internal.db.AnalyticsDatabase
import com.raj.analytics.internal.db.EventDao
import com.raj.analytics.internal.db.EventEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class EventDaoTest {

    private lateinit var db: AnalyticsDatabase
    private lateinit var dao: EventDao

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AnalyticsDatabase::class.java,
        ).allowMainThreadQueries().build()
        dao = db.eventDao()
    }

    @After fun tearDown() { db.close() }

    @Test fun `claimBatch flips status atomically`() = runBlocking {
        val ids = (1..5).map { "id-$it" }
        ids.forEach {
            dao.insert(
                EventEntity(
                    eventId = it,
                    name = "n",
                    sessionId = "s",
                    userId = null,
                    anonymousId = "a",
                    payloadJson = "{}",
                    schemaVersion = 1,
                    createdAt = 100L,
                    status = EventEntity.STATUS_PENDING,
                    attemptCount = 0,
                    nextAttemptAt = 0L,
                    sizeBytes = 2,
                )
            )
        }
        val claimed = dao.claimBatch(limit = 3, now = 500L)
        assertThat(claimed).hasSize(3)
        assertThat(claimed.map { it.status }).containsExactly(
            EventEntity.STATUS_IN_FLIGHT,
            EventEntity.STATUS_IN_FLIGHT,
            EventEntity.STATUS_IN_FLIGHT,
        )
        // Subsequent claim should not return the same rows.
        val next = dao.claimBatch(limit = 5, now = 500L)
        assertThat(next).hasSize(2)
    }

    @Test fun `resurrectInFlight requeues orphaned rows`() = runBlocking {
        dao.insert(
            EventEntity(
                eventId = "orphan",
                name = "n",
                sessionId = "s",
                userId = null,
                anonymousId = "a",
                payloadJson = "{}",
                schemaVersion = 1,
                createdAt = 1L,
                status = EventEntity.STATUS_IN_FLIGHT,
                attemptCount = 0,
                nextAttemptAt = 0L,
                sizeBytes = 2,
            )
        )
        val n = dao.resurrectInFlight(now = 1000L)
        assertThat(n).isEqualTo(1)
        assertThat(dao.countPending()).isEqualTo(1)
    }

    @Test fun `dropOldest removes by insertion order`() = runBlocking {
        (1..10).forEach { i ->
            dao.insert(
                EventEntity(
                    eventId = "id-$i",
                    name = "n",
                    sessionId = "s",
                    userId = null,
                    anonymousId = "a",
                    payloadJson = "{}",
                    schemaVersion = 1,
                    createdAt = i.toLong(),
                    status = EventEntity.STATUS_PENDING,
                    attemptCount = 0,
                    nextAttemptAt = 0L,
                    sizeBytes = 2,
                )
            )
        }
        val dropped = dao.dropOldest(3)
        assertThat(dropped).isEqualTo(3)
        assertThat(dao.totalCount()).isEqualTo(7)
    }
}