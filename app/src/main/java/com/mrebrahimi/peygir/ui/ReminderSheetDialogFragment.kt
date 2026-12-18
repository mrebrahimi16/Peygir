package com.mrebrahimi.peygir.ui

import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.core.PersianText
import com.mrebrahimi.peygir.data.AlarmNameVisibility
import com.mrebrahimi.peygir.data.Reminder
import com.mrebrahimi.peygir.data.ReminderActionLog
import com.mrebrahimi.peygir.data.ReminderActionType
import com.mrebrahimi.peygir.data.ReminderSource
import com.mrebrahimi.peygir.data.ReminderStatus
import com.mrebrahimi.peygir.data.ReminderType
import com.mrebrahimi.peygir.data.RepeatUnit
import com.mrebrahimi.peygir.databinding.SheetReminderBinding
import com.mrebrahimi.peygir.reminder.AlarmScheduler
import com.mrebrahimi.peygir.reminder.RecurrenceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReminderSheetDialogFragment : BottomSheetDialogFragment() {

    private var _binding: SheetReminderBinding? = null
    private val binding get() = _binding!!

    private var editingReminder: Reminder? = null
    private var selectedDate: JalaliDate = JalaliDate.today()
    private var selectedTimeMinutes: Int = 9 * 60

    private val repeatUnits = listOf(
        RepeatUnit.NONE,
        RepeatUnit.DAY,
        RepeatUnit.WEEK,
        RepeatUnit.MONTH,
        RepeatUnit.YEAR
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = SheetReminderBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val unitLabels = arrayOf("بدون تکرار", "روز", "هفته", "ماه", "سال")
        binding.spinnerRepeatUnit.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_item,
            unitLabels
        ).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }

        val reminderId = arguments?.getLong(ARG_REMINDER_ID, -1L) ?: -1L
        val prefillJy = arguments?.getInt(ARG_JY, -1) ?: -1
        val prefillJm = arguments?.getInt(ARG_JM, -1) ?: -1
        val prefillJd = arguments?.getInt(ARG_JD, -1) ?: -1
        if (reminderId <= 0L && prefillJy > 0 && prefillJm in 1..12 && prefillJd in 1..31) {
            selectedDate = JalaliDate(prefillJy, prefillJm, prefillJd)
        }
        val db = (requireContext().applicationContext as PeygirApp).database

        viewLifecycleOwner.lifecycleScope.launch {
            if (reminderId > 0L) {
                editingReminder = withContext(Dispatchers.IO) { db.reminderDao().getById(reminderId) }
            }
            if (_binding == null) return@launch

            val existing = editingReminder
            if (existing != null) {
                binding.sheetTitle.setText(R.string.edit_reminder_title)

                binding.etTitle.setText(existing.title)
                selectedDate = JalaliDate(existing.anchorJy, existing.anchorJm, existing.anchorJd)
                selectedTimeMinutes = existing.timeOfDayMinutes
                binding.etRepeatInterval.setText(existing.repeatInterval.toString())
                binding.spinnerRepeatUnit.setSelection(repeatUnits.indexOf(existing.repeatUnit).coerceAtLeast(0))
                existing.maxCount?.let { binding.etMaxCount.setText(it.toString()) }
                binding.cbOffset0.isChecked = existing.advanceOffsets.contains(0)
                binding.cbOffset1.isChecked = existing.advanceOffsets.contains(1)
                binding.cbOffset3.isChecked = existing.advanceOffsets.contains(3)
                binding.cbOffset7.isChecked = existing.advanceOffsets.contains(7)
                binding.etNote.setText(existing.note)
                binding.cbUnscheduled.isChecked = existing.isUnscheduled
                updateScheduleVisibility()
                when (existing.alarmNameVisibility) {
                    AlarmNameVisibility.FULL -> binding.rgAlarmPrivacy.check(R.id.rb_alarm_privacy_full)
                    AlarmNameVisibility.PREFIX -> binding.rgAlarmPrivacy.check(R.id.rb_alarm_privacy_prefix)
                    AlarmNameVisibility.HIDDEN -> binding.rgAlarmPrivacy.check(R.id.rb_alarm_privacy_hidden)
                }
                binding.btnDelete.visibility = View.VISIBLE
            }
            updateDateAndTimeButtons()
            updateRepeatPreview()
        }

        binding.cbUnscheduled.setOnCheckedChangeListener { _, _ ->
            updateScheduleVisibility()
        }

        binding.btnPickDate.setOnClickListener {
            JalaliDatePickerDialog.show(requireContext(), selectedDate) { picked ->
                selectedDate = picked
                updateDateAndTimeButtons()
            }
        }

        binding.btnPickTime.setOnClickListener {
            val h = selectedTimeMinutes / 60
            val m = selectedTimeMinutes % 60
            TimePickerDialog(requireContext(), { _, hourOfDay, minute ->
                selectedTimeMinutes = hourOfDay * 60 + minute
                updateDateAndTimeButtons()
            }, h, m, true).show()
        }

        binding.spinnerRepeatUnit.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                updateRepeatPreview()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        binding.etRepeatInterval.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = updateRepeatPreview()
        })

        binding.btnSave.setOnClickListener { saveReminder() }
        binding.btnDelete.setOnClickListener { confirmDelete() }
    }

    private fun updateScheduleVisibility() {
        val unscheduled = binding.cbUnscheduled.isChecked
        binding.layoutScheduleSection.visibility = if (unscheduled) View.GONE else View.VISIBLE
    }

    private fun updateDateAndTimeButtons() {
        binding.btnPickDate.text = getString(R.string.date_label_format, selectedDate.formatNumeric())
        val rawTime = "%02d:%02d".format(selectedTimeMinutes / 60, selectedTimeMinutes % 60)
        binding.btnPickTime.text = getString(R.string.time_label_format, PersianText.toPersianDigits(rawTime))
    }

    private fun updateRepeatPreview() {
        val unit = repeatUnits.getOrElse(binding.spinnerRepeatUnit.selectedItemPosition) { RepeatUnit.NONE }
        val isRepeating = unit != RepeatUnit.NONE
        binding.tilRepeatInterval.isEnabled = isRepeating
        binding.tilMaxCount.visibility = if (isRepeating) View.VISIBLE else View.GONE

        val rawInt = PersianText.normalizeDigits(binding.etRepeatInterval.text?.toString().orEmpty()).toIntOrNull() ?: 1
        binding.tvRepeatNormalized.text = RecurrenceEngine.formatRepeatPersian(rawInt, unit)
    }

    private fun saveReminder() {
        val title = binding.etTitle.text?.toString()?.trim().orEmpty()
        if (title.isEmpty()) {
            binding.tilTitle.error = getString(R.string.error_required)
            return
        }
        binding.tilTitle.error = null

        val unit = repeatUnits.getOrElse(binding.spinnerRepeatUnit.selectedItemPosition) { RepeatUnit.NONE }
        val rawInt = PersianText.normalizeDigits(binding.etRepeatInterval.text?.toString().orEmpty()).toIntOrNull() ?: 1
        val normalized = RecurrenceEngine.normalizeRepeat(rawInt, unit)

        val maxCount = PersianText.normalizeDigits(binding.etMaxCount.text?.toString().orEmpty())
            .trim()
            .toIntOrNull()
            ?.takeIf { it > 0 }

        val offsets = buildList {
            if (binding.cbOffset0.isChecked) add(0)
            if (binding.cbOffset1.isChecked) add(1)
            if (binding.cbOffset3.isChecked) add(3)
            if (binding.cbOffset7.isChecked) add(7)
        }.ifEmpty { listOf(0) }

        val type = editingReminder?.type ?: ReminderType.EVENT
        val note = binding.etNote.text?.toString()?.trim().orEmpty()
        val alarmVisibility = when (binding.rgAlarmPrivacy.checkedRadioButtonId) {
            R.id.rb_alarm_privacy_prefix -> AlarmNameVisibility.PREFIX
            R.id.rb_alarm_privacy_hidden -> AlarmNameVisibility.HIDDEN
            else -> AlarmNameVisibility.FULL
        }
        val anchorEpoch = selectedDate.toEpochMillis(selectedTimeMinutes)

        val reminder = Reminder(
            id = editingReminder?.id ?: 0L,
            type = type,
            source = editingReminder?.source ?: ReminderSource.MANUAL,
            title = title,
            anchorEpochMillis = anchorEpoch,
            anchorJy = selectedDate.year,
            anchorJm = selectedDate.month,
            anchorJd = selectedDate.day,
            timeOfDayMinutes = selectedTimeMinutes,
            repeatInterval = normalized.interval,
            repeatUnit = normalized.unit,
            maxCount = if (normalized.unit == RepeatUnit.NONE) null else maxCount,
            advanceOffsets = offsets,
            status = editingReminder?.status ?: ReminderStatus.PENDING,
            snoozedUntil = editingReminder?.snoozedUntil,
            lastFiredEpochMillis = editingReminder?.lastFiredEpochMillis,
            note = note,
            alarmNameVisibility = alarmVisibility,
            isUnscheduled = binding.cbUnscheduled.isChecked
        )

        val ctx = requireContext()
        val db = (ctx.applicationContext as PeygirApp).database
        viewLifecycleOwner.lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                val existing = editingReminder
                val id = if (existing == null) {
                    db.reminderDao().insert(reminder)
                } else {
                    val oldDate = JalaliDate(existing.anchorJy, existing.anchorJm, existing.anchorJd)
                    if (selectedDate > oldDate) {
                        db.reminderLogDao().insert(
                            ReminderActionLog(
                                reminderId = existing.id,
                                reminderTitle = title,
                                repeatUnit = normalized.unit,
                                actionType = ReminderActionType.POSTPONED,
                                reasonKey = "RESCHEDULED",
                                reasonText = ctx.getString(R.string.reason_rescheduled_fmt, selectedDate.formatNumeric()),
                                epochMillis = System.currentTimeMillis(),
                                jy = oldDate.year,
                                jm = oldDate.month,
                                jd = oldDate.day
                            )
                        )
                    }
                    db.reminderDao().update(reminder)
                    reminder.id
                }
                reminder.copy(id = id)
            }

            if (!AlarmScheduler.canScheduleExactAlarms(ctx) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MaterialAlertDialogBuilder(ctx)
                    .setTitle(R.string.exact_alarm_dialog_title)
                    .setMessage(R.string.exact_alarm_dialog_msg)
                    .setPositiveButton(R.string.open_settings) { _, _ ->
                        startActivity(
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                data = Uri.parse("package:${ctx.packageName}")
                            }
                        )
                        dismiss()
                    }
                    .setNegativeButton(R.string.cancel) { _, _ -> dismiss() }
                    .show()
            } else {
                AlarmScheduler.scheduleNext(ctx, saved)
                dismiss()
            }
        }
    }

    private fun confirmDelete() {
        val target = editingReminder ?: return
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_reminder_title)
            .setMessage(getString(R.string.delete_reminder_confirm, target.title))
            .setPositiveButton(R.string.delete) { _, _ ->
                val ctx = requireContext()
                val db = (ctx.applicationContext as PeygirApp).database
                viewLifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) { db.reminderDao().delete(target) }
                    AlarmScheduler.cancel(ctx, target.id)
                    dismiss()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_REMINDER_ID = "reminder_id"
        private const val ARG_JY = "jy"
        private const val ARG_JM = "jm"
        private const val ARG_JD = "jd"

        fun newInstance(
            reminderId: Long? = null,
            date: JalaliDate? = null
        ): ReminderSheetDialogFragment {
            return ReminderSheetDialogFragment().apply {
                arguments = Bundle().apply {
                    if (reminderId != null) putLong(ARG_REMINDER_ID, reminderId)
                    if (date != null) {
                        putInt(ARG_JY, date.year)
                        putInt(ARG_JM, date.month)
                        putInt(ARG_JD, date.day)
                    }
                }
            }
        }
    }
}