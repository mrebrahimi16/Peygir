package com.mrebrahimi.peygir.ui

import android.app.TimePickerDialog
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import androidx.room.withTransaction
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.core.AppPrefs
import com.mrebrahimi.peygir.core.CurrencyDisplay
import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.core.MoneyFormatter
import com.mrebrahimi.peygir.core.PersianText
import com.mrebrahimi.peygir.data.DefaultTagSeeder
import com.mrebrahimi.peygir.data.ItemSuggestion
import com.mrebrahimi.peygir.data.MajorTag
import com.mrebrahimi.peygir.data.Purchase
import com.mrebrahimi.peygir.data.PurchaseChannel
import com.mrebrahimi.peygir.data.PurchaseItemStatus
import com.mrebrahimi.peygir.data.ShoppingTrip
import com.mrebrahimi.peygir.data.Subtag
import com.mrebrahimi.peygir.data.TripStatus
import com.mrebrahimi.peygir.databinding.SheetShoppingTripBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

class ShoppingTripSheetDialogFragment : BottomSheetDialogFragment() {

    private var _binding: SheetShoppingTripBinding? = null
    private val binding get() = _binding!!

    private var editingTrip: ShoppingTrip? = null
    private var selectedDate: JalaliDate = JalaliDate.today()
    private var selectedTimeMinutes: Int = LocalTime.now().let { it.hour * 60 + it.minute }

    private var majorTags: List<MajorTag> = emptyList()
    private var subtags: List<Subtag> = emptyList()
    private var allSubtags: List<Subtag> = emptyList()
    private var pendingSubtagId: Long? = null

    private var suggestions: List<ItemSuggestion> = emptyList()
    private var suggestJob: Job? = null

    private val draftItems = mutableListOf<DraftBasketItem>()
    private var editingItemIdx: Int? = null
    private var isFastMode: Boolean = true
    private lateinit var prefs: AppPrefs

