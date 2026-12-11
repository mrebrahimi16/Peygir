package com.mrebrahimi.peygir.ui

import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.core.DayCounterFormatter
import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.core.PersianText
import com.mrebrahimi.peygir.data.DayCounter
import com.mrebrahimi.peygir.data.DayLog
import com.mrebrahimi.peygir.data.Reminder
import com.mrebrahimi.peygir.data.ReminderActionLog
import com.mrebrahimi.peygir.data.ReminderActionType
import com.mrebrahimi.peygir.data.ReminderStatus
import com.mrebrahimi.peygir.databinding.FragmentTodayBinding
import com.mrebrahimi.peygir.reminder.RecurrenceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

class TodayFragment : Fragment() {

    private var _binding: FragmentTodayBinding? = null
    private val binding get() = _binding!!

    private val today = JalaliDate.today()

    private data class TodayEntry(
        val timeMinutes: Int,
        val title: String,
        val hasAlarm: Boolean,
        val isDone: Boolean,
        val reminder: Reminder? = null,
        val dayLog: DayLog? = null,
        val actionLog: ReminderActionLog? = null
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTodayBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.tvTodayDate.text = today.formatLong()
        binding.btnAllReminders.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, RemindersFragment())
                .addToBackStack("all_reminders")
                .commit()
        }
        binding.btnManageCounters.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, DayCountersFragment())
                .addToBackStack("day_counters")
                .commit()
        }

        val db = (requireContext().applicationContext as PeygirApp).database
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(
                    db.reminderDao().observeAll(),
                    db.dayLogDao().observeByJalaliMonth(today.year, today.month),
                    db.reminderLogDao().observeAll(),
                    db.dayCounterDao().observeAll()
                ) { reminders, logs, actionLogs, counters ->
                    listOf(reminders, logs, actionLogs, counters)
                }.collect { tuple ->
                    @Suppress("UNCHECKED_CAST")
                    val reminders = tuple[0] as List<Reminder>
                    @Suppress("UNCHECKED_CAST")
                    val logs = tuple[1] as List<DayLog>
                    @Suppress("UNCHECKED_CAST")
                    val actionLogs = tuple[2] as List<ReminderActionLog>
                    @Suppress("UNCHECKED_CAST")
                    val counters = tuple[3] as List<DayCounter>
                    renderToday(reminders, logs, actionLogs)
                    renderCounters(counters)
                }
            }
        }
    }

    private fun renderToday(
        allReminders: List<Reminder>,
        monthLogs: List<DayLog>,
        allActionLogs: List<ReminderActionLog>
    ) {
        if (_binding == null) return
        val zone = ZoneId.systemDefault()
        val dayStart = Instant.ofEpochMilli(today.toEpochMillis(0, zone))
        val dayEnd = Instant.ofEpochMilli(today.toEpochMillis(23 * 60 + 59, zone))

        val todayReminders = allReminders.filter { r ->
            r.status != ReminderStatus.DISMISSED &&
                RecurrenceEngine.occurrencesBetween(r, dayStart, dayEnd, zone).isNotEmpty()
        }

        val totalReminders = todayReminders.size
        val doneReminders = todayReminders.count { it.status == ReminderStatus.DONE }
        val nextReminder = todayReminders
            .filter { it.status != ReminderStatus.DONE }
            .minByOrNull { it.timeOfDayMinutes }

        renderProgressBar(totalReminders, doneReminders)
        binding.tvProgressSummary.text = when {
            totalReminders == 0 -> getString(R.string.today_no_reminders)
            nextReminder != null -> getString(
                R.string.today_progress_next_fmt,
                PersianText.toPersianDigits(doneReminders.toString()),
                PersianText.toPersianDigits(totalReminders.toString()),
                nextReminder.title
            )
            else -> getString(
                R.string.today_progress_all_done_fmt,
                PersianText.toPersianDigits(doneReminders.toString()),
                PersianText.toPersianDigits(totalReminders.toString())
            )
        }

        val todayActionLogs = allActionLogs.filter {
            it.jy == today.year && it.jm == today.month && it.jd == today.day
        }
        val latestActionByReminder = todayActionLogs.groupBy { it.reminderId }
            .mapValues { (_, logs) -> logs.maxByOrNull { it.epochMillis } }

        val entries = mutableListOf<TodayEntry>()
        val shownReminderIds = HashSet<Long>()
        for (r in todayReminders) {
            shownReminderIds.add(r.id)
            entries.add(
                TodayEntry(
                    timeMinutes = r.timeOfDayMinutes,
                    title = r.title,
                    hasAlarm = true,
                    isDone = r.status == ReminderStatus.DONE,
                    reminder = r,
                    actionLog = latestActionByReminder[r.id]
                )
            )
        }
        for ((remId, log) in latestActionByReminder) {
            if (log == null || shownReminderIds.contains(remId)) continue
            val existingRem = allReminders.firstOrNull { it.id == remId }
            val lt = Instant.ofEpochMilli(log.epochMillis).atZone(zone).toLocalTime()
            entries.add(
                TodayEntry(
                    timeMinutes = existingRem?.timeOfDayMinutes ?: (lt.hour * 60 + lt.minute),
                    title = log.reminderTitle,
                    hasAlarm = true,
                    isDone = false,
                    reminder = existingRem,
                    actionLog = log
                )
            )
        }

        val todayLogs = monthLogs.filter { it.jd == today.day }
        for (log in todayLogs) {
            val lt = Instant.ofEpochMilli(log.epochMillis).atZone(zone).toLocalTime()
            entries.add(
                TodayEntry(
                    timeMinutes = lt.hour * 60 + lt.minute,
                    title = log.title,
                    hasAlarm = false,
                    isDone = false,
                    dayLog = log
                )
            )
        }

        entries.sortBy { it.timeMinutes }

        val container = binding.todayEventsContainer
        container.removeAllViews()
        binding.tvTodayEmpty.visibility = if (entries.isEmpty()) View.VISIBLE else View.GONE

        val ctx = requireContext()
        entries.forEachIndexed { index, entry ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(4, 24, 4, 24)
                val outValue = TypedValue()
                ctx.theme.resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)
                setBackgroundResource(outValue.resourceId)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    when {
                        entry.reminder != null -> ReminderSheetDialogFragment.newInstance(entry.reminder.id)
                            .show(parentFragmentManager, "edit_reminder")
                        entry.dayLog != null -> DayLogSheetDialogFragment.newInstance(logId = entry.dayLog.id)
                            .show(parentFragmentManager, "edit_day_log")
                    }
                }
                if (entry.reminder != null) {
                    setOnLongClickListener {
                        showReminderActions(entry.reminder)
                        true
                    }
                }
            }

            val redColor = 0xFFDC2626.toInt()
            val actionLog = entry.actionLog

            val icon = ImageView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(48, 48).apply {
                    marginEnd = 24
                }
                setImageResource(
                    if (entry.hasAlarm) R.drawable.ic_bell_outline else R.drawable.ic_circle_outline
                )
                if (actionLog != null && !entry.isDone) {
                    setColorFilter(redColor)
                }
            }

            val titleCol = LinearLayout(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                orientation = LinearLayout.VERTICAL
            }

            val titleTv = TextView(ctx).apply {
                text = entry.title
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge)
                if (entry.isDone) {
                    paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                    alpha = 0.55f
                } else if (actionLog != null) {
                    setTextColor(redColor)
                }
            }
            titleCol.addView(titleTv)

            if (actionLog != null && !entry.isDone) {
                val statusText = if (actionLog.actionType == ReminderActionType.POSTPONED) {
                    getString(R.string.today_status_postponed_fmt, actionLog.reasonText)
                } else {
                    getString(R.string.today_status_skipped_fmt, actionLog.reasonText)
                }
                val subTv = TextView(ctx).apply {
                    text = statusText
                    setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
                    setTextColor(redColor)
                }
                titleCol.addView(subTv)
            }

            val timeStr = PersianText.toPersianDigits(
                "%02d:%02d".format(entry.timeMinutes / 60, entry.timeMinutes % 60)
            )
            val timeTv = TextView(ctx).apply {
                text = timeStr
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium)
                if (actionLog != null && !entry.isDone) {
                    setTextColor(redColor)
                } else {
                    alpha = 0.7f
                }
            }

            row.addView(icon)
            row.addView(titleCol)
            if (entry.reminder != null) {
                val actionTv = TextView(ctx).apply {
                    text = getString(R.string.btn_postpone_skip_short)
                    setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelSmall)
                    setPadding(16, 8, 16, 8)
                    setOnClickListener { showReminderActions(entry.reminder) }
                }
                row.addView(actionTv)
            }
            row.addView(timeTv)
            container.addView(row)

            if (index < entries.lastIndex) {
                val divider = View(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        1
                    )
                    setBackgroundColor(0x22888888)
                }
                container.addView(divider)
            }
        }
    }

    private fun renderProgressBar(total: Int, done: Int) {
        val segContainer = binding.progressSegments
        segContainer.removeAllViews()
        val ctx = requireContext()
        val count = total.coerceAtLeast(1)
        for (i in 0 until count) {
            val isFilled = total > 0 && i < done
            val seg = View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    if (i < count - 1) marginEnd = 8
                }
                background = GradientDrawable().apply {
                    cornerRadius = 12f
                    setColor(if (isFilled) 0xFF1E9E55.toInt() else 0x44888888)
                }
            }
            segContainer.addView(seg)
        }
    }

    private fun showReminderActions(reminder: Reminder) {
        val doneLabel = if (reminder.status == ReminderStatus.DONE) {
            getString(R.string.action_mark_pending)
        } else {
            getString(R.string.action_mark_done)
        }
        val options = arrayOf(
            doneLabel,
            getString(R.string.action_postpone_with_reason),
            getString(R.string.action_skip_with_reason)
        )
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(reminder.title)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> toggleReminderDone(reminder)
                    1 -> ReminderReasonDialog.show(requireContext(), reminder, ReminderActionType.POSTPONED)
                    else -> ReminderReasonDialog.show(requireContext(), reminder, ReminderActionType.SKIPPED)
                }
            }
            .show()
    }

    private fun toggleReminderDone(reminder: Reminder) {
        val db = (requireContext().applicationContext as PeygirApp).database
        val nextStatus = if (reminder.status == ReminderStatus.DONE) {
            ReminderStatus.PENDING
        } else {
            ReminderStatus.DONE
        }
        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                db.reminderDao().update(reminder.copy(status = nextStatus))
            }
        }
    }

    private fun renderCounters(counters: List<DayCounter>) {
        if (_binding == null) return
        val active = counters.filter { it.isActive }
        binding.cardTodayCounters.visibility = if (active.isEmpty()) View.GONE else View.VISIBLE
        val container = binding.todayCountersContainer
        container.removeAllViews()
        if (active.isEmpty()) return

        val ctx = requireContext()
        active.forEachIndexed { idx, counter ->
            val start = JalaliDate(counter.startJy, counter.startJm, counter.startJd)
            val elapsedText = DayCounterFormatter.formatElapsedWithTimePersian(
                counter.startEpochMillis,
                start,
                today
            )

            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(4, 14, 4, 14)
                val outValue = TypedValue()
                ctx.theme.resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)
                setBackgroundResource(outValue.resourceId)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    DayCounterSheetDialogFragment.newInstance(counter.id)
                        .show(parentFragmentManager, "edit_day_counter")
                }
            }
            val titleTv = TextView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = counter.title
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge)
            }
            val badgeTv = TextView(ctx).apply {
                text = elapsedText
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelLarge)
                setTextColor(0xFF0EA5E9.toInt())
            }
            row.addView(titleTv)
            row.addView(badgeTv)
            container.addView(row)

            if (idx < active.lastIndex) {
                val divider = View(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
                    setBackgroundColor(0x22888888)
                }
                container.addView(divider)
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
