package com.mrebrahimi.peygir.core

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

object DayCounterFormatter {

    fun currentTimeMinutes(zoneId: ZoneId = ZoneId.systemDefault()): Int {
        val now = LocalTime.now(zoneId)
        return now.hour * 60 + now.minute
    }

    fun extractTimeMinutes(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): Int {
        val time = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalTime()
        return time.hour * 60 + time.minute
    }

    fun formatTimePersian(minutesOfDay: Int): String {
        val safe = minutesOfDay.coerceIn(0, 23 * 60 + 59)
        val h = safe / 60
        val m = safe % 60
        return PersianText.toPersianDigits(String.format(Locale.US, "%02d:%02d", h, m))
    }

    fun elapsedDays(start: JalaliDate, end: JalaliDate = JalaliDate.today()): Int {
        val days = ChronoUnit.DAYS.between(start.toLocalDate(), end.toLocalDate()).toInt()
        return days.coerceAtLeast(0)
    }

    fun formatElapsedWithTimePersian(
        startEpochMillis: Long,
        start: JalaliDate,
        end: JalaliDate = JalaliDate.today(),
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val days = elapsedDays(start, end)
        if (days > 0) return formatElapsedPersian(days)
        val diffMinutes = ((nowMillis - startEpochMillis) / 60_000L).coerceAtLeast(0L)
        if (diffMinutes <= 0L) return "امروز شروع شد"
        val hours = diffMinutes / 60L
        val mins = diffMinutes % 60L
        val hStr = PersianText.toPersianDigits(hours.toString())
        val mStr = PersianText.toPersianDigits(mins.toString())
        return when {
            hours == 0L -> "$mStr دقیقه گذشت"
            mins == 0L -> "$hStr ساعت گذشت"
            else -> "$hStr ساعت و $mStr دقیقه گذشت"
        }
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
