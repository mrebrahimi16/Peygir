package com.mrebrahimi.peygir.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class ReminderType { SHOPPING, EVENT }
enum class ReminderSource { MANUAL, PREDICTED }
enum class RepeatUnit { NONE, DAY, WEEK, MONTH, YEAR }
enum class ReminderStatus { PENDING, DONE, SNOOZED, DISMISSED }
enum class PurchaseChannel { IN_PERSON, ONLINE }
enum class TripStatus { PLANNED, COMPLETED }
enum class PurchaseItemStatus { BOUGHT, PLANNED, UNAVAILABLE }
enum class ReminderActionType { POSTPONED, SKIPPED }

@Entity(tableName = "major_tags")
data class MajorTag(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0
)

@Entity(
    tableName = "subtags",
    foreignKeys = [
        ForeignKey(
            entity = MajorTag::class,
            parentColumns = ["id"],
            childColumns = ["major_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["major_id"])]
)
data class Subtag(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "major_id") val majorId: Long,
    val name: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0
)

@Entity(
    tableName = "purchases",
    foreignKeys = [
        ForeignKey(
            entity = MajorTag::class,
            parentColumns = ["id"],
            childColumns = ["major_tag_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = Subtag::class,
            parentColumns = ["id"],
            childColumns = ["subtag_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["jy", "jm", "jd"]),
        Index(value = ["epoch_millis"]),
        Index(value = ["item_key"]),
        Index(value = ["major_tag_id"]),
        Index(value = ["subtag_id"]),
        Index(value = ["trip_id"])
    ]
)
data class Purchase(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "item_name") val itemName: String,
    @ColumnInfo(name = "item_key") val itemKey: String,
    @ColumnInfo(name = "major_tag_id") val majorTagId: Long,
    @ColumnInfo(name = "subtag_id") val subtagId: Long,
    val quantity: Double = 1.0,
    val unit: String = "عدد",
    @ColumnInfo(name = "total_price_rial") val totalPriceRial: Long,
    @ColumnInfo(name = "epoch_millis") val epochMillis: Long,
    val jy: Int,
    val jm: Int,
    val jd: Int,
    val note: String = ""
    ,
    @ColumnInfo(name = "trip_id") val tripId: Long? = null,
    @ColumnInfo(name = "item_status") val itemStatus: String = "BOUGHT",
    @ColumnInfo(name = "was_planned") val wasPlanned: Boolean = true,
    @ColumnInfo(name = "tags") val tags: String = ""
)

@Entity(
    tableName = "reminders",
    indices = [
        Index(value = ["anchor_jy", "anchor_jm", "anchor_jd"]),
        Index(value = ["anchor_epoch_millis"]),
        Index(value = ["status"]),
        Index(value = ["type"])
    ]
)
data class Reminder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: ReminderType,
    val source: ReminderSource = ReminderSource.MANUAL,
    val title: String,
    @ColumnInfo(name = "major_tag_id") val majorTagId: Long? = null,
    @ColumnInfo(name = "subtag_id") val subtagId: Long? = null,
    @ColumnInfo(name = "anchor_epoch_millis") val anchorEpochMillis: Long,
    @ColumnInfo(name = "anchor_jy") val anchorJy: Int,
    @ColumnInfo(name = "anchor_jm") val anchorJm: Int,
    @ColumnInfo(name = "anchor_jd") val anchorJd: Int,
    @ColumnInfo(name = "time_of_day_minutes") val timeOfDayMinutes: Int,
    @ColumnInfo(name = "repeat_interval") val repeatInterval: Int = 1,
    @ColumnInfo(name = "repeat_unit") val repeatUnit: RepeatUnit = RepeatUnit.NONE,
    @ColumnInfo(name = "end_epoch_millis") val endEpochMillis: Long? = null,
    @ColumnInfo(name = "max_count") val maxCount: Int? = null,
    @ColumnInfo(name = "advance_offsets") val advanceOffsets: List<Int> = listOf(0),
    val status: ReminderStatus = ReminderStatus.PENDING,
    @ColumnInfo(name = "snoozed_until") val snoozedUntil: Long? = null,
    @ColumnInfo(name = "last_fired_epoch_millis") val lastFiredEpochMillis: Long? = null,
    val note: String = ""
)

@Entity(
    tableName = "day_logs",
    indices = [
        Index(value = ["jy", "jm", "jd"]),
        Index(value = ["epoch_millis"])
    ]
)
data class DayLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val note: String = "",
    @ColumnInfo(name = "epoch_millis") val epochMillis: Long,
    val jy: Int,
    val jm: Int,
    val jd: Int
)

@Entity(
    tableName = "day_counters",
    indices = [
        Index(value = ["is_active"]),
        Index(value = ["start_epoch_millis"])
    ]
)
data class DayCounter(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val note: String = "",
    @ColumnInfo(name = "start_epoch_millis") val startEpochMillis: Long,
    @ColumnInfo(name = "start_jy") val startJy: Int,
    @ColumnInfo(name = "start_jm") val startJm: Int,
    @ColumnInfo(name = "start_jd") val startJd: Int,
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "notify_daily") val notifyDaily: Boolean = true,
    @ColumnInfo(name = "stopped_jy") val stoppedJy: Int? = null,
    @ColumnInfo(name = "stopped_jm") val stoppedJm: Int? = null,
    @ColumnInfo(name = "stopped_jd") val stoppedJd: Int? = null
)

@Entity(
    tableName = "day_counter_logs",
    indices = [
        Index(value = ["counter_id"]),
        Index(value = ["epoch_millis"])
    ]
)
data class DayCounterLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "counter_id") val counterId: Long,
    @ColumnInfo(name = "counter_title") val counterTitle: String,
    @ColumnInfo(name = "event_type") val eventType: String,
    @ColumnInfo(name = "streak_days") val streakDays: Int,
    @ColumnInfo(name = "start_jy") val startJy: Int,
    @ColumnInfo(name = "start_jm") val startJm: Int,
    @ColumnInfo(name = "start_jd") val startJd: Int,
    @ColumnInfo(name = "end_jy") val endJy: Int,
    @ColumnInfo(name = "end_jm") val endJm: Int,
    @ColumnInfo(name = "end_jd") val endJd: Int,
    @ColumnInfo(name = "epoch_millis") val epochMillis: Long
)

