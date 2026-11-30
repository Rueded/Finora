package com.example.aiexpensetracker.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.aiexpensetracker.MainActivity
import com.example.aiexpensetracker.R
import com.example.aiexpensetracker.database.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.DecimalFormat
import java.util.Calendar
import kotlin.math.abs

class FinoraWidgetProvider : AppWidgetProvider() {

    companion object {
        const val EXTRA_WIDGET_ACTION = "FINORA_WIDGET_ACTION"
        const val ACTION_QUICK_ADD = "QUICK_ADD"
        const val ACTION_QUICK_SCAN = "QUICK_SCAN"

        fun requestUpdate(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, FinoraWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val intent = Intent(appContext, FinoraWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            }
            appContext.sendBroadcast(intent)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getDatabase(context)
                val accounts = db.accountDao().getAllAccounts().first()
                val expenses = db.expenseDao().getAllExpenses().first()

                var netWorth = accounts.sumOf { it.initialBalance }
                expenses.forEach { e ->
                    when (e.type) {
                        "INCOME" -> netWorth += e.amount
                        "EXPENSE" -> netWorth -= e.amount
                        "ADJUST" -> netWorth += e.amount
                    }
                }

                val cal = Calendar.getInstance().apply {
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val monthStart = cal.timeInMillis
                val monthSpent = expenses
                    .filter { it.type == "EXPENSE" && it.timestamp >= monthStart }
                    .sumOf { it.amount }

                val fmt = DecimalFormat("#,##0.00")
                val balancePrefix = if (netWorth < 0) "-RM " else "RM "
                val balanceText = "$balancePrefix${fmt.format(abs(netWorth))}"
                val spentText = "Month -RM ${fmt.format(monthSpent)}"

                for (widgetId in appWidgetIds) {
                    val views = RemoteViews(context.packageName, R.layout.widget_finora)
                    views.setTextViewText(R.id.widget_total_balance, balanceText)
                    views.setTextViewText(R.id.widget_month_spent, spentText)

                    views.setOnClickPendingIntent(
                        R.id.widget_root,
                        buildLaunchPendingIntent(context, 100, null)
                    )
                    views.setOnClickPendingIntent(
                        R.id.widget_btn_add,
                        buildLaunchPendingIntent(context, 101, ACTION_QUICK_ADD)
                    )
                    views.setOnClickPendingIntent(
                        R.id.widget_btn_scan,
                        buildLaunchPendingIntent(context, 102, ACTION_QUICK_SCAN)
                    )

                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            } catch (_: Exception) {
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun buildLaunchPendingIntent(context: Context, requestCode: Int, action: String?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (action != null) putExtra(EXTRA_WIDGET_ACTION, action)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
