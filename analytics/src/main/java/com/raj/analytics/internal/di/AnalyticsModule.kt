package com.raj.analytics.internal.di

import android.content.Context
import com.raj.analytics.api.AnalyticsClient
import com.raj.analytics.config.AnalyticsConfig
import com.raj.analytics.internal.AnalyticsClientImpl
import com.raj.analytics.internal.db.AnalyticsDatabase
import com.raj.analytics.internal.db.EventDao
import com.raj.analytics.internal.db.SessionDao
import com.raj.analytics.internal.db.UserPropertyDao
import com.raj.analytics.internal.identity.IdentityManager
import com.raj.analytics.internal.ingestion.EventCollector
import com.raj.analytics.internal.ingestion.EventEnricher
import com.raj.analytics.internal.ingestion.EventPersister
import com.raj.analytics.internal.ingestion.IngestionPipeline
import com.raj.analytics.internal.ingestion.Sampler
import com.raj.analytics.internal.meta.MetaCounters
import com.raj.analytics.internal.meta.MetaReporter
import com.raj.analytics.internal.network.AnalyticsApi
import com.raj.analytics.internal.network.NetworkFactory
import com.raj.analytics.internal.network.Uploader
import com.raj.analytics.internal.scheduler.FlushScheduler
import com.raj.analytics.internal.session.SessionManager
import com.raj.analytics.internal.util.Clock
import com.raj.analytics.internal.util.SystemClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.create
import javax.inject.Singleton

/**
 * Hilt module. Optional — only kicks in if the host app is Hilt-enabled AND provides an
 * [AnalyticsConfig] binding (typically via their own @Module with @Provides AnalyticsConfig).
 *
 * Hosts that don't use Hilt get the same graph via [com.raj.analytics.internal.AnalyticsBootstrap.buildManual].
 */
@Module
@InstallIn(SingletonComponent::class)
internal object AnalyticsModule {

    @Provides @Singleton
    fun provideDatabase(@ApplicationContext ctx: Context): AnalyticsDatabase =
        AnalyticsDatabase.create(ctx)

    @Provides fun provideEventDao(db: AnalyticsDatabase): EventDao = db.eventDao()
    @Provides fun provideSessionDao(db: AnalyticsDatabase): SessionDao = db.sessionDao()
    @Provides fun provideUserPropertyDao(db: AnalyticsDatabase): UserPropertyDao = db.userPropertyDao()

    @Provides @Singleton fun provideClock(): Clock = SystemClock
    @Provides @Singleton fun provideMeta(): MetaCounters = MetaCounters()

    @Provides @Singleton
    fun provideIdentity(@ApplicationContext ctx: Context): IdentityManager = IdentityManager(ctx)

    @Provides @Singleton
    fun provideSampler(config: AnalyticsConfig): Sampler = Sampler(config.samplingRate)

    @Provides @Singleton
    fun provideCollector(meta: MetaCounters): EventCollector = EventCollector(meta)

    @Provides @Singleton
    fun provideSessionManager(
        config: AnalyticsConfig,
        dao: SessionDao,
        identity: IdentityManager,
        clock: Clock,
    ): SessionManager = SessionManager(config, dao, identity, clock)

    @Provides @Singleton
    fun provideEnricher(
        @ApplicationContext ctx: Context,
        identity: IdentityManager,
        session: SessionManager,
    ): EventEnricher = EventEnricher(ctx, identity, session)

    @Provides @Singleton
    fun providePersister(
        config: AnalyticsConfig,
        dao: EventDao,
        meta: MetaCounters,
        clock: Clock,
    ): EventPersister = EventPersister(config, dao, meta, clock)

    @Provides @Singleton
    fun provideOkHttp(
        @ApplicationContext ctx: Context,
        config: AnalyticsConfig,
    ): OkHttpClient = NetworkFactory.okHttp(ctx, config)

    @Provides @Singleton
    fun provideRetrofit(client: OkHttpClient, config: AnalyticsConfig): Retrofit =
        NetworkFactory.retrofit(client, config)

    @Provides @Singleton
    fun provideApi(retrofit: Retrofit): AnalyticsApi = retrofit.create()

    @Provides @Singleton
    fun provideUploader(api: AnalyticsApi, clock: Clock): Uploader = Uploader(api, clock)

    @Provides @Singleton
    fun provideScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides @Singleton
    fun provideScheduler(
        @ApplicationContext ctx: Context,
        config: AnalyticsConfig,
        dao: EventDao,
        uploader: Uploader,
        scope: CoroutineScope,
        clock: Clock,
        meta: MetaCounters,
    ): FlushScheduler = FlushScheduler(ctx, config, dao, uploader, scope, clock, meta)
        .also { it.start() }

    @Provides @Singleton
    fun providePipeline(
        scope: CoroutineScope,
        collector: EventCollector,
        enricher: EventEnricher,
        persister: EventPersister,
        identity: IdentityManager,
        sampler: Sampler,
        scheduler: FlushScheduler,
        config: AnalyticsConfig,
        meta: MetaCounters,
    ): IngestionPipeline = IngestionPipeline(
        scope, collector, enricher, persister, identity, sampler, scheduler, config, meta,
    ).also { it.start() }

    @Provides @Singleton
    fun provideMetaReporter(
        collector: EventCollector,
        counters: MetaCounters,
        clock: Clock,
        scope: CoroutineScope,
    ): MetaReporter = MetaReporter(collector, counters, clock, scope).also { it.start() }

    @Provides @Singleton
    fun provideClient(
        collector: EventCollector,
        identity: IdentityManager,
        scheduler: FlushScheduler,
        eventDao: EventDao,
        sessionDao: SessionDao,
        propertyDao: UserPropertyDao,
        scope: CoroutineScope,
        clock: Clock,
        meta: MetaCounters,
        // Force pipeline & meta reporter eager-construction by requesting them here.
        pipeline: IngestionPipeline,
        metaReporter: MetaReporter,
    ): AnalyticsClient = AnalyticsClientImpl(
        collector, identity, scheduler, eventDao, sessionDao, propertyDao, scope, clock, meta,
    )
}