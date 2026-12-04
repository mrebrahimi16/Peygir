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
import android.widget.AdapterView
import android.widget.ArrayAdapter
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.mrebrahimi.peygir.BuildConfig
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.backup.BackupManager
import com.mrebrahimi.peygir.core.AppPrefs
import android.text.InputType
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import com.mrebrahimi.peygir.core.CurrencyDisplay
import com.mrebrahimi.peygir.core.PasswordHasher
import com.mrebrahimi.peygir.core.PersianText
import com.mrebrahimi.peygir.databinding.FragmentMoreBinding
import com.mrebrahimi.peygir.reminder.AlarmScheduler
import com.mrebrahimi.peygir.reminder.NotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MoreFragment : Fragment() {
    private var _binding: FragmentMoreBinding? = null
    private val binding get() = _binding!!

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshStatuses() }

    private val createDbBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> if (uri != null) runBackupOp { BackupManager.exportDatabase(requireContext(), uri) } }

    private val openDbRestoreLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            confirmRestore {
                runBackupOp(successRes = R.string.restore_success) {
                    BackupManager.restoreDatabase(requireContext(), uri)
                }
            }
        }
    }

    private val createJsonExportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) runBackupOp { BackupManager.exportJson(requireContext(), uri) } }

    private val openJsonImportLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            confirmRestore {
                runBackupOp(successRes = R.string.restore_success) {
                    BackupManager.importJson(requireContext(), uri)
                }
            }
        }
    }

    private val createEncryptedBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            promptBackupPassword(confirmTwice = true) { pw ->
                runBackupOp { BackupManager.exportEncrypted(requireContext(), uri, pw) }
            }
        }
    }

    private val openEncryptedRestoreLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            confirmRestore {
                promptBackupPassword(confirmTwice = false) { pw ->
                    runBackupOp(successRes = R.string.restore_success) {
                        BackupManager.importEncrypted(requireContext(), uri, pw)
                    }
                }
            }
        }
    }

    private val createCsvExportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> if (uri != null) runBackupOp { BackupManager.exportPurchasesCsv(requireContext(), uri) } }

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

        val prefs = AppPrefs(requireContext())

        binding.btnOpenNotes.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, NotesFragment())
                .addToBackStack(null)
                .commit()
        }

        binding.btnManageTags.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, TagManagerFragment())
                .addToBackStack(null)
                .commit()
        }

        // Currency & Default Unit
        if (prefs.currencyDisplay == CurrencyDisplay.RIAL) {
            binding.rbRial.isChecked = true
        } else {
            binding.rbToman.isChecked = true
        }
        binding.rgCurrency.setOnCheckedChangeListener { _, checkedId ->
            prefs.currencyDisplay = if (checkedId == R.id.rb_rial) {
                CurrencyDisplay.RIAL
            } else {
                CurrencyDisplay.TOMAN
            }
        }

        val unitOptions = arrayOf("عدد", "کیلوگرم", "گرم", "لیتر", "بسته", "شیشه", "بطری")
        binding.spinnerDefaultUnit.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_item,
            unitOptions
        ).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        val currentIdx = unitOptions.indexOf(prefs.defaultUnit).coerceAtLeast(0)
        binding.spinnerDefaultUnit.setSelection(currentIdx)
        binding.spinnerDefaultUnit.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                prefs.defaultUnit = unitOptions[pos]
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        // Backup & Export
        binding.btnBackupEncrypted.setOnClickListener {
            createEncryptedBackupLauncher.launch("peygir-backup.peygir.enc")
        }
        binding.btnRestoreEncrypted.setOnClickListener {
            openEncryptedRestoreLauncher.launch(arrayOf("*/*"))
        }
        binding.btnBackupDb.setOnClickListener {
            createDbBackupLauncher.launch("peygir-backup.db")
        }
        binding.btnRestoreDb.setOnClickListener {
            openDbRestoreLauncher.launch(arrayOf("*/*"))
        }
        binding.btnExportJson.setOnClickListener {
            createJsonExportLauncher.launch("peygir-backup.json")
        }
        binding.btnImportJson.setOnClickListener {
            openJsonImportLauncher.launch(arrayOf("application/json", "*/*"))
        }
        binding.btnExportCsv.setOnClickListener {
            createCsvExportLauncher.launch("peygir-purchases.csv")
        }

        // App Lock
        binding.btnSetLockPassword.setOnClickListener { showSetPasswordDialog(prefs) }
        binding.btnRemoveLock.setOnClickListener { showRemovePasswordDialog(prefs) }

        // Reliable notifications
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

    private fun promptBackupPassword(confirmTwice: Boolean, onPassword: (String) -> Unit) {
        val ctx = requireContext()
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }
        val etPw = EditText(ctx).apply {
            hint = getString(R.string.hint_backup_password)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        container.addView(etPw)
        val etConfirm = if (confirmTwice) {
            EditText(ctx).apply {
                hint = getString(R.string.hint_confirm_password)
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            }.also { container.addView(it) }
        } else null

        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.backup_password_title)
            .setView(container)
            .setPositiveButton(R.string.confirm) { _, _ ->
                val pw = PersianText.normalizeDigits(etPw.text?.toString().orEmpty())
                if (pw.length < 4) {
                    Snackbar.make(binding.root, R.string.error_password_too_short, Snackbar.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (etConfirm != null && pw != PersianText.normalizeDigits(etConfirm.text?.toString().orEmpty())) {
                    Snackbar.make(binding.root, R.string.error_password_mismatch, Snackbar.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                onPassword(pw)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun confirmRestore(onConfirm: () -> Unit) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.restore_confirm_title)
            .setMessage(R.string.restore_confirm_msg)
            .setPositiveButton(R.string.confirm) { _, _ -> onConfirm() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun runBackupOp(
        successRes: Int = R.string.export_success,
        block: suspend () -> Unit
    ) {
        viewLifecycleOwner.lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { block() }
            }
            if (_binding == null) return@launch
            if (result.isSuccess) {
                Snackbar.make(binding.root, successRes, Snackbar.LENGTH_SHORT).show()
            } else {
                Snackbar.make(
                    binding.root,
                    getString(R.string.backup_error_fmt, result.exceptionOrNull()?.localizedMessage ?: ""),
                    Snackbar.LENGTH_LONG
                ).show()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatuses()
    }

    private fun showSetPasswordDialog(prefs: AppPrefs) {
        val ctx = requireContext()
        val lockEnabled = AppPrefs(ctx).isAppLockEnabled
        binding.tvLockStatus.setText(if (lockEnabled) R.string.lock_status_on else R.string.lock_status_off)
        binding.btnSetLockPassword.setText(if (lockEnabled) R.string.btn_change_password else R.string.btn_set_password)
        binding.btnRemoveLock.visibility = if (lockEnabled) View.VISIBLE else View.GONE
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }
        val etCurrent = if (prefs.isAppLockEnabled) {
            EditText(ctx).apply {
                hint = getString(R.string.hint_current_password)
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            }.also { container.addView(it) }
        } else null

        val etNew = EditText(ctx).apply {
            hint = getString(R.string.hint_new_password)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val etConfirm = EditText(ctx).apply {
            hint = getString(R.string.hint_confirm_password)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        container.addView(etNew)
        container.addView(etConfirm)

        MaterialAlertDialogBuilder(ctx)
            .setTitle(if (prefs.isAppLockEnabled) R.string.btn_change_password else R.string.btn_set_password)
            .setView(container)
            .setPositiveButton(R.string.save) { _, _ ->
                if (etCurrent != null) {
                    val cur = PersianText.normalizeDigits(etCurrent.text?.toString().orEmpty())
                    val stored = prefs.lockPasswordHash ?: ""
                    if (!PasswordHasher.verify(cur, stored)) {
                        Snackbar.make(binding.root, R.string.error_wrong_password, Snackbar.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }
                }
                val newPw = PersianText.normalizeDigits(etNew.text?.toString().orEmpty())
                val confPw = PersianText.normalizeDigits(etConfirm.text?.toString().orEmpty())
                if (newPw.length < 4) {
                    Snackbar.make(binding.root, R.string.error_password_too_short, Snackbar.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (newPw != confPw) {
                    Snackbar.make(binding.root, R.string.error_password_mismatch, Snackbar.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                prefs.lockPasswordHash = PasswordHasher.hash(newPw)
                activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                refreshStatuses()
                Snackbar.make(binding.root, R.string.lock_enabled_msg, Snackbar.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showRemovePasswordDialog(prefs: AppPrefs) {
        val ctx = requireContext()
        val lockEnabled = AppPrefs(ctx).isAppLockEnabled
        binding.tvLockStatus.setText(if (lockEnabled) R.string.lock_status_on else R.string.lock_status_off)
        binding.btnSetLockPassword.setText(if (lockEnabled) R.string.btn_change_password else R.string.btn_set_password)
        binding.btnRemoveLock.visibility = if (lockEnabled) View.VISIBLE else View.GONE
        val etCurrent = EditText(ctx).apply {
            hint = getString(R.string.hint_current_password)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.btn_remove_lock)
            .setView(etCurrent)
            .setPositiveButton(R.string.confirm) { _, _ ->
                val cur = PersianText.normalizeDigits(etCurrent.text?.toString().orEmpty())
                val stored = prefs.lockPasswordHash ?: ""
                if (PasswordHasher.verify(cur, stored)) {
                    prefs.lockPasswordHash = null
                    activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    refreshStatuses()
                    Snackbar.make(binding.root, R.string.lock_removed_msg, Snackbar.LENGTH_SHORT).show()
                } else {
                    Snackbar.make(binding.root, R.string.error_wrong_password, Snackbar.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun refreshStatuses() {
        if (_binding == null) return
        val ctx = requireContext()
        val lockEnabled = AppPrefs(ctx).isAppLockEnabled
        binding.tvLockStatus.setText(if (lockEnabled) R.string.lock_status_on else R.string.lock_status_off)
        binding.btnSetLockPassword.setText(if (lockEnabled) R.string.btn_change_password else R.string.btn_set_password)
        binding.btnRemoveLock.visibility = if (lockEnabled) View.VISIBLE else View.GONE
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