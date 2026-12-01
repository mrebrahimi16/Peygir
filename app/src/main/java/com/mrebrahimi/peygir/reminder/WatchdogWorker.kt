package com.mrebrahimi.peygir.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.R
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
                        isMissed = true
                    )
                    val updated = reminder.copy(lastFiredEpochMillis = now.toEpochMilli())
                    dao.update(updated)
                    AlarmScheduler.scheduleNext(applicationContext, updated)
                    continue
                }
            }
            AlarmScheduler.scheduleNext(applicationContext, reminder)
        }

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