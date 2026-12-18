package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [MonitorSnapshotEntity::class],
    version = 7,
    exportSchema = false,
)
@TypeConverters(DirectionConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun monitorSnapshotDao(): MonitorSnapshotDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE monitor_snapshots ADD COLUMN monitorPreset TEXT NOT NULL DEFAULT 'VODAFONE_RED'"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE monitor_snapshots ADD COLUMN counterKey TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "UPDATE monitor_snapshots SET counterKey = monitorPreset WHERE counterKey = ''"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS custom_counters (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        counterKey TEXT NOT NULL,
                        name TEXT NOT NULL,
                        url TEXT NOT NULL,
                        cssSelector TEXT NOT NULL,
                        includeInParallel INTEGER NOT NULL,
                        createdAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        // SQLite stores all INTEGER values as 64-bit signed integers; schema affinity is unchanged for Long
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // No-op migration preserving all existing snapshot and custom counter records
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_monitor_snapshots_counterKey_timestampMs ON monitor_snapshots(counterKey, timestampMs)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_monitor_snapshots_timestampMs ON monitor_snapshots(timestampMs)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_custom_counters_counterKey ON custom_counters(counterKey)"
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    DELETE FROM custom_counters
                    WHERE id NOT IN (
                        SELECT MIN(id) FROM custom_counters GROUP BY counterKey
                    )
                    """.trimIndent()
                )
                db.execSQL("DROP INDEX IF EXISTS index_custom_counters_counterKey")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_custom_counters_counterKey ON custom_counters(counterKey)"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS custom_counters")
                db.execSQL(
                    "DELETE FROM monitor_snapshots WHERE counterKey NOT IN ('VODAFONE_RED', 'VODAFONE_FLEX')"
                )
            }
        }

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "red_counter_monitor.db",
            )
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                )
                .build()
    }
}
