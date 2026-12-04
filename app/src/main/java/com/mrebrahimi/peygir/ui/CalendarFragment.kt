package com.mrebrahimi.peygir.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.core.AppPrefs
import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.core.JalaliHolidays
import com.mrebrahimi.peygir.core.MoneyFormatter
import com.mrebrahimi.peygir.core.PersianText
import com.mrebrahimi.peygir.data.DayLog
import com.mrebrahimi.peygir.data.Purchase
import com.mrebrahimi.peygir.data.Reminder
import com.mrebrahimi.peygir.data.ReminderStatus
import com.mrebrahimi.peygir.data.ReminderType
import com.mrebrahimi.peygir.databinding.FragmentCalendarBinding
import com.mrebrahimi.peygir.databinding.ItemCalendarDayBinding
import com.mrebrahimi.peygir.reminder.RecurrenceEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

class CalendarFragment : Fragment() {

    private var _binding: FragmentCalendarBinding? = null
    private val binding get() = _binding!!

    private val today = JalaliDate.today()
    private var currentYear = today.year
    private var currentMonth = today.month
    private var selectedDate = today

    private var monthPurchases: List<Purchase> = emptyList()
    private var allReminders: List<Reminder> = emptyList()
    private var monthDayLogs: List<DayLog> = emptyList()
    private var monthObserveJob: Job? = null

    private lateinit var dayAdapter: CalendarDayAdapter

    fun getSelectedJalaliDate(): JalaliDate = selectedDate

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCalendarBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        dayAdapter = CalendarDayAdapter { day ->
            selectedDate = JalaliDate(currentYear, currentMonth, day)
            renderGrid()
            renderSelectedDay()
        }
        binding.rvCalendarGrid.layoutManager = GridLayoutManager(requireContext(), 7)
        binding.rvCalendarGrid.adapter = dayAdapter

        binding.btnPrevMonth.setOnClickListener { shiftMonth(-1) }
        binding.btnNextMonth.setOnClickListener { shiftMonth(1) }
        binding.btnToday.setOnClickListener {
            currentYear = today.year
            currentMonth = today.month
            selectedDate = today
            subscribeMonth()
        }

