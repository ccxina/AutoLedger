package com.autoledger.app.ui

import android.Manifest
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autoledger.app.ai.SlmStatus
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.ui.components.TransactionEditorSheet
import com.autoledger.app.ui.screens.AccountsScreen
import com.autoledger.app.ui.screens.AiInsightsScreen
import com.autoledger.app.ui.screens.LedgerScreen
import com.autoledger.app.ui.screens.SettingsScreen
import com.autoledger.app.ui.screens.StatsScreen
import com.autoledger.app.ui.theme.LedgerTheme
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class AppTab(val label: String, val icon: ImageVector) {
    LEDGER("账单", Icons.AutoMirrored.Rounded.ReceiptLong),
    STATS("统计", Icons.Rounded.PieChart),
    AI("AI分析", Icons.Rounded.AutoAwesome),
    ACCOUNTS("账户", Icons.Rounded.AccountBalanceWallet),
    SETTINGS("设置", Icons.Rounded.Settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoLedgerRoot(viewModel: LedgerViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val editingTx by viewModel.editingTransaction.collectAsStateWithLifecycle()
    val showCreate by viewModel.showCreateSheet.collectAsStateWithLifecycle()
    val snackbarNotification by viewModel.snackbarNotification.collectAsStateWithLifecycle()

    var currentTabName by rememberSaveable { mutableStateOf(AppTab.LEDGER.name) }
    val currentTab = remember(currentTabName) {
        AppTab.entries.firstOrNull { it.name == currentTabName } ?: AppTab.LEDGER
    }
    fun navigateTo(tab: AppTab) {
        currentTabName = tab.name
    }

    // Per-tab preserved scroll states
    val ledgerListState = rememberLazyListState()
    val statsListState = rememberLazyListState()
    val aiListState = rememberLazyListState()
    val accountsListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()

    // Contextual UI toggles hoisted for TopAppBar & BackHandler coordination
    var ledgerSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var showLedgerFilterSheet by remember { mutableStateOf(false) }
    var showAiModelSheet by remember { mutableStateOf(false) }
    var showAddAccountDialog by remember { mutableStateOf(false) }
    var pendingJsonImport by remember { mutableStateOf<String?>(null) }

    val activeFilterCount = remember(state.platformFilter, state.accountFilterId, state.categoryFilterId) {
        listOf(state.platformFilter != null, state.accountFilterId != null, state.categoryFilterId != null).count { it }
    }

    // Predictive Back handling: clear search/filters first, or return to Ledger tab before exiting
    BackHandler(enabled = currentTab != AppTab.LEDGER || ledgerSearchExpanded || activeFilterCount > 0 || state.searchQuery.isNotBlank()) {
        when {
            currentTab == AppTab.LEDGER && (ledgerSearchExpanded || state.searchQuery.isNotBlank() || activeFilterCount > 0) -> {
                ledgerSearchExpanded = false
                viewModel.clearLedgerFilters()
            }
            currentTab != AppTab.LEDGER -> navigateTo(AppTab.LEDGER)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Refresh permission statuses every time user returns from Android settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(snackbarNotification?.id) {
        val notification = snackbarNotification ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = notification.message,
            actionLabel = notification.actionLabel,
            withDismissAction = notification.actionLabel != null,
            duration = if (notification.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        viewModel.clearMessage()
        if (result == SnackbarResult.ActionPerformed && notification.undoTransaction != null) {
            viewModel.undoDeleteTransaction(notification.undoTransaction)
        }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.refreshPermissions()
        viewModel.showMessage(if (granted) "通知提醒权限已开启" else "未授予通知权限，可在系统设置中开启")
    }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val csv = viewModel.generateCsv()
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
            }.onSuccess {
                viewModel.showMessage("CSV 账单导出成功")
            }.onFailure {
                viewModel.showMessage("导出失败：${it.localizedMessage}")
            }
        }
    }

    val jsonExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = viewModel.generateJsonBackup()
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            }.onSuccess {
                viewModel.showMessage("JSON 全量备份已保存")
            }.onFailure {
                viewModel.showMessage("备份失败：${it.localizedMessage}")
            }
        }
    }

    val jsonImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            }.onSuccess { content ->
                if (content.isNotBlank()) {
                    pendingJsonImport = content
                } else {
                    viewModel.showMessage("所选备份文件为空")
                }
            }.onFailure {
                viewModel.showMessage("读取备份文件失败：${it.localizedMessage}")
            }
        }
    }

    val modelImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
        viewModel.importLocalModel(uri, name)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxHeight(),
                ) {
                    Spacer(Modifier.size(12.dp))
                    AppTab.entries.forEach { tab ->
                        NavigationRailItem(
                            selected = currentTab == tab,
                            onClick = { navigateTo(tab) },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    AutoLedgerTopBar(
                        currentTab = currentTab,
                        searchExpanded = ledgerSearchExpanded,
                        activeFilterCount = activeFilterCount,
                        slmStatus = aiState.slmStatus,
                        onToggleSearch = {
                            if (ledgerSearchExpanded && state.searchQuery.isNotBlank()) {
                                viewModel.setSearchQuery("")
                            }
                            ledgerSearchExpanded = !ledgerSearchExpanded
                        },
                        onOpenFilter = { showLedgerFilterSheet = true },
                        onOpenAiModelSheet = { showAiModelSheet = true },
                        onAddAccountClick = { showAddAccountDialog = true },
                    )
                },
                snackbarHost = { SnackbarHost(snackbarHostState) },
                floatingActionButton = {
                    if (currentTab == AppTab.LEDGER) {
                        FloatingActionButton(
                            onClick = { viewModel.openCreateTransaction() },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "手动记账")
                        }
                    }
                },
                bottomBar = {
                    if (!useNavRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            AppTab.entries.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentTab == tab,
                                    onClick = { navigateTo(tab) },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Crossfade(
                        targetState = currentTab,
                        animationSpec = tween(durationMillis = 160),
                        label = "tab_crossfade",
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp),
                    ) { tab ->
                        when (tab) {
                            AppTab.LEDGER -> LedgerScreen(
                                state = state,
                                listState = ledgerListState,
                                searchExpanded = ledgerSearchExpanded,
                                showFilterSheet = showLedgerFilterSheet,
                                onDismissFilterSheet = { showLedgerFilterSheet = false },
                                onPreviousMonth = { viewModel.shiftMonth(-1) },
                                onNextMonth = { viewModel.shiftMonth(1) },
                                onSelectMonth = viewModel::selectMonth,
                                onJumpToCurrentMonth = viewModel::jumpToCurrentMonth,
                                onPlatformFilterChange = viewModel::setPlatformFilter,
                                onAccountFilterChange = viewModel::setAccountFilter,
                                onCategoryFilterChange = viewModel::setCategoryFilter,
                                onClearFilters = {
                                    ledgerSearchExpanded = false
                                    viewModel.clearLedgerFilters()
                                },
                                onSearchQueryChange = viewModel::setSearchQuery,
                                onTransactionClick = viewModel::openEditTransaction,
                                onQuickDeleteTransaction = viewModel::quickDeleteTransaction,
                                onJumpToPermissions = { navigateTo(AppTab.SETTINGS) },
                                onCreateTransaction = viewModel::openCreateTransaction,
                                onSimulateSampleCapture = { viewModel.simulateTestCapture(PaymentPlatform.WECHAT) },
                                onOpenFilterSheet = { showLedgerFilterSheet = true },
                            )
                            AppTab.STATS -> StatsScreen(
                                state = state,
                                listState = statsListState,
                                onToggleYearly = viewModel::setStatsYearlyMode,
                                onToggleIncomeMode = viewModel::setStatsIncomeMode,
                                onPreviousPeriod = viewModel::previousMonth,
                                onNextPeriod = viewModel::nextMonth,
                                onCategoryDrillDown = { categoryId ->
                                    viewModel.selectCategoryFilterFromStatsTab(categoryId)
                                    navigateTo(AppTab.LEDGER)
                                },
                                onTransactionClick = viewModel::openEditTransaction,
                            )
                            AppTab.AI -> AiInsightsScreen(
                                state = state,
                                aiState = aiState,
                                listState = aiListState,
                                showModelSheet = showAiModelSheet,
                                onOpenModelSheet = { showAiModelSheet = true },
                                onDismissModelSheet = { showAiModelSheet = false },
                                onToggleYearly = viewModel::setStatsYearlyMode,
                                onPreviousPeriod = viewModel::previousMonth,
                                onNextPeriod = viewModel::nextMonth,
                                onImportModel = { modelImportLauncher.launch(arrayOf("*/*")) },
                                onUnloadModel = viewModel::unloadSlmModel,
                                onGenerateAiReport = viewModel::generateAiReport,
                                onAskQuestion = viewModel::askLedgerQuestion,
                                onClassifyUnknowns = viewModel::classifyUnclassifiedTransactionsWithSlm,
                                onTransactionClick = viewModel::openEditTransaction,
                            )
                            AppTab.ACCOUNTS -> AccountsScreen(
                                state = state,
                                listState = accountsListState,
                                showAddDialog = showAddAccountDialog,
                                onDismissAddDialog = { showAddAccountDialog = false },
                                onAccountClick = { accountId ->
                                    viewModel.selectAccountFilterFromAccountsTab(accountId)
                                    navigateTo(AppTab.LEDGER)
                                },
                                onAddAccount = viewModel::addAccount,
                                onUpdateAccount = viewModel::updateAccount,
                                onDeleteCustomAccount = viewModel::deleteCustomAccount,
                            )
                            AppTab.SETTINGS -> SettingsScreen(
                                state = state,
                                listState = settingsListState,
                                onRequestPostNotificationPermission = {
                                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                onToggleAutoRecord = viewModel::setAutoRecordEnabled,
                                onToggleNotify = viewModel::setNotifyOnAutoRecord,
                                onToggleDebugLogs = viewModel::setDebugCaptureLogsEnabled,
                                onArmSnapshot = viewModel::armNextSnapshotCapture,
                                onSimulateCapture = viewModel::simulateTestCapture,
                                onClearLogs = viewModel::clearCaptureLogs,
                                onAddCategory = { name, type, iconKey, colorHex ->
                                    viewModel.addCategory(name, type, iconKey, colorHex)
                                },
                                onDeleteCustomCategory = viewModel::deleteCustomCategory,
                                onAddRule = viewModel::addRule,
                                onDeleteRule = viewModel::deleteRule,
                                onExportCsv = {
                                    csvExportLauncher.launch("轻松记_${LocalDate.now()}.csv")
                                },
                                onExportJson = {
                                    jsonExportLauncher.launch("轻松记_备份_${LocalDate.now()}.json")
                                },
                                onImportJson = {
                                    jsonImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                onCopyNotice = viewModel::showMessage,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreate || editingTx != null) {
        TransactionEditorSheet(
            existing = editingTx,
            categories = state.categories,
            accounts = state.accounts,
            frequentAccounts = state.frequentAccounts,
            onDismiss = viewModel::dismissEditor,
            onSave = viewModel::saveTransaction,
            onDelete = viewModel::deleteTransaction,
            onCreateCategory = { name, type, iconKey, colorHex, onCreated ->
                viewModel.addCategory(name, type, iconKey, colorHex, onCreated)
            },
        )
    }

    pendingJsonImport?.let { content ->
        AlertDialog(
            onDismissRequest = { pendingJsonImport = null },
            title = { Text("确认从 JSON 恢复备份？") },
            text = {
                Text("将读取并导入该备份文件中的分类、账户、规则与账单记录。建议先导出当前数据以防覆盖冲突。")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.restoreJsonBackup(content)
                        pendingJsonImport = null
                    },
                ) { Text("确认恢复") }
            },
            dismissButton = {
                TextButton(onClick = { pendingJsonImport = null }) { Text("取消") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AutoLedgerTopBar(
    currentTab: AppTab,
    searchExpanded: Boolean,
    activeFilterCount: Int,
    slmStatus: SlmStatus,
    onToggleSearch: () -> Unit,
    onOpenFilter: () -> Unit,
    onOpenAiModelSheet: () -> Unit,
    onAddAccountClick: () -> Unit,
) {
    val colors = LedgerTheme.colors
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        title = {
            Text(
                text = when (currentTab) {
                    AppTab.LEDGER -> "轻松记"
                    AppTab.STATS -> "收支统计"
                    AppTab.AI -> "AI 财务分析"
                    AppTab.ACCOUNTS -> "账户管理"
                    AppTab.SETTINGS -> "守护与设置"
                },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        actions = {
            when (currentTab) {
                AppTab.LEDGER -> {
                    IconButton(onClick = onToggleSearch) {
                        Icon(
                            imageVector = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = if (searchExpanded) "关闭搜索" else "搜索账单",
                        )
                    }
                    IconButton(onClick = onOpenFilter) {
                        BadgedBox(
                            badge = {
                                if (activeFilterCount > 0) {
                                    Badge { Text("$activeFilterCount") }
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FilterList,
                                contentDescription = "筛选账单",
                            )
                        }
                    }
                }
                AppTab.AI -> {
                    val modelReady = slmStatus is SlmStatus.Ready || slmStatus is SlmStatus.Loaded
                    val pillText = when (slmStatus) {
                        SlmStatus.NotInstalled -> "规则引擎"
                        is SlmStatus.Ready -> "Qwen3 就绪"
                        is SlmStatus.Loading -> "加载中..."
                        is SlmStatus.Loaded -> "Qwen3 运行中"
                        is SlmStatus.Error -> "模型异常"
                    }
                    Surface(
                        onClick = onOpenAiModelSheet,
                        shape = RoundedCornerShape(50),
                        color = if (modelReady) colors.income.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.padding(end = 12.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (modelReady) colors.income else MaterialTheme.colorScheme.primary),
                            )
                            Text(
                                text = pillText,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (modelReady) colors.income else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Icon(
                                imageVector = Icons.Rounded.Memory,
                                contentDescription = "管理端侧小模型",
                                tint = if (modelReady) colors.income else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
                AppTab.ACCOUNTS -> {
                    TextButton(
                        onClick = onAddAccountClick,
                        modifier = Modifier.padding(end = 4.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("新增")
                    }
                }
                else -> Unit
            }
        },
    )
}
