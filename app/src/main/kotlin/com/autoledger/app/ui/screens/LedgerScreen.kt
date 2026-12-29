package com.autoledger.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.autoledger.app.data.db.AccountEntity
import com.autoledger.app.data.db.CategoryEntity
import com.autoledger.app.data.db.TransactionEntity
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.data.model.TransactionType
import com.autoledger.app.ui.AccountUsageItem
import com.autoledger.app.ui.LedgerUiState
import com.autoledger.app.ui.components.CategoryVisuals
import com.autoledger.app.ui.components.MoneyText
import com.autoledger.app.ui.components.SignedMoneyText
import com.autoledger.app.ui.components.formatGroupedYuan
import com.autoledger.app.ui.theme.LedgerTheme
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerScreen(
    state: LedgerUiState,
    listState: LazyListState = rememberLazyListState(),
    searchExpanded: Boolean = false,
    showFilterSheet: Boolean = false,
    onDismissFilterSheet: () -> Unit = {},
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectMonth: (YearMonth) -> Unit = {},
    onJumpToCurrentMonth: () -> Unit = {},
    onPlatformFilterChange: (PaymentPlatform?) -> Unit,
    onAccountFilterChange: (Long?) -> Unit,
    onCategoryFilterChange: (Long?) -> Unit = {},
    onClearFilters: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onTransactionClick: (TransactionEntity) -> Unit,
    onQuickDeleteTransaction: (TransactionEntity) -> Unit,
    onJumpToPermissions: () -> Unit,
    onCreateTransaction: () -> Unit = {},
    onSimulateSampleCapture: () -> Unit = {},
    onOpenFilterSheet: () -> Unit = {},
) {
    val categoryMap = remember(state.categories) { state.categories.associateBy { it.id } }
    val accountMap = remember(state.accounts) { state.accounts.associateBy { it.id } }
    val zone = remember { ZoneId.systemDefault() }
    val groupedByDay = remember(state.filteredMonthTransactions) {
        state.filteredMonthTransactions.groupBy { tx ->
            Instant.ofEpochMilli(tx.timestampMillis).atZone(zone).toLocalDate()
        }
    }

    var showMonthPicker by remember { mutableStateOf(false) }

    val hasActiveFilters = state.platformFilter != null ||
        state.accountFilterId != null ||
        state.categoryFilterId != null ||
        state.searchQuery.isNotBlank()

    val selectedAccount = state.accountFilterId?.let { accountMap[it] }
    val selectedCategory = state.categoryFilterId?.let { categoryMap[it] }
    val isCurrentMonth = state.selectedMonth == YearMonth.from(state.today)

    val readyCount = remember(state.permissionHealth) {
        listOf(
            state.permissionHealth.accessibilityEnabled,
            state.permissionHealth.notificationListenerEnabled,
            state.permissionHealth.postNotificationsGranted,
            state.permissionHealth.ignoringBatteryOptimizations,
        ).count { it }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Expandable Search Bar (shown only when user activates Search or has query)
        item(key = "search_bar") {
            AnimatedVisibility(
                visible = searchExpanded || state.searchQuery.isNotBlank(),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("搜索商户、备注、账户或卡尾号...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = if (state.searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "清除搜索")
                            }
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 2.dp),
                )
            }
        }

        // 2. Compact Stepped Permission Banner (warm amber, non-intrusive)
        if (!state.permissionHealth.coreReady) {
            item(key = "perm_banner") {
                val nextStepText = when {
                    !state.permissionHealth.accessibilityEnabled -> "下一步：开启无障碍服务以识别支付页"
                    !state.permissionHealth.notificationListenerEnabled -> "下一步：开启通知使用权以兜底免密扣款"
                    !state.permissionHealth.postNotificationsGranted -> "下一步：授予通知权限以支持卡片一键撤销"
                    else -> "建议关闭省电限制以防后台休眠"
                }
                Surface(
                    onClick = onJumpToPermissions,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "自动记账守护未就绪（$readyCount/4）",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = nextStepText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.tertiary,
                        ) {
                            Text(
                                text = "去配置",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onTertiary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }

        // 3. Refined Deep-Emerald Financial Hero Summary Card
        item(key = "summary_card") {
            val colors = LedgerTheme.colors
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(colors.heroStart, colors.heroEnd),
                        ),
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Month navigation (48dp touch targets) + clickable auto-record status pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.offset(x = (-10).dp),
                        ) {
                            IconButton(
                                onClick = onPreviousMonth,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronLeft,
                                    contentDescription = "上个月",
                                    tint = colors.heroOnSurface,
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showMonthPicker = true }
                                    .padding(horizontal = 2.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${state.selectedMonth.year}年${state.selectedMonth.monthValue}月",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.heroOnSurface,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDropDown,
                                    contentDescription = "选择月份",
                                    tint = colors.heroOnSurfaceMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = onNextMonth,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "下个月",
                                    tint = colors.heroOnSurface,
                                )
                            }
                            if (!isCurrentMonth) {
                                Surface(
                                    onClick = onJumpToCurrentMonth,
                                    shape = RoundedCornerShape(50),
                                    color = colors.heroChipContainer,
                                ) {
                                    Text(
                                        text = "回本月",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.heroOnSurface,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }

                        Surface(
                            onClick = onJumpToPermissions,
                            shape = RoundedCornerShape(50),
                            color = colors.heroChipContainer,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (state.settings.autoRecordEnabled) Color(0xFF5CF2B8)
                                            else Color(0xFFFFC978),
                                        ),
                                )
                                Text(
                                    text = if (state.settings.autoRecordEnabled) "离线自动记" else "已暂停",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.heroOnSurface,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    // Primary Metric: Net Expense + MoM Delta Badge
                    Column(
                        modifier = Modifier.padding(horizontal = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "本月净支出",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.heroOnSurfaceMuted,
                            )
                            state.financialInsight.expenseChangePct?.let { pct ->
                                val isUp = pct >= 0
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = colors.heroChipContainer,
                                ) {
                                    Text(
                                        text = if (isUp) "较上月 +${"%.1f".format(pct)}%" else "较上月 -${"%.1f".format(abs(pct))}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.heroOnSurface,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                        MoneyText(
                            cents = state.monthTotals.netExpenseCents,
                            style = MaterialTheme.typography.displaySmall,
                            color = colors.heroOnSurface,
                            fontWeight = FontWeight.Bold,
                            emphasizeHierarchy = true,
                        )
                    }

                    // Secondary Metrics Row: Income & Balance
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "收入",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.heroOnSurfaceMuted,
                            )
                            MoneyText(
                                cents = state.monthTotals.incomeCents,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.heroOnSurface,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "结余",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.heroOnSurfaceMuted,
                            )
                            MoneyText(
                                cents = state.monthTotals.balanceCents,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.heroOnSurface,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    if (state.monthTotals.refundOffsetCents > 0L || state.monthTotals.transferCents > 0L) {
                        HorizontalDivider(color = colors.heroDivider)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            if (state.monthTotals.refundOffsetCents > 0L) {
                                Text(
                                    text = "已抵扣退款 ¥${formatGroupedYuan(state.monthTotals.refundOffsetCents)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.heroOnSurfaceMuted,
                                )
                            }
                            if (state.monthTotals.transferCents > 0L) {
                                Text(
                                    text = "转账 ¥${formatGroupedYuan(state.monthTotals.transferCents)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.heroOnSurfaceMuted,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Active Filter Strip (appears ONLY when filters are active — keeps first screen focused on bills!)
        if (hasActiveFilters) {
            item(key = "active_filter_strip") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val summaryText = buildString {
                            val parts = mutableListOf<String>()
                            selectedCategory?.let { parts.add(it.name) }
                            selectedAccount?.let { parts.add(it.name) }
                            state.platformFilter?.let { parts.add(it.label) }
                            if (state.searchQuery.isNotBlank()) parts.add("“${state.searchQuery.trim()}”")
                            append(parts.joinToString(" · "))
                            append(" · ${state.filteredMonthTransactions.size}笔")
                            if (state.filteredTotals.netExpenseCents > 0L) {
                                append(" · 支¥${formatGroupedYuan(state.filteredTotals.netExpenseCents)}")
                            }
                            if (state.filteredTotals.incomeCents > 0L) {
                                append(" · 收¥${formatGroupedYuan(state.filteredTotals.incomeCents)}")
                            }
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clickable(onClick = onOpenFilterSheet)
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FilterList,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = summaryText,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(onClick = onClearFilters) {
                            Text("重置")
                        }
                    }
                }
            }
        }

        // 5. Transaction Stream or Actionable Empty State
        if (groupedByDay.isEmpty()) {
            item(key = "empty") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, LedgerTheme.colors.cardBorder),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp, horizontal = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Text(
                            text = if (hasActiveFilters) "当前筛选条件下暂无账单" else "本月暂无账单记录",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (hasActiveFilters) {
                                "可切换其他月份，或重置筛选查看全部账单。"
                            } else {
                                "微信、支付宝与云闪付消费后将自动离线入账；你也可以立即手动记一笔，或先体验一次模拟入账。"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(4.dp))
                        if (hasActiveFilters) {
                            OutlinedButton(onClick = onClearFilters) {
                                Text("清除筛选条件")
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = onCreateTransaction) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("手动记一笔")
                                }
                                FilledTonalButton(onClick = onSimulateSampleCapture) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("体验模拟入账")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            groupedByDay.forEach { (date, dayList) ->
                item(key = "day_$date") {
                    DayGroupCard(
                        date = date,
                        today = state.today,
                        transactions = dayList,
                        categoryMap = categoryMap,
                        accountMap = accountMap,
                        onTransactionClick = onTransactionClick,
                        onDirectDelete = onQuickDeleteTransaction,
                    )
                }
            }
        }
    }

    // Unified Filter Sheet (Platform + Category + Frequent Accounts)
    if (showFilterSheet) {
        LedgerFilterSheet(
            state = state,
            onPlatformFilterChange = onPlatformFilterChange,
            onAccountFilterChange = onAccountFilterChange,
            onCategoryFilterChange = onCategoryFilterChange,
            onClearFilters = {
                onClearFilters()
                onDismissFilterSheet()
            },
            onDismiss = onDismissFilterSheet,
        )
    }

    // Month-Year Quick Picker Sheet
    if (showMonthPicker) {
        MonthYearPickerSheet(
            selected = state.selectedMonth,
            current = YearMonth.from(state.today),
            onSelect = {
                onSelectMonth(it)
                showMonthPicker = false
            },
            onDismiss = { showMonthPicker = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun LedgerFilterSheet(
    state: LedgerUiState,
    onPlatformFilterChange: (PaymentPlatform?) -> Unit,
    onAccountFilterChange: (Long?) -> Unit,
    onCategoryFilterChange: (Long?) -> Unit,
    onClearFilters: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val frequentlyUsed = remember(state.frequentAccounts) { state.frequentAccounts.filter { it.totalCount > 0 } }
    val otherAccounts = remember(state.frequentAccounts) { state.frequentAccounts.filter { it.totalCount == 0 } }
    val expenseAndIncomeCategories = remember(state.categories) {
        state.categories.filter { it.type == TransactionType.EXPENSE || it.type == TransactionType.INCOME }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("筛选本月账单", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                TextButton(onClick = onClearFilters) {
                    Text("全部重置")
                }
            }

            // Platform section
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("支付平台", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.platformFilter == null,
                        onClick = { onPlatformFilterChange(null) },
                        label = { Text("全部") },
                    )
                    PaymentPlatform.entries.forEach { p ->
                        FilterChip(
                            selected = state.platformFilter == p,
                            onClick = { onPlatformFilterChange(if (state.platformFilter == p) null else p) },
                            label = { Text(p.label) },
                        )
                    }
                }
            }

            // Category section
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("收支分类", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = state.categoryFilterId == null,
                        onClick = { onCategoryFilterChange(null) },
                        label = { Text("全部分类") },
                    )
                    expenseAndIncomeCategories.forEach { cat ->
                        FilterChip(
                            selected = state.categoryFilterId == cat.id,
                            onClick = { onCategoryFilterChange(if (state.categoryFilterId == cat.id) null else cat.id) },
                            label = { Text(cat.name) },
                        )
                    }
                }
            }

            // Frequent accounts section
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text("按支付账户", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                AccountFilterOptionRow(
                    title = "全部账户",
                    subtitle = "显示所有账户的流水",
                    accentColor = MaterialTheme.colorScheme.primary,
                    selected = state.accountFilterId == null,
                    onClick = { onAccountFilterChange(null) },
                )
                (frequentlyUsed + otherAccounts).forEach { usage ->
                    AccountFilterOptionRow(
                        title = usage.account.name,
                        subtitle = buildString {
                            append(usage.account.platform.label)
                            usage.account.cardLast4?.let { append(" · 尾号$it") }
                            if (usage.totalCount > 0) {
                                append(" · 累计 ${usage.totalCount} 笔")
                            } else {
                                append(" · 暂无记录")
                            }
                        },
                        accentColor = CategoryVisuals.adaptivePlatformColor(usage.account.platform),
                        selected = state.accountFilterId == usage.account.id,
                        onClick = { onAccountFilterChange(if (state.accountFilterId == usage.account.id) null else usage.account.id) },
                    )
                }
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Text("查看 ${state.filteredMonthTransactions.size} 笔账单")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MonthYearPickerSheet(
    selected: YearMonth,
    current: YearMonth,
    onSelect: (YearMonth) -> Unit,
    onDismiss: () -> Unit,
) {
    var displayYear by remember(selected) { mutableIntStateOf(selected.year) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { displayYear -= 1 }) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "上一年")
                }
                Text(
                    text = "${displayYear}年",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(onClick = { displayYear += 1 }) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "下一年")
                }
            }

            for (row in 0 until 3) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    for (col in 1..4) {
                        val m = row * 4 + col
                        val ym = YearMonth.of(displayYear, m)
                        val isSelected = ym == selected
                        val isCurrent = ym == current
                        Surface(
                            onClick = { onSelect(ym) },
                            shape = RoundedCornerShape(14.dp),
                            color = when {
                                isSelected -> MaterialTheme.colorScheme.primary
                                isCurrent -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surfaceContainer
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${m}月",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (isSelected || isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = when {
                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                        isCurrent -> MaterialTheme.colorScheme.onPrimaryContainer
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountFilterOptionRow(
    title: String,
    subtitle: String,
    accentColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountBalanceWallet,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "已选中",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun DayGroupCard(
    date: LocalDate,
    today: LocalDate,
    transactions: List<TransactionEntity>,
    categoryMap: Map<Long, CategoryEntity>,
    accountMap: Map<Long, AccountEntity>,
    onTransactionClick: (TransactionEntity) -> Unit,
    onDirectDelete: (TransactionEntity) -> Unit,
) {
    val dateLabel = remember(date, today) {
        val base = date.format(DateTimeFormatter.ofPattern("MM月dd日"))
        when (date) {
            today -> "今天 · $base"
            today.minusDays(1) -> "昨天 · $base"
            else -> base
        }
    }
    val dayNetExpense = remember(transactions) {
        val exp = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountCents }
        val ref = transactions.filter { it.type == TransactionType.REFUND }.sumOf { it.amountCents }
        (exp - ref).coerceAtLeast(0L)
    }
    val dayIncome = remember(transactions) {
        transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountCents }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, LedgerTheme.colors.cardBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (dayNetExpense > 0) {
                        Text(
                            text = "支 ¥${formatGroupedYuan(dayNetExpense)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (dayIncome > 0) {
                        Text(
                            text = "收 ¥${formatGroupedYuan(dayIncome)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = LedgerTheme.colors.income,
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

            transactions.forEachIndexed { idx, tx ->
                key(tx.id) {
                    SwipeableTransactionRow(
                        tx = tx,
                        category = categoryMap[tx.categoryId],
                        account = accountMap[tx.accountId],
                        onClick = { onTransactionClick(tx) },
                        onSwipeLeftDelete = { onDirectDelete(tx) },
                    )
                }
                if (idx < transactions.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 68.dp, end = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableTransactionRow(
    tx: TransactionEntity,
    category: CategoryEntity?,
    account: AccountEntity?,
    onClick: () -> Unit,
    onSwipeLeftDelete: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val dismissState = rememberSwipeToDismissBoxState()

    val isReadyToDelete = dismissState.targetValue == SwipeToDismissBoxValue.EndToStart
    LaunchedEffect(isReadyToDelete) {
        if (isReadyToDelete) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) {
            onSwipeLeftDelete()
            dismissState.reset()
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            val isSwipingLeft = dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart
            val bgColor by animateColorAsState(
                targetValue = when {
                    !isSwipingLeft -> Color.Transparent
                    isReadyToDelete -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.errorContainer
                },
                label = "swipe_delete_bg",
            )
            val contentColor by animateColorAsState(
                targetValue = if (isReadyToDelete) {
                    MaterialTheme.colorScheme.onError
                } else {
                    MaterialTheme.colorScheme.onErrorContainer
                },
                label = "swipe_delete_fg",
            )
            val iconScale by animateFloatAsState(
                targetValue = if (isReadyToDelete) 1.12f else 0.92f,
                label = "swipe_delete_scale",
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                if (isSwipingLeft) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = if (isReadyToDelete) Icons.Rounded.Delete else Icons.Rounded.DeleteOutline,
                            contentDescription = "删除账单",
                            tint = contentColor,
                            modifier = Modifier
                                .size(22.dp)
                                .scale(iconScale),
                        )
                        Text(
                            text = if (isReadyToDelete) "松手删除" else "左滑删除",
                            style = MaterialTheme.typography.labelLarge,
                            color = contentColor,
                        )
                    }
                }
            }
        },
        content = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                TransactionRow(
                    tx = tx,
                    category = category,
                    account = account,
                    onClick = onClick,
                )
            }
        },
    )
}

@Composable
private fun TransactionRow(
    tx: TransactionEntity,
    category: CategoryEntity?,
    account: AccountEntity?,
    onClick: () -> Unit,
) {
    val timeText = remember(tx.timestampMillis) {
        Instant.ofEpochMilli(tx.timestampMillis)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("HH:mm"))
    }
    val catColor = CategoryVisuals.adaptiveCategoryColor(category?.colorHex ?: 0xFF546E7AL)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(catColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = CategoryVisuals.iconFor(category?.iconKey ?: ""),
                contentDescription = null,
                tint = catColor,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = tx.merchant,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = buildString {
                append(category?.name ?: "未分类")
                append(" · ")
                val accName = account?.name ?: "默认账户"
                append(accName)
                if (!accName.contains(tx.platform.label) && tx.platform != PaymentPlatform.MANUAL) {
                    append(" · ")
                    append(tx.platform.label)
                }
                append(" · ")
                append(timeText)
                if (tx.note.isNotBlank()) {
                    append(" · ")
                    append(tx.note)
                }
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(1.dp)) {
            SignedMoneyText(
                cents = tx.amountCents,
                type = tx.type,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (!tx.type.countsInTotals) {
                Text(
                    text = tx.type.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
