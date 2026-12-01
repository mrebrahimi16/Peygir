package com.mrebrahimi.peygir.core

data class JalaliHoliday(
    val month: Int,
    val day: Int,
    val title: String
)

/**
 * Built-in fixed-date Jalali holidays only (no lunar/Hijri holidays).
 */
object JalaliHolidays {
    private val fixedHolidays = listOf(
        JalaliHoliday(1, 1, "عید نوروز"),
        JalaliHoliday(1, 2, "عید نوروز"),
        JalaliHoliday(1, 3, "عید نوروز"),
        JalaliHoliday(1, 4, "عید نوروز"),
        JalaliHoliday(1, 12, "روز جمهوری اسلامی"),
        JalaliHoliday(1, 13, "روز طبیعت"),
        JalaliHoliday(3, 14, "رحلت امام خمینی"),
        JalaliHoliday(3, 15, "قیام ۱۵ خرداد"),
        JalaliHoliday(11, 22, "پیروزی انقلاب اسلامی"),
        JalaliHoliday(12, 29, "روز ملی شدن صنعت نفت")
    )

    fun forDate(month: Int, day: Int): List<JalaliHoliday> {
        return fixedHolidays.filter { it.month == month && it.day == day }
    }

    fun forMonth(month: Int): List<JalaliHoliday> {
        return fixedHolidays.filter { it.month == month }
    }
}