package com.mrebrahimi.peygir.reminder

import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.lifecycleScope
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.core.PersianText
import com.mrebrahimi.peygir.data.ReminderStatus
import com.mrebrahimi.peygir.data.RepeatUnit
import com.mrebrahimi.peygir.databinding.ActivityAlarmBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime

class AlarmActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAlarmBinding
    private var reminderId: Long = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        binding = ActivityAlarmBinding.inflate(layoutInflater)
        setContentView(binding.root)

        reminderId = intent.getLongExtra(NotificationHelper.EXTRA_REMINDER_ID, -1L)
        val title = intent.getStringExtra(NotificationHelper.EXTRA_ALARM_TITLE).orEmpty()
        val body = intent.getStringExtra(NotificationHelper.EXTRA_ALARM_BODY).orEmpty()

        val now = LocalTime.now()
        val timeRaw = "%02d:%02d".format(now.hour, now.minute)
        binding.tvAlarmTime.text = PersianText.toPersianDigits(timeRaw)
        binding.tvAlarmTitle.text = title
        binding.tvAlarmBody.text = body

        if (reminderId <= 0L) {
            binding.btnAlarmSnooze10m.visibility = View.GONE
            binding.btnAlarmSnooze1h.visibility = View.GONE
        }

        AlarmRinger.start(this)

        binding.btnAlarmClose.setOnClickListener { handleClose() }
        binding.btnAlarmSnooze10m.setOnClickListener { handleSnooze(10 * 60_000L) }
        binding.btnAlarmSnooze1h.setOnClickListener { handleSnooze(60 * 60_000L) }
    }

    private fun handleClose() {
        AlarmRinger.stop()
        NotificationManagerCompat.from(this).cancel(reminderId.toInt())

        if (reminderId <= 0L) {
            finish()
            return
        }

        val db = (applicationContext as PeygirApp).database
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                val reminder = db.reminderDao().getById(reminderId) ?: return@withContext
                if (reminder.repeatUnit == RepeatUnit.NONE) {
                    db.reminderDao().update(reminder.copy(status = ReminderStatus.DONE, snoozedUntil = null))
                    AlarmScheduler.cancel(this@AlarmActivity, reminder.id)
                } else {
                    val updated = reminder.copy(
                        status = ReminderStatus.PENDING,
                        snoozedUntil = null,
                        lastFiredEpochMillis = System.currentTimeMillis()
                    )
                    db.reminderDao().update(updated)
                    AlarmScheduler.scheduleNext(this@AlarmActivity, updated)
                }
            }
            finish()
        }
    }

    private fun handleSnooze(delayMillis: Long) {
        AlarmRinger.stop()
        NotificationManagerCompat.from(this).cancel(reminderId.toInt())

        if (reminderId <= 0L) {
            finish()
            return
        }

        val db = (applicationContext as PeygirApp).database
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                val reminder = db.reminderDao().getById(reminderId) ?: return@withContext
                val updated = reminder.copy(
                    status = ReminderStatus.SNOOZED,
                    snoozedUntil = System.currentTimeMillis() + delayMillis
                )
                db.reminderDao().update(updated)
                AlarmScheduler.scheduleNext(this@AlarmActivity, updated)
            }
            finish()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        AlarmRinger.stop()
    }
}