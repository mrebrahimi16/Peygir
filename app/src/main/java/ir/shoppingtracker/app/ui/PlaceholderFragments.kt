package ir.shoppingtracker.app.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.StringRes
import androidx.fragment.app.Fragment
import ir.shoppingtracker.app.R
import ir.shoppingtracker.app.databinding.FragmentPlaceholderBinding

abstract class BasePlaceholderFragment(@StringRes private val titleRes: Int) : Fragment() {
    private var _binding: FragmentPlaceholderBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPlaceholderBinding.inflate(inflater, container, false)
        binding.placeholderText.text = getString(R.string.placeholder_section, getString(titleRes))
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

class RemindersFragment : BasePlaceholderFragment(R.string.nav_reminders)
class CalendarFragment : BasePlaceholderFragment(R.string.nav_calendar)
class ReportsFragment : BasePlaceholderFragment(R.string.nav_reports)
class MoreFragment : BasePlaceholderFragment(R.string.nav_more)