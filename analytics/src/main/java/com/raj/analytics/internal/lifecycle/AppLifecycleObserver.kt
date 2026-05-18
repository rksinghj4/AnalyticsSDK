package com.raj.analytics.internal.lifecycle

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.raj.analytics.internal.scheduler.FlushScheduler
import com.raj.analytics.internal.session.SessionManager
import com.raj.analytics.internal.util.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Observes the process-wide lifecycle. Two responsibilities:
 *  1. Tell the SessionManager about foreground/background transitions so it can decide
 *     whether the next event starts a new session.
 *  2. Trigger an expedited flush when the app backgrounds — catches users who close the
 *     app right after generating events.
 */
internal class AppLifecycleObserver(
    private val scope: CoroutineScope,
    private val session: SessionManager,
    private val scheduler: FlushScheduler,
) : DefaultLifecycleObserver {

    override fun onStart(owner: LifecycleOwner) {
        scope.launch(Dispatchers.IO) { session.touch() }
        Logger.d { "App foregrounded" }
    }

    override fun onStop(owner: LifecycleOwner) {
        scope.launch(Dispatchers.IO) {
            session.onAppBackgrounded()
            scheduler.requestImmediateFlush()
        }
        Logger.d { "App backgrounded; expedited flush requested" }
    }
}