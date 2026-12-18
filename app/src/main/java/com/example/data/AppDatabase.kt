package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AlarmEntity::class,
        WakeSessionEntity::class,
        SleepSessionEntity::class,
        SleepSoundEventEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sleep_sessions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `startedAtMillis` INTEGER NOT NULL,
                        `endedAtMillis` INTEGER NOT NULL,
                        `durationSeconds` INTEGER NOT NULL,
                        `qualityScore` INTEGER NOT NULL,
                        `qualityLabel` TEXT NOT NULL,
                        `quietPercent` INTEGER NOT NULL,
                        `snoreCount` INTEGER NOT NULL,
                        `movementCount` INTEGER NOT NULL,
                        `noiseCount` INTEGER NOT NULL,
                        `avgNoiseFloorDb` REAL NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sleep_sound_events` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `sessionId` INTEGER NOT NULL,
                        `categoryName` TEXT NOT NULL,
                        `peakDb` REAL NOT NULL,
                        `durationMillis` INTEGER NOT NULL,
                        `timestampMillis` INTEGER NOT NULL,
                        FOREIGN KEY(`sessionId`) REFERENCES `sleep_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sleep_sound_events_sessionId` ON `sleep_sound_events` (`sessionId`)"
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `sleep_sessions` ADD COLUMN `statusNote` TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `alarms` ADD COLUMN `skipUntilMillis` INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sleep_sessions` ADD COLUMN `coughCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `sleep_sessions` ADD COLUMN `speechCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `sleep_sessions` ADD COLUMN `adverseCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `sleep_sound_events` ADD COLUMN `audioClipPath` TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "alvorada_database"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
