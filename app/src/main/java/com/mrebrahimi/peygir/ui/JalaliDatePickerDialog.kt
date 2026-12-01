package com.mrebrahimi.peygir.ui

import android.content.Context
import android.view.LayoutInflater
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mrebrahimi.peygir.R
import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.core.PersianText
import com.mrebrahimi.peygir.databinding.DialogJalaliDatePickerBinding

object JalaliDatePickerDialog {

    fun show(
        context: Context,
        initial: JalaliDate = JalaliDate.today(),
        minYear: Int = 1380,
        maxYear: Int = 1430,
        onPicked: (JalaliDate) -> Unit
    ) {
        val binding = DialogJalaliDatePickerBinding.inflate(LayoutInflater.from(context))

        val monthLabels = (1..12).map { JalaliDate.monthName(it) }.toTypedArray()

        binding.pickerYear.apply {
            minValue = minYear
            maxValue = maxYear
            value = initial.year.coerceIn(minYear, maxYear)
            setFormatter { PersianText.toPersianDigits(it.toString()) }
        }

        binding.pickerMonth.apply {
            minValue = 1
            maxValue = 12
            displayedValues = monthLabels
            value = initial.month
        }

        fun updateMaxDay() {
            val maxDay = JalaliDate.monthLength(binding.pickerYear.value, binding.pickerMonth.value)
            binding.pickerDay.minValue = 1
            binding.pickerDay.maxValue = maxDay
            if (binding.pickerDay.value > maxDay) {
                binding.pickerDay.value = maxDay
            }
            binding.pickerDay.setFormatter { PersianText.toPersianDigits(it.toString()) }
        }

        updateMaxDay()
        binding.pickerDay.value = initial.day.coerceAtMost(binding.pickerDay.maxValue)

        binding.pickerYear.setOnValueChangedListener { _, _, _ -> updateMaxDay() }
        binding.pickerMonth.setOnValueChangedListener { _, _, _ -> updateMaxDay() }

        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.pick_jalali_date)
            .setView(binding.root)
            .setPositiveButton(R.string.confirm) { _, _ ->
                onPicked(
                    JalaliDate(
                        year = binding.pickerYear.value,
                        month = binding.pickerMonth.value,
                        day = binding.pickerDay.value
                    )
                )
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}