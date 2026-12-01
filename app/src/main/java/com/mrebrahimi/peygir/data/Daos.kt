package com.mrebrahimi.peygir.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TagDao {
    @Query("SELECT * FROM major_tags ORDER BY sort_order ASC, id ASC")
    fun observeMajorTags(): Flow<List<MajorTag>>

    @Query("SELECT * FROM subtags WHERE major_id = :majorId ORDER BY sort_order ASC, id ASC")
    fun observeSubtags(majorId: Long): Flow<List<Subtag>>

    @Query("SELECT * FROM subtags ORDER BY sort_order ASC, id ASC")
    fun observeAllSubtags(): Flow<List<Subtag>>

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
}

@Dao
interface PurchaseDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(purchase: Purchase): Long

    @Update
    suspend fun update(purchase: Purchase)

    @Delete
    suspend fun delete(purchase: Purchase)

    @Query("SELECT * FROM purchases WHERE epoch_millis BETWEEN :fromEpoch AND :toEpoch ORDER BY epoch_millis DESC, id DESC")
    fun observeByDateRange(fromEpoch: Long, toEpoch: Long): Flow<List<Purchase>>

    @Query("SELECT * FROM purchases WHERE jy = :jy AND jm = :jm AND jd = :jd ORDER BY epoch_millis DESC, id DESC")
    fun observeByJalaliDate(jy: Int, jm: Int, jd: Int): Flow<List<Purchase>>

    @Query("SELECT DISTINCT item_name FROM purchases WHERE item_key LIKE :normalizedPrefix || '%' ORDER BY epoch_millis DESC LIMIT 15")
    suspend fun suggestItemNames(normalizedPrefix: String): List<String>

    @Query("SELECT * FROM purchases ORDER BY epoch_millis ASC")
    suspend fun getAllOrdered(): List<Purchase>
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

    @Query("SELECT * FROM reminders WHERE status = :status ORDER BY anchor_epoch_millis ASC, id ASC")
    fun observeByStatus(status: ReminderStatus): Flow<List<Reminder>>

    @Query("SELECT * FROM reminders WHERE status IN ('PENDING', 'SNOOZED') ORDER BY anchor_epoch_millis ASC")
    suspend fun getActiveReminders(): List<Reminder>
}