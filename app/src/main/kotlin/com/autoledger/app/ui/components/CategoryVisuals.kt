package com.autoledger.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalGroceryStore
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Work
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.data.model.TransactionType
import com.autoledger.app.ui.theme.AlipayBlue
import com.autoledger.app.ui.theme.ExpenseColor
import com.autoledger.app.ui.theme.IncomeColor
import com.autoledger.app.ui.theme.LedgerTheme
import com.autoledger.app.ui.theme.ManualSlate
import com.autoledger.app.ui.theme.RefundColor
import com.autoledger.app.ui.theme.TransferColor
import com.autoledger.app.ui.theme.UnionPayRed
import com.autoledger.app.ui.theme.WeChatGreen

object CategoryVisuals {
    fun iconFor(key: String): ImageVector = when (key) {
        "restaurant" -> Icons.Rounded.Restaurant
        "directions_car" -> Icons.Rounded.DirectionsCar
        "shopping_bag" -> Icons.Rounded.ShoppingBag
        "local_grocery_store" -> Icons.Rounded.LocalGroceryStore
        "home" -> Icons.Rounded.Home
        "sports_esports" -> Icons.Rounded.SportsEsports
        "medical_services" -> Icons.Rounded.MedicalServices
        "card_giftcard" -> Icons.Rounded.CardGiftcard
        "school" -> Icons.Rounded.School
        "flight" -> Icons.Rounded.Flight
        "work" -> Icons.Rounded.Work
        "payments" -> Icons.Rounded.Payments
        "redeem" -> Icons.Rounded.Redeem
        "trending_up" -> Icons.AutoMirrored.Rounded.TrendingUp
        "add_circle" -> Icons.Rounded.AddCircle
        "swap_horiz" -> Icons.Rounded.SwapHoriz
        "credit_card" -> Icons.Rounded.CreditCard
        "undo" -> Icons.AutoMirrored.Rounded.Undo
        "more_horiz" -> Icons.Rounded.MoreHoriz
        else -> Icons.Rounded.AccountBalanceWallet
    }

    fun iconLabelFor(key: String): String = when (key) {
        "restaurant" -> "餐饮"
        "directions_car" -> "交通"
        "shopping_bag" -> "购物"
        "local_grocery_store" -> "日用超市"
        "home" -> "居家"
        "sports_esports" -> "娱乐"
        "medical_services" -> "医疗"
        "card_giftcard" -> "礼物人情"
        "school" -> "学习教育"
        "flight" -> "旅行出行"
        "work" -> "工资办公"
        "payments" -> "收款支付"
        "redeem" -> "福利奖金"
        "trending_up" -> "理财收益"
        "add_circle" -> "新增收入"
        "swap_horiz" -> "转账"
        "credit_card" -> "银行卡"
        "undo" -> "退款"
        "more_horiz" -> "其他"
        else -> "默认钱包"
    }

    fun platformColor(platform: PaymentPlatform): Color = when (platform) {
        PaymentPlatform.WECHAT -> WeChatGreen
        PaymentPlatform.ALIPAY -> AlipayBlue
        PaymentPlatform.UNIONPAY -> UnionPayRed
        PaymentPlatform.MANUAL -> ManualSlate
    }

    @Composable
    fun adaptivePlatformColor(platform: PaymentPlatform): Color {
        val colors = LedgerTheme.colors
        return when (platform) {
            PaymentPlatform.WECHAT -> colors.wechat
            PaymentPlatform.ALIPAY -> colors.alipay
            PaymentPlatform.UNIONPAY -> colors.unionPay
            PaymentPlatform.MANUAL -> colors.manual
        }
    }

    fun amountColor(type: TransactionType): Color = when (type) {
        TransactionType.EXPENSE -> ExpenseColor
        TransactionType.INCOME -> IncomeColor
        TransactionType.REFUND -> RefundColor
        TransactionType.TRANSFER -> TransferColor
    }

    @Composable
    fun adaptiveAmountColor(type: TransactionType): Color {
        val colors = LedgerTheme.colors
        return when (type) {
            TransactionType.EXPENSE -> colors.expense
            TransactionType.INCOME -> colors.income
            TransactionType.REFUND -> colors.refund
            TransactionType.TRANSFER -> colors.transfer
        }
    }

    /**
     * Lifts deep category accents on dark OLED surfaces so icons & labels keep strong contrast.
     */
    @Composable
    fun adaptiveCategoryColor(colorHex: Long): Color {
        val raw = Color(colorHex)
        return if (LedgerTheme.colors.isDark) {
            lerp(raw, Color(0xFFF0F7F5), 0.34f)
        } else {
            raw
        }
    }
}