    private data class DraftBasketItem(
        val itemName: String,
        val majorTagId: Long,
        val majorName: String,
        val subtagId: Long,
        val subtagName: String,
        val quantity: Double,
        val unit: String,
        val totalPriceRial: Long,
        val isBought: Boolean,
        val wasPlanned: Boolean,
        val tags: String = ""
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = SheetShoppingTripBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        prefs = AppPrefs(requireContext())
        val currencyLabel = if (prefs.currencyDisplay == CurrencyDisplay.TOMAN) {
            getString(R.string.currency_toman)
        } else {
            getString(R.string.currency_rial)
        }
        binding.tilPrice.hint = getString(R.string.hint_price_optional_fmt, currencyLabel)
        binding.etUnit.setText(prefs.defaultUnit, false)

        val unitPresets = arrayOf("عدد", "کیلوگرم", "گرم", "لیتر", "بسته", "شیشه", "بطری")
        binding.etUnit.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, unitPresets)
        )

        val tripId = arguments?.getLong(ARG_TRIP_ID, -1L) ?: -1L
        val prefillJy = arguments?.getInt(ARG_JY, -1) ?: -1
        val prefillJm = arguments?.getInt(ARG_JM, -1) ?: -1
        val prefillJd = arguments?.getInt(ARG_JD, -1) ?: -1
        if (tripId <= 0L && prefillJy > 0 && prefillJm in 1..12 && prefillJd in 1..31) {
            selectedDate = JalaliDate(prefillJy, prefillJm, prefillJd)
        }

        val db = (requireContext().applicationContext as PeygirApp).database
        viewLifecycleOwner.lifecycleScope.launch {
            val loadedPurchases = withContext(Dispatchers.IO) {
                DefaultTagSeeder.seedIfEmpty(db.tagDao())
                majorTags = db.tagDao().getAllMajorTags()
                allSubtags = db.tagDao().getAllSubtags()
                if (tripId > 0L) {
                    editingTrip = db.shoppingTripDao().getById(tripId)
                    db.purchaseDao().getByTripId(tripId)
                } else {
                    emptyList()
                }
            }
            if (_binding == null) return@launch

            val existing = editingTrip
            if (existing != null) {
                binding.sheetTitle.setText(R.string.edit_trip_title)
                if (existing.channel == PurchaseChannel.ONLINE.name) {
                    binding.rbOnline.isChecked = true
                } else {
                    binding.rbInPerson.isChecked = true
                }
                binding.etTripTitle.setText(existing.title)
                binding.etTripNote.setText(existing.note)
                selectedDate = JalaliDate(existing.jy, existing.jm, existing.jd)
                val lt = Instant.ofEpochMilli(existing.epochMillis).atZone(ZoneId.systemDefault()).toLocalTime()
                selectedTimeMinutes = lt.hour * 60 + lt.minute
                binding.btnDeleteTrip.visibility = View.VISIBLE

                val majorMap = majorTags.associateBy { it.id }
                val subMap = allSubtags.associateBy { it.id }
                for (p in loadedPurchases) {
                    draftItems.add(
                        DraftBasketItem(
                            itemName = p.itemName,
                            majorTagId = p.majorTagId,
                            majorName = majorMap[p.majorTagId]?.name ?: "—",
                            subtagId = p.subtagId,
                            subtagName = subMap[p.subtagId]?.name ?: "—",
                            quantity = p.quantity,
                            unit = p.unit,
                            totalPriceRial = p.totalPriceRial,
                            isBought = p.itemStatus == PurchaseItemStatus.BOUGHT.name,
                            wasPlanned = p.wasPlanned,
                            tags = p.tags
                        )
                    )
                }
            }

            updateDateAndTimeButtons()
            setupMajorSpinner()
            if (existing != null) {
                val useCart = existing.tripStatus == TripStatus.PLANNED.name || draftItems.size > 1
                isFastMode = !useCart
                if (useCart) {
                    binding.chipModeCart.isChecked = true
                } else {
                    binding.chipModeFast.isChecked = true
                    if (draftItems.size == 1) {
                        loadItemForEdit(0)
                    }
                }
            } else {
                isFastMode = true
                binding.chipModeFast.isChecked = true
            }
            applyExpenseModeUi(isFastMode)
            renderBasket()
        }

        binding.chipGroupExpenseMode.setOnCheckedStateChangeListener { _, checkedIds ->
            isFastMode = checkedIds.firstOrNull() != R.id.chip_mode_cart
            applyExpenseModeUi(isFastMode)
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

        setupAutocomplete()

        binding.btnAddToBasket.setOnClickListener {
            val item = readCurrentItem(showErrors = true) ?: return@setOnClickListener
            val editIdx = editingItemIdx
            if (editIdx != null && editIdx in draftItems.indices) {
                draftItems[editIdx] = item
                editingItemIdx = null
            } else {
                draftItems.add(item)
            }
            clearCurrentItemFields()
            renderBasket()
        }

        binding.btnSavePlanned.setOnClickListener { saveTrip(TripStatus.PLANNED) }
        binding.btnSaveTrip.setOnClickListener { saveTrip(TripStatus.COMPLETED) }
        binding.btnDeleteTrip.setOnClickListener { confirmDeleteTrip() }
    }

    private fun applyExpenseModeUi(fast: Boolean) {
        val cartVis = if (fast) View.GONE else View.VISIBLE
        binding.tilTripTitle.visibility = cartVis
        binding.dividerTripItems.visibility = cartVis
        binding.tvAddItemSection.visibility = cartVis
        binding.tilQuantity.visibility = cartVis
        binding.tilUnit.visibility = cartVis
        binding.btnAddToBasket.visibility = cartVis
        binding.basketItemsContainer.visibility = cartVis
        binding.tvBasketTotal.visibility = cartVis
        binding.btnSavePlanned.visibility = cartVis

        binding.tilItemName.hint = getString(
            if (fast) R.string.hint_direct_expense_title else R.string.hint_item_name
        )
        binding.btnSaveTrip.setText(if (fast) R.string.save else R.string.btn_save_trip)
    }

    private fun updateDateAndTimeButtons() {
        binding.btnPickDate.text = getString(R.string.date_label_format, selectedDate.formatNumeric())
        val rawTime = "%02d:%02d".format(selectedTimeMinutes / 60, selectedTimeMinutes % 60)
        binding.btnPickTime.text = getString(R.string.time_label_format, PersianText.toPersianDigits(rawTime))
    }

    private fun setupMajorSpinner() {
        val adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_item,
            majorTags.map { it.name }
        ).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        binding.spinnerMajorTag.adapter = adapter
        binding.spinnerMajorTag.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                val major = majorTags.getOrNull(pos) ?: return
                loadSubtags(major.id)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    private fun loadSubtags(majorId: Long) {
        subtags = allSubtags.filter { it.majorId == majorId }
        val adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_item,
            subtags.map { it.name }
        ).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        binding.spinnerSubtag.adapter = adapter
        val idx = pendingSubtagId?.let { id -> subtags.indexOfFirst { it.id == id } } ?: 0
        if (idx >= 0 && subtags.isNotEmpty()) {
            binding.spinnerSubtag.setSelection(idx)
        }
        pendingSubtagId = null
    }

    private fun setupAutocomplete() {
        val db = (requireContext().applicationContext as PeygirApp).database
        val autoAdapter = ArrayAdapter<String>(
            requireContext(),
            android.R.layout.simple_dropdown_item_1line,
            mutableListOf()
        )
        binding.etItemName.setAdapter(autoAdapter)

        binding.etItemName.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val query = PersianText.normalizeItemKey(s?.toString().orEmpty())
                if (query.isEmpty()) return
                suggestJob?.cancel()
                suggestJob = viewLifecycleOwner.lifecycleScope.launch {
                    val found = withContext(Dispatchers.IO) { db.purchaseDao().suggestItems(query) }
                    if (_binding == null) return@launch
                    suggestions = found
                    autoAdapter.clear()
                    autoAdapter.addAll(found.map { it.itemName })
                    autoAdapter.notifyDataSetChanged()
                }
            }
        })

        binding.etItemName.setOnItemClickListener { _, _, position, _ ->
            val pickedName = autoAdapter.getItem(position) ?: return@setOnItemClickListener
            val match = suggestions.firstOrNull { it.itemName == pickedName } ?: return@setOnItemClickListener
            binding.etUnit.setText(match.unit, false)
            pendingSubtagId = match.subtagId
            val majorIdx = majorTags.indexOfFirst { it.id == match.majorTagId }
            if (majorIdx >= 0) {
                binding.spinnerMajorTag.setSelection(majorIdx)
            }
        }
    }

    private fun readCurrentItem(showErrors: Boolean): DraftBasketItem? {
        val name = binding.etItemName.text?.toString()?.trim().orEmpty()
        if (name.isEmpty()) {
            if (showErrors) binding.tilItemName.error = getString(R.string.error_required)
            return null
        }
        binding.tilItemName.error = null

        val qty = if (isFastMode) {
            1.0
        } else {
            val qtyRaw = PersianText.normalizeDigits(binding.etQuantity.text?.toString().orEmpty()).trim()
            val parsed = qtyRaw.toDoubleOrNull()
            if (parsed == null || parsed <= 0.0) {
                if (showErrors) binding.tilQuantity.error = getString(R.string.error_invalid_number)
                return null
            }
            binding.tilQuantity.error = null
            parsed
        }

        val priceRaw = binding.etPrice.text?.toString()?.trim().orEmpty()
        val priceRial = if (priceRaw.isEmpty()) {
            0L
        } else {
            MoneyFormatter.parseInputToRial(priceRaw, prefs.currencyDisplay) ?: run {
                if (showErrors) binding.tilPrice.error = getString(R.string.error_invalid_number)
                return null
            }
        }
        binding.tilPrice.error = null

        val major = majorTags.getOrNull(binding.spinnerMajorTag.selectedItemPosition) ?: return null
        val subtag = subtags.getOrNull(binding.spinnerSubtag.selectedItemPosition) ?: return null
        val unit = binding.etUnit.text?.toString()?.trim().orEmpty().ifEmpty { prefs.defaultUnit }

        val existingEdit = editingItemIdx?.let { draftItems.getOrNull(it) }
        val isCompletingPlanned = editingTrip?.tripStatus == TripStatus.PLANNED.name
        val wasPlanned = existingEdit?.wasPlanned ?: !isCompletingPlanned
        val isBought = existingEdit?.isBought ?: (priceRial > 0L || !isCompletingPlanned)
        val rawTags = binding.etItemTags.text?.toString().orEmpty()
        val normalizedTags = rawTags
            .split(' ', ',', '،', '\n')
            .map { it.trim().trimStart('#') }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(" ") { "#$it" }

        return DraftBasketItem(
            itemName = name,
            majorTagId = major.id,
            majorName = major.name,
            subtagId = subtag.id,
            subtagName = subtag.name,
            quantity = qty,
            unit = unit,
            totalPriceRial = priceRial,
            isBought = isBought,
            wasPlanned = wasPlanned,
            tags = normalizedTags
        )
    }

    private fun clearCurrentItemFields() {
        binding.etItemName.setText("")
        binding.etQuantity.setText("1")
        binding.etUnit.setText(prefs.defaultUnit, false)
        binding.etPrice.setText("")
        binding.etItemTags.setText("")
        binding.tilItemName.error = null
        binding.tilQuantity.error = null
        binding.tilPrice.error = null
        binding.etItemName.requestFocus()
    }

    private fun loadItemForEdit(idx: Int) {
        val item = draftItems.getOrNull(idx) ?: return
        editingItemIdx = idx
        binding.etItemName.setText(item.itemName, false)
        binding.etQuantity.setText(item.quantity.toString().removeSuffix(".0"))
        binding.etUnit.setText(item.unit, false)
        binding.etItemTags.setText(item.tags)
        if (item.totalPriceRial > 0L) {
            binding.etPrice.setText(
                MoneyFormatter.toDisplayAmount(item.totalPriceRial, prefs.currencyDisplay).toString()
            )
        } else {
            binding.etPrice.setText("")
        }
        pendingSubtagId = item.subtagId
        val majorIdx = majorTags.indexOfFirst { it.id == item.majorTagId }
        if (majorIdx >= 0) binding.spinnerMajorTag.setSelection(majorIdx)
        binding.etPrice.requestFocus()
    }

    private fun renderBasket() {
        val container = binding.basketItemsContainer
        container.removeAllViews()
        val ctx = requireContext()

        draftItems.forEachIndexed { idx, item ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(2, 4, 2, 4)
            }
            val cb = CheckBox(ctx).apply {
                isChecked = item.isBought
                setOnCheckedChangeListener { _, checked ->
                    draftItems[idx] = draftItems[idx].copy(isBought = checked)
                    updateBasketTotal()
                }
            }
            val qtyStr = PersianText.toPersianDigits(item.quantity.toString().removeSuffix(".0"))
            val priceStr = if (item.totalPriceRial > 0L) {
                MoneyFormatter.format(item.totalPriceRial, prefs.currencyDisplay)
            } else {
                getString(R.string.price_unassigned)
            }
            val extraTag = if (!item.wasPlanned) " • ${getString(R.string.badge_extra_item)}" else ""
            val tagsSuffix = if (item.tags.isNotBlank()) " • ${item.tags}" else ""
            val infoTv = TextView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = "${item.itemName} ($qtyStr ${item.unit})$extraTag\n${item.majorName} › ${item.subtagName} • $priceStr$tagsSuffix"
                textSize = 13f
                setOnClickListener { loadItemForEdit(idx) }
            }
            val btnRemove = MaterialButton(ctx, null, com.google.android.material.R.attr.borderlessButtonStyle).apply {
                text = "×"
                setOnClickListener {
                    if (editingItemIdx == idx) editingItemIdx = null
                    draftItems.removeAt(idx)
                    renderBasket()
                }
            }
            row.addView(cb)
            row.addView(infoTv)
            row.addView(btnRemove)
            container.addView(row)
        }

        updateBasketTotal()
    }

    private fun updateBasketTotal() {
        val boughtItems = draftItems.filter { it.isBought }
        val totalRial = boughtItems.sumOf { it.totalPriceRial }
        val countStr = PersianText.toPersianDigits(draftItems.size.toString())
        val totalStr = MoneyFormatter.format(totalRial, prefs.currencyDisplay)
        binding.tvBasketTotal.text = getString(R.string.trip_basket_total_fmt, countStr, totalStr)
    }

    private fun saveTrip(targetStatus: TripStatus) {
        if (isFastMode) {
            val single = readCurrentItem(showErrors = true) ?: return
            draftItems.clear()
            draftItems.add(single.copy(isBought = true))
        } else {
            val typedName = binding.etItemName.text?.toString()?.trim().orEmpty()
            if (typedName.isNotEmpty()) {
                val extra = readCurrentItem(showErrors = true) ?: return
                val editIdx = editingItemIdx
                if (editIdx != null && editIdx in draftItems.indices) {
                    draftItems[editIdx] = extra
                    editingItemIdx = null
                } else {
                    draftItems.add(extra)
                }
                clearCurrentItemFields()
            }
        }

        if (draftItems.isEmpty()) {
            Snackbar.make(binding.root, R.string.trip_empty_error, Snackbar.LENGTH_SHORT).show()
            return
        }

        val channel = if (binding.rbOnline.isChecked) PurchaseChannel.ONLINE.name else PurchaseChannel.IN_PERSON.name
        val tripTitle = if (isFastMode) {
            draftItems.first().itemName
        } else {
            binding.etTripTitle.text?.toString()?.trim().orEmpty().ifEmpty {
                if (draftItems.size == 1) {
                    draftItems.first().itemName
                } else {
                    getString(R.string.trip_default_title_fmt, selectedDate.formatNumeric())
                }
            }
        }
        val tripNote = binding.etTripNote.text?.toString()?.trim().orEmpty()
        val epoch = selectedDate.toEpochMillis(selectedTimeMinutes)

        val db = (requireContext().applicationContext as PeygirApp).database
        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                db.withTransaction {
                    val existing = editingTrip
                    val tripId = if (existing == null) {
                        db.shoppingTripDao().insert(
                            ShoppingTrip(
                                title = tripTitle,
                                storeName = tripTitle,
                                epochMillis = epoch,
                                jy = selectedDate.year,
                                jm = selectedDate.month,
                                jd = selectedDate.day,
                                note = tripNote,
                                channel = channel,
                                tripStatus = targetStatus.name
                            )
                        )
                    } else {
                        db.shoppingTripDao().update(
                            existing.copy(
                                title = tripTitle,
                                storeName = tripTitle,
                                epochMillis = epoch,
                                jy = selectedDate.year,
                                jm = selectedDate.month,
                                jd = selectedDate.day,
                                note = tripNote,
                                channel = channel,
                                tripStatus = targetStatus.name
                            )
                        )
                        db.purchaseDao().deleteByTripId(existing.id)
                        existing.id
                    }

                    for (item in draftItems) {
                        val itemStatus = when {
                            targetStatus == TripStatus.PLANNED && !item.isBought -> PurchaseItemStatus.PLANNED.name
                            targetStatus == TripStatus.PLANNED && item.totalPriceRial == 0L -> PurchaseItemStatus.PLANNED.name
                            item.isBought -> PurchaseItemStatus.BOUGHT.name
                            else -> PurchaseItemStatus.UNAVAILABLE.name
                        }
                        db.purchaseDao().insert(
                            Purchase(
                                itemName = item.itemName,
                                itemKey = PersianText.normalizeItemKey(item.itemName),
                                majorTagId = item.majorTagId,
                                subtagId = item.subtagId,
                                quantity = item.quantity,
                                unit = item.unit,
                                totalPriceRial = item.totalPriceRial,
                                epochMillis = epoch,
                                jy = selectedDate.year,
                                jm = selectedDate.month,
                                jd = selectedDate.day,
                                note = tripNote,
                                tripId = tripId,
                                itemStatus = itemStatus,
                                wasPlanned = item.wasPlanned,
                                tags = item.tags
                            )
                        )
                    }
                }
            }
            dismiss()
        }
    }

    private fun confirmDeleteTrip() {
        val target = editingTrip ?: return
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_trip_title)
            .setMessage(getString(R.string.delete_trip_confirm, target.title))
            .setPositiveButton(R.string.delete) { _, _ ->
                val db = (requireContext().applicationContext as PeygirApp).database
                viewLifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        db.withTransaction {
                            db.purchaseDao().deleteByTripId(target.id)
                            db.shoppingTripDao().delete(target)
                        }
                    }
                    dismiss()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        suggestJob?.cancel()
        _binding = null
    }

    companion object {
        private const val ARG_TRIP_ID = "trip_id"
        private const val ARG_JY = "jy"
        private const val ARG_JM = "jm"
        private const val ARG_JD = "jd"

        fun newInstance(tripId: Long? = null, date: JalaliDate? = null): ShoppingTripSheetDialogFragment {
            return ShoppingTripSheetDialogFragment().apply {
                arguments = Bundle().apply {
                    if (tripId != null) putLong(ARG_TRIP_ID, tripId)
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