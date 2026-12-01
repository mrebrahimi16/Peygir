package com.mrebrahimi.peygir

import com.mrebrahimi.peygir.adviser.SmartAdviserEngine
import com.mrebrahimi.peygir.adviser.SuggestionKind
import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.core.PersianText
import com.mrebrahimi.peygir.data.Purchase
import com.mrebrahimi.peygir.data.Reminder
import com.mrebrahimi.peygir.data.ReminderSource
import com.mrebrahimi.peygir.data.ReminderStatus
import com.mrebrahimi.peygir.data.ReminderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartAdviserEngineTest {

    private fun purchase(id: Long, name: String, jy: Int, jm: Int, jd: Int): Purchase {
        val d = JalaliDate(jy, jm, jd)
        return Purchase(
            id = id,
            itemName = name,
            itemKey = PersianText.normalizeItemKey(name),
            majorTagId = 1L,
            subtagId = 1L,
            quantity = 1.0,
            unit = "کیلوگرم",
            totalPriceRial = 500_000L,
            epochMillis = d.toEpochMillis(),
            jy = jy,
            jm = jm,
            jd = jd
        )
    }

    @Test
    fun cadenceSuggestsStableMonthlyItemAndSkipsErratic() {
        val purchases = listOf(
            purchase(1, "برنج", 1405, 6, 1),
            purchase(2, "برنج", 1405, 7, 1),
            purchase(3, "برنج", 1405, 8, 1),
            // Erratic item (gaps: 5 days, 60 days)
            purchase(4, "قهوه", 1405, 6, 1),
            purchase(5, "قهوه", 1405, 6, 6),
            purchase(6, "قهوه", 1405, 8, 5)
        )
        val today = JalaliDate(1405, 8, 28) // 3 days before 1405/09/01
        val suggestions = SmartAdviserEngine.generateSuggestions(
            purchases = purchases,
            reminders = emptyList(),
            today = today,
            dismissedKeys = emptySet(),
            snoozedUntilMap = emptyMap(),
            nowMillis = today.toEpochMillis()
        )
        assertEquals(1, suggestions.size)
        assertEquals("برنج", suggestions[0].itemName)
        assertEquals(SuggestionKind.CADENCE, suggestions[0].kind)
    }

    @Test
    fun seasonalSuggestsLastYearSameMonthUnlessAlreadyBoughtOrDismissed() {
        val purchases = listOf(
            purchase(1, "کاپشن", 1404, 9, 10),
            purchase(2, "بخاری", 1404, 9, 12),
            purchase(3, "بخاری", 1405, 8, 20) // already bought in 1405
        )
        val today = JalaliDate(1405, 9, 5)
        val suggestions = SmartAdviserEngine.generateSuggestions(
            purchases = purchases,
            reminders = emptyList(),
            today = today,
            dismissedKeys = emptySet(),
            snoozedUntilMap = emptyMap(),
            nowMillis = today.toEpochMillis()
        )
        assertEquals(1, suggestions.size)
        assertEquals("کاپشن", suggestions[0].itemName)
        assertEquals(SuggestionKind.SEASONAL, suggestions[0].kind)

        // Dismissed key should not appear
        val afterDismiss = SmartAdviserEngine.generateSuggestions(
            purchases = purchases,
            reminders = emptyList(),
            today = today,
            dismissedKeys = setOf("کاپشن"),
            snoozedUntilMap = emptyMap(),
            nowMillis = today.toEpochMillis()
        )
        assertTrue(afterDismiss.isEmpty())
    }

    @Test
    fun skipsActiveReminderAndSnoozed() {
        val purchases = listOf(
            purchase(1, "کاپشن", 1404, 9, 10),
            purchase(2, "چکمه", 1404, 9, 15)
        )
        val today = JalaliDate(1405, 9, 5)
        val now = today.toEpochMillis()
        val activeReminder = Reminder(
            id = 10L,
            type = ReminderType.SHOPPING,
            source = ReminderSource.MANUAL,
            title = "کاپشن",
            anchorEpochMillis = now,
            anchorJy = today.year,
            anchorJm = today.month,
            anchorJd = today.day,
            timeOfDayMinutes = 9 * 60,
            status = ReminderStatus.PENDING
        )
        val suggestions = SmartAdviserEngine.generateSuggestions(
            purchases = purchases,
            reminders = listOf(activeReminder),
            today = today,
            dismissedKeys = emptySet(),
            snoozedUntilMap = mapOf("چکمه" to (now + 86_400_000L)),
            nowMillis = now
        )
        assertTrue(suggestions.isEmpty())
    }
}