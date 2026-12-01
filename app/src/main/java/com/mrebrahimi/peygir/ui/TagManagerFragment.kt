package com.mrebrahimi.peygir.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.data.DefaultTagSeeder
import com.mrebrahimi.peygir.data.MajorTag
import com.mrebrahimi.peygir.data.Subtag
import com.mrebrahimi.peygir.databinding.FragmentTagManagerBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TagManagerFragment : Fragment() {

    private var _binding: FragmentTagManagerBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTagManagerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val db = (requireContext().applicationContext as PeygirApp).database
        val tagDao = db.tagDao()

        binding.btnAddMajor.setOnClickListener {
            promptName(titleRes = R.string.add_major_tag, initial = "") { name ->
                viewLifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        val order = tagDao.countMajorTags()
                        val majorId = tagDao.insertMajorTag(MajorTag(name = name, sortOrder = order))
                        tagDao.insertSubtag(Subtag(majorId = majorId, name = "عمومی", sortOrder = 0))
                    }
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) { DefaultTagSeeder.seedIfEmpty(tagDao) }
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(tagDao.observeMajorTags(), tagDao.observeAllSubtags()) { majors, subs ->
                    majors to subs
                }.collect { (majors, subs) ->
                    renderTags(majors, subs)
                }
            }
        }
    }

    private fun renderTags(majors: List<MajorTag>, subs: List<Subtag>) {
        val container = binding.tagsContainer
        container.removeAllViews()
        val ctx = requireContext()
        val db = (ctx.applicationContext as PeygirApp).database
        val tagDao = db.tagDao()

        for (major in majors) {
            val card = MaterialCardView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 20 }
            }

            val inner = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(24, 20, 24, 20)
            }

            val header = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
            }

            val titleTv = TextView(ctx).apply {
                text = major.name
                textSize = 17f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val btnAddSub = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = getString(R.string.add_subtag)
                setOnClickListener {
                    promptName(R.string.add_subtag, "") { subName ->
                        viewLifecycleOwner.lifecycleScope.launch {
                            withContext(Dispatchers.IO) {
                                val count = tagDao.getSubtagsForMajor(major.id).size
                                tagDao.insertSubtag(Subtag(majorId = major.id, name = subName, sortOrder = count))
                            }
                        }
                    }
                }
            }

            val btnRenameMajor = MaterialButton(ctx, null, com.google.android.material.R.attr.borderlessButtonStyle).apply {
                text = getString(R.string.rename)
                setOnClickListener {
                    promptName(R.string.rename, major.name) { newName ->
                        viewLifecycleOwner.lifecycleScope.launch {
                            withContext(Dispatchers.IO) {
                                tagDao.updateMajorTag(major.copy(name = newName))
                            }
                        }
                    }
                }
            }

            val btnDeleteMajor = MaterialButton(ctx, null, com.google.android.material.R.attr.borderlessButtonStyle).apply {
                text = getString(R.string.delete)
                setOnClickListener {
                    viewLifecycleOwner.lifecycleScope.launch {
                        val usedCount = withContext(Dispatchers.IO) { tagDao.countPurchasesForMajor(major.id) }
                        if (usedCount > 0) {
                            Snackbar.make(binding.root, R.string.delete_tag_blocked, Snackbar.LENGTH_SHORT).show()
                        } else {
                            confirmDelete(major.name) {
                                viewLifecycleOwner.lifecycleScope.launch {
                                    withContext(Dispatchers.IO) { tagDao.deleteMajorTag(major) }
                                }
                            }
                        }
                    }
                }
            }

            header.addView(titleTv)
            inner.addView(header)

            val majorActions = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            majorActions.addView(btnAddSub)
            majorActions.addView(btnRenameMajor)
            majorActions.addView(btnDeleteMajor)
            inner.addView(majorActions)

            val majorSubs = subs.filter { it.majorId == major.id }
            for (sub in majorSubs) {
                val subRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(16, 6, 0, 6)
                }
                val subTv = TextView(ctx).apply {
                    text = "• ${sub.name}"
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val btnRenameSub = MaterialButton(ctx, null, com.google.android.material.R.attr.borderlessButtonStyle).apply {
                    text = getString(R.string.rename)
                    setOnClickListener {
                        promptName(R.string.rename, sub.name) { newName ->
                            viewLifecycleOwner.lifecycleScope.launch {
                                withContext(Dispatchers.IO) { tagDao.updateSubtag(sub.copy(name = newName)) }
                            }
                        }
                    }
                }
                val btnDelSub = MaterialButton(ctx, null, com.google.android.material.R.attr.borderlessButtonStyle).apply {
                    text = getString(R.string.delete)
                    setOnClickListener {
                        viewLifecycleOwner.lifecycleScope.launch {
                            val usedCount = withContext(Dispatchers.IO) { tagDao.countPurchasesForSubtag(sub.id) }
                            if (usedCount > 0) {
                                Snackbar.make(binding.root, R.string.delete_tag_blocked, Snackbar.LENGTH_SHORT).show()
                            } else {
                                confirmDelete(sub.name) {
                                    viewLifecycleOwner.lifecycleScope.launch {
                                        withContext(Dispatchers.IO) { tagDao.deleteSubtag(sub) }
                                    }
                                }
                            }
                        }
                    }
                }
                subRow.addView(subTv)
                subRow.addView(btnRenameSub)
                subRow.addView(btnDelSub)
                inner.addView(subRow)
            }

            card.addView(inner)
            container.addView(card)
        }
    }

    private fun promptName(titleRes: Int, initial: String, onSave: (String) -> Unit) {
        val et = EditText(requireContext()).apply {
            setText(initial)
            hint = getString(R.string.hint_tag_name)
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(titleRes)
            .setView(et)
            .setPositiveButton(R.string.save) { _, _ ->
                val text = et.text?.toString()?.trim().orEmpty()
                if (text.isNotEmpty()) onSave(text)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun confirmDelete(name: String, onConfirm: () -> Unit) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete)
            .setMessage(getString(R.string.delete_tag_confirm, name))
            .setPositiveButton(R.string.delete) { _, _ -> onConfirm() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}