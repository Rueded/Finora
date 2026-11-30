package com.example.aiexpensetracker.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.aiexpensetracker.R
import com.example.aiexpensetracker.database.ChatDao
import com.example.aiexpensetracker.database.ChatMessageEntity
import com.example.aiexpensetracker.database.ExpenseDao
import com.example.aiexpensetracker.database.ExpenseEntity
import com.example.aiexpensetracker.network.AiProcessor
import com.example.aiexpensetracker.ui.components.FinoraSubScreenTopBar
import com.example.aiexpensetracker.ui.screens.home.TransactionRow
import com.example.aiexpensetracker.ui.theme.LocalFinoraColors
import com.example.aiexpensetracker.utils.CurrencyConverter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class UiChatMessage(
    val id: Int,
    val text: String,
    val isUser: Boolean,
    val isLoading: Boolean = false,
    val attachedExpenses: List<ExpenseEntity> = emptyList()
)

private val CATEGORY_ALIASES: Map<String, String> = mapOf(
    "food" to "Food", "meal" to "Food", "meals" to "Food", "dining" to "Food", "饮食" to "Food", "餐饮" to "Food",
    "transport" to "Transport", "transportation" to "Transport", "commute" to "Transport", "交通" to "Transport",
    "shopping" to "Shopping", "购物" to "Shopping",
    "entertainment" to "Entertainment", "娱乐" to "Entertainment",
    "home" to "Home", "居家" to "Home",
    "medical" to "Medical", "health" to "Medical", "医疗" to "Medical",
    "other" to "Other", "其他" to "Other",
    "salary" to "Salary", "薪水" to "Salary",
    "bonus" to "Bonus", "奖金" to "Bonus",
    "allowance" to "Allowance", "津贴" to "Allowance",
    "investment" to "Investment", "投资" to "Investment",
    "red packet" to "Red Packet", "红包" to "Red Packet"
)

private fun canonicalCategoryOrNull(raw: String): String? = CATEGORY_ALIASES[raw.trim().lowercase()]
private fun canonicalCategory(raw: String): String = canonicalCategoryOrNull(raw) ?: raw

