package com.mrebrahimi.peygir.ui

import android.content.Context
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mrebrahimi.peygir.PeygirApp
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.data.Reminder
import com.mrebrahimi.peygir.data.ReminderActionLog
import com.mrebrahimi.peygir.data.ReminderActionType
import com.mrebrahimi.peygir.data.ReminderStatus
import com.mrebrahimi.peygir.data.RepeatUnit
import com.mrebrahimi.peygir.reminder.AlarmScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object ReminderReasonDialog {

    private data class PresetReason(val key: String, val labelRes: Int)

    private val PRESETS = listOf(
        PresetReason("NO_TIME", R.string.reason_no_time),
        PresetReason("TIRED", R.string.reason_tired),
        PresetReason("UNAVAILABLE", R.string.reason_unavailable),
        PresetReason("FORGOT", R.string.reason_forgot),
        PresetReason("OTHER", R.string.reason_other)
    )

    fun show(
        context: Context,
        reminder: Reminder,
        actionType: ReminderActionType,
        fixedDelayMillis: Long? = null,
        onCompleted: (() -> Unit)? = null
    ) {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 12)
        }

        val reasonGroup = ChipGroup(context).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        val chipToPreset = HashMap<Int, PresetReason>()
        PRESETS.forEachIndexed { idx, preset ->
            val chip = Chip(context).apply {
                id = View.generateViewId()
                text = context.getString(preset.labelRes)
                isCheckable = true
                isChecked = (idx == 0)
            }
            chipToPreset[chip.id] = preset
            reasonGroup.addView(chip)
        }
        root.addView(reasonGroup)

        var selectedDelay = fixedDelayMillis ?: (60 * 60_000L)
        if (actionType == ReminderActionType.POSTPONED && fixedDelayMillis == null) {
            val delayGroup = ChipGroup(context).apply {
                isSingleSelection = true
                isSelectionRequired = true
                setPadding(0, 16, 0, 0)
            }
            val durations = listOf(
                10 * 60_000L to R.string.alarm_btn_snooze_10m,
                60 * 60_000L to R.string.alarm_btn_snooze_1h,
                24 * 60 * 60_000L to R.string.snooze_tomorrow
            )
            val chipToDelay = HashMap<Int, Long>()
            durations.forEachIndexed { idx, (ms, labelRes) ->
                val chip = Chip(context).apply {
                    id = View.generateViewId()
                    text = context.getString(labelRes)
                    isCheckable = true
                    isChecked = (idx == 1)
                }
                chipToDelay[chip.id] = ms
                delayGroup.addView(chip)
            }
            delayGroup.setOnCheckedStateChangeListener { _, checkedIds ->
                checkedIds.firstOrNull()?.let { id ->
                    chipToDelay[id]?.let { selectedDelay = it }
                }
            }
            root.addView(delayGroup)
        }

        val etNote = EditText(context).apply {
            hint = context.getString(R.string.hint_reason_note)
            setPadding(16, 24, 16, 16)
        }
        root.addView(etNote)

        val titleRes = if (actionType == ReminderActionType.POSTPONED) {
            R.string.reason_dialog_postpone_title
        } else {
            R.string.reason_dialog_skip_title
        }

        MaterialAlertDialogBuilder(context)
            .setTitle(context.getString(titleRes, reminder.title))
            .setView(root)
            .setPositiveButton(R.string.save) { _, _ ->
                val preset = chipToPreset[reasonGroup.checkedChipId] ?: PRESETS.first()
                val custom = etNote.text?.toString()?.trim().orEmpty()
                val reasonText = custom.ifBlank { context.getString(preset.labelRes) }
                applyAction(
                    context = context,
                    reminder = reminder,
                    actionType = actionType,
                    reasonKey = preset.key,
                    reasonText = reasonText,
                    delayMillis = selectedDelay,
                    onCompleted = onCompleted
                )
            }
            .setNegativeButton(R.string.cancel) { _, _ ->
                onCompleted?.invoke()
            }
            .setOnCancelListener {
                onCompleted?.invoke()
            }
            .show()
    }

    private fun applyAction(
        context: Context,
        reminder: Reminder,
        actionType: ReminderActionType,
        reasonKey: String,
        reasonText: String,
        delayMillis: Long,
        onCompleted: (() -> Unit)?
    ) {
        val appCtx = context.applicationContext
        val db = (appCtx as PeygirApp).database
        val now = System.currentTimeMillis()
        val today = JalaliDate.today()

        CoroutineScope(Dispatchers.IO).launch {
            db.reminderLogDao().insert(
                ReminderActionLog(
                    reminderId = reminder.id,
                    reminderTitle = reminder.title,
                    repeatUnit = reminder.repeatUnit,
                    actionType = actionType,
                    reasonKey = reasonKey,
                    reasonText = reasonText,
                    epochMillis = now,
                    jy = today.year,
                    jm = today.month,
                    jd = today.day
                )
            )
            if (actionType == ReminderActionType.POSTPONED) {
                val updated = reminder.copy(
                    status = ReminderStatus.SNOOZED,
                    snoozedUntil = now + delayMillis
                )
                db.reminderDao().update(updated)
                AlarmScheduler.scheduleNext(appCtx, updated)
            } else {
                if (reminder.repeatUnit == RepeatUnit.NONE) {
                    db.reminderDao().update(
                        reminder.copy(status = ReminderStatus.DISMISSED, snoozedUntil = null)
                    )
                    AlarmScheduler.cancel(appCtx, reminder.id)
                } else {
                    val updated = reminder.copy(
                        status = ReminderStatus.PENDING,
                        snoozedUntil = null,
                        lastFiredEpochMillis = now
                    )
                    db.reminderDao().update(updated)
                    AlarmScheduler.scheduleNext(appCtx, updated)
                }
            }
            withContext(Dispatchers.Main) {
                onCompleted?.invoke()
            }
        }
    }
}