@Entity(
    tableName = "notes",
    indices = [Index(value = ["updated_epoch_millis"])]
)
data class NoteEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val body: String = "",
    @ColumnInfo(name = "updated_epoch_millis") val updatedEpochMillis: Long,
    @ColumnInfo(name = "updated_jy") val updatedJy: Int,
    @ColumnInfo(name = "updated_jm") val updatedJm: Int,
    @ColumnInfo(name = "updated_jd") val updatedJd: Int
)

@Entity(
    tableName = "shopping_trips",
    indices = [
        Index(value = ["jy", "jm", "jd"]),
        Index(value = ["epoch_millis"])
    ]
)
data class ShoppingTrip(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    @ColumnInfo(name = "store_name") val storeName: String = "",
    @ColumnInfo(name = "epoch_millis") val epochMillis: Long,
    val jy: Int,
    val jm: Int,
    val jd: Int,
    val note: String = "",
    val channel: String = "IN_PERSON",
    @ColumnInfo(name = "trip_status") val tripStatus: String = "COMPLETED"
)

@Entity(
    tableName = "reminder_logs",
    indices = [
        Index(value = ["reminder_id"]),
        Index(value = ["epoch_millis"]),
        Index(value = ["jy", "jm", "jd"])
    ]
)
data class ReminderActionLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "reminder_id") val reminderId: Long,
    @ColumnInfo(name = "reminder_title") val reminderTitle: String,
    @ColumnInfo(name = "repeat_unit") val repeatUnit: RepeatUnit = RepeatUnit.NONE,
    @ColumnInfo(name = "action_type") val actionType: ReminderActionType,
    @ColumnInfo(name = "reason_key") val reasonKey: String,
    @ColumnInfo(name = "reason_text") val reasonText: String,
    @ColumnInfo(name = "epoch_millis") val epochMillis: Long,
    val jy: Int,
    val jm: Int,
    val jd: Int
)

@Entity(
    tableName = "day_counters",
    indices = [
        Index(value = ["is_active"]),
        Index(value = ["start_epoch_millis"])
    ]
)
data class DayCounter(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val note: String = "",
    @ColumnInfo(name = "start_epoch_millis") val startEpochMillis: Long,
    @ColumnInfo(name = "start_jy") val startJy: Int,
    @ColumnInfo(name = "start_jm") val startJm: Int,
    @ColumnInfo(name = "start_jd") val startJd: Int,
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "notify_daily") val notifyDaily: Boolean = true,
    @ColumnInfo(name = "stopped_jy") val stoppedJy: Int? = null,
    @ColumnInfo(name = "stopped_jm") val stoppedJm: Int? = null,
    @ColumnInfo(name = "stopped_jd") val stoppedJd: Int? = null
)

@Entity(
    tableName = "day_counter_logs",
    indices = [
        Index(value = ["counter_id"]),
        Index(value = ["epoch_millis"])
    ]
)
data class DayCounterLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "counter_id") val counterId: Long,
    @ColumnInfo(name = "counter_title") val counterTitle: String,
    @ColumnInfo(name = "event_type") val eventType: String,
    @ColumnInfo(name = "streak_days") val streakDays: Int,
    @ColumnInfo(name = "start_jy") val startJy: Int,
    @ColumnInfo(name = "start_jm") val startJm: Int,
    @ColumnInfo(name = "start_jd") val startJd: Int,
    @ColumnInfo(name = "end_jy") val endJy: Int,
    @ColumnInfo(name = "end_jm") val endJm: Int,
    @ColumnInfo(name = "end_jd") val endJd: Int,
    @ColumnInfo(name = "epoch_millis") val epochMillis: Long
)