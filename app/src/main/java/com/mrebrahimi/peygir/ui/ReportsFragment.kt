package com.mrebrahimi.peygir.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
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
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.core.AppPrefs
import com.mrebrahimi.peygir.core.DayCounterFormatter
import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.core.MoneyFormatter
import com.mrebrahimi.peygir.core.PersianText
import com.mrebrahimi.peygir.data.DayCounter
import com.mrebrahimi.peygir.data.DayCounterLog
import com.mrebrahimi.peygir.data.MajorTag
import com.mrebrahimi.peygir.data.PurchaseChannel
import com.mrebrahimi.peygir.data.PurchaseItemStatus
import com.mrebrahimi.peygir.data.PurchaseWithTags
import com.mrebrahimi.peygir.data.ReminderActionLog
import com.mrebrahimi.peygir.data.ReminderActionType
import com.mrebrahimi.peygir.data.RepeatUnit
import com.mrebrahimi.peygir.data.ShoppingTrip
import com.mrebrahimi.peygir.data.Subtag
import com.mrebrahimi.peygir.data.TripStatus
import com.mrebrahimi.peygir.reminder.RecurrenceEngine
import java.time.Instant
import java.time.ZoneId
import com.mrebrahimi.peygir.databinding.FragmentReportsBinding
import com.mrebrahimi.peygir.databinding.ItemPurchaseBinding
import com.mrebrahimi.peygir.reports.DateRangePreset
import com.mrebrahimi.peygir.reports.ReportCalculator
import com.mrebrahimi.peygir.reports.TagSlice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReportsFragment : Fragment() {

    private var _binding: FragmentReportsBinding? = null
    private val binding get() = _binding!!

    private val today = JalaliDate.today()
    private var preset: DateRangePreset = DateRangePreset.THIS_MONTH
    private var fromDate: JalaliDate = ReportCalculator.resolveRange(DateRangePreset.THIS_MONTH, today).first
    private var toDate: JalaliDate = ReportCalculator.resolveRange(DateRangePreset.THIS_MONTH, today).second

    private var selectedMajorId: Long? = null
    private var selectedSubtagId: Long? = null
    private var selectedChannel: String? = null

    private enum class ListMode { ITEMS, TRIPS, TASKS, COUNTERS }

    private var allItems: List<PurchaseWithTags> = emptyList()
    private var allTrips: List<ShoppingTrip> = emptyList()
    private var allReminderLogs: List<ReminderActionLog> = emptyList()
    private var allCounters: List<DayCounter> = emptyList()
    private var allCounterLogs: List<DayCounterLog> = emptyList()
    private var listMode: ListMode = ListMode.ITEMS
    private var majorTags: List<MajorTag> = emptyList()
    private var subtags: List<Subtag> = emptyList()
    private var currentQuery: String = ""

    private lateinit var adapter: PurchaseAdapter
    private lateinit var tripAdapter: TripAdapter
    private lateinit var taskLogAdapter: TaskLogSummaryAdapter
    private lateinit var counterLogAdapter: CounterLogSummaryAdapter
    private lateinit var prefs: AppPrefs

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentReportsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        prefs = AppPrefs(requireContext())
        adapter = PurchaseAdapter(
            prefs = prefs,
            onClick = { item ->
                val tripId = item.purchase.tripId
                if (tripId != null) {
                    ShoppingTripSheetDialogFragment.newInstance(tripId = tripId)
                        .show(parentFragmentManager, "edit_trip")
                } else {
                    PurchaseSheetDialogFragment.newInstance(item.purchase.id)
                        .show(parentFragmentManager, "edit_purchase")
                }
            },
            onLongClick = { item ->
                confirmDelete(item)
            }
        )

        tripAdapter = TripAdapter(prefs = prefs) { trip ->
            ShoppingTripSheetDialogFragment.newInstance(tripId = trip.id)
                .show(parentFragmentManager, "edit_trip")
        }

        taskLogAdapter = TaskLogSummaryAdapter { row ->
            val details = row.logs.joinToString("\n") { log ->
                val date = JalaliDate(log.jy, log.jm, log.jd).formatNumeric()
                val typeLabel = if (log.actionType == ReminderActionType.POSTPONED) {
                    getString(R.string.action_label_postponed)
                } else {
                    getString(R.string.action_label_skipped)
                }
                "$date • $typeLabel: ${log.reasonText}"
            }
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(row.title)
                .setMessage(details)
                .setPositiveButton(R.string.ok, null)
                .show()
        }

        counterLogAdapter = CounterLogSummaryAdapter { row ->
            val details = row.logs.joinToString("\n") { log ->
                val startStr = JalaliDate(log.startJy, log.startJm, log.startJd).formatNumeric()
                val endStr = JalaliDate(log.endJy, log.endJm, log.endJd).formatNumeric()
                val durStr = DayCounterFormatter.formatDurationPersian(log.streakDays)
                val evLabel = if (log.eventType == "RESET") {
                    getString(R.string.counter_event_reset)
                } else {
                    getString(R.string.counter_event_finished)
                }
                "$endStr • $evLabel — $durStr ($startStr → $endStr)"
            }.ifBlank {
                DayCounterFormatter.formatElapsedPersian(row.currentDays)
            }
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(row.title)
                .setMessage(details)
                .setPositiveButton(R.string.ok, null)
                .show()
        }

        binding.chipGroupListMode.setOnCheckedStateChangeListener { _, checkedIds ->
            listMode = when (checkedIds.firstOrNull()) {
                R.id.chip_mode_trips -> ListMode.TRIPS
                R.id.chip_mode_tasks -> ListMode.TASKS
                R.id.chip_mode_counters -> ListMode.COUNTERS
                else -> ListMode.ITEMS
            }
            binding.rvPurchases.adapter = when (listMode) {
                ListMode.ITEMS -> adapter
                ListMode.TRIPS -> tripAdapter
                ListMode.TASKS -> taskLogAdapter
                ListMode.COUNTERS -> counterLogAdapter
            }
            renderListOnly()
        }

        binding.rvPurchases.layoutManager = LinearLayoutManager(requireContext())
        binding.rvPurchases.adapter = adapter

        binding.chipGroupRange.setOnCheckedStateChangeListener { _, checkedIds ->
            preset = when (checkedIds.firstOrNull()) {
                R.id.chip_last_month -> DateRangePreset.LAST_MONTH
                R.id.chip_this_season -> DateRangePreset.THIS_SEASON
                R.id.chip_this_year -> DateRangePreset.THIS_YEAR
                R.id.chip_custom -> DateRangePreset.CUSTOM
                else -> DateRangePreset.THIS_MONTH
            }
            if (preset != DateRangePreset.CUSTOM) {
                val range = ReportCalculator.resolveRange(preset, today)
                fromDate = range.first
                toDate = range.second
            }
            renderAll()
        }

        binding.chipGroupChannel.setOnCheckedStateChangeListener { _, checkedIds ->
            selectedChannel = when (checkedIds.firstOrNull()) {
                R.id.chip_channel_in_person -> PurchaseChannel.IN_PERSON.name
                R.id.chip_channel_online -> PurchaseChannel.ONLINE.name
                else -> null
            }
            renderAll()
        }

        binding.btnFromDate.setOnClickListener {
            JalaliDatePickerDialog.show(requireContext(), fromDate) { picked ->
                fromDate = picked
                if (toDate < fromDate) toDate = fromDate
                binding.chipCustom.isChecked = true
                preset = DateRangePreset.CUSTOM
                renderAll()
            }
        }

        binding.btnToDate.setOnClickListener {
            JalaliDatePickerDialog.show(requireContext(), toDate) { picked ->
                toDate = picked
                if (fromDate > toDate) fromDate = toDate
                binding.chipCustom.isChecked = true
                preset = DateRangePreset.CUSTOM
                renderAll()
            }
        }

        binding.btnDrillBack.setOnClickListener {
            if (selectedSubtagId != null) {
                selectedSubtagId = null
            } else {
                selectedMajorId = null
            }
            renderAll()
        }

        binding.donutChart.onSliceSelected = { slice -> handleSliceTap(slice) }

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                currentQuery = PersianText.normalizeItemKey(s?.toString().orEmpty())
                renderListOnly()
            }
        })

        val db = (requireContext().applicationContext as PeygirApp).database
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(
                    db.purchaseDao().observeAllWithTags(),
                    db.tagDao().observeMajorTags(),
                    db.tagDao().observeAllSubtags(),
                    db.shoppingTripDao().observeAll(),
                    db.reminderLogDao().observeAll(),
                    db.dayCounterDao().observeAll(),
                    db.dayCounterDao().observeAllLogs()
                ) { tuple ->
                    tuple
                }.collect { tuple ->
                    @Suppress("UNCHECKED_CAST")
                    allItems = tuple[0] as List<PurchaseWithTags>
                    @Suppress("UNCHECKED_CAST")
                    majorTags = tuple[1] as List<MajorTag>
                    @Suppress("UNCHECKED_CAST")
                    subtags = tuple[2] as List<Subtag>
                    @Suppress("UNCHECKED_CAST")
                    allTrips = tuple[3] as List<ShoppingTrip>
                    @Suppress("UNCHECKED_CAST")
                    allReminderLogs = tuple[4] as List<ReminderActionLog>
                    @Suppress("UNCHECKED_CAST")
                    allCounters = tuple[5] as List<DayCounter>
                    @Suppress("UNCHECKED_CAST")
                    allCounterLogs = tuple[6] as List<DayCounterLog>
                    renderAll()
                }
            }
        }
    }

    private fun handleSliceTap(slice: TagSlice) {
        if (selectedMajorId == null) {
            selectedMajorId = slice.id
            selectedSubtagId = null
        } else if (selectedSubtagId == null) {
            selectedSubtagId = slice.id
        }
        renderAll()
    }

    private fun renderAll() {
        if (_binding == null) return
        binding.btnFromDate.text = getString(R.string.from_date_fmt, fromDate.formatNumeric())
        binding.btnToDate.text = getString(R.string.to_date_fmt, toDate.formatNumeric())

        val boughtItems = allItems.filter {
            it.purchase.itemStatus == PurchaseItemStatus.BOUGHT.name &&
                (selectedChannel == null || it.tripChannel == selectedChannel)
        }
        val rawPurchases = boughtItems.map { it.purchase }
        val inRange = ReportCalculator.filterByJalaliRange(rawPurchases, fromDate, toDate)
        val totalRial = inRange.sumOf { it.totalPriceRial }
        binding.tvKpiTotal.text = MoneyFormatter.format(totalRial, prefs.currencyDisplay)

        // Monthly comparisons (against current/anchor month)
        val (prevY, prevM) = ReportCalculator.previousJalaliMonth(today.year, today.month)
        val thisMonthSum = ReportCalculator.sumMonth(rawPurchases, today.year, today.month)
        val prevMonthSum = ReportCalculator.sumMonth(rawPurchases, prevY, prevM)
        val lastYearSum = ReportCalculator.sumMonth(rawPurchases, today.year - 1, today.month)

        val momDelta = ReportCalculator.percentDelta(thisMonthSum, prevMonthSum)
        val yoyDelta = ReportCalculator.percentDelta(thisMonthSum, lastYearSum)
        val momText = formatDelta(getString(R.string.cmp_prev_month), momDelta)
        val yoyText = formatDelta(getString(R.string.cmp_last_year), yoyDelta)
        binding.tvKpiComparisons.text = "$momText  •  $yoyText"

        // Donut & Drill-down
        val activeMajorId = selectedMajorId
        val activeSubId = selectedSubtagId
        val slices = when {
            activeMajorId == null -> {
                binding.tvBreakdownTitle.setText(R.string.breakdown_major_title)
                binding.btnDrillBack.visibility = View.GONE
                ReportCalculator.aggregateByMajorTag(inRange, majorTags)
            }
            activeSubId == null -> {
                val majorName = majorTags.firstOrNull { it.id == activeMajorId }?.name ?: "—"
                binding.tvBreakdownTitle.text = getString(R.string.breakdown_sub_title, majorName)
                binding.btnDrillBack.visibility = View.VISIBLE
                ReportCalculator.aggregateBySubtag(inRange, activeMajorId, subtags)
            }
            else -> {
                val subName = subtags.firstOrNull { it.id == activeSubId }?.name ?: "—"
                binding.tvBreakdownTitle.text = getString(R.string.breakdown_items_title, subName)
                binding.btnDrillBack.visibility = View.VISIBLE
                ReportCalculator.aggregateBySubtag(inRange, activeMajorId, subtags)
                    .filter { it.id == activeSubId }
            }
        }

        val cartCount = inRange.mapNotNull { it.tripId }.distinct().size + inRange.count { it.tripId == null }
        val countStr = PersianText.toPersianDigits(cartCount.toString())
        binding.donutChart.setData(slices, getString(R.string.donut_center_count, countStr))
        renderLegend(slices)

        val trend = ReportCalculator.monthlyTrend(rawPurchases, today.year, today.month, 6)
        binding.trendChart.setData(trend)

        renderListOnly()
    }

    private fun renderLegend(slices: List<TagSlice>) {
        val container = binding.legendContainer
        container.removeAllViews()
        val ctx = requireContext()
        for (slice in slices) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(6, 8, 6, 8)
                setOnClickListener { handleSliceTap(slice) }
            }
            val dot = View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(22, 22).apply {
                    marginEnd = 16
                    gravity = android.view.Gravity.CENTER_VERTICAL
                }
                setBackgroundColor(slice.color)
            }
            val labelTv = TextView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = slice.label
            }
            val pct = PersianText.toPersianDigits("${slice.percent.toInt()}%")
            val amt = MoneyFormatter.format(slice.totalRial, prefs.currencyDisplay)
            val valTv = TextView(ctx).apply {
                text = "$amt ($pct)"
            }
            row.addView(dot)
            row.addView(labelTv)
            row.addView(valTv)
            container.addView(row)
        }
    }

    private fun renderListOnly() {
        binding.tvTasksSummary.visibility =
            if (listMode == ListMode.TASKS || listMode == ListMode.COUNTERS) View.VISIBLE else View.GONE

        if (listMode == ListMode.COUNTERS) {
            val logsInRange = allCounterLogs.filter { log ->
                val d = JalaliDate(log.endJy, log.endJm, log.endJd)
                val inDate = d >= fromDate && d <= toDate
                val matchesQuery = currentQuery.isEmpty() ||
                    PersianText.normalizeItemKey(log.counterTitle).contains(currentQuery)
                inDate && matchesQuery
            }
            val resetLogs = logsInRange.filter { it.eventType == "RESET" }
            val allStreaks = logsInRange.map { it.streakDays } + allCounters.filter { it.isActive }.map {
                DayCounterFormatter.elapsedDays(JalaliDate(it.startJy, it.startJm, it.startJd), today)
            }
            val bestStreak = allStreaks.maxOrNull() ?: 0
            val avgStreak = if (resetLogs.isEmpty()) 0 else resetLogs.sumOf { it.streakDays } / resetLogs.size
            binding.tvTasksSummary.text = getString(
                R.string.counters_report_summary_fmt,
                PersianText.toPersianDigits(resetLogs.size.toString()),
                DayCounterFormatter.formatDurationPersian(bestStreak),
                DayCounterFormatter.formatDurationPersian(avgStreak)
            )

            val logsByCounter = logsInRange.groupBy { it.counterId }
            val rows = allCounters.filter { c ->
                currentQuery.isEmpty() || PersianText.normalizeItemKey(c.title).contains(currentQuery)
            }.map { c ->
                val cLogs = logsByCounter[c.id].orEmpty().sortedByDescending { it.epochMillis }
                val start = JalaliDate(c.startJy, c.startJm, c.startJd)
                val endRef = if (!c.isActive && c.stoppedJy != null && c.stoppedJm != null && c.stoppedJd != null) {
                    JalaliDate(c.stoppedJy, c.stoppedJm, c.stoppedJd)
                } else {
                    today
                }
                val currentDays = DayCounterFormatter.elapsedDays(start, endRef)
                val resets = cLogs.count { it.eventType == "RESET" }
                val best = (cLogs.map { it.streakDays } + currentDays).maxOrNull() ?: currentDays
                CounterLogRow(
                    counterId = c.id,
                    title = c.title,
                    isActive = c.isActive,
                    currentDays = currentDays,
                    resetCount = resets,
                    bestDays = best,
                    startDate = start,
                    logs = cLogs
                )
            }
            counterLogAdapter.submitList(rows)
            binding.tvEmpty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
            return
        }

        if (listMode == ListMode.TASKS) {
            val inRangeLogs = allReminderLogs.filter { log ->
                val d = JalaliDate(log.jy, log.jm, log.jd)
                val inDate = d >= fromDate && d <= toDate
                val matchesQuery = currentQuery.isEmpty() ||
                    PersianText.normalizeItemKey(log.reminderTitle).contains(currentQuery) ||
                    PersianText.normalizeItemKey(log.reasonText).contains(currentQuery)
                inDate && matchesQuery
            }

            val totalPostponed = inRangeLogs.count { it.actionType == ReminderActionType.POSTPONED }
            val totalSkipped = inRangeLogs.count { it.actionType == ReminderActionType.SKIPPED }
            val topReasons = inRangeLogs.groupingBy { it.reasonText }.eachCount()
                .entries.sortedByDescending { it.value }.take(3)
                .joinToString(" • ") { "${it.key} (${PersianText.toPersianDigits(it.value.toString())})" }
            binding.tvTasksSummary.text = getString(
                R.string.tasks_report_summary_fmt,
                PersianText.toPersianDigits(totalPostponed.toString()),
                PersianText.toPersianDigits(totalSkipped.toString()),
                topReasons.ifBlank { "—" }
            )

            val grouped = inRangeLogs.groupBy { it.reminderId to it.reminderTitle }
            val rows = grouped.map { (key, logs) ->
                val latest = logs.maxBy { it.epochMillis }
                val postponed = logs.count { it.actionType == ReminderActionType.POSTPONED }
                val skipped = logs.count { it.actionType == ReminderActionType.SKIPPED }
                val topReason = logs.groupingBy { it.reasonText }.eachCount()
                    .maxByOrNull { it.value }?.key ?: "—"
                TaskLogRow(
                    reminderId = key.first,
                    title = key.second,
                    repeatUnit = latest.repeatUnit,
                    postponedCount = postponed,
                    skippedCount = skipped,
                    topReason = topReason,
                    latestDate = JalaliDate(latest.jy, latest.jm, latest.jd),
                    logs = logs.sortedByDescending { it.epochMillis }
                )
            }.sortedWith(
                compareByDescending<TaskLogRow> { it.repeatUnit != RepeatUnit.NONE }
                    .thenByDescending { it.postponedCount + it.skippedCount }
            )

            taskLogAdapter.submitList(rows)
            binding.tvEmpty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
            return
        }

        if (listMode == ListMode.TRIPS) {
            val tripRows = allTrips.mapNotNull { trip ->
                val d = JalaliDate(trip.jy, trip.jm, trip.jd)
                if (d < fromDate || d > toDate) return@mapNotNull null
                if (selectedChannel != null && trip.channel != selectedChannel) return@mapNotNull null
                val itemsInTrip = allItems.filter { it.purchase.tripId == trip.id }
                val matchesQuery = currentQuery.isEmpty() ||
                    PersianText.normalizeItemKey(trip.title).contains(currentQuery) ||
                    itemsInTrip.any {
                        it.purchase.itemKey.contains(currentQuery) ||
                            PersianText.normalizeItemKey(it.purchase.tags).contains(currentQuery)
                    }
                if (!matchesQuery) return@mapNotNull null
                val boughtCount = itemsInTrip.count { it.purchase.itemStatus == PurchaseItemStatus.BOUGHT.name }
                val unavailableCount = itemsInTrip.count { it.purchase.itemStatus == PurchaseItemStatus.UNAVAILABLE.name }
                val extraCount = itemsInTrip.count { !it.purchase.wasPlanned }
                val totalRial = itemsInTrip
                    .filter { it.purchase.itemStatus == PurchaseItemStatus.BOUGHT.name }
                    .sumOf { it.purchase.totalPriceRial }
                TripRow(trip, itemsInTrip.size, boughtCount, unavailableCount, extraCount, totalRial)
            }
            tripAdapter.submitList(tripRows)
            binding.tvEmpty.visibility = if (tripRows.isEmpty()) View.VISIBLE else View.GONE
            return
        }

        val filtered = allItems.filter { row ->
            val p = row.purchase
            val d = JalaliDate(p.jy, p.jm, p.jd)
            val inDate = d >= fromDate && d <= toDate
            val matchesChannel = selectedChannel == null || row.tripChannel == selectedChannel
            val matchesMajor = selectedMajorId == null || p.majorTagId == selectedMajorId
            val matchesSub = selectedSubtagId == null || p.subtagId == selectedSubtagId
            val matchesQuery = currentQuery.isEmpty() ||
                p.itemKey.contains(currentQuery) ||
                PersianText.normalizeItemKey(row.majorName).contains(currentQuery) ||
                PersianText.normalizeItemKey(row.subtagName).contains(currentQuery) ||
                PersianText.normalizeItemKey(p.tags).contains(currentQuery)
            inDate && matchesChannel && matchesMajor && matchesSub && matchesQuery
        }
        adapter.submitList(filtered)
        binding.tvEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun formatDelta(label: String, delta: Int?): String {
        if (delta == null) return "$label: —"
        val arrow = if (delta >= 0) "▲" else "▼"
        val absPct = PersianText.toPersianDigits("${kotlin.math.abs(delta)}%")
        return "$label: $arrow $absPct"
    }

    private fun confirmDelete(item: PurchaseWithTags) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_purchase_title)
            .setMessage(getString(R.string.delete_purchase_confirm, item.purchase.itemName))
            .setPositiveButton(R.string.delete) { _, _ ->
                val db = (requireContext().applicationContext as PeygirApp).database
                viewLifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) { db.purchaseDao().delete(item.purchase) }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

