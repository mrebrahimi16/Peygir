package com.mrebrahimi.peygir.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.mrebrahimi.peygir.R

object NotificationHelper {
    const val CHANNEL_ID = "peygir_alarms_v2"
    const val EXTRA_REMINDER_ID = "extra_reminder_id"
    const val EXTRA_ALARM_TITLE = "extra_alarm_title"
    const val EXTRA_ALARM_BODY = "extra_alarm_body"

    private val VIBRATION_PATTERN = longArrayOf(0L, 600L, 400L, 600L, 400L, 800L)

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_desc)
            enableVibration(true)
            vibrationPattern = VIBRATION_PATTERN
            setSound(alarmSound, audioAttrs)
            setBypassDnd(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun showReminderNotification(
        context: Context,
        reminderId: Long,
        title: String,
        body: String,
        isMissed: Boolean = false
    ) {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return

        val displayTitle = if (isMissed) {
            context.getString(R.string.notif_missed_prefix, title)
        } else {
            title
        }

        val alarmIntent = Intent(context, AlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_REMINDER_ID, reminderId)
            putExtra(EXTRA_ALARM_TITLE, displayTitle)
            putExtra(EXTRA_ALARM_BODY, body)
        }
        val alarmPi = PendingIntent.getActivity(
            context,
            reminderId.toInt(),
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nav_reminders)
            .setContentTitle(displayTitle)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVibrate(VIBRATION_PATTERN)
            .setAutoCancel(true)
            .setContentIntent(alarmPi)

        if (!isMissed && reminderId != -888L) {
            builder.setFullScreenIntent(alarmPi, true)
        }

        if (reminderId > 0L) {
            builder.addAction(
                0,
                context.getString(R.string.notif_action_done),
                actionPendingIntent(context, reminderId, ReminderActionReceiver.ACTION_DONE, 1)
            )
            builder.addAction(
                0,
                context.getString(R.string.notif_action_snooze_10m),
                actionPendingIntent(context, reminderId, ReminderActionReceiver.ACTION_SNOOZE_10M, 2)
            )
            builder.addAction(
                0,
                context.getString(R.string.notif_action_snooze_1h),
                actionPendingIntent(context, reminderId, ReminderActionReceiver.ACTION_SNOOZE_1H, 3)
            )
        }

        NotificationManagerCompat.from(context).notify(reminderId.toInt(), builder.build())
    }

    private fun actionPendingIntent(
        context: Context,
        reminderId: Long,
        action: String,
        slot: Int
    ): PendingIntent {
        val intent = Intent(context, ReminderActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_REMINDER_ID, reminderId)
        }
        val requestCode = (reminderId.toInt() * 10) + slot
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}