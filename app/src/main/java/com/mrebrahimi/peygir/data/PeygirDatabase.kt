package com.mrebrahimi.peygir.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@Database(
    entities = [
        MajorTag::class,
        Subtag::class,
        Purchase::class,
        Reminder::class,
        DayLog::class,
        NoteEntry::class,
        ShoppingTrip::class,
        ReminderActionLog::class,
        DayCounter::class,
        DayCounterLog::class
    ],
    version = 10,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class PeygirDatabase : RoomDatabase() {
    abstract fun tagDao(): TagDao
    abstract fun purchaseDao(): PurchaseDao
    abstract fun reminderDao(): ReminderDao
    abstract fun dayLogDao(): DayLogDao
    abstract fun noteDao(): NoteDao
    abstract fun shoppingTripDao(): ShoppingTripDao
    abstract fun reminderLogDao(): ReminderLogDao
    abstract fun dayCounterDao(): DayCounterDao

    fun checkpointWal() {
        openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getInt(0)
            }
        }
    }

    companion object {
        const val DB_NAME = "peygir.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `day_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `epoch_millis` INTEGER NOT NULL,
                        `jy` INTEGER NOT NULL,
                        `jm` INTEGER NOT NULL,
                        `jd` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_day_logs_jy_jm_jd` ON `day_logs` (`jy`, `jm`, `jd`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_day_logs_epoch_millis` ON `day_logs` (`epoch_millis`)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `notes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `body` TEXT NOT NULL,
                        `updated_epoch_millis` INTEGER NOT NULL,
                        `updated_jy` INTEGER NOT NULL,
                        `updated_jm` INTEGER NOT NULL,
                        `updated_jd` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_updated_epoch_millis` ON `notes` (`updated_epoch_millis`)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `shopping_trips` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `store_name` TEXT NOT NULL,
                        `epoch_millis` INTEGER NOT NULL,
                        `jy` INTEGER NOT NULL,
                        `jm` INTEGER NOT NULL,
                        `jd` INTEGER NOT NULL,
                        `note` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_shopping_trips_jy_jm_jd` ON `shopping_trips` (`jy`, `jm`, `jd`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_shopping_trips_epoch_millis` ON `shopping_trips` (`epoch_millis`)")
                db.execSQL("ALTER TABLE `purchases` ADD COLUMN `trip_id` INTEGER DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchases_trip_id` ON `purchases` (`trip_id`)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `purchases` ADD COLUMN `item_status` TEXT NOT NULL DEFAULT 'BOUGHT'")
                db.execSQL("ALTER TABLE `purchases` ADD COLUMN `was_planned` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `shopping_trips` ADD COLUMN `channel` TEXT NOT NULL DEFAULT 'IN_PERSON'")
                db.execSQL("ALTER TABLE `shopping_trips` ADD COLUMN `trip_status` TEXT NOT NULL DEFAULT 'COMPLETED'")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `reminder_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `reminder_id` INTEGER NOT NULL,
                        `reminder_title` TEXT NOT NULL,
                        `repeat_unit` TEXT NOT NULL,
                        `action_type` TEXT NOT NULL,
                        `reason_key` TEXT NOT NULL,
                        `reason_text` TEXT NOT NULL,
                        `epoch_millis` INTEGER NOT NULL,
                        `jy` INTEGER NOT NULL,
                        `jm` INTEGER NOT NULL,
                        `jd` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_reminder_logs_reminder_id` ON `reminder_logs` (`reminder_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_reminder_logs_epoch_millis` ON `reminder_logs` (`epoch_millis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_reminder_logs_jy_jm_jd` ON `reminder_logs` (`jy`, `jm`, `jd`)")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE purchases ADD COLUMN tags TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `day_counters` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `start_epoch_millis` INTEGER NOT NULL,
                        `start_jy` INTEGER NOT NULL,
                        `start_jm` INTEGER NOT NULL,
                        `start_jd` INTEGER NOT NULL,
                        `is_active` INTEGER NOT NULL,
                        `notify_daily` INTEGER NOT NULL,
                        `stopped_jy` INTEGER,
                        `stopped_jm` INTEGER,
                        `stopped_jd` INTEGER
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_day_counters_is_active` ON `day_counters` (`is_active`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_day_counters_start_epoch_millis` ON `day_counters` (`start_epoch_millis`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `day_counter_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `counter_id` INTEGER NOT NULL,
                        `counter_title` TEXT NOT NULL,
                        `event_type` TEXT NOT NULL,
                        `streak_days` INTEGER NOT NULL,
                        `start_jy` INTEGER NOT NULL,
                        `start_jm` INTEGER NOT NULL,
                        `start_jd` INTEGER NOT NULL,
                        `end_jy` INTEGER NOT NULL,
                        `end_jm` INTEGER NOT NULL,
                        `end_jd` INTEGER NOT NULL,
                        `epoch_millis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_day_counter_logs_counter_id` ON `day_counter_logs` (`counter_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_day_counter_logs_epoch_millis` ON `day_counter_logs` (`epoch_millis`)")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `reminders` ADD COLUMN `alarm_name_visibility` TEXT NOT NULL DEFAULT 'FULL'")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `reminders` ADD COLUMN `is_unscheduled` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10
        )

        @Volatile
        private var INSTANCE: PeygirDatabase? = null

        fun getInstance(context: Context): PeygirDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        fun closeAndReset() {
            synchronized(this) {
                INSTANCE?.close()
                INSTANCE = null
            }
        }

        private fun buildDatabase(appContext: Context): PeygirDatabase {
            lateinit var db: PeygirDatabase
            db = Room.databaseBuilder(appContext, PeygirDatabase::class.java, DB_NAME)
                .addMigrations(*ALL_MIGRATIONS)
                .addCallback(object : Callback() {
                    override fun onCreate(sqliteDb: SupportSQLiteDatabase) {
                        super.onCreate(sqliteDb)
                        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                            DefaultTagSeeder.seedIfEmpty(db.tagDao())
                        }
                    }
                })
                .build()
            return db
        }
    }
}