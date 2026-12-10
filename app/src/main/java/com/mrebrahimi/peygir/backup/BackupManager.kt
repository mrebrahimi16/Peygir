package com.mrebrahimi.peygir.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.mrebrahimi.peygir.core.JalaliDate
import com.mrebrahimi.peygir.data.DayCounter
import com.mrebrahimi.peygir.data.DayCounterLog
import com.mrebrahimi.peygir.data.DayLog
import com.mrebrahimi.peygir.data.MajorTag
import com.mrebrahimi.peygir.data.NoteEntry
import com.mrebrahimi.peygir.data.ShoppingTrip
import com.mrebrahimi.peygir.data.PeygirDatabase
import com.mrebrahimi.peygir.data.Purchase
import com.mrebrahimi.peygir.data.Reminder
import com.mrebrahimi.peygir.data.ReminderActionLog
import com.mrebrahimi.peygir.data.ReminderActionType
import com.mrebrahimi.peygir.data.ReminderSource
import com.mrebrahimi.peygir.data.ReminderStatus
import com.mrebrahimi.peygir.data.ReminderType
import com.mrebrahimi.peygir.data.RepeatUnit
import com.mrebrahimi.peygir.data.Subtag
import com.mrebrahimi.peygir.reminder.AlarmScheduler
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets

data class BackupBundle(
    val majorTags: List<MajorTag>,
    val subtags: List<Subtag>,
    val purchases: List<Purchase>,
    val reminders: List<Reminder>,
    val dayLogs: List<DayLog> = emptyList(),
    val notes: List<NoteEntry> = emptyList(),
    val shoppingTrips: List<ShoppingTrip> = emptyList(),
    val reminderLogs: List<ReminderActionLog> = emptyList(),
    val dayCounters: List<DayCounter> = emptyList(),
    val dayCounterLogs: List<DayCounterLog> = emptyList()
)

object BackupManager {

    private val SQLITE_HEADER = "SQLite format 3\u0000".toByteArray(StandardCharsets.US_ASCII)

