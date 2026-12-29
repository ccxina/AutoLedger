package com.autoledger.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.autoledger.app.AutoLedgerApp
import com.autoledger.app.ai.FinancialInsightEngine
import com.autoledger.app.ai.FinancialInsightSummary
import com.autoledger.app.ai.LedgerQueryAnswer
import com.autoledger.app.ai.NaturalLanguageLedgerQuery
import com.autoledger.app.ai.SlmStatus
import com.autoledger.app.data.db.AccountEntity
import com.autoledger.app.data.db.CaptureLogEntity
import com.autoledger.app.data.db.CategoryEntity
import com.autoledger.app.data.db.MerchantRuleEntity
import com.autoledger.app.data.db.TransactionEntity
import com.autoledger.app.data.model.CaptureChannel
import com.autoledger.app.data.model.MoneyFormat
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.data.model.RuleMatchType
import com.autoledger.app.data.model.TransactionType
import com.autoledger.app.data.prefs.LedgerSettings
import com.autoledger.app.engine.CaptureOutcome
import com.autoledger.app.engine.RawCaptureEvent
import com.autoledger.app.util.PermissionHealth
import com.autoledger.app.util.PermissionHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class PeriodTotals(
    val grossExpenseCents: Long = 0L,
    val refundOffsetCents: Long = 0L,
    val incomeCents: Long = 0L,
    val transferCents: Long = 0L,
) {
    val netExpenseCents: Long get() = (grossExpenseCents - refundOffsetCents).coerceAtLeast(0L)
    val balanceCents: Long get() = incomeCents - netExpenseCents
}

data class CategoryBreakdownItem(
    val category: CategoryEntity,
    val totalCents: Long,
    val count: Int,
    val ratio: Float,
)

data class AccountSummaryItem(
    val account: AccountEntity,
    val expenseCents: Long,
    val incomeCents: Long,
    val transferCents: Long,
    val transactionCount: Int,
)

data class AccountUsageItem(
    val account: AccountEntity,
    val totalCount: Int,
    val monthCount: Int,
    val lastUsedMillis: Long,
)

data class SnackbarNotification(
    val id: Long = System.nanoTime(),
    val message: String,
    val actionLabel: String? = null,
    val undoTransaction: TransactionEntity? = null,
)

data class LedgerUiState(
    val today: LocalDate = LocalDate.now(),
    val selectedMonth: YearMonth = YearMonth.now(),
    val statsYearlyMode: Boolean = false,
    val statsIncomeMode: Boolean = false,
    val platformFilter: PaymentPlatform? = null,
    val accountFilterId: Long? = null,
    val categoryFilterId: Long? = null,
    val searchQuery: String = "",
    val allTransactions: List<TransactionEntity> = emptyList(),
    val filteredMonthTransactions: List<TransactionEntity> = emptyList(),
    val statsPeriodTransactions: List<TransactionEntity> = emptyList(),
    val monthTotals: PeriodTotals = PeriodTotals(),
    val filteredTotals: PeriodTotals = PeriodTotals(),
    val statsTotals: PeriodTotals = PeriodTotals(),
    val statsCategoryBreakdown: List<CategoryBreakdownItem> = emptyList(),
    val statsPlatformBreakdown: Map<PaymentPlatform, Long> = emptyMap(),
    val statsDailyExpenses: List<Pair<Int, Long>> = emptyList(),
    val accountSummaries: List<AccountSummaryItem> = emptyList(),
    val frequentAccounts: List<AccountUsageItem> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val accounts: List<AccountEntity> = emptyList(),
    val merchantRules: List<MerchantRuleEntity> = emptyList(),
    val captureLogs: List<CaptureLogEntity> = emptyList(),
    val settings: LedgerSettings = LedgerSettings(),
    val permissionHealth: PermissionHealth = PermissionHealth(false, false, false, false, false, false),
    val financialInsight: FinancialInsightSummary = FinancialInsightSummary(
        periodLabel = "",
        grossExpenseCents = 0L,
        refundOffsetCents = 0L,
        netExpenseCents = 0L,
        incomeCents = 0L,
        transferCents = 0L,
        prevPeriodNetExpenseCents = 0L,
        expenseChangePct = null,
        expenseCount = 0,
        avgExpenseCents = 0L,
        foodRatioPct = 0,
        weekendRatioPct = 0,
        lateNightCount = 0,
        lateNightTotalCents = 0L,
        topCategories = emptyList(),
        topMerchants = emptyList(),
        anomalies = emptyList(),
        recurringPayments = emptyList(),
        unclassifiedExpenseCount = 0,
    ),
)

