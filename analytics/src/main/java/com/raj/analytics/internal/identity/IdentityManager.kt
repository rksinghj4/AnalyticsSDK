package com.raj.analytics.internal.identity

import android.content.Context
import android.content.SharedPreferences
import com.raj.analytics.internal.util.IdGen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Holds the identity tuple (anonymousId, userId) and a SharedPreferences-backed cache
 * so it survives process restarts. Used by [com.raj.analytics.internal.ingestion.EventEnricher]
 * to stamp every outgoing event.
 *
 * SharedPreferences (not Room) for this because:
 *  - It's read on every event in the enricher hot path — keeping it in memory is critical.
 *  - The values are tiny and don't need querying.
 */
internal class IdentityManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val anonState = MutableStateFlow(loadOrCreateAnonId())
    private val userState = MutableStateFlow(prefs.getString(KEY_USER_ID, null))
    private val optedOutState = MutableStateFlow(prefs.getBoolean(KEY_OPT_OUT, false))

    val anonymousId: StateFlow<String> = anonState.asStateFlow()
    val userId: StateFlow<String?> = userState.asStateFlow()
    val optedOut: StateFlow<Boolean> = optedOutState.asStateFlow()

    fun identify(userId: String) {
        userState.value = userId
        prefs.edit().putString(KEY_USER_ID, userId).apply()
    }

    /** Logout: keep anon id rotated so the next session is a fresh anonymous user. */
    fun reset() {
        val freshAnon = IdGen.newAnonymousId()
        anonState.value = freshAnon
        userState.value = null
        prefs.edit()
            .putString(KEY_ANON_ID, freshAnon)
            .remove(KEY_USER_ID)
            .apply()
    }

    fun setOptOut(value: Boolean) {
        optedOutState.value = value
        prefs.edit().putBoolean(KEY_OPT_OUT, value).apply()
    }

    private fun loadOrCreateAnonId(): String {
        val existing = prefs.getString(KEY_ANON_ID, null)
        if (existing != null) return existing
        val fresh = IdGen.newAnonymousId()
        prefs.edit().putString(KEY_ANON_ID, fresh).apply()
        return fresh
    }

    private companion object {
        const val PREFS = "raj_analytics_identity"
        const val KEY_ANON_ID = "anon_id"
        const val KEY_USER_ID = "user_id"
        const val KEY_OPT_OUT = "opt_out"
    }
}