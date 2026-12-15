package com.mrebrahimi.peygir.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.adviser.AdviserStateStore
import com.mrebrahimi.peygir.adviser.SmartAdviserEngine
import com.mrebrahimi.peygir.core.DayCounterFormatter
import com.mrebrahimi.peygir.core.JalaliDate
import java.time.Instant
import java.util.concurrent.TimeUnit

class WatchdogWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = (applicationContext as PeygirApp).database
        val dao = db.reminderDao()
        val now = Instant.now()
        val active = dao.getActiveReminders()

        for (reminder in active) {
            val checkAfter = Instant.ofEpochMilli(reminder.lastFiredEpochMillis ?: 0L)
            val expected = RecurrenceEngine.nextNotificationTrigger(reminder, checkAfter)
            if (expected != null && !expected.fireInstant.isAfter(now)) {
                val lastFired = reminder.lastFiredEpochMillis ?: 0L
                if (lastFired < expected.fireInstant.toEpochMilli()) {
                    NotificationHelper.showReminderNotification(
                        context = applicationContext,
                        reminderId = reminder.id,
                        title = reminder.title,
                        body = reminder.note.ifBlank { applicationContext.getString(R.string.notif_due_now) },
                        isMissed = true,
                        visibility = reminder.alarmNameVisibility
                    )
                    val updated = reminder.copy(lastFiredEpochMillis = now.toEpochMilli())
                    dao.update(updated)
                    AlarmScheduler.scheduleNext(applicationContext, updated)
                    continue
                }
            }
            AlarmScheduler.scheduleNext(applicationContext, reminder)
        }

        // Daily Smart Adviser scan
        val today = JalaliDate.today()
        val todayKey = today.formatNumeric(persianDigits = false)
        val store = AdviserStateStore(applicationContext)
        if (store.getLastWatchdogNotifyDay() != todayKey) {
            val purchases = db.purchaseDao().getAllOrdered()
            val suggestions = SmartAdviserEngine.generateSuggestions(
                purchases = purchases,
                reminders = active,
                today = today,
                dismissedKeys = store.getDismissedKeys(),
                snoozedUntilMap = store.getSnoozedUntilMap(),
                nowMillis = now.toEpochMilli(),
                maxCount = 3
            )
            if (suggestions.isNotEmpty()) {
                NotificationHelper.showReminderNotification(
                    context = applicationContext,
                    reminderId = -888L,
                    title = applicationContext.getString(R.string.adviser_card_title),
                    body = suggestions.joinToString("، ") { it.itemName }
                )
                store.setLastWatchdogNotifyDay(todayKey)
            }
        }

        // Silent daily DayCounter reminder (no sound, no reject/postpone)
        val counterPrefs = applicationContext.getSharedPreferences("peygir_counter_prefs", Context.MODE_PRIVATE)
        if (counterPrefs.getString("last_notify_day", null) != todayKey) {
            val activeCounters = db.dayCounterDao().getAll().filter { it.isActive && it.notifyDaily }
            if (activeCounters.isNotEmpty()) {
                val lines = activeCounters.map { c ->
                    val days = DayCounterFormatter.elapsedDays(
                        JalaliDate(c.startJy, c.startJm, c.startJd),
                        today
                    )
                    "${c.title}: ${DayCounterFormatter.formatElapsedPersian(days)}"
                }
                NotificationHelper.showDayCountersNotification(applicationContext, lines)
                counterPrefs.edit().putString("last_notify_day", todayKey).apply()
            }
        }

        com.mrebrahimi.peygir.widget.DayCounterWidgetProvider.updateAll(applicationContext)

        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "peygir_daily_watchdog"

        fun enqueueDaily(context: Context) {
            val req = PeriodicWorkRequestBuilder<WatchdogWorker>(24, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }
    }
}