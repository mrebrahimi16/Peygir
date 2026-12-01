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
        Reminder::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class PeygirDatabase : RoomDatabase() {
    abstract fun tagDao(): TagDao
    abstract fun purchaseDao(): PurchaseDao
    abstract fun reminderDao(): ReminderDao

    fun checkpointWal() {
        openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getInt(0)
            }
        }
    }

    companion object {
        const val DB_NAME = "peygir.db"

        val ALL_MIGRATIONS: Array<Migration> = emptyArray()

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