package com.mrebrahimi.peygir.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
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
import com.mrebrahimi.peygir.data.PurchaseItemStatus
import com.mrebrahimi.peygir.data.ShoppingTrip
import com.mrebrahimi.peygir.data.Subtag
import com.mrebrahimi.peygir.databinding.SheetPurchaseBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PurchaseSheetDialogFragment : BottomSheetDialogFragment() {

    private var _binding: SheetPurchaseBinding? = null
    private val binding get() = _binding!!

    private var editingPurchase: Purchase? = null
    private var selectedDate: JalaliDate = JalaliDate.today()

    private var majorTags: List<MajorTag> = emptyList()
    private var subtags: List<Subtag> = emptyList()
    private var allTrips: List<ShoppingTrip> = emptyList()
    private var pendingMajorId: Long? = null
    private var pendingSubtagId: Long? = null
    private var isDirectExpense: Boolean = false

    private var suggestions: List<ItemSuggestion> = emptyList()
    private var suggestJob: Job? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = SheetPurchaseBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val app = requireContext().applicationContext as PeygirApp
        val db = app.database
        val prefs = AppPrefs(requireContext())

        val currencyLabel = if (prefs.currencyDisplay == CurrencyDisplay.TOMAN) {
            getString(R.string.currency_toman)
        } else {
            getString(R.string.currency_rial)
        }
        binding.tilPrice.hint = getString(R.string.hint_total_price_with_currency, currencyLabel)

        val unitPresets = arrayOf("عدد", "کیلوگرم", "گرم", "لیتر", "بسته", "شیشه", "بطری")
        binding.etUnit.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, unitPresets)
        )

        val purchaseId = arguments?.getLong(ARG_PURCHASE_ID, -1L) ?: -1L
        isDirectExpense = arguments?.getBoolean(ARG_DIRECT_EXPENSE, false) ?: false
        val prefillName = arguments?.getString(ARG_PREFILL_NAME)
        val prefillJy = arguments?.getInt(ARG_JY, -1) ?: -1
        val prefillJm = arguments?.getInt(ARG_JM, -1) ?: -1
        val prefillJd = arguments?.getInt(ARG_JD, -1) ?: -1
        if (purchaseId <= 0L && prefillJy > 0 && prefillJm in 1..12 && prefillJd in 1..31) {
            selectedDate = JalaliDate(prefillJy, prefillJm, prefillJd)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                DefaultTagSeeder.seedIfEmpty(db.tagDao())
                majorTags = db.tagDao().getAllMajorTags()
                allTrips = db.shoppingTripDao().getAll()
                if (purchaseId > 0L) {
                    editingPurchase = db.purchaseDao().getById(purchaseId)
                }
            }

            if (_binding == null) return@launch

            val existing = editingPurchase
            if (existing != null && existing.tripId == null && !existing.wasPlanned) {
                isDirectExpense = true
            }
            if (isDirectExpense) {
                binding.sheetTitle.setText(
                    if (existing != null) R.string.edit_direct_expense_title else R.string.add_direct_expense_title
                )
                binding.tilItemName.hint = getString(R.string.hint_direct_expense_title)
                binding.rowQtyUnit.visibility = View.GONE
                binding.labelShoppingCart.visibility = View.GONE
                binding.spinnerCart.visibility = View.GONE
            }
            if (existing != null) {
                if (!isDirectExpense) {
                    binding.sheetTitle.setText(R.string.edit_purchase_title)
                }
                binding.etItemName.setText(existing.itemName)
                binding.etQuantity.setText(existing.quantity.toString().removeSuffix(".0"))
                binding.etUnit.setText(existing.unit, false)
                binding.etPrice.setText(
                    MoneyFormatter.toDisplayAmount(existing.totalPriceRial, prefs.currencyDisplay).toString()
                )
                binding.etNote.setText(existing.note)
                selectedDate = JalaliDate(existing.jy, existing.jm, existing.jd)
                pendingMajorId = existing.majorTagId
                pendingSubtagId = existing.subtagId
                binding.btnDelete.visibility = View.VISIBLE
            }

            if (existing == null) {
                binding.etUnit.setText(prefs.defaultUnit, false)
            }
            if (existing == null && !prefillName.isNullOrBlank()) {
                binding.etItemName.setText(prefillName)
            }
            updateDateButtonText()
            setupMajorSpinner()
            setupCartSpinner()
        }

        binding.btnPickDate.setOnClickListener {
            JalaliDatePickerDialog.show(requireContext(), selectedDate) { picked ->
                selectedDate = picked
                updateDateButtonText()
            }
        }

        setupAutocomplete()

        binding.btnSave.setOnClickListener { savePurchase(prefs) }
        binding.btnDelete.setOnClickListener { confirmDelete() }
    }

    private fun updateDateButtonText() {
        binding.btnPickDate.text = getString(R.string.date_label_format, selectedDate.formatLong())
    }

    private fun setupCartSpinner() {
        val labels = mutableListOf(getString(R.string.cart_none))
        labels.addAll(allTrips.map { trip ->
            val dateStr = JalaliDate(trip.jy, trip.jm, trip.jd).formatNumeric()
            "${trip.title.ifBlank { getString(R.string.nav_shop) }} ($dateStr)"
        })
        val adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_item,
            labels
        ).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        binding.spinnerCart.adapter = adapter
        val currentTripId = editingPurchase?.tripId
        val idx = if (currentTripId == null) {
            0
        } else {
            val found = allTrips.indexOfFirst { it.id == currentTripId }
            if (found >= 0) found + 1 else 0
        }
        binding.spinnerCart.setSelection(idx)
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

        val targetIdx = pendingMajorId?.let { id -> majorTags.indexOfFirst { it.id == id } } ?: 0
        if (targetIdx >= 0 && majorTags.isNotEmpty()) {
            binding.spinnerMajorTag.setSelection(targetIdx)
        }

        binding.spinnerMajorTag.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, position: Int, id: Long) {
                val selectedMajor = majorTags.getOrNull(position) ?: return
                loadSubtags(selectedMajor.id)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    private fun loadSubtags(majorId: Long) {
        val db = (requireContext().applicationContext as PeygirApp).database
        viewLifecycleOwner.lifecycleScope.launch {
            subtags = withContext(Dispatchers.IO) { db.tagDao().getSubtagsForMajor(majorId) }
            if (_binding == null) return@launch

            val adapter = ArrayAdapter(
                requireContext(),
                android.R.layout.simple_spinner_item,
                subtags.map { it.name }
            ).apply {
                setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            }
            binding.spinnerSubtag.adapter = adapter

            val targetIdx = pendingSubtagId?.let { id -> subtags.indexOfFirst { it.id == id } } ?: 0
            if (targetIdx >= 0 && subtags.isNotEmpty()) {
                binding.spinnerSubtag.setSelection(targetIdx)
            }
            pendingSubtagId = null
        }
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
            pendingMajorId = match.majorTagId
            pendingSubtagId = match.subtagId
            val majorIdx = majorTags.indexOfFirst { it.id == match.majorTagId }
            if (majorIdx >= 0) {
                binding.spinnerMajorTag.setSelection(majorIdx)
            }
        }
    }

    private fun savePurchase(prefs: AppPrefs) {
        val name = binding.etItemName.text?.toString()?.trim().orEmpty()
        if (name.isEmpty()) {
            binding.tilItemName.error = getString(R.string.error_required)
            return
        }
        binding.tilItemName.error = null

        val qty = if (isDirectExpense) {
            1.0
        } else {
            val qtyRaw = PersianText.normalizeDigits(binding.etQuantity.text?.toString().orEmpty()).trim()
            val parsed = qtyRaw.toDoubleOrNull()
            if (parsed == null || parsed <= 0.0) {
                binding.tilQuantity.error = getString(R.string.error_invalid_number)
                return
            }
            binding.tilQuantity.error = null
            parsed
        }

        val priceRaw = binding.etPrice.text?.toString().orEmpty()
        val priceRial = MoneyFormatter.parseInputToRial(priceRaw, prefs.currencyDisplay)
        if (priceRial == null) {
            binding.tilPrice.error = getString(R.string.error_invalid_number)
            return
        }
        binding.tilPrice.error = null

        val major = majorTags.getOrNull(binding.spinnerMajorTag.selectedItemPosition) ?: return
        val subtag = subtags.getOrNull(binding.spinnerSubtag.selectedItemPosition) ?: return
        val unit = if (isDirectExpense) "عدد" else binding.etUnit.text?.toString()?.trim().orEmpty().ifEmpty { "عدد" }
        val note = binding.etNote.text?.toString()?.trim().orEmpty()
        val selectedTripId = if (isDirectExpense) {
            null
        } else {
            val cartPos = binding.spinnerCart.selectedItemPosition
            if (cartPos <= 0) null else allTrips.getOrNull(cartPos - 1)?.id
        }

        val purchase = Purchase(
            id = editingPurchase?.id ?: 0L,
            itemName = name,
            itemKey = PersianText.normalizeItemKey(name),
            majorTagId = major.id,
            subtagId = subtag.id,
            quantity = qty,
            unit = unit,
            totalPriceRial = priceRial,
            epochMillis = selectedDate.toEpochMillis(timeOfDayMinutes = 12 * 60),
            jy = selectedDate.year,
            jm = selectedDate.month,
            jd = selectedDate.day,
            note = note,
            tripId = selectedTripId,
            itemStatus = editingPurchase?.itemStatus ?: PurchaseItemStatus.BOUGHT.name,
            wasPlanned = if (isDirectExpense) false else (editingPurchase?.wasPlanned ?: true),
            tags = editingPurchase?.tags ?: ""
        )

        val db = (requireContext().applicationContext as PeygirApp).database
        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                if (editingPurchase == null) {
                    db.purchaseDao().insert(purchase)
                } else {
                    db.purchaseDao().update(purchase)
                }
            }
            dismiss()
        }
    }

    private fun confirmDelete() {
        val target = editingPurchase ?: return
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_purchase_title)
            .setMessage(getString(R.string.delete_purchase_confirm, target.itemName))
            .setPositiveButton(R.string.delete) { _, _ ->
                val db = (requireContext().applicationContext as PeygirApp).database
                viewLifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) { db.purchaseDao().delete(target) }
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
        private const val ARG_PURCHASE_ID = "purchase_id"
        private const val ARG_PREFILL_NAME = "prefill_name"
        private const val ARG_JY = "jy"
        private const val ARG_JM = "jm"
        private const val ARG_JD = "jd"
        private const val ARG_DIRECT_EXPENSE = "direct_expense"

        fun newInstance(
            purchaseId: Long? = null,
            prefillName: String? = null,
            date: JalaliDate? = null,
            directExpense: Boolean = false
        ): PurchaseSheetDialogFragment {
            return PurchaseSheetDialogFragment().apply {
                arguments = Bundle().apply {
                    if (purchaseId != null) putLong(ARG_PURCHASE_ID, purchaseId)
                    if (!prefillName.isNullOrBlank()) putString(ARG_PREFILL_NAME, prefillName)
                    if (date != null) {
                        putInt(ARG_JY, date.year)
                        putInt(ARG_JM, date.month)
                        putInt(ARG_JD, date.day)
                    }
                    if (directExpense) putBoolean(ARG_DIRECT_EXPENSE, true)
                }
            }
        }
    }
}