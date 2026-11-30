package com.example.aiexpensetracker.ui.screens.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.aiexpensetracker.database.ExpenseEntity
import com.example.aiexpensetracker.ui.components.CategoryIconBadge
import com.example.aiexpensetracker.ui.components.FinoraAmountText
import com.example.aiexpensetracker.ui.components.formatCurrency
import com.example.aiexpensetracker.ui.theme.FinoraNumericStyles
import com.example.aiexpensetracker.ui.theme.LocalFinoraColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TransactionRow(
    expense: ExpenseEntity,
    isBalanceVisible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    showDeleteButton: Boolean = false,
    onDeleteClick: (() -> Unit)? = null,
    onSettleClaim: ((ExpenseEntity) -> Unit)? = null
) {
    val semantics = LocalFinoraColors.current
    val isIncome = expense.type == "INCOME"
    val isTransfer = expense.type == "TRANSFER"
    val isAdjust = expense.type == "ADJUST"

    val amountColor = when {
        isIncome -> semantics.income
        isTransfer -> semantics.transfer
        isAdjust -> if (expense.amount >= 0) semantics.income else semantics.expense
        else -> MaterialTheme.colorScheme.onSurface
    }
    val prefix = when {
        isIncome -> "+"
        isTransfer -> ""
        isAdjust -> if (expense.amount > 0) "+" else "" // negative amounts print their own "-"
        else -> "-"
    }

    val cleanNote = remember(expense.note) {
        val metaStripped = expense.note.replace(Regex("""\[Meta].*"""), "").trim()
        if (metaStripped.contains("[Details]")) {
            metaStripped.substringBefore("[Details]").trim()
        } else {
            metaStripped
        }
    }

    val timeStr = remember(expense.timestamp) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(expense.timestamp))
    }
    val accountInfo = if (isTransfer && !expense.targetAccountName.isNullOrBlank()) {
        "${expense.accountName} -> ${expense.targetAccountName}"
    } else {
        expense.accountName
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surface
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelected) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.secondary)
                    .border(1.dp, MaterialTheme.colorScheme.secondary, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        } else {
            CategoryIconBadge(
                category = expense.category,
                type = expense.type,
                size = 40.dp
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = expense.merchant.ifBlank { "Unknown" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (expense.imagePath != null) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Outlined.AttachFile,
                        contentDescription = "Receipt attached",
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                if (expense.claimStatus == 1 || expense.claimStatus == 2) {
                    Spacer(modifier = Modifier.width(6.dp))
                    val isPending = expense.claimStatus == 1
                    val isZhRow = Locale.getDefault().language == "zh"
                    val pillColor = if (isPending) semantics.champagne else semantics.income
                    val pillBg = if (isPending) semantics.champagneContainer else semantics.incomeContainer
                    Surface(
                        shape = CircleShape,
                        color = pillBg,
                        border = BorderStroke(0.5.dp, pillColor.copy(alpha = 0.45f)),
                        modifier = if (onSettleClaim != null) {
                            Modifier.clip(CircleShape).clickable { onSettleClaim(expense) }
                        } else Modifier
                    ) {
                        Text(
                            text = if (isPending) (if (isZhRow) "待报销" else "Claim") else (if (isZhRow) "已报销" else "Settled"),
                            style = MaterialTheme.typography.labelSmall,
                            color = pillColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            val subLine = buildString {
                append(expense.category)
                append(" · ")
                append(accountInfo)
                append(" · ")
                append(timeStr)
            }
            Text(
                text = subLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (cleanNote.isNotBlank()) {
                Text(
                    text = cleanNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End
        ) {
            Column(horizontalAlignment = Alignment.End) {
                FinoraAmountText(
                    amount = expense.amount,
                    prefix = prefix,
                    isVisible = isBalanceVisible,
                    color = amountColor,
                    style = FinoraNumericStyles.row
                )
                if (expense.currency != "MYR" && expense.originalAmount != null && isBalanceVisible) {
                    Text(
                        text = "${expense.currency} ${formatCurrency(expense.originalAmount)}",
                        style = FinoraNumericStyles.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (showDeleteButton && onDeleteClick != null) {
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
