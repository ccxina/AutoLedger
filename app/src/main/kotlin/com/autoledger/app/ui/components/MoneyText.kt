package com.autoledger.app.ui.components

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import com.autoledger.app.data.model.TransactionType
import java.text.DecimalFormat
import kotlin.math.abs

private val GROUPED_INTEGER_FORMAT = DecimalFormat("#,##0")

/**
 * Formats cents with thousands separators (e.g. 1850000L -> "18,500.00") for display.
 */
fun formatGroupedYuan(cents: Long): String {
    val sign = if (cents < 0) "-" else ""
    val absCents = abs(cents)
    val yuan = absCents / 100
    val rem = absCents % 100
    return "$sign${GROUPED_INTEGER_FORMAT.format(yuan)}.${rem.toString().padStart(2, '0')}"
}

/**
 * Financial tabular-numeral text renderer with subtle currency & decimal hierarchy.
 */
@Composable
fun MoneyText(
    cents: Long,
    modifier: Modifier = Modifier,
    prefix: String = "¥",
    signPrefix: String = "",
    style: TextStyle = MaterialTheme.typography.titleMedium,
    color: Color = LocalContentColor.current,
    fontWeight: FontWeight = FontWeight.SemiBold,
    emphasizeHierarchy: Boolean = false,
) {
    val isNegative = cents < 0 && signPrefix.isEmpty()
    val effectiveSign = if (isNegative) "-" else signPrefix
    val absCents = abs(cents)
    val integerPart = GROUPED_INTEGER_FORMAT.format(absCents / 100)
    val decimalPart = ".${(absCents % 100).toString().padStart(2, '0')}"

    val text = buildAnnotatedString {
        if (effectiveSign.isNotEmpty()) {
            withStyle(
                SpanStyle(
                    fontWeight = fontWeight,
                    fontSize = if (emphasizeHierarchy) style.fontSize * 0.78f else style.fontSize,
                ),
            ) {
                append(effectiveSign)
            }
        }
        if (prefix.isNotEmpty()) {
            withStyle(
                SpanStyle(
                    fontWeight = if (emphasizeHierarchy) FontWeight.Medium else fontWeight,
                    fontSize = if (emphasizeHierarchy) style.fontSize * 0.64f else style.fontSize * 0.88f,
                    color = if (emphasizeHierarchy) color.copy(alpha = 0.84f) else color,
                ),
            ) {
                append(prefix)
            }
        }
        withStyle(SpanStyle(fontWeight = fontWeight)) {
            append(integerPart)
        }
        withStyle(
            SpanStyle(
                fontWeight = if (emphasizeHierarchy) FontWeight.Medium else fontWeight,
                fontSize = if (emphasizeHierarchy) style.fontSize * 0.72f else style.fontSize * 0.88f,
                color = if (emphasizeHierarchy) color.copy(alpha = 0.82f) else color.copy(alpha = 0.90f),
            ),
        ) {
            append(decimalPart)
        }
    }

    Text(
        text = text,
        style = style.copy(fontFeatureSettings = "tnum"),
        color = color,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
fun SignedMoneyText(
    cents: Long,
    type: TransactionType,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    fontWeight: FontWeight = FontWeight.SemiBold,
    emphasizeHierarchy: Boolean = false,
) {
    val sign = when (type) {
        TransactionType.EXPENSE -> "-"
        TransactionType.INCOME, TransactionType.REFUND -> "+"
        TransactionType.TRANSFER -> ""
    }
    MoneyText(
        cents = cents,
        signPrefix = sign,
        style = style,
        color = CategoryVisuals.adaptiveAmountColor(type),
        fontWeight = fontWeight,
        emphasizeHierarchy = emphasizeHierarchy,
        modifier = modifier,
    )
}
