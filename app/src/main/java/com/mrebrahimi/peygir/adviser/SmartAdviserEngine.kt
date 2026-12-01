package com.mrebrahimi.peygir.adviser

import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.core.PersianText
import com.mrebrahimi.peygir.data.Purchase
import com.mrebrahimi.peygir.data.Reminder
import com.mrebrahimi.peygir.data.ReminderStatus
import java.time.temporal.ChronoUnit
import kotlin.math.abs

enum class SuggestionKind {
    CADENCE,
    SEASONAL
}

data class AdviserSuggestion(
    val itemKey: String,
    val itemName: String,
    val majorTagId: Long,
    val subtagId: Long,
    val reasonText: String,
    val suggestedDate: JalaliDate,
    val kind: SuggestionKind
)

object SmartAdviserEngine {

    fun generateSuggestions(
        purchases: List<Purchase>,
        reminders: List<Reminder>,
        today: JalaliDate,
        dismissedKeys: Set<String>,
        snoozedUntilMap: Map<String, Long>,
        nowMillis: Long,
        maxCount: Int = 3
    ): List<AdviserSuggestion> {
        if (purchases.isEmpty() || maxCount <= 0) return emptyList()

        val activeReminderKeys = reminders
            .filter { it.status == ReminderStatus.PENDING || it.status == ReminderStatus.SNOOZED }
            .map { PersianText.normalizeItemKey(it.title) }
            .toSet()

        fun isBlocked(key: String): Boolean {
            if (key.isBlank()) return true
            if (dismissedKeys.contains(key)) return true
            if (activeReminderKeys.contains(key)) return true
            val snoozedUntil = snoozedUntilMap[key] ?: 0L
            return snoozedUntil > nowMillis
        }

        val todayLocal = today.toLocalDate()
        val results = mutableListOf<AdviserSuggestion>()
        val seenKeys = HashSet<String>()

        // 1. Cadence rule: >= 3 purchases with stable median interval (low spread)
        val byKey = purchases.groupBy { it.itemKey }
        for ((key, group) in byKey) {
            if (results.size >= maxCount) break
            if (isBlocked(key) || group.size < 3) continue

            val sorted = group.sortedBy { it.epochMillis }
            val gaps = mutableListOf<Long>()
            for (i in 1 until sorted.size) {
                val dPrev = JalaliDate(sorted[i - 1].jy, sorted[i - 1].jm, sorted[i - 1].jd).toLocalDate()
                val dCurr = JalaliDate(sorted[i].jy, sorted[i].jm, sorted[i].jd).toLocalDate()
                val days = ChronoUnit.DAYS.between(dPrev, dCurr)
                if (days >= 3L) gaps.add(days)
            }
            if (gaps.size < 2) continue

            val medianGap = median(gaps)
            val mad = median(gaps.map { abs(it - medianGap) })
            val maxAllowedMad = maxOf(5.0, medianGap * 0.30)
            if (mad > maxAllowedMad) continue

            val lastPurchase = sorted.last()
            val lastLocal = JalaliDate(lastPurchase.jy, lastPurchase.jm, lastPurchase.jd).toLocalDate()
            val expectedNext = lastLocal.plusDays(medianGap.toLong())
            val leadDays = minOf(3L, maxOf(1L, medianGap / 5L))
            val windowStart = expectedNext.minusDays(leadDays + 2L)
            val windowEnd = expectedNext.plusDays(7L)

            if (!todayLocal.isBefore(windowStart) && !todayLocal.isAfter(windowEnd)) {
                val suggestedLocal = if (expectedNext.isAfter(todayLocal)) expectedNext.minusDays(leadDays) else todayLocal
                val suggestedJalali = JalaliDate.fromLocalDate(
                    if (suggestedLocal.isBefore(todayLocal)) todayLocal else suggestedLocal
                )
                val daysText = PersianText.toPersianDigits(medianGap.toString())
                results.add(
                    AdviserSuggestion(
                        itemKey = key,
                        itemName = lastPurchase.itemName,
                        majorTagId = lastPurchase.majorTagId,
                        subtagId = lastPurchase.subtagId,
                        reasonText = "خرید دوره‌ای: هر ~$daysText روز",
                        suggestedDate = suggestedJalali,
                        kind = SuggestionKind.CADENCE
                    )
                )
                seenKeys.add(key)
            }
        }

        // 2. Seasonal / YoY rule: bought in same Jalali month last year, not yet bought this year
        if (results.size < maxCount) {
            val boughtThisYearKeys = purchases
                .filter { it.jy == today.year }
                .map { it.itemKey }
                .toSet()

            val lastYearSameMonth = purchases
                .filter { it.jy == today.year - 1 && it.jm == today.month }
                .sortedByDescending { it.epochMillis }

            for (p in lastYearSameMonth) {
                if (results.size >= maxCount) break
                if (seenKeys.contains(p.itemKey) || isBlocked(p.itemKey)) continue
                if (boughtThisYearKeys.contains(p.itemKey)) continue

                results.add(
                    AdviserSuggestion(
                        itemKey = p.itemKey,
                        itemName = p.itemName,
                        majorTagId = p.majorTagId,
                        subtagId = p.subtagId,
                        reasonText = "فصلی: خریداری‌شده در ${JalaliDate.monthName(today.month)} پارسال",
                        suggestedDate = today,
                        kind = SuggestionKind.SEASONAL
                    )
                )
                seenKeys.add(p.itemKey)
            }
        }

        return results
    }

    private fun median(values: List<Long>): Long {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[mid]
        } else {
            (sorted[mid - 1] + sorted[mid]) / 2L
        }
    }
}