@Composable
fun ChatBotScreen(
    expensesFlow: Flow<List<ExpenseEntity>>,
    chatDao: ChatDao,
    accountList: List<String> = emptyList(),
    persona: String = "NEUTRAL",
    financialSnapshot: String = "",
    onBackClick: () -> Unit,
    onAddTransactionReturningId: suspend (ExpenseEntity) -> Int,
    onExpenseClick: (ExpenseEntity) -> Unit,
    onLocateExpense: (ExpenseEntity) -> Unit,
    onDeleteTransaction: (ExpenseEntity) -> Unit
) {
    val context = LocalContext.current
    val semantics = LocalFinoraColors.current
    val prefs = remember { context.getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE) }
    val customKey = prefs.getString("custom_api_key", "")?.takeIf { it.isNotBlank() }
    val customModel = prefs.getString("custom_model_name", "")?.takeIf { it.isNotBlank() }

    val persistedMessages by chatDao.getAllMessages().collectAsState(initial = emptyList())
    val allExpenses by expensesFlow.collectAsState(initial = emptyList())
    val expenseById = remember(allExpenses) { allExpenses.associateBy { it.id } }

    var inputText by remember { mutableStateOf("") }
    var loadingLabel by remember { mutableStateOf<String?>(null) }

    val welcomeMessage = stringResource(R.string.chat_welcome)
    val coroutineScope = rememberCoroutineScope()
    val currentLanguage = Locale.getDefault().language
    val isZh = currentLanguage == "zh"
    val networkErrorMsg = stringResource(id = R.string.chat_network_error)
    val loadingSearchText = stringResource(R.string.chat_loading_search)
    val addSuccessText = stringResource(R.string.chat_add_success)
    val addFailAmountText = stringResource(R.string.chat_add_fail_amount)
    val loadingDetailsText = stringResource(R.string.chat_loading_details)

    val displayedMessages = remember(persistedMessages, expenseById, loadingLabel, welcomeMessage) {
        val base = if (persistedMessages.isEmpty()) {
            listOf(UiChatMessage(id = -1, text = welcomeMessage, isUser = false))
        } else {
            persistedMessages.map { entity ->
                val liveAttached = entity.attachedExpenseIdsCsv
                    .split(",")
                    .mapNotNull { it.trim().toIntOrNull() }
                    .mapNotNull { id -> expenseById[id] }
                UiChatMessage(
                    id = entity.id,
                    text = entity.text,
                    isUser = entity.isUser,
                    attachedExpenses = liveAttached
                )
            }
        }
        if (loadingLabel != null) {
            base + UiChatMessage(id = -2, text = loadingLabel!!, isUser = false, isLoading = true)
        } else {
            base
        }
    }

    val quickPrompts = remember(isZh) {
        if (isZh) {
            listOf("这个月花了多少", "早饭 RM 12，Grab 18 via TNG", "预算还剩多少？", "把刚才那笔改成 RM 15")
        } else {
            listOf("Spent this month?", "Lunch RM 12, Grab 18 via TNG", "Budget remaining?", "Same as yesterday")
        }
    }

    suspend fun persistAiMessage(text: String, attachedIds: List<Int> = emptyList()) {
        chatDao.insert(
            ChatMessageEntity(
                text = text,
                isUser = false,
                attachedExpenseIdsCsv = attachedIds.joinToString(",")
            )
        )
        chatDao.trimToLatest(80)
    }

    fun sendQuery(userText: String) {
        val trimmed = userText.trim()
        if (trimmed.isEmpty() || loadingLabel != null) return
        inputText = ""
        loadingLabel = loadingSearchText

        coroutineScope.launch {
            val recentTurnStr = persistedMessages.takeLast(8).joinToString("\n") {
                "${if (it.isUser) "User" else "Assistant"}: ${it.text}"
            }
            chatDao.insert(ChatMessageEntity(text = trimmed, isUser = true))

            val recentList = expensesFlow.firstOrNull()?.take(8) ?: emptyList()
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val historyStr = recentList.joinToString("\n") {
                val amtStr = if (it.currency != "MYR" && it.originalAmount != null) {
                    "${it.currency} ${it.originalAmount} (RM ${it.amount})"
                } else {
                    "RM ${it.amount}"
                }
                "- [id=${it.id}] ${sdf.format(Date(it.timestamp))}: $amtStr at ${it.merchant} via ${it.accountName} (Category: ${it.category}, Type: ${it.type}, Note: ${it.note})"
            }
            val todayStr = sdf.format(Date())

            val intentResult = AiProcessor.analyzeChatIntent(
                userInput = trimmed,
                language = currentLanguage,
                errorMessage = networkErrorMsg,
                recentHistory = historyStr,
                currentDate = todayStr,
                persona = persona,
                knownAccounts = accountList,
                conversationHistory = recentTurnStr,
                financialSnapshot = financialSnapshot,
                customApiKey = customKey,
                customModelName = customModel
            )

            loadingLabel = null

            if (intentResult != null) {
                when (intentResult.intent) {
                    "ADD" -> {
                        val validItems = intentResult.addItems.filter { (it.amount ?: 0.0) > 0.0 }
                        if (validItems.isNotEmpty()) {
                            val rates = CurrencyConverter.getCachedRates(context)
                            val savedIds = mutableListOf<Int>()
                            validItems.forEach { data ->
                                val rawAmt = data.amount ?: 0.0
                                val parsedTime = AiProcessor.parseDateTime(data.date ?: "", data.time ?: "") ?: System.currentTimeMillis()
                                val code = CurrencyConverter.normalizeCurrency(data.currency)
                                val finalMyrAmt = if (code != "MYR") CurrencyConverter.convertToMyr(rawAmt, code, rates) else rawAmt
                                val newExpense = ExpenseEntity(
                                    amount = finalMyrAmt,
                                    merchant = data.merchant ?: "Unknown",
                                    category = data.category ?: "Other",
                                    type = data.type ?: "EXPENSE",
                                    timestamp = parsedTime,
                                    originalText = trimmed,
                                    note = data.note ?: "",
                                    accountName = data.account ?: "Cash",
                                    currency = code,
                                    originalAmount = if (code != "MYR") rawAmt else null,
                                    recordSource = "CHAT"
                                )
                                savedIds.add(onAddTransactionReturningId(newExpense))
                            }
                            val reply = intentResult.replyMessage.ifBlank { addSuccessText }
                            persistAiMessage(reply, savedIds)
                        } else {
                            persistAiMessage(addFailAmountText)
                        }
                    }
                    "UPDATE_LAST" -> {
                        val lastExpense = allExpenses.firstOrNull()
                        val patch = intentResult.addItems.firstOrNull()
                        if (lastExpense != null && patch != null) {
                            val rawAmt = patch.amount?.takeIf { it > 0.0 }
                            val code = if (rawAmt != null) CurrencyConverter.normalizeCurrency(patch.currency) else lastExpense.currency
                            val rates = CurrencyConverter.getCachedRates(context)
                            val updatedAmt = if (rawAmt != null) {
                                if (code != "MYR") CurrencyConverter.convertToMyr(rawAmt, code, rates) else rawAmt
                            } else {
                                lastExpense.amount
                            }
                            val updated = lastExpense.copy(
                                amount = updatedAmt,
                                currency = code,
                                originalAmount = if (rawAmt != null && code != "MYR") rawAmt else if (rawAmt != null) null else lastExpense.originalAmount,
                                merchant = patch.merchant?.takeIf { it.isNotBlank() && it != "Unknown" } ?: lastExpense.merchant,
                                category = patch.category?.takeIf { it.isNotBlank() } ?: lastExpense.category,
                                accountName = patch.account?.takeIf { it.isNotBlank() } ?: lastExpense.accountName,
                                note = patch.note?.takeIf { it.isNotBlank() } ?: lastExpense.note
                            )
                            val id = onAddTransactionReturningId(updated)
                            val reply = intentResult.replyMessage.ifBlank {
                                if (isZh) "已更新最近一笔记录。" else "Updated the latest transaction."
                            }
                            persistAiMessage(reply, listOf(id))
                        } else {
                            persistAiMessage(
                                if (isZh) "没有找到可修改的最近交易。" else "Couldn't find a recent transaction to update."
                            )
                        }
                    }
                    "DELETE_LAST" -> {
                        val lastExpense = allExpenses.firstOrNull()
                        if (lastExpense != null) {
                            onDeleteTransaction(lastExpense)
                            val reply = intentResult.replyMessage.ifBlank {
                                if (isZh) "已删除 ${lastExpense.merchant} 的这笔记录。" else "Removed the ${lastExpense.merchant} entry."
                            }
                            persistAiMessage(reply)
                        } else {
                            persistAiMessage(
                                if (isZh) "目前没有可删除的交易记录。" else "No recent transaction to delete."
                            )
                        }
                    }
                    "QUERY" -> {
                        val keywords = intentResult.queryData?.searchKeywords ?: emptyList()
                        val startDateStr = intentResult.queryData?.startDate ?: "1970-01-01"
                        val endDateStr = intentResult.queryData?.endDate ?: "2099-12-31"
                        val needsDetails = intentResult.queryData?.needsDetails ?: false

                        val sdfParse = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                        val startTime = try { sdfParse.parse(startDateStr)?.time ?: 0L } catch (_: Exception) { 0L }
                        val endTime = try {
                            val date = sdfParse.parse(endDateStr)
                            if (date != null) {
                                Calendar.getInstance().apply {
                                    time = date
                                    set(Calendar.HOUR_OF_DAY, 23)
                                    set(Calendar.MINUTE, 59)
                                    set(Calendar.SECOND, 59)
                                }.timeInMillis
                            } else System.currentTimeMillis()
                        } catch (_: Exception) { System.currentTimeMillis() }

                        // Calibration entries are bookkeeping, not spending: never surface them in answers.
                        val timeFiltered = (expensesFlow.firstOrNull() ?: emptyList())
                            .filter { it.timestamp in startTime..endTime && it.type != "ADJUST" }

                        // Category and keyword are separate filters (AND). The model returns `categories` for
                        // "food"/"交通"-style questions and `search_keywords` only for merchant/item words.
                        // Legacy safety net: a keyword that is really a category name is treated as one.
                        val categorySet = (intentResult.queryData?.categories.orEmpty() + keywords.mapNotNull { canonicalCategoryOrNull(it) })
                            .map { canonicalCategory(it) }.toSet()
                        val textKeywords = keywords.filter { canonicalCategoryOrNull(it) == null }
                        val finalResults = timeFiltered.filter { exp ->
                            (categorySet.isEmpty() || canonicalCategory(exp.category) in categorySet) &&
                                (textKeywords.isEmpty() || textKeywords.any { kw ->
                                    exp.merchant.contains(kw, ignoreCase = true) ||
                                        exp.note.contains(kw, ignoreCase = true)
                                })
                        }

                        val totalExpense = finalResults.filter { it.type == "EXPENSE" }.sumOf { it.amount }
                        val totalRecords = finalResults.size
                        val dataFmt = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                        val listStr = finalResults.take(15).joinToString("\n") {
                            val detailPart = if (it.note.contains("[Details]")) {
                                " | Items: " + it.note.substringAfter("[Details]").trim().replace("\n", ", ")
                            } else {
                                " | Note: " + it.note
                            }
                            "[${dataFmt.format(Date(it.timestamp))}] RM ${it.amount} | Merchant: ${it.merchant}$detailPart"
                        }

                        val safeDataStr = if (finalResults.isEmpty()) {
                            "No matching records found from $startDateStr to $endDateStr."
                        } else {
                            """
                            === CRITICAL STATS ===
                            Date Range: $startDateStr to $endDateStr
                            Total Transactions: $totalRecords
                            Actual Total Spent: RM ${String.format(Locale.US, "%.2f", totalExpense)}

                            === Top 15 Samples ===
                            $listStr
                            """.trimIndent()
                        }

                        loadingLabel = loadingDetailsText
                        val cardsToShow = if (needsDetails && finalResults.isNotEmpty()) finalResults.take(5) else emptyList()

                        val smartReply = AiProcessor.generateQueryResponse(
                            userInput = trimmed,
                            dbData = safeDataStr,
                            language = currentLanguage,
                            showCards = cardsToShow.isNotEmpty(),
                            persona = persona,
                            customApiKey = customKey,
                            customModelName = customModel
                        )

                        loadingLabel = null
                        persistAiMessage(smartReply, cardsToShow.map { it.id })
                    }
                    else -> {
                        val reply = intentResult.replyMessage.ifBlank { networkErrorMsg }
                        persistAiMessage(reply)
                    }
                }
            } else {
                persistAiMessage(networkErrorMsg)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
    ) {
        FinoraSubScreenTopBar(
            title = stringResource(R.string.chat_title),
            onBack = onBackClick,
            actions = {
                if (persistedMessages.isNotEmpty()) {
                    IconButton(onClick = {
                        coroutineScope.launch { chatDao.clearAll() }
                    }) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = if (isZh) "清空对话" else "Clear chat",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp),
            reverseLayout = true,
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(displayedMessages.reversed(), key = { it.id }) { msg ->
                ChatBubble(
                    message = msg,
                    onExpenseClick = onExpenseClick,
                    onLocateExpense = onLocateExpense,
                    onDeleteClick = onDeleteTransaction
                )
            }
        }

        // Quick suggestions
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(quickPrompts) { prompt ->
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, semantics.hairline),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { sendQuery(prompt) }
                ) {
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }

        HorizontalDivider(color = semantics.hairline)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text(stringResource(R.string.chat_placeholder), maxLines = 1) },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = semantics.hairline
                ),
                maxLines = 3
            )
            Spacer(modifier = Modifier.width(10.dp))
            IconButton(
                onClick = { sendQuery(inputText) },
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.size(46.dp)
            ) {
                Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send", modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: UiChatMessage,
    onExpenseClick: (ExpenseEntity) -> Unit,
    onLocateExpense: (ExpenseEntity) -> Unit,
    onDeleteClick: (ExpenseEntity) -> Unit
) {
    val semantics = LocalFinoraColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (message.isUser) 16.dp else 4.dp,
                bottomEnd = if (message.isUser) 4.dp else 16.dp
            ),
            color = if (message.isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
            border = if (message.isUser) null else BorderStroke(1.dp, semantics.hairline)
        ) {
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (message.isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }

        if (message.attachedExpenses.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                message.attachedExpenses.forEach { expense ->
                    key(expense.id) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth(0.95f)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, semantics.hairline, RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surface)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                TransactionRow(
                                    expense = expense,
                                    isBalanceVisible = true,
                                    onClick = { onExpenseClick(expense) },
                                    showDeleteButton = true,
                                    onDeleteClick = { onDeleteClick(expense) }
                                )
                            }
                            IconButton(
                                onClick = { onLocateExpense(expense) },
                                modifier = Modifier.size(34.dp).padding(end = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                    contentDescription = "Jump to ledger",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
