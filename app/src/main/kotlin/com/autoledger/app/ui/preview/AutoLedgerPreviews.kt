package com.autoledger.app.ui.preview

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.autoledger.app.ui.AutoLedgerTopBar
import com.autoledger.app.ai.AnomalyItem
import com.autoledger.app.ai.FinancialInsightSummary
import com.autoledger.app.ai.LedgerQueryAnswer
import com.autoledger.app.ai.MerchantSpendRank
import com.autoledger.app.ai.RecurringPaymentItem
import com.autoledger.app.ai.SlmStatus
import com.autoledger.app.data.db.AccountEntity
import com.autoledger.app.data.db.CaptureLogEntity
import com.autoledger.app.data.db.CategoryEntity
import com.autoledger.app.data.db.MerchantRuleEntity
import com.autoledger.app.data.db.TransactionEntity
import com.autoledger.app.data.model.CaptureChannel
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.data.model.RuleMatchType
import com.autoledger.app.data.model.TransactionType
import com.autoledger.app.data.prefs.LedgerSettings
import com.autoledger.app.ui.AccountSummaryItem
import com.autoledger.app.ui.AccountUsageItem
import com.autoledger.app.ui.AiUiState
import com.autoledger.app.ui.AppTab
import com.autoledger.app.ui.CategoryBreakdownItem
import com.autoledger.app.ui.LedgerUiState
import com.autoledger.app.ui.PeriodTotals
import com.autoledger.app.ui.screens.AccountsScreen
import com.autoledger.app.ui.screens.AiInsightsScreen
import com.autoledger.app.ui.screens.LedgerScreen
import com.autoledger.app.ui.screens.SettingsScreen
import com.autoledger.app.ui.screens.StatsScreen
import com.autoledger.app.ui.theme.AutoLedgerTheme
import com.autoledger.app.util.PermissionHealth
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

internal object PreviewSampleData {
    private val zone = ZoneId.of("Asia/Shanghai")
    private fun ts(day: Int, hour: Int, min: Int): Long =
        LocalDateTime.of(2026, 12, day, hour, min).atZone(zone).toInstant().toEpochMilli()

    val categories = listOf(
        CategoryEntity(1L, "餐饮美食", TransactionType.EXPENSE, "restaurant", 0xFFE65100L, 1, true),
        CategoryEntity(2L, "交通出行", TransactionType.EXPENSE, "directions_car", 0xFF1565C0L, 2, true),
        CategoryEntity(3L, "购物消费", TransactionType.EXPENSE, "shopping_bag", 0xFFC2185BL, 3, true),
        CategoryEntity(4L, "生鲜日用", TransactionType.EXPENSE, "local_grocery_store", 0xFF2E7D32L, 4, true),
        CategoryEntity(5L, "居家缴费", TransactionType.EXPENSE, "home", 0xFF00838FL, 5, true),
        CategoryEntity(6L, "休闲娱乐", TransactionType.EXPENSE, "sports_esports", 0xFF6A1B9AL, 6, true),
        CategoryEntity(7L, "其他支出", TransactionType.EXPENSE, "more_horiz", 0xFF546E7AL, 99, true),
        CategoryEntity(8L, "工资薪酬", TransactionType.INCOME, "work", 0xFF0E9F6EL, 101, true),
        CategoryEntity(9L, "消费退款", TransactionType.REFUND, "undo", 0xFF00897BL, 201, true),
        CategoryEntity(10L, "账户转账", TransactionType.TRANSFER, "swap_horiz", 0xFF5C6BC0L, 301, true),
    )

    val accounts = listOf(
        AccountEntity(1L, "招商银行(1234)", PaymentPlatform.WECHAT, "1234", "招行,招行储蓄卡", 1, false),
        AccountEntity(2L, "微信零钱", PaymentPlatform.WECHAT, null, "零钱", 2, true),
        AccountEntity(3L, "花呗", PaymentPlatform.ALIPAY, null, "蚂蚁花呗", 3, true),
        AccountEntity(4L, "工商银行(8848)", PaymentPlatform.UNIONPAY, "8848", "工行,工行信用卡", 4, false),
        AccountEntity(5L, "支付宝余额", PaymentPlatform.ALIPAY, null, "余额", 5, true),
    )

