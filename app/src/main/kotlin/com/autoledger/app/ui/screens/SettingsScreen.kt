package com.autoledger.app.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.automirrored.rounded.Rule
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.data.model.RuleMatchType
import com.autoledger.app.data.model.TransactionType
import com.autoledger.app.ui.LedgerUiState
import com.autoledger.app.ui.components.AddCategoryDialog
import com.autoledger.app.ui.components.CategoryVisuals
import com.autoledger.app.ui.theme.LedgerTheme
import com.autoledger.app.util.PermissionHelper
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: LedgerUiState,
    listState: LazyListState = rememberLazyListState(),
    onRequestPostNotificationPermission: () -> Unit,
    onToggleAutoRecord: (Boolean) -> Unit,
    onToggleNotify: (Boolean) -> Unit,
    onToggleDebugLogs: (Boolean) -> Unit,
    onArmSnapshot: () -> Unit,
    onSimulateCapture: (PaymentPlatform) -> Unit,
    onClearLogs: () -> Unit,
    onAddCategory: (String, TransactionType, String, Long) -> Unit,
    onDeleteCustomCategory: (Long) -> Unit,
    onAddRule: (String, RuleMatchType, Long, TransactionType) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
    onCopyNotice: (String) -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val colors = LedgerTheme.colors
    val categoryMap = remember(state.categories) { state.categories.associateBy { it.id } }

    val readyCount = remember(state.permissionHealth) {
        listOf(
            state.permissionHealth.accessibilityEnabled,
            state.permissionHealth.notificationListenerEnabled,
            state.permissionHealth.postNotificationsGranted,
            state.permissionHealth.ignoringBatteryOptimizations,
        ).count { it }
    }
    val allPermissionsReady = readyCount == 4

    val isXiaomiFamily = remember {
        val m = (Build.MANUFACTURER ?: "").lowercase()
        m.contains("xiaomi") || m.contains("redmi") || m.contains("poco")
    }
    val androidRelease = remember { Build.VERSION.RELEASE?.takeIf { it.isNotBlank() } ?: "Android" }

    var permissionsExpanded by remember(allPermissionsReady) { mutableStateOf(!allPermissionsReady) }
    var diagnosticsExpanded by remember { mutableStateOf(false) }
    var showRulesSheet by remember { mutableStateOf(false) }
    var showAddRuleDialog by remember { mutableStateOf(false) }
    var showCategoriesSheet by remember { mutableStateOf(false) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var expandedLogId by remember { mutableStateOf<Long?>(null) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Permission Guardian Health Card (dynamic OS/device, auto-collapses when 4/4 ready)
        item(key = "perm_guardian") {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (allPermissionsReady) colors.income.copy(alpha = 0.4f) else colors.cardBorder,
                ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { permissionsExpanded = !permissionsExpanded }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (allPermissionsReady) colors.income.copy(alpha = 0.14f)
                                    else MaterialTheme.colorScheme.tertiaryContainer,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (allPermissionsReady) Icons.Rounded.VerifiedUser else Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = if (allPermissionsReady) colors.income else MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "自动记账权限守护",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (allPermissionsReady) {
                                    "全部 4 项通道已就绪 · 零网络权限纯离线"
                                } else {
                                    "已完成 $readyCount/4 项 · 零网络权限纯离线存储"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (allPermissionsReady) colors.income else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = if (permissionsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (permissionsExpanded) "收起权限详情" else "展开权限详情",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    AnimatedVisibility(visible = permissionsExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            PermissionRow(
                                title = "无障碍服务",
                                subtitle = "识别微信、支付宝、云闪付支付结果页",
                                ready = state.permissionHealth.accessibilityEnabled,
                                actionLabel = if (state.permissionHealth.accessibilityEnabled) "已开启" else "去开启",
                                onClick = { PermissionHelper.openAccessibilitySettings(context) },
                            )
                            PermissionRow(
                                title = "通知使用权",
                                subtitle = "免密扣款与云闪付动账提醒兜底",
                                ready = state.permissionHealth.notificationListenerEnabled,
                                actionLabel = if (state.permissionHealth.notificationListenerEnabled) "已开启" else "去开启",
                                onClick = { PermissionHelper.openNotificationListenerSettings(context) },
                            )
                            PermissionRow(
                                title = "通知发送权限",
                                subtitle = "静默入账卡片提醒与一键撤销",
                                ready = state.permissionHealth.postNotificationsGranted,
                                actionLabel = if (state.permissionHealth.postNotificationsGranted) "已授权" else "授权",
                                onClick = onRequestPostNotificationPermission,
                            )
                            PermissionRow(
                                title = "省电策略无限制",
                                subtitle = "防止系统后台查杀导致漏记",
                                ready = state.permissionHealth.ignoringBatteryOptimizations,
                                actionLabel = if (state.permissionHealth.ignoringBatteryOptimizations) "已配置" else "去配置",
                                onClick = { PermissionHelper.openBatteryOptimizationSettings(context) },
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                OutlinedButton(onClick = { PermissionHelper.openAppDetailsSettings(context) }) {
                                    Text("Android $androidRelease 受限设置")
                                }
                                if (isXiaomiFamily) {
                                    OutlinedButton(onClick = { PermissionHelper.openXiaomiAutoStart(context) }) {
                                        Text("小米自启动管理")
                                    }
                                }
                            }
                            Text(
                                text = "侧载安装若无法开启无障碍，请先进入「应用详情」右上角允许受限设置，并在最近任务栏给本应用加锁保活。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // 2. Auto-Bookkeeping Preferences
        item(key = "auto_toggles") {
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
                    Text("自动记账偏好", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    ToggleRow(
                        title = "启用双通道自动记账",
                        subtitle = "静默入账 + 90 秒跨通道去重与卡尾号补全",
                        checked = state.settings.autoRecordEnabled,
                        onCheckedChange = onToggleAutoRecord,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    ToggleRow(
                        title = "入账后推送通知栏提醒",
                        subtitle = "无声卡片，点击快速改分类或一键撤销",
                        checked = state.settings.notifyOnAutoRecord,
                        onCheckedChange = onToggleNotify,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    ToggleRow(
                        title = "记录捕获调试日志",
                        subtitle = "仅保存在本机（最多 200 条），便于排查支付页改版",
                        checked = state.settings.debugCaptureLogsEnabled,
                        onCheckedChange = onToggleDebugLogs,
                    )
                }
            }
        }

        // 3. Categories & Rules Management (clean navigation rows -> full-height BottomSheets)
        item(key = "rules_and_categories") {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, colors.cardBorder),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                ) {
                    Text(
                        text = "分类与智能记忆",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    SettingsNavRow(
                        icon = Icons.Rounded.Category,
                        title = "收支分类管理",
                        subtitle = "共 ${state.categories.size} 个分类 · 支持自定义图标与颜色",
                        onClick = { showCategoriesSheet = true },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    )
                    SettingsNavRow(
                        icon = Icons.AutoMirrored.Rounded.Rule,
                        title = "商户记忆与自动分类规则",
                        subtitle = "当前 ${state.merchantRules.size} 条规则 · 商户记忆优先级最高",
                        onClick = { showRulesSheet = true },
                    )
                }
            }
        }

        // 4. Offline Export & Backup
        item(key = "backup_export") {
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
                    Text("离线数据与备份", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "通过系统文件选择器本地导入导出，无需额外存储权限。CSV 内含 UTF-8 BOM，Excel 打开无乱码。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(onClick = onExportCsv) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("导出 CSV")
                        }
                        OutlinedButton(onClick = onExportJson) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("JSON 全量备份")
                        }
                        OutlinedButton(onClick = onImportJson) {
                            Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("从 JSON 恢复")
                        }
                    }
                }
            }
        }

        // 5. Collapsible Developer & Real-Device Diagnostics (keeps daily settings serene)
        item(key = "diagnostics") {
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { diagnosticsExpanded = !diagnosticsExpanded }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BugReport,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("真机调试与链路诊断（高级）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "模拟支付入账、抓取 UI 节点快照与日志（${state.captureLogs.size} 条）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = if (diagnosticsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (diagnosticsExpanded) "收起诊断工具" else "展开诊断工具",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    AnimatedVisibility(visible = diagnosticsExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            Text(
                                text = "一键模拟各平台捕获以验证自动记账与通知栏撤销；适配新版支付页面时可点「抓取下一屏节点」。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(onClick = { onSimulateCapture(PaymentPlatform.WECHAT) }) { Text("模拟微信支付") }
                                OutlinedButton(onClick = { onSimulateCapture(PaymentPlatform.ALIPAY) }) { Text("模拟支付宝") }
                                OutlinedButton(onClick = { onSimulateCapture(PaymentPlatform.UNIONPAY) }) { Text("模拟云闪付") }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onArmSnapshot) {
                                    Text(if (state.settings.captureNextRawSnapshot) "等待抓取中..." else "抓取下一屏节点")
                                }
                                if (state.captureLogs.isNotEmpty()) {
                                    TextButton(onClick = onClearLogs) { Text("清空日志") }
                                }
                            }

                            if (state.captureLogs.isNotEmpty()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                Text(
                                    text = "最近捕获日志（点击展开或复制）",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                state.captureLogs.take(12).forEach { log ->
                                    val ts = Instant.ofEpochMilli(log.timestampMillis)
                                        .atZone(ZoneId.systemDefault())
                                        .format(DateTimeFormatter.ofPattern("MM-dd HH:mm:ss"))
                                    val expanded = expandedLogId == log.id
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainer)
                                            .clickable { expandedLogId = if (expanded) null else log.id }
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = "$ts · ${log.platform.label}/${log.channel.label} · ${log.outcome}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = log.summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = if (expanded) 10 else 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (expanded) {
                                            Text(
                                                text = log.rawPayload,
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            )
                                            TextButton(
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(log.rawPayload))
                                                    onCopyNotice("已复制该条原始抓取日志")
                                                },
                                            ) { Text("复制原始快照") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Full-height Categories Management BottomSheet
    if (showCategoriesSheet) {
        var filterType by remember { mutableStateOf(TransactionType.EXPENSE) }
        val filteredCats = remember(state.categories, filterType) {
            state.categories.filter { it.type == filterType }
        }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        ModalBottomSheet(
            onDismissRequest = { showCategoriesSheet = false },
            sheetState = sheetState,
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
                    Text("收支分类管理", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    FilledTonalButton(
                        onClick = {
                            showCategoriesSheet = false
                            showAddCategoryDialog = true
                        },
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("新增")
                    }
                }

                val tabs = listOf(TransactionType.EXPENSE, TransactionType.INCOME)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    tabs.forEachIndexed { idx, t ->
                        SegmentedButton(
                            selected = filterType == t,
                            onClick = { filterType = t },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                            label = { Text("${t.label}分类") },
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.height(380.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(filteredCats, key = { it.id }) { cat ->
                        val catColor = CategoryVisuals.adaptiveCategoryColor(cat.colorHex)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(catColor.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = CategoryVisuals.iconFor(cat.iconKey),
                                            contentDescription = null,
                                            tint = catColor,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(cat.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                        Text(
                                            text = if (cat.isSystem) "系统内置" else "自定义分类",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                if (!cat.isSystem) {
                                    IconButton(onClick = { onDeleteCustomCategory(cat.id) }) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "删除分类",
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Full-height Rules Management BottomSheet
    if (showRulesSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showRulesSheet = false },
            sheetState = sheetState,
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
                    Text(
                        text = "自动分类规则（${state.merchantRules.size}）",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    FilledTonalButton(
                        onClick = {
                            showRulesSheet = false
                            showAddRuleDialog = true
                        },
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("新增")
                    }
                }
                if (state.merchantRules.isEmpty()) {
                    Text(
                        text = "暂无规则。编辑任意账单的分类并保存，系统会自动记住该商户的偏好。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.height(380.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(state.merchantRules, key = { it.id }) { rule ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(rule.pattern, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                        Text(
                                            text = "${rule.matchType.label} → ${categoryMap[rule.categoryId]?.name ?: "未分类"} · 命中 ${rule.hitCount} 次",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(onClick = { onDeleteRule(rule.id) }) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "删除规则",
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddRuleDialog) {
        var pattern by remember { mutableStateOf("") }
        var matchType by remember { mutableStateOf(RuleMatchType.KEYWORD) }
        val expenseCats = remember(state.categories) { state.categories.filter { it.type == TransactionType.EXPENSE } }
        var selectedCatId by remember(expenseCats) { mutableStateOf(expenseCats.firstOrNull()?.id ?: 0L) }

        AlertDialog(
            onDismissRequest = { showAddRuleDialog = false },
            title = { Text("新增自动分类规则") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pattern,
                        onValueChange = { pattern = it },
                        label = { Text("商户名或关键词") },
                        placeholder = { Text("如：盒马、山姆、公司食堂") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RuleMatchType.entries.forEach { t ->
                            FilterChip(
                                selected = matchType == t,
                                onClick = { matchType = t },
                                label = { Text(t.label) },
                            )
                        }
                    }
                    Text("匹配到分类：", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        expenseCats.forEach { cat ->
                            FilterChip(
                                selected = selectedCatId == cat.id,
                                onClick = { selectedCatId = cat.id },
                                label = { Text(cat.name) },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = pattern.isNotBlank() && selectedCatId > 0L,
                    onClick = {
                        onAddRule(pattern, matchType, selectedCatId, TransactionType.EXPENSE)
                        showAddRuleDialog = false
                    },
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showAddRuleDialog = false }) { Text("取消") }
            },
        )
    }

    if (showAddCategoryDialog) {
        AddCategoryDialog(
            onDismiss = { showAddCategoryDialog = false },
            onConfirm = { name, type, iconKey, colorHex ->
                onAddCategory(name, type, iconKey, colorHex)
                showAddCategoryDialog = false
            },
        )
    }
}

@Composable
private fun SettingsNavRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    ready: Boolean,
    actionLabel: String,
    onClick: () -> Unit,
) {
    val colors = LedgerTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (ready) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = if (ready) colors.income else colors.warning,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onClick) {
            Text(
                text = actionLabel,
                color = if (ready) colors.income else MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
