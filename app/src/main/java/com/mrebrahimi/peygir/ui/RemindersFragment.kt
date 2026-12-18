package com.mrebrahimi.peygir.ui

import android.app.TimePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.adviser.AdviserStateStore
import com.mrebrahimi.peygir.adviser.AdviserSuggestion
import com.mrebrahimi.peygir.adviser.SmartAdviserEngine
import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.core.PersianText
import com.mrebrahimi.peygir.data.Reminder
import com.mrebrahimi.peygir.data.ReminderActionType
import com.mrebrahimi.peygir.data.ReminderSource
import com.mrebrahimi.peygir.data.ReminderStatus
import com.mrebrahimi.peygir.data.ReminderType
import com.mrebrahimi.peygir.data.RepeatUnit
import com.mrebrahimi.peygir.databinding.FragmentRemindersBinding
import com.mrebrahimi.peygir.databinding.ItemReminderBinding
import com.mrebrahimi.peygir.reminder.AlarmScheduler
import com.mrebrahimi.peygir.reminder.RecurrenceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

class RemindersFragment : Fragment() {

    private var _binding: FragmentRemindersBinding? = null
    private val binding get() = _binding!!

    private var allReminders: List<Reminder> = emptyList()
    private var filterMode: FilterMode = FilterMode.ALL_ACTIVE
    private lateinit var adapter: ReminderListAdapter
    private lateinit var adviserStore: AdviserStateStore

    private enum class FilterMode { ALL_ACTIVE, UNSCHEDULED, SHOPPING, EVENTS, DONE }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRemindersBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adviserStore = AdviserStateStore(requireContext())
        adapter = ReminderListAdapter(
            onClick = { reminder ->
                ReminderSheetDialogFragment.newInstance(reminder.id)
                    .show(parentFragmentManager, "edit_reminder")
            },
            onLongClick = { reminder ->
                val options = arrayOf(
                    getString(R.string.action_postpone_with_reason),
                    getString(R.string.action_skip_with_reason)
                )
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(reminder.title)
                    .setItems(options) { _, which ->
                        val type = if (which == 0) ReminderActionType.POSTPONED else ReminderActionType.SKIPPED
                        ReminderReasonDialog.show(requireContext(), reminder, type)
                    }
                    .show()
            },
            onToggleDone = { reminder, isChecked ->
                handleCheckToggle(reminder, isChecked)
            },
            onSetTime = { reminder ->
                promptAssignSchedule(reminder)
            }
        )

        binding.rvReminders.layoutManager = LinearLayoutManager(requireContext())
        binding.rvReminders.adapter = adapter

