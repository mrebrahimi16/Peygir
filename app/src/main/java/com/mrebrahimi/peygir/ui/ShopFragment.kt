package com.mrebrahimi.peygir.ui

import android.graphics.Paint
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.adviser.AdviserStateStore
import com.mrebrahimi.peygir.adviser.AdviserSuggestion
import com.mrebrahimi.peygir.adviser.SmartAdviserEngine
import com.mrebrahimi.peygir.core.AppPrefs
import com.mrebrahimi.peygir.core.CurrencyDisplay
import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.core.MoneyFormatter
import com.mrebrahimi.peygir.core.PersianText
import com.mrebrahimi.peygir.data.MajorTag
import com.mrebrahimi.peygir.data.Purchase
import com.mrebrahimi.peygir.data.PurchaseChannel
import com.mrebrahimi.peygir.data.PurchaseItemStatus
import com.mrebrahimi.peygir.data.PurchaseWithTags
import com.mrebrahimi.peygir.data.Reminder
import com.mrebrahimi.peygir.data.ShoppingTrip
import com.mrebrahimi.peygir.data.TripStatus
import com.mrebrahimi.peygir.databinding.FragmentShopBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ShopFragment : Fragment() {

    private var _binding: FragmentShopBinding? = null
    private val binding get() = _binding!!

    private var allItems: List<PurchaseWithTags> = emptyList()
    private var allTrips: List<ShoppingTrip> = emptyList()
    private var majorTags: List<MajorTag> = emptyList()
    private var allReminders: List<Reminder> = emptyList()
    private var selectedMajorId: Long? = null

    private lateinit var adviserStore: AdviserStateStore
    private lateinit var prefs: AppPrefs

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentShopBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        adviserStore = AdviserStateStore(requireContext())
        prefs = AppPrefs(requireContext())

        binding.btnMerge.setOnClickListener { handleMergeClick() }

        val db = (requireContext().applicationContext as PeygirApp).database
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(
                    db.purchaseDao().observeAllWithTags(),
                    db.shoppingTripDao().observeAll(),
                    db.tagDao().observeMajorTags(),
                    db.reminderDao().observeAll()
                ) { items, trips, majors, reminders ->
                    listOf(items, trips, majors, reminders)
                }.collect { tuple ->
                    @Suppress("UNCHECKED_CAST")
                    allItems = tuple[0] as List<PurchaseWithTags>
                    @Suppress("UNCHECKED_CAST")
                    allTrips = tuple[1] as List<ShoppingTrip>
                    @Suppress("UNCHECKED_CAST")
                    majorTags = tuple[2] as List<MajorTag>
                    @Suppress("UNCHECKED_CAST")
                    allReminders = tuple[3] as List<Reminder>
                    renderChips()
                    renderAdvisor()
                    renderList()
                }
            }
        }
    }

    private fun renderChips() {
        val group = binding.chipGroupShopTags
        group.setOnCheckedStateChangeListener(null)
        group.removeAllViews()

        val allChip = Chip(requireContext()).apply {
            id = View.generateViewId()
            text = getString(R.string.channel_all)
            isCheckable = true
            isChecked = (selectedMajorId == null)
        }
        group.addView(allChip)

        val chipToMajor = HashMap<Int, Long>()
        for (major in majorTags) {
            val chip = Chip(requireContext()).apply {
                id = View.generateViewId()
                text = major.name
                isCheckable = true
                isChecked = (selectedMajorId == major.id)
            }
            chipToMajor[chip.id] = major.id
            group.addView(chip)
        }

        group.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull()
            selectedMajorId = if (checkedId == null) null else chipToMajor[checkedId]
            renderList()
        }
    }

    private fun renderAdvisor() {
        val plannedKeys = plannedItems().map { it.purchase.itemKey }.toSet()
        val suggestions = SmartAdviserEngine.generateSuggestions(
            purchases = allItems.map { it.purchase },
            reminders = allReminders,
            today = JalaliDate.today(),
            dismissedKeys = adviserStore.getDismissedKeys() + plannedKeys,
            snoozedUntilMap = adviserStore.getSnoozedUntilMap(),
            nowMillis = System.currentTimeMillis(),
            maxCount = 1
        )
        val first = suggestions.firstOrNull()
        if (first == null) {
            binding.cardShopAdvisor.visibility = View.GONE
            return
        }
        binding.cardShopAdvisor.visibility = View.VISIBLE
        binding.tvShopAdvisorReason.text = first.reasonText
        binding.btnAdvisorAdd.setOnClickListener { addSuggestionToList(first) }
        binding.btnAdvisorNotNow.setOnClickListener {
            adviserStore.snoozeKey(first.itemKey, System.currentTimeMillis() + 24L * 60L * 60L * 1000L)
            renderAdvisor()
        }
    }

    private fun addSuggestionToList(suggestion: AdviserSuggestion) {
        val db = (requireContext().applicationContext as PeygirApp).database
        val today = JalaliDate.today()
        val now = System.currentTimeMillis()
        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                val plannedTrip = allTrips.firstOrNull { it.tripStatus == TripStatus.PLANNED.name }
                val tripId = plannedTrip?.id ?: db.shoppingTripDao().insert(
                    ShoppingTrip(
                        title = getString(R.string.trip_default_title_fmt, today.formatNumeric()),
                        epochMillis = now,
                        jy = today.year,
                        jm = today.month,
                        jd = today.day,
                        channel = PurchaseChannel.IN_PERSON.name,
                        tripStatus = TripStatus.PLANNED.name
                    )
                )
                db.purchaseDao().insert(
                    Purchase(
                        itemName = suggestion.itemName,
                        itemKey = suggestion.itemKey,
                        majorTagId = suggestion.majorTagId,
                        subtagId = suggestion.subtagId,
                        quantity = 1.0,
                        unit = "عدد",
                        totalPriceRial = 0L,
                        epochMillis = now,
                        jy = today.year,
                        jm = today.month,
                        jd = today.day,
                        tripId = tripId,
                        itemStatus = PurchaseItemStatus.PLANNED.name,
                        wasPlanned = true
                    )
                )
            }
            if (_binding != null) {
                Snackbar.make(binding.root, R.string.shop_added_from_advisor, Snackbar.LENGTH_SHORT).show()
            }
        }
    }

    private fun plannedItems(): List<PurchaseWithTags> {
        val plannedTripIds = allTrips
            .filter { it.tripStatus == TripStatus.PLANNED.name }
            .map { it.id }
            .toSet()
        return allItems.filter { row ->
            row.purchase.tripId != null &&
                plannedTripIds.contains(row.purchase.tripId) &&
                row.purchase.itemStatus != PurchaseItemStatus.UNAVAILABLE.name
        }
    }

    private fun renderList() {
        val items = plannedItems().filter { row ->
            selectedMajorId == null || row.purchase.majorTagId == selectedMajorId
        }
        val container = binding.shopListContainer
        container.removeAllViews()
        binding.tvShopEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        if (items.isEmpty()) return

        val ctx = requireContext()
        val grouped = items.groupBy { it.majorName }
        for ((majorName, groupItems) in grouped) {
            val headerTv = TextView(ctx).apply {
                text = majorName
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelLarge)
                alpha = 0.7f
                setPadding(4, 18, 4, 8)
            }
            container.addView(headerTv)

            groupItems.forEachIndexed { idx, row ->
                val p = row.purchase
                val isChecked = p.itemStatus == PurchaseItemStatus.BOUGHT.name

                val rowLayout = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, 10, 0, 10)
                    val outValue = TypedValue()
                    ctx.theme.resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)
                    setBackgroundResource(outValue.resourceId)
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        p.tripId?.let { tid ->
                            ShoppingTripSheetDialogFragment.newInstance(tripId = tid)
                                .show(parentFragmentManager, "edit_trip")
                        }
                    }
                }

                val cb = CheckBox(ctx).apply {
                    this.isChecked = isChecked
                    setOnClickListener {
                        val nowChecked = this.isChecked
                        onItemCheckedChanged(p, nowChecked)
                    }
                }

                val nameTv = TextView(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    text = p.itemName
                    setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge)
                    if (isChecked) {
                        paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                        alpha = 0.55f
                    }
                }

                val subTv = TextView(ctx).apply {
                    text = if (p.totalPriceRial > 0L) {
                        "${row.subtagName} • ${MoneyFormatter.format(p.totalPriceRial, prefs.currencyDisplay)}"
                    } else {
                        row.subtagName
                    }
                    setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
                    alpha = 0.7f
                }

                rowLayout.addView(cb)
                rowLayout.addView(nameTv)
                rowLayout.addView(subTv)
                container.addView(rowLayout)

                if (idx < groupItems.lastIndex) {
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
    }

    private fun onItemCheckedChanged(purchase: Purchase, checked: Boolean) {
        if (!checked) {
            updatePurchaseStatus(purchase.copy(itemStatus = PurchaseItemStatus.PLANNED.name))
            return
        }
        if (purchase.totalPriceRial > 0L) {
            updatePurchaseStatus(purchase.copy(itemStatus = PurchaseItemStatus.BOUGHT.name))
            return
        }
        val unitLabel = if (prefs.currencyDisplay == CurrencyDisplay.TOMAN) {
            getString(R.string.currency_toman)
        } else {
            getString(R.string.currency_rial)
        }
        val input = EditText(requireContext()).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = getString(R.string.hint_price_optional_fmt, unitLabel)
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(purchase.itemName)
            .setView(input)
            .setPositiveButton(R.string.save) { _, _ ->
                val rawVal = PersianText.normalizeDigits(input.text?.toString().orEmpty())
                    .filter { it.isDigit() }
                    .toLongOrNull() ?: 0L
                val rial = if (prefs.currencyDisplay == CurrencyDisplay.TOMAN) rawVal * 10L else rawVal
                updatePurchaseStatus(
                    purchase.copy(
                        itemStatus = PurchaseItemStatus.BOUGHT.name,
                        totalPriceRial = rial
                    )
                )
            }
            .setNeutralButton(R.string.price_unassigned) { _, _ ->
                updatePurchaseStatus(purchase.copy(itemStatus = PurchaseItemStatus.BOUGHT.name))
            }
            .setNegativeButton(R.string.cancel) { _, _ ->
                renderList()
            }
            .show()
    }

    private fun updatePurchaseStatus(updated: Purchase) {
        val db = (requireContext().applicationContext as PeygirApp).database
        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                db.purchaseDao().update(updated)
            }
        }
    }

    private fun handleMergeClick() {
        val items = plannedItems()
        val boughtItems = items.filter { it.purchase.itemStatus == PurchaseItemStatus.BOUGHT.name }
        if (boughtItems.isEmpty()) {
            Snackbar.make(binding.root, R.string.merge_nothing_checked, Snackbar.LENGTH_SHORT).show()
            return
        }
        val channels = arrayOf(getString(R.string.channel_in_person), getString(R.string.channel_online))
        var chosenChannel = PurchaseChannel.IN_PERSON.name
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.merge_confirm_title)
            .setSingleChoiceItems(channels, 0) { _, which ->
                chosenChannel = if (which == 1) PurchaseChannel.ONLINE.name else PurchaseChannel.IN_PERSON.name
            }
            .setPositiveButton(R.string.btn_merge_shop) { _, _ ->
                finalizeBoughtIntoTrip(boughtItems.map { it.purchase }, chosenChannel)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun finalizeBoughtIntoTrip(bought: List<Purchase>, channel: String) {
        val db = (requireContext().applicationContext as PeygirApp).database
        val today = JalaliDate.today()
        val now = System.currentTimeMillis()
        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                val newTripId = db.shoppingTripDao().insert(
                    ShoppingTrip(
                        title = getString(R.string.trip_default_title_fmt, today.formatNumeric()),
                        epochMillis = now,
                        jy = today.year,
                        jm = today.month,
                        jd = today.day,
                        channel = channel,
                        tripStatus = TripStatus.COMPLETED.name
                    )
                )
                for (p in bought) {
                    db.purchaseDao().update(
                        p.copy(
                            tripId = newTripId,
                            epochMillis = now,
                            jy = today.year,
                            jm = today.month,
                            jd = today.day,
                            itemStatus = PurchaseItemStatus.BOUGHT.name
                        )
                    )
                }
                val plannedTrips = allTrips.filter { it.tripStatus == TripStatus.PLANNED.name }
                for (trip in plannedTrips) {
                    if (db.purchaseDao().getByTripId(trip.id).isEmpty()) {
                        db.shoppingTripDao().delete(trip)
                    }
                }
            }
            if (_binding != null) {
                Snackbar.make(binding.root, R.string.merge_success, Snackbar.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
