package com.mrebrahimi.peygir.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.RadioButton
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.mrebrahimi.peygir.MainActivity
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.core.AppPrefs
import com.mrebrahimi.peygir.core.DayCounterFormatter
import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.data.DayCounter
import com.mrebrahimi.peygir.databinding.ActivityDayCounterWidgetConfigBinding
import com.mrebrahimi.peygir.ui.LockDialogFragment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DayCounterWidgetConfigActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDayCounterWidgetConfigBinding
    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    private var counters: List<DayCounter> = emptyList()
    private var isUnlocked: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        binding = ActivityDayCounterWidgetConfigBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnOpenDayCounters.setOnClickListener {
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(DayCounterWidgetProvider.EXTRA_OPEN_DAY_COUNTERS, true)
                }
            )
            finish()
        }

        binding.btnSaveWidget.setOnClickListener {
            saveAndFinish()
        }

        isUnlocked = savedInstanceState?.getBoolean(STATE_UNLOCKED, false) ?: false
        if (AppPrefs(this).isAppLockEnabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            if (isUnlocked) {
                loadCounters()
            } else {
                showLockDialog()
            }
        } else {
            loadCounters()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_UNLOCKED, isUnlocked)
    }

    private fun showLockDialog() {
        val existing = supportFragmentManager.findFragmentByTag(LockDialogFragment.TAG) as? LockDialogFragment
        val dialog = existing ?: LockDialogFragment()
        dialog.allowCancel = true
        dialog.onUnlocked = {
            isUnlocked = true
            loadCounters()
        }
        dialog.onCancelled = {
            finish()
        }
        if (existing == null) {
            dialog.show(supportFragmentManager, LockDialogFragment.TAG)
        }
    }

    private fun loadCounters() {
        val db = (applicationContext as PeygirApp).database
        lifecycleScope.launch {
            counters = withContext(Dispatchers.IO) {
                db.dayCounterDao().getAll()
            }
            if (counters.isEmpty()) {
                binding.layoutEmptyCounters.visibility = View.VISIBLE
                binding.layoutConfigForm.visibility = View.GONE
                return@launch
            }

            binding.layoutEmptyCounters.visibility = View.GONE
            binding.layoutConfigForm.visibility = View.VISIBLE

            val savedCounterId = DayCounterWidgetPrefs.getCounterId(this@DayCounterWidgetConfigActivity, appWidgetId)
            val savedPrivacy = DayCounterWidgetPrefs.getPrivacyMode(this@DayCounterWidgetConfigActivity, appWidgetId)

            binding.rgCounters.removeAllViews()
            var checkedButtonId = View.NO_ID
            counters.forEachIndexed { index, counter ->
                val start = JalaliDate(counter.startJy, counter.startJm, counter.startJd)
                val elapsed = if (counter.isActive) {
                    DayCounterFormatter.formatElapsedWithTimePersian(counter.startEpochMillis, start)
                } else {
                    getString(R.string.day_counter_stopped_badge)
                }
                val radio = RadioButton(this@DayCounterWidgetConfigActivity).apply {
                    id = View.generateViewId()
                    tag = counter.id
                    text = "${counter.title} — $elapsed"
                    textSize = 15f
                    setPadding(8, 12, 8, 12)
                }
                binding.rgCounters.addView(radio)
                if (counter.id == savedCounterId || (savedCounterId <= 0L && index == 0)) {
                    checkedButtonId = radio.id
                }
            }
            if (checkedButtonId != View.NO_ID) {
                binding.rgCounters.check(checkedButtonId)
            }

            when (savedPrivacy) {
                NamePrivacyMode.FULL -> binding.rgPrivacy.check(R.id.rb_privacy_full)
                NamePrivacyMode.PREFIX -> binding.rgPrivacy.check(R.id.rb_privacy_prefix)
                NamePrivacyMode.HIDDEN -> binding.rgPrivacy.check(R.id.rb_privacy_hidden)
            }
        }
    }

    private fun saveAndFinish() {
        val checkedRadioId = binding.rgCounters.checkedRadioButtonId
        val selectedCounterId = binding.rgCounters.findViewById<RadioButton>(checkedRadioId)?.tag as? Long
            ?: return

        val privacyMode = when (binding.rgPrivacy.checkedRadioButtonId) {
            R.id.rb_privacy_prefix -> NamePrivacyMode.PREFIX
            R.id.rb_privacy_hidden -> NamePrivacyMode.HIDDEN
            else -> NamePrivacyMode.FULL
        }

        DayCounterWidgetPrefs.saveConfig(this, appWidgetId, selectedCounterId, privacyMode)

        val manager = AppWidgetManager.getInstance(this)
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                DayCounterWidgetProvider.updateAppWidgetSuspend(
                    this@DayCounterWidgetConfigActivity,
                    manager,
                    appWidgetId
                )
            }
            setResult(
                RESULT_OK,
                Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            )
            finish()
        }
    }

    companion object {
        private const val STATE_UNLOCKED = "state_unlocked"
    }
}
