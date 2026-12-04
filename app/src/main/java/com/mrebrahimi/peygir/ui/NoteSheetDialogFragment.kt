package com.mrebrahimi.peygir.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.data.NoteEntry
import com.mrebrahimi.peygir.databinding.SheetNoteBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NoteSheetDialogFragment : BottomSheetDialogFragment() {

    private var _binding: SheetNoteBinding? = null
    private val binding get() = _binding!!

    private var editingNote: NoteEntry? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = SheetNoteBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val noteId = arguments?.getLong(ARG_NOTE_ID, -1L) ?: -1L
        val db = (requireContext().applicationContext as PeygirApp).database

        viewLifecycleOwner.lifecycleScope.launch {
            if (noteId > 0L) {
                editingNote = withContext(Dispatchers.IO) { db.noteDao().getById(noteId) }
            }
            if (_binding == null) return@launch
            val existing = editingNote
            if (existing != null) {
                binding.sheetTitle.setText(R.string.edit_note_title)
                binding.etTitle.setText(existing.title)
                binding.etBody.setText(existing.body)
                binding.btnDelete.visibility = View.VISIBLE
            }
        }

        binding.btnSave.setOnClickListener { saveNote() }
        binding.btnDelete.setOnClickListener { confirmDelete() }
    }

    private fun saveNote() {
        val title = binding.etTitle.text?.toString()?.trim().orEmpty()
        val body = binding.etBody.text?.toString()?.trim().orEmpty()
        if (title.isEmpty() && body.isEmpty()) {
            binding.tilTitle.error = getString(R.string.error_required)
            return
        }
        binding.tilTitle.error = null

        val finalTitle = title.ifEmpty { body.lineSequence().firstOrNull()?.take(30) ?: getString(R.string.notes_title) }
        val today = JalaliDate.today()
        val note = NoteEntry(
            id = editingNote?.id ?: 0L,
            title = finalTitle,
            body = body,
            updatedEpochMillis = System.currentTimeMillis(),
            updatedJy = today.year,
            updatedJm = today.month,
            updatedJd = today.day
        )

        val db = (requireContext().applicationContext as PeygirApp).database
        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                if (editingNote == null) {
                    db.noteDao().insert(note)
                } else {
                    db.noteDao().update(note)
                }
            }
            dismiss()
        }
    }

    private fun confirmDelete() {
        val target = editingNote ?: return
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_note_title)
            .setMessage(getString(R.string.delete_note_confirm, target.title))
            .setPositiveButton(R.string.delete) { _, _ ->
                val db = (requireContext().applicationContext as PeygirApp).database
                viewLifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) { db.noteDao().delete(target) }
                    dismiss()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_NOTE_ID = "note_id"

        fun newInstance(noteId: Long? = null): NoteSheetDialogFragment {
            return NoteSheetDialogFragment().apply {
                arguments = Bundle().apply {
                    if (noteId != null) putLong(ARG_NOTE_ID, noteId)
                }
            }
        }
    }
}