package com.autoledger.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Light palette — Mineral Paper & Deep Emerald-Jade (zero purple cast)
val primaryLight = Color(0xFF0B6E5C)
val onPrimaryLight = Color(0xFFFFFFFF)
val primaryContainerLight = Color(0xFFD2F2EA)
val onPrimaryContainerLight = Color(0xFF052E26)

val secondaryLight = Color(0xFF47635D)
val onSecondaryLight = Color(0xFFFFFFFF)
val secondaryContainerLight = Color(0xFFDCEBE6)
val onSecondaryContainerLight = Color(0xFF142E29)

val tertiaryLight = Color(0xFF945D18)
val onTertiaryLight = Color(0xFFFFFFFF)
val tertiaryContainerLight = Color(0xFFFFF0D8)
val onTertiaryContainerLight = Color(0xFF4C2D05)

val errorLight = Color(0xFFC93B2B)
val onErrorLight = Color(0xFFFFFFFF)
val errorContainerLight = Color(0xFFFFE5E2)
val onErrorContainerLight = Color(0xFF5C1109)

val backgroundLight = Color(0xFFF4F7F6)
val onBackgroundLight = Color(0xFF121C1A)
val surfaceLight = Color(0xFFF4F7F6)
val onSurfaceLight = Color(0xFF121C1A)
val surfaceVariantLight = Color(0xFFE3ECE9)
val onSurfaceVariantLight = Color(0xFF52635F)
val outlineLight = Color(0xFF7D908B)
val outlineVariantLight = Color(0xFFDCE5E2)

val surfaceContainerLowestLight = Color(0xFFFFFFFF)
val surfaceContainerLowLight = Color(0xFFFFFFFF)
val surfaceContainerLight = Color(0xFFECF2F0)
val surfaceContainerHighLight = Color(0xFFE4ECE9)
val surfaceContainerHighestLight = Color(0xFFDCE6E2)

// Dark palette — Deep Obsidian-Pine OLED
val primaryDark = Color(0xFF5DD7BE)
val onPrimaryDark = Color(0xFF00382D)
val primaryContainerDark = Color(0xFF0F4C40)
val onPrimaryContainerDark = Color(0xFFD2F2EA)

val secondaryDark = Color(0xFFA6C7BF)
val onSecondaryDark = Color(0xFF11332C)
val secondaryContainerDark = Color(0xFF213A35)
val onSecondaryContainerDark = Color(0xFFD2EAE4)

val tertiaryDark = Color(0xFFF4BC6E)
val onTertiaryDark = Color(0xFF462A00)
val tertiaryContainerDark = Color(0xFF392913)
val onTertiaryContainerDark = Color(0xFFFFDFB2)

val errorDark = Color(0xFFFF897D)
val onErrorDark = Color(0xFF640F08)
val errorContainerDark = Color(0xFF4E1B16)
val onErrorContainerDark = Color(0xFFFFDAD6)

val backgroundDark = Color(0xFF0B1110)
val onBackgroundDark = Color(0xFFE7F0ED)
val surfaceDark = Color(0xFF0B1110)
val onSurfaceDark = Color(0xFFE7F0ED)
val surfaceVariantDark = Color(0xFF25322F)
val onSurfaceVariantDark = Color(0xFF98ACA7)
val outlineDark = Color(0xFF627570)
val outlineVariantDark = Color(0xFF222F2C)

val surfaceContainerLowestDark = Color(0xFF070C0B)
val surfaceContainerLowDark = Color(0xFF131B19)
val surfaceContainerDark = Color(0xFF182220)
val surfaceContainerHighDark = Color(0xFF202D2A)
val surfaceContainerHighestDark = Color(0xFF2A3935)

// Legacy top-level semantic aliases preserved for compatibility
val ExpenseColor = Color(0xFFD13F2E)
val IncomeColor = Color(0xFF0D8F63)
val TransferColor = Color(0xFF4E60A8)
val RefundColor = Color(0xFF007E72)

val WeChatGreen = Color(0xFF07A953)
val AlipayBlue = Color(0xFF1677FF)
val UnionPayRed = Color(0xFFCF2828)
val ManualSlate = Color(0xFF5A717E)

@Immutable
data class LedgerExtendedColors(
    val isDark: Boolean,
    val expense: Color,
    val income: Color,
    val transfer: Color,
    val refund: Color,
    val warning: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val heroOnSurface: Color,
    val heroOnSurfaceMuted: Color,
    val heroDivider: Color,
    val heroChipContainer: Color,
    val cardBorder: Color,
    val wechat: Color,
    val alipay: Color,
    val unionPay: Color,
    val manual: Color,
)

val LightLedgerColors = LedgerExtendedColors(
    isDark = false,
    expense = Color(0xFFD13F2E),
    income = Color(0xFF0D8F63),
    transfer = Color(0xFF4E60A8),
    refund = Color(0xFF007E72),
    warning = Color(0xFFB86B14),
    heroStart = Color(0xFF0D6252),
    heroEnd = Color(0xFF08473B),
    heroOnSurface = Color(0xFFFFFFFF),
    heroOnSurfaceMuted = Color(0xCCFFFFFF),
    heroDivider = Color(0x28FFFFFF),
    heroChipContainer = Color(0x24FFFFFF),
    cardBorder = Color(0xFFE3EAE7),
    wechat = Color(0xFF07A953),
    alipay = Color(0xFF1677FF),
    unionPay = Color(0xFFCF2828),
    manual = Color(0xFF5A717E),
)

val DarkLedgerColors = LedgerExtendedColors(
    isDark = true,
    expense = Color(0xFFFF7A6B),
    income = Color(0xFF4CD8A5),
    transfer = Color(0xFF96A8F8),
    refund = Color(0xFF4FD1C5),
    warning = Color(0xFFF4BC6E),
    heroStart = Color(0xFF124B40),
    heroEnd = Color(0xFF0B3029),
    heroOnSurface = Color(0xFFECF9F5),
    heroOnSurfaceMuted = Color(0xB8E2F4EE),
    heroDivider = Color(0x26D2F2EA),
    heroChipContainer = Color(0x229DF2E1),
    cardBorder = Color(0xFF202D2A),
    wechat = Color(0xFF3CD67F),
    alipay = Color(0xFF66A8FF),
    unionPay = Color(0xFFFF7A7A),
    manual = Color(0xFF9BB0BC),
)
