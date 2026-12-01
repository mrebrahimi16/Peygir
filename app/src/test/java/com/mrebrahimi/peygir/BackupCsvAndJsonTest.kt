package com.mrebrahimi.peygir

import com.mrebrahimi.peygir.backup.BackupBundle
import com.mrebrahimi.peygir.backup.BackupManager
import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.data.MajorTag
import com.mrebrahimi.peygir.data.Purchase
import com.mrebrahimi.peygir.data.Reminder
import com.mrebrahimi.peygir.data.ReminderSource
import com.mrebrahimi.peygir.data.ReminderStatus
import com.mrebrahimi.peygir.data.ReminderType
import com.mrebrahimi.peygir.data.RepeatUnit
import com.mrebrahimi.peygir.data.Subtag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class BackupCsvAndJsonTest {

    @Test
    fun csvIncludesUtf8BomAndEscapesCommas() {
        val major = MajorTag(1L, "خوراکی", 0)
        val sub = Subtag(2L, 1L, "غلات", 0)
        val purchase = Purchase(
            id = 1L,
            itemName = "برنج, ممتاز",
            itemKey = "برنج, ممتاز",
            majorTagId = 1L,
            subtagId = 2L,
            quantity = 5.0,
            unit = "کیلوگرم",
            totalPriceRial = 2_500_000L,
            epochMillis = JalaliDate(1405, 9, 10).toEpochMillis(),
            jy = 1405,
            jm = 9,
            jd = 10,
            note = "تست \"نقل‌قول\""
        )
        val bytes = BackupManager.buildCsvBytes(
            purchases = listOf(purchase),
            majors = mapOf(1L to major),
            subs = mapOf(2L to sub)
        )
        assertEquals(0xEF.toByte(), bytes[0])
        assertEquals(0xBB.toByte(), bytes[1])
        assertEquals(0xBF.toByte(), bytes[2])

        val text = String(bytes, 3, bytes.size - 3, StandardCharsets.UTF_8)
        assertTrue(text.contains("\"برنج، ممتاز\""))
        assertTrue(text.contains("\"تست \"\"نقل‌قول\"\"\""))
    }

    @Test
    fun jsonBackupRoundTrip() {
        val bundle = BackupBundle(
            majorTags = listOf(MajorTag(1L, "خوراکی", 0)),
            subtags = listOf(Subtag(2L, 1L, "غلات", 0)),
            purchases = listOf(
                Purchase(1L, "برنج", "برنج", 1L, 2L, 5.0, "کیلوگرم", 2_500_000L, 1000L, 1405, 9, 10, "")
            ),
            reminders = listOf(
                Reminder(
                    id = 3L,
                    type = ReminderType.EVENT,
                    source = ReminderSource.MANUAL,
                    title = "تولد",
                    anchorEpochMillis = 2000L,
                    anchorJy = 1405,
                    anchorJm = 9,
                    anchorJd = 20,
                    timeOfDayMinutes = 540,
                    repeatInterval = 1,
                    repeatUnit = RepeatUnit.YEAR,
                    advanceOffsets = listOf(0, 3),
                    status = ReminderStatus.PENDING
                )
            )
        )
        val json = BackupManager.toJsonString(bundle)
        val parsed = BackupManager.parseBackupJson(json)
        assertEquals(bundle, parsed)
    }
}