package com.mrebrahimi.peygir

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.GravityCompat
import androidx.fragment.app.Fragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mrebrahimi.peygir.core.AppPrefs
import com.mrebrahimi.peygir.databinding.ActivityMainBinding
import com.mrebrahimi.peygir.reminder.NotificationHelper
import com.mrebrahimi.peygir.ui.CalendarFragment
import com.mrebrahimi.peygir.ui.DayCounterSheetDialogFragment
import com.mrebrahimi.peygir.ui.DayCountersFragment
import com.mrebrahimi.peygir.ui.DayLogSheetDialogFragment
import com.mrebrahimi.peygir.ui.LockDialogFragment
import com.mrebrahimi.peygir.ui.MoreFragment
import com.mrebrahimi.peygir.ui.NotesFragment
import com.mrebrahimi.peygir.ui.ReminderSheetDialogFragment
import com.mrebrahimi.peygir.ui.RemindersFragment
import com.mrebrahimi.peygir.ui.ReportsFragment
import com.mrebrahimi.peygir.ui.ShopFragment
import com.mrebrahimi.peygir.ui.ShoppingTripSheetDialogFragment
import com.mrebrahimi.peygir.ui.TagManagerFragment
import com.mrebrahimi.peygir.ui.TodayFragment
import com.mrebrahimi.peygir.widget.DayCounterWidgetProvider

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (savedInstanceState == null) {
            showTab(TodayFragment(), TAG_TODAY)
        }

        binding.topAppBar.setNavigationOnClickListener {
            binding.drawerLayout.openDrawer(GravityCompat.START)
        }

        binding.navDrawer.setNavigationItemSelectedListener { menuItem ->
            binding.drawerLayout.closeDrawer(GravityCompat.START)
            when (menuItem.itemId) {
                R.id.drawer_settings -> openSettings()
                R.id.drawer_all_reminders -> {
                    supportFragmentManager.beginTransaction()
                        .replace(R.id.fragment_container, RemindersFragment())
                        .addToBackStack(BACKSTACK_SETTINGS)
                        .commit()
                }
                R.id.drawer_day_counters -> {
                    supportFragmentManager.beginTransaction()
                        .replace(R.id.fragment_container, DayCountersFragment())
                        .addToBackStack(BACKSTACK_SETTINGS)
                        .commit()
                }
                R.id.drawer_manage_tags -> {
                    supportFragmentManager.beginTransaction()
                        .replace(R.id.fragment_container, TagManagerFragment())
                        .addToBackStack(BACKSTACK_SETTINGS)
                        .commit()
                }
                else -> return@setNavigationItemSelectedListener false
            }
            true
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (binding.drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    binding.drawerLayout.closeDrawer(GravityCompat.START)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        binding.bottomNav.setOnItemSelectedListener { item ->
            supportFragmentManager.popBackStack(BACKSTACK_SETTINGS, androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE)
            when (item.itemId) {
                R.id.nav_today -> showTab(TodayFragment(), TAG_TODAY)
                R.id.nav_calendar -> showTab(CalendarFragment(), TAG_CALENDAR)
                R.id.nav_shop -> showTab(ShopFragment(), TAG_SHOP)
                R.id.nav_notes -> showTab(NotesFragment(), TAG_NOTES)
                R.id.nav_reports -> showTab(ReportsFragment(), TAG_REPORTS)
                else -> return@setOnItemSelectedListener false
            }
            true
        }

        binding.fabAdd.setOnClickListener {
            val cal = supportFragmentManager.findFragmentByTag(TAG_CALENDAR) as? CalendarFragment
            val activeDate = if (cal != null && cal.isVisible) cal.getSelectedJalaliDate() else null
            val options = arrayOf(
                getString(R.string.add_chooser_purchase),
                getString(R.string.add_chooser_reminder),
                getString(R.string.add_chooser_day_log),
                getString(R.string.add_chooser_day_counter)
            )
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.add_chooser_title)
                .setItems(options) { _, which ->
                    when (which) {
                        0 -> ShoppingTripSheetDialogFragment.newInstance(date = activeDate)
                            .show(supportFragmentManager, "add_purchase")
                        1 -> ReminderSheetDialogFragment.newInstance(date = activeDate)
                            .show(supportFragmentManager, "add_reminder")
                        2 -> DayLogSheetDialogFragment.newInstance(date = activeDate)
                            .show(supportFragmentManager, "add_day_log")
                        else -> DayCounterSheetDialogFragment.newInstance()
                            .show(supportFragmentManager, "add_day_counter")
                    }
                }
                .show()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasNotificationPermission(this)
        ) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        handleNotificationIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        val prefs = AppPrefs(this)
        if (prefs.isAppLockEnabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            val elapsed = System.currentTimeMillis() - lastBackgroundAtMillis
            if (!isUnlockedThisSession || (lastBackgroundAtMillis > 0L && elapsed > 30_000L)) {
                isUnlockedThisSession = false
                showLockScreenIfNeeded()
            }
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && AppPrefs(this).isAppLockEnabled) {
            lastBackgroundAtMillis = System.currentTimeMillis()
        }
    }

    private fun showLockScreenIfNeeded() {
        val existing = supportFragmentManager.findFragmentByTag(LockDialogFragment.TAG) as? LockDialogFragment
        if (existing != null) {
            existing.onUnlocked = { isUnlockedThisSession = true }
            return
        }
        LockDialogFragment().apply {
            onUnlocked = { isUnlockedThisSession = true }
        }.show(supportFragmentManager, LockDialogFragment.TAG)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        val reminderId = intent?.getLongExtra(NotificationHelper.EXTRA_REMINDER_ID, -1L) ?: -1L
        if (reminderId > 0L) {
            ReminderSheetDialogFragment.newInstance(reminderId)
                .show(supportFragmentManager, "open_reminder")
        }
        if (intent?.getBooleanExtra(DayCounterWidgetProvider.EXTRA_OPEN_DAY_COUNTERS, false) == true) {
            supportFragmentManager.popBackStack(
                BACKSTACK_SETTINGS,
                androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE
            )
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, DayCountersFragment())
                .addToBackStack(BACKSTACK_SETTINGS)
                .commit()
        }
    }

    fun openSettings() {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, MoreFragment(), TAG_MORE)
            .addToBackStack(BACKSTACK_SETTINGS)
            .commit()
    }

    private fun showTab(fragment: Fragment, tag: String) {
        val existing = supportFragmentManager.findFragmentByTag(tag)
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, existing ?: fragment, tag)
            .commit()
    }

    companion object {
        private const val TAG_TODAY = "tab_today"
        private const val TAG_CALENDAR = "tab_calendar"
        private const val TAG_SHOP = "tab_shop"
        private const val TAG_NOTES = "tab_notes"
        private const val TAG_REPORTS = "tab_reports"
        private const val TAG_MORE = "tab_more"
        private const val BACKSTACK_SETTINGS = "settings_stack"

        private var isUnlockedThisSession = false
        private var lastBackgroundAtMillis = 0L
    }
}