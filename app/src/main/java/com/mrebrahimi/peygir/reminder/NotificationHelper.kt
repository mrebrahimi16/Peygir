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
import com.mrebrahimi.peygir.data.AlarmNameVisibility

object NotificationHelper {
    const val CHANNEL_ID = "peygir_alarms_v3"
    const val CHANNEL_MISSED_ID = "peygir_missed_v1"
    const val CHANNEL_COUNTERS_ID = "peygir_day_counters_v1"
    const val EXTRA_REMINDER_ID = "extra_reminder_id"
    const val EXTRA_ALARM_TITLE = "extra_alarm_title"
    const val EXTRA_ALARM_BODY = "extra_alarm_body"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.deleteNotificationChannel("peygir_alarms_v2")

        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_desc)
                enableVibration(false)
                setSound(null, null)
                setBypassDnd(true)
            }
            manager.createNotificationChannel(channel)
        }

        if (manager.getNotificationChannel(CHANNEL_MISSED_ID) == null) {
            val notifSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val missedChannel = NotificationChannel(
                CHANNEL_MISSED_ID,
                context.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_desc)
                enableVibration(true)
                setSound(notifSound, audioAttrs)
            }
            manager.createNotificationChannel(missedChannel)
        }

        if (manager.getNotificationChannel(CHANNEL_COUNTERS_ID) == null) {
            val countersChannel = NotificationChannel(
                CHANNEL_COUNTERS_ID,
                context.getString(R.string.counter_notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.counter_notif_channel_desc)
                enableVibration(false)
                setSound(null, null)
            }
            manager.createNotificationChannel(countersChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun formatAlarmContent(
        context: Context,
        title: String,
        body: String,
        visibility: AlarmNameVisibility
    ): Pair<String, String> {
        return when (visibility) {
            AlarmNameVisibility.FULL -> title to body
            AlarmNameVisibility.PREFIX -> {
                val trimmed = title.trim()
                val maskedTitle = if (trimmed.length <= 3) trimmed else "${trimmed.take(3)}…"
                maskedTitle to context.getString(R.string.reminder_alarm_generic_body)
            }
            AlarmNameVisibility.HIDDEN -> {
                context.getString(R.string.reminder_alarm_generic_title) to
                    context.getString(R.string.reminder_alarm_generic_body)
            }
        }
    }

    fun showReminderNotification(
        context: Context,
        reminderId: Long,
        title: String,
        body: String,
        isMissed: Boolean = false,
        visibility: AlarmNameVisibility = AlarmNameVisibility.FULL
    ) {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return

        val (maskedTitle, maskedBody) = formatAlarmContent(context, title, body, visibility)
        val displayTitle = if (isMissed) {
            context.getString(R.string.notif_missed_prefix, maskedTitle)
        } else {
            maskedTitle
        }

        val alarmIntent = Intent(context, AlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_NO_USER_ACTION
            putExtra(EXTRA_REMINDER_ID, reminderId)
            putExtra(EXTRA_ALARM_TITLE, displayTitle)
            putExtra(EXTRA_ALARM_BODY, maskedBody)
        }
        val alarmPi = PendingIntent.getActivity(
            context,
            reminderId.toInt(),
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val useSilentAlarmChannel = !isMissed && reminderId != -888L
        val channelId = if (useSilentAlarmChannel) CHANNEL_ID else CHANNEL_MISSED_ID
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_nav_reminders)
            .setContentTitle(displayTitle)
            .setContentText(maskedBody)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(alarmPi)

        if (useSilentAlarmChannel) {
            builder.setSilent(true)
            if (!AlarmRinger.isCallOrRingtoneActive(context)) {
                builder.setFullScreenIntent(alarmPi, true)
            }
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

    fun showDayCountersNotification(context: Context, lines: List<String>) {
        if (lines.isEmpty()) return
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return

        val openIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        } ?: return
        val openPi = PendingIntent.getActivity(
            context,
            9901,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val inbox = NotificationCompat.InboxStyle()
        lines.forEach { inbox.addLine(it) }

        val builder = NotificationCompat.Builder(context, CHANNEL_COUNTERS_ID)
            .setSmallIcon(R.drawable.ic_nav_reminders)
            .setContentTitle(context.getString(R.string.counter_notif_title))
            .setContentText(lines.first())
            .setStyle(inbox)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setAutoCancel(true)
            .setContentIntent(openPi)

        NotificationManagerCompat.from(context).notify(-9901, builder.build())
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