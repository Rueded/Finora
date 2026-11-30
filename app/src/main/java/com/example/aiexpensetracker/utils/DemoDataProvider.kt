package com.example.aiexpensetracker.utils

import com.example.aiexpensetracker.database.AccountEntity
import com.example.aiexpensetracker.database.ExpenseEntity
import com.example.aiexpensetracker.database.PendingNotificationEntity
import com.example.aiexpensetracker.database.SubscriptionEntity
import java.util.Calendar

object DemoDataProvider {

    private fun timeAt(daysOffset: Int, hour: Int, minute: Int, nowMillis: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, daysOffset)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /**
     * Target balances the demo accounts should show *today*. Initial balances are back-solved from the
     * demo ledger below, so every account lands on a healthy positive number no matter how the sample
     * transactions are edited (previously TNG eWallet went negative because the opening balance was
     * smaller than the sample spending).
     */
    private val demoTargetBalances = linkedMapOf(
        "Maybank MAE" to 12480.00,
        "TNG eWallet" to 386.40,
        "GrabPay" to 215.00,
        "Wise" to 1450.00,
        "Cash" to 320.00
    )

    fun getDemoAccounts(): List<AccountEntity> {
        val ledger = getDemoExpenses()
        return demoTargetBalances.entries.mapIndexed { index, (name, target) ->
            var net = 0.0
            ledger.forEach { e ->
                when (e.type) {
                    "INCOME" -> if (e.accountName == name) net += e.amount
                    "EXPENSE" -> if (e.accountName == name) net -= e.amount
                    "TRANSFER" -> {
                        if (e.accountName == name) net -= e.amount
                        if (e.targetAccountName == name) net += e.amount
                    }
                }
            }
            AccountEntity(id = 9200 + index, name = name, initialBalance = Math.round((target - net) * 100.0) / 100.0)
        }
    }

    fun getDemoSubscriptions(): List<SubscriptionEntity> = listOf(
        SubscriptionEntity(id = 9001, merchant = "Unifi Fiber", amount = 139.00, category = "Home", billingDate = 5, accountName = "Maybank MAE"),
        SubscriptionEntity(id = 9002, merchant = "Spotify Duo", amount = 24.90, category = "Entertainment", billingDate = 14, accountName = "TNG eWallet"),
        SubscriptionEntity(id = 9003, merchant = "iCloud+ 200GB", amount = 14.90, category = "Entertainment", billingDate = 22, accountName = "Maybank MAE")
    )

    fun getDemoPending(): List<PendingNotificationEntity> = listOf(
        PendingNotificationEntity(
            id = 9101,
            packageName = "com.maybank2u.life",
            accountName = "Maybank MAE",
            title = "MAE Alert",
            text = "DuitNow QR payment to Kopitiam Classics awaiting review",
            timestamp = timeAt(0, 9, 15, System.currentTimeMillis()),
            guessedAmount = 18.50,
            guessedType = "EXPENSE",
            failureReason = "Offline retry queued"
        )
    )

