package com.mrebrahimi.peygir.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Pure-Kotlin Jalali (Shamsi) <-> Gregorian calendar converter using the jalaali-js breaks table.
 */
data class JalaliDate(
    val year: Int,
    val month: Int,
    val day: Int
) : Comparable<JalaliDate> {

    init {
        require(month in 1..12) { "Invalid Jalali month: $month" }
        val maxDay = monthLength(year, month)
        require(day in 1..maxDay) { "Invalid Jalali day $day for $year/$month (max $maxDay)" }
    }

    fun toLocalDate(): LocalDate {
        val g = d2g(j2d(year, month, day))
        return LocalDate.of(g.year, g.month, g.day)
    }

    fun toEpochMillis(
        timeOfDayMinutes: Int = 0,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val hour = (timeOfDayMinutes / 60).coerceIn(0, 23)
        val minute = (timeOfDayMinutes % 60).coerceIn(0, 59)
        return ZonedDateTime.of(toLocalDate(), LocalTime.of(hour, minute), zoneId)
            .toInstant()
            .toEpochMilli()
    }

    fun formatNumeric(persianDigits: Boolean = true): String {
        val raw = "%04d/%02d/%02d".format(year, month, day)
        return if (persianDigits) PersianText.toPersianDigits(raw) else raw
    }

    fun formatLong(persianDigits: Boolean = true): String {
        val raw = "$day ${monthName(month)} $year"
        return if (persianDigits) PersianText.toPersianDigits(raw) else raw
    }

    override fun compareTo(other: JalaliDate): Int =
        compareValuesBy(this, other, { it.year }, { it.month }, { it.day })

    companion object {
        private val BREAKS = intArrayOf(
            -61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181,
            1210, 1635, 2060, 2097, 2192, 2262, 2324, 2394, 2456, 3178
        )

        private val MONTH_NAMES = arrayOf(
            "فروردین", "اردیبهشت", "خرداد",
            "تیر", "مرداد", "شهریور",
            "مهر", "آبان", "آذر",
            "دی", "بهمن", "اسفند"
        )

        private data class JalCalResult(val leap: Int, val gy: Int, val march: Int)
        private data class GregorianYmd(val year: Int, val month: Int, val day: Int)

        fun fromLocalDate(date: LocalDate): JalaliDate {
            return d2j(g2d(date.year, date.monthValue, date.dayOfMonth))
        }

        fun fromEpochMillis(
            epochMillis: Long,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): JalaliDate {
            val localDate = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()
            return fromLocalDate(localDate)
        }

        fun today(zoneId: ZoneId = ZoneId.systemDefault()): JalaliDate {
            return fromLocalDate(LocalDate.now(zoneId))
        }

        fun isLeapJalaliYear(jy: Int): Boolean {
            return jalCal(jy, withoutLeap = false).leap == 0
        }

        fun monthLength(jy: Int, jm: Int): Int {
            return when (jm) {
                in 1..6 -> 31
                in 7..11 -> 30
                12 -> if (isLeapJalaliYear(jy)) 30 else 29
                else -> throw IllegalArgumentException("Invalid Jalali month: $jm")
            }
        }

        fun monthName(jm: Int): String {
            require(jm in 1..12) { "Invalid Jalali month: $jm" }
            return MONTH_NAMES[jm - 1]
        }

        private fun jalCal(jy: Int, withoutLeap: Boolean): JalCalResult {
            val gy = jy + 621
            var leapJ = -14
            var jp = BREAKS[0]
            var jump = 0

            require(jy >= jp && jy < BREAKS.last()) { "Jalali year out of supported range: $jy" }

            for (i in 1 until BREAKS.size) {
                val jm = BREAKS[i]
                jump = jm - jp
                if (jy < jm) break
                leapJ += (jump / 33) * 8 + ((jump % 33) / 4)
                jp = jm
            }

            var n = jy - jp
            leapJ += (n / 33) * 8 + (((n % 33) + 3) / 4)
            if ((jump % 33) == 4 && (jump - n) == 4) {
                leapJ += 1
            }

            val leapG = (gy / 4) - (((gy / 100 + 1) * 3) / 4) - 150
            val march = 20 + leapJ - leapG

            if (withoutLeap) {
                return JalCalResult(leap = 0, gy = gy, march = march)
            }

            if ((jump - n) < 6) {
                n = n - jump + ((jump + 4) / 33) * 33
            }
            var leap = ((((n + 1) % 33) - 1) % 4)
            if (leap == -1) {
                leap = 4
            }
            return JalCalResult(leap = leap, gy = gy, march = march)
        }

        private fun j2d(jy: Int, jm: Int, jd: Int): Int {
            val r = jalCal(jy, withoutLeap = true)
            return g2d(r.gy, 3, r.march) + (jm - 1) * 31 - (jm / 7) * (jm - 7) + jd - 1
        }

        private fun d2j(jdn: Int): JalaliDate {
            val gy = d2g(jdn).year
            var jy = gy - 621
            val r = jalCal(jy, withoutLeap = false)
            val jdn1f = g2d(gy, 3, r.march)
            var k = jdn - jdn1f
            if (k >= 0) {
                if (k <= 185) {
                    val jm = 1 + (k / 31)
                    val jd = (k % 31) + 1
                    return JalaliDate(jy, jm, jd)
                } else {
                    k -= 186
                }
            } else {
                jy -= 1
                k += 179
                if (r.leap == 1) k += 1
            }
            val jm = 7 + (k / 30)
            val jd = (k % 30) + 1
            return JalaliDate(jy, jm, jd)
        }

        private fun g2d(gy: Int, gm: Int, gd: Int): Int {
            var d = ((gy + ((gm - 8) / 6) + 100100) * 1461) / 4 +
                ((153 * ((gm + 9) % 12) + 2) / 5) + gd - 34840408
            d = d - ((((gy + 100100 + ((gm - 8) / 6)) / 100) * 3) / 4) + 752
            return d
        }

        private fun d2g(jdn: Int): GregorianYmd {
            var j = 4 * jdn + 139361631
            j += ((((4 * jdn + 183187720) / 146097) * 3) / 4) * 4 - 3908
            val i = ((j % 1461) / 4) * 5 + 308
            val gd = ((i % 153) / 5) + 1
            val gm = ((i / 153) % 12) + 1
            val gy = (j / 1461) - 100100 + ((8 - gm) / 6)
            return GregorianYmd(gy, gm, gd)
        }
    }
}