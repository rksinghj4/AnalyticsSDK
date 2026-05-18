package com.raj.analytics.internal.lifecycle

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.raj.analytics.api.AnalyticsClient

/**
 * Emits a `screen` event each time an Activity hits onResumed. Uses [Activity.title] if set,
 * else the class simple-name.
 *
 * For Fragment/Compose tracking we'd ship a separate optional artifact with NavController
 * and Compose Modifier helpers — keeping core small.
 */
internal class ActivityScreenTracker(
    private val client: AnalyticsClient,
) : Application.ActivityLifecycleCallbacks {

    override fun onActivityResumed(activity: Activity) {
        val name = activity.title?.toString()?.takeIf { it.isNotBlank() }
            ?: activity::class.java.simpleName
        client.screen(name)
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivityStarted(activity: Activity) {}
    override fun onActivityPaused(activity: Activity) {}
    override fun onActivityStopped(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}
}