    fun getDemoExpenses(nowMillis: Long = System.currentTimeMillis()): List<ExpenseEntity> {
        return listOf(
            ExpenseEntity(
                id = 8001, amount = 6200.00, type = "INCOME", merchant = "TechLabs Sdn Bhd",
                category = "Salary", timestamp = timeAt(-3, 9, 0, nowMillis),
                originalText = "RM 6,200.00 credited to your account from TechLabs Sdn Bhd",
                note = "Monthly salary", accountName = "Maybank MAE", recordSource = "REGEX"
            ),
            ExpenseEntity(
                id = 8002, amount = 14.90, type = "EXPENSE", merchant = "Zus Coffee",
                category = "Food", timestamp = timeAt(0, 8, 42, nowMillis),
                originalText = "Payment of RM 14.90 to ZUS COFFEE is successful",
                note = "Spanish Latte", accountName = "TNG eWallet", recordSource = "REGEX"
            ),
            ExpenseEntity(
                id = 8003, amount = 48.84, type = "EXPENSE", merchant = "MRT & Lunch SG",
                category = "Transport", timestamp = timeAt(-1, 13, 20, nowMillis),
                originalText = "You spent SGD 14.80 at MRT Singapore.",
                note = "Day trip transit", accountName = "Wise",
                currency = "SGD", originalAmount = 14.80, recordSource = "REGEX"
            ),
            ExpenseEntity(
                id = 8004, amount = 168.50, type = "EXPENSE", merchant = "Oriental Kopi",
                category = "Food", timestamp = timeAt(-1, 19, 35, nowMillis),
                originalText = "OCR Scan",
                note = "Team dinner with client", accountName = "Maybank MAE",
                claimStatus = 1, recordSource = "OCR"
            ),
            ExpenseEntity(
                id = 8005, amount = 22.00, type = "EXPENSE", merchant = "Grab Ride",
                category = "Transport", timestamp = timeAt(-2, 18, 12, nowMillis),
                originalText = "Paid RM 22.00 to Grab",
                note = "Office to KL Sentral", accountName = "GrabPay", recordSource = "AI"
            ),
            ExpenseEntity(
                id = 8006, amount = 186.40, type = "EXPENSE", merchant = "Jaya Grocer",
                category = "Shopping", timestamp = timeAt(-4, 17, 10, nowMillis),
                originalText = "Manual",
                note = "Weekly groceries", accountName = "TNG eWallet", recordSource = "MANUAL"
            ),
            ExpenseEntity(
                id = 8007, amount = 300.00, type = "TRANSFER", merchant = "Wallet Top-Up",
                category = "Transfer", timestamp = timeAt(-5, 10, 5, nowMillis),
                originalText = "Auto-merged Transfer",
                note = "Monthly e-wallet float", accountName = "Maybank MAE",
                targetAccountName = "TNG eWallet", recordSource = "REGEX"
            ),
            ExpenseEntity(
                id = 8008, amount = 65.00, type = "EXPENSE", merchant = "Petronas Setel",
                category = "Transport", timestamp = timeAt(-6, 20, 18, nowMillis),
                originalText = "Payment of RM 65.00 to PETRONAS is successful",
                note = "RON95", accountName = "TNG eWallet", recordSource = "AI"
            ),
            ExpenseEntity(
                id = 8009, amount = 139.00, type = "EXPENSE", merchant = "Unifi Fiber",
                category = "Home", timestamp = timeAt(-8, 10, 0, nowMillis),
                originalText = "Auto Subscription",
                note = "Home broadband", accountName = "Maybank MAE", recordSource = "SUBSCRIPTION"
            ),
            ExpenseEntity(
                id = 8010, amount = 54.00, type = "EXPENSE", merchant = "Watsons",
                category = "Medical", timestamp = timeAt(-10, 15, 25, nowMillis),
                originalText = "Lunch & Watsons",
                note = "Supplements", accountName = "TNG eWallet", recordSource = "CHAT"
            ),
            // Previous month records for realistic MoM & 6-Month trend chart
            ExpenseEntity(
                id = 8011, amount = 6200.00, type = "INCOME", merchant = "TechLabs Sdn Bhd",
                category = "Salary", timestamp = timeAt(-33, 9, 0, nowMillis),
                originalText = "RM 6,200.00 credited to your account from TechLabs Sdn Bhd",
                note = "Monthly salary", accountName = "Maybank MAE", recordSource = "REGEX"
            ),
            ExpenseEntity(
                id = 8012, amount = 940.00, type = "EXPENSE", merchant = "Pavilion KL",
                category = "Shopping", timestamp = timeAt(-35, 16, 40, nowMillis),
                originalText = "Card spend RM 940.00 at Pavilion KL",
                note = "Running shoes & apparel", accountName = "Maybank MAE", recordSource = "AI"
            ),
            ExpenseEntity(
                id = 8013, amount = 420.00, type = "EXPENSE", merchant = "Village Grocer",
                category = "Food", timestamp = timeAt(-40, 18, 15, nowMillis),
                originalText = "You paid RM 420.00 to Village Grocer",
                note = "Monthly pantry", accountName = "TNG eWallet", recordSource = "REGEX"
            ),
            ExpenseEntity(
                id = 8014, amount = 780.00, type = "EXPENSE", merchant = "Kuala Lumpur Residence",
                category = "Home", timestamp = timeAt(-65, 11, 0, nowMillis),
                originalText = "Manual",
                note = "Utilities & maintenance", accountName = "Maybank MAE", recordSource = "MANUAL"
            ),
            ExpenseEntity(
                id = 8015, amount = 610.00, type = "EXPENSE", merchant = "Dining & Transit",
                category = "Food", timestamp = timeAt(-95, 19, 0, nowMillis),
                originalText = "Manual",
                note = "Monthly summary", accountName = "TNG eWallet", recordSource = "MANUAL"
            )
        ).sortedByDescending { it.timestamp }
    }
}
