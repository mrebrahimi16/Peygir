package com.mrebrahimi.peygir

import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.data.MajorTag
import com.mrebrahimi.peygir.data.Purchase
import com.mrebrahimi.peygir.data.Subtag
import com.mrebrahimi.peygir.reports.DateRangePreset
import com.mrebrahimi.peygir.reports.ReportCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReportCalculatorTest {

    private fun purchase(
        id: Long,
        majorId: Long,
        subId: Long,
        rial: Long,
        jy: Int,
        jm: Int,
        jd: Int
    ) = Purchase(
        id = id,
        itemName = "کالا$id",
        itemKey = "کالا$id",
        majorTagId = majorId,
        subtagId = subId,
        quantity = 1.0,
        unit = "عدد",
        totalPriceRial = rial,
        epochMillis = JalaliDate(jy, jm, jd).toEpochMillis(),
        jy = jy,
        jm = jm,
        jd = jd
    )

    @Test
    fun resolveSeasonAndLastMonth() {
        val today = JalaliDate(1405, 1, 15)
        val (fromLast, toLast) = ReportCalculator.resolveRange(DateRangePreset.LAST_MONTH, today)
        assertEquals(JalaliDate(1404, 12, 1), fromLast)
        assertEquals(JalaliDate(1404, 12, 29), toLast)

        val (fromSeason, toSeason) = ReportCalculator.resolveRange(DateRangePreset.THIS_SEASON, JalaliDate(1405, 5, 10))
        assertEquals(JalaliDate(1405, 4, 1), fromSeason)
        assertEquals(JalaliDate(1405, 6, 31), toSeason)
    }

    @Test
    fun majorAndSubtagAggregation() {
        val majors = listOf(MajorTag(1, "خوراکی"), MajorTag(2, "بهداشتی"))
        val subs = listOf(Subtag(10, 1, "لبنیات"), Subtag(11, 1, "غلات"), Subtag(20, 2, "شوینده"))
        val list = listOf(
            purchase(1, 1, 10, 300_000L, 1405, 9, 1),
            purchase(2, 1, 11, 500_000L, 1405, 9, 2),
            purchase(3, 2, 20, 200_000L, 1405, 9, 3)
        )

        val byMajor = ReportCalculator.aggregateByMajorTag(list, majors)
        assertEquals(2, byMajor.size)
        assertEquals("خوراکی", byMajor[0].label)
        assertEquals(800_000L, byMajor[0].totalRial)
        assertEquals(80f, byMajor[0].percent, 0.1f)

        val bySub = ReportCalculator.aggregateBySubtag(list, 1L, subs)
        assertEquals(2, bySub.size)
        assertEquals("غلات", bySub[0].label)
        assertEquals(500_000L, bySub[0].totalRial)
    }

    @Test
    fun monthlyTrendAndPercentDelta() {
        val list = listOf(
            purchase(1, 1, 10, 1_000_000L, 1404, 9, 5),
            purchase(2, 1, 10, 1_200_000L, 1405, 9, 5)
        )
        val trend = ReportCalculator.monthlyTrend(list, 1405, 9, 6)
        assertEquals(6, trend.size)
        assertEquals(1_200_000L, trend.last().currentRial)
        assertEquals(1_000_000L, trend.last().lastYearRial)
        assertEquals(20, ReportCalculator.percentDelta(1_200_000L, 1_000_000L))
        assertNull(ReportCalculator.percentDelta(500L, 0L))
    }
}