        subscribeMonth()
    }

    private fun shiftMonth(delta: Int) {
        val total = (currentYear * 12 + (currentMonth - 1)) + delta
        currentYear = total / 12
        currentMonth = (total % 12) + 1
        val maxDay = JalaliDate.monthLength(currentYear, currentMonth)
        selectedDate = JalaliDate(currentYear, currentMonth, selectedDate.day.coerceAtMost(maxDay))
        subscribeMonth()
    }

    private fun subscribeMonth() {
        binding.tvMonthTitle.text = PersianText.toPersianDigits(
            "${JalaliDate.monthName(currentMonth)} $currentYear"
        )
        val db = (requireContext().applicationContext as PeygirApp).database
        monthObserveJob?.cancel()
        monthObserveJob = viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(
                    db.purchaseDao().observeByJalaliMonth(currentYear, currentMonth),
                    db.reminderDao().observeAll(),
                    db.dayLogDao().observeByJalaliMonth(currentYear, currentMonth)
                ) { purchases, reminders, logs ->
                    Triple(purchases, reminders, logs)
                }.collect { (purchases, reminders, logs) ->
                    monthPurchases = purchases
                    allReminders = reminders
                    monthDayLogs = logs
                    renderGrid()
                    renderSelectedDay()
                }
            }
        }
    }

    private fun renderGrid() {
        val firstOfMonth = JalaliDate(currentYear, currentMonth, 1).toLocalDate()
        val leadingEmpty = when (firstOfMonth.dayOfWeek) {
            DayOfWeek.SATURDAY -> 0
            DayOfWeek.SUNDAY -> 1
            DayOfWeek.MONDAY -> 2
            DayOfWeek.TUESDAY -> 3
            DayOfWeek.WEDNESDAY -> 4
            DayOfWeek.THURSDAY -> 5
            DayOfWeek.FRIDAY -> 6
        }

        val daysInMonth = JalaliDate.monthLength(currentYear, currentMonth)
        val zone = ZoneId.systemDefault()
        val fromInstant = Instant.ofEpochMilli(JalaliDate(currentYear, currentMonth, 1).toEpochMillis(0, zone))
        val toInstant = Instant.ofEpochMilli(
            JalaliDate(currentYear, currentMonth, daysInMonth).toEpochMillis(23 * 60 + 59, zone)
        )

        val shoppingDays = HashSet<Int>()
        val eventDays = HashSet<Int>()
        for (r in allReminders) {
            if (r.status == ReminderStatus.DISMISSED) continue
            val occs = RecurrenceEngine.occurrencesBetween(r, fromInstant, toInstant, zone)
            for (occ in occs) {
                val jd = JalaliDate.fromEpochMillis(occ.toEpochMilli(), zone).day
                if (r.type == ReminderType.SHOPPING) shoppingDays.add(jd) else eventDays.add(jd)
            }
        }

        val purchaseDays = monthPurchases.map { it.jd }.toSet()
        val logDays = monthDayLogs.map { it.jd }.toSet()
        val holidayDays = JalaliHolidays.forMonth(currentMonth).map { it.day }.toMutableSet()
        holidayDays.addAll(loadAssetHolidayDays(currentYear, currentMonth))

        val cells = ArrayList<CalendarCell>(leadingEmpty + daysInMonth)
        repeat(leadingEmpty) { cells.add(CalendarCell(day = null)) }
        for (d in 1..daysInMonth) {
            cells.add(
                CalendarCell(
                    day = d,
                    isToday = (currentYear == today.year && currentMonth == today.month && d == today.day),
                    isSelected = (currentYear == selectedDate.year && currentMonth == selectedDate.month && d == selectedDate.day),
                    hasPurchase = purchaseDays.contains(d),
                    hasShopping = shoppingDays.contains(d),
                    hasEvent = eventDays.contains(d) || holidayDays.contains(d) || logDays.contains(d)
                )
            )
        }
        dayAdapter.submitList(cells)
    }

    private fun renderSelectedDay() {
        binding.tvSelectedDay.text = selectedDate.formatLong()
        val zone = ZoneId.systemDefault()
        val dayStart = Instant.ofEpochMilli(selectedDate.toEpochMillis(0, zone))
        val dayEnd = Instant.ofEpochMilli(selectedDate.toEpochMillis(23 * 60 + 59, zone))
        val prefs = AppPrefs(requireContext())

        val lines = mutableListOf<String>()

        val holidays = JalaliHolidays.forDate(selectedDate.month, selectedDate.day)
        holidays.forEach { lines.add("🟠 ${it.title}") }

        val dayReminders = allReminders.filter { r ->
            r.status != ReminderStatus.DISMISSED &&
                RecurrenceEngine.occurrencesBetween(r, dayStart, dayEnd, zone).isNotEmpty()
        }
        for (r in dayReminders) {
            val icon = if (r.type == ReminderType.SHOPPING) "🔵" else "🟠"
            val timeRaw = "%02d:%02d".format(r.timeOfDayMinutes / 60, r.timeOfDayMinutes % 60)
            lines.add("$icon ${r.title} (${PersianText.toPersianDigits(timeRaw)})")
        }

        val dayLogs = monthDayLogs.filter { it.jd == selectedDate.day }
        for (log in dayLogs) {
            val lt = Instant.ofEpochMilli(log.epochMillis).atZone(zone).toLocalTime()
            val timeStr = PersianText.toPersianDigits("%02d:%02d".format(lt.hour, lt.minute))
            val notePart = if (log.note.isNotBlank()) " — ${log.note}" else ""
            lines.add("📝 ${log.title} ($timeStr)$notePart")
        }

        val dayPurchases = monthPurchases.filter { it.jd == selectedDate.day }
        for (p in dayPurchases) {
            val price = MoneyFormatter.format(p.totalPriceRial, prefs.currencyDisplay)
            lines.add("🟢 ${p.itemName} — $price")
        }

        binding.tvDayDetails.text = if (lines.isEmpty()) {
            getString(R.string.calendar_day_empty)
        } else {
            lines.joinToString("\n")
        }
    }

    private fun loadAssetHolidayDays(jy: Int, jm: Int): Set<Int> {
        return runCatching {
            val raw = requireContext().assets.open("holidays_$jy.json").bufferedReader().use { it.readText() }
            val arr = JSONArray(raw)
            val set = HashSet<Int>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optInt("month") == jm) {
                    val d = obj.optInt("day")
                    if (d in 1..31) set.add(d)
                }
            }
            set
        }.getOrDefault(emptySet())
    }

    override fun onDestroyView() {
        super.onDestroyView()
        monthObserveJob?.cancel()
        _binding = null
    }
}

private data class CalendarCell(
    val day: Int?,
    val isToday: Boolean = false,
    val isSelected: Boolean = false,
    val hasPurchase: Boolean = false,
    val hasShopping: Boolean = false,
    val hasEvent: Boolean = false
)

private class CalendarDayAdapter(
    private val onDayClick: (Int) -> Unit
) : RecyclerView.Adapter<CalendarDayAdapter.VH>() {

    private var items: List<CalendarCell> = emptyList()

    fun submitList(newItems: List<CalendarCell>) {
        items = newItems
        notifyDataSetChanged()
    }

    class VH(val binding: ItemCalendarDayBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemCalendarDayBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val cell = items[position]
        if (cell.day == null) {
            holder.binding.tvDayNum.text = ""
            holder.binding.dayRoot.background = null
            holder.binding.dotPurchase.visibility = View.GONE
            holder.binding.dotShopping.visibility = View.GONE
            holder.binding.dotEvent.visibility = View.GONE
            holder.itemView.setOnClickListener(null)
            return
        }

        holder.binding.tvDayNum.text = PersianText.toPersianDigits(cell.day.toString())
        holder.binding.dayRoot.setBackgroundResource(
            when {
                cell.isSelected -> R.drawable.bg_day_selected
                cell.isToday -> R.drawable.bg_day_today
                else -> 0
            }
        )
        holder.binding.dotPurchase.visibility = if (cell.hasPurchase) View.VISIBLE else View.GONE
        holder.binding.dotShopping.visibility = if (cell.hasShopping) View.VISIBLE else View.GONE
        holder.binding.dotEvent.visibility = if (cell.hasEvent) View.VISIBLE else View.GONE
        holder.itemView.setOnClickListener { onDayClick(cell.day) }
    }
}