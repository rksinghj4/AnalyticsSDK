# Analytics SDK for Android

A reusable, in-house Analytics SDK. Reliable, battery-efficient, offline-capable, designed
to scale to millions of events per day across thousands of apps.

## Modules

- `:analytics` — the library. Published as an AAR.
- `:sample` — a tiny Compose host that exercises every public method.

## Tech

Kotlin · Coroutines + Flow/SharedFlow · kotlinx.serialization · Retrofit + OkHttp · Room ·
Hilt (internal) · WorkManager · Min SDK 24, Target 34.

## Quick start

```kotlin
class MyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Analytics.initialize(
            this,
            AnalyticsConfig(
                writeKey = BuildConfig.ANALYTICS_KEY,
                endpoint = "https://analytics.example.com/",
                batchSize = 50,
                flushIntervalMs = 30_000,
                debug = BuildConfig.DEBUG,
            ),
        )
    }
}

Analytics.track("button_clicked", mapOf("screen" to "home"))
Analytics.identify("user-42", mapOf("plan" to "pro"))
Analytics.flush()
Analytics.optOut(true) // GDPR
```

## Architecture

```
track() → SharedFlow (DROP_OLDEST, 1024) → Enricher → Sampler → Room
                                                                  ↓
                                                            FlushScheduler
                                                          ┌──────┴──────┐
                                                          ▼             ▼
                                                  in-process loop   FlushWorker
                                                          └──────┬──────┘
                                                                 ▼
                                                       Uploader (Retrofit)
                                                                 ▼
                                                              backend
```

| Layer | Component | Responsibility |
|-------|-----------|----------------|
| Public API | `Analytics` (object) | Static facade, `AtomicReference` delegate, no-op until init |
| Public API | `AnalyticsConfig` | Immutable validated config, Builder for Java |
| Ingestion | `EventCollector` | `SharedFlow<RawEvent>`, non-suspending `offer`, bounded |
| Ingestion | `EventEnricher` | Stamps identity, session, device context |
| Ingestion | `EventPersister` | Writes to Room, enforces size + queue caps |
| Ingestion | `IngestionPipeline` | Single consumer coroutine on `Dispatchers.Default` |
| Storage | `EventDao` | Atomic claim/release via status field |
| Storage | `AnalyticsDatabase` | Room with migration policy |
| Network | `AnalyticsApi` | Retrofit interface |
| Network | OkHttp interceptors | Auth, gzip, UA, debug logging |
| Network | `Uploader` | Maps HTTP outcome → Success/Retry/Dead |
| Dispatch | `FlushScheduler` | In-process + WorkManager paths, mutex-guarded |
| Dispatch | `FlushWorker` | `HiltWorker`, OS-scheduled, respects Doze |
| Dispatch | `RetryPolicy` | Exponential backoff with full jitter, cap 1h, 10 attempts |
| Session | `SessionManager` | Timeout-based, persisted to Room |
| Identity | `IdentityManager` | SharedPreferences-backed anon/user IDs |
| Lifecycle | `AppLifecycleObserver` | Foreground/background hooks |
| Lifecycle | `ActivityScreenTracker` | Auto-screen events |
| Meta | `MetaReporter` | Self-instrumentation, slow cadence, no recursion |

## Key design decisions

### `<1ms public API`
`track()` does: opt-out check → `MetaCounters.incrementAndGet` → one allocation
(`RawEvent.Track`) → `SharedFlow.tryEmit`. No suspension, no locks, no I/O.

### Why SharedFlow, not Channel
`MutableSharedFlow.tryEmit` with `BufferOverflow.DROP_OLDEST` is non-suspending and bounded.
A bounded `Channel.trySend` returns failure on overflow, forcing us to layer our own drop
policy. SharedFlow gives this for free.

### In-memory buffer + persistent queue
SharedFlow exists only to hand off the caller thread to the consumer. The single source of
truth is Room. An event is considered durable once `EventPersister.persist` returns.
The microsecond window between `tryEmit` and the Room write is a deliberate trade-off for
the 1ms guarantee.

### Idempotency
Every event carries a client-generated UUIDv4 `eventId`, written to Room and sent to the
backend. If the network ACK is lost after the server accepted the batch, retry sends the
same IDs and the server dedupes. **The app being killed mid-flush cannot produce duplicates
on the server.**

### Crash recovery
At `start()`, the scheduler runs `resurrectInFlight()` — any row left in `IN_FLIGHT` from a
previous process is flipped back to `PENDING` with a fresh `nextAttemptAt`. Combined with
idempotent uploads, this guarantees zero loss under process kill.

### Schema evolution
- **New event variant**: add a `@SerialName("…")` data class to the sealed hierarchy. Old
  queued rows still deserialize because they carry the old `type`. New SDK can deserialize
  new rows it wrote itself.
- **New field on existing variant**: `ignoreUnknownKeys = true` makes old-SDK-reading-new
  safe. New-SDK-reading-old works as long as the field has a default.
- **Destructive change**: gate on `EventEntity.schemaVersion`. Older rows can be migrated
  via a Room `Migration` or, if migration is impossible, marked DEAD with a meta count.

