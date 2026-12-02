package com.example.aiexpensetracker.service

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.aiexpensetracker.MainActivity
import com.example.aiexpensetracker.R
import com.example.aiexpensetracker.database.AppDatabase
import com.example.aiexpensetracker.ui.components.formatCurrency
import com.example.aiexpensetracker.viewmodel.HomeViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Daily local reminder receiver that checks active subscriptions due today or tomorrow
 * and surfaces a clean Finora notification without polling or background wake-locks.
 */
class SubscriptionReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                checkAndNotifyDueBills(context)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val PREFS_NAME = "ai_tracker_prefs"
        const val KEY_BILL_REMINDER_ENABLED = "bill_reminder_enabled"
        private const val KEY_LAST_REMINDER_DAY = "last_bill_reminder_date"
        private const val CHANNEL_ID = "finora_bill_reminders"
        private const val NOTIFICATION_ID = 4108
        private const val REQUEST_CODE = 4108

        fun scheduleDailyReminder(context: Context) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (!prefs.getBoolean(KEY_BILL_REMINDER_ENABLED, true)) {
                cancelDailyReminder(context)
                return
            }
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = buildPendingIntent(context)
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 9)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }
            alarmManager.setInexactRepeating(
                AlarmManager.RTC_WAKEUP,
                cal.timeInMillis,
                AlarmManager.INTERVAL_DAY,
                pi
            )
        }

        fun cancelDailyReminder(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            alarmManager.cancel(buildPendingIntent(context))
        }

        private fun buildPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, SubscriptionReminderReceiver::class.java)
            return PendingIntent.getBroadcast(
                context,
                REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        suspend fun checkAndNotifyDueBills(context: Context) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (!prefs.getBoolean(KEY_BILL_REMINDER_ENABLED, true)) return
            if (prefs.getBoolean("demo_mode_enabled", false)) return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }

            val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            if (prefs.getString(KEY_LAST_REMINDER_DAY, null) == todayKey) return

            val subs = AppDatabase.getDatabase(context).subscriptionDao().getAllSubscriptions().first()
            val cal = Calendar.getInstance()
            val dueSoon = HomeViewModel.computeUpcomingSubscriptions(
                subscriptions = subs,
                todayDayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
                daysInCurrentMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH),
                windowDays = 1
            )
            if (dueSoon.isEmpty()) return

            prefs.edit().putString(KEY_LAST_REMINDER_DAY, todayKey).apply()

            val isZh = Locale.getDefault().language == "zh"
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    if (isZh) "定期扣款提醒" else "Subscription Reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = if (isZh) "在每月订阅扣款当天或前一天提醒" else "Alerts on or before monthly subscription billing dates"
                }
                nm.createNotificationChannel(channel)
            }

            val totalAmt = dueSoon.sumOf { it.subscription.amount }
            val title = if (dueSoon.size == 1) {
                val item = dueSoon.first()
                val whenStr = if (item.daysUntilDue == 0) {
                    if (isZh) "今日扣款" else "Due today"
                } else {
                    if (isZh) "明日扣款" else "Due tomorrow"
                }
                if (isZh) "${item.subscription.merchant} $whenStr" else "${item.subscription.merchant} · $whenStr"
            } else {
                if (isZh) "${dueSoon.size} 项订阅即将扣款" else "${dueSoon.size} subscriptions due soon"
            }
            val names = dueSoon.take(3).joinToString(" · ") { it.subscription.merchant }
            val body = if (isZh) {
                "$names · 预计 RM ${formatCurrency(totalAmt)}"
            } else {
                "$names · Total RM ${formatCurrency(totalAmt)}"
            }

            val openIntent = PendingIntent.getActivity(
                context,
                REQUEST_CODE + 1,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher_round)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(openIntent)
                .build()

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }
}
