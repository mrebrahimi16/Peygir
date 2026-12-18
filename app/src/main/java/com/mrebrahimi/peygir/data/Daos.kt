package com.mrebrahimi.peygir.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class PurchaseWithTags(
    @Embedded val purchase: Purchase,
    @ColumnInfo(name = "major_name") val majorName: String,
    @ColumnInfo(name = "subtag_name") val subtagName: String,
    @ColumnInfo(name = "trip_channel") val tripChannel: String?
)

data class ItemSuggestion(
    @ColumnInfo(name = "item_name") val itemName: String,
    @ColumnInfo(name = "major_tag_id") val majorTagId: Long,
    @ColumnInfo(name = "subtag_id") val subtagId: Long,
    val unit: String
)

@Dao
interface TagDao {
    @Query("SELECT * FROM major_tags ORDER BY sort_order ASC, id ASC")
    fun observeMajorTags(): Flow<List<MajorTag>>

    @Query("SELECT * FROM major_tags ORDER BY sort_order ASC, id ASC")
    suspend fun getAllMajorTags(): List<MajorTag>

    @Query("SELECT * FROM subtags WHERE major_id = :majorId ORDER BY sort_order ASC, id ASC")
    fun observeSubtags(majorId: Long): Flow<List<Subtag>>

    @Query("SELECT * FROM subtags WHERE major_id = :majorId ORDER BY sort_order ASC, id ASC")
    suspend fun getSubtagsForMajor(majorId: Long): List<Subtag>

    @Query("SELECT * FROM subtags ORDER BY sort_order ASC, id ASC")
    fun observeAllSubtags(): Flow<List<Subtag>>

    @Query("SELECT * FROM subtags ORDER BY sort_order ASC, id ASC")
    suspend fun getAllSubtags(): List<Subtag>

    @Query("SELECT COUNT(*) FROM major_tags")
    suspend fun countMajorTags(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMajorTag(tag: MajorTag): Long

    @Update
    suspend fun updateMajorTag(tag: MajorTag)

    @Delete
    suspend fun deleteMajorTag(tag: MajorTag)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubtag(subtag: Subtag): Long

    @Update
    suspend fun updateSubtag(subtag: Subtag)

    @Delete
    suspend fun deleteSubtag(subtag: Subtag)

    @Query("SELECT COUNT(*) FROM purchases WHERE major_tag_id = :majorId")
    suspend fun countPurchasesForMajor(majorId: Long): Int

    @Query("SELECT COUNT(*) FROM purchases WHERE subtag_id = :subtagId")
    suspend fun countPurchasesForSubtag(subtagId: Long): Int
}

@Dao
interface PurchaseDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(purchase: Purchase): Long

    @Update
    suspend fun update(purchase: Purchase)

    @Delete
    suspend fun delete(purchase: Purchase)

    @Query("SELECT * FROM purchases WHERE id = :id")
    suspend fun getById(id: Long): Purchase?

    @Query(
        """
        SELECT p.*, m.name AS major_name, s.name AS subtag_name, t.channel AS trip_channel
        FROM purchases p
        INNER JOIN major_tags m ON m.id = p.major_tag_id
        INNER JOIN subtags s ON s.id = p.subtag_id
        LEFT JOIN shopping_trips t ON t.id = p.trip_id
        ORDER BY p.epoch_millis DESC, p.id DESC
        """
    )
    fun observeAllWithTags(): Flow<List<PurchaseWithTags>>

    @Query("SELECT * FROM purchases WHERE epoch_millis BETWEEN :fromEpoch AND :toEpoch ORDER BY epoch_millis DESC, id DESC")
    fun observeByDateRange(fromEpoch: Long, toEpoch: Long): Flow<List<Purchase>>

    @Query("SELECT * FROM purchases WHERE jy = :jy AND jm = :jm AND jd = :jd ORDER BY epoch_millis DESC, id DESC")
    fun observeByJalaliDate(jy: Int, jm: Int, jd: Int): Flow<List<Purchase>>

    @Query("SELECT * FROM purchases WHERE jy = :jy AND jm = :jm ORDER BY jd ASC, id DESC")
    fun observeByJalaliMonth(jy: Int, jm: Int): Flow<List<Purchase>>

    @Query(
        """
        SELECT item_name, major_tag_id, subtag_id, unit
        FROM purchases
        WHERE item_key LIKE :normalizedPrefix || '%'
        GROUP BY item_key
        ORDER BY MAX(epoch_millis) DESC
        LIMIT 12
        """
    )
    suspend fun suggestItems(normalizedPrefix: String): List<ItemSuggestion>

    @Query("SELECT * FROM purchases ORDER BY epoch_millis ASC")
    suspend fun getAllOrdered(): List<Purchase>

