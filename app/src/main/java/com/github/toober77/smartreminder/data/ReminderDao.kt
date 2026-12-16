package com.github.toober77.smartreminder.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY active DESC, createdAt DESC")
    fun observeAll(): Flow<List<Reminder>>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun get(id: Long): Reminder?

    @Query("SELECT * FROM reminders WHERE id = :id")
    fun observe(id: Long): Flow<Reminder?>

    @Query("SELECT * FROM reminders WHERE active = 1")
    suspend fun getActive(): List<Reminder>

    @Query("SELECT COUNT(*) FROM reminders WHERE active = 1")
    suspend fun countActive(): Int

    @Insert
    suspend fun insert(r: Reminder): Long

    @Update
    suspend fun update(r: Reminder)

    @Query("DELETE FROM reminders WHERE active = 0 AND doneAt IS NOT NULL AND doneAt <= :cutoff")
    suspend fun deleteExpiredDone(cutoff: Long)

    @Query("SELECT MIN(doneAt) FROM reminders WHERE active = 0 AND doneAt IS NOT NULL")
    suspend fun oldestDoneAt(): Long?

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun delete(id: Long)
}
