package com.mrebrahimi.peygir

import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.core.JalaliHolidays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class JalaliDateTest {

    @Test
    fun knownReferenceDates() {
        assertEquals(LocalDate.of(2024, 3, 20), JalaliDate(1403, 1, 1).toLocalDate())
        assertEquals(JalaliDate(1403, 1, 1), JalaliDate.fromLocalDate(LocalDate.of(2024, 3, 20)))

        assertEquals(LocalDate.of(2025, 3, 21), JalaliDate(1404, 1, 1).toLocalDate())
        assertEquals(JalaliDate(1404, 1, 1), JalaliDate.fromLocalDate(LocalDate.of(2025, 3, 21)))
    }

    @Test
    fun leapYearEsfand30Cases() {
        assertTrue(JalaliDate.isLeapJalaliYear(1399))
        assertFalse(JalaliDate.isLeapJalaliYear(1400))
        assertFalse(JalaliDate.isLeapJalaliYear(1401))
        assertFalse(JalaliDate.isLeapJalaliYear(1402))
        assertTrue(JalaliDate.isLeapJalaliYear(1403))
        assertFalse(JalaliDate.isLeapJalaliYear(1404))

        assertEquals(LocalDate.of(2021, 3, 20), JalaliDate(1399, 12, 30).toLocalDate())
        assertEquals(LocalDate.of(2025, 3, 20), JalaliDate(1403, 12, 30).toLocalDate())
        assertEquals(JalaliDate(1403, 12, 30), JalaliDate.fromLocalDate(LocalDate.of(2025, 3, 20)))
    }

    @Test
    fun monthLengths() {
        for (jy in listOf(1402, 1403, 1404)) {
            for (m in 1..6) assertEquals(31, JalaliDate.monthLength(jy, m))
            for (m in 7..11) assertEquals(30, JalaliDate.monthLength(jy, m))
        }
        assertEquals(29, JalaliDate.monthLength(1402, 12))
        assertEquals(30, JalaliDate.monthLength(1403, 12))
        assertEquals(29, JalaliDate.monthLength(1404, 12))
    }

    @Test
    fun wideRangeRoundTrip1300To1500() {
        var cur = LocalDate.of(1921, 3, 21) // 1300/01/01
        val end = LocalDate.of(2122, 3, 20) // ~1500/12/29
        while (!cur.isAfter(end)) {
            val jalali = JalaliDate.fromLocalDate(cur)
            assertEquals("Round-trip failed for $cur -> $jalali", cur, jalali.toLocalDate())
            cur = cur.plusDays(1)
        }
    }

    @Test
    fun epochMillisRoundTrip() {
        val zone = ZoneId.of("Asia/Tehran")
        val j = JalaliDate(1403, 9, 15)
        val millis = j.toEpochMillis(timeOfDayMinutes = 9 * 60 + 30, zoneId = zone)
        assertEquals(j, JalaliDate.fromEpochMillis(millis, zone))
    }

    @Test
    fun fixedHolidaysPresent() {
        assertTrue(JalaliHolidays.forDate(1, 1).isNotEmpty())
        assertTrue(JalaliHolidays.forDate(11, 22).isNotEmpty())
        assertTrue(JalaliHolidays.forDate(5, 5).isEmpty())
    }
}