    suspend fun exportDatabase(context: Context, uri: Uri) {
        val db = PeygirDatabase.getInstance(context)
        db.checkpointWal()
        PeygirDatabase.closeAndReset()

        val dbFile = context.getDatabasePath(PeygirDatabase.DB_NAME)
        try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                dbFile.inputStream().use { input ->
                    input.copyTo(out)
                }
            } ?: error("Unable to open output stream")
        } finally {
            PeygirDatabase.getInstance(context)
        }
    }

    suspend fun restoreDatabase(context: Context, uri: Uri) {
        val tempFile = File.createTempFile("restore_", ".db", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { out -> input.copyTo(out) }
            } ?: error("Unable to open input stream")

            val header = ByteArray(16)
            val read = tempFile.inputStream().use { it.read(header) }
            require(read == 16 && header.contentEquals(SQLITE_HEADER)) {
                "Invalid SQLite database file"
            }

            PeygirDatabase.closeAndReset()
            val dbFile = context.getDatabasePath(PeygirDatabase.DB_NAME)
            dbFile.parentFile?.mkdirs()
            File(dbFile.path + "-wal").delete()
            File(dbFile.path + "-shm").delete()
            tempFile.copyTo(dbFile, overwrite = true)

            PeygirDatabase.getInstance(context)
            AlarmScheduler.rescheduleAll(context)
        } finally {
            tempFile.delete()
        }
    }

    suspend fun exportEncrypted(context: Context, uri: Uri, password: String) {
        val db = PeygirDatabase.getInstance(context)
        val bundle = BackupBundle(
            majorTags = db.tagDao().getAllMajorTags(),
            subtags = db.tagDao().getAllSubtags(),
            purchases = db.purchaseDao().getAllOrdered(),
            reminders = db.reminderDao().getAll(),
            dayLogs = db.dayLogDao().getAll(),
            notes = db.noteDao().getAll(),
            shoppingTrips = db.shoppingTripDao().getAll(),
            reminderLogs = db.reminderLogDao().getAll(),
            dayCounters = db.dayCounterDao().getAll(),
            dayCounterLogs = db.dayCounterDao().getAllLogs()
        )
        val encrypted = BackupCrypto.encryptText(toJsonString(bundle), password)
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(encrypted)
        } ?: error("Unable to open output stream")
    }

    suspend fun importEncrypted(context: Context, uri: Uri, password: String) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            input.readBytes()
        } ?: error("Unable to open input stream")

        val json = BackupCrypto.decryptText(bytes, password)
        val bundle = parseBackupJson(json)
        val db = PeygirDatabase.getInstance(context)
        db.withTransaction {
            db.clearAllTables()
            bundle.majorTags.forEach { db.tagDao().insertMajorTag(it) }
            bundle.subtags.forEach { db.tagDao().insertSubtag(it) }
            bundle.purchases.forEach { db.purchaseDao().insert(it) }
            bundle.reminders.forEach { db.reminderDao().insert(it) }
            bundle.dayLogs.forEach { db.dayLogDao().insert(it) }
            bundle.notes.forEach { db.noteDao().insert(it) }
            bundle.shoppingTrips.forEach { db.shoppingTripDao().insert(it) }
            bundle.reminderLogs.forEach { db.reminderLogDao().insert(it) }
            bundle.dayCounters.forEach { db.dayCounterDao().insert(it) }
            bundle.dayCounterLogs.forEach { db.dayCounterDao().insertLog(it) }
        }
        AlarmScheduler.rescheduleAll(context)
    }

    suspend fun exportJson(context: Context, uri: Uri) {
        val db = PeygirDatabase.getInstance(context)
        val bundle = BackupBundle(
            majorTags = db.tagDao().getAllMajorTags(),
            subtags = db.tagDao().getAllSubtags(),
            purchases = db.purchaseDao().getAllOrdered(),
            reminders = db.reminderDao().getAll(),
            dayLogs = db.dayLogDao().getAll(),
            notes = db.noteDao().getAll(),
            shoppingTrips = db.shoppingTripDao().getAll(),
            reminderLogs = db.reminderLogDao().getAll(),
            dayCounters = db.dayCounterDao().getAll(),
            dayCounterLogs = db.dayCounterDao().getAllLogs()
        )
        val json = toJsonString(bundle)
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(json.toByteArray(StandardCharsets.UTF_8))
        } ?: error("Unable to open output stream")
    }

    suspend fun importJson(context: Context, uri: Uri) {
        val raw = context.contentResolver.openInputStream(uri)?.use { input ->
            input.bufferedReader(StandardCharsets.UTF_8).readText()
        } ?: error("Unable to open input stream")

        val bundle = parseBackupJson(raw)
        val db = PeygirDatabase.getInstance(context)
        db.withTransaction {
            db.clearAllTables()
            bundle.majorTags.forEach { db.tagDao().insertMajorTag(it) }
            bundle.subtags.forEach { db.tagDao().insertSubtag(it) }
            bundle.purchases.forEach { db.purchaseDao().insert(it) }
            bundle.reminders.forEach { db.reminderDao().insert(it) }
            bundle.dayLogs.forEach { db.dayLogDao().insert(it) }
            bundle.notes.forEach { db.noteDao().insert(it) }
            bundle.shoppingTrips.forEach { db.shoppingTripDao().insert(it) }
            bundle.reminderLogs.forEach { db.reminderLogDao().insert(it) }
            bundle.dayCounters.forEach { db.dayCounterDao().insert(it) }
            bundle.dayCounterLogs.forEach { db.dayCounterDao().insertLog(it) }
        }
        AlarmScheduler.rescheduleAll(context)
    }

    suspend fun exportPurchasesCsv(context: Context, uri: Uri) {
        val db = PeygirDatabase.getInstance(context)
        val purchases = db.purchaseDao().getAllOrdered()
        val majors = db.tagDao().getAllMajorTags().associateBy { it.id }
        val subs = db.tagDao().getAllSubtags().associateBy { it.id }
        val bytes = buildCsvBytes(purchases, majors, subs)
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(bytes)
        } ?: error("Unable to open output stream")
    }

    fun buildCsvBytes(
        purchases: List<Purchase>,
        majors: Map<Long, MajorTag>,
        subs: Map<Long, Subtag>
    ): ByteArray {
        val sb = StringBuilder()
        sb.appendLine("تاریخ شمسی,نام کالا,دسته اصلی,زیردسته,تعداد,واحد,مبلغ (ریال),یادداشت")
        for (p in purchases) {
            val jDate = JalaliDate(p.jy, p.jm, p.jd).formatNumeric(persianDigits = false)
            val majorName = majors[p.majorTagId]?.name ?: ""
            val subName = subs[p.subtagId]?.name ?: ""
            val row = listOf(
                jDate,
                p.itemName,
                majorName,
                subName,
                p.quantity.toString().removeSuffix(".0"),
                p.unit,
                p.totalPriceRial.toString(),
                p.note
            ).joinToString(",") { escapeCsv(it) }
            sb.appendLine(row)
        }
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        return bom + sb.toString().toByteArray(StandardCharsets.UTF_8)
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        if (!needsQuotes) return value
        return "\"" + value.replace("\"", "\"\"") + "\""
    }

    fun toJsonString(bundle: BackupBundle): String {
        val root = JSONObject()
        root.put("version", 1)

        val majorsArr = JSONArray()
        for (m in bundle.majorTags) {
            majorsArr.put(JSONObject().apply {
                put("id", m.id)
                put("name", m.name)
                put("sortOrder", m.sortOrder)
            })
        }
        root.put("majorTags", majorsArr)

        val subsArr = JSONArray()
        for (s in bundle.subtags) {
            subsArr.put(JSONObject().apply {
                put("id", s.id)
                put("majorId", s.majorId)
                put("name", s.name)
                put("sortOrder", s.sortOrder)
            })
        }
        root.put("subtags", subsArr)

        val purchasesArr = JSONArray()
        for (p in bundle.purchases) {
            purchasesArr.put(JSONObject().apply {
                put("id", p.id)
                put("itemName", p.itemName)
                put("itemKey", p.itemKey)
                put("majorTagId", p.majorTagId)
                put("subtagId", p.subtagId)
                put("quantity", p.quantity)
                put("unit", p.unit)
                put("totalPriceRial", p.totalPriceRial)
                put("epochMillis", p.epochMillis)
                put("jy", p.jy)
                put("jm", p.jm)
                put("jd", p.jd)
                put("note", p.note)
                if (p.tripId != null) put("tripId", p.tripId)
                put("itemStatus", p.itemStatus)
                put("wasPlanned", p.wasPlanned)
                put("tags", p.tags)
            })
        }
        root.put("purchases", purchasesArr)

        val remindersArr = JSONArray()
        for (r in bundle.reminders) {
            remindersArr.put(JSONObject().apply {
                put("id", r.id)
                put("type", r.type.name)
                put("source", r.source.name)
                put("title", r.title)
                if (r.majorTagId != null) put("majorTagId", r.majorTagId)
                if (r.subtagId != null) put("subtagId", r.subtagId)
                put("anchorEpochMillis", r.anchorEpochMillis)
                put("anchorJy", r.anchorJy)
                put("anchorJm", r.anchorJm)
                put("anchorJd", r.anchorJd)
                put("timeOfDayMinutes", r.timeOfDayMinutes)
                put("repeatInterval", r.repeatInterval)
                put("repeatUnit", r.repeatUnit.name)
                if (r.endEpochMillis != null) put("endEpochMillis", r.endEpochMillis)
                if (r.maxCount != null) put("maxCount", r.maxCount)
                put("advanceOffsets", JSONArray(r.advanceOffsets))
                put("status", r.status.name)
                if (r.snoozedUntil != null) put("snoozedUntil", r.snoozedUntil)
                if (r.lastFiredEpochMillis != null) put("lastFiredEpochMillis", r.lastFiredEpochMillis)
                put("note", r.note)
            })
        }
        root.put("reminders", remindersArr)

        val logsArr = JSONArray()
        for (l in bundle.dayLogs) {
            logsArr.put(JSONObject().apply {
                put("id", l.id)
                put("title", l.title)
                put("note", l.note)
                put("epochMillis", l.epochMillis)
                put("jy", l.jy)
                put("jm", l.jm)
                put("jd", l.jd)
            })
        }
        root.put("dayLogs", logsArr)

        val notesArr = JSONArray()
        for (n in bundle.notes) {
            notesArr.put(JSONObject().apply {
                put("id", n.id)
                put("title", n.title)
                put("body", n.body)
                put("updatedEpochMillis", n.updatedEpochMillis)
                put("updatedJy", n.updatedJy)
                put("updatedJm", n.updatedJm)
                put("updatedJd", n.updatedJd)
            })
        }
        root.put("notes", notesArr)

        val tripsArr = JSONArray()
        for (t in bundle.shoppingTrips) {
            tripsArr.put(JSONObject().apply {
                put("id", t.id)
                put("title", t.title)
                put("storeName", t.storeName)
                put("epochMillis", t.epochMillis)
                put("jy", t.jy)
                put("jm", t.jm)
                put("jd", t.jd)
                put("note", t.note)
                put("channel", t.channel)
                put("tripStatus", t.tripStatus)
            })
        }
        root.put("shoppingTrips", tripsArr)

        val reminderLogsArr = JSONArray()
        for (l in bundle.reminderLogs) {
            reminderLogsArr.put(JSONObject().apply {
                put("id", l.id)
                put("reminderId", l.reminderId)
                put("reminderTitle", l.reminderTitle)
                put("repeatUnit", l.repeatUnit.name)
                put("actionType", l.actionType.name)
                put("reasonKey", l.reasonKey)
                put("reasonText", l.reasonText)
                put("epochMillis", l.epochMillis)
                put("jy", l.jy)
                put("jm", l.jm)
                put("jd", l.jd)
            })
        }
        root.put("reminderLogs", reminderLogsArr)

        val countersArr = JSONArray()
        for (c in bundle.dayCounters) {
            countersArr.put(JSONObject().apply {
                put("id", c.id)
                put("title", c.title)
                put("note", c.note)
                put("startEpochMillis", c.startEpochMillis)
                put("startJy", c.startJy)
                put("startJm", c.startJm)
                put("startJd", c.startJd)
                put("isActive", c.isActive)
                put("notifyDaily", c.notifyDaily)
                if (c.stoppedJy != null) put("stoppedJy", c.stoppedJy)
                if (c.stoppedJm != null) put("stoppedJm", c.stoppedJm)
                if (c.stoppedJd != null) put("stoppedJd", c.stoppedJd)
            })
        }
        root.put("dayCounters", countersArr)

        val counterLogsArr = JSONArray()
        for (l in bundle.dayCounterLogs) {
            counterLogsArr.put(JSONObject().apply {
                put("id", l.id)
                put("counterId", l.counterId)
                put("counterTitle", l.counterTitle)
                put("eventType", l.eventType)
                put("streakDays", l.streakDays)
                put("startJy", l.startJy)
                put("startJm", l.startJm)
                put("startJd", l.startJd)
                put("endJy", l.endJy)
                put("endJm", l.endJm)
                put("endJd", l.endJd)
                put("epochMillis", l.epochMillis)
            })
        }
        root.put("dayCounterLogs", counterLogsArr)

        return root.toString(2)
    }

    fun parseBackupJson(raw: String): BackupBundle {
        val root = JSONObject(raw)
        val majors = mutableListOf<MajorTag>()
        val majorsArr = root.getJSONArray("majorTags")
        for (i in 0 until majorsArr.length()) {
            val o = majorsArr.getJSONObject(i)
            majors.add(MajorTag(o.getLong("id"), o.getString("name"), o.optInt("sortOrder", 0)))
        }

        val subs = mutableListOf<Subtag>()
        val subsArr = root.getJSONArray("subtags")
        for (i in 0 until subsArr.length()) {
            val o = subsArr.getJSONObject(i)
            subs.add(Subtag(o.getLong("id"), o.getLong("majorId"), o.getString("name"), o.optInt("sortOrder", 0)))
        }

        val purchases = mutableListOf<Purchase>()
        val purchasesArr = root.getJSONArray("purchases")
        for (i in 0 until purchasesArr.length()) {
            val o = purchasesArr.getJSONObject(i)
            purchases.add(
                Purchase(
                    id = o.getLong("id"),
                    itemName = o.getString("itemName"),
                    itemKey = o.getString("itemKey"),
                    majorTagId = o.getLong("majorTagId"),
                    subtagId = o.getLong("subtagId"),
                    quantity = o.getDouble("quantity"),
                    unit = o.getString("unit"),
                    totalPriceRial = o.getLong("totalPriceRial"),
                    epochMillis = o.getLong("epochMillis"),
                    jy = o.getInt("jy"),
                    jm = o.getInt("jm"),
                    jd = o.getInt("jd"),
                    note = o.optString("note", ""),
                    tripId = if (o.has("tripId")) o.getLong("tripId") else null,
                    itemStatus = o.optString("itemStatus", "BOUGHT"),
                    wasPlanned = o.optBoolean("wasPlanned", true),
                    tags = o.optString("tags", "")
                )
            )
        }

        val reminders = mutableListOf<Reminder>()
        val remindersArr = root.getJSONArray("reminders")
        for (i in 0 until remindersArr.length()) {
            val o = remindersArr.getJSONObject(i)
            val offsetsArr = o.optJSONArray("advanceOffsets")
            val offsets = mutableListOf<Int>()
            if (offsetsArr != null) {
                for (j in 0 until offsetsArr.length()) offsets.add(offsetsArr.getInt(j))
            }
            reminders.add(
                Reminder(
                    id = o.getLong("id"),
                    type = ReminderType.valueOf(o.getString("type")),
                    source = ReminderSource.valueOf(o.getString("source")),
                    title = o.getString("title"),
                    majorTagId = if (o.has("majorTagId")) o.getLong("majorTagId") else null,
                    subtagId = if (o.has("subtagId")) o.getLong("subtagId") else null,
                    anchorEpochMillis = o.getLong("anchorEpochMillis"),
                    anchorJy = o.getInt("anchorJy"),
                    anchorJm = o.getInt("anchorJm"),
                    anchorJd = o.getInt("anchorJd"),
                    timeOfDayMinutes = o.getInt("timeOfDayMinutes"),
                    repeatInterval = o.getInt("repeatInterval"),
                    repeatUnit = RepeatUnit.valueOf(o.getString("repeatUnit")),
                    endEpochMillis = if (o.has("endEpochMillis")) o.getLong("endEpochMillis") else null,
                    maxCount = if (o.has("maxCount")) o.getInt("maxCount") else null,
                    advanceOffsets = offsets.ifEmpty { listOf(0) },
                    status = ReminderStatus.valueOf(o.getString("status")),
                    snoozedUntil = if (o.has("snoozedUntil")) o.getLong("snoozedUntil") else null,
                    lastFiredEpochMillis = if (o.has("lastFiredEpochMillis")) o.getLong("lastFiredEpochMillis") else null,
                    note = o.optString("note", "")
                )
            )
        }

        val dayLogs = mutableListOf<DayLog>()
        val logsArr = root.optJSONArray("dayLogs")
        if (logsArr != null) {
            for (i in 0 until logsArr.length()) {
                val o = logsArr.getJSONObject(i)
                dayLogs.add(
                    DayLog(
                        id = o.getLong("id"),
                        title = o.getString("title"),
                        note = o.optString("note", ""),
                        epochMillis = o.getLong("epochMillis"),
                        jy = o.getInt("jy"),
                        jm = o.getInt("jm"),
                        jd = o.getInt("jd")
                    )
                )
            }
        }

        val notes = mutableListOf<NoteEntry>()
        val notesArr = root.optJSONArray("notes")
        if (notesArr != null) {
            for (i in 0 until notesArr.length()) {
                val o = notesArr.getJSONObject(i)
                notes.add(
                    NoteEntry(
                        id = o.getLong("id"),
                        title = o.getString("title"),
                        body = o.optString("body", ""),
                        updatedEpochMillis = o.getLong("updatedEpochMillis"),
                        updatedJy = o.getInt("updatedJy"),
                        updatedJm = o.getInt("updatedJm"),
                        updatedJd = o.getInt("updatedJd")
                    )
                )
            }
        }

        val trips = mutableListOf<ShoppingTrip>()
        val tripsArr = root.optJSONArray("shoppingTrips")
        if (tripsArr != null) {
            for (i in 0 until tripsArr.length()) {
                val o = tripsArr.getJSONObject(i)
                trips.add(
                    ShoppingTrip(
                        id = o.getLong("id"),
                        title = o.getString("title"),
                        storeName = o.optString("storeName", ""),
                        epochMillis = o.getLong("epochMillis"),
                        jy = o.getInt("jy"),
                        jm = o.getInt("jm"),
                        jd = o.getInt("jd"),
                        note = o.optString("note", ""),
                        channel = o.optString("channel", "IN_PERSON"),
                        tripStatus = o.optString("tripStatus", "COMPLETED")
                    )
                )
            }
        }

        val reminderLogs = mutableListOf<ReminderActionLog>()
        val reminderLogsArr = root.optJSONArray("reminderLogs")
        if (reminderLogsArr != null) {
            for (i in 0 until reminderLogsArr.length()) {
                val o = reminderLogsArr.getJSONObject(i)
                reminderLogs.add(
                    ReminderActionLog(
                        id = o.getLong("id"),
                        reminderId = o.getLong("reminderId"),
                        reminderTitle = o.getString("reminderTitle"),
                        repeatUnit = RepeatUnit.valueOf(o.optString("repeatUnit", "NONE")),
                        actionType = ReminderActionType.valueOf(o.optString("actionType", "POSTPONED")),
                        reasonKey = o.optString("reasonKey", "OTHER"),
                        reasonText = o.optString("reasonText", ""),
                        epochMillis = o.getLong("epochMillis"),
                        jy = o.getInt("jy"),
                        jm = o.getInt("jm"),
                        jd = o.getInt("jd")
                    )
                )
            }
        }

        val dayCounters = mutableListOf<DayCounter>()
        val countersArr = root.optJSONArray("dayCounters")
        if (countersArr != null) {
            for (i in 0 until countersArr.length()) {
                val o = countersArr.getJSONObject(i)
                dayCounters.add(
                    DayCounter(
                        id = o.getLong("id"),
                        title = o.getString("title"),
                        note = o.optString("note", ""),
                        startEpochMillis = o.getLong("startEpochMillis"),
                        startJy = o.getInt("startJy"),
                        startJm = o.getInt("startJm"),
                        startJd = o.getInt("startJd"),
                        isActive = o.optBoolean("isActive", true),
                        notifyDaily = o.optBoolean("notifyDaily", true),
                        stoppedJy = if (o.has("stoppedJy")) o.getInt("stoppedJy") else null,
                        stoppedJm = if (o.has("stoppedJm")) o.getInt("stoppedJm") else null,
                        stoppedJd = if (o.has("stoppedJd")) o.getInt("stoppedJd") else null
                    )
                )
            }
        }

        val dayCounterLogs = mutableListOf<DayCounterLog>()
        val counterLogsArr = root.optJSONArray("dayCounterLogs")
        if (counterLogsArr != null) {
            for (i in 0 until counterLogsArr.length()) {
                val o = counterLogsArr.getJSONObject(i)
                dayCounterLogs.add(
                    DayCounterLog(
                        id = o.getLong("id"),
                        counterId = o.getLong("counterId"),
                        counterTitle = o.getString("counterTitle"),
                        eventType = o.optString("eventType", "RESET"),
                        streakDays = o.getInt("streakDays"),
                        startJy = o.getInt("startJy"),
                        startJm = o.getInt("startJm"),
                        startJd = o.getInt("startJd"),
                        endJy = o.getInt("endJy"),
                        endJm = o.getInt("endJm"),
                        endJd = o.getInt("endJd"),
                        epochMillis = o.getLong("epochMillis")
                    )
                )
            }
        }

        return BackupBundle(majors, subs, purchases, reminders, dayLogs, notes, trips, reminderLogs, dayCounters, dayCounterLogs)
    }
}