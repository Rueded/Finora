package com.example.aiexpensetracker.ui.screens.add

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardHide
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.aiexpensetracker.R
import com.example.aiexpensetracker.database.ExpenseEntity
import com.example.aiexpensetracker.network.ReceiptAnalysis
import com.example.aiexpensetracker.ui.components.FinoraCard
import com.example.aiexpensetracker.ui.theme.FinoraNumericStyles
import com.example.aiexpensetracker.ui.theme.LocalFinoraColors
import com.example.aiexpensetracker.utils.CurrencyConverter
import com.example.aiexpensetracker.viewmodel.BreakdownItem
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

private data class TaxOption(val name: String, val rate: Double, val isCustom: Boolean = false)

fun evaluateAmountExpression(raw: String): Double? {
    val expr = raw.replace(" ", "").replace("×", "*").replace("÷", "/")
    if (expr.isBlank()) return null
    expr.toDoubleOrNull()?.let { return it }
    return try {
        val tokens = Regex("""\d+(?:\.\d+)?|[+\-*/]""").findAll(expr).map { it.value }.toList()
        if (tokens.isEmpty()) return null
        val values = mutableListOf<Double>()
        val ops = mutableListOf<Char>()
        var i = 0
        while (i < tokens.size) {
            val t = tokens[i]
            val num = t.toDoubleOrNull()
            if (num != null) {
                if (ops.isNotEmpty() && (ops.last() == '*' || ops.last() == '/')) {
                    val op = ops.removeAt(ops.lastIndex)
                    val prev = values.removeAt(values.lastIndex)
                    values.add(if (op == '*') prev * num else if (num != 0.0) prev / num else 0.0)
                } else {
                    values.add(num)
                }
            } else if (t.length == 1 && t[0] in charArrayOf('+', '-', '*', '/')) {
                ops.add(t[0])
            }
            i++
        }
        var acc = values.firstOrNull() ?: return null
        for (idx in ops.indices) {
            val rhs = values.getOrNull(idx + 1) ?: break
            acc = if (ops[idx] == '+') acc + rhs else acc - rhs
        }
        acc.takeIf { it.isFinite() && it >= 0.0 }
    } catch (_: Exception) {
        null
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AddExpenseSheet(
    expenseToEdit: ExpenseEntity? = null,
    scannedReceipt: ReceiptAnalysis? = null,
    scannedImageUri: String? = null,
    accountList: List<String>,
    currencyRates: Map<String, Double> = CurrencyConverter.DEFAULT_RATES_TO_MYR,
    onScanCamera: (() -> Unit)? = null,
    onScanGallery: (() -> Unit)? = null,
    onInferCategory: (suspend (String, String) -> String)? = null,
    onParseNote: ((String, (com.example.aiexpensetracker.network.NoteItemsResult?) -> Unit) -> Unit)? = null,
    onCheckDuplicate: (suspend (String, Double, Long, Int) -> Boolean)? = null,
    onDeleteExpense: ((ExpenseEntity) -> Unit)? = null,
    onDismiss: () -> Unit,
    onConfirm: (Double, String, String, String, Long, String, String, String?, String?, String, Double?, Int) -> Unit
) {
    val isPersistedEdit = expenseToEdit != null && expenseToEdit.id != 0
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val haptic = LocalHapticFeedback.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val prefs = remember { context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE) }
    val semantics = LocalFinoraColors.current
    var showDraftConfirmDialog by remember { mutableStateOf(false) }
    var showRawNotification by remember { mutableStateOf(false) }
    var pendingDuplicateAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val defaultTaxes = remember {
        listOf(TaxOption("SST 6%", 0.06), TaxOption("SST 8%", 0.08), TaxOption("Svc 10%", 0.10))
    }
    val savedCustomTaxes = remember {
        prefs.getStringSet("custom_taxes", emptySet())
            ?.mapNotNull {
                val parts = it.split("|")
                if (parts.size == 2) parts[1].toDoubleOrNull()?.let { rate -> TaxOption(parts[0], rate, true) } else null
            } ?: emptyList()
    }
    val allAvailableTaxes = remember(savedCustomTaxes) { (defaultTaxes + savedCustomTaxes).toMutableStateList() }
    val selectedTaxes = remember { mutableStateListOf<TaxOption>() }
    var showAddTaxDialog by remember { mutableStateOf(false) }
    var taxToDelete by remember { mutableStateOf<TaxOption?>(null) }
    var isRoundingEnabled by remember { mutableStateOf(false) }
    var showTaxPanel by remember { mutableStateOf(false) }

    var selectedCurrency by remember { mutableStateOf(expenseToEdit?.currency ?: "MYR") }
    var showCurrencyMenu by remember { mutableStateOf(false) }
    var claimStatus by remember { mutableStateOf(expenseToEdit?.claimStatus ?: 0) }
    var splitCount by remember { mutableStateOf(1) }
    var splitAdvanceClaim by remember { mutableStateOf(false) }
    var amountStr by remember {
        mutableStateOf(
            when {
                expenseToEdit != null && expenseToEdit.currency != "MYR" && expenseToEdit.originalAmount != null ->
                    String.format(Locale.US, "%.2f", expenseToEdit.originalAmount)
                expenseToEdit != null -> String.format(Locale.US, "%.2f", expenseToEdit.amount)
                scannedReceipt != null -> String.format(Locale.US, "%.2f", scannedReceipt.totalAmount)
                else -> ""
            }
        )
    }
    var merchant by remember { mutableStateOf(expenseToEdit?.merchant ?: scannedReceipt?.merchant ?: "") }
    var selectedType by remember { mutableStateOf(expenseToEdit?.type ?: "EXPENSE") }
    var selectedCategory by remember { mutableStateOf(expenseToEdit?.category ?: "") }
    var currentImagePath by remember { mutableStateOf(expenseToEdit?.imagePath ?: scannedImageUri) }
    var showFullImage by remember { mutableStateOf(false) }

    val safeAccountList = if (accountList.isEmpty()) listOf("Cash") else accountList
    var selectedAccount by remember { mutableStateOf(expenseToEdit?.accountName ?: safeAccountList[0]) }
    var selectedTargetAccount by remember {
        mutableStateOf(expenseToEdit?.targetAccountName ?: safeAccountList.getOrElse(1) { safeAccountList[0] })
    }

    val initialTime = expenseToEdit?.timestamp ?: scannedReceipt?.date ?: System.currentTimeMillis()
    val calendar = remember { Calendar.getInstance().apply { timeInMillis = initialTime } }
    var displayDateMillis by remember { mutableStateOf(initialTime) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showNewCategoryDialog by remember { mutableStateOf(false) }
    var categoryToDelete by remember { mutableStateOf<String?>(null) }

    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) currentImagePath = uri.toString()
    }

    val breakdownItems = remember { mutableStateListOf<BreakdownItem>() }
    var showDetails by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var isDraftRestored by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (expenseToEdit == null && scannedReceipt == null) {
            val rawDraft = prefs.getString("manual_expense_draft_json", null)
            if (!rawDraft.isNullOrBlank()) {
                try {
                    val obj = org.json.JSONObject(rawDraft)
                    amountStr = obj.optString("amount", "")
                    merchant = obj.optString("merchant", "")
                    selectedType = obj.optString("type", "EXPENSE")
                    selectedCategory = obj.optString("category", "")
                    selectedCurrency = obj.optString("currency", "MYR")
                    val acc = obj.optString("account", "")
                    if (acc in safeAccountList) selectedAccount = acc
                    val tAcc = obj.optString("targetAccount", "")
                    if (tAcc in safeAccountList) selectedTargetAccount = tAcc
                    note = obj.optString("note", "")
                    claimStatus = obj.optInt("claimStatus", 0)
                    isDraftRestored = amountStr.isNotBlank() || merchant.isNotBlank() || note.isNotBlank()
                } catch (_: Exception) {
                    prefs.edit().remove("manual_expense_draft_json").apply()
                }
            }
        }
    }

    fun hasUnsavedManualInput(): Boolean =
        !isPersistedEdit && scannedReceipt == null &&
            (amountStr.isNotBlank() || merchant.isNotBlank() || note.isNotBlank())

    fun saveDraftAndDismiss() {
        val obj = org.json.JSONObject().apply {
            put("amount", amountStr)
            put("merchant", merchant)
            put("type", selectedType)
            put("category", selectedCategory)
            put("currency", selectedCurrency)
            put("account", selectedAccount)
            put("targetAccount", selectedTargetAccount)
            put("note", note)
            put("claimStatus", claimStatus)
        }
        prefs.edit().putString("manual_expense_draft_json", obj.toString()).apply()
        val isZhDraft = Locale.getDefault().language == "zh"
        Toast.makeText(context, if (isZhDraft) "已存为草稿" else "Saved as draft", Toast.LENGTH_SHORT).show()
        showDraftConfirmDialog = false
        onDismiss()
    }

    fun discardAndDismiss() {
        prefs.edit().remove("manual_expense_draft_json").apply()
        showDraftConfirmDialog = false
        onDismiss()
    }

    fun attemptClose() {
        keyboardController?.hide()
        focusManager.clearFocus()
        if (hasUnsavedManualInput()) {
            showDraftConfirmDialog = true
        } else {
            onDismiss()
        }
    }

    LaunchedEffect(expenseToEdit) {
        expenseToEdit?.let {
            selectedCurrency = it.currency.ifBlank { "MYR" }
            claimStatus = it.claimStatus
            val displayVal = if (selectedCurrency != "MYR" && it.originalAmount != null) it.originalAmount else it.amount
            amountStr = String.format(Locale.US, "%.2f", displayVal)
            merchant = it.merchant
            selectedType = it.type
            selectedCategory = it.category
            selectedAccount = it.accountName
            displayDateMillis = it.timestamp
            calendar.timeInMillis = it.timestamp
            currentImagePath = it.imagePath
            if (it.type == "TRANSFER") {
                selectedTargetAccount = it.targetAccountName ?: (accountList.getOrNull(1) ?: accountList.getOrNull(0) ?: "Cash")
            }

            val fullNote = it.note
            val metaRegex = Regex("""\[Meta](.*)""")
            val metaMatch = metaRegex.find(fullNote)
            if (metaMatch != null) {
                showTaxPanel = true
                val metaContent = metaMatch.groupValues[1]
                metaContent.split(";").forEach { part ->
                    if (part.startsWith("Taxes:")) {
                        val taxesStr = part.removePrefix("Taxes:")
                        if (taxesStr.isNotBlank()) {
                            taxesStr.split(",").forEach { t ->
                                val tParts = t.split("|")
                                if (tParts.size == 2) {
                                    val tName = tParts[0]
                                    val tRate = tParts[1].toDoubleOrNull() ?: 0.0
                                    val existing = allAvailableTaxes.find { at -> at.name == tName && abs(at.rate - tRate) < 0.001 }
                                    if (existing != null) {
                                        if (!selectedTaxes.contains(existing)) selectedTaxes.add(existing)
                                    } else {
                                        val tempTax = TaxOption(tName, tRate, true)
                                        if (!allAvailableTaxes.contains(tempTax)) allAvailableTaxes.add(tempTax)
                                        selectedTaxes.add(tempTax)
                                    }
                                }
                            }
                        }
                    } else if (part.startsWith("Rounding:")) {
                        isRoundingEnabled = part.removePrefix("Rounding:").toBoolean()
                    }
                }
            }

            val cleanNote = fullNote.replace(metaRegex, "").trim()
            if (cleanNote.contains("[Details]")) {
                showDetails = true
                note = cleanNote.substringBefore("[Details]").trim()
                val detailsPart = cleanNote.substringAfter("[Details]")
                val qtyRegex = Regex("""-\s*(\d+)x\s+(.+?):\s*(\d+(?:\.\d{1,2})?)""")
                val oldRegex = Regex("""-\s*(.+?):\s*(\d+(?:\.\d{1,2})?)""")
                detailsPart.split("\n").forEach { line ->
                    val qtyMatch = qtyRegex.find(line.trim())
                    if (qtyMatch != null) {
                        val (qtyStr, name, price) = qtyMatch.destructured
                        breakdownItems.add(BreakdownItem(name, price, true, qtyStr.toIntOrNull() ?: 1))
                    } else {
                        val oldMatch = oldRegex.find(line.trim())
                        if (oldMatch != null) {
                            val (name, price) = oldMatch.destructured
                            breakdownItems.add(BreakdownItem(name, price, true, 1))
                        }
                    }
                }
            } else {
                note = cleanNote
            }
        }
    }

    LaunchedEffect(scannedReceipt) {
        if (scannedReceipt != null && expenseToEdit == null) {
            amountStr = String.format(Locale.US, "%.2f", scannedReceipt.totalAmount)
            merchant = scannedReceipt.merchant
            displayDateMillis = scannedReceipt.date
            calendar.timeInMillis = scannedReceipt.date
            if (scannedImageUri != null) currentImagePath = scannedImageUri

            if (scannedReceipt.items.isNotEmpty()) {
                showDetails = true
                breakdownItems.clear()
                scannedReceipt.items.forEach {
                    breakdownItems.add(BreakdownItem(it.name, it.price.toString(), true, it.qty))
                }
            }

            selectedTaxes.clear()
            scannedReceipt.detectedRates.forEach { detectedRate ->
                val match = allAvailableTaxes.find { abs(it.rate - detectedRate) < 0.001 }
                if (match != null && !selectedTaxes.contains(match)) {
                    selectedTaxes.add(match)
                }
            }
            isRoundingEnabled = scannedReceipt.hasRounding
            if (selectedTaxes.isNotEmpty() || isRoundingEnabled) showTaxPanel = true

            val detectedRaw = scannedReceipt.paymentMethod
            val detected = detectedRaw.lowercase().replace(" ", "")
            if (detectedRaw != "Unknown") {
                Toast.makeText(context, context.getString(R.string.toast_ai_pay_detected, detectedRaw), Toast.LENGTH_SHORT).show()
            }
            if (detected.isNotBlank() && detected != "unknown") {
                val keywords = mapOf(
                    "touch" to listOf("tng", "touch", "一触即通"),
                    "tng" to listOf("tng", "touch"),
                    "ewallet" to listOf("tng", "touch", "grab", "pay", "电子钱包", "ewallet"),
                    "grab" to listOf("grab"),
                    "maybank" to listOf("maybank", "mae", "m2u"),
                    "mae" to listOf("maybank", "mae"),
                    "cimb" to listOf("cimb"),
                    "public" to listOf("public", "pbe", "大众"),
                    "hong" to listOf("hong", "hlb", "丰隆"),
                    "rhb" to listOf("rhb"),
                    "qr" to listOf("qr", "duitnow", "tng", "mae"),
                    "duitnow" to listOf("duitnow", "qr", "tng", "mae", "maybank"),
                    "visa" to listOf("card", "credit", "debit", "visa", "bank"),
                    "master" to listOf("card", "credit", "debit", "master", "bank"),
                    "cash" to listOf("cash", "tunai", "money", "现金"),
                    "tunai" to listOf("cash", "tunai", "money")
                )
                val bestMatch = safeAccountList.find { userAcc ->
                    val acc = userAcc.lowercase().replace(" ", "")
                    val directMatch = acc.contains(detected) || detected.contains(acc)
                    val dictMatch = keywords.any { (aiKey, targetKeys) ->
                        detected.contains(aiKey) && targetKeys.any { acc.contains(it) }
                    }
                    directMatch || dictMatch
                }
                if (bestMatch != null) selectedAccount = bestMatch
            }
        }
    }

    fun calculateTotalFromItems(): Double =
        breakdownItems.filter { it.isChecked }.sumOf { it.price.toDoubleOrNull() ?: 0.0 }

    val totalTaxRate = if (selectedType == "EXPENSE") selectedTaxes.sumOf { it.rate } else 0.0
    fun getTaxForAmount(amt: Double): Double = amt * totalTaxRate
    fun roundTo5Sen(value: Double): Double = (value * 20.0).roundToInt() / 20.0

    LaunchedEffect(selectedTaxes.size, breakdownItems.toList(), isRoundingEnabled) {
        val subtotal = calculateTotalFromItems()
        if (subtotal > 0 && showDetails) {
            var finalTotal = subtotal * (1 + totalTaxRate)
            if (isRoundingEnabled) finalTotal = roundTo5Sen(finalTotal)
            amountStr = String.format(Locale.US, "%.2f", finalTotal)
        }
    }

    var isParsingNote by remember { mutableStateOf(false) }

    fun applyParsedItems(res: com.example.aiexpensetracker.network.NoteItemsResult?) {
        if (res == null || res.items.isEmpty()) {
            Toast.makeText(context, context.getString(R.string.toast_parse_fail), Toast.LENGTH_SHORT).show()
            return
        }
        res.items.forEach {
            breakdownItems.add(BreakdownItem(it.name, String.format(Locale.US, "%.2f", it.price), true, it.qty))
        }
        showDetails = true
        note = res.leftoverNote
        val grandTotal = calculateTotalFromItems()
        if (grandTotal > 0) {
            var finalTotal = grandTotal * (1 + totalTaxRate)
            if (isRoundingEnabled) finalTotal = roundTo5Sen(finalTotal)
            amountStr = String.format(Locale.US, "%.2f", finalTotal)
        }
        Toast.makeText(context, context.getString(R.string.toast_parse_success, res.items.size), Toast.LENGTH_SHORT).show()
    }

    // AI understands the note first (any language / wording); the offline parser is only the fallback.
    fun parseNoteToItems() {
        if (note.isBlank() || isParsingNote) return
        val snapshot = note
        if (onParseNote == null) {
            applyParsedItems(com.example.aiexpensetracker.utils.NoteItemParser.parse(snapshot))
            return
        }
        isParsingNote = true
        onParseNote(snapshot) { ai ->
            isParsingNote = false
            applyParsedItems(ai ?: com.example.aiexpensetracker.utils.NoteItemParser.parse(snapshot))
        }
    }

    // Always edit the LATEST item from the list. The old code copied the `item` captured by the lambda of the
    // last composition; when taps arrive faster than the (large) sheet recomposes, that copy is stale and
    // silently overwrites the previous tap - so ten taps could end up as one.
    fun editItem(index: Int, change: (BreakdownItem) -> BreakdownItem) {
        if (index !in breakdownItems.indices) return
        breakdownItems[index] = change(breakdownItems[index])
    }

    fun updateItemQty(index: Int, newQty: Int) {
        if (index !in breakdownItems.indices || newQty < 1) return
        val item = breakdownItems[index]
        val currentTotal = item.price.toDoubleOrNull() ?: 0.0
        if (currentTotal <= 0.0) {
            // No price yet: just change the count, don't overwrite what the user is typing.
            breakdownItems[index] = item.copy(qty = newQty)
            return
        }
        val unitPrice = currentTotal / item.qty.coerceAtLeast(1)
        breakdownItems[index] = item.copy(qty = newQty, price = String.format(Locale.US, "%.2f", unitPrice * newQty))
    }

    fun stepItemQty(index: Int, delta: Int) {
        if (index !in breakdownItems.indices) return
        updateItemQty(index, breakdownItems[index].qty + delta)
    }

    val defaultExpenseCategories = listOf(
        stringResource(R.string.cat_food), stringResource(R.string.cat_transport),
        stringResource(R.string.cat_shopping), stringResource(R.string.cat_entertainment),
        stringResource(R.string.cat_home), stringResource(R.string.cat_medical),
        stringResource(R.string.cat_other)
    )
    val defaultIncomeCategories = listOf(
        stringResource(R.string.cat_salary), stringResource(R.string.cat_bonus),
        stringResource(R.string.cat_allowance), stringResource(R.string.cat_investment),
        stringResource(R.string.cat_red_packet), stringResource(R.string.cat_other)
    )

    val currentPrefKey = if (selectedType == "EXPENSE") "custom_cat_expense" else "custom_cat_income"
    val deletedDefaultKey = if (selectedType == "EXPENSE") "deleted_default_exp" else "deleted_default_inc"

    val deletedDefaults = remember(selectedType, categoryToDelete) {
        prefs.getStringSet(deletedDefaultKey, emptySet()) ?: emptySet()
    }
    val savedCustomCategories = remember(selectedType, showNewCategoryDialog, categoryToDelete) {
        prefs.getStringSet(currentPrefKey, emptySet())?.toList() ?: emptyList()
    }
    val currentDefaultList = (if (selectedType == "EXPENSE") defaultExpenseCategories else defaultIncomeCategories)
        .filter { it !in deletedDefaults }
    val categoryList = remember(selectedType, savedCustomCategories, currentDefaultList) {
        (currentDefaultList + savedCustomCategories).toMutableStateList()
    }

    var userPickedCategory by remember { mutableStateOf(isPersistedEdit) }

    LaunchedEffect(selectedType) {
        if (selectedType != "TRANSFER" && categoryList.isNotEmpty() && selectedCategory !in categoryList) {
            selectedCategory = categoryList.first()
        }
    }

    LaunchedEffect(merchant, selectedType) {
        if (!isPersistedEdit && !userPickedCategory && onInferCategory != null && selectedType != "TRANSFER" && merchant.trim().length >= 2) {
            val inferred = onInferCategory(merchant, selectedType)
            if (inferred in categoryList) {
                selectedCategory = inferred
            }
        }
    }

    BackHandler {
        when {
            showDraftConfirmDialog -> showDraftConfirmDialog = false
            pendingDuplicateAction != null -> pendingDuplicateAction = null
            showAddTaxDialog -> showAddTaxDialog = false
            categoryToDelete != null -> categoryToDelete = null
            showDatePicker -> showDatePicker = false
            showTimePicker -> showTimePicker = false
            showFullImage -> showFullImage = false
            isImeVisible -> {
                keyboardController?.hide()
                focusManager.clearFocus()
            }
            else -> attemptClose()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (isImeVisible) {
                    keyboardController?.hide()
                    focusManager.clearFocus()
                } else {
                    attemptClose()
                }
            }
    ) {
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = 760.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {},
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            border = BorderStroke(1.dp, semantics.hairline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                // Drag Handle + Swipe-down to dismiss cleanly (only when keyboard is not targeted)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(isImeVisible) {
                            var totalDy = 0f
                            detectVerticalDragGestures(
                                onDragStart = { totalDy = 0f },
                                onVerticalDrag = { _, dy ->
                                    totalDy += dy
                                    if (totalDy > 90f) {
                                        totalDy = -10000f
                                        if (isImeVisible) {
                                            keyboardController?.hide()
                                            focusManager.clearFocus()
                                        } else {
                                            attemptClose()
                                        }
                                    }
                                }
                            )
                        }
                        .padding(top = 10.dp, bottom = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
                    )
                }

                // Top bar: Title + Keyboard Hide (when open) + Scan Receipt Actions + Delete (when editing) + Close
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isPersistedEdit) stringResource(R.string.dialog_edit_title)
                        else stringResource(R.string.dialog_add_title),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    if (isImeVisible) {
                        IconButton(onClick = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                        }) {
                            Icon(Icons.Outlined.KeyboardHide, contentDescription = "Hide keyboard")
                        }
                    }
                if (onScanCamera != null && !isPersistedEdit) {
                    IconButton(onClick = onScanCamera) {
                        Icon(Icons.Outlined.CameraAlt, contentDescription = stringResource(R.string.camera))
                    }
                }
                if (onScanGallery != null && !isPersistedEdit) {
                    IconButton(onClick = onScanGallery) {
                        Icon(Icons.Outlined.Image, contentDescription = stringResource(R.string.gallery))
                    }
                }
                if (isPersistedEdit && onDeleteExpense != null) {
                    IconButton(onClick = { onDeleteExpense(expenseToEdit!!) }) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.btn_delete),
                            tint = semantics.expense
                        )
                    }
                }
                IconButton(onClick = { attemptClose() }) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.btn_cancel))
                }
            }

            if (isDraftRestored) {
                val isZhBanner = Locale.getDefault().language == "zh"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isZhBanner) "已恢复上次草稿" else "Draft restored",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = if (isZhBanner) "清空草稿" else "Clear draft",
                        style = MaterialTheme.typography.labelMedium,
                        color = semantics.expense,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                prefs.edit().remove("manual_expense_draft_json").apply()
                                amountStr = ""
                                merchant = ""
                                note = ""
                                claimStatus = 0
                                isDraftRestored = false
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            HorizontalDivider(color = semantics.hairline)

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Segmented Type Toggle
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, semantics.hairline, RoundedCornerShape(14.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            "EXPENSE" to stringResource(R.string.type_expense),
                            "INCOME" to stringResource(R.string.type_income),
                            "TRANSFER" to stringResource(R.string.type_trans)
                        ).forEach { (typeKey, label) ->
                            val isSelected = selectedType == typeKey
                            val pillBg = when {
                                !isSelected -> Color.Transparent
                                typeKey == "EXPENSE" -> semantics.expenseContainer
                                typeKey == "INCOME" -> semantics.incomeContainer
                                else -> semantics.transferContainer
                            }
                            val pillFg = when {
                                !isSelected -> MaterialTheme.colorScheme.onSurfaceVariant
                                typeKey == "EXPENSE" -> semantics.expense
                                typeKey == "INCOME" -> semantics.income
                                else -> semantics.transfer
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(pillBg)
                                    .clickable {
                                        selectedType = typeKey
                                        if (typeKey != "EXPENSE") selectedTaxes.clear()
                                    }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = pillFg
                                )
                            }
                        }
                    }
                }

                // Hero Amount Box + Quick Increment Pills
                item {
                    val accentAmountColor = when (selectedType) {
                        "INCOME" -> semantics.income
                        "TRANSFER" -> semantics.transfer
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    FinoraCard(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.hint_amount),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, semantics.hairline),
                                    modifier = Modifier
                                        .padding(end = 10.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { showCurrencyMenu = true }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = selectedCurrency,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(Modifier.width(2.dp))
                                        Icon(
                                            Icons.Outlined.KeyboardArrowDown,
                                            contentDescription = "Select currency",
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = showCurrencyMenu,
                                    onDismissRequest = { showCurrencyMenu = false }
                                ) {
                                    CurrencyConverter.SUPPORTED_CURRENCIES.forEach { code ->
                                        DropdownMenuItem(
                                            text = {
                                                val rate = CurrencyConverter.getRateToMyr(code, currencyRates)
                                                val suffix = if (code == "MYR") "Base" else String.format(Locale.US, "≈ RM %.3f", rate)
                                                Text("$code  ·  $suffix")
                                            },
                                            onClick = {
                                                selectedCurrency = code
                                                showCurrencyMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                            BasicTextField(
                                value = amountStr,
                                onValueChange = { input ->
                                    if (input.all { c -> c.isDigit() || c in charArrayOf('.', '+', '-', '*', '/') }) {
                                        amountStr = input
                                    }
                                },
                                textStyle = FinoraNumericStyles.hero.copy(color = accentAmountColor),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                decorationBox = { innerTextField ->
                                    if (amountStr.isEmpty()) {
                                        Text(
                                            text = "0.00",
                                            style = FinoraNumericStyles.hero,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                        )
                                    }
                                    innerTextField()
                                }
                            )
                        }
                        val evaluatedInput = evaluateAmountExpression(amountStr)
                        if (selectedCurrency != "MYR" && evaluatedInput != null && evaluatedInput > 0.0) {
                            val myrPreview = CurrencyConverter.convertToMyr(evaluatedInput, selectedCurrency, currencyRates)
                            val rate = CurrencyConverter.getRateToMyr(selectedCurrency, currencyRates)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "≈ RM ${String.format(Locale.US, "%.2f", myrPreview)}  (1 $selectedCurrency = RM ${String.format(Locale.US, "%.3f", rate)})",
                                style = FinoraNumericStyles.caption,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf("+5", "+10", "+20", "+50")) { chip ->
                                val step = chip.removePrefix("+").toDouble()
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, semantics.hairline),
                                    modifier = Modifier.clickable {
                                        val cur = evaluateAmountExpression(amountStr) ?: 0.0
                                        amountStr = String.format(Locale.US, "%.2f", cur + step)
                                    }
                                ) {
                                    Text(
                                        text = chip,
                                        style = FinoraNumericStyles.caption,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            items(listOf("+", "-", "×", "=")) { op ->
                                Surface(
                                    shape = CircleShape,
                                    color = if (op == "=") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, semantics.hairline),
                                    modifier = Modifier.clickable {
                                        if (op == "=") {
                                            evaluateAmountExpression(amountStr)?.let {
                                                amountStr = String.format(Locale.US, "%.2f", it)
                                            }
                                        } else {
                                            val symbol = if (op == "×") "*" else op
                                            if (amountStr.isNotBlank() && amountStr.last().isDigit()) {
                                                amountStr += symbol
                                            }
                                        }
                                    }
                                ) {
                                    Text(
                                        text = op,
                                        style = FinoraNumericStyles.caption,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Merchant & Account & Category
                item {
                    if (selectedType == "TRANSFER") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(stringResource(R.string.label_from), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            AccountPillRow(safeAccountList, selectedAccount) { selectedAccount = it }
                            Text(stringResource(R.string.label_to), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            AccountPillRow(safeAccountList, selectedTargetAccount) { selectedTargetAccount = it }
                            merchant = "Transfer to $selectedTargetAccount"
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = merchant,
                                onValueChange = { merchant = it },
                                label = { Text(stringResource(R.string.label_merchant)) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = semantics.hairline
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Text(stringResource(R.string.label_account), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            AccountPillRow(safeAccountList, selectedAccount) { selectedAccount = it }

                            Text(stringResource(R.string.label_category), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                items(categoryList) { category ->
                                    val isSelected = selectedCategory == category
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSelected) MaterialTheme.colorScheme.primary else semantics.hairline
                                        ),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .combinedClickable(
                                                onClick = {
                                                    selectedCategory = category
                                                    userPickedCategory = true
                                                },
                                                onLongClick = { categoryToDelete = category }
                                            )
                                    ) {
                                        Text(
                                            text = category,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                                item {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(1.dp, semantics.hairline),
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .clickable { showNewCategoryDialog = true }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Outlined.Add, contentDescription = "Add category", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Date & Time Row
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FinoraCard(
                            modifier = Modifier.weight(1f),
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            onClick = { showDatePicker = true }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.DateRange, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date(displayDateMillis)),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                        FinoraCard(
                            modifier = Modifier.weight(0.7f),
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            onClick = { showTimePicker = true }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Schedule, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(displayDateMillis)),
                                    style = FinoraNumericStyles.row
                                )
                            }
                        }
                    }
                }

                // Tax & Rounding Collapsible Section (for Expenses)
                if (selectedType == "EXPENSE") {
                    item {
                        FinoraCard(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showTaxPanel = !showTaxPanel },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.label_add_tax_header),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = buildString {
                                        if (selectedTaxes.isNotEmpty()) append("${selectedTaxes.size} active")
                                        if (isRoundingEnabled) {
                                            if (isNotEmpty()) append(" · ")
                                            append("5 sen")
                                        }
                                        if (isEmpty()) append("Optional")
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            AnimatedVisibility(visible = showTaxPanel) {
                                Column(modifier = Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        items(allAvailableTaxes) { tax ->
                                            val isSelected = selectedTaxes.contains(tax)
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                                border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else semantics.hairline),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .combinedClickable(
                                                        onClick = { if (isSelected) selectedTaxes.remove(tax) else selectedTaxes.add(tax) },
                                                        onLongClick = {
                                                            if (tax.isCustom) taxToDelete = tax
                                                            else Toast.makeText(context, context.getString(R.string.error_cannot_delete_default), Toast.LENGTH_SHORT).show()
                                                        }
                                                    )
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    if (isSelected) {
                                                        Icon(Icons.Outlined.Check, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                                        Spacer(Modifier.width(4.dp))
                                                    }
                                                    Text(tax.name, style = MaterialTheme.typography.labelMedium)
                                                }
                                            }
                                        }
                                        item {
                                            IconButton(onClick = { showAddTaxDialog = true }, modifier = Modifier.size(32.dp)) {
                                                Icon(Icons.Outlined.Add, null, tint = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.clickable { isRoundingEnabled = !isRoundingEnabled }
                                    ) {
                                        Checkbox(checked = isRoundingEnabled, onCheckedChange = { isRoundingEnabled = it })
                                        Text(stringResource(R.string.label_rounding), style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }

                // Receipt Attachment
                item {
                    if (currentImagePath != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, semantics.hairline, RoundedCornerShape(14.dp))
                                .clickable { showFullImage = true }
                        ) {
                            AsyncImage(
                                model = currentImagePath,
                                contentDescription = "Receipt",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            IconButton(
                                onClick = { currentImagePath = null },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                                    .size(28.dp)
                                    .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                            ) {
                                Icon(Icons.Outlined.Close, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = { photoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, semantics.hairline)
                        ) {
                            Icon(Icons.Outlined.AttachFile, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.btn_attach_receipt))
                        }
                    }
                }

                // Claimable / Reimbursable Status (for Expense only)
                if (selectedType == "EXPENSE") {
                    item {
                        val isZhClaim = Locale.getDefault().language == "zh"
                        FinoraCard(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isZhClaim) "报销 / 代付追踪" else "Reimbursable",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(
                                        0 to (if (isZhClaim) "普通" else "None"),
                                        1 to (if (isZhClaim) "待报销" else "Pending"),
                                        2 to (if (isZhClaim) "已结算" else "Settled")
                                    ).forEach { (statusVal, label) ->
                                        val isSel = claimStatus == statusVal
                                        val bgColor = when {
                                            !isSel -> MaterialTheme.colorScheme.surface
                                            statusVal == 1 -> semantics.champagneContainer
                                            statusVal == 2 -> semantics.incomeContainer
                                            else -> MaterialTheme.colorScheme.primaryContainer
                                        }
                                        val fgColor = when {
                                            !isSel -> MaterialTheme.colorScheme.onSurfaceVariant
                                            statusVal == 1 -> semantics.champagne
                                            statusVal == 2 -> semantics.income
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = bgColor,
                                            border = BorderStroke(1.dp, if (isSel) fgColor.copy(alpha = 0.5f) else semantics.hairline),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { claimStatus = statusVal }
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = fgColor,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 8.dp),
                                color = semantics.hairline
                            )
                            val rawAmtForSplit = evaluateAmountExpression(amountStr) ?: 0.0
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isZhClaim) "AA 多人均摊" else "AA Bill Split",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(1, 2, 3, 4, 5).forEach { count ->
                                        val isSel = splitCount == count
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(
                                                1.dp,
                                                if (isSel) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else semantics.hairline
                                            ),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { splitCount = count }
                                        ) {
                                            Text(
                                                text = if (count == 1) (if (isZhClaim) "不拆分" else "Off") else "÷$count",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            if (splitCount > 1) {
                                val perPerson = rawAmtForSplit / splitCount
                                val receivable = (rawAmtForSplit - perPerson).coerceAtLeast(0.0)
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    listOf(
                                        false to (if (isZhClaim) "仅记我的份额" else "My Share Only"),
                                        true to (if (isZhClaim) "全额垫付+待报销" else "Paid Full + Claim")
                                    ).forEach { (isAdvance, modeLabel) ->
                                        val isSel = splitAdvanceClaim == isAdvance
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isSel) semantics.champagneContainer else MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(
                                                1.dp,
                                                if (isSel) semantics.champagne.copy(alpha = 0.6f) else semantics.hairline
                                            ),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable {
                                                    splitAdvanceClaim = isAdvance
                                                    if (isAdvance) claimStatus = 1
                                                }
                                        ) {
                                            Text(
                                                text = modeLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isSel) semantics.champagne else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                                if (rawAmtForSplit > 0.0) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = if (splitAdvanceClaim) {
                                            if (isZhClaim) {
                                                "人均 $selectedCurrency ${String.format(Locale.US, "%.2f", perPerson)} · 待收回垫付 $selectedCurrency ${String.format(Locale.US, "%.2f", receivable)}"
                                            } else {
                                                "Your share $selectedCurrency ${String.format(Locale.US, "%.2f", perPerson)} · Receivable $selectedCurrency ${String.format(Locale.US, "%.2f", receivable)}"
                                            }
                                        } else {
                                            if (isZhClaim) {
                                                "保存时按人均入账：$selectedCurrency ${String.format(Locale.US, "%.2f", perPerson)}（原总额 ${String.format(Locale.US, "%.2f", rawAmtForSplit)}）"
                                            } else {
                                                "Saves your share: $selectedCurrency ${String.format(Locale.US, "%.2f", perPerson)} (of ${String.format(Locale.US, "%.2f", rawAmtForSplit)})"
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                // Note + Parse to Breakdown
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            label = { Text(stringResource(R.string.hint_note)) },
                            placeholder = { Text(stringResource(R.string.hint_note_example)) },
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = semantics.hairline
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        IconButton(onClick = { parseNoteToItems() }, enabled = !isParsingNote) {
                            if (isParsingNote) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = "Parse items", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }

                // Breakdown Toggle
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDetails = !showDetails }
                    ) {
                        Checkbox(checked = showDetails, onCheckedChange = { showDetails = it })
                        Text(stringResource(R.string.label_add_breakdown), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.weight(1f))
                        val sub = calculateTotalFromItems()
                        if (sub > 0) {
                            Text(
                                text = stringResource(R.string.text_subtotal, String.format(Locale.US, "%.2f", sub)),
                                style = FinoraNumericStyles.caption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Breakdown Items
                if (showDetails) {
                    items(breakdownItems.size) { index ->
                        val item = breakdownItems[index]
                        val itemPriceVal = item.price.toDoubleOrNull() ?: 0.0
                        val taxAmt = getTaxForAmount(itemPriceVal)
                        val itemTotal = itemPriceVal + taxAmt

                        FinoraCard(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentPadding = PaddingValues(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Checkbox(
                                    checked = item.isChecked,
                                    onCheckedChange = { checked -> editItem(index) { it.copy(isChecked = checked) } },
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surface)
                                        .border(1.dp, semantics.hairline, RoundedCornerShape(8.dp))
                                        .height(40.dp)
                                        .padding(horizontal = 2.dp)
                                ) {
                                    // 36dp tap targets (the old 22dp IconButtons were too small to hit reliably)
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { stepItemQty(index, -1) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Outlined.Remove, contentDescription = "-", modifier = Modifier.size(18.dp))
                                    }
                                    // Local text state: the field may be emptied while typing a new number.
                                    var qtyText by remember(item.qty) { mutableStateOf(item.qty.toString()) }
                                    BasicTextField(
                                        value = qtyText,
                                        onValueChange = { str ->
                                            val digits = str.filter { it.isDigit() }.take(3)
                                            qtyText = digits
                                            digits.toIntOrNull()?.takeIf { it >= 1 }?.let { updateItemQty(index, it) }
                                        },
                                        textStyle = TextStyle(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.Center,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier
                                            .width(36.dp)
                                            .onFocusChanged { if (!it.isFocused) qtyText = item.qty.toString() }
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { stepItemQty(index, +1) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Outlined.Add, contentDescription = "+", modifier = Modifier.size(18.dp))
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                Column(horizontalAlignment = Alignment.End) {
                                    if (taxAmt > 0) {
                                        Text(
                                            stringResource(R.string.text_tax_plus, String.format(Locale.US, "%.2f", taxAmt)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("RM", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(Modifier.width(4.dp))
                                        BasicTextField(
                                            value = item.price,
                                            onValueChange = { text -> editItem(index) { it.copy(price = text) } },
                                            textStyle = FinoraNumericStyles.row.copy(
                                                color = MaterialTheme.colorScheme.onSurface,
                                                textAlign = TextAlign.End
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            modifier = Modifier.width(68.dp)
                                        )
                                    }
                                    if (taxAmt > 0) {
                                        Text(
                                            "= ${String.format(Locale.US, "%.2f", itemTotal)}",
                                            style = FinoraNumericStyles.caption,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = item.name,
                                    onValueChange = { text -> editItem(index) { it.copy(name = text) } },
                                    placeholder = { Text(stringResource(R.string.hint_item_name)) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f),
                                    textStyle = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2
                                )
                                IconButton(onClick = { if (index in breakdownItems.indices) breakdownItems.removeAt(index) }) {
                                    Icon(Icons.Outlined.Close, null, tint = semantics.expense)
                                }
                            }
                        }
                    }
                    item {
                        TextButton(
                            onClick = { breakdownItems.add(BreakdownItem("", "", true, 1)) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Add, null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.btn_add_item))
                        }
                    }
                }

                // Discreet Recording Source Attribution & Optional Raw Notification
                if (isPersistedEdit && expenseToEdit != null) {
                    item {
                        val isZhSrc = Locale.getDefault().language == "zh"
                        val sourceLabel = when (expenseToEdit.recordSource.uppercase(Locale.ROOT)) {
                            "AI" -> if (isZhSrc) "AI 智能解析" else "AI Extraction"
                            "REGEX" -> if (isZhSrc) "规则模板匹配" else "Instant Rule"
                            "OCR" -> if (isZhSrc) "收据 OCR 扫描" else "Receipt OCR"
                            "CHAT" -> if (isZhSrc) "AI 对话记账" else "AI Chat"
                            "PREDICTION" -> if (isZhSrc) "智能消费提醒" else "Smart Suggestion"
                            "SUBSCRIPTION" -> if (isZhSrc) "定期订阅" else "Subscription"
                            "WIDGET" -> if (isZhSrc) "桌面小组件" else "Home Widget"
                            "IMPORT" -> if (isZhSrc) "备份/表格导入" else "Imported"
                            else -> if (isZhSrc) "手动录入" else "Manual Entry"
                        }
                        val hasRawNotif = expenseToEdit.originalText.isNotBlank() &&
                            expenseToEdit.originalText !in setOf("Manual", "OCR Scan", "Smart Prediction", "Auto Subscription")

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isZhSrc) "来源 · $sourceLabel" else "Source · $sourceLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                )
                                if (hasRawNotif) {
                                    Text(
                                        text = if (showRawNotification) (if (isZhSrc) "收起原文" else "Hide raw") else (if (isZhSrc) "查看原文" else "Raw text"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { showRawNotification = !showRawNotification }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            if (hasRawNotif && showRawNotification) {
                                FinoraCard(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentPadding = PaddingValues(10.dp)
                                ) {
                                    Text(
                                        text = expenseToEdit.originalText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = semantics.hairline)

            // Sticky Save Footer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { attemptClose() },
                    modifier = Modifier.weight(0.4f).height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, semantics.hairline)
                ) {
                    Text(stringResource(R.string.btn_cancel))
                }
                Button(
                    onClick = {
                        val amt = evaluateAmountExpression(amountStr)
                        if (amt != null && amt > 0.0) {
                            val finalCategory = if (selectedType == "TRANSFER") "Transfer" else selectedCategory.ifBlank { "Other" }
                            val finalTarget = if (selectedType == "TRANSFER") selectedTargetAccount else null

                            var detailsString = ""
                            if (showDetails && breakdownItems.isNotEmpty()) {
                                val checkedItems = breakdownItems.filter { it.isChecked }
                                if (checkedItems.isNotEmpty()) {
                                    detailsString = checkedItems.joinToString("\n") {
                                        val p = it.price.toDoubleOrNull() ?: 0.0
                                        val t = getTaxForAmount(p)
                                        "- ${it.qty}x ${it.name}: ${it.price} (+${String.format(Locale.US, "%.2f", t)} Tax)"
                                    }
                                }
                            }

                            var metaString = ""
                            if (selectedTaxes.isNotEmpty() || isRoundingEnabled) {
                                val taxData = selectedTaxes.joinToString(",") { "${it.name}|${it.rate}" }
                                metaString = "[Meta]Taxes:$taxData;Rounding:$isRoundingEnabled"
                            }

                            var finalNote = note.trim()
                            val effectiveRawAmt = if (selectedType == "EXPENSE" && splitCount > 1 && !splitAdvanceClaim) {
                                kotlin.math.round((amt / splitCount) * 100.0) / 100.0
                            } else {
                                amt
                            }
                            if (selectedType == "EXPENSE" && splitCount > 1) {
                                val perShare = kotlin.math.round((amt / splitCount) * 100.0) / 100.0
                                val isZhSplit = Locale.getDefault().language == "zh"
                                val splitTag = if (splitAdvanceClaim) {
                                    val rec = (amt - perShare).coerceAtLeast(0.0)
                                    if (isZhSplit) "AA ÷$splitCount 全额垫付 · 应收 $selectedCurrency ${String.format(Locale.US, "%.2f", rec)}"
                                    else "AA ÷$splitCount Paid Full · Receivable $selectedCurrency ${String.format(Locale.US, "%.2f", rec)}"
                                } else {
                                    if (isZhSplit) "AA ÷$splitCount 均摊 (总额 $selectedCurrency ${String.format(Locale.US, "%.2f", amt)})"
                                    else "AA ÷$splitCount Split (Total $selectedCurrency ${String.format(Locale.US, "%.2f", amt)})"
                                }
                                finalNote = if (finalNote.isBlank()) splitTag else "$finalNote · $splitTag"
                            }
                            if (detailsString.isNotBlank()) {
                                finalNote = if (finalNote.isBlank()) "[Details]\n$detailsString" else "$finalNote\n\n[Details]\n$detailsString"
                            }
                            if (metaString.isNotBlank()) {
                                finalNote = "$finalNote\n$metaString"
                            }

                            val convertedMyrAmt = if (selectedCurrency != "MYR") {
                                CurrencyConverter.convertToMyr(effectiveRawAmt, selectedCurrency, currencyRates)
                            } else {
                                effectiveRawAmt
                            }
                            val origForeignAmt = if (selectedCurrency != "MYR") effectiveRawAmt else null
                            val finalClaim = if (selectedType == "EXPENSE") {
                                if (splitCount > 1 && splitAdvanceClaim && claimStatus == 0) 1 else claimStatus
                            } else 0
                            val finalMerchant = merchant.ifBlank { "Unknown" }

                            val commitSave = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                prefs.edit().remove("manual_expense_draft_json").apply()
                                onConfirm(
                                    convertedMyrAmt,
                                    finalMerchant,
                                    finalCategory,
                                    selectedType,
                                    displayDateMillis,
                                    finalNote,
                                    selectedAccount,
                                    finalTarget,
                                    currentImagePath,
                                    selectedCurrency,
                                    origForeignAmt,
                                    finalClaim
                                )
                            }

                            if (!isPersistedEdit && onCheckDuplicate != null) {
                                scope.launch {
                                    val dup = onCheckDuplicate(
                                        finalMerchant,
                                        convertedMyrAmt,
                                        displayDateMillis,
                                        expenseToEdit?.id ?: 0
                                    )
                                    if (dup) {
                                        pendingDuplicateAction = commitSave
                                    } else {
                                        commitSave()
                                    }
                                }
                            } else {
                                commitSave()
                            }
                        } else {
                            Toast.makeText(context, context.getString(R.string.hint_amount), Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.weight(0.6f).height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(stringResource(R.string.btn_save), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        }
    }

    if (showDraftConfirmDialog) {
        val isZhDlg = Locale.getDefault().language == "zh"
        AlertDialog(
            onDismissRequest = { showDraftConfirmDialog = false },
            title = { Text(if (isZhDlg) "存为草稿？" else "Save as draft?") },
            text = {
                Text(
                    if (isZhDlg) "你有尚未保存的记账内容，是否保存为草稿以便下次继续？"
                    else "You have unsaved transaction details. Save them as a draft for next time?"
                )
            },
            confirmButton = {
                Button(onClick = { saveDraftAndDismiss() }) {
                    Text(if (isZhDlg) "存为草稿" else "Save Draft")
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = { discardAndDismiss() },
                        colors = ButtonDefaults.textButtonColors(contentColor = semantics.expense)
                    ) {
                        Text(if (isZhDlg) "放弃" else "Discard")
                    }
                    TextButton(onClick = {
                        showDraftConfirmDialog = false
                    }) {
                        Text(if (isZhDlg) "继续编辑" else "Keep Editing")
                    }
                }
            }
        )
    }

    if (pendingDuplicateAction != null) {
        val isZhDup = Locale.getDefault().language == "zh"
        AlertDialog(
            onDismissRequest = { pendingDuplicateAction = null },
            title = { Text(if (isZhDup) "疑似重复记账" else "Possible Duplicate") },
            text = {
                Text(
                    if (isZhDup) "5 分钟内已有相同商户与金额的记录，是否仍要保存这一笔？"
                    else "A transaction with the same merchant and amount already exists within 5 minutes. Save anyway?"
                )
            },
            confirmButton = {
                Button(onClick = {
                    val action = pendingDuplicateAction
                    pendingDuplicateAction = null
                    action?.invoke()
                }) {
                    Text(if (isZhDup) "仍然保存" else "Save Anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDuplicateAction = null }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    if (showAddTaxDialog) {
        var newTaxName by remember { mutableStateOf("") }
        var newTaxRateStr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddTaxDialog = false },
            title = { Text(stringResource(R.string.dialog_title_add_tax)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newTaxName, onValueChange = { newTaxName = it }, label = { Text("Name (e.g. Svc)") })
                    OutlinedTextField(
                        value = newTaxRateStr,
                        onValueChange = { newTaxRateStr = it },
                        label = { Text("Rate % (e.g. 10)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val r = newTaxRateStr.toDoubleOrNull()
                    if (newTaxName.isNotBlank() && r != null) {
                        val rateDecimal = r / 100.0
                        val currentSet = prefs.getStringSet("custom_taxes", emptySet())!!.toMutableSet()
                        currentSet.add("$newTaxName|$rateDecimal")
                        prefs.edit().putStringSet("custom_taxes", currentSet).apply()
                        allAvailableTaxes.add(TaxOption(newTaxName, rateDecimal, true))
                        showAddTaxDialog = false
                    }
                }) { Text(stringResource(R.string.btn_add)) }
            },
            dismissButton = { TextButton(onClick = { showAddTaxDialog = false }) { Text(stringResource(R.string.btn_cancel)) } }
        )
    }

    if (categoryToDelete != null) {
        AlertDialog(
            onDismissRequest = { categoryToDelete = null },
            title = { Text(stringResource(R.string.dialog_delete_category)) },
            text = { Text(stringResource(R.string.dialog_delete_category_msg, categoryToDelete!!)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        categoryToDelete?.let { target ->
                            categoryList.remove(target)
                            val isDefault = defaultExpenseCategories.contains(target) || defaultIncomeCategories.contains(target)
                            if (isDefault) {
                                val set = prefs.getStringSet(deletedDefaultKey, emptySet())?.toMutableSet() ?: mutableSetOf()
                                set.add(target)
                                prefs.edit().putStringSet(deletedDefaultKey, set).apply()
                            } else {
                                val set = prefs.getStringSet(currentPrefKey, emptySet())?.toMutableSet() ?: mutableSetOf()
                                set.remove(target)
                                prefs.edit().putStringSet(currentPrefKey, set).apply()
                            }
                            if (selectedCategory == target) selectedCategory = categoryList.firstOrNull() ?: "Other"
                        }
                        categoryToDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = semantics.expense)
                ) { Text(stringResource(R.string.btn_delete)) }
            },
            dismissButton = { TextButton(onClick = { categoryToDelete = null }) { Text(stringResource(R.string.btn_cancel)) } }
        )
    }

    if (showDatePicker) {
        val ds = rememberDatePickerState(initialSelectedDateMillis = displayDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    ds.selectedDateMillis?.let { selectedMillis ->
                        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = selectedMillis }
                        calendar.set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                        calendar.set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                        calendar.set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                        displayDateMillis = calendar.timeInMillis
                    }
                    showDatePicker = false
                }) { Text(stringResource(R.string.btn_confirm)) }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.btn_cancel)) } }
        ) { DatePicker(state = ds) }
    }

    if (showTimePicker) {
        val ts = rememberTimePickerState(
            initialHour = calendar.get(Calendar.HOUR_OF_DAY),
            initialMinute = calendar.get(Calendar.MINUTE),
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    calendar.set(Calendar.HOUR_OF_DAY, ts.hour)
                    calendar.set(Calendar.MINUTE, ts.minute)
                    displayDateMillis = calendar.timeInMillis
                    showTimePicker = false
                }) { Text(stringResource(R.string.btn_confirm)) }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text(stringResource(R.string.btn_cancel)) } },
            text = { TimePicker(state = ts) }
        )
    }

    if (showNewCategoryDialog) {
        var newCat by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewCategoryDialog = false },
            title = { Text(stringResource(R.string.dialog_new_cat_title)) },
            text = {
                OutlinedTextField(
                    value = newCat,
                    onValueChange = { newCat = it },
                    label = { Text(stringResource(R.string.hint_cat_name)) },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (newCat.isNotBlank() && !categoryList.contains(newCat)) {
                        categoryList.add(newCat)
                        val set = prefs.getStringSet(currentPrefKey, emptySet())?.toMutableSet() ?: mutableSetOf()
                        set.add(newCat)
                        prefs.edit().putStringSet(currentPrefKey, set).apply()
                        selectedCategory = newCat
                        showNewCategoryDialog = false
                    }
                }) { Text(stringResource(R.string.btn_add)) }
            },
            dismissButton = { TextButton(onClick = { showNewCategoryDialog = false }) { Text(stringResource(R.string.btn_cancel)) } }
        )
    }

    if (taxToDelete != null) {
        AlertDialog(
            onDismissRequest = { taxToDelete = null },
            title = { Text(stringResource(R.string.dialog_title_delete_tax)) },
            text = { Text(stringResource(R.string.dialog_msg_delete_tax, taxToDelete!!.name)) },
            confirmButton = {
                TextButton(onClick = {
                    taxToDelete?.let { t ->
                        allAvailableTaxes.remove(t)
                        selectedTaxes.remove(t)
                        val s = prefs.getStringSet("custom_taxes", emptySet())!!.toMutableSet()
                        s.remove("${t.name}|${t.rate}")
                        prefs.edit().putStringSet("custom_taxes", s).apply()
                    }
                    taxToDelete = null
                }) { Text(stringResource(R.string.btn_delete)) }
            },
            dismissButton = { TextButton(onClick = { taxToDelete = null }) { Text(stringResource(R.string.btn_cancel)) } }
        )
    }

    if (showFullImage && currentImagePath != null) {
        Dialog(onDismissRequest = { showFullImage = false }) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { showFullImage = false },
                contentAlignment = Alignment.Center
            ) {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f)))
                AsyncImage(
                    model = currentImagePath,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth()
                )
                IconButton(
                    onClick = { showFullImage = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .background(Color.White.copy(alpha = 0.2f), CircleShape)
                ) {
                    Icon(Icons.Outlined.Close, null, tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun AccountPillRow(
    accounts: List<String>,
    selectedAccount: String,
    onSelect: (String) -> Unit
) {
    val semantics = LocalFinoraColors.current
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(accounts) { acc ->
            val isSelected = selectedAccount == acc
            val label = if (acc == "Cash") stringResource(R.string.text_cash) else acc
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    1.dp,
                    if (isSelected) MaterialTheme.colorScheme.primary else semantics.hairline
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelect(acc) }
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }
}
