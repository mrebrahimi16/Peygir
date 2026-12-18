package com.mrebrahimi.peygir.reminder

import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.core.PersianText
import com.mrebrahimi.peygir.data.Reminder
import com.mrebrahimi.peygir.data.ReminderStatus
import com.mrebrahimi.peygir.data.RepeatUnit
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

data class NormalizedRepeat(
    val interval: Int,
    val unit: RepeatUnit
)

data class NotificationTrigger(
    val fireInstant: Instant,
    val occurrenceInstant: Instant,
    val offsetDays: Int
)

object RecurrenceEngine {

    private const val MAX_ITERATIONS = 50_000

    fun normalizeRepeat(interval: Int, unit: RepeatUnit): NormalizedRepeat {
        if (unit == RepeatUnit.NONE) return NormalizedRepeat(1, RepeatUnit.NONE)
        val n = interval.coerceAtLeast(1)
        return when {
            unit == RepeatUnit.DAY && n % 7 == 0 -> NormalizedRepeat(n / 7, RepeatUnit.WEEK)
            unit == RepeatUnit.MONTH && n % 12 == 0 -> NormalizedRepeat(n / 12, RepeatUnit.YEAR)
            else -> NormalizedRepeat(n, unit)
        }
    }

    fun formatRepeatPersian(interval: Int, unit: RepeatUnit): String {
        val norm = normalizeRepeat(interval, unit)
        val num = PersianText.toPersianDigits(norm.interval.toString())
        return when (norm.unit) {
            RepeatUnit.NONE -> "بدون تکرار"
            RepeatUnit.DAY -> "تکرار هر $num روز"
            RepeatUnit.WEEK -> "تکرار هر $num هفته"
            RepeatUnit.MONTH -> "تکرار هر $num ماه"
            RepeatUnit.YEAR -> "تکرار هر $num سال"
        }
    }

    fun occurrenceAtIndex(
        reminder: Reminder,
        k: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Instant? {
        if (reminder.isUnscheduled || k < 0) return null
        val norm = normalizeRepeat(reminder.repeatInterval, reminder.repeatUnit)
        if (norm.unit == RepeatUnit.NONE && k > 0) return null
        if (reminder.maxCount != null && k >= reminder.maxCount) return null

        val anchor = JalaliDate(reminder.anchorJy, reminder.anchorJm, reminder.anchorJd)
        val time = LocalTime.of(
            (reminder.timeOfDayMinutes / 60).coerceIn(0, 23),
            (reminder.timeOfDayMinutes % 60).coerceIn(0, 59)
        )

        val occInstant = when (norm.unit) {
            RepeatUnit.NONE -> ZonedDateTime.of(anchor.toLocalDate(), time, zoneId).toInstant()
            RepeatUnit.DAY -> {
                val date = anchor.toLocalDate().plusDays(norm.interval.toLong() * k)
                ZonedDateTime.of(date, time, zoneId).toInstant()
            }
            RepeatUnit.WEEK -> {
                val date = anchor.toLocalDate().plusWeeks(norm.interval.toLong() * k)
                ZonedDateTime.of(date, time, zoneId).toInstant()
            }
            RepeatUnit.MONTH -> {
                val totalMonths = (anchor.year * 12 + (anchor.month - 1)) + norm.interval * k
                val targetYear = totalMonths / 12
                val targetMonth = (totalMonths % 12) + 1
                val clampedDay = anchor.day.coerceAtMost(JalaliDate.monthLength(targetYear, targetMonth))
                val date = JalaliDate(targetYear, targetMonth, clampedDay).toLocalDate()
                ZonedDateTime.of(date, time, zoneId).toInstant()
            }
            RepeatUnit.YEAR -> {
                val targetYear = anchor.year + norm.interval * k
                val clampedDay = anchor.day.coerceAtMost(JalaliDate.monthLength(targetYear, anchor.month))
                val date = JalaliDate(targetYear, anchor.month, clampedDay).toLocalDate()
                ZonedDateTime.of(date, time, zoneId).toInstant()
            }
        }

        val endEpoch = reminder.endEpochMillis
        if (endEpoch != null && occInstant.toEpochMilli() > endEpoch) {
            return null
        }
        return occInstant
    }

    fun nextOccurrence(
        reminder: Reminder,
        afterInstant: Instant,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Instant? {
        for (k in 0 until MAX_ITERATIONS) {
            val occ = occurrenceAtIndex(reminder, k, zoneId) ?: return null
            if (occ.isAfter(afterInstant)) return occ
        }
        return null
    }

    fun occurrencesBetween(
        reminder: Reminder,
        fromInstant: Instant,
        toInstant: Instant,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<Instant> {
        if (toInstant.isBefore(fromInstant)) return emptyList()
        val result = mutableListOf<Instant>()
        for (k in 0 until MAX_ITERATIONS) {
            val occ = occurrenceAtIndex(reminder, k, zoneId) ?: break
            if (occ.isAfter(toInstant)) break
            if (!occ.isBefore(fromInstant)) {
                result.add(occ)
            }
        }
        return result
    }

    fun nextNotificationTrigger(
        reminder: Reminder,
        afterInstant: Instant,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): NotificationTrigger? {
        if (reminder.isUnscheduled ||
            reminder.status == ReminderStatus.DONE ||
            reminder.status == ReminderStatus.DISMISSED
        ) {
            return null
        }
        if (reminder.status == ReminderStatus.SNOOZED && reminder.snoozedUntil != null) {
            val snoozeInstant = Instant.ofEpochMilli(reminder.snoozedUntil)
            if (snoozeInstant.isAfter(afterInstant)) {
                return NotificationTrigger(snoozeInstant, snoozeInstant, 0)
            }
        }

        val offsets = reminder.advanceOffsets.ifEmpty { listOf(0) }.distinct().sortedDescending()
        val maxOffsetDays = offsets.maxOrNull()?.coerceAtLeast(0) ?: 0
        var best: NotificationTrigger? = null

        for (k in 0 until MAX_ITERATIONS) {
            val occ = occurrenceAtIndex(reminder, k, zoneId) ?: break
            val occZoned = occ.atZone(zoneId)
            val earliestTriggerForOcc = occZoned.minusDays(maxOffsetDays.toLong()).toInstant()

            if (best != null && !earliestTriggerForOcc.isBefore(best.fireInstant)) {
                break
            }

            for (offsetDays in offsets) {
                val fireInstant = occZoned.minusDays(offsetDays.toLong()).toInstant()
                if (fireInstant.isAfter(afterInstant)) {
                    if (best == null || fireInstant.isBefore(best.fireInstant)) {
                        best = NotificationTrigger(fireInstant, occ, offsetDays)
                    }
                }
            }
        }
        return best
    }
}