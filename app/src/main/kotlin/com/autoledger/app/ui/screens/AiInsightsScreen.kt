package com.autoledger.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.autoledger.app.ai.LedgerDateFormatter
import com.autoledger.app.ai.SlmStatus
import com.autoledger.app.data.db.TransactionEntity
import com.autoledger.app.ui.AiUiState
import com.autoledger.app.ui.LedgerUiState
import com.autoledger.app.ui.components.MoneyText
import com.autoledger.app.ui.components.SignedMoneyText
import com.autoledger.app.ui.components.formatGroupedYuan
import com.autoledger.app.ui.theme.LedgerTheme
import kotlin.math.abs

private val QUICK_QUESTIONS = listOf(
    "本月哪类花得最多？",
    "本月最大一笔支出？",
    "最近7天餐饮花了多少？",
    "有哪些固定扣款？",
    "有哪些异常大额？",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiInsightsScreen(
    state: LedgerUiState,
    aiState: AiUiState,
    listState: LazyListState = rememberLazyListState(),
    showModelSheet: Boolean = false,
    onOpenModelSheet: () -> Unit = {},
    onDismissModelSheet: () -> Unit = {},
    onToggleYearly: (Boolean) -> Unit = {},
    onPreviousPeriod: () -> Unit = {},
    onNextPeriod: () -> Unit = {},
    onImportModel: () -> Unit,
    onUnloadModel: () -> Unit,
    onGenerateAiReport: () -> Unit,
    onAskQuestion: (String) -> Unit,
    onClassifyUnknowns: () -> Unit,
    onTransactionClick: (TransactionEntity) -> Unit,
) {
    val colors = LedgerTheme.colors
    var questionInput by remember { mutableStateOf("") }
    var internalModelSheet by remember { mutableStateOf(false) }
    val modelSheetVisible = showModelSheet || internalModelSheet

    val insight = state.financialInsight
    val modelAvailable = aiState.slmStatus is SlmStatus.Ready || aiState.slmStatus is SlmStatus.Loaded
    val periodLabel = if (state.statsYearlyMode) {
        "${state.selectedMonth.year}年"
    } else {
        "${state.selectedMonth.year}年${state.selectedMonth.monthValue}月"
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Period Switcher (eliminates context switch back to Ledger/Stats)
        item(key = "ai_period_bar") {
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

        // 2. Hero Card: Natural Language Offline Ledger Q&A
        item(key = "nl_query") {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, colors.cardBorder),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Text("一句话查账", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = "纯离线精确查询",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = questionInput,
                            onValueChange = { questionInput = it },
                            placeholder = {
                                Text(
                                    text = "问问：本月餐饮花了多少？",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f),
                        )
                        FilledIconButton(
                            enabled = questionInput.isNotBlank() && !aiState.queryRunning,
                            onClick = { onAskQuestion(questionInput) },
                            modifier = Modifier.size(52.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "发送查询")
                        }
                    }

                    // Single clean scrollable row of quick prompts
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(QUICK_QUESTIONS) { quick ->
                            AssistChip(
                                onClick = {
                                    questionInput = quick
                                    onAskQuestion(quick)
                                },
                                label = { Text(quick, style = MaterialTheme.typography.labelMedium) },
                            )
                        }
                    }

                    // Exact Answer + Clickable Matched Transactions
                    aiState.lastQueryAnswer?.let { ans ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = ans.scopeDescription,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    if (ans.matchedCount > 0) {
                                        Text(
                                            text = "命中 ${ans.matchedCount} 笔",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Text(ans.exactSummary, style = MaterialTheme.typography.bodyMedium)

                                if (ans.matchedTransactions.isNotEmpty()) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    ans.matchedTransactions.take(4).forEach { tx ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { onTransactionClick(tx) }
                                                .padding(vertical = 6.dp, horizontal = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = tx.merchant,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = LedgerDateFormatter.shortTime(tx.timestampMillis),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                SignedMoneyText(
                                                    cents = tx.amountCents,
                                                    type = tx.type,
                                                    style = MaterialTheme.typography.titleSmall,
                                                )
                                                Icon(
                                                    imageVector = Icons.Rounded.ChevronRight,
                                                    contentDescription = "编辑该笔账单",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    }
                                }

                                if (aiState.queryRunning) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                        Text(
                                            text = "端侧小模型解读中...",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                if (aiState.querySlmNarration.isNotBlank()) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    Text(
                                        text = "端侧 AI 解读",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(aiState.querySlmNarration, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Structured Financial Health & Review Card
        item(key = "ai_report") {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, colors.cardBorder),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "${insight.periodLabel} 消费复盘",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )

                    if (insight.expenseCount == 0 && insight.incomeCents == 0L) {
                        Text(
                            text = "${insight.periodLabel}暂无收支记录，记入账单后将自动生成消费习惯与环比洞察。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        // Structured 3-column micro-KPI strip
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val momText = insight.expenseChangePct?.let { pct ->
                                if (pct >= 0) "+${"%.1f".format(pct)}%" else "-${"%.1f".format(abs(pct))}%"
                            } ?: "--"
                            val momColor = when {
                                insight.expenseChangePct == null -> MaterialTheme.colorScheme.onSurface
                                insight.expenseChangePct > 0 -> colors.expense
                                else -> colors.income
                            }
                            InsightMiniMetric(
                                label = "较上期",
                                value = momText,
                                valueColor = momColor,
                                modifier = Modifier.weight(1f),
                            )
                            InsightMiniMetric(
                                label = "笔均消费",
                                value = "¥${formatGroupedYuan(insight.avgExpenseCents)}",
                                modifier = Modifier.weight(1f),
                            )
                            InsightMiniMetric(
                                label = "餐饮 / 周末",
                                value = "${insight.foodRatioPct}% / ${insight.weekendRatioPct}%",
                                modifier = Modifier.weight(1f),
                            )
                        }

                        // Concise scannable highlights
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            insight.topCategories.firstOrNull()?.let { top ->
                                Text(
                                    text = "• 头号开支「${top.first}」占 ${top.third}%（¥${formatGroupedYuan(top.second)}），共 ${insight.expenseCount} 笔支出。",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            if (insight.lateNightCount >= 2) {
                                Text(
                                    text = "• 22 点后夜间消费 ${insight.lateNightCount} 笔，合计 ¥${formatGroupedYuan(insight.lateNightTotalCents)}。",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            if (insight.refundOffsetCents > 0L) {
                                Text(
                                    text = "• 本期已自动抵扣退款 ¥${formatGroupedYuan(insight.refundOffsetCents)}，净支出 ¥${formatGroupedYuan(insight.netExpenseCents)}。",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }

                        if (modelAvailable) {
                            Button(
                                enabled = !aiState.reportGenerating,
                                onClick = onGenerateAiReport,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                            ) {
                                if (aiState.reportGenerating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("端侧生成深度建议中...")
                                } else {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("生成端侧 AI 深度复盘建议")
                                }
                            }
                        } else {
                            // Calm single upgrade entry instead of disabled dead buttons
                            Surface(
                                onClick = {
                                    onOpenModelSheet()
                                    internalModelSheet = true
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Memory,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "解锁本地 AI 深度解读与自动归类",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                        Text(
                                            text = "导入离线小模型即可本地推理，全程零联网",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = "打开模型管理",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                }
                            }
                        }

                        if (aiState.slmReportText.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "端侧 AI 深度建议",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(aiState.slmReportText, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Conditional Unknown Merchant Action Banner (only shown when needed)
        if (insight.unclassifiedExpenseCount > 0) {
            item(key = "smart_classify") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, colors.cardBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "${insight.unclassifiedExpenseCount} 笔未细分商户待整理",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (modelAvailable) {
                                    "可交由本地小模型智能归类并永久记住商户"
                                } else {
                                    "导入离线小模型后可一键批量归类"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        if (modelAvailable) {
                            FilledTonalButton(
                                enabled = !aiState.classifyingUnknowns,
                                onClick = onClassifyUnknowns,
                            ) {
                                if (aiState.classifyingUnknowns) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("智能归类")
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    onOpenModelSheet()
                                    internalModelSheet = true
                                },
                            ) {
                                Text("去导入")
                            }
                        }
                    }
                }
            }
        }

        // 5. Anomalies Card
        item(key = "anomalies") {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, colors.cardBorder),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = colors.expense, modifier = Modifier.size(20.dp))
                        Text(
                            text = "大额偏离提醒（${insight.anomalies.size}）",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    if (insight.anomalies.isEmpty()) {
                        Text(
                            text = "本周期消费平稳，暂未检测到明显偏离日常均值的大额支出。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        insight.anomalies.forEachIndexed { idx, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onTransactionClick(item.transaction) }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = item.transaction.merchant,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${LedgerDateFormatter.shortTime(item.transaction.timestampMillis)} · ${item.categoryName} · ${item.reason}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                MoneyText(
                                    cents = item.transaction.amountCents,
                                    signPrefix = "-",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.expense,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            if (idx < insight.anomalies.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            }
                        }
                    }
                }
            }
        }

        // 6. Recurring / Subscription Detection Card
        item(key = "recurring") {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, colors.cardBorder),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Repeat, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Text(
                                text = "固定扣款与订阅（${insight.recurringPayments.size}）",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        if (insight.recurringPayments.isNotEmpty()) {
                            val totalFixed = insight.recurringPayments.sumOf { it.estimatedAmountCents }
                            Text(
                                text = "约 ¥${formatGroupedYuan(totalFixed)}/期",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    if (insight.recurringPayments.isEmpty()) {
                        Text(
                            text = "暂未发现跨月重复扣款或会员/水电等周期账单，记录满 2 个月后识别更精准。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        insight.recurringPayments.forEachIndexed { idx, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = item.merchant,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${item.cadenceLabel} · ${item.categoryName} · 已出现 ${item.occurrences} 次",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                MoneyText(
                                    cents = item.estimatedAmountCents,
                                    prefix = "约 ¥",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            if (idx < insight.recurringPayments.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            }
                        }
                    }
                }
            }
        }
    }

    // Dedicated Local SLM Engine Management Sheet (keeps technical jargon off main screen)
    if (modelSheetVisible) {
        ModalBottomSheet(
            onDismissRequest = {
                internalModelSheet = false
                onDismissModelSheet()
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("端侧离线小模型引擎", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    val badge = when (val s = aiState.slmStatus) {
                        SlmStatus.NotInstalled -> "未导入"
                        is SlmStatus.Ready -> "已就绪 · ${s.sizeMb}MB"
                        is SlmStatus.Loading -> "加载中"
                        is SlmStatus.Loaded -> "已加载 (${s.backendName})"
                        is SlmStatus.Error -> "异常"
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (modelAvailable) colors.income.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (modelAvailable) colors.income else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                val desc = when (val s = aiState.slmStatus) {
                    SlmStatus.NotInstalled -> "当前使用纯本地精确统计引擎。导入 .litertlm 模型（如 Qwen3-0.6B）后即可开启端侧深度复盘与未知商户语义分类，全程零网络权限，空闲 45 秒自动释放内存。"
                    is SlmStatus.Ready -> "模型文件：${s.fileName}。采用按需加载，平时零后台内存占用，用完 45 秒自动卸载。"
                    is SlmStatus.Loading -> "正在本地初始化 ${s.fileName}（首次 GPU 编译着色器可能需要几秒）..."
                    is SlmStatus.Loaded -> "模型 ${s.fileName} 运行在 ${s.backendName} 上，纯离线推理，空闲 45 秒后自动释放。"
                    is SlmStatus.Error -> "错误：${s.message}"
                }
                Text(desc, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onImportModel,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (modelAvailable) "更换本地模型" else "导入 .litertlm 模型")
                    }
                    if (aiState.slmStatus is SlmStatus.Loaded) {
                        OutlinedButton(
                            onClick = onUnloadModel,
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text("释放内存")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightMiniMetric(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
