package com.mrebrahimi.peygir.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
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
import com.mrebrahimi.peygir.core.AppPrefs
import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.core.MoneyFormatter
import com.mrebrahimi.peygir.core.PersianText
import com.mrebrahimi.peygir.data.PurchaseWithTags
import com.mrebrahimi.peygir.databinding.FragmentPurchasesBinding
import com.mrebrahimi.peygir.databinding.ItemPurchaseBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReportsFragment : Fragment() {

    private var _binding: FragmentPurchasesBinding? = null
    private val binding get() = _binding!!

    private var allItems: List<PurchaseWithTags> = emptyList()
    private var currentQuery: String = ""
    private lateinit var adapter: PurchaseAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPurchasesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val prefs = AppPrefs(requireContext())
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

        binding.rvPurchases.layoutManager = LinearLayoutManager(requireContext())
        binding.rvPurchases.adapter = adapter

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                currentQuery = PersianText.normalizeItemKey(s?.toString().orEmpty())
                applyFilter()
            }
        })

        val db = (requireContext().applicationContext as PeygirApp).database
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                db.purchaseDao().observeAllWithTags().collect { list ->
                    allItems = list
                    applyFilter()
                }
            }
        }
    }

    private fun applyFilter() {
        val filtered = if (currentQuery.isEmpty()) {
            allItems
        } else {
            allItems.filter {
                it.purchase.itemKey.contains(currentQuery) ||
                    PersianText.normalizeItemKey(it.majorName).contains(currentQuery) ||
                    PersianText.normalizeItemKey(it.subtagName).contains(currentQuery)
            }
        }
        adapter.submitList(filtered)
        binding.tvEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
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