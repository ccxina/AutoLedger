package com.autoledger.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.autoledger.app.data.db.TransactionEntity
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.data.model.TransactionType
import com.autoledger.app.ui.CategoryBreakdownItem
import com.autoledger.app.ui.LedgerUiState
import com.autoledger.app.ui.components.CategoryVisuals
import com.autoledger.app.ui.components.MoneyText
import com.autoledger.app.ui.components.SignedMoneyText
import com.autoledger.app.ui.components.formatGroupedYuan
import com.autoledger.app.ui.theme.LedgerTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.sqrt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    state: LedgerUiState,
    listState: LazyListState = rememberLazyListState(),
    onToggleYearly: (Boolean) -> Unit,
    onToggleIncomeMode: (Boolean) -> Unit = {},
    onPreviousPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
    onCategoryDrillDown: (Long) -> Unit = {},
    onTransactionClick: (TransactionEntity) -> Unit = {},
) {
    val colors = LedgerTheme.colors
    val periodLabel = if (state.statsYearlyMode) {
        "${state.selectedMonth.year}年"
    } else {
        "${state.selectedMonth.year}年${state.selectedMonth.monthValue}月"
    }

    var selectedCategoryId by remember(state.selectedMonth, state.statsYearlyMode, state.statsIncomeMode) {
        mutableStateOf<Long?>(null)
    }
    var selectedBarBucket by remember(state.selectedMonth, state.statsYearlyMode, state.statsIncomeMode) {
        mutableStateOf<Int?>(null)
    }
    var drillDownCategoryItem by remember { mutableStateOf<CategoryBreakdownItem?>(null) }

    val selectedCategoryItem = remember(selectedCategoryId, state.statsCategoryBreakdown) {
        state.statsCategoryBreakdown.firstOrNull { it.category.id == selectedCategoryId }
    }

    val typeLabel = if (state.statsIncomeMode) "收入" else "支出"

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Period & Monthly/Yearly Segmented Switcher
        item(key = "period_bar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPreviousPeriod, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "上一周期")
                    }
                    Text(
                        text = periodLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(onClick = onNextPeriod, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "下一周期")
                    }
                }

                SingleChoiceSegmentedButtonRow {
                    SegmentedButton(
                        selected = !state.statsYearlyMode,
                        onClick = { onToggleYearly(false) },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        label = { Text("月度") },
                    )
                    SegmentedButton(
                        selected = state.statsYearlyMode,
                        onClick = { onToggleYearly(true) },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        label = { Text("年度") },
                    )
                }
            }
        }

        // 2. Clean 2x2 Financial Totals Card
        item(key = "totals_card") {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, colors.cardBorder),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatMetric(
                            label = "净支出",
                            cents = state.statsTotals.netExpenseCents,
                            color = colors.expense,
                            modifier = Modifier.weight(1f),
                        )
                        StatMetric(
                            label = "总收入",
                            cents = state.statsTotals.incomeCents,
                            color = colors.income,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatMetric(
                            label = "退款抵扣",
                            cents = state.statsTotals.refundOffsetCents,
                            color = colors.refund,
                            compact = true,
                            modifier = Modifier.weight(1f),
                        )
                        StatMetric(
                            label = "内部转账（不计收支）",
                            cents = state.statsTotals.transferCents,
                            color = colors.transfer,
                            compact = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // 3. Interactive Donut Chart & Category Ranking
        item(key = "category_breakdown") {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, colors.cardBorder),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${typeLabel}分类占比",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        SingleChoiceSegmentedButtonRow {
                            SegmentedButton(
                                selected = !state.statsIncomeMode,
                                onClick = { onToggleIncomeMode(false) },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                label = { Text("支出") },
                            )
                            SegmentedButton(
                                selected = state.statsIncomeMode,
                                onClick = { onToggleIncomeMode(true) },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                label = { Text("收入") },
                            )
                        }
                    }

                    if (state.statsCategoryBreakdown.isEmpty()) {
                        Text(
                            text = "本周期暂无${typeLabel}数据",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    } else {
                        val chartColors = state.statsCategoryBreakdown.map {
                            CategoryVisuals.adaptiveCategoryColor(it.category.colorHex)
                        }
                        val donutDesc = buildString {
                            append("$periodLabel${typeLabel}分类占比：")
                            state.statsCategoryBreakdown.take(4).forEach {
                                append("${it.category.name}${(it.ratio * 100).toInt()}%，")
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(196.dp)
                                .semantics { contentDescription = donutDesc },
                            contentAlignment = Alignment.Center,
                        ) {
                            DonutChart(
                                items = state.statsCategoryBreakdown,
                                sliceColors = chartColors,
                                selectedCategoryId = selectedCategoryId,
                                modifier = Modifier.size(176.dp),
                            )
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                if (selectedCategoryItem != null) {
                                    Text(
                                        text = "${selectedCategoryItem.category.name} · ${(selectedCategoryItem.ratio * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    MoneyText(
                                        cents = selectedCategoryItem.totalCents,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        emphasizeHierarchy = true,
                                    )
                                    Text(
                                        text = "${selectedCategoryItem.count} 笔",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    // Consistent metric with top card: Net Expense (or Total Income)
                                    val centerLabel = if (state.statsIncomeMode) "总收入" else "净支出"
                                    val centerCents = if (state.statsIncomeMode) {
                                        state.statsTotals.incomeCents
                                    } else {
                                        state.statsTotals.netExpenseCents
                                    }
                                    Text(
                                        text = centerLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    MoneyText(
                                        cents = centerCents,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        emphasizeHierarchy = true,
                                    )
                                    if (!state.statsIncomeMode && state.statsTotals.refundOffsetCents > 0L) {
                                        Text(
                                            text = "已抵扣退¥${formatGroupedYuan(state.statsTotals.refundOffsetCents)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.refund,
                                        )
                                    }
                                }
                            }
                        }

                        // Tappable Category Ranking Rows
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.statsCategoryBreakdown.forEachIndexed { idx, item ->
                                val itemColor = chartColors[idx]
                                val isSelected = selectedCategoryId == item.category.id
                                Surface(
                                    onClick = {
                                        if (isSelected) {
                                            drillDownCategoryItem = item
                                        } else {
                                            selectedCategoryId = item.category.id
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    } else {
                                        Color.Transparent
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(10.dp)
                                                        .clip(CircleShape)
                                                        .background(itemColor),
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = item.category.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = "${item.count}笔",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                MoneyText(
                                                    cents = item.totalCents,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                                Text(
                                                    text = "${(item.ratio * 100).toInt()}%",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Icon(
                                                    imageVector = Icons.Rounded.ChevronRight,
                                                    contentDescription = "查看该分类明细",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier
                                                        .size(18.dp)
                                                        .clickable { drillDownCategoryItem = item },
                                                )
                                            }
                                        }
                                        LinearProgressIndicator(
                                            progress = { item.ratio.coerceIn(0f, 1f) },
                                            color = itemColor,
                                            trackColor = itemColor.copy(alpha = 0.14f),
                                            strokeCap = StrokeCap.Round,
                                            gapSize = 0.dp,
                                            drawStopIndicator = {},
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(3.dp)),
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = "提示：点击分类可高亮环图，再次点击或点右侧箭头查看该类明细",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // 4. Interactive Trend Bar Chart with Average Reference Line & Tap Callout
        item(key = "trend_chart") {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, colors.cardBorder),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val activeValues = state.statsDailyExpenses.filter { it.second > 0L }
                    val maxPair = state.statsDailyExpenses.maxByOrNull { it.second }
                    val maxVal = maxPair?.second ?: 0L
                    val avgActive = if (activeValues.isNotEmpty()) activeValues.sumOf { it.second } / activeValues.size else 0L

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (state.statsYearlyMode) "各月${typeLabel}趋势" else "每日${typeLabel}趋势",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        val activeBucket = selectedBarBucket?.let { bucket ->
                            state.statsDailyExpenses.firstOrNull { it.first == bucket }
                        } ?: maxPair
                        if (activeBucket != null && activeBucket.second > 0L) {
                            val unit = if (state.statsYearlyMode) "月" else "日"
                            val prefix = if (selectedBarBucket != null) "${activeBucket.first}$unit " else "峰值 ${activeBucket.first}$unit "
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = "$prefix¥${formatGroupedYuan(activeBucket.second)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }

                    if (maxVal == 0L) {
                        Text(
                            text = "本周期暂无趋势数据",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        val barColor = if (state.statsIncomeMode) colors.income else MaterialTheme.colorScheme.primary
                        val mutedBarColor = barColor.copy(alpha = 0.35f)
                        val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        val avgLineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)

                        // Dampen extreme outliers gently with sqrt so everyday spending remains legible
                        val sortedPositive = activeValues.map { it.second }.sorted()
                        val median = sortedPositive[sortedPositive.size / 2]
                        val useDampenedScale = sortedPositive.size >= 4 && maxVal > median * 5L
                        val scaleDenom = if (useDampenedScale) sqrt(maxVal.toDouble()) else maxVal.toDouble()

                        val barDesc = buildString {
                            append(if (state.statsYearlyMode) "各月" else "每日")
                            append("${typeLabel}柱状图，峰值在第${maxPair?.first}项，金额¥${formatGroupedYuan(maxVal)}")
                        }

                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(136.dp)
                                .semantics { contentDescription = barDesc }
                                .pointerInput(state.statsDailyExpenses) {
                                    detectTapGestures { offset ->
                                        val count = state.statsDailyExpenses.size.coerceAtLeast(1)
                                        val idx = ((offset.x / size.width) * count).toInt().coerceIn(0, count - 1)
                                        val bucket = state.statsDailyExpenses[idx].first
                                        selectedBarBucket = if (selectedBarBucket == bucket) null else bucket
                                    }
                                }
                                .pointerInput(state.statsDailyExpenses) {
                                    detectHorizontalDragGestures { change, _ ->
                                        val count = state.statsDailyExpenses.size.coerceAtLeast(1)
                                        val idx = ((change.position.x / size.width) * count).toInt().coerceIn(0, count - 1)
                                        selectedBarBucket = state.statsDailyExpenses[idx].first
                                    }
                                },
                        ) {
                            val count = state.statsDailyExpenses.size.coerceAtLeast(1)
                            val slot = size.width / count
                            val barWidth = (slot * 0.62f).coerceIn(4f, 22f)

                            // Average dashed reference line
                            if (avgActive > 0L) {
                                val avgRatio = if (useDampenedScale) {
                                    (sqrt(avgActive.toDouble()) / scaleDenom).toFloat()
                                } else {
                                    (avgActive.toDouble() / scaleDenom).toFloat()
                                }.coerceIn(0.08f, 0.92f)
                                val avgY = size.height * (1f - avgRatio)
                                drawLine(
                                    color = avgLineColor,
                                    start = Offset(0f, avgY),
                                    end = Offset(size.width, avgY),
                                    strokeWidth = 1.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                                )
                            }

                            state.statsDailyExpenses.forEachIndexed { idx, (bucket, cents) ->
                                val hRatio = if (cents <= 0L) {
                                    0f
                                } else if (useDampenedScale) {
                                    (sqrt(cents.toDouble()) / scaleDenom).toFloat()
                                } else {
                                    (cents.toDouble() / scaleDenom).toFloat()
                                }
                                val barH = if (cents > 0L) (size.height * hRatio).coerceAtLeast(8f) else 3f
                                val x = idx * slot + (slot - barWidth) / 2f
                                val isHighlighted = selectedBarBucket == null || selectedBarBucket == bucket
                                val fillColor = when {
                                    cents <= 0L -> trackColor
                                    isHighlighted -> barColor
                                    else -> mutedBarColor
                                }
                                drawRoundRect(
                                    color = fillColor,
                                    topLeft = Offset(x, size.height - barH),
                                    size = Size(barWidth, barH),
                                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                                )
                            }
                        }

                        // X-axis ticks
                        val tickLabels = if (state.statsYearlyMode) {
                            listOf("1月", "4月", "8月", "12月")
                        } else {
                            val totalDays = state.statsDailyExpenses.size
                            listOf("1日", "10日", "20日", "${totalDays}日")
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            tickLabels.forEach { label ->
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        if (avgActive > 0L) {
                            Text(
                                text = "虚线为有消费${if (state.statsYearlyMode) "月" else "日"}均 ¥${formatGroupedYuan(avgActive)} · 点按或滑动柱条查看单日金额",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // 5. Platform Distribution Card
        item(key = "platform_dist") {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, colors.cardBorder),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("支付渠道分布", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    val totalPlatform = state.statsPlatformBreakdown.values.sum().coerceAtLeast(1L)
                    PaymentPlatform.entries.forEach { p ->
                        val amt = state.statsPlatformBreakdown[p] ?: 0L
                        val ratio = amt.toFloat() / totalPlatform.toFloat()
                        val color = CategoryVisuals.adaptivePlatformColor(p)
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
                                    Spacer(Modifier.width(8.dp))
                                    Text(p.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    MoneyText(
                                        cents = amt,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "${(ratio * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            LinearProgressIndicator(
                                progress = { ratio.coerceIn(0f, 1f) },
                                color = color,
                                trackColor = color.copy(alpha = 0.12f),
                                strokeCap = StrokeCap.Round,
                                gapSize = 0.dp,
                                drawStopIndicator = {},
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                            )
                        }
                    }
                }
            }
        }
    }

    // Category Drill-Down Sheet (shows exact transactions for tapped category)
    drillDownCategoryItem?.let { catItem ->
        val targetType = if (state.statsIncomeMode) TransactionType.INCOME else TransactionType.EXPENSE
        val matchingTxs = remember(state.statsPeriodTransactions, catItem, targetType) {
            state.statsPeriodTransactions
                .filter { it.type == targetType && it.categoryId == catItem.category.id }
                .sortedByDescending { it.amountCents }
        }
        val accountMap = remember(state.accounts) { state.accounts.associateBy { it.id } }
        val zone = remember { ZoneId.systemDefault() }
        val dateFmt = remember { DateTimeFormatter.ofPattern("MM-dd HH:mm") }

        ModalBottomSheet(
            onDismissRequest = { drillDownCategoryItem = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "${catItem.category.name} · ${periodLabel}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "共 ${matchingTxs.size} 笔 · 合计 ¥${formatGroupedYuan(catItem.totalCents)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!state.statsYearlyMode) {
                        TextButton(
                            onClick = {
                                val catId = catItem.category.id
                                drillDownCategoryItem = null
                                onCategoryDrillDown(catId)
                            },
                        ) {
                            Text("在账单中筛选")
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                LazyColumn(
                    modifier = Modifier.height((matchingTxs.size.coerceAtMost(6) * 64).dp.coerceAtLeast(120.dp)),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(matchingTxs, key = { it.id }) { tx ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    drillDownCategoryItem = null
                                    onTransactionClick(tx)
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = tx.merchant,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val ts = Instant.ofEpochMilli(tx.timestampMillis).atZone(zone).format(dateFmt)
                                Text(
                                    text = "$ts · ${accountMap[tx.accountId]?.name ?: tx.platform.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            SignedMoneyText(
                                cents = tx.amountCents,
                                type = tx.type,
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMetric(
    label: String,
    cents: Long,
    color: Color,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        MoneyText(
            cents = cents,
            style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
            color = color,
            fontWeight = FontWeight.Bold,
            emphasizeHierarchy = !compact,
        )
    }
}

@Composable
private fun DonutChart(
    items: List<CategoryBreakdownItem>,
    sliceColors: List<Color>,
    selectedCategoryId: Long?,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val baseStroke = 22.dp.toPx()
        val selectedStroke = 27.dp.toPx()
        val inset = selectedStroke / 2f + 2.dp.toPx()
        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
        val topLeft = Offset(inset, inset)
        var startAngle = -90f
        items.forEachIndexed { idx, item ->
            val sweep = (item.ratio * 360f).coerceAtLeast(3f)
            val isSelected = selectedCategoryId == item.category.id
            val isMuted = selectedCategoryId != null && !isSelected
            val color = sliceColors.getOrElse(idx) { Color(item.category.colorHex) }
                .copy(alpha = if (isMuted) 0.28f else 1f)
            drawArc(
                color = color,
                startAngle = startAngle,
                sweepAngle = (sweep - 2f).coerceAtLeast(1.5f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(
                    width = if (isSelected) selectedStroke else baseStroke,
                    cap = StrokeCap.Butt,
                ),
            )
            startAngle += sweep
        }
    }
}
