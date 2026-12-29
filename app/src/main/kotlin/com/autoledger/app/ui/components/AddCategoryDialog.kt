package com.autoledger.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.autoledger.app.data.model.TransactionType

private val CUSTOM_CATEGORY_ICONS = listOf(
    "restaurant",
    "directions_car",
    "shopping_bag",
    "local_grocery_store",
    "home",
    "sports_esports",
    "medical_services",
    "card_giftcard",
    "school",
    "flight",
    "work",
    "payments",
    "redeem",
    "trending_up",
    "credit_card",
    "more_horiz",
)

private val CUSTOM_CATEGORY_COLORS = listOf(
    0xFFE65100L to "暖橙色",
    0xFF1565C0L to "海蓝色",
    0xFFC2185BL to "玫红色",
    0xFF2E7D32L to "森林绿",
    0xFF00838FL to "青碧色",
    0xFF6A1B9AL to "紫罗兰",
    0xFFC62828L to "朱红色",
    0xFF3949ABL to "靛蓝色",
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AddCategoryDialog(
    initialType: TransactionType = TransactionType.EXPENSE,
    lockType: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (name: String, type: TransactionType, iconKey: String, colorHex: Long) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var type by remember(initialType) {
        mutableStateOf(
            if (initialType == TransactionType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE,
        )
    }
    var selectedIcon by remember { mutableStateOf(CUSTOM_CATEGORY_ICONS.first()) }
    var selectedColor by remember { mutableLongStateOf(CUSTOM_CATEGORY_COLORS.first().first) }
    val activeAccent = CategoryVisuals.adaptiveCategoryColor(selectedColor)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新增自定义分类") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(12) },
                    label = { Text("分类名称") },
                    placeholder = { Text("如：宠物、咖啡奶茶、养车") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (!lockType) {
                    val options = listOf(TransactionType.EXPENSE, TransactionType.INCOME)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        options.forEachIndexed { idx, t ->
                            SegmentedButton(
                                selected = type == t,
                                onClick = { type = t },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size),
                                label = { Text("${t.label}分类") },
                            )
                        }
                    }
                }

                Text("选择图标", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CUSTOM_CATEGORY_ICONS.forEach { key ->
                        val active = selectedIcon == key
                        val label = CategoryVisuals.iconLabelFor(key)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .semantics {
                                    contentDescription = "图标：$label"
                                    selected = active
                                }
                                .clickable(role = Role.RadioButton) { selectedIcon = key },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (active) activeAccent.copy(alpha = 0.20f)
                                        else MaterialTheme.colorScheme.surfaceContainer,
                                    )
                                    .then(
                                        if (active) Modifier.border(2.dp, activeAccent, CircleShape) else Modifier,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = CategoryVisuals.iconFor(key),
                                    contentDescription = null,
                                    tint = if (active) activeAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }

                Text("选择颜色", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CUSTOM_CATEGORY_COLORS.forEach { (hex, colorName) ->
                        val active = selectedColor == hex
                        val swatchColor = CategoryVisuals.adaptiveCategoryColor(hex)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .semantics {
                                    contentDescription = "颜色：$colorName"
                                    selected = active
                                }
                                .clickable(role = Role.RadioButton) { selectedColor = hex },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .then(
                                        if (active) Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (active) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = { onConfirm(name.trim(), type, selectedIcon, selectedColor) },
            ) { Text("添加") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