        binding.chipGroupFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            filterMode = when (checkedIds.firstOrNull()) {
                R.id.chip_unscheduled -> FilterMode.UNSCHEDULED
                R.id.chip_shopping -> FilterMode.SHOPPING
                R.id.chip_events -> FilterMode.EVENTS
                R.id.chip_done -> FilterMode.DONE
                else -> FilterMode.ALL_ACTIVE
            }
            applyFilter()
        }

        val db = (requireContext().applicationContext as PeygirApp).database
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                db.reminderDao().observeAll().collect { list ->
                    allReminders = list
                    applyFilter()
                    refreshAdviser()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshAdviser()
    }

    private fun refreshAdviser() {
        if (_binding == null) return
        val db = (requireContext().applicationContext as PeygirApp).database
        viewLifecycleOwner.lifecycleScope.launch {
            val purchases = withContext(Dispatchers.IO) { db.purchaseDao().getAllOrdered() }
            if (_binding == null) return@launch
            val suggestions = SmartAdviserEngine.generateSuggestions(
                purchases = purchases,
                reminders = allReminders,
                today = JalaliDate.today(),
                dismissedKeys = adviserStore.getDismissedKeys(),
                snoozedUntilMap = adviserStore.getSnoozedUntilMap(),
                nowMillis = System.currentTimeMillis(),
                maxCount = 3
            )
            renderAdviserCard(suggestions)
        }
    }

    private fun renderAdviserCard(suggestions: List<AdviserSuggestion>) {
        if (_binding == null) return
        if (suggestions.isEmpty()) {
            binding.cardAdviser.visibility = View.GONE
            return
        }
        binding.cardAdviser.visibility = View.VISIBLE
        val container = binding.adviserListContainer
        container.removeAllViews()
        val ctx = requireContext()

        for (s in suggestions) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 6, 0, 6)
            }
            val titleTv = TextView(ctx).apply {
                text = "${s.itemName} — ${s.reasonText}"
                textSize = 13f
            }
            val btnRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            val btnAdd = MaterialButton(ctx).apply {
                text = getString(R.string.adviser_btn_add)
                setOnClickListener { acceptSuggestion(s) }
            }
            val btnSnooze = MaterialButton(ctx, null, com.google.android.material.R.attr.borderlessButtonStyle).apply {
                text = getString(R.string.adviser_btn_snooze)
                setOnClickListener {
                    adviserStore.snoozeKey(s.itemKey, System.currentTimeMillis() + 7L * 86_400_000L)
                    refreshAdviser()
                }
            }
            val btnDismiss = MaterialButton(ctx, null, com.google.android.material.R.attr.borderlessButtonStyle).apply {
                text = getString(R.string.adviser_btn_dismiss)
                setOnClickListener {
                    adviserStore.dismissKey(s.itemKey)
                    refreshAdviser()
                }
            }
            btnRow.addView(btnAdd)
            btnRow.addView(btnSnooze)
            btnRow.addView(btnDismiss)
            row.addView(titleTv)
            row.addView(btnRow)
            container.addView(row)
        }
    }

    private fun acceptSuggestion(s: AdviserSuggestion) {
        val ctx = requireContext()
        val db = (ctx.applicationContext as PeygirApp).database
        val reminder = Reminder(
            type = ReminderType.SHOPPING,
            source = ReminderSource.PREDICTED,
            title = s.itemName,
            majorTagId = s.majorTagId,
            subtagId = s.subtagId,
            anchorEpochMillis = s.suggestedDate.toEpochMillis(9 * 60),
            anchorJy = s.suggestedDate.year,
            anchorJm = s.suggestedDate.month,
            anchorJd = s.suggestedDate.day,
            timeOfDayMinutes = 9 * 60,
            repeatInterval = 1,
            repeatUnit = RepeatUnit.NONE,
            advanceOffsets = listOf(0),
            status = ReminderStatus.PENDING,
            note = s.reasonText
        )
        viewLifecycleOwner.lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                val id = db.reminderDao().insert(reminder)
                reminder.copy(id = id)
            }
            AlarmScheduler.scheduleNext(ctx, saved)
        }
    }

    private fun applyFilter() {
        val filtered = when (filterMode) {
            FilterMode.ALL_ACTIVE -> allReminders.filter {
                it.status == ReminderStatus.PENDING || it.status == ReminderStatus.SNOOZED
            }
            FilterMode.UNSCHEDULED -> allReminders.filter {
                (it.status == ReminderStatus.PENDING || it.status == ReminderStatus.SNOOZED) &&
                    it.isUnscheduled
            }
            FilterMode.SHOPPING -> allReminders.filter {
                (it.status == ReminderStatus.PENDING || it.status == ReminderStatus.SNOOZED) &&
                    it.type == ReminderType.SHOPPING
            }
            FilterMode.EVENTS -> allReminders.filter {
                (it.status == ReminderStatus.PENDING || it.status == ReminderStatus.SNOOZED) &&
                    it.type == ReminderType.EVENT
            }
            FilterMode.DONE -> allReminders.filter {
                it.status == ReminderStatus.DONE || it.status == ReminderStatus.DISMISSED
            }
        }
        adapter.submitList(filtered)
        binding.tvEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun promptAssignSchedule(reminder: Reminder) {
        val ctx = requireContext()
        val initialDate = JalaliDate.today()
        JalaliDatePickerDialog.show(ctx, initialDate) { pickedDate ->
            val defaultMinutes = reminder.timeOfDayMinutes.takeIf { it in 0 until 24 * 60 } ?: (9 * 60)
            TimePickerDialog(ctx, { _, hourOfDay, minute ->
                val minutes = hourOfDay * 60 + minute
                val updated = reminder.copy(
                    isUnscheduled = false,
                    status = ReminderStatus.PENDING,
                    snoozedUntil = null,
                    anchorEpochMillis = pickedDate.toEpochMillis(minutes),
                    anchorJy = pickedDate.year,
                    anchorJm = pickedDate.month,
                    anchorJd = pickedDate.day,
                    timeOfDayMinutes = minutes
                )
                val db = (ctx.applicationContext as PeygirApp).database
                viewLifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        db.reminderDao().update(updated)
                        AlarmScheduler.scheduleNext(ctx, updated)
                    }
                }
            }, defaultMinutes / 60, defaultMinutes % 60, true).show()
        }
    }

    private fun handleCheckToggle(reminder: Reminder, isChecked: Boolean) {
        val ctx = requireContext()
        val db = (ctx.applicationContext as PeygirApp).database

        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                if (isChecked) {
                    if (reminder.repeatUnit == RepeatUnit.NONE) {
                        db.reminderDao().update(reminder.copy(status = ReminderStatus.DONE, snoozedUntil = null))
                        AlarmScheduler.cancel(ctx, reminder.id)
                    } else {
                        val updated = reminder.copy(
                            status = ReminderStatus.PENDING,
                            snoozedUntil = null,
                            lastFiredEpochMillis = System.currentTimeMillis()
                        )
                        db.reminderDao().update(updated)
                        AlarmScheduler.scheduleNext(ctx, updated)
                    }
                } else {
                    val restored = reminder.copy(status = ReminderStatus.PENDING, snoozedUntil = null)
                    db.reminderDao().update(restored)
                    AlarmScheduler.scheduleNext(ctx, restored)
                }
            }

            if (isChecked && reminder.type == ReminderType.SHOPPING && _binding != null) {
                MaterialAlertDialogBuilder(ctx)
                    .setTitle(R.string.check_off_log_title)
                    .setMessage(getString(R.string.check_off_log_msg, reminder.title))
                    .setPositiveButton(R.string.btn_log_as_purchase) { _, _ ->
                        PurchaseSheetDialogFragment.newInstance(
                            prefillName = reminder.title,
                            date = JalaliDate.today()
                        ).show(parentFragmentManager, "log_from_reminder")
                    }
                    .setNegativeButton(R.string.btn_just_check_off, null)
                    .show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

private class ReminderListAdapter(
    private val onClick: (Reminder) -> Unit,
    private val onLongClick: (Reminder) -> Unit,
    private val onToggleDone: (Reminder, Boolean) -> Unit,
    private val onSetTime: (Reminder) -> Unit
) : ListAdapter<Reminder, ReminderListAdapter.VH>(DIFF) {

    class VH(val binding: ItemReminderBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemReminderBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val r = getItem(position)

        holder.binding.tvTitle.text = r.title
        if (r.source == ReminderSource.PREDICTED) {
            holder.binding.tvTypeBadge.setText(R.string.badge_predicted_item)
            holder.binding.tvTypeBadge.setTextColor(0xFFB45309.toInt())
        } else {
            holder.binding.tvTypeBadge.setText(
                if (r.type == ReminderType.SHOPPING) R.string.reminder_type_shopping else R.string.reminder_type_event
            )
            holder.binding.tvTypeBadge.setTextColor(0xFF135B57.toInt())
        }

        if (r.isUnscheduled) {
            holder.binding.tvSchedule.setText(R.string.reminder_unscheduled_label)
            val canAssign = r.status != ReminderStatus.DONE && r.status != ReminderStatus.DISMISSED
            holder.binding.btnSetTime.visibility = if (canAssign) View.VISIBLE else View.GONE
            holder.binding.btnSetTime.setOnClickListener { onSetTime(r) }
        } else {
            holder.binding.btnSetTime.visibility = View.GONE
            val now = Instant.now()
            val nextOcc = RecurrenceEngine.nextOccurrence(r, now.minusSeconds(86400))
            val dateStr = if (nextOcc != null) {
                JalaliDate.fromEpochMillis(nextOcc.toEpochMilli()).formatLong()
            } else {
                JalaliDate(r.anchorJy, r.anchorJm, r.anchorJd).formatLong()
            }
            val timeRaw = "%02d:%02d".format(r.timeOfDayMinutes / 60, r.timeOfDayMinutes % 60)
            val timeStr = PersianText.toPersianDigits(timeRaw)
            val repeatStr = if (r.repeatUnit != RepeatUnit.NONE) {
                " • ${RecurrenceEngine.formatRepeatPersian(r.repeatInterval, r.repeatUnit)}"
            } else {
                ""
            }
            holder.binding.tvSchedule.text = "$dateStr • $timeStr$repeatStr"
        }

        holder.binding.cbDone.setOnCheckedChangeListener(null)
        holder.binding.cbDone.isChecked = r.status == ReminderStatus.DONE
        holder.binding.cbDone.setOnCheckedChangeListener { _, isChecked ->
            onToggleDone(r, isChecked)
        }

        holder.itemView.setOnClickListener { onClick(r) }
        holder.itemView.setOnLongClickListener {
            onLongClick(r)
            true
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<Reminder>() {
            override fun areItemsTheSame(a: Reminder, b: Reminder): Boolean = a.id == b.id
            override fun areContentsTheSame(a: Reminder, b: Reminder): Boolean = a == b
        }
    }
}