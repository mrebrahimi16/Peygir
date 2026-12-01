package com.mrebrahimi.peygir

import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.data.Reminder
import com.mrebrahimi.peygir.data.ReminderSource
import com.mrebrahimi.peygir.data.ReminderStatus
import com.mrebrahimi.peygir.data.ReminderType
import com.mrebrahimi.peygir.data.RepeatUnit
import com.mrebrahimi.peygir.reminder.NormalizedRepeat
import com.mrebrahimi.peygir.reminder.RecurrenceEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class RecurrenceEngineTest {

    private val tehran = ZoneId.of("Asia/Tehran")

    private fun makeReminder(
        jy: Int = 1403,
        jm: Int = 1,
        jd: Int = 1,
        timeMinutes: Int = 9 * 60,
        interval: Int = 1,
        unit: RepeatUnit = RepeatUnit.NONE,
        endEpoch: Long? = null,
        maxCount: Int? = null,
        offsets: List<Int> = listOf(0)
    ): Reminder {
        val anchor = JalaliDate(jy, jm, jd)
        return Reminder(
            id = 1L,
            type = ReminderType.EVENT,
            source = ReminderSource.MANUAL,
            title = "تست",
            anchorEpochMillis = anchor.toEpochMillis(timeMinutes, tehran),
            anchorJy = jy,
            anchorJm = jm,
            anchorJd = jd,
            timeOfDayMinutes = timeMinutes,
            repeatInterval = interval,
            repeatUnit = unit,
            endEpochMillis = endEpoch,
            maxCount = maxCount,
            advanceOffsets = offsets,
            status = ReminderStatus.PENDING
        )
    }

    @Test
    fun normalizationRules() {
        assertEquals(NormalizedRepeat(1, RepeatUnit.YEAR), RecurrenceEngine.normalizeRepeat(12, RepeatUnit.MONTH))
        assertEquals(NormalizedRepeat(2, RepeatUnit.YEAR), RecurrenceEngine.normalizeRepeat(24, RepeatUnit.MONTH))
        assertEquals(NormalizedRepeat(2, RepeatUnit.WEEK), RecurrenceEngine.normalizeRepeat(14, RepeatUnit.DAY))
        assertEquals(NormalizedRepeat(365, RepeatUnit.DAY), RecurrenceEngine.normalizeRepeat(365, RepeatUnit.DAY))
        assertEquals(NormalizedRepeat(4, RepeatUnit.WEEK), RecurrenceEngine.normalizeRepeat(4, RepeatUnit.WEEK))
        assertEquals(NormalizedRepeat(1, RepeatUnit.DAY), RecurrenceEngine.normalizeRepeat(0, RepeatUnit.DAY))
    }

    @Test
    fun monthlyClampingDoesNotDrift() {
        // 31 Shahrivar 1403 -> 30 Mehr 1403 -> 30 Aban 1403 -> ... -> 31 Farvardin 1404
        val r = makeReminder(jy = 1403, jm = 6, jd = 31, interval = 1, unit = RepeatUnit.MONTH)
        val occ0 = RecurrenceEngine.occurrenceAtIndex(r, 0, tehran)!!
        val occ1 = RecurrenceEngine.occurrenceAtIndex(r, 1, tehran)!!
        val occ7 = RecurrenceEngine.occurrenceAtIndex(r, 7, tehran)!! // Farvardin 1404

        assertEquals(JalaliDate(1403, 6, 31), JalaliDate.fromEpochMillis(occ0.toEpochMilli(), tehran))
        assertEquals(JalaliDate(1403, 7, 30), JalaliDate.fromEpochMillis(occ1.toEpochMilli(), tehran))
        assertEquals(JalaliDate(1404, 1, 31), JalaliDate.fromEpochMillis(occ7.toEpochMilli(), tehran))
    }

    @Test
    fun yearlyLeapEsfand30ClampingAndRecovery() {
        // 1403 is leap (30 Esfand), 1404 is non-leap (29 Esfand), 1408 is the next leap year (30 Esfand)
        val r = makeReminder(jy = 1403, jm = 12, jd = 30, interval = 1, unit = RepeatUnit.YEAR)
        val occ0 = RecurrenceEngine.occurrenceAtIndex(r, 0, tehran)!!
        val occ1 = RecurrenceEngine.occurrenceAtIndex(r, 1, tehran)!!
        val occ5 = RecurrenceEngine.occurrenceAtIndex(r, 5, tehran)!!

        assertEquals(JalaliDate(1403, 12, 30), JalaliDate.fromEpochMillis(occ0.toEpochMilli(), tehran))
        assertEquals(JalaliDate(1404, 12, 29), JalaliDate.fromEpochMillis(occ1.toEpochMilli(), tehran))
        assertEquals(JalaliDate(1408, 12, 30), JalaliDate.fromEpochMillis(occ5.toEpochMilli(), tehran))
    }

    @Test
    fun occurrencesBetweenAndMaxCount() {
        val r = makeReminder(jy = 1403, jm = 1, jd = 1, interval = 1, unit = RepeatUnit.WEEK, maxCount = 3)
        val from = Instant.ofEpochMilli(JalaliDate(1403, 1, 1).toEpochMillis(0, tehran))
        val to = Instant.ofEpochMilli(JalaliDate(1403, 2, 1).toEpochMillis(0, tehran))
        val list = RecurrenceEngine.occurrencesBetween(r, from, to, tehran)
        assertEquals(3, list.size)
        assertNull(RecurrenceEngine.occurrenceAtIndex(r, 3, tehran))
    }

    @Test
    fun advanceOffsetsSkipPastAndPickEarliest() {
        val r = makeReminder(jy = 1403, jm = 5, jd = 10, timeMinutes = 10 * 60, offsets = listOf(0, 1, 3))
        // After 1403/05/08 12:00 -> 3-day offset (05/07) is in the past, 1-day offset (05/09 10:00) is next
        val after = Instant.ofEpochMilli(JalaliDate(1403, 5, 8).toEpochMillis(12 * 60, tehran))
        val trigger = RecurrenceEngine.nextNotificationTrigger(r, after, tehran)!!
        assertEquals(1, trigger.offsetDays)
        assertEquals(JalaliDate(1403, 5, 9), JalaliDate.fromEpochMillis(trigger.fireInstant.toEpochMilli(), tehran))
    }
}