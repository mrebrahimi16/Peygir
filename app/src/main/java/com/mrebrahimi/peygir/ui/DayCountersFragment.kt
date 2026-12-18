package com.mrebrahimi.peygir.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.core.DayCounterFormatter
import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.data.DayCounter
import com.mrebrahimi.peygir.databinding.FragmentDayCountersBinding
import com.mrebrahimi.peygir.databinding.ItemPurchaseBinding
import com.mrebrahimi.peygir.widget.DayCounterWidgetProvider
import kotlinx.coroutines.launch

class DayCountersFragment : Fragment() {

    private var _binding: FragmentDayCountersBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: DayCounterAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDayCountersBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = DayCounterAdapter { counter ->
            DayCounterSheetDialogFragment.newInstance(counter.id)
                .show(parentFragmentManager, "edit_day_counter")
        }
        binding.rvCounters.layoutManager = LinearLayoutManager(requireContext())
        binding.rvCounters.adapter = adapter

        binding.btnAddCounter.setOnClickListener {
            DayCounterSheetDialogFragment.newInstance()
                .show(parentFragmentManager, "add_day_counter")
        }

        binding.btnPinWidget.setOnClickListener {
            val ctx = requireContext()
            val manager = AppWidgetManager.getInstance(ctx)
            val provider = ComponentName(ctx, DayCounterWidgetProvider::class.java)
            if (manager.isRequestPinAppWidgetSupported) {
                manager.requestPinAppWidget(provider, null, null)
            } else {
                Toast.makeText(
                    ctx,
                    R.string.day_counter_pin_widget_unsupported,
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        val db = (requireContext().applicationContext as PeygirApp).database
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                db.dayCounterDao().observeAll().collect { counters ->
                    adapter.submitList(counters)
                    binding.tvEmpty.visibility = if (counters.isEmpty()) View.VISIBLE else View.GONE
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

private class DayCounterAdapter(
    private val onClick: (DayCounter) -> Unit
) : ListAdapter<DayCounter, DayCounterAdapter.VH>(DIFF) {

    class VH(val binding: ItemPurchaseBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemPurchaseBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val c = getItem(position)
        val ctx = holder.itemView.context
        val start = JalaliDate(c.startJy, c.startJm, c.startJd)
        val endRef = if (!c.isActive && c.stoppedJy != null && c.stoppedJm != null && c.stoppedJd != null) {
            JalaliDate(c.stoppedJy, c.stoppedJm, c.stoppedJd)
        } else {
            JalaliDate.today()
        }
        val days = DayCounterFormatter.elapsedDays(start, endRef)
        val startTimeStr = DayCounterFormatter.formatTimePersian(
            DayCounterFormatter.extractTimeMinutes(c.startEpochMillis)
        )
        val startDateTime = "${start.formatNumeric()} - $startTimeStr"

        holder.binding.tvItemName.text = if (c.isActive) {
            c.title
        } else {
            "${c.title} (${ctx.getString(R.string.day_counter_stopped_badge)})"
        }
        holder.binding.tvPrice.text = if (c.isActive) {
            DayCounterFormatter.formatElapsedWithTimePersian(c.startEpochMillis, start, endRef)
        } else {
            DayCounterFormatter.formatElapsedPersian(days)
        }
        holder.binding.tvTags.text = c.note.ifBlank {
            ctx.getString(R.string.day_counter_start_date_fmt, startDateTime)
        }
        holder.binding.tvQtyDate.text = if (c.isActive) {
            ctx.getString(R.string.day_counter_start_date_fmt, startDateTime)
        } else {
            "$startDateTime → ${endRef.formatNumeric()}"
        }
        holder.itemView.setOnClickListener { onClick(c) }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<DayCounter>() {
            override fun areItemsTheSame(a: DayCounter, b: DayCounter): Boolean = a.id == b.id
            override fun areContentsTheSame(a: DayCounter, b: DayCounter): Boolean = a == b
        }
    }
}
