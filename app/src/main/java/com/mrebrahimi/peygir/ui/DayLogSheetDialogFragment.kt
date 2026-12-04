package com.mrebrahimi.peygir.ui

import android.app.TimePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.core.PersianText
import com.mrebrahimi.peygir.data.DayLog
import com.mrebrahimi.peygir.databinding.SheetDayLogBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

class DayLogSheetDialogFragment : BottomSheetDialogFragment() {

    private var _binding: SheetDayLogBinding? = null
    private val binding get() = _binding!!

    private var editingLog: DayLog? = null
    private var selectedDate: JalaliDate = JalaliDate.today()
    private var selectedTimeMinutes: Int = LocalTime.now().let { it.hour * 60 + it.minute }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = SheetDayLogBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val logId = arguments?.getLong(ARG_LOG_ID, -1L) ?: -1L
        val prefillJy = arguments?.getInt(ARG_JY, -1) ?: -1
        val prefillJm = arguments?.getInt(ARG_JM, -1) ?: -1
        val prefillJd = arguments?.getInt(ARG_JD, -1) ?: -1
        if (logId <= 0L && prefillJy > 0 && prefillJm in 1..12 && prefillJd in 1..31) {
            selectedDate = JalaliDate(prefillJy, prefillJm, prefillJd)
        }

        val db = (requireContext().applicationContext as PeygirApp).database
        viewLifecycleOwner.lifecycleScope.launch {
            if (logId > 0L) {
                editingLog = withContext(Dispatchers.IO) { db.dayLogDao().getById(logId) }
            }
            if (_binding == null) return@launch

            val existing = editingLog
            if (existing != null) {
                binding.sheetTitle.setText(R.string.edit_day_log_title)
                binding.etTitle.setText(existing.title)
                binding.etNote.setText(existing.note)
                selectedDate = JalaliDate(existing.jy, existing.jm, existing.jd)
                val localTime = Instant.ofEpochMilli(existing.epochMillis)
                    .atZone(ZoneId.systemDefault())
                    .toLocalTime()
                selectedTimeMinutes = localTime.hour * 60 + localTime.minute
                binding.btnDelete.visibility = View.VISIBLE
            }
            updateDateAndTimeButtons()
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

        binding.btnSave.setOnClickListener { saveLog() }
        binding.btnDelete.setOnClickListener { confirmDelete() }
    }

    private fun updateDateAndTimeButtons() {
        binding.btnPickDate.text = getString(R.string.date_label_format, selectedDate.formatNumeric())
        val rawTime = "%02d:%02d".format(selectedTimeMinutes / 60, selectedTimeMinutes % 60)
        binding.btnPickTime.text = getString(R.string.time_label_format, PersianText.toPersianDigits(rawTime))
    }

    private fun saveLog() {
        val title = binding.etTitle.text?.toString()?.trim().orEmpty()
        if (title.isEmpty()) {
            binding.tilTitle.error = getString(R.string.error_required)
            return
        }
        binding.tilTitle.error = null

        val note = binding.etNote.text?.toString()?.trim().orEmpty()
        val log = DayLog(
            id = editingLog?.id ?: 0L,
            title = title,
            note = note,
            epochMillis = selectedDate.toEpochMillis(selectedTimeMinutes),
            jy = selectedDate.year,
            jm = selectedDate.month,
            jd = selectedDate.day
        )

        val db = (requireContext().applicationContext as PeygirApp).database
        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                if (editingLog == null) {
                    db.dayLogDao().insert(log)
                } else {
                    db.dayLogDao().update(log)
                }
            }
            dismiss()
        }
    }

    private fun confirmDelete() {
        val target = editingLog ?: return
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_day_log_title)
            .setMessage(getString(R.string.delete_day_log_confirm, target.title))
            .setPositiveButton(R.string.delete) { _, _ ->
                val db = (requireContext().applicationContext as PeygirApp).database
                viewLifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) { db.dayLogDao().delete(target) }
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
        private const val ARG_LOG_ID = "log_id"
        private const val ARG_JY = "jy"
        private const val ARG_JM = "jm"
        private const val ARG_JD = "jd"

        fun newInstance(logId: Long? = null, date: JalaliDate? = null): DayLogSheetDialogFragment {
            return DayLogSheetDialogFragment().apply {
                arguments = Bundle().apply {
                    if (logId != null) putLong(ARG_LOG_ID, logId)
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