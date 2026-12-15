package com.github.toober77.smartreminder.data

import android.content.Context
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.github.toober77.smartreminder.schedule.RuleCodec
import com.github.toober77.smartreminder.schedule.RuleType
import com.github.toober77.smartreminder.schedule.ScheduleRule

@Database(entities = [Reminder::class], version = 2, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun reminderDao(): ReminderDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "smart_reminder.db")
                .addMigrations(MIGRATION_1_2)
                .build().also { instance = it }
        }

        /**
         * v1.0.0 → v1.0.1：新增 rules 欄位，並把每則舊提醒的排程轉成一條「重複」規則（舊版行為都是重複）。
         * 舊欄位保留不動。
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE reminders ADD COLUMN rules TEXT NOT NULL DEFAULT ''")
                db.query(
                    "SELECT id, mode, onceAt, intervalMinutes, dailyTimes, weekdays, windowStart, windowEnd, endEpochDay, anchorAt FROM reminders",
                ).use { c ->
                    while (c.moveToNext()) {
                        fun longOrNull(i: Int): Long? = if (c.isNull(i)) null else c.getLong(i)
                        fun intOrNull(i: Int): Int? = if (c.isNull(i)) null else c.getInt(i)
                        val id = c.getLong(0)
                        val anchor = c.getLong(9)
                        val rule: ScheduleRule? = when (c.getString(1)) {
                            "ONCE" -> longOrNull(2)?.let { ScheduleRule(id = 1, type = RuleType.AT, onceAt = it, anchorAt = anchor) }
                            "INTERVAL" -> ScheduleRule(
                                id = 1, type = RuleType.INTERVAL, repeat = true, intervalMinutes = c.getInt(3),
                                weekdays = c.getInt(5), windowStart = intOrNull(6), windowEnd = intOrNull(7),
                                endEpochDay = longOrNull(8), anchorAt = anchor,
                            )
                            "DAILY_TIMES" -> ScheduleRule(
                                id = 1, type = RuleType.TIMES, repeat = true,
                                times = c.getString(4).orEmpty().split(',').mapNotNull { it.trim().toIntOrNull() },
                                weekdays = c.getInt(5), endEpochDay = longOrNull(8), anchorAt = anchor,
                            )
                            else -> null
                        }
                        if (rule != null) {
                            db.execSQL("UPDATE reminders SET rules = ? WHERE id = ?", arrayOf<Any>(RuleCodec.encode(listOf(rule)), id))
                        }
                    }
                }
            }
        }
    }
}
