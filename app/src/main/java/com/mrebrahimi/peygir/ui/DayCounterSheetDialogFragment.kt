package com.mrebrahimi.peygir.ui

import android.app.TimePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.room.withTransaction
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.core.DayCounterFormatter
import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.data.DayCounter
import com.mrebrahimi.peygir.data.DayCounterLog
import com.mrebrahimi.peygir.databinding.SheetDayCounterBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DayCounterSheetDialogFragment : BottomSheetDialogFragment() {

    private var _binding: SheetDayCounterBinding? = null
    private val binding get() = _binding!!

    private var editingCounter: DayCounter? = null
    private var selectedStartDate: JalaliDate = JalaliDate.today()
    private var selectedTimeMinutes: Int = DayCounterFormatter.currentTimeMinutes()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = SheetDayCounterBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val counterId = arguments?.getLong(ARG_COUNTER_ID, -1L) ?: -1L
        val db = (requireContext().applicationContext as PeygirApp).database

        viewLifecycleOwner.lifecycleScope.launch {
            if (counterId > 0L) {
                editingCounter = withContext(Dispatchers.IO) { db.dayCounterDao().getById(counterId) }
            }
            if (_binding == null) return@launch

            val existing = editingCounter
            if (existing != null) {
                binding.sheetTitle.setText(R.string.edit_day_counter_title)
                binding.etTitle.setText(existing.title)
                binding.etNote.setText(existing.note)
                binding.cbNotifyDaily.isChecked = existing.notifyDaily
                selectedStartDate = JalaliDate(existing.startJy, existing.startJm, existing.startJd)
                selectedTimeMinutes = DayCounterFormatter.extractTimeMinutes(existing.startEpochMillis)

                val endRef = if (!existing.isActive && existing.stoppedJy != null && existing.stoppedJm != null && existing.stoppedJd != null) {
                    JalaliDate(existing.stoppedJy, existing.stoppedJm, existing.stoppedJd)
                } else {
                    JalaliDate.today()
                }
                binding.tvElapsedBadge.text = if (existing.isActive) {
                    DayCounterFormatter.formatElapsedWithTimePersian(existing.startEpochMillis, selectedStartDate, endRef)
                } else {
                    val days = DayCounterFormatter.elapsedDays(selectedStartDate, endRef)
                    DayCounterFormatter.formatElapsedPersian(days)
                }
                binding.tvElapsedBadge.visibility = View.VISIBLE
                binding.rowCounterActions.visibility = View.VISIBLE
                binding.btnDelete.visibility = View.VISIBLE

                binding.btnStopCounter.setText(
                    if (existing.isActive) R.string.day_counter_stop else R.string.day_counter_resume
                )
            }
            updateDateButton()
        }

        binding.btnPickStartDate.setOnClickListener {
            JalaliDatePickerDialog.show(requireContext(), selectedStartDate) { picked ->
                selectedStartDate = picked
                updateDateButton()
            }
        }

        binding.btnPickStartTime.setOnClickListener {
            val h = selectedTimeMinutes / 60
            val m = selectedTimeMinutes % 60
            TimePickerDialog(requireContext(), { _, hourOfDay, minute ->
                selectedTimeMinutes = hourOfDay * 60 + minute
                updateDateButton()
            }, h, m, true).show()
        }

        binding.btnResetCounter.setOnClickListener { confirmReset() }
        binding.btnStopCounter.setOnClickListener { toggleActive() }
        binding.btnDelete.setOnClickListener { confirmDelete() }
        binding.btnSave.setOnClickListener { saveCounter() }
    }

    private fun updateDateButton() {
        binding.btnPickStartDate.text = getString(
            R.string.day_counter_start_date_fmt,
            selectedStartDate.formatLong()
        )
        binding.btnPickStartTime.text = getString(
            R.string.day_counter_start_time_fmt,
            DayCounterFormatter.formatTimePersian(selectedTimeMinutes)
        )
    }

    private fun saveCounter() {
        val title = binding.etTitle.text?.toString()?.trim().orEmpty()
        if (title.isEmpty()) {
            binding.tilTitle.error = getString(R.string.error_required)
            return
        }
        binding.tilTitle.error = null

        val note = binding.etNote.text?.toString()?.trim().orEmpty()
        val notifyDaily = binding.cbNotifyDaily.isChecked
        val startEpoch = selectedStartDate.toEpochMillis(selectedTimeMinutes)
        val existing = editingCounter

        val counter = DayCounter(
            id = existing?.id ?: 0L,
            title = title,
            note = note,
            startEpochMillis = startEpoch,
            startJy = selectedStartDate.year,
            startJm = selectedStartDate.month,
            startJd = selectedStartDate.day,
            isActive = existing?.isActive ?: true,
            notifyDaily = notifyDaily,
            stoppedJy = existing?.stoppedJy,
            stoppedJm = existing?.stoppedJm,
            stoppedJd = existing?.stoppedJd
        )

        val db = (requireContext().applicationContext as PeygirApp).database
        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                if (existing == null) {
                    db.dayCounterDao().insert(counter)
                } else {
                    db.dayCounterDao().update(counter)
                }
            }
            com.mrebrahimi.peygir.widget.DayCounterWidgetProvider.updateAll(requireContext())
            dismiss()
        }
    }

    private fun confirmReset() {
        val target = editingCounter ?: return
        val today = JalaliDate.today()
        val oldStart = JalaliDate(target.startJy, target.startJm, target.startJd)
        val streakDays = DayCounterFormatter.elapsedDays(oldStart, today)
        val durationLabel = DayCounterFormatter.formatDurationPersian(streakDays)

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.day_counter_reset)
            .setMessage(getString(R.string.day_counter_reset_confirm, durationLabel))
            .setPositiveButton(R.string.day_counter_reset) { _, _ ->
                val db = (requireContext().applicationContext as PeygirApp).database
                val now = System.currentTimeMillis()
                viewLifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        db.withTransaction {
                            db.dayCounterDao().insertLog(
                                DayCounterLog(
                                    counterId = target.id,
                                    counterTitle = target.title,
                                    eventType = "RESET",
                                    streakDays = streakDays,
                                    startJy = target.startJy,
                                    startJm = target.startJm,
                                    startJd = target.startJd,
                                    endJy = today.year,
                                    endJm = today.month,
                                    endJd = today.day,
                                    epochMillis = now
                                )
                            )
                            db.dayCounterDao().update(
                                target.copy(
                                    startEpochMillis = today.toEpochMillis(DayCounterFormatter.currentTimeMinutes()),
                                    startJy = today.year,
                                    startJm = today.month,
                                    startJd = today.day,
                                    isActive = true,
                                    stoppedJy = null,
                                    stoppedJm = null,
                                    stoppedJd = null
                                )
                            )
                        }
                    }
                    com.mrebrahimi.peygir.widget.DayCounterWidgetProvider.updateAll(requireContext())
                    dismiss()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun toggleActive() {
        val target = editingCounter ?: return
        val today = JalaliDate.today()
        val db = (requireContext().applicationContext as PeygirApp).database
        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                if (target.isActive) {
                    val streakDays = DayCounterFormatter.elapsedDays(
                        JalaliDate(target.startJy, target.startJm, target.startJd),
                        today
                    )
                    db.withTransaction {
                        db.dayCounterDao().insertLog(
                            DayCounterLog(
                                counterId = target.id,
                                counterTitle = target.title,
                                eventType = "FINISHED",
                                streakDays = streakDays,
                                startJy = target.startJy,
                                startJm = target.startJm,
                                startJd = target.startJd,
                                endJy = today.year,
                                endJm = today.month,
                                endJd = today.day,
                                epochMillis = System.currentTimeMillis()
                            )
                        )
                        db.dayCounterDao().update(
                            target.copy(
                                isActive = false,
                                stoppedJy = today.year,
                                stoppedJm = today.month,
                                stoppedJd = today.day
                            )
                        )
                    }
                } else {
                    db.dayCounterDao().update(
                        target.copy(
                            isActive = true,
                            stoppedJy = null,
                            stoppedJm = null,
                            stoppedJd = null
                        )
                    )
                }
            }
            com.mrebrahimi.peygir.widget.DayCounterWidgetProvider.updateAll(requireContext())
            dismiss()
        }
    }

    private fun confirmDelete() {
        val target = editingCounter ?: return
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete)
            .setMessage(getString(R.string.day_counter_delete_confirm, target.title))
            .setPositiveButton(R.string.delete) { _, _ ->
                val db = (requireContext().applicationContext as PeygirApp).database
                viewLifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        db.withTransaction {
                            db.dayCounterDao().deleteLogsForCounter(target.id)
                            db.dayCounterDao().delete(target)
                        }
                    }
                    com.mrebrahimi.peygir.widget.DayCounterWidgetProvider.updateAll(requireContext())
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
        private const val ARG_COUNTER_ID = "counter_id"

        fun newInstance(counterId: Long? = null): DayCounterSheetDialogFragment {
            return DayCounterSheetDialogFragment().apply {
                arguments = Bundle().apply {
                    if (counterId != null) putLong(ARG_COUNTER_ID, counterId)
                }
            }
        }
    }
}
