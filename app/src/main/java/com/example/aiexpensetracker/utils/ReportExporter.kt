package com.example.aiexpensetracker.utils

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.example.aiexpensetracker.database.ExpenseEntity
import com.example.aiexpensetracker.viewmodel.AccountBalance
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReportExporter {

    fun filterExpensesByRange(
        expenses: List<ExpenseEntity>,
        startMillis: Long?,
        endMillis: Long?
    ): List<ExpenseEntity> {
        return expenses.filter { exp ->
            val afterStart = startMillis == null || exp.timestamp >= startMillis
            val beforeEnd = endMillis == null || exp.timestamp <= endMillis
            afterStart && beforeEnd
        }.sortedByDescending { it.timestamp }
    }

    fun csvEscape(raw: String): String {
        val cleaned = raw.replace("\r\n", " | ").replace("\n", " | ").replace("\r", " ")
        return if (cleaned.contains(',') || cleaned.contains('"')) {
            "\"${cleaned.replace("\"", "\"\"")}\""
        } else {
            cleaned
        }
    }

    fun exportCsvReport(
        context: Context,
        uri: Uri,
        expenses: List<ExpenseEntity>,
        accountBalances: List<AccountBalance>,
        rangeLabel: String
    ) {
        val totalIncome = expenses.filter { it.type == "INCOME" }.sumOf { it.amount }
        val totalExpense = expenses.filter { it.type == "EXPENSE" }.sumOf { it.amount }
        val netCashflow = totalIncome - totalExpense
        val pendingClaims = expenses.filter { it.claimStatus == 1 }.sumOf { it.amount }
        val totalWorth = accountBalances.sumOf { it.balance }
        val generatedAt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        val rowFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

        val categoryStats = expenses.filter { it.type == "EXPENSE" }
            .groupBy { it.category }
            .mapValues { it.value.sumOf { e -> e.amount } }
            .entries
            .sortedByDescending { it.value }

        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
            writer.write("\ufeff")
            // Executive Summary Block
            writer.write("FINORA FINANCIAL REPORT\n")
            writer.write("Period,${csvEscape(rangeLabel)}\n")
            writer.write("Generated At,${csvEscape(generatedAt)}\n")
            writer.write("Total Income (MYR),${String.format(Locale.US, "%.2f", totalIncome)}\n")
            writer.write("Total Expense (MYR),${String.format(Locale.US, "%.2f", totalExpense)}\n")
            writer.write("Net Cashflow (MYR),${String.format(Locale.US, "%.2f", netCashflow)}\n")
            writer.write("Pending Reimbursements (MYR),${String.format(Locale.US, "%.2f", pendingClaims)}\n")
            writer.write("Current Net Worth (MYR),${String.format(Locale.US, "%.2f", totalWorth)}\n")
            writer.write("\n")

            // Category Breakdown
            writer.write("CATEGORY BREAKDOWN\n")
            writer.write("Category,Amount (MYR),Share\n")
            categoryStats.forEach { (cat, amt) ->
                val share = if (totalExpense > 0) (amt / totalExpense) * 100.0 else 0.0
                writer.write("${csvEscape(cat)},${String.format(Locale.US, "%.2f", amt)},${String.format(Locale.US, "%.1f%%", share)}\n")
            }
            writer.write("\n")

            // Itemized Ledger
            writer.write("ITEMIZED TRANSACTIONS\n")
            writer.write("ID,DATE_TIME,TYPE,MERCHANT,CATEGORY,AMOUNT_MYR,CURRENCY,ORIGINAL_AMOUNT,ACCOUNT,TARGET_ACCOUNT,CLAIM_STATUS,SOURCE,NOTE\n")
            expenses.forEach { e ->
                val origAmtStr = e.originalAmount?.let { String.format(Locale.US, "%.2f", it) } ?: ""
                val claimStr = when (e.claimStatus) {
                    1 -> "PENDING"
                    2 -> "SETTLED"
                    else -> ""
                }
                val cleanNote = e.note.replace(Regex("""\[Meta].*"""), "").trim()
                val cols = listOf(
                    e.id.toString(),
                    rowFmt.format(Date(e.timestamp)),
                    e.type,
                    csvEscape(e.merchant),
                    csvEscape(e.category),
                    String.format(Locale.US, "%.2f", e.amount),
                    e.currency,
                    origAmtStr,
                    csvEscape(e.accountName),
                    csvEscape(e.targetAccountName.orEmpty()),
                    claimStr,
                    e.recordSource,
                    csvEscape(cleanNote)
                )
                writer.write(cols.joinToString(","))
                writer.write("\n")
            }
        }
    }

    /**
     * Interactive, self-contained HTML statement (works offline in any browser, easy to share):
     * month tabs, donut chart by category, tap a category / bill for full details.
     * Balance adjustments and account balances are intentionally left out.
     */
    fun exportHtmlReport(
        context: Context,
        uri: Uri,
        expenses: List<ExpenseEntity>,
        rangeLabel: String,
        isZh: Boolean,
        accountBalances: List<AccountBalance> = emptyList()
    ) {
        val ymFmt = SimpleDateFormat("yyyy-MM", Locale.US)
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val timeFmt = SimpleDateFormat("HH:mm", Locale.US)
        val arr = org.json.JSONArray()
        expenses
            .filter { it.type == "EXPENSE" || it.type == "INCOME" || it.type == "TRANSFER" }
            .sortedByDescending { it.timestamp }
            .forEach { e ->
                val d = Date(e.timestamp)
                arr.put(
                    org.json.JSONObject().apply {
                        put("ym", ymFmt.format(d))
                        put("date", dateFmt.format(d))
                        put("time", timeFmt.format(d))
                        put("type", e.type)
                        put("merchant", e.merchant)
                        put("category", if (e.type == "TRANSFER") "Transfer" else e.category)
                        put("amount", e.amount)
                        put("currency", e.currency)
                        put("orig", e.originalAmount ?: org.json.JSONObject.NULL)
                        put("account", e.accountName)
                        put("target", e.targetAccountName ?: org.json.JSONObject.NULL)
                        put("note", e.note.replace(Regex("""\[Meta].*"""), "").trim())
                        put("claim", e.claimStatus)
                        put("source", e.recordSource)
                    }
                )
            }
        val data = org.json.JSONObject().apply {
            put("lang", if (isZh) "zh" else "en")
            put("range", rangeLabel)
            put("generated", SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date()))
            put("tx", arr)
            put(
                "accounts",
                org.json.JSONArray().also { a ->
                    accountBalances.forEach {
                        a.put(org.json.JSONObject().put("name", it.name).put("balance", it.balance))
                    }
                }
            )
        }
        // "</" would end the <script> tag early; U+2028/2029 break old JS parsers.
        val safeJson = data.toString()
            .replace("</", "<\\/")
            .replace("\u2028", "\\u2028")
            .replace("\u2029", "\\u2029")
        val template = context.assets.open("report_template.html").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val html = template.replace("__FINORA_DATA__", safeJson)
        context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter(Charsets.UTF_8)?.use { it.write(html) }
            ?: throw IllegalStateException("Cannot open output file")
    }

    fun exportPdfFinancialReport(
        context: Context,
        uri: Uri,
        expenses: List<ExpenseEntity>,
        accountBalances: List<AccountBalance>,
        rangeLabel: String
    ) {
        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f
        val contentWidth = pageWidth - margin * 2

        val totalIncome = expenses.filter { it.type == "INCOME" }.sumOf { it.amount }
        val totalExpense = expenses.filter { it.type == "EXPENSE" }.sumOf { it.amount }
        val netCashflow = totalIncome - totalExpense
        val pendingClaims = expenses.filter { it.claimStatus == 1 }.sumOf { it.amount }
        val generatedAt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        val rowFmt = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())

        val categoryStats = expenses.filter { it.type == "EXPENSE" }
            .groupBy { it.category }
            .mapValues { it.value.sumOf { e -> e.amount } }
            .entries
            .sortedByDescending { it.value }
            .take(6)

        val document = PdfDocument()

        val headerBgPaint = Paint().apply { color = Color.parseColor("#121215") }
        val cardBgPaint = Paint().apply { color = Color.parseColor("#F6F7F9") }
        val hairlinePaint = Paint().apply { color = Color.parseColor("#E1E4EA"); strokeWidth = 1f }
        val stripePaint = Paint().apply { color = Color.parseColor("#FAFBFD") }
        val barTrackPaint = Paint().apply { color = Color.parseColor("#E6E8EE") }
        val barFillPaint = Paint().apply { color = Color.parseColor("#2A5C82") }
        val goldPaint = Paint().apply { color = Color.parseColor("#C59E52") }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B5B9C4")
            textSize = 9.5f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#18191E")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7080")
            textSize = 8.5f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#14151A")
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#22242C")
            textSize = 8.8f
        }
        val amountRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 8.8f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val tableHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#565B6B")
            textSize = 8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        var pageNum = 1
        var currentPage = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas: Canvas = currentPage.canvas

        // Page 1 Header Banner
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 92f, headerBgPaint)
        canvas.drawRect(margin, 24f, margin + 4f, 68f, goldPaint)
        canvas.drawText("FINORA · FINANCIAL STATEMENT", margin + 14f, 43f, titlePaint)
        canvas.drawText("Period: $rangeLabel    |    Generated: $generatedAt", margin + 14f, 62f, subtitlePaint)

        var y = 114f

        // Executive KPI Row
        val kpiGap = 10f
        val kpiWidth = (contentWidth - kpiGap * 3) / 4f
        val kpis = listOf(
            Triple("TOTAL INCOME", "RM ${String.format(Locale.US, "%,.2f", totalIncome)}", "#1B7A4E"),
            Triple("TOTAL EXPENSE", "RM ${String.format(Locale.US, "%,.2f", totalExpense)}", "#B93D38"),
            Triple("NET CASHFLOW", "${if (netCashflow >= 0) "+" else "-"}RM ${String.format(Locale.US, "%,.2f", kotlin.math.abs(netCashflow))}", "#14151A"),
            Triple("PENDING CLAIMS", "RM ${String.format(Locale.US, "%,.2f", pendingClaims)}", "#9E782B")
        )
        kpis.forEachIndexed { idx, (label, valStr, colorHex) ->
            val left = margin + idx * (kpiWidth + kpiGap)
            canvas.drawRoundRect(RectF(left, y, left + kpiWidth, y + 52f), 6f, 6f, cardBgPaint)
            canvas.drawText(label, left + 10f, y + 19f, labelPaint)
            valuePaint.color = Color.parseColor(colorHex)
            canvas.drawText(valStr, left + 10f, y + 39f, valuePaint)
        }
        valuePaint.color = Color.parseColor("#14151A")
        y += 74f

        // Two-Column Summary: Category Breakdown & Account Balances
        val colWidth = (contentWidth - 20f) / 2f
        canvas.drawText("EXPENSE BY CATEGORY", margin, y, sectionPaint)
        canvas.drawText("ACCOUNT BALANCES", margin + colWidth + 20f, y, sectionPaint)
        y += 14f

        val catStartY = y
        if (categoryStats.isEmpty()) {
            canvas.drawText("No expense records in period.", margin, y + 10f, labelPaint)
            y += 22f
        } else {
            categoryStats.forEach { (cat, amt) ->
                val ratio = if (totalExpense > 0) (amt / totalExpense).toFloat().coerceIn(0f, 1f) else 0f
                val pct = if (totalExpense > 0) (amt / totalExpense) * 100.0 else 0.0
                canvas.drawText(cat.take(18), margin, y + 8f, bodyPaint)
                val rightAmt = Paint(amountRightPaint).apply { color = Color.parseColor("#22242C") }
                canvas.drawText(
                    "RM ${String.format(Locale.US, "%,.2f", amt)} (${String.format(Locale.US, "%.0f%%", pct)})",
                    margin + colWidth,
                    y + 8f,
                    rightAmt
                )
                y += 13f
                canvas.drawRoundRect(RectF(margin, y, margin + colWidth, y + 4f), 2f, 2f, barTrackPaint)
                canvas.drawRoundRect(RectF(margin, y, margin + colWidth * ratio, y + 4f), 2f, 2f, barFillPaint)
                y += 11f
            }
        }

        var accY = catStartY
        val accLeft = margin + colWidth + 20f
        accountBalances.take(6).forEach { acc ->
            canvas.drawText(acc.name.take(20), accLeft, accY + 8f, bodyPaint)
            val rightAmt = Paint(amountRightPaint).apply { color = Color.parseColor("#22242C") }
            canvas.drawText("RM ${String.format(Locale.US, "%,.2f", acc.balance)}", accLeft + colWidth, accY + 8f, rightAmt)
            accY += 16f
            canvas.drawLine(accLeft, accY - 4f, accLeft + colWidth, accY - 4f, hairlinePaint)
        }

        y = maxOf(y, accY) + 20f

        fun drawTableHeader(atY: Float): Float {
            canvas.drawText("TRANSACTION LEDGER (${expenses.size} ITEMS)", margin, atY, sectionPaint)
            val headerY = atY + 18f
            canvas.drawText("DATE", margin, headerY, tableHeaderPaint)
            canvas.drawText("MERCHANT / DETAILS", margin + 72f, headerY, tableHeaderPaint)
            canvas.drawText("CATEGORY", margin + 275f, headerY, tableHeaderPaint)
            canvas.drawText("ACCOUNT", margin + 355f, headerY, tableHeaderPaint)
            val rightHdr = Paint(tableHeaderPaint).apply { textAlign = Paint.Align.RIGHT }
            canvas.drawText("AMOUNT (MYR)", margin + contentWidth, headerY, rightHdr)
            canvas.drawLine(margin, headerY + 6f, margin + contentWidth, headerY + 6f, hairlinePaint)
            return headerY + 18f
        }

        fun drawFooter() {
            val footerY = pageHeight - 24f
            canvas.drawLine(margin, footerY - 12f, margin + contentWidth, footerY - 12f, hairlinePaint)
            canvas.drawText("Finora Personal Finance Statement", margin, footerY, labelPaint)
            val rightFoot = Paint(labelPaint).apply { textAlign = Paint.Align.RIGHT }
            canvas.drawText("Page $pageNum", margin + contentWidth, footerY, rightFoot)
        }

        y = drawTableHeader(y)

        expenses.forEachIndexed { idx, exp ->
            if (y > pageHeight - 48f) {
                drawFooter()
                document.finishPage(currentPage)
                pageNum++
                currentPage = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = currentPage.canvas
                y = drawTableHeader(48f)
            }

            if (idx % 2 == 1) {
                canvas.drawRect(margin, y - 11f, margin + contentWidth, y + 7f, stripePaint)
            }

            val dateStr = rowFmt.format(Date(exp.timestamp))
            val merchText = buildString {
                append(exp.merchant.take(28))
                if (exp.currency != "MYR" && exp.originalAmount != null) {
                    append(" (${exp.currency} ${String.format(Locale.US, "%.2f", exp.originalAmount)})")
                }
            }.take(36)

            canvas.drawText(dateStr, margin, y, bodyPaint)
            canvas.drawText(merchText, margin + 72f, y, bodyPaint)
            canvas.drawText(exp.category.take(14), margin + 275f, y, bodyPaint)
            canvas.drawText(exp.accountName.take(14), margin + 355f, y, bodyPaint)

            val prefix = when (exp.type) {
                "INCOME" -> "+"
                "TRANSFER" -> ""
                "ADJUST" -> if (exp.amount > 0) "+" else ""
                else -> "-"
            }
            amountRightPaint.color = when (exp.type) {
                "INCOME" -> Color.parseColor("#1B7A4E")
                "TRANSFER", "ADJUST" -> Color.parseColor("#2A5C82")
                else -> Color.parseColor("#14151A")
            }
            canvas.drawText("$prefix${String.format(Locale.US, "%,.2f", exp.amount)}", margin + contentWidth, y, amountRightPaint)
            y += 18f
        }

        drawFooter()
        document.finishPage(currentPage)

        context.contentResolver.openOutputStream(uri)?.use { out ->
            document.writeTo(out)
        }
        document.close()
    }
}
