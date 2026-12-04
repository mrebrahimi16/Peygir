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
import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.core.PersianText
import com.mrebrahimi.peygir.data.NoteEntry
import com.mrebrahimi.peygir.databinding.FragmentNotesBinding
import com.mrebrahimi.peygir.databinding.ItemNoteBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NotesFragment : Fragment() {

    private var _binding: FragmentNotesBinding? = null
    private val binding get() = _binding!!

    private var allNotes: List<NoteEntry> = emptyList()
    private var currentQuery: String = ""
    private lateinit var adapter: NotesAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentNotesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = NotesAdapter(
            onClick = { note ->
                NoteSheetDialogFragment.newInstance(note.id)
                    .show(parentFragmentManager, "edit_note")
            },
            onLongClick = { note ->
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.delete_note_title)
                    .setMessage(getString(R.string.delete_note_confirm, note.title))
                    .setPositiveButton(R.string.delete) { _, _ ->
                        val db = (requireContext().applicationContext as PeygirApp).database
                        viewLifecycleOwner.lifecycleScope.launch {
                            withContext(Dispatchers.IO) { db.noteDao().delete(note) }
                        }
                    }
                    .setNegativeButton(R.string.cancel, null)
                    .show()
            }
        )

        binding.rvNotes.layoutManager = LinearLayoutManager(requireContext())
        binding.rvNotes.adapter = adapter

        binding.btnNewNote.setOnClickListener {
            NoteSheetDialogFragment.newInstance().show(parentFragmentManager, "add_note")
        }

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
                db.noteDao().observeAll().collect { list ->
                    allNotes = list
                    applyFilter()
                }
            }
        }
    }

    private fun applyFilter() {
        val filtered = if (currentQuery.isEmpty()) {
            allNotes
        } else {
            allNotes.filter {
                PersianText.normalizeItemKey(it.title).contains(currentQuery) ||
                    PersianText.normalizeItemKey(it.body).contains(currentQuery)
            }
        }
        adapter.submitList(filtered)
        binding.tvEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

private class NotesAdapter(
    private val onClick: (NoteEntry) -> Unit,
    private val onLongClick: (NoteEntry) -> Unit
) : ListAdapter<NoteEntry, NotesAdapter.VH>(DIFF) {

    class VH(val binding: ItemNoteBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemNoteBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val n = getItem(position)
        holder.binding.tvNoteTitle.text = n.title
        holder.binding.tvNoteBody.text = n.body
        holder.binding.tvNoteBody.visibility = if (n.body.isBlank()) View.GONE else View.VISIBLE
        holder.binding.tvNoteDate.text = JalaliDate(n.updatedJy, n.updatedJm, n.updatedJd).formatNumeric()

        holder.itemView.setOnClickListener { onClick(n) }
        holder.itemView.setOnLongClickListener {
            onLongClick(n)
            true
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<NoteEntry>() {
            override fun areItemsTheSame(a: NoteEntry, b: NoteEntry): Boolean = a.id == b.id
            override fun areContentsTheSame(a: NoteEntry, b: NoteEntry): Boolean = a == b
        }
    }
}