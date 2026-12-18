package com.mrebrahimi.peygir.ui

import android.app.Dialog
import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import androidx.fragment.app.DialogFragment
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.core.AppPrefs
import com.mrebrahimi.peygir.core.PasswordHasher
import com.mrebrahimi.peygir.core.PersianText
import com.mrebrahimi.peygir.databinding.DialogAppLockBinding

class LockDialogFragment : DialogFragment() {

    private var _binding: DialogAppLockBinding? = null
    private val binding get() = _binding!!

    var onUnlocked: (() -> Unit)? = null
    var allowCancel: Boolean = false
    var onCancelled: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isCancelable = allowCancel
        setStyle(STYLE_NO_FRAME, com.google.android.material.R.style.Theme_Material3_DayNight_NoActionBar)
    }

    override fun onCancel(dialog: DialogInterface) {
        super.onCancel(dialog)
        onCancelled?.invoke()
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        return super.onCreateDialog(savedInstanceState).apply {
            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogAppLockBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnUnlock.setOnClickListener { attemptUnlock() }
        binding.etPassword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptUnlock()
                true
            } else {
                false
            }
        }
    }

    private fun attemptUnlock() {
        val raw = PersianText.normalizeDigits(binding.etPassword.text?.toString().orEmpty())
        val stored = AppPrefs(requireContext()).lockPasswordHash
        if (stored != null && PasswordHasher.verify(raw, stored)) {
            binding.tilPassword.error = null
            onUnlocked?.invoke()
            dismissAllowingStateLoss()
        } else {
            binding.tilPassword.error = getString(R.string.error_wrong_password)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val TAG = "app_lock_dialog"
    }
}