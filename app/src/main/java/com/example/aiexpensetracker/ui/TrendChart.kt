package com.example.aiexpensetracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.aiexpensetracker.ui.components.FinoraCard
import com.example.aiexpensetracker.ui.components.formatCurrency
import com.example.aiexpensetracker.ui.theme.FinoraNumericStyles
import com.example.aiexpensetracker.ui.theme.LocalFinoraColors
import com.example.aiexpensetracker.viewmodel.MonthlyTrend
import kotlin.math.roundToInt

@Composable
fun TrendChart(
    data: List<MonthlyTrend>,
    title: String,
    modifier: Modifier = Modifier
) {
    if (data.isEmpty()) return

    var selectedIndex by remember(data) { mutableIntStateOf(data.lastIndex) }
    val selected = data.getOrNull(selectedIndex) ?: data.last()

    val textMeasurer = rememberTextMeasurer()
    val lineColor = MaterialTheme.colorScheme.secondary
    val gridColor = LocalFinoraColors.current.hairline
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val surfaceColor = MaterialTheme.colorScheme.surface

    FinoraCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = selected.monthLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "RM ${formatCurrency(selected.totalAmount.toDouble())}",
                    style = FinoraNumericStyles.row,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .pointerInput(data) {
                    detectTapGestures { offset ->
                        if (data.size > 1) {
                            val padX = 16.dp.toPx()
                            val usableWidth = (size.width - padX * 2).coerceAtLeast(1f)
                            val spacing = usableWidth / (data.size - 1)
                            val idx = ((offset.x - padX) / spacing).roundToInt().coerceIn(0, data.lastIndex)
                            selectedIndex = idx
                        }
                    }
                }
        ) {
            val padX = 16.dp.toPx()
            val topPad = 14.dp.toPx()
            val bottomLabelH = 24.dp.toPx()
            val chartHeight = (size.height - topPad - bottomLabelH).coerceAtLeast(1f)
            val usableWidth = (size.width - padX * 2).coerceAtLeast(1f)
            val spacing = if (data.size > 1) usableWidth / (data.size - 1) else 0f

            val maxAmount = (data.maxOfOrNull { it.totalAmount } ?: 0f).coerceAtLeast(1f)

            // Subtle horizontal guide lines
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            for (step in 0..2) {
                val y = topPad + chartHeight * (step / 2f)
                drawLine(
                    color = gridColor,
                    start = Offset(padX, y),
                    end = Offset(size.width - padX, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = if (step < 2) dashEffect else null
                )
            }

            val points = data.mapIndexed { index, trend ->
                val x = if (data.size == 1) size.width / 2f else padX + index * spacing
                val ratio = (trend.totalAmount / maxAmount).coerceIn(0f, 1f)
                val y = topPad + chartHeight * (1f - ratio)
                Offset(x, y)
            }

            val strokePath = Path()
            val fillPath = Path()

            points.forEachIndexed { index, pt ->
                if (index == 0) {
                    strokePath.moveTo(pt.x, pt.y)
                    fillPath.moveTo(pt.x, topPad + chartHeight)
                    fillPath.lineTo(pt.x, pt.y)
                } else {
                    val prev = points[index - 1]
                    val cx = (prev.x + pt.x) / 2f
                    strokePath.cubicTo(cx, prev.y, cx, pt.y, pt.x, pt.y)
                    fillPath.cubicTo(cx, prev.y, cx, pt.y, pt.x, pt.y)
                }
            }

            fillPath.lineTo(points.last().x, topPad + chartHeight)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.22f), Color.Transparent),
                    startY = topPad,
                    endY = topPad + chartHeight
                )
            )

            drawPath(
                path = strokePath,
                color = lineColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )

            // Selected vertical guide line
            val selPt = points[selectedIndex]
            drawLine(
                color = lineColor.copy(alpha = 0.35f),
                start = Offset(selPt.x, topPad),
                end = Offset(selPt.x, topPad + chartHeight),
                strokeWidth = 1.dp.toPx()
            )

            points.forEachIndexed { index, pt ->
                val isSel = index == selectedIndex
                if (isSel) {
                    drawCircle(
                        color = lineColor.copy(alpha = 0.25f),
                        radius = 8.dp.toPx(),
                        center = pt
                    )
                }
                drawCircle(
                    color = if (isSel) lineColor else surfaceColor,
                    radius = if (isSel) 4.5.dp.toPx() else 3.5.dp.toPx(),
                    center = pt
                )
                if (!isSel) {
                    drawCircle(
                        color = lineColor,
                        radius = 3.5.dp.toPx(),
                        center = pt,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }

                val label = data[index].monthLabel
                val measured = textMeasurer.measure(
                    text = label,
                    style = TextStyle(
                        color = if (isSel) lineColor else labelColor,
                        fontSize = 11.sp,
                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal
                    )
                )
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        x = (pt.x - measured.size.width / 2f).coerceIn(0f, size.width - measured.size.width),
                        y = topPad + chartHeight + 6.dp.toPx()
                    )
                )
            }
        }
    }
}
