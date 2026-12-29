package com.autoledger.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.autoledger.app.data.db.AccountEntity
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.ui.AccountSummaryItem
import com.autoledger.app.ui.LedgerUiState
import com.autoledger.app.ui.components.CategoryVisuals
import com.autoledger.app.ui.components.MoneyText
import com.autoledger.app.ui.theme.LedgerTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountsScreen(
    state: LedgerUiState,
    listState: LazyListState = rememberLazyListState(),
    showAddDialog: Boolean = false,
    onDismissAddDialog: () -> Unit = {},
    onAccountClick: (Long) -> Unit,
    onAddAccount: (String, PaymentPlatform, String?, String) -> Unit,
    onUpdateAccount: (AccountEntity) -> Unit = {},
    onDeleteCustomAccount: (Long) -> Unit,
) {
    val colors = LedgerTheme.colors
    var editingAccount by remember { mutableStateOf<AccountEntity?>(null) }
    var deletingAccount by remember { mutableStateOf<AccountEntity?>(null) }

    val activeAccounts = remember(state.accountSummaries) {
        state.accountSummaries.filter { it.transactionCount > 0 }.sortedByDescending { it.expenseCents + it.incomeCents }
    }
    val quietAccounts = remember(state.accountSummaries) {
        state.accountSummaries.filter { it.transactionCount == 0 }
    }

    val totalExpense = remember(state.accountSummaries) { state.accountSummaries.sumOf { it.expenseCents } }
    val totalIncome = remember(state.accountSummaries) { state.accountSummaries.sumOf { it.incomeCents } }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Monthly Account Cashflow Overview Card (eliminates redundant page title)
        item(key = "accounts_overview") {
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${state.selectedMonth.year}年${state.selectedMonth.monthValue}月 账户流水总览",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Text(
                                text = "共 ${state.accounts.size} 个账户 · ${activeAccounts.size} 个活跃",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("总流出", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MoneyText(
                                cents = totalExpense,
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.expense,
                                fontWeight = FontWeight.Bold,
                                emphasizeHierarchy = true,
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("总流入", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MoneyText(
                                cents = totalIncome,
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.income,
                                fontWeight = FontWeight.Bold,
                                emphasizeHierarchy = true,
                            )
                        }
                    }

                    Text(
                        text = "点击任意账户即可在账单页查看该账户当月明细",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (activeAccounts.isNotEmpty()) {
            item(key = "header_active") {
                Text(
                    text = "本月活跃账户（${activeAccounts.size}）",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp),
                )
            }
            items(activeAccounts, key = { "active_${it.account.id}" }) { item ->
                AccountCardRow(
                    item = item,
                    isFiltered = state.accountFilterId == item.account.id,
                    onClick = { onAccountClick(item.account.id) },
                    onEdit = { editingAccount = item.account },
                    onDelete = { deletingAccount = item.account },
                )
            }
        }

        if (quietAccounts.isNotEmpty()) {
            item(key = "header_quiet") {
                Text(
                    text = if (activeAccounts.isNotEmpty()) "本月暂无流水（${quietAccounts.size}）" else "全部账户（${quietAccounts.size}）",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp),
                )
            }
            items(quietAccounts, key = { "quiet_${it.account.id}" }) { item ->
                AccountCardRow(
                    item = item,
                    isFiltered = state.accountFilterId == item.account.id,
                    onClick = { onAccountClick(item.account.id) },
                    onEdit = { editingAccount = item.account },
                    onDelete = { deletingAccount = item.account },
                )
            }
        }
    }

    // Add Account Dialog
    if (showAddDialog) {
        AccountEditorDialog(
            existing = null,
            onDismiss = onDismissAddDialog,
            onConfirmNew = { name, platform, last4, aliases ->
                onAddAccount(name, platform, last4, aliases)
                onDismissAddDialog()
            },
            onConfirmEdit = {},
        )
    }

    // Edit Custom Account Dialog
    editingAccount?.let { acc ->
        AccountEditorDialog(
            existing = acc,
            onDismiss = { editingAccount = null },
            onConfirmNew = { _, _, _, _ -> },
            onConfirmEdit = { updated ->
                onUpdateAccount(updated)
                editingAccount = null
            },
        )
    }

    // Delete Custom Account Confirmation Dialog (Error Prevention)
    deletingAccount?.let { acc ->
        AlertDialog(
            onDismissRequest = { deletingAccount = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = { Text("删除账户「${acc.name}」？") },
            text = {
                Text("删除后该账户将不再用于自动匹配，历史账单记录仍会保留不会被删除。")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCustomAccount(acc.id)
                        deletingAccount = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("确认删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingAccount = null }) {
                    Text("取消")
                }
            },
        )
    }
}

@Composable
private fun AccountCardRow(
    item: AccountSummaryItem,
    isFiltered: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LedgerTheme.colors
    val pColor = CategoryVisuals.adaptivePlatformColor(item.account.platform)
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isFiltered) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ),
        border = BorderStroke(
            width = if (isFiltered) 1.5.dp else 1.dp,
            color = if (isFiltered) MaterialTheme.colorScheme.primary else colors.cardBorder,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 8.dp, top = 13.dp, bottom = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(pColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountBalanceWallet,
                    contentDescription = null,
                    tint = pColor,
                    modifier = Modifier.size(21.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = item.account.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isFiltered) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = "筛选中",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                Text(
                    text = buildString {
                        append(item.account.platform.label)
                        item.account.cardLast4?.let { append(" · 尾号$it") }
                        append(" · 本月 ${item.transactionCount} 笔")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                MoneyText(
                    cents = item.expenseCents,
                    signPrefix = if (item.expenseCents > 0L) "-" else "",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (item.expenseCents > 0L) colors.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                )
                if (item.incomeCents > 0L) {
                    MoneyText(
                        cents = item.incomeCents,
                        signPrefix = "+",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.income,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            // Consistent trailing slot across system and custom accounts
            if (!item.account.isSystem) {
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "账户操作菜单",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("编辑账户") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("删除账户", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier.size(40.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "查看该账户账单",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountEditorDialog(
    existing: AccountEntity?,
    onDismiss: () -> Unit,
    onConfirmNew: (String, PaymentPlatform, String?, String) -> Unit,
    onConfirmEdit: (AccountEntity) -> Unit,
) {
    var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
    var last4 by remember(existing) { mutableStateOf(existing?.cardLast4 ?: "") }
    var aliases by remember(existing) { mutableStateOf(existing?.aliases ?: "") }
    var platform by remember(existing) { mutableStateOf(existing?.platform ?: PaymentPlatform.UNIONPAY) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "新增账户 / 银行卡" else "编辑账户") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("账户名称") },
                    placeholder = { Text("如：招商银行(1234)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = last4,
                    onValueChange = { last4 = it.filter(Char::isDigit).take(4) },
                    label = { Text("卡号后 4 位（可选，用于自动匹配）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = aliases,
                    onValueChange = { aliases = it },
                    label = { Text("匹配别名（逗号分隔，可选）") },
                    placeholder = { Text("如：招行,招行信用卡") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("所属平台", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaymentPlatform.entries.forEach { p ->
                        FilterChip(
                            selected = platform == p,
                            onClick = { platform = p },
                            label = { Text(p.label) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    val cleanedName = name.trim()
                    val cleanedLast4 = last4.trim().takeIf { it.length == 4 }
                    val cleanedAliases = aliases.trim()
                    if (existing == null) {
                        onConfirmNew(cleanedName, platform, cleanedLast4, cleanedAliases)
                    } else {
                        onConfirmEdit(
                            existing.copy(
                                name = cleanedName,
                                platform = platform,
                                cardLast4 = cleanedLast4,
                                aliases = cleanedAliases,
                            ),
                        )
                    }
                },
            ) { Text(if (existing == null) "添加" else "保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