private class PurchaseAdapter(
    private val prefs: AppPrefs,
    private val onClick: (PurchaseWithTags) -> Unit,
    private val onLongClick: (PurchaseWithTags) -> Unit
) : ListAdapter<PurchaseWithTags, PurchaseAdapter.VH>(DIFF) {

    class VH(val binding: ItemPurchaseBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemPurchaseBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val row = getItem(position)
        val p = row.purchase
        val ctx = holder.itemView.context
        holder.binding.tvItemName.text = if (!p.wasPlanned) {
            "${p.itemName} (${ctx.getString(R.string.badge_extra_item)})"
        } else {
            p.itemName
        }
        holder.binding.tvPrice.text = when {
            p.itemStatus == PurchaseItemStatus.UNAVAILABLE.name -> ctx.getString(R.string.item_status_unavailable)
            p.totalPriceRial <= 0L -> ctx.getString(R.string.price_unassigned)
            else -> MoneyFormatter.format(p.totalPriceRial, prefs.currencyDisplay)
        }
        val baseTags = ctx.getString(R.string.purchase_tags_format, row.majorName, row.subtagName)
        holder.binding.tvTags.text = if (p.tags.isNotBlank()) "$baseTags • ${p.tags}" else baseTags

        val qtyText = PersianText.toPersianDigits(p.quantity.toString().removeSuffix(".0"))
        val dateText = JalaliDate(p.jy, p.jm, p.jd).formatNumeric()
        holder.binding.tvQtyDate.text = "$qtyText ${p.unit} • $dateText"

        holder.itemView.setOnClickListener { onClick(row) }
        holder.itemView.setOnLongClickListener {
            onLongClick(row)
            true
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<PurchaseWithTags>() {
            override fun areItemsTheSame(a: PurchaseWithTags, b: PurchaseWithTags): Boolean =
                a.purchase.id == b.purchase.id

            override fun areContentsTheSame(a: PurchaseWithTags, b: PurchaseWithTags): Boolean =
                a == b
        }
    }
}

private data class TripRow(
    val trip: ShoppingTrip,
    val itemCount: Int,
    val boughtCount: Int,
    val unavailableCount: Int,
    val extraCount: Int,
    val totalRial: Long
)

private class TripAdapter(
    private val prefs: AppPrefs,
    private val onClick: (ShoppingTrip) -> Unit
) : ListAdapter<TripRow, TripAdapter.VH>(DIFF) {

    class VH(val binding: ItemPurchaseBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemPurchaseBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val row = getItem(position)
        val t = row.trip
        val ctx = holder.itemView.context
        val statusLabel = if (t.tripStatus == TripStatus.PLANNED.name) {
            ctx.getString(R.string.trip_status_planned)
        } else {
            ctx.getString(R.string.trip_status_completed)
        }
        val channelLabel = if (t.channel == PurchaseChannel.ONLINE.name) {
            ctx.getString(R.string.channel_online)
        } else {
            ctx.getString(R.string.channel_in_person)
        }
        holder.binding.tvItemName.text = "${t.title} ($statusLabel • $channelLabel)"
        holder.binding.tvPrice.text = if (row.totalRial > 0L) {
            MoneyFormatter.format(row.totalRial, prefs.currencyDisplay)
        } else {
            ctx.getString(R.string.price_unassigned)
        }
        val boughtStr = PersianText.toPersianDigits(row.boughtCount.toString())
        val totalStr = PersianText.toPersianDigits(row.itemCount.toString())
        val unavailStr = PersianText.toPersianDigits(row.unavailableCount.toString())
        val extraStr = PersianText.toPersianDigits(row.extraCount.toString())
        holder.binding.tvTags.text = ctx.getString(
            R.string.trip_summary_counts_fmt,
            boughtStr,
            totalStr,
            unavailStr,
            extraStr
        )

        val lt = Instant.ofEpochMilli(t.epochMillis).atZone(ZoneId.systemDefault()).toLocalTime()
        val timeStr = PersianText.toPersianDigits("%02d:%02d".format(lt.hour, lt.minute))
        val dateStr = JalaliDate(t.jy, t.jm, t.jd).formatNumeric()
        holder.binding.tvQtyDate.text = "$dateStr • $timeStr"

        holder.itemView.setOnClickListener { onClick(t) }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<TripRow>() {
            override fun areItemsTheSame(a: TripRow, b: TripRow): Boolean = a.trip.id == b.trip.id
            override fun areContentsTheSame(a: TripRow, b: TripRow): Boolean = a == b
        }
    }
}

private data class TaskLogRow(
    val reminderId: Long,
    val title: String,
    val repeatUnit: RepeatUnit,
    val postponedCount: Int,
    val skippedCount: Int,
    val topReason: String,
    val latestDate: JalaliDate,
    val logs: List<ReminderActionLog>
)

private class TaskLogSummaryAdapter(
    private val onClick: (TaskLogRow) -> Unit
) : ListAdapter<TaskLogRow, TaskLogSummaryAdapter.VH>(DIFF) {

    class VH(val binding: ItemPurchaseBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemPurchaseBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val row = getItem(position)
        val ctx = holder.itemView.context
        val repeatBadge = if (row.repeatUnit != RepeatUnit.NONE) {
            RecurrenceEngine.formatRepeatPersian(1, row.repeatUnit)
        } else {
            ctx.getString(R.string.repeat_one_time)
        }
        holder.binding.tvItemName.text = "${row.title} ($repeatBadge)"
        val total = row.postponedCount + row.skippedCount
        holder.binding.tvPrice.text = ctx.getString(
            R.string.task_log_total_fmt,
            PersianText.toPersianDigits(total.toString())
        )
        holder.binding.tvTags.text = ctx.getString(
            R.string.task_log_counts_fmt,
            PersianText.toPersianDigits(row.postponedCount.toString()),
            PersianText.toPersianDigits(row.skippedCount.toString()),
            row.topReason
        )
        holder.binding.tvQtyDate.text = row.latestDate.formatNumeric()
        holder.itemView.setOnClickListener { onClick(row) }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<TaskLogRow>() {
            override fun areItemsTheSame(a: TaskLogRow, b: TaskLogRow): Boolean =
                a.reminderId == b.reminderId && a.title == b.title

            override fun areContentsTheSame(a: TaskLogRow, b: TaskLogRow): Boolean = a == b
        }
    }
}

private data class CounterLogRow(
    val counterId: Long,
    val title: String,
    val isActive: Boolean,
    val currentDays: Int,
    val resetCount: Int,
    val bestDays: Int,
    val startDate: JalaliDate,
    val logs: List<DayCounterLog>
)

private class CounterLogSummaryAdapter(
    private val onClick: (CounterLogRow) -> Unit
) : ListAdapter<CounterLogRow, CounterLogSummaryAdapter.VH>(DIFF) {

    class VH(val binding: ItemPurchaseBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemPurchaseBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val row = getItem(position)
        val ctx = holder.itemView.context
        holder.binding.tvItemName.text = if (row.isActive) {
            row.title
        } else {
            "${row.title} (${ctx.getString(R.string.day_counter_stopped_badge)})"
        }
        holder.binding.tvPrice.text = DayCounterFormatter.formatElapsedPersian(row.currentDays)
        holder.binding.tvTags.text = ctx.getString(
            R.string.counter_log_row_fmt,
            PersianText.toPersianDigits(row.resetCount.toString()),
            DayCounterFormatter.formatDurationPersian(row.bestDays)
        )
        holder.binding.tvQtyDate.text = ctx.getString(
            R.string.day_counter_start_date_fmt,
            row.startDate.formatNumeric()
        )
        holder.itemView.setOnClickListener { onClick(row) }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<CounterLogRow>() {
            override fun areItemsTheSame(a: CounterLogRow, b: CounterLogRow): Boolean =
                a.counterId == b.counterId

            override fun areContentsTheSame(a: CounterLogRow, b: CounterLogRow): Boolean = a == b
        }
    }
}