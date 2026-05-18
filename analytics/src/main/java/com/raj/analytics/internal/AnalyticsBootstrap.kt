package com.raj.analytics.internal

import android.app.Application
import android.content.Context
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import androidx.work.WorkManager
import com.raj.analytics.api.AnalyticsClient
import com.raj.analytics.config.AnalyticsConfig
import com.raj.analytics.internal.db.AnalyticsDatabase
import com.raj.analytics.internal.di.AnalyticsEntryPoint
import com.raj.analytics.internal.identity.IdentityManager
import com.raj.analytics.internal.ingestion.EventCollector
import com.raj.analytics.internal.ingestion.EventEnricher
import com.raj.analytics.internal.ingestion.EventPersister
import com.raj.analytics.internal.ingestion.IngestionPipeline
import com.raj.analytics.internal.ingestion.Sampler
import com.raj.analytics.internal.lifecycle.ActivityScreenTracker
import com.raj.analytics.internal.lifecycle.AppLifecycleObserver
import com.raj.analytics.internal.meta.MetaCounters
import com.raj.analytics.internal.meta.MetaReporter
import com.raj.analytics.internal.network.NetworkFactory
import com.raj.analytics.internal.network.Uploader
import com.raj.analytics.internal.scheduler.FlushScheduler
import com.raj.analytics.internal.session.SessionManager
import com.raj.analytics.internal.util.Logger
import com.raj.analytics.internal.util.SystemClock
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import retrofit2.create

/**
 * Builds the dependency graph. The SDK supports two graph topologies depending on host:
 *
 *  1. **Host uses Hilt**: we expose [AnalyticsEntryPoint] so the host's SingletonComponent
 *     provides our deps. The host can `@Inject AnalyticsClient` and Hilt resolves it.
 *  2. **Host does not use Hilt**: we still need a graph. The fallback path constructs it
 *     manually here. This means Hilt is *internal* to the SDK build, not a requirement
 *     for consumers — a library should never force a DI framework on its host.
 *
 * The exposed singleton goes through Analytics.delegateRef (an AtomicReference), so the
 * facade has lock-free access to the wired client.
 */
internal object AnalyticsBootstrap {

    @Volatile private var built: AnalyticsClient? = null

    fun create(appContext: Context, config: AnalyticsConfig): AnalyticsClient {
        built?.let { return it }
        synchronized(this) {
            built?.let { return it }
            val client = build(appContext, config)
            built = client
            return client
        }
    }

    private fun build(appContext: Context, config: AnalyticsConfig): AnalyticsClient {
        Logger.setDebug(config.debug)

        // Try Hilt first if the host has wired AnalyticsEntryPoint. If not (or it fails),
        // fall back to manual construction. We probe by attempting the EntryPoint lookup.
        runCatching {
            return EntryPointAccessors
                .fromApplication(appContext, AnalyticsEntryPoint::class.java)
                .analyticsClient()
        }.onFailure {
            Logger.d { "Hilt EntryPoint not available; constructing graph manually" }
        }

        return buildManual(appContext, config)
    }

    private fun buildManual(appContext: Context, config: AnalyticsConfig): AnalyticsClient {
        val handler = CoroutineExceptionHandler { _, t ->
            Logger.w("Uncaught in analytics scope", t)
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + handler)

        val db = AnalyticsDatabase.create(appContext)
        val eventDao = db.eventDao()
        val sessionDao = db.sessionDao()
        val propDao = db.userPropertyDao()

        val clock = SystemClock
        val meta = MetaCounters()
        val identity = IdentityManager(appContext)
        val sessionManager = SessionManager(config, sessionDao, identity, clock)
        val sampler = Sampler(config.samplingRate)
        val collector = EventCollector(meta)
        val enricher = EventEnricher(appContext, identity, sessionManager)
        val persister = EventPersister(config, eventDao, meta, clock)

        val okHttp = NetworkFactory.okHttp(appContext, config)
        val retrofit = NetworkFactory.retrofit(okHttp, config)
        val api = retrofit.create<com.raj.analytics.internal.network.AnalyticsApi>()
        val uploader = Uploader(api, clock)

        val scheduler = FlushScheduler(appContext, config, eventDao, uploader, scope, clock, meta)
        scheduler.start()

        val pipeline = IngestionPipeline(
            scope, collector, enricher, persister, identity, sampler, scheduler, config, meta,
        )
        pipeline.start()

        MetaReporter(collector, meta, clock, scope).start()

        val client = AnalyticsClientImpl(
            collector, identity, scheduler, eventDao, sessionDao, propDao, scope, clock, meta,
        )

        installLifecycleHooks(appContext, scope, sessionManager, scheduler, client, config)

        // Ensure WorkManager is initialized when the host hasn't done so explicitly.
        ensureWorkManagerInit(appContext)

        return client
    }

    private fun installLifecycleHooks(
        appContext: Context,
        scope: CoroutineScope,
        session: SessionManager,
        scheduler: FlushScheduler,
        client: AnalyticsClient,
        config: AnalyticsConfig,
    ) {
        val observer = AppLifecycleObserver(scope, session, scheduler)
        ProcessLifecycleOwner.get().lifecycle.addObserver(observer)

        if (config.autoTrackScreens && appContext is Application) {
            appContext.registerActivityLifecycleCallbacks(ActivityScreenTracker(client))
        }
    }

    private fun ensureWorkManagerInit(appContext: Context) {
        runCatching { WorkManager.getInstance(appContext) }
            .onFailure {
                // Fall back to default config — host hasn't configured WorkManager.
                WorkManager.initialize(appContext, Configuration.Builder().build())
            }
    }
}