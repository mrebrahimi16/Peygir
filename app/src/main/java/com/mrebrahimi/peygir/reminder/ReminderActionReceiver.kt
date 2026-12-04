package com.mrebrahimi.peygir.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.data.ReminderActionLog
import com.mrebrahimi.peygir.data.ReminderActionType
import com.mrebrahimi.peygir.data.ReminderStatus
import com.mrebrahimi.peygir.data.RepeatUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getLongExtra(NotificationHelper.EXTRA_REMINDER_ID, -1L)
        if (reminderId <= 0L) return

        AlarmRinger.stop()
        NotificationManagerCompat.from(context).cancel(reminderId.toInt())

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = (context.applicationContext as PeygirApp).database
                val dao = db.reminderDao()
                val reminder = dao.getById(reminderId) ?: return@launch

                when (intent.action) {
                    ACTION_DONE -> {
                        if (reminder.repeatUnit == RepeatUnit.NONE) {
                            dao.update(reminder.copy(status = ReminderStatus.DONE, snoozedUntil = null))
                            AlarmScheduler.cancel(context, reminder.id)
                        } else {
                            val updated = reminder.copy(status = ReminderStatus.PENDING, snoozedUntil = null)
                            dao.update(updated)
                            AlarmScheduler.scheduleNext(context, updated)
                        }
                    }
                    ACTION_SNOOZE_10M -> snooze(context, dao, reminder, 10 * 60_000L)
                    ACTION_SNOOZE_1H -> snooze(context, dao, reminder, 60 * 60_000L)
                    ACTION_SNOOZE_TOMORROW -> snooze(context, dao, reminder, 24 * 60 * 60_000L)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun snooze(
        context: Context,
        dao: com.mrebrahimi.peygir.data.ReminderDao,
        reminder: com.mrebrahimi.peygir.data.Reminder,
        delayMillis: Long
    ) {
        val now = System.currentTimeMillis()
        val today = JalaliDate.today()
        val db = (context.applicationContext as PeygirApp).database
        db.reminderLogDao().insert(
            ReminderActionLog(
                reminderId = reminder.id,
                reminderTitle = reminder.title,
                repeatUnit = reminder.repeatUnit,
                actionType = ReminderActionType.POSTPONED,
                reasonKey = "NOTIFICATION",
                reasonText = context.getString(R.string.reason_from_notification),
                epochMillis = now,
                jy = today.year,
                jm = today.month,
                jd = today.day
            )
        )
        val updated = reminder.copy(
            status = ReminderStatus.SNOOZED,
            snoozedUntil = now + delayMillis
        )
        dao.update(updated)
        AlarmScheduler.scheduleNext(context, updated)
    }

    companion object {
        const val ACTION_DONE = "com.mrebrahimi.peygir.ACTION_DONE"
        const val ACTION_SNOOZE_10M = "com.mrebrahimi.peygir.ACTION_SNOOZE_10M"
        const val ACTION_SNOOZE_1H = "com.mrebrahimi.peygir.ACTION_SNOOZE_1H"
        const val ACTION_SNOOZE_TOMORROW = "com.mrebrahimi.peygir.ACTION_SNOOZE_TOMORROW"
    }
}