### Hilt
Used internally so the library has clean wiring. The facade can build the graph manually
when the host isn't Hilt-aware (see `AnalyticsBootstrap.buildManual`). Hosts that *do* use
Hilt can grab the client via `AnalyticsEntryPoint`. **Hilt is not a requirement for
consumers** — that would be unfriendly for a library.

### Concurrency model
| Stage | Dispatcher |
|-------|-----------|
| `track()` | Caller's thread (non-blocking) |
| Enrichment, sampling | `Dispatchers.Default` |
| Room I/O | `Dispatchers.IO` (Room's own executor) |
| Network | `Dispatchers.IO` |
| WorkManager Worker | Framework executor |

Library-owned `CoroutineScope(SupervisorJob() + Dispatchers.Default)` — independent of host
lifecycle. Uncaught exceptions go to a `CoroutineExceptionHandler` that logs and counts;
they never crash the host.

### Battery / data
- `gzip` request bodies (5-10× smaller for JSON batches).
- WorkManager periodic flush respects Doze/App Standby — OS decides when to run.
- Expedited one-shot on app background — catches the user who closes the app right after
  generating events.
- Coalesced signal: a burst of N events triggers one flush, not N.

### Privacy
- Anonymous ID generated lazily and stored in SharedPreferences.
- `optOut(true)` immediately stops accepting events AND deletes the queue.
- `deleteAllData()` clears events, sessions, traits, and rotates the anon ID.
- `PropertyConverter` rejects unknown types (won't `toString()` a domain object that might
  contain PII).
- Region-aware endpoints (`AnalyticsConfig.dataResidency`) for data residency.

### Backpressure
- Producer side: `SharedFlow` drop-oldest at 1024 entries. Caller never blocks.
- Persist side: per-event size cap (`maxEventBytes`, default 32 KB) — defends against a
  caller stuffing 10 MB into a property.
- Queue cap (`maxQueueSize`, default 10 000): when full, drop oldest 5% per insertion to
  make room.

### What happens during a 7-day backend outage
- WorkManager periodically tries with exponential backoff; most retries return retryable.
- Events accumulate up to `maxQueueSize`, then oldest are dropped (counted as meta).
- After `MAX_ATTEMPTS = 10` per event, rows are marked DEAD and purged after
  `deadEventRetentionMs` (default 7 days).
- Result: bounded memory, bounded disk, zero crashes, partial data loss surfaced via meta.

### Meta-analytics without recursion
`MetaCounters` is a bag of atomics. `MetaReporter` snapshots them on a 15 min cadence and
emits a single `sdk_health` event through the same `EventCollector`. The meta event itself
increments `events_received`; that's fine — it's counted in the *next* snapshot. No
exponential growth.

## Distribution

- AAR built via `:analytics:assembleRelease`.
- Maven Central via the `maven-publish` plugin (not wired in this scaffold; add coordinates
  to `gradle.properties` and apply `com.vanniktech.maven.publish`).
- Semantic versioning: `MAJOR.MINOR.PATCH`. Public API surface is `:analytics`'s
  `com.raj.analytics.api`, `com.raj.analytics.config`, and the `Analytics` object —
  changes here bump MAJOR. Internal classes are in `internal/` packages and marked
  `internal` visibility where possible.

## Testing

- `PropertyConverterTest` — boundary conversion correctness.
- `RetryPolicyTest` — backoff bounds.
- `AnalyticsConfigTest` — input validation.
- `EventCollectorTest` — flow semantics, non-blocking offer (uses Turbine).
- `EventDaoTest` — Room in-memory; verifies atomic claim, resurrection, drop-oldest.

To add integration tests:
- MockWebServer for the network layer.
- Robolectric for WorkManager (`WorkManagerTestInitHelper`).

## Trade-offs considered and rejected

| Considered | Rejected because |
|------------|------------------|
| File-based queue (one file per batch) | Room gives atomic claim + indexed query for free; file fsync per write is slower than a Room transaction |
| OkHttp directly (skip Retrofit) | We'd save ~50KB but lose type safety + mockability; we already pull OkHttp |
| Eager init via ContentProvider | Hidden init makes debugging painful and forbids per-app config; explicit `Analytics.initialize` is honest |
| Suspending `track()` | Violates the <1ms guarantee and makes the API awkward from non-coroutine call sites (e.g., Java) |
| Channel-based ingestion | `trySend` failure semantics force manual drop policy; SharedFlow has it built-in |
| Per-event retry attempt count vs per-batch | Per-event lets a single bad event poison a batch only once; per-batch would mark good events as failed |

## Future extensions

- **Multi-destination fanout** — split downstream of the enricher into N persisters/uploaders.
- **Real-time streaming** — switch transport from POST batch to WebSocket for hot events.
- **On-device aggregation** — pre-aggregate identical events into a count+lastSeen row
  before persist; bandwidth win for high-frequency telemetry.
- **A/B testing hooks** — expose `Analytics.experiment("name", variant)` and stamp variant
  on every subsequent event for the session.
- **Compose-native helpers** — `Modifier.trackTap("name")`, `LaunchedEffect`-based screen
  tracker for Compose navigation.