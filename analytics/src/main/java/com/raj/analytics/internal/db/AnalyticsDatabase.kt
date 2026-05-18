package com.raj.analytics.internal.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Schema evolution policy:
 *  - Adding a column: bump [version], write a [Migration] that ALTER TABLEs with a default.
 *  - Adding an event type: no DB change — payloadJson holds the full event; the new SDK
 *    just needs to know how to deserialize it. Older queued events keep their old `type`.
 *  - Removing a field from a payload: ignoreUnknownKeys in [com.raj.analytics.internal.serialization.AnalyticsJson]
 *    means old payloads decode fine.
 *
 * For destructive schema changes, gate on [EventEntity.schemaVersion]: rows with an older
 * version that cannot be migrated in-place get marked DEAD and counted as meta loss.
 */
@Database(
    entities = [EventEntity::class, SessionEntity::class, UserPropertyEntity::class],
    version = 1,
    exportSchema = true,
)
internal abstract class AnalyticsDatabase : RoomDatabase() {
    abstract fun eventDao(): EventDao
    abstract fun sessionDao(): SessionDao
    abstract fun userPropertyDao(): UserPropertyDao

    companion object {
        private const val DB_NAME = "your_analytics.db"

        fun create(context: Context): AnalyticsDatabase =
            Room.databaseBuilder(context, AnalyticsDatabase::class.java, DB_NAME)
                .addMigrations(*ALL_MIGRATIONS)
                .fallbackToDestructiveMigrationOnDowngrade()
                .build()

        // Add Migration(N, N+1) entries here as the schema evolves.
        private val ALL_MIGRATIONS: Array<Migration> = emptyArray()
    }
}