    val transactions = listOf(
        TransactionEntity(1L, 1880L, TransactionType.EXPENSE, 1L, 1L, "瑞幸咖啡(中关村店)", "招商银行(1234)", PaymentPlatform.WECHAT, CaptureChannel.ACCESSIBILITY, timestampMillis = ts(29, 9, 18), note = "生椰拿铁"),
        TransactionEntity(2L, 3650L, TransactionType.EXPENSE, 1L, 3L, "美团外卖·老乡鸡", "花呗", PaymentPlatform.ALIPAY, CaptureChannel.NOTIFICATION, timestampMillis = ts(29, 12, 24)),
        TransactionEntity(3L, 600L, TransactionType.EXPENSE, 2L, 4L, "北京地铁出行", "工商银行(8848)", PaymentPlatform.UNIONPAY, CaptureChannel.NOTIFICATION, timestampMillis = ts(29, 8, 42)),
        TransactionEntity(4L, 14800L, TransactionType.EXPENSE, 4L, 1L, "盒马鲜生(海淀店)", "招商银行(1234)", PaymentPlatform.WECHAT, CaptureChannel.BOTH, timestampMillis = ts(28, 19, 15), note = "晚餐食材与水果"),
        TransactionEntity(5L, 2890L, TransactionType.EXPENSE, 6L, 2L, "网易云音乐黑胶VIP", "微信零钱", PaymentPlatform.WECHAT, CaptureChannel.NOTIFICATION, timestampMillis = ts(28, 10, 5)),
        TransactionEntity(6L, 189900L, TransactionType.EXPENSE, 3L, 3L, "京东自营·数码旗舰店", "花呗", PaymentPlatform.ALIPAY, CaptureChannel.ACCESSIBILITY, timestampMillis = ts(25, 22, 38), note = "降噪耳机"),
        TransactionEntity(7L, 32000L, TransactionType.EXPENSE, 5L, 5L, "国家电网电费", "支付宝余额", PaymentPlatform.ALIPAY, CaptureChannel.NOTIFICATION, timestampMillis = ts(22, 14, 10)),
        TransactionEntity(8L, 12800L, TransactionType.REFUND, 9L, 3L, "淘宝服饰退款", "花呗", PaymentPlatform.ALIPAY, CaptureChannel.NOTIFICATION, timestampMillis = ts(20, 16, 40)),
        TransactionEntity(9L, 1850000L, TransactionType.INCOME, 8L, 1L, "十二月工资发放", "招商银行(1234)", PaymentPlatform.UNIONPAY, CaptureChannel.MANUAL, timestampMillis = ts(15, 10, 0)),
        TransactionEntity(10L, 6800L, TransactionType.EXPENSE, 7L, 2L, "北京星辰科技服务有限公司", "微信零钱", PaymentPlatform.WECHAT, CaptureChannel.ACCESSIBILITY, timestampMillis = ts(14, 18, 20)),
        TransactionEntity(11L, 200000L, TransactionType.TRANSFER, 10L, 1L, "信用卡自动还款", "招商银行(1234)", PaymentPlatform.UNIONPAY, CaptureChannel.MANUAL, timestampMillis = ts(10, 9, 0)),
    )

