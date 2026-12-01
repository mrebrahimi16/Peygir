package com.mrebrahimi.peygir.reports

import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.data.MajorTag
import com.mrebrahimi.peygir.data.Purchase
import com.mrebrahimi.peygir.data.Subtag

enum class DateRangePreset {
    THIS_MONTH,
    LAST_MONTH,
    THIS_SEASON,
    THIS_YEAR,
    CUSTOM
}

data class TagSlice(
    val id: Long,
    val label: String,
    val totalRial: Long,
    val percent: Float,
    val color: Int
)

data class MonthTrendBar(
    val jy: Int,
    val jm: Int,
    val label: String,
    val currentRial: Long,
    val lastYearRial: Long
)

object ReportCalculator {

    val PALETTE = intArrayOf(
        0xFF135B57.toInt(),
        0xFFF59E0B.toInt(),
        0xFF3B82F6.toInt(),
        0xFF10B981.toInt(),
        0xFF8B5CF6.toInt(),
        0xFFEF4444.toInt(),
        0xFFEC4899.toInt(),
        0xFF64748B.toInt()
    )

    fun resolveRange(preset: DateRangePreset, today: JalaliDate): Pair<JalaliDate, JalaliDate> {
        return when (preset) {
            DateRangePreset.THIS_MONTH -> {
                val len = JalaliDate.monthLength(today.year, today.month)
                JalaliDate(today.year, today.month, 1) to JalaliDate(today.year, today.month, len)
            }
            DateRangePreset.LAST_MONTH -> {
                val total = (today.year * 12 + (today.month - 1)) - 1
                val y = total / 12
                val m = (total % 12) + 1
                val len = JalaliDate.monthLength(y, m)
                JalaliDate(y, m, 1) to JalaliDate(y, m, len)
            }
            DateRangePreset.THIS_SEASON -> {
                val startMonth = ((today.month - 1) / 3) * 3 + 1
                val endMonth = startMonth + 2
                val endLen = JalaliDate.monthLength(today.year, endMonth)
                JalaliDate(today.year, startMonth, 1) to JalaliDate(today.year, endMonth, endLen)
            }
            DateRangePreset.THIS_YEAR, DateRangePreset.CUSTOM -> {
                val endLen = JalaliDate.monthLength(today.year, 12)
                JalaliDate(today.year, 1, 1) to JalaliDate(today.year, 12, endLen)
            }
        }
    }

    fun filterByJalaliRange(
        purchases: List<Purchase>,
        from: JalaliDate,
        to: JalaliDate
    ): List<Purchase> {
        return purchases.filter { p ->
            val d = JalaliDate(p.jy, p.jm, p.jd)
            d >= from && d <= to
        }
    }

    fun sumMonth(purchases: List<Purchase>, jy: Int, jm: Int): Long {
        var total = 0L
        for (p in purchases) {
            if (p.jy == jy && p.jm == jm) {
                total += p.totalPriceRial
            }
        }
        return total
    }

    fun previousJalaliMonth(jy: Int, jm: Int): Pair<Int, Int> {
        val total = (jy * 12 + (jm - 1)) - 1
        return (total / 12) to ((total % 12) + 1)
    }

    fun percentDelta(current: Long, previous: Long): Int? {
        if (previous <= 0L) return null
        return (((current - previous) * 100L) / previous).toInt()
    }

    fun aggregateByMajorTag(
        purchases: List<Purchase>,
        majorTags: List<MajorTag>
    ): List<TagSlice> {
        val totalAll = purchases.sumOf { it.totalPriceRial }
        if (totalAll <= 0L) return emptyList()
        val nameById = majorTags.associate { it.id to it.name }
        val grouped = purchases.groupBy { it.majorTagId }
            .map { (id, list) -> id to list.sumOf { it.totalPriceRial } }
            .filter { it.second > 0L }
            .sortedByDescending { it.second }

        return grouped.mapIndexed { idx, (id, sum) ->
            TagSlice(
                id = id,
                label = nameById[id] ?: "—",
                totalRial = sum,
                percent = (sum.toFloat() / totalAll.toFloat()) * 100f,
                color = PALETTE[idx % PALETTE.size]
            )
        }
    }

    fun aggregateBySubtag(
        purchases: List<Purchase>,
        majorTagId: Long,
        subtags: List<Subtag>
    ): List<TagSlice> {
        val scoped = purchases.filter { it.majorTagId == majorTagId }
        val totalAll = scoped.sumOf { it.totalPriceRial }
        if (totalAll <= 0L) return emptyList()
        val nameById = subtags.associate { it.id to it.name }
        val grouped = scoped.groupBy { it.subtagId }
            .map { (id, list) -> id to list.sumOf { it.totalPriceRial } }
            .filter { it.second > 0L }
            .sortedByDescending { it.second }

        return grouped.mapIndexed { idx, (id, sum) ->
            TagSlice(
                id = id,
                label = nameById[id] ?: "—",
                totalRial = sum,
                percent = (sum.toFloat() / totalAll.toFloat()) * 100f,
                color = PALETTE[idx % PALETTE.size]
            )
        }
    }

    fun monthlyTrend(
        purchases: List<Purchase>,
        endYear: Int,
        endMonth: Int,
        monthsCount: Int = 6
    ): List<MonthTrendBar> {
        val endTotal = endYear * 12 + (endMonth - 1)
        val result = ArrayList<MonthTrendBar>(monthsCount)
        for (i in (monthsCount - 1) downTo 0) {
            val total = endTotal - i
            val jy = total / 12
            val jm = (total % 12) + 1
            result.add(
                MonthTrendBar(
                    jy = jy,
                    jm = jm,
                    label = JalaliDate.monthName(jm).take(3),
                    currentRial = sumMonth(purchases, jy, jm),
                    lastYearRial = sumMonth(purchases, jy - 1, jm)
                )
            )
        }
        return result
    }
}