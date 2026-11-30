package com.example.aiexpensetracker.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PendingNotificationDao {
    @Insert
    suspend fun insert(item: PendingNotificationEntity): Long

    @Delete
    suspend fun delete(item: PendingNotificationEntity)

    @Query("SELECT * FROM pending_notifications ORDER BY timestamp DESC")
    fun getAllPending(): Flow<List<PendingNotificationEntity>>

    @Query("SELECT * FROM pending_notifications ORDER BY timestamp ASC")
    suspend fun getAllPendingOnce(): List<PendingNotificationEntity>

    @Query("UPDATE pending_notifications SET retryCount = retryCount + 1, failureReason = :reason WHERE id = :id")
    suspend fun markRetryFailed(id: Int, reason: String)

    @Query("DELETE FROM pending_notifications WHERE id = :id")
    suspend fun deleteById(id: Int)
}
