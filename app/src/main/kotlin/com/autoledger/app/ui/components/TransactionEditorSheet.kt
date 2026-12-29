package com.autoledger.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.autoledger.app.data.db.AccountEntity
import com.autoledger.app.data.db.CategoryEntity
import com.autoledger.app.data.db.TransactionEntity
import com.autoledger.app.data.model.CaptureChannel
import com.autoledger.app.data.model.MoneyFormat
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.data.model.TransactionType
import com.autoledger.app.ui.AccountUsageItem
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionEditorSheet(
    existing: TransactionEntity?,
    categories: List<CategoryEntity>,
    accounts: List<AccountEntity>,
    frequentAccounts: List<AccountUsageItem> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (TransactionEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onCreateCategory: (name: String, type: TransactionType, iconKey: String, colorHex: Long, onCreated: (Long) -> Unit) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val zone = remember { ZoneId.systemDefault() }

    var type by remember(existing) { mutableStateOf(existing?.type ?: TransactionType.EXPENSE) }
    var amountText by remember(existing) {
        mutableStateOf(existing?.let { MoneyFormat.formatYuan(it.amountCents) } ?: "")
    }
    var merchant by remember(existing) { mutableStateOf(existing?.merchant ?: "") }
    var note by remember(existing) { mutableStateOf(existing?.note ?: "") }
    var timestampMillis by remember(existing) {
        mutableLongStateOf(existing?.timestampMillis ?: System.currentTimeMillis())
    }

    val orderedAccounts = remember(accounts, frequentAccounts) {
        if (frequentAccounts.isNotEmpty()) {
            val rankedIds = frequentAccounts.map { it.account.id }
            val byId = accounts.associateBy { it.id }
            val ordered = rankedIds.mapNotNull { byId[it] }.toMutableList()
            accounts.filterTo(ordered) { it.id !in rankedIds }
            ordered
        } else {
            accounts
        }
    }

    var selectedAccountId by remember(existing, orderedAccounts) {
        mutableStateOf(existing?.accountId ?: orderedAccounts.firstOrNull()?.id ?: 0L)
    }
    var platform by remember(existing, orderedAccounts) {
        val defaultPlat = existing?.platform
            ?: orderedAccounts.firstOrNull { it.id == selectedAccountId }?.platform
            ?: PaymentPlatform.MANUAL
        mutableStateOf(defaultPlat)
    }

    val availableCategories = remember(categories, type) {
        categories.filter { it.type == type }.ifEmpty { categories }
    }
    var selectedCategoryId by remember(existing, type) {
        val initial = existing?.categoryId?.takeIf { id -> availableCategories.any { it.id == id } }
            ?: availableCategories.firstOrNull()?.id
            ?: 0L
        mutableStateOf(initial)
    }

    var amountError by remember { mutableStateOf(false) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var showAllAccounts by remember { mutableStateOf(false) }
    var showMoreOptions by remember(existing) { mutableStateOf(existing != null && existing.note.isNotBlank()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val dateTime = remember(timestampMillis) {
        Instant.ofEpochMilli(timestampMillis).atZone(zone).toLocalDateTime()
    }
    val dateLabel = remember(dateTime) {
        val today = LocalDate.now(zone)
        when (dateTime.toLocalDate()) {
            today -> "今天"
            today.minusDays(1) -> "昨天"
            else -> dateTime.format(DateTimeFormatter.ofPattern("MM月dd日"))
        }
    }
    val timeLabel = remember(dateTime) {
        dateTime.format(DateTimeFormatter.ofPattern("HH:mm"))
    }

    val typeAccent = CategoryVisuals.adaptiveAmountColor(type)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding(),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Header + Date/Time Pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (existing == null) "记一笔" else "编辑账单",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            onClick = { showDatePicker = true },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarMonth,
                                    contentDescription = "选择日期",
                                    modifier = Modifier.size(15.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = dateLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        Surface(
                            onClick = { showTimePicker = true },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = "选择时间",
                                    modifier = Modifier.size(15.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = timeLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                // Segmented Type Switcher
                val allTypes = TransactionType.entries
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    allTypes.forEachIndexed { idx, item ->
                        SegmentedButton(
                            selected = type == item,
                            onClick = { type = item },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = allTypes.size),
                            label = {
                                Text(
                                    text = item.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }

                if (type == TransactionType.TRANSFER || type == TransactionType.REFUND) {
                    Text(
                        text = if (type == TransactionType.TRANSFER) {
                            "内部转账不计入月度/年度总收支，避免重复统计。"
                        } else {
                            "退款将自动从当期总支出中扣减，准确反映净支出。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Prominent Amount Input
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        amountError = false
                    },
                    label = { Text("金额（元）") },
                    prefix = {
                        Text(
                            text = "¥ ",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = typeAccent,
                        )
                    },
                    textStyle = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = typeAccent,
                    ),
                    isError = amountError,
                    supportingText = if (amountError) {
                        { Text("请输入大于 0 的有效金额") }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                // Merchant Input
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it },
                    label = { Text("商户 / 交易说明") },
                    placeholder = { Text("如：瑞幸咖啡、美团外卖、地铁出行") },
                    supportingText = { Text("保存后将自动记住该商户的默认分类") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                // Visual 4-Column Category Icon Grid
                Text("选择分类", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                CategoryIconGrid(
                    categories = availableCategories,
                    selectedId = selectedCategoryId,
                    showAddButton = type == TransactionType.EXPENSE || type == TransactionType.INCOME,
                    onSelect = { selectedCategoryId = it },
                    onAddClick = { showAddCategoryDialog = true },
                )

                // Account Selection (Top 4 frequent + expandable)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("支付账户", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    if (orderedAccounts.size > 4) {
                        TextButton(
                            onClick = { showAllAccounts = !showAllAccounts },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        ) {
                            Text(if (showAllAccounts) "收起" else "展开全部 (${orderedAccounts.size})")
                        }
                    }
                }
                val visibleAccounts = remember(orderedAccounts, showAllAccounts, selectedAccountId) {
                    if (showAllAccounts || orderedAccounts.size <= 4) {
                        orderedAccounts
                    } else {
                        val top = orderedAccounts.take(4).toMutableList()
                        if (top.none { it.id == selectedAccountId }) {
                            orderedAccounts.firstOrNull { it.id == selectedAccountId }?.let { top.add(0, it) }
                        }
                        top
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    visibleAccounts.forEach { acc ->
                        val active = selectedAccountId == acc.id
                        FilterChip(
                            selected = active,
                            onClick = {
                                selectedAccountId = acc.id
                                if (existing == null) {
                                    platform = acc.platform
                                }
                            },
                            label = { Text(acc.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                }

                // Progressive Disclosure for Note & Source Platform
                Surface(
                    onClick = { showMoreOptions = !showMoreOptions },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "备注与来源平台（当前：${platform.label}${if (note.isNotBlank()) " · 已填备注" else ""}）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = if (showMoreOptions) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (showMoreOptions) "收起更多选项" else "展开更多选项",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                AnimatedVisibility(visible = showMoreOptions) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            label = { Text("备注（可选）") },
                            placeholder = { Text("记录同行人、项目或补充说明") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text("来源平台", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PaymentPlatform.entries.forEach { p ->
                                FilterChip(
                                    selected = platform == p,
                                    onClick = { platform = p },
                                    label = { Text(p.label) },
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
            }

            // Sticky Bottom Action Bar
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (existing != null) {
                    OutlinedButton(
                        onClick = { onDelete(existing.id) },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("删除")
                    }
                }
                Button(
                    onClick = {
                        val cents = MoneyFormat.parseYuanToCents(amountText)
                        if (cents == null) {
                            amountError = true
                            return@Button
                        }
                        val tx = (existing ?: TransactionEntity(
                            amountCents = cents,
                            type = type,
                            categoryId = selectedCategoryId,
                            accountId = selectedAccountId,
                            merchant = merchant.trim().ifBlank { "手动记账" },
                            platform = platform,
                            channel = CaptureChannel.MANUAL,
                            timestampMillis = timestampMillis,
                        )).copy(
                            amountCents = cents,
                            type = type,
                            categoryId = selectedCategoryId,
                            accountId = selectedAccountId,
                            merchant = merchant.trim().ifBlank { "手动记账" },
                            platform = platform,
                            timestampMillis = timestampMillis,
                            note = note.trim(),
                        )
                        onSave(tx)
                    },
                    modifier = Modifier
                        .weight(2f)
                        .height(48.dp),
                ) {
                    Text(
                        text = if (existing == null) "保存入账" else "保存修改",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val initialUtcMillis = remember(dateTime) {
            dateTime.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { pickedUtc ->
                            val pickedDate = Instant.ofEpochMilli(pickedUtc).atZone(ZoneOffset.UTC).toLocalDate()
                            val updated = LocalDateTime.of(pickedDate, dateTime.toLocalTime())
                            timestampMillis = updated.atZone(zone).toInstant().toEpochMilli()
                        }
                        showDatePicker = false
                    },
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = dateTime.hour,
            initialMinute = dateTime.minute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("选择交易时间") },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updated = LocalDateTime.of(
                            dateTime.toLocalDate(),
                            LocalTime.of(timePickerState.hour, timePickerState.minute),
                        )
                        timestampMillis = updated.atZone(zone).toInstant().toEpochMilli()
                        showTimePicker = false
                    },
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("取消") }
            },
        )
    }

    if (showAddCategoryDialog) {
        AddCategoryDialog(
            initialType = type,
            lockType = true,
            onDismiss = { showAddCategoryDialog = false },
            onConfirm = { name, catType, iconKey, colorHex ->
                onCreateCategory(name, catType, iconKey, colorHex) { newId ->
                    selectedCategoryId = newId
                }
                showAddCategoryDialog = false
            },
        )
    }
}

@Composable
private fun CategoryIconGrid(
    categories: List<CategoryEntity>,
    selectedId: Long,
    showAddButton: Boolean,
    onSelect: (Long) -> Unit,
    onAddClick: () -> Unit,
) {
    val columns = 4
    val totalItems = categories.size + if (showAddButton) 1 else 0
    val rows = (totalItems + columns - 1) / columns

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (row in 0 until rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (col in 0 until columns) {
                    val idx = row * columns + col
                    if (idx < categories.size) {
                        val cat = categories[idx]
                        val isSelected = selectedId == cat.id
                        val accent = CategoryVisuals.adaptiveCategoryColor(cat.colorHex)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .semantics { selected = isSelected }
                                .clickable(role = Role.RadioButton) { onSelect(cat.id) }
                                .padding(vertical = 6.dp, horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) accent else accent.copy(alpha = 0.14f),
                                    )
                                    .then(
                                        if (isSelected) Modifier.border(2.dp, accent.copy(alpha = 0.35f), CircleShape) else Modifier,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = CategoryVisuals.iconFor(cat.iconKey),
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.surfaceContainerLowest else accent,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                            Text(
                                text = cat.name,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else if (showAddButton && idx == categories.size) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = onAddClick)
                                .padding(vertical = 6.dp, horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "新增自定义分类",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                            Text(
                                text = "自定义",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
