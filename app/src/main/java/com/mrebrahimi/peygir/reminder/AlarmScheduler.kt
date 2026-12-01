package com.mrebrahimi.peygir.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.data.Reminder
import java.time.Instant

object AlarmScheduler {
    const val DEBUG_TEST_REMINDER_ID = -999L
    const val EXTRA_OFFSET_DAYS = "extra_offset_days"

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return am.canScheduleExactAlarms()
    }

    fun scheduleNext(context: Context, reminder: Reminder): Boolean {
        val trigger = RecurrenceEngine.nextNotificationTrigger(reminder, Instant.now())
        if (trigger == null) {
            cancel(context, reminder.id)
            return false
        }
        if (!canScheduleExactAlarms(context)) {
            return false
        }
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = alarmPendingIntent(context, reminder.id, trigger.offsetDays)
        am.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            trigger.fireInstant.toEpochMilli(),
            pi
        )
        return true
    }

    fun cancel(context: Context, reminderId: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(alarmPendingIntent(context, reminderId, 0))
    }

    fun scheduleDebugTestInOneMinute(context: Context): Boolean {
        if (!canScheduleExactAlarms(context)) return false
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = alarmPendingIntent(context, DEBUG_TEST_REMINDER_ID, 0)
        am.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            System.currentTimeMillis() + 60_000L,
            pi
        )
        return true
    }

    suspend fun rescheduleAll(context: Context) {
        val db = (context.applicationContext as PeygirApp).database
        val active = db.reminderDao().getActiveReminders()
        for (reminder in active) {
            scheduleNext(context, reminder)
        }
    }

    private fun alarmPendingIntent(
        context: Context,
        reminderId: Long,
        offsetDays: Int
    ): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(NotificationHelper.EXTRA_REMINDER_ID, reminderId)
            putExtra(EXTRA_OFFSET_DAYS, offsetDays)
        }
        return PendingIntent.getBroadcast(
            context,
            reminderId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}