    val uiState = LedgerUiState(
        today = LocalDate.of(2026, 12, 29),
        selectedMonth = YearMonth.of(2026, 12),
        statsYearlyMode = false,
        allTransactions = transactions,
        filteredMonthTransactions = transactions,
        monthTotals = PeriodTotals(
            grossExpenseCents = 252520L,
            refundOffsetCents = 12800L,
            incomeCents = 1850000L,
            transferCents = 200000L,
        ),
        filteredTotals = PeriodTotals(
            grossExpenseCents = 252520L,
            refundOffsetCents = 12800L,
            incomeCents = 1850000L,
            transferCents = 200000L,
        ),
        statsTotals = PeriodTotals(
            grossExpenseCents = 252520L,
            refundOffsetCents = 12800L,
            incomeCents = 1850000L,
            transferCents = 200000L,
        ),
        statsCategoryBreakdown = listOf(
            CategoryBreakdownItem(categories[2], 189900L, 1, 0.752f),
            CategoryBreakdownItem(categories[4], 32000L, 1, 0.127f),
            CategoryBreakdownItem(categories[3], 14800L, 1, 0.059f),
            CategoryBreakdownItem(categories[6], 6800L, 1, 0.027f),
            CategoryBreakdownItem(categories[0], 5530L, 2, 0.022f),
            CategoryBreakdownItem(categories[5], 2890L, 1, 0.011f),
            CategoryBreakdownItem(categories[1], 600L, 1, 0.002f),
        ),
        statsPlatformBreakdown = mapOf(
            PaymentPlatform.ALIPAY to 225550L,
            PaymentPlatform.WECHAT to 26370L,
            PaymentPlatform.UNIONPAY to 600L,
            PaymentPlatform.MANUAL to 0L,
        ),
        statsDailyExpenses = (1..31).map { day ->
            day to when (day) {
                3 -> 4200L
                7 -> 8600L
                10 -> 12500L
                14 -> 6800L
                18 -> 9400L
                22 -> 32000L
                25 -> 189900L
                28 -> 17690L
                29 -> 6130L
                else -> 0L
            }
        },
        accountSummaries = listOf(
            AccountSummaryItem(accounts[0], 16680L, 1850000L, 200000L, 4),
            AccountSummaryItem(accounts[1], 9690L, 0L, 0L, 2),
            AccountSummaryItem(accounts[2], 193550L, 0L, 0L, 3),
            AccountSummaryItem(accounts[3], 600L, 0L, 0L, 1),
            AccountSummaryItem(accounts[4], 32000L, 0L, 0L, 1),
        ),
        frequentAccounts = listOf(
            AccountUsageItem(accounts[0], 24, 4, ts(29, 9, 18)),
            AccountUsageItem(accounts[2], 18, 3, ts(29, 12, 24)),
            AccountUsageItem(accounts[1], 11, 2, ts(28, 10, 5)),
            AccountUsageItem(accounts[3], 6, 1, ts(29, 8, 42)),
            AccountUsageItem(accounts[4], 3, 1, ts(22, 14, 10)),
        ),
        categories = categories,
        accounts = accounts,
        merchantRules = listOf(
            MerchantRuleEntity(1L, "瑞幸咖啡", RuleMatchType.MERCHANT_EXACT, 1L, TransactionType.EXPENSE, 100, 12),
            MerchantRuleEntity(2L, "盒马", RuleMatchType.KEYWORD, 4L, TransactionType.EXPENSE, 20, 8),
        ),
        captureLogs = listOf(
            CaptureLogEntity(1L, ts(29, 9, 18), PaymentPlatform.WECHAT, CaptureChannel.ACCESSIBILITY, "com.tencent.mm", "已入账：瑞幸咖啡 ¥18.80", "支付成功|瑞幸咖啡|¥18.80", "INSERTED", 1L),
            CaptureLogEntity(2L, ts(29, 8, 42), PaymentPlatform.UNIONPAY, CaptureChannel.NOTIFICATION, "com.unionpay", "已入账：北京地铁出行 ¥6.00", "云闪付动账提醒 6.00元", "INSERTED", 3L),
        ),
        settings = LedgerSettings(autoRecordEnabled = true, notifyOnAutoRecord = true, debugCaptureLogsEnabled = true),
        permissionHealth = PermissionHealth(
            accessibilityEnabled = true,
            accessibilityLive = true,
            notificationListenerEnabled = true,
            notificationListenerLive = true,
            postNotificationsGranted = false,
            ignoringBatteryOptimizations = false,
        ),
        financialInsight = FinancialInsightSummary(
            periodLabel = "2026年12月",
            grossExpenseCents = 252520L,
            refundOffsetCents = 12800L,
            netExpenseCents = 239720L,
            incomeCents = 1850000L,
            transferCents = 200000L,
            prevPeriodNetExpenseCents = 212000L,
            expenseChangePct = 13.1,
            expenseCount = 8,
            avgExpenseCents = 31565L,
            foodRatioPct = 22,
            weekendRatioPct = 34,
            lateNightCount = 3,
            lateNightTotalCents = 195800L,
            topCategories = listOf(
                Triple("购物消费", 189900L, 75),
                Triple("居家缴费", 32000L, 13),
                Triple("生鲜日用", 14800L, 6),
            ),
            topMerchants = listOf(
                MerchantSpendRank("京东自营·数码旗舰店", 189900L, 1),
                MerchantSpendRank("国家电网电费", 32000L, 1),
            ),
            anomalies = listOf(
                AnomalyItem(transactions[5], "购物消费", 6.0, "为当期笔均支出的 6.0 倍"),
            ),
            recurringPayments = listOf(
                RecurringPaymentItem("网易云音乐黑胶VIP", "休闲娱乐", 2890L, 4, "月度固定", ts(28, 10, 5)),
                RecurringPaymentItem("国家电网电费", "居家缴费", 32000L, 3, "月度固定", ts(22, 14, 10)),
            ),
            unclassifiedExpenseCount = 1,
        ),
    )

