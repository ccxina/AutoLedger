package com.autoledger.app.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class TransactionType(val label: String, val countsInTotals: Boolean) {
    EXPENSE("支出", true),
    INCOME("收入", true),
    TRANSFER("转账", false),
    REFUND("退款", false),
}

@Serializable
enum class PaymentPlatform(val label: String, val packageName: String?) {
    WECHAT("微信", "com.tencent.mm"),
    ALIPAY("支付宝", "com.eg.android.AlipayGphone"),
    UNIONPAY("云闪付", "com.unionpay"),
    MANUAL("手动", null),
    ;

    companion object {
        fun fromPackageName(pkg: String?): PaymentPlatform? = when (pkg) {
            WECHAT.packageName -> WECHAT
            ALIPAY.packageName -> ALIPAY
            UNIONPAY.packageName -> UNIONPAY
            else -> null
        }
    }
}

@Serializable
enum class CaptureChannel(val label: String) {
    ACCESSIBILITY("无障碍"),
    NOTIFICATION("通知监听"),
    BOTH("双通道合并"),
    MANUAL("手动记账"),
}

@Serializable
enum class RuleMatchType(val label: String) {
    MERCHANT_EXACT("商户记忆"),
    KEYWORD("关键词"),
}

object MoneyFormat {
    fun formatYuan(cents: Long): String {
        val sign = if (cents < 0) "-" else ""
        val abs = kotlin.math.abs(cents)
        val yuan = abs / 100
        val rem = abs % 100
        return "$sign$yuan.${rem.toString().padStart(2, '0')}"
    }

    fun formatSigned(cents: Long, type: TransactionType): String = when (type) {
        TransactionType.EXPENSE -> "-¥${formatYuan(cents)}"
        TransactionType.INCOME -> "+¥${formatYuan(cents)}"
        TransactionType.REFUND -> "+¥${formatYuan(cents)}"
        TransactionType.TRANSFER -> "¥${formatYuan(cents)}"
    }

    fun parseYuanToCents(input: String): Long? {
        val cleaned = input.trim().replace(",", "").replace("¥", "").replace("￥", "")
        if (cleaned.isEmpty()) return null
        val value = cleaned.toBigDecimalOrNull() ?: return null
        if (value <= java.math.BigDecimal.ZERO) return null
        return value.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).toLong()
    }
}