    @Query("SELECT * FROM purchases WHERE trip_id = :tripId ORDER BY id ASC")
    suspend fun getByTripId(tripId: Long): List<Purchase>

    @Query("DELETE FROM purchases WHERE trip_id = :tripId")
    suspend fun deleteByTripId(tripId: Long)
}

@Dao
interface ReminderDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(reminder: Reminder): Long

    @Update
    suspend fun update(reminder: Reminder)

    @Delete
    suspend fun delete(reminder: Reminder)

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun getById(id: Long): Reminder?

    @Query("SELECT * FROM reminders ORDER BY anchor_epoch_millis ASC, id ASC")
    fun observeAll(): Flow<List<Reminder>>

    @Query("SELECT * FROM reminders ORDER BY id ASC")
    suspend fun getAll(): List<Reminder>

    @Query("SELECT * FROM reminders WHERE status = :status ORDER BY anchor_epoch_millis ASC, id ASC")
    fun observeByStatus(status: ReminderStatus): Flow<List<Reminder>>

    @Query("SELECT * FROM reminders WHERE status IN ('PENDING', 'SNOOZED') AND is_unscheduled = 0 ORDER BY anchor_epoch_millis ASC")
    suspend fun getActiveReminders(): List<Reminder>
}

@Dao
interface DayLogDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: DayLog): Long

    @Update
    suspend fun update(log: DayLog)

    @Delete
    suspend fun delete(log: DayLog)

    @Query("SELECT * FROM day_logs WHERE id = :id")
    suspend fun getById(id: Long): DayLog?

    @Query("SELECT * FROM day_logs WHERE jy = :jy AND jm = :jm ORDER BY jd ASC, id DESC")
    fun observeByJalaliMonth(jy: Int, jm: Int): Flow<List<DayLog>>

    @Query("SELECT * FROM day_logs ORDER BY epoch_millis DESC, id DESC")
    suspend fun getAll(): List<DayLog>
}

@Dao
interface NoteDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: NoteEntry): Long

    @Update
    suspend fun update(note: NoteEntry)

    @Delete
    suspend fun delete(note: NoteEntry)

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun getById(id: Long): NoteEntry?

    @Query("SELECT * FROM notes ORDER BY updated_epoch_millis DESC, id DESC")
    fun observeAll(): Flow<List<NoteEntry>>

    @Query("SELECT * FROM notes ORDER BY updated_epoch_millis DESC, id DESC")
    suspend fun getAll(): List<NoteEntry>
}

@Dao
interface ShoppingTripDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(trip: ShoppingTrip): Long

    @Update
    suspend fun update(trip: ShoppingTrip)

    @Delete
    suspend fun delete(trip: ShoppingTrip)

    @Query("SELECT * FROM shopping_trips WHERE id = :id")
    suspend fun getById(id: Long): ShoppingTrip?

    @Query("SELECT * FROM shopping_trips ORDER BY epoch_millis DESC, id DESC")
    fun observeAll(): Flow<List<ShoppingTrip>>

    @Query("SELECT * FROM shopping_trips ORDER BY epoch_millis DESC, id DESC")
    suspend fun getAll(): List<ShoppingTrip>
}

@Dao
interface ReminderLogDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: ReminderActionLog): Long

    @Query("SELECT * FROM reminder_logs ORDER BY epoch_millis DESC, id DESC")
    fun observeAll(): Flow<List<ReminderActionLog>>

    @Query("SELECT * FROM reminder_logs ORDER BY epoch_millis DESC, id DESC")
    suspend fun getAll(): List<ReminderActionLog>
}

@Dao
interface DayCounterDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(counter: DayCounter): Long

    @Update
    suspend fun update(counter: DayCounter)

    @Delete
    suspend fun delete(counter: DayCounter)

    @Query("SELECT * FROM day_counters WHERE id = :id")
    suspend fun getById(id: Long): DayCounter?

    @Query("SELECT * FROM day_counters ORDER BY is_active DESC, start_epoch_millis DESC, id DESC")
    fun observeAll(): Flow<List<DayCounter>>

    @Query("SELECT * FROM day_counters ORDER BY is_active DESC, start_epoch_millis DESC, id DESC")
    suspend fun getAll(): List<DayCounter>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: DayCounterLog): Long

    @Query("SELECT * FROM day_counter_logs ORDER BY epoch_millis DESC, id DESC")
    fun observeAllLogs(): Flow<List<DayCounterLog>>

    @Query("SELECT * FROM day_counter_logs ORDER BY epoch_millis DESC, id DESC")
    suspend fun getAllLogs(): List<DayCounterLog>

    @Query("DELETE FROM day_counter_logs WHERE counter_id = :counterId")
    suspend fun deleteLogsForCounter(counterId: Long)
}