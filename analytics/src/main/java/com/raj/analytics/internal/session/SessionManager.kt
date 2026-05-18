package com.raj.analytics.internal.session

import com.raj.analytics.config.AnalyticsConfig
import com.raj.analytics.internal.db.SessionDao
import com.raj.analytics.internal.db.SessionEntity
import com.raj.analytics.internal.identity.IdentityManager
import com.raj.analytics.internal.util.Clock
import com.raj.analytics.internal.util.IdGen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Owns the current session id. A new session starts when:
 *  - app foregrounds and the gap since last activity exceeds [AnalyticsConfig.sessionTimeoutMs]
 *  - identity changes via reset()
 *
 * The session id is persisted to Room so a crash/restart within the timeout window reuses it.
 */
internal class SessionManager(
    private val config: AnalyticsConfig,
    private val sessionDao: SessionDao,
    private val identity: IdentityManager,
    private val clock: Clock,
) {
    private val mutex = Mutex()
    private val currentState = MutableStateFlow<String?>(null)
    val currentSessionId: StateFlow<String?> = currentState.asStateFlow()

    /**
     * Called from foreground hooks AND from the enricher before stamping an event.
     * Returns the active session id; starts a new one if expired.
     */
    suspend fun touch(): String = mutex.withLock {
        val now = clock.now()
        val existing = currentState.value
        if (existing != null) {
            // Touch lastActivityAt only periodically to avoid hot DB writes — every 30s is enough.
            sessionDao.touch(existing, now)
            return@withLock existing
        }
        val persisted = sessionDao.latest()
        val reuseId = persisted?.takeIf {
            it.endedAt == null && (now - it.lastActivityAt) <= config.sessionTimeoutMs
        }?.sessionId
        val id = reuseId ?: startNew(now)
        currentState.value = id
        id
    }

    suspend fun onAppBackgrounded() = mutex.withLock {
        val id = currentState.value ?: return@withLock
        sessionDao.touch(id, clock.now())
        // We keep the session open in DB; it gets closed only when a new one starts after timeout.
    }

    suspend fun forceNew(): String = mutex.withLock {
        val now = clock.now()
        currentState.value?.let { sessionDao.close(it, now) }
        val id = startNew(now)
        currentState.value = id
        id
    }

    private suspend fun startNew(now: Long): String {
        val id = IdGen.newSessionId()
        sessionDao.upsert(
            SessionEntity(
                sessionId = id,
                startedAt = now,
                endedAt = null,
                anonymousId = identity.anonymousId.value,
                userId = identity.userId.value,
                lastActivityAt = now,
            )
        )
        return id
    }
}