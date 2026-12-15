package com.mrebrahimi.peygir.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.core.PersianText
import com.mrebrahimi.peygir.data.ReminderStatus
import com.mrebrahimi.peygir.data.RepeatUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getLongExtra(NotificationHelper.EXTRA_REMINDER_ID, -1L)
        if (reminderId == AlarmScheduler.DEBUG_TEST_REMINDER_ID) {
            NotificationHelper.showReminderNotification(
                context = context,
                reminderId = reminderId,
                title = context.getString(R.string.debug_test_notif_title),
                body = context.getString(R.string.debug_test_notif_body)
            )
            return
        }
        if (reminderId <= 0L) return

        val offsetDays = intent.getIntExtra(AlarmScheduler.EXTRA_OFFSET_DAYS, 0)
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = (context.applicationContext as PeygirApp).database
                val dao = db.reminderDao()
                val reminder = dao.getById(reminderId) ?: return@launch
                if (reminder.status == ReminderStatus.DONE || reminder.status == ReminderStatus.DISMISSED) {
                    return@launch
                }

                val body = if (offsetDays > 0) {
                    context.getString(
                        R.string.notif_advance_body,
                        PersianText.toPersianDigits(offsetDays.toString())
                    )
                } else {
                    reminder.note.ifBlank { context.getString(R.string.notif_due_now) }
                }

                NotificationHelper.showReminderNotification(
                    context = context,
                    reminderId = reminder.id,
                    title = reminder.title,
                    body = body,
                    visibility = reminder.alarmNameVisibility
                )

                val now = System.currentTimeMillis()
                val clearedSnooze = if (reminder.status == ReminderStatus.SNOOZED) {
                    if (reminder.repeatUnit == RepeatUnit.NONE) ReminderStatus.PENDING else ReminderStatus.PENDING
                } else {
                    reminder.status
                }
                val updated = reminder.copy(
                    status = clearedSnooze,
                    snoozedUntil = null,
                    lastFiredEpochMillis = now
                )
                dao.update(updated)
                AlarmScheduler.scheduleNext(context, updated)
            } finally {
                pendingResult.finish()
            }
        }
    }
}