data class AiUiState(
    val slmStatus: SlmStatus = SlmStatus.NotInstalled,
    val slmReportText: String = "",
    val reportGenerating: Boolean = false,
    val lastQueryAnswer: LedgerQueryAnswer? = null,
    val querySlmNarration: String = "",
    val queryRunning: Boolean = false,
    val classifyingUnknowns: Boolean = false,
)

class LedgerViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as AutoLedgerApp
    private val container = app.container
    private val repository = container.repository
    private val prefs = container.prefs
    private val slmEngine = container.slmEngine

    private val _aiState = MutableStateFlow(AiUiState(slmStatus = slmEngine.status.value))
    val aiState: StateFlow<AiUiState> = _aiState.asStateFlow()

    init {
        viewModelScope.launch {
            slmEngine.status.collect { st ->
                _aiState.value = _aiState.value.copy(slmStatus = st)
            }
        }
    }

    private val _today = MutableStateFlow(LocalDate.now())
    private val _selectedMonth = MutableStateFlow(YearMonth.now())
    private val _statsYearlyMode = MutableStateFlow(false)
    private val _statsIncomeMode = MutableStateFlow(false)
    private val _platformFilter = MutableStateFlow<PaymentPlatform?>(null)
    private val _accountFilterId = MutableStateFlow<Long?>(null)
    private val _categoryFilterId = MutableStateFlow<Long?>(null)
    private val _searchQuery = MutableStateFlow("")
    private val _permissionHealth = MutableStateFlow(PermissionHelper.checkHealth(application))

    private val _editingTransaction = MutableStateFlow<TransactionEntity?>(null)
    val editingTransaction: StateFlow<TransactionEntity?> = _editingTransaction.asStateFlow()

    private val _showCreateSheet = MutableStateFlow(false)
    val showCreateSheet: StateFlow<Boolean> = _showCreateSheet.asStateFlow()

    private val _snackbarNotification = MutableStateFlow<SnackbarNotification?>(null)
    val snackbarNotification: StateFlow<SnackbarNotification?> = _snackbarNotification.asStateFlow()

    private data class CoreData(
        val transactions: List<TransactionEntity>,
        val categories: List<CategoryEntity>,
        val accounts: List<AccountEntity>,
        val rules: List<MerchantRuleEntity>,
        val logs: List<CaptureLogEntity>,
    )

    private data class PeriodFilter(
        val today: LocalDate,
        val month: YearMonth,
        val yearlyMode: Boolean,
        val incomeMode: Boolean,
    )

    private data class FilterState(
        val today: LocalDate,
        val month: YearMonth,
        val yearlyMode: Boolean,
        val incomeMode: Boolean,
        val platform: PaymentPlatform?,
        val accountId: Long?,
        val categoryId: Long?,
        val query: String,
    )

    private val coreDataFlow = combine(
        repository.transactions,
        repository.categories,
        repository.accounts,
        repository.merchantRules,
        repository.captureLogs,
    ) { txs, cats, accs, rules, logs ->
        CoreData(txs, cats, accs, rules, logs)
    }

    private val periodFlow = combine(
        _today,
        _selectedMonth,
        _statsYearlyMode,
        _statsIncomeMode,
    ) { today, month, yearly, income ->
        PeriodFilter(today, month, yearly, income)
    }

    private val filterFlow = combine(
        periodFlow,
        _platformFilter,
        _accountFilterId,
        _categoryFilterId,
        _searchQuery,
    ) { period, platform, accountId, categoryId, query ->
        FilterState(
            today = period.today,
            month = period.month,
            yearlyMode = period.yearlyMode,
            incomeMode = period.incomeMode,
            platform = platform,
            accountId = accountId,
            categoryId = categoryId,
            query = query,
        )
    }

    val uiState: StateFlow<LedgerUiState> = combine(
        coreDataFlow,
        filterFlow,
        prefs.settings,
        _permissionHealth,
    ) { core, filter, settings, health ->
        val zone = ZoneId.systemDefault()
        val monthStart = filter.month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val monthEnd = filter.month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L

        val monthTxs = core.transactions.filter { it.timestampMillis in monthStart..monthEnd }
        val accountNameMap = core.accounts.associate { it.id to it.name }
        val categoryMap = core.categories.associateBy { it.id }
        val activeAccountFilterId = filter.accountId?.takeIf { it in accountNameMap }
        val activeCategoryFilterId = filter.categoryId?.takeIf { it in categoryMap }
        val filteredMonthTxs = filterTransactions(
            transactions = monthTxs,
            platformFilter = filter.platform,
            accountFilterId = activeAccountFilterId,
            searchQuery = filter.query,
            accountNameById = accountNameMap,
            categoryFilterId = activeCategoryFilterId,
        )

        val statsTxs = if (filter.yearlyMode) {
            val yearStart = YearMonth.of(filter.month.year, 1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val yearEnd = YearMonth.of(filter.month.year + 1, 1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
            core.transactions.filter { it.timestampMillis in yearStart..yearEnd }
        } else {
            monthTxs
        }

        val monthTotals = computeTotals(monthTxs)
        val filteredTotals = computeTotals(filteredMonthTxs)
        val statsTotals = computeTotals(statsTxs)

        val statsTargetType = if (filter.incomeMode) TransactionType.INCOME else TransactionType.EXPENSE
        val statsScopedTxs = statsTxs.filter { it.type == statsTargetType }
        val totalForRatio = statsScopedTxs.sumOf { it.amountCents }.coerceAtLeast(1L)
        val breakdown = statsScopedTxs
            .groupBy { it.categoryId }
            .mapNotNull { (catId, list) ->
                val cat = categoryMap[catId] ?: return@mapNotNull null
                val sum = list.sumOf { it.amountCents }
                CategoryBreakdownItem(
                    category = cat,
                    totalCents = sum,
                    count = list.size,
                    ratio = sum.toFloat() / totalForRatio.toFloat(),
                )
            }
            .sortedByDescending { it.totalCents }

        val platformBreakdown = statsScopedTxs
            .groupBy { it.platform }
            .mapValues { (_, list) -> list.sumOf { it.amountCents } }

        val dailySeries = if (!filter.yearlyMode) {
            val byDay = statsScopedTxs.groupBy {
                Instant.ofEpochMilli(it.timestampMillis).atZone(zone).dayOfMonth
            }.mapValues { (_, list) -> list.sumOf { it.amountCents } }
            (1..filter.month.lengthOfMonth()).map { day -> day to (byDay[day] ?: 0L) }
        } else {
            val byMonth = statsScopedTxs.groupBy {
                Instant.ofEpochMilli(it.timestampMillis).atZone(zone).monthValue
            }.mapValues { (_, list) -> list.sumOf { it.amountCents } }
            (1..12).map { m -> m to (byMonth[m] ?: 0L) }
        }

        val accountSummaries = core.accounts.map { acc ->
            val accTxs = monthTxs.filter { it.accountId == acc.id }
            AccountSummaryItem(
                account = acc,
                expenseCents = accTxs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountCents },
                incomeCents = accTxs.filter { it.type == TransactionType.INCOME }.sumOf { it.amountCents },
                transferCents = accTxs.filter { it.type == TransactionType.TRANSFER }.sumOf { it.amountCents },
                transactionCount = accTxs.size,
            )
        }
        val frequentAccounts = rankFrequentAccounts(
            accounts = core.accounts,
            allTransactions = core.transactions,
            monthTransactions = monthTxs,
        )

        val insight = FinancialInsightEngine.analyze(
            allTransactions = core.transactions,
            categories = core.categories,
            selectedMonth = filter.month,
            yearlyMode = filter.yearlyMode,
            zone = zone,
        )

        LedgerUiState(
            today = filter.today,
            selectedMonth = filter.month,
            statsYearlyMode = filter.yearlyMode,
            statsIncomeMode = filter.incomeMode,
            platformFilter = filter.platform,
            accountFilterId = activeAccountFilterId,
            categoryFilterId = activeCategoryFilterId,
            searchQuery = filter.query,
            allTransactions = core.transactions,
            filteredMonthTransactions = filteredMonthTxs,
            statsPeriodTransactions = statsTxs,
            monthTotals = monthTotals,
            filteredTotals = filteredTotals,
            statsTotals = statsTotals,
            statsCategoryBreakdown = breakdown,
            statsPlatformBreakdown = platformBreakdown,
            statsDailyExpenses = dailySeries,
            accountSummaries = accountSummaries,
            frequentAccounts = frequentAccounts,
            categories = core.categories,
            accounts = core.accounts,
            merchantRules = core.rules,
            captureLogs = core.logs,
            settings = settings,
            permissionHealth = health,
            financialInsight = insight,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LedgerUiState())

    private fun computeTotals(txs: List<TransactionEntity>): PeriodTotals {
        var expense = 0L
        var refund = 0L
        var income = 0L
        var transfer = 0L
        for (tx in txs) {
            when (tx.type) {
                TransactionType.EXPENSE -> expense += tx.amountCents
                TransactionType.REFUND -> refund += tx.amountCents
                TransactionType.INCOME -> income += tx.amountCents
                TransactionType.TRANSFER -> transfer += tx.amountCents
            }
        }
        return PeriodTotals(expense, refund, income, transfer)
    }

    fun refreshPermissions() {
        _permissionHealth.value = PermissionHelper.checkHealth(getApplication())
        slmEngine.refreshModelStatus()
        refreshCurrentDate()
    }

    fun refreshCurrentDate() {
        val prevDate = _today.value
        val nowDate = LocalDate.now()
        if (nowDate != prevDate) {
            _today.value = nowDate
            val prevYm = YearMonth.from(prevDate)
            val nowYm = YearMonth.from(nowDate)
            if (nowYm != prevYm && _selectedMonth.value == prevYm) {
                _selectedMonth.value = nowYm
            }
        }
    }

    fun importLocalModel(uri: Uri, displayName: String?) {
        viewModelScope.launch {
            showMessage("正在复制离线模型到本地目录，请稍候...")
            slmEngine.importModelFromUri(uri, displayName)
                .onSuccess { f -> showMessage("离线模型导入成功：${f.name}") }
                .onFailure { e -> showMessage("模型导入失败：${e.localizedMessage}") }
        }
    }

    fun unloadSlmModel() {
        viewModelScope.launch {
            slmEngine.unloadNow()
            showMessage("已释放端侧小模型内存")
        }
    }

    fun generateAiReport() {
        val insight = uiState.value.financialInsight
        if (insight.expenseCount == 0 && insight.incomeCents == 0L) {
            showMessage("当前周期暂无账单数据可供分析")
            return
        }
        viewModelScope.launch {
            _aiState.value = _aiState.value.copy(reportGenerating = true, slmReportText = "")
            val sb = StringBuilder()
            runCatching {
                slmEngine.streamFinancialReport(insight).collect { chunk ->
                    sb.append(chunk)
                    _aiState.value = _aiState.value.copy(slmReportText = sb.toString())
                }
            }.onFailure { e ->
                showMessage("AI 复盘生成失败：${e.localizedMessage ?: "请检查模型文件"}")
            }
            _aiState.value = _aiState.value.copy(reportGenerating = false)
        }
    }

    fun askLedgerQuestion(question: String) {
        val state = uiState.value
        val exact = NaturalLanguageLedgerQuery.answer(
            question = question,
            allTransactions = state.allTransactions,
            categories = state.categories,
            accounts = state.accounts,
        )
        _aiState.value = _aiState.value.copy(
            lastQueryAnswer = exact,
            querySlmNarration = "",
            queryRunning = false,
        )

        val status = slmEngine.status.value
        if (status is SlmStatus.Ready || status is SlmStatus.Loaded) {
            viewModelScope.launch {
                _aiState.value = _aiState.value.copy(queryRunning = true, querySlmNarration = "")
                val sb = StringBuilder()
                runCatching {
                    slmEngine.streamQueryNarration(exact).collect { chunk ->
                        sb.append(chunk)
                        _aiState.value = _aiState.value.copy(querySlmNarration = sb.toString())
                    }
                }.onFailure {
                    // Exact database answer is already displayed cleanly
                }
                _aiState.value = _aiState.value.copy(queryRunning = false)
            }
        }
    }

    fun classifyUnclassifiedTransactionsWithSlm() {
        val state = uiState.value
        val otherCat = state.categories.firstOrNull { it.type == TransactionType.EXPENSE && it.name == "其他支出" } ?: return
        val candidateCats = state.categories.filter { it.type == TransactionType.EXPENSE && it.id != otherCat.id }
        val candidateNames = candidateCats.map { it.name }
        val toClassify = state.filteredMonthTransactions.filter { it.type == TransactionType.EXPENSE && it.categoryId == otherCat.id }
        if (toClassify.isEmpty()) {
            showMessage("当前没有待整理的「其他支出」账单")
            return
        }

        viewModelScope.launch {
            _aiState.value = _aiState.value.copy(classifyingUnknowns = true)
            var updatedCount = 0
            val byMerchant = toClassify.groupBy { it.merchant.trim() }
            runCatching {
                for ((merchant, txs) in byMerchant) {
                    val sample = txs.first()
                    val pickedName = slmEngine.classifyUnknownMerchant(
                        merchant = merchant,
                        note = sample.note,
                        amountYuan = MoneyFormat.formatYuan(sample.amountCents),
                        candidateCategories = candidateNames,
                    )
                    val targetCat = candidateCats.firstOrNull { it.name == pickedName } ?: continue
                    txs.forEach { tx ->
                        repository.saveTransaction(
                            tx.copy(categoryId = targetCat.id, matchedRule = "Qwen3端侧分类"),
                            learnMerchantMemory = true,
                        )
                        updatedCount++
                    }
                }
            }.onSuccess {
                showMessage(if (updatedCount > 0) "AI 已自动归类 $updatedCount 笔账单并永久记住商户" else "小模型暂未能确定更细分类")
            }.onFailure { e ->
                showMessage("AI 分类失败：${e.localizedMessage}")
            }
            _aiState.value = _aiState.value.copy(classifyingUnknowns = false)
        }
    }

    fun previousMonth() {
        _selectedMonth.value = if (_statsYearlyMode.value) _selectedMonth.value.minusYears(1) else _selectedMonth.value.minusMonths(1)
    }

    fun nextMonth() {
        _selectedMonth.value = if (_statsYearlyMode.value) _selectedMonth.value.plusYears(1) else _selectedMonth.value.plusMonths(1)
    }

    fun shiftMonth(delta: Long) {
        _selectedMonth.value = _selectedMonth.value.plusMonths(delta)
    }

    fun selectMonth(yearMonth: YearMonth) {
        _selectedMonth.value = yearMonth
    }

    fun jumpToCurrentMonth() {
        _selectedMonth.value = YearMonth.from(_today.value)
    }

    fun setStatsYearlyMode(yearly: Boolean) {
        _statsYearlyMode.value = yearly
    }

    fun setStatsIncomeMode(income: Boolean) {
        _statsIncomeMode.value = income
    }

    fun setPlatformFilter(platform: PaymentPlatform?) {
        _platformFilter.value = platform
    }

    fun setAccountFilter(accountId: Long?) {
        _accountFilterId.value = accountId
    }

    fun setCategoryFilter(categoryId: Long?) {
        _categoryFilterId.value = categoryId
    }

    fun selectAccountFilterFromAccountsTab(accountId: Long) {
        _accountFilterId.value = accountId
        _platformFilter.value = null
        _categoryFilterId.value = null
        _searchQuery.value = ""
    }

    fun selectCategoryFilterFromStatsTab(categoryId: Long) {
        _categoryFilterId.value = categoryId
        _platformFilter.value = null
        _accountFilterId.value = null
        _searchQuery.value = ""
    }

    fun clearLedgerFilters() {
        _accountFilterId.value = null
        _platformFilter.value = null
        _categoryFilterId.value = null
        _searchQuery.value = ""
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun openCreateTransaction() {
        _editingTransaction.value = null
        _showCreateSheet.value = true
    }

    fun openEditTransaction(tx: TransactionEntity) {
        _showCreateSheet.value = false
        _editingTransaction.value = tx
    }

    fun openEditTransactionById(id: Long) {
        if (id <= 0L) return
        viewModelScope.launch {
            val tx = repository.getTransactionById(id)
            if (tx != null) {
                _showCreateSheet.value = false
                _editingTransaction.value = tx
            } else {
                showMessage("该笔账单不存在或已被撤销")
            }
        }
    }

    fun dismissEditor() {
        _editingTransaction.value = null
        _showCreateSheet.value = false
    }

    fun saveTransaction(tx: TransactionEntity) {
        viewModelScope.launch {
            val isEdit = tx.id > 0L
            repository.saveTransaction(tx, learnMerchantMemory = true)
            dismissEditor()
            showMessage(if (isEdit) "已更新账单并记住商户分类" else "已记入账本")
        }
    }

    fun deleteTransaction(id: Long) {
        viewModelScope.launch {
            val existing = repository.getTransactionById(id)
            repository.deleteTransaction(id)
            dismissEditor()
            if (existing != null) {
                _snackbarNotification.value = SnackbarNotification(
                    message = "已删除「${existing.merchant}」(${MoneyFormat.formatSigned(existing.amountCents, existing.type)})",
                    actionLabel = "撤销",
                    undoTransaction = existing,
                )
            } else {
                showMessage("已删除账单")
            }
        }
    }

    fun quickDeleteTransaction(tx: TransactionEntity) {
        viewModelScope.launch {
            repository.deleteTransaction(tx.id)
            if (_editingTransaction.value?.id == tx.id) {
                dismissEditor()
            }
            _snackbarNotification.value = SnackbarNotification(
                message = "已删除「${tx.merchant}」(${MoneyFormat.formatSigned(tx.amountCents, tx.type)})",
                actionLabel = "撤销",
                undoTransaction = tx,
            )
        }
    }

    fun undoDeleteTransaction(tx: TransactionEntity) {
        viewModelScope.launch {
            repository.restoreTransaction(tx)
            showMessage("已恢复账单「${tx.merchant}」")
        }
    }

    fun addCategory(
        name: String,
        type: TransactionType,
        iconKey: String,
        colorHex: Long,
        onCreated: ((Long) -> Unit)? = null,
    ) {
        viewModelScope.launch {
            val id = repository.addCategory(name, type, iconKey, colorHex)
            if (id != null) {
                onCreated?.invoke(id)
                showMessage("已添加分类：$name（本地 AI 也将自动支持该分类）")
            }
        }
    }

    fun deleteCustomCategory(id: Long) {
        viewModelScope.launch {
            val ok = repository.deleteCustomCategory(id)
            showMessage(if (ok) "已删除自定义分类（关联账单已安全迁至其他分类）" else "系统内置分类不可删除")
        }
    }

    fun addRule(pattern: String, matchType: RuleMatchType, categoryId: Long, type: TransactionType) {
        viewModelScope.launch {
            repository.addRule(pattern, matchType, categoryId, type)
            showMessage("已添加分类规则：$pattern")
        }
    }

    fun deleteRule(id: Long) {
        viewModelScope.launch {
            repository.deleteRule(id)
            showMessage("已删除分类规则")
        }
    }

    fun addAccount(name: String, platform: PaymentPlatform, cardLast4: String?, aliases: String) {
        viewModelScope.launch {
            repository.addAccount(name, platform, cardLast4, aliases)
            showMessage("已新增账户：$name")
        }
    }

    fun updateAccount(account: AccountEntity) {
        viewModelScope.launch {
            repository.updateAccount(account)
            showMessage("已更新账户：${account.name}")
        }
    }

    fun deleteCustomAccount(id: Long) {
        viewModelScope.launch {
            if (_accountFilterId.value == id) {
                _accountFilterId.value = null
            }
            repository.deleteCustomAccount(id)
            showMessage("已删除自定义账户")
        }
    }

    fun setAutoRecordEnabled(enabled: Boolean) = prefs.setAutoRecordEnabled(enabled)
    fun setNotifyOnAutoRecord(enabled: Boolean) = prefs.setNotifyOnAutoRecord(enabled)
    fun setDebugCaptureLogsEnabled(enabled: Boolean) = prefs.setDebugCaptureLogsEnabled(enabled)

    fun armNextSnapshotCapture() {
        prefs.setCaptureNextRawSnapshot(true)
        showMessage("已就绪：现在切到微信/支付宝/云闪付支付结果页，将自动保存原始节点快照")
    }

    fun clearCaptureLogs() {
        viewModelScope.launch {
            repository.clearCaptureLogs()
            showMessage("已清空调试日志")
        }
    }

    fun simulateTestCapture(platform: PaymentPlatform) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val sampleEvent = when (platform) {
                PaymentPlatform.WECHAT -> RawCaptureEvent(
                    platform = PaymentPlatform.WECHAT,
                    channel = CaptureChannel.ACCESSIBILITY,
                    packageName = PaymentPlatform.WECHAT.packageName!!,
                    timestampMillis = now,
                    texts = listOf("支付成功", "瑞幸咖啡(中关村店)", "¥18.80", "付款方式", "招商银行储蓄卡(1234)", "完成"),
                )
                PaymentPlatform.ALIPAY -> RawCaptureEvent(
                    platform = PaymentPlatform.ALIPAY,
                    channel = CaptureChannel.NOTIFICATION,
                    packageName = PaymentPlatform.ALIPAY.packageName!!,
                    timestampMillis = now,
                    notificationTitle = "支付宝交易提醒",
                    notificationText = "你有一笔支出：在美团外卖消费32.50元（花呗）",
                )
                PaymentPlatform.UNIONPAY -> RawCaptureEvent(
                    platform = PaymentPlatform.UNIONPAY,
                    channel = CaptureChannel.NOTIFICATION,
                    packageName = PaymentPlatform.UNIONPAY.packageName!!,
                    timestampMillis = now,
                    notificationTitle = "云闪付动账提醒",
                    notificationText = "您尾号8848的工商银行卡消费人民币26.00元，商户：地铁出行",
                )
                PaymentPlatform.MANUAL -> return@launch
            }
            when (val res = container.capturePipeline.process(sampleEvent)) {
                is CaptureOutcome.Inserted -> showMessage("模拟入账成功：${res.transaction.merchant}（${res.categoryName} / ${res.accountName}）")
                is CaptureOutcome.Merged -> showMessage("90秒内同金额交易已自动去重合并")
                is CaptureOutcome.DuplicateIgnored -> showMessage("90秒内重复交易已自动去重拦截")
                is CaptureOutcome.Unmatched -> showMessage("未入账：${res.reason}")
            }
        }
    }

    suspend fun generateCsv(): String = repository.exportCsv()
    suspend fun generateJsonBackup(): String = repository.exportJson()

    fun restoreJsonBackup(content: String) {
        viewModelScope.launch {
            runCatching { repository.importJson(content) }
                .onSuccess { count -> showMessage("备份恢复成功，共恢复 $count 笔账单") }
                .onFailure { e -> showMessage("备份恢复失败：${e.localizedMessage ?: "格式错误"}") }
        }
    }

    fun showMessage(message: String) {
        _snackbarNotification.value = SnackbarNotification(message = message)
    }

    fun clearMessage() {
        _snackbarNotification.value = null
    }

    companion object {
        internal fun rankFrequentAccounts(
            accounts: List<AccountEntity>,
            allTransactions: List<TransactionEntity>,
            monthTransactions: List<TransactionEntity>,
        ): List<AccountUsageItem> {
            val totalCounts = mutableMapOf<Long, Int>()
            val lastUsedMap = mutableMapOf<Long, Long>()
            for (tx in allTransactions) {
                totalCounts[tx.accountId] = (totalCounts[tx.accountId] ?: 0) + 1
                val prev = lastUsedMap[tx.accountId] ?: 0L
                if (tx.timestampMillis > prev) {
                    lastUsedMap[tx.accountId] = tx.timestampMillis
                }
            }
            val monthCounts = mutableMapOf<Long, Int>()
            for (tx in monthTransactions) {
                monthCounts[tx.accountId] = (monthCounts[tx.accountId] ?: 0) + 1
            }
            return accounts
                .map { acc ->
                    AccountUsageItem(
                        account = acc,
                        totalCount = totalCounts[acc.id] ?: 0,
                        monthCount = monthCounts[acc.id] ?: 0,
                        lastUsedMillis = lastUsedMap[acc.id] ?: 0L,
                    )
                }
                .sortedWith(
                    compareByDescending<AccountUsageItem> { it.totalCount }
                        .thenByDescending { it.lastUsedMillis }
                        .thenBy { it.account.sortOrder }
                        .thenBy { it.account.id },
                )
        }

        internal fun filterTransactions(
            transactions: List<TransactionEntity>,
            platformFilter: PaymentPlatform?,
            accountFilterId: Long?,
            searchQuery: String,
            accountNameById: Map<Long, String> = emptyMap(),
            categoryFilterId: Long? = null,
        ): List<TransactionEntity> {
            val q = searchQuery.trim().lowercase()
            return transactions.filter { tx ->
                val platformOk = platformFilter == null || tx.platform == platformFilter
                val accountOk = accountFilterId == null || tx.accountId == accountFilterId
                val categoryOk = categoryFilterId == null || tx.categoryId == categoryFilterId
                val queryOk = q.isEmpty() ||
                    tx.merchant.lowercase().contains(q) ||
                    tx.note.lowercase().contains(q) ||
                    tx.rawPaymentMethod.lowercase().contains(q) ||
                    (accountNameById[tx.accountId]?.lowercase()?.contains(q) == true)
                platformOk && accountOk && categoryOk && queryOk
            }
        }
    }
}
