package com.mrebrahimi.peygir.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import com.google.android.material.snackbar.Snackbar
import com.mrebrahimi.peygir.BuildConfig
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.databinding.FragmentMoreBinding
import com.mrebrahimi.peygir.reminder.AlarmScheduler
import com.mrebrahimi.peygir.reminder.NotificationHelper

class MoreFragment : Fragment() {
    private var _binding: FragmentMoreBinding? = null
    private val binding get() = _binding!!

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshStatuses() }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMoreBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnManageTags.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, TagManagerFragment())
                .addToBackStack(null)
                .commit()
        }

        binding.btnGrantNotif.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !NotificationHelper.hasNotificationPermission(requireContext())
            ) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, requireContext().packageName)
                    }
                )
            }
        }

        binding.btnGrantExactAlarm.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:${requireContext().packageName}")
                    }
                )
            }
        }

        binding.btnBatteryOpt.setOnClickListener {
            runCatching {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }.onFailure {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:${requireContext().packageName}")
                    }
                )
            }
        }

        if (BuildConfig.DEBUG) {
            binding.btnDebugTestNotif.visibility = View.VISIBLE
            binding.btnDebugTestNotif.setOnClickListener {
                val scheduled = AlarmScheduler.scheduleDebugTestInOneMinute(requireContext())
                val msg = if (scheduled) R.string.debug_test_scheduled else R.string.debug_test_need_exact
                Snackbar.make(binding.root, msg, Snackbar.LENGTH_SHORT).show()
            }
        }

        refreshStatuses()
    }

    override fun onResume() {
        super.onResume()
        refreshStatuses()
    }

    private fun refreshStatuses() {
        if (_binding == null) return
        val ctx = requireContext()
        val hasNotif = NotificationHelper.hasNotificationPermission(ctx)
        val hasExact = AlarmScheduler.canScheduleExactAlarms(ctx)

        binding.tvNotifStatus.setText(
            if (hasNotif) R.string.notif_perm_status_ok else R.string.notif_perm_status_missing
        )
        binding.tvExactAlarmStatus.setText(
            if (hasExact) R.string.exact_alarm_status_ok else R.string.exact_alarm_status_missing
        )
        binding.btnGrantExactAlarm.visibility =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) View.VISIBLE else View.GONE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}