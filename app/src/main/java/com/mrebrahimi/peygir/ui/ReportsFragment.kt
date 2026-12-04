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
import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.core.MoneyFormatter
import com.mrebrahimi.peygir.core.PersianText
import com.mrebrahimi.peygir.data.MajorTag
import com.mrebrahimi.peygir.data.PurchaseWithTags
import com.mrebrahimi.peygir.data.ShoppingTrip
import com.mrebrahimi.peygir.data.Subtag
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

    private var allItems: List<PurchaseWithTags> = emptyList()
    private var allTrips: List<ShoppingTrip> = emptyList()
    private var showTripsMode: Boolean = false
    private var majorTags: List<MajorTag> = emptyList()
    private var subtags: List<Subtag> = emptyList()
    private var currentQuery: String = ""

    private lateinit var adapter: PurchaseAdapter
    private lateinit var tripAdapter: TripAdapter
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
                PurchaseSheetDialogFragment.newInstance(item.purchase.id)
                    .show(parentFragmentManager, "edit_purchase")
            },
            onLongClick = { item ->
                confirmDelete(item)
            }
        )

        tripAdapter = TripAdapter(prefs = prefs) { trip ->
            ShoppingTripSheetDialogFragment.newInstance(tripId = trip.id)
                .show(parentFragmentManager, "edit_trip")
        }

        binding.chipGroupListMode.setOnCheckedStateChangeListener { _, checkedIds ->
            showTripsMode = checkedIds.firstOrNull() == R.id.chip_mode_trips
            binding.rvPurchases.adapter = if (showTripsMode) tripAdapter else adapter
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
                    db.shoppingTripDao().observeAll()
                ) { items, majors, subs, trips ->
                    listOf(items, majors, subs, trips)
                }.collect { tuple ->
                    @Suppress("UNCHECKED_CAST")
                    allItems = tuple[0] as List<PurchaseWithTags>
                    @Suppress("UNCHECKED_CAST")
                    majorTags = tuple[1] as List<MajorTag>
                    @Suppress("UNCHECKED_CAST")
                    subtags = tuple[2] as List<Subtag>
                    @Suppress("UNCHECKED_CAST")
                    allTrips = tuple[3] as List<ShoppingTrip>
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

        val rawPurchases = allItems.map { it.purchase }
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

        val countStr = PersianText.toPersianDigits(inRange.size.toString())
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
        if (showTripsMode) {
            val tripRows = allTrips.mapNotNull { trip ->
                val d = JalaliDate(trip.jy, trip.jm, trip.jd)
                if (d < fromDate || d > toDate) return@mapNotNull null
                val matchesQuery = currentQuery.isEmpty() ||
                    PersianText.normalizeItemKey(trip.title).contains(currentQuery)
                if (!matchesQuery) return@mapNotNull null
                val itemsInTrip = allItems.filter { it.purchase.tripId == trip.id }
                val totalRial = itemsInTrip.sumOf { it.purchase.totalPriceRial }
                TripRow(trip, itemsInTrip.size, totalRial)
            }
            tripAdapter.submitList(tripRows)
            binding.tvEmpty.visibility = if (tripRows.isEmpty()) View.VISIBLE else View.GONE
            return
        }

        val filtered = allItems.filter { row ->
            val p = row.purchase
            val d = JalaliDate(p.jy, p.jm, p.jd)
            val inDate = d >= fromDate && d <= toDate
            val matchesMajor = selectedMajorId == null || p.majorTagId == selectedMajorId
            val matchesSub = selectedSubtagId == null || p.subtagId == selectedSubtagId
            val matchesQuery = currentQuery.isEmpty() ||
                p.itemKey.contains(currentQuery) ||
                PersianText.normalizeItemKey(row.majorName).contains(currentQuery) ||
                PersianText.normalizeItemKey(row.subtagName).contains(currentQuery)
            inDate && matchesMajor && matchesSub && matchesQuery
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
        holder.binding.tvItemName.text = p.itemName
        holder.binding.tvPrice.text = MoneyFormatter.format(p.totalPriceRial, prefs.currencyDisplay)
        holder.binding.tvTags.text = ctx.getString(R.string.purchase_tags_format, row.majorName, row.subtagName)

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
        holder.binding.tvItemName.text = t.title
        holder.binding.tvPrice.text = MoneyFormatter.format(row.totalRial, prefs.currencyDisplay)
        val countStr = PersianText.toPersianDigits(row.itemCount.toString())
        holder.binding.tvTags.text = ctx.getString(R.string.trip_item_count_fmt, countStr)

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