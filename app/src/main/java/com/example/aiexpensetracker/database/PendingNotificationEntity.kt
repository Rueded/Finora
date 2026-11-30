package com.example.aiexpensetracker.database

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Queues notifications that passed local filtering as probable transactions
 * when AI extraction failed (offline, timeout, or daily quota exhausted),
 * so they are never silently lost and can be retried or confirmed in Smart Inbox.
 */
@Entity(tableName = "pending_notifications")
data class PendingNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val packageName: String,
    val accountName: String,
    val title: String,
    val text: String,
    val timestamp: Long,
    val guessedAmount: Double? = null,
    val guessedType: String = "EXPENSE",
    val failureReason: String,
    val retryCount: Int = 0
)
