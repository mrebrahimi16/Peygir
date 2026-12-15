package com.mrebrahimi.peygir.reminder

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.core.AppPrefs
import com.mrebrahimi.peygir.core.PasswordHasher
import com.mrebrahimi.peygir.core.PersianText
import com.mrebrahimi.peygir.data.AlarmNameVisibility
import com.mrebrahimi.peygir.data.ReminderActionType
import com.mrebrahimi.peygir.data.ReminderStatus
import com.mrebrahimi.peygir.data.RepeatUnit
import com.mrebrahimi.peygir.databinding.ActivityAlarmBinding
import com.mrebrahimi.peygir.ui.ReminderReasonDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime

class AlarmActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAlarmBinding
    private var reminderId: Long = -1L
    private var wakeLock: PowerManager.WakeLock? = null
    private var maskedTitle: String = ""
    private var maskedBody: String = ""
    private var fullTitle: String? = null
    private var fullBody: String? = null
    private var isRevealed: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_ALLOW_LOCK_WHILE_SCREEN_ON
        )
        super.onCreate(savedInstanceState)

        acquireScreenWakeLock()

        binding = ActivityAlarmBinding.inflate(layoutInflater)
        setContentView(binding.root)

        bindAlarmIntent(intent)

        AlarmRinger.start(this)

        binding.btnAlarmReveal.setOnClickListener { handleRevealToggle() }
        binding.btnAlarmClose.setOnClickListener { handleClose() }
        binding.btnAlarmSnooze10m.setOnClickListener { handlePostponeOrSkip(ReminderActionType.POSTPONED, 10 * 60_000L) }
        binding.btnAlarmSnooze1h.setOnClickListener { handlePostponeOrSkip(ReminderActionType.POSTPONED, 60 * 60_000L) }
        binding.btnAlarmSkip.setOnClickListener { handlePostponeOrSkip(ReminderActionType.SKIPPED, null) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        bindAlarmIntent(intent)
        AlarmRinger.start(this)
    }

    private fun bindAlarmIntent(sourceIntent: Intent) {
        reminderId = sourceIntent.getLongExtra(NotificationHelper.EXTRA_REMINDER_ID, -1L)
        maskedTitle = sourceIntent.getStringExtra(NotificationHelper.EXTRA_ALARM_TITLE).orEmpty()
        maskedBody = sourceIntent.getStringExtra(NotificationHelper.EXTRA_ALARM_BODY).orEmpty()
        fullTitle = null
        fullBody = null
        isRevealed = false

        val now = LocalTime.now()
        val timeRaw = "%02d:%02d".format(now.hour, now.minute)
        binding.tvAlarmTime.text = PersianText.toPersianDigits(timeRaw)
        binding.tvAlarmTitle.text = maskedTitle
        binding.tvAlarmBody.text = maskedBody
        binding.btnAlarmReveal.visibility = View.GONE
        binding.btnAlarmReveal.setImageResource(R.drawable.ic_visibility)

        val actionVisibility = if (reminderId <= 0L) View.GONE else View.VISIBLE
        binding.btnAlarmSnooze10m.visibility = actionVisibility
        binding.btnAlarmSnooze1h.visibility = actionVisibility
        binding.btnAlarmSkip.visibility = actionVisibility

        if (reminderId > 0L) {
            val targetId = reminderId
            val db = (applicationContext as PeygirApp).database
            lifecycleScope.launch {
                val reminder = withContext(Dispatchers.IO) { db.reminderDao().getById(targetId) }
                if (reminder != null && reminder.id == reminderId &&
                    reminder.alarmNameVisibility != AlarmNameVisibility.FULL
                ) {
                    fullTitle = reminder.title
                    fullBody = reminder.note.ifBlank { getString(R.string.notif_due_now) }
                    binding.btnAlarmReveal.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun handleRevealToggle() {
        if (isRevealed) {
            isRevealed = false
            binding.tvAlarmTitle.text = maskedTitle
            binding.tvAlarmBody.text = maskedBody
            binding.btnAlarmReveal.setImageResource(R.drawable.ic_visibility)
            return
        }

        val storedHash = AppPrefs(this).lockPasswordHash
        if (storedHash.isNullOrBlank()) {
            revealFullText()
        } else {
            showRevealPasswordDialog(storedHash)
        }
    }

    private fun revealFullText() {
        val title = fullTitle ?: return
        isRevealed = true
        binding.tvAlarmTitle.text = title
        binding.tvAlarmBody.text = fullBody.orEmpty()
        binding.btnAlarmReveal.setImageResource(R.drawable.ic_visibility_off)
    }

    private fun showRevealPasswordDialog(storedHash: String) {
        val pad = (16 * resources.displayMetrics.density).toInt()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
        }
        val til = TextInputLayout(this).apply {
            hint = getString(R.string.hint_enter_password)
            endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
        }
        val et = TextInputEditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            maxLines = 1
        }
        til.addView(et)
        container.addView(til)

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.alarm_reveal_password_title)
            .setView(container)
            .setPositiveButton(R.string.alarm_reveal_unlock, null)
            .setNegativeButton(R.string.cancel, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val raw = PersianText.normalizeDigits(et.text?.toString().orEmpty())
                if (PasswordHasher.verify(raw, storedHash)) {
                    til.error = null
                    revealFullText()
                    dialog.dismiss()
                } else {
                    til.error = getString(R.string.error_wrong_password)
                }
            }
        }
        dialog.show()
    }

    private fun acquireScreenWakeLock() {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            @Suppress("DEPRECATION")
            val lock = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "peygir:alarm_screen_wake"
            )
            lock.setReferenceCounted(false)
            lock.acquire(15_000L)
            wakeLock = lock
        }
    }

    private fun releaseScreenWakeLock() {
        runCatching {
            wakeLock?.let { if (it.isHeld) it.release() }
        }
        wakeLock = null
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

    private fun handlePostponeOrSkip(actionType: ReminderActionType, fixedDelayMillis: Long?) {
        AlarmRinger.stop()
        NotificationManagerCompat.from(this).cancel(reminderId.toInt())

        if (reminderId <= 0L) {
            finish()
            return
        }

        val db = (applicationContext as PeygirApp).database
        lifecycleScope.launch {
            val reminder = withContext(Dispatchers.IO) {
                db.reminderDao().getById(reminderId)
            }
            if (reminder == null) {
                finish()
                return@launch
            }
            ReminderReasonDialog.show(
                context = this@AlarmActivity,
                reminder = reminder,
                actionType = actionType,
                fixedDelayMillis = fixedDelayMillis,
                onCompleted = { finish() }
            )
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && AlarmRinger.isCallOrRingtoneActive(this)) {
            AlarmRinger.stop()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        releaseScreenWakeLock()
        AlarmRinger.stop()
    }
}