    val aiState = AiUiState(
        slmStatus = SlmStatus.NotInstalled,
        lastQueryAnswer = LedgerQueryAnswer(
            question = "本月餐饮花了多少？",
            scopeDescription = "本月 · 餐饮美食 · 支出",
            exactSummary = "本月 · 餐饮美食 · 支出：共 2 笔，合计 ¥55.30。\n主要明细：美团外卖·老乡鸡 ¥36.50；瑞幸咖啡(中关村店) ¥18.80",
            totalCents = 5530L,
            matchedCount = 2,
            matchedTransactions = listOf(transactions[1], transactions[0]),
            structuredFactsForSlm = "",
        ),
    )
}

@Composable
private fun PreviewChrome(
    tab: AppTab,
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    AutoLedgerTheme(darkTheme = darkTheme) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                AutoLedgerTopBar(
                    currentTab = tab,
                    searchExpanded = false,
                    activeFilterCount = 0,
                    slmStatus = PreviewSampleData.aiState.slmStatus,
                    onToggleSearch = {},
                    onOpenFilter = {},
                    onOpenAiModelSheet = {},
                    onAddAccountClick = {},
                )
            },
            floatingActionButton = {
                if (tab == AppTab.LEDGER) {
                    FloatingActionButton(
                        onClick = {},
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "手动记账")
                    }
                }
            },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    AppTab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t,
                            onClick = {},
                            icon = { Icon(t.icon, contentDescription = t.label) },
                            label = { Text(t.label) },
                        )
                    }
                }
            },
        ) { inner ->
            Box(modifier = Modifier.padding(inner)) {
                content()
            }
        }
    }
}

@Preview(name = "Ledger Light", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
fun LedgerLightPreview() {
    PreviewChrome(tab = AppTab.LEDGER, darkTheme = false) {
        LedgerScreen(
            state = PreviewSampleData.uiState,
            onPreviousMonth = {},
            onNextMonth = {},
            onPlatformFilterChange = {},
            onAccountFilterChange = {},
            onClearFilters = {},
            onSearchQueryChange = {},
            onTransactionClick = {},
            onQuickDeleteTransaction = {},
            onJumpToPermissions = {},
        )
    }
}

@Preview(name = "Ledger Dark", widthDp = 412, heightDp = 915, uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
fun LedgerDarkPreview() {
    PreviewChrome(tab = AppTab.LEDGER, darkTheme = true) {
        LedgerScreen(
            state = PreviewSampleData.uiState,
            onPreviousMonth = {},
            onNextMonth = {},
            onPlatformFilterChange = {},
            onAccountFilterChange = {},
            onClearFilters = {},
            onSearchQueryChange = {},
            onTransactionClick = {},
            onQuickDeleteTransaction = {},
            onJumpToPermissions = {},
        )
    }
}

@Preview(name = "Stats Light", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
fun StatsLightPreview() {
    PreviewChrome(tab = AppTab.STATS, darkTheme = false) {
        StatsScreen(
            state = PreviewSampleData.uiState,
            onToggleYearly = {},
            onPreviousPeriod = {},
            onNextPeriod = {},
        )
    }
}

@Preview(name = "AI Light", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
fun AiLightPreview() {
    PreviewChrome(tab = AppTab.AI, darkTheme = false) {
        AiInsightsScreen(
            state = PreviewSampleData.uiState,
            aiState = PreviewSampleData.aiState,
            onImportModel = {},
            onUnloadModel = {},
            onGenerateAiReport = {},
            onAskQuestion = {},
            onClassifyUnknowns = {},
            onTransactionClick = {},
        )
    }
}

@Preview(name = "Accounts Light", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
fun AccountsLightPreview() {
    PreviewChrome(tab = AppTab.ACCOUNTS, darkTheme = false) {
        AccountsScreen(
            state = PreviewSampleData.uiState,
            onAccountClick = {},
            onAddAccount = { _, _, _, _ -> },
            onDeleteCustomAccount = {},
        )
    }
}

@Preview(name = "Settings Light", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
fun SettingsLightPreview() {
    PreviewChrome(tab = AppTab.SETTINGS, darkTheme = false) {
        SettingsScreen(
            state = PreviewSampleData.uiState,
            onRequestPostNotificationPermission = {},
            onToggleAutoRecord = {},
            onToggleNotify = {},
            onToggleDebugLogs = {},
            onArmSnapshot = {},
            onSimulateCapture = {},
            onClearLogs = {},
            onAddCategory = { _, _, _, _ -> },
            onDeleteCustomCategory = {},
            onAddRule = { _, _, _, _ -> },
            onDeleteRule = {},
            onExportCsv = {},
            onExportJson = {},
            onImportJson = {},
            onCopyNotice = {},
        )
    }
}
