package com.mrebrahimi.peygir.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.core.PersianText
import com.mrebrahimi.peygir.data.Reminder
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

    private enum class FilterMode { ALL_ACTIVE, SHOPPING, EVENTS, DONE }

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

        adapter = ReminderListAdapter(
            onClick = { reminder ->
                ReminderSheetDialogFragment.newInstance(reminder.id)
                    .show(parentFragmentManager, "edit_reminder")
            },
            onToggleDone = { reminder, isChecked ->
                handleCheckToggle(reminder, isChecked)
            }
        )

        binding.rvReminders.layoutManager = LinearLayoutManager(requireContext())
        binding.rvReminders.adapter = adapter

        binding.chipGroupFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            filterMode = when (checkedIds.firstOrNull()) {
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
                }
            }
        }
    }

    private fun applyFilter() {
        val filtered = when (filterMode) {
            FilterMode.ALL_ACTIVE -> allReminders.filter {
                it.status == ReminderStatus.PENDING || it.status == ReminderStatus.SNOOZED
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
    private val onToggleDone: (Reminder, Boolean) -> Unit
) : ListAdapter<Reminder, ReminderListAdapter.VH>(DIFF) {

    class VH(val binding: ItemReminderBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemReminderBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val r = getItem(position)
        val ctx = holder.itemView.context

        holder.binding.tvTitle.text = r.title
        holder.binding.tvTypeBadge.setText(
            if (r.type == ReminderType.EVENT) R.string.reminder_type_event else R.string.reminder_type_shopping
        )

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

        holder.binding.cbDone.setOnCheckedChangeListener(null)
        holder.binding.cbDone.isChecked = r.status == ReminderStatus.DONE
        holder.binding.cbDone.setOnCheckedChangeListener { _, isChecked ->
            onToggleDone(r, isChecked)
        }

        holder.itemView.setOnClickListener { onClick(r) }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<Reminder>() {
            override fun areItemsTheSame(a: Reminder, b: Reminder): Boolean = a.id == b.id
            override fun areContentsTheSame(a: Reminder, b: Reminder): Boolean = a == b
        }
    }
}