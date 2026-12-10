package com.mrebrahimi.peygir.core

import java.time.temporal.ChronoUnit

object DayCounterFormatter {

    fun elapsedDays(start: JalaliDate, end: JalaliDate = JalaliDate.today()): Int {
        val days = ChronoUnit.DAYS.between(start.toLocalDate(), end.toLocalDate()).toInt()
        return days.coerceAtLeast(0)
    }

    fun formatElapsedPersian(days: Int): String {
        if (days <= 0) return "امروز شروع شد"
        val weeks = days / 7
        val remDays = days % 7
        val wStr = PersianText.toPersianDigits(weeks.toString())
        val dStr = PersianText.toPersianDigits(remDays.toString())
        return when {
            weeks == 0 -> "$dStr روز گذشت"
            remDays == 0 -> "$wStr هفته گذشت"
            else -> "$wStr هفته و $dStr روز گذشت"
        }
    }

    fun formatDurationPersian(days: Int): String {
        if (days <= 0) return "۰ روز"
        val weeks = days / 7
        val remDays = days % 7
        val wStr = PersianText.toPersianDigits(weeks.toString())
        val dStr = PersianText.toPersianDigits(remDays.toString())
        return when {
            weeks == 0 -> "$dStr روز"
            remDays == 0 -> "$wStr هفته"
            else -> "$wStr هفته و $dStr روز"
        }
    }
}
