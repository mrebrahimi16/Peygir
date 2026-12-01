package ir.shoppingtracker.app

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.google.android.material.snackbar.Snackbar
import ir.shoppingtracker.app.databinding.ActivityMainBinding
import ir.shoppingtracker.app.ui.CalendarFragment
import ir.shoppingtracker.app.ui.MoreFragment
import ir.shoppingtracker.app.ui.RemindersFragment
import ir.shoppingtracker.app.ui.ReportsFragment

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (savedInstanceState == null) {
            showTab(RemindersFragment(), TAG_REMINDERS)
        }

        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_reminders -> showTab(RemindersFragment(), TAG_REMINDERS)
                R.id.nav_calendar -> showTab(CalendarFragment(), TAG_CALENDAR)
                R.id.nav_reports -> showTab(ReportsFragment(), TAG_REPORTS)
                R.id.nav_more -> showTab(MoreFragment(), TAG_MORE)
                else -> return@setOnItemSelectedListener false
            }
            true
        }

        binding.fabAdd.setOnClickListener {
            Snackbar.make(binding.root, R.string.fab_placeholder_msg, Snackbar.LENGTH_SHORT).show()
        }
    }

    private fun showTab(fragment: Fragment, tag: String) {
        val existing = supportFragmentManager.findFragmentByTag(tag)
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, existing ?: fragment, tag)
            .commit()
    }

    companion object {
        private const val TAG_REMINDERS = "tab_reminders"
        private const val TAG_CALENDAR = "tab_calendar"
        private const val TAG_REPORTS = "tab_reports"
        private const val TAG_MORE = "tab_more"
    }
}