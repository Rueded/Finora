package com.example.aiexpensetracker.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ExpenseEntity::class,
        MerchantLearningEntity::class,
        AccountEntity::class,
        IgnoredEntity::class,
        SubscriptionEntity::class,
        AnalysisReportEntity::class,
        PendingNotificationEntity::class,
        ChatMessageEntity::class
    ],
    version = 12,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun expenseDao(): ExpenseDao
    abstract fun merchantLearningDao(): MerchantLearningDao
    abstract fun accountDao(): AccountDao
    abstract fun ignoredDao(): IgnoredDao
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun analysisReportDao(): AnalysisReportDao
    abstract fun pendingNotificationDao(): PendingNotificationDao
    abstract fun chatDao(): ChatDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pending_notifications` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `packageName` TEXT NOT NULL,
                        `accountName` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `text` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `guessedAmount` REAL,
                        `guessedType` TEXT NOT NULL,
                        `failureReason` TEXT NOT NULL,
                        `retryCount` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `expenses` ADD COLUMN `currency` TEXT NOT NULL DEFAULT 'MYR'")
                db.execSQL("ALTER TABLE `expenses` ADD COLUMN `originalAmount` REAL")
                db.execSQL("ALTER TABLE `expenses` ADD COLUMN `claimStatus` INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `expenses` ADD COLUMN `recordSource` TEXT NOT NULL DEFAULT 'MANUAL'")
                db.execSQL("UPDATE `expenses` SET `recordSource` = 'OCR' WHERE `originalText` = 'OCR Scan'")
                db.execSQL("UPDATE `expenses` SET `recordSource` = 'PREDICTION' WHERE `originalText` = 'Smart Prediction'")
                db.execSQL("UPDATE `expenses` SET `recordSource` = 'SUBSCRIPTION' WHERE `originalText` = 'Auto Subscription'")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `chat_messages` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `text` TEXT NOT NULL,
                        `isUser` INTEGER NOT NULL,
                        `attachedExpenseIdsCsv` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "expense_database"
                )
                    .addMigrations(MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
