package com.autoledger.app.engine

import com.autoledger.app.data.model.CaptureChannel
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.data.model.TransactionType

class UnionPayParser : PlatformParser {
    override val platform: PaymentPlatform = PaymentPlatform.UNIONPAY

    override fun parse(event: RawCaptureEvent): ParsedTransaction? {
        if (event.platform != PaymentPlatform.UNIONPAY) return null
        return when (event.channel) {
            CaptureChannel.NOTIFICATION -> parseNotification(event)
            CaptureChannel.ACCESSIBILITY -> parseAccessibility(event)
            else -> null
        }
    }

    private fun parseAccessibility(event: RawCaptureEvent): ParsedTransaction? {
        val texts = event.texts.map { it.trim() }.filter { it.isNotEmpty() }
        if (texts.isEmpty() || ParserCommon.containsPrivacyGuard(texts)) return null

        val joined = texts.joinToString("\n")
        val hasBillDetailAnchor = listOf("订单号", "订单编号", "交易单号", "商户订单号", "商户名称", "交易时间", "订单时间", "支付时间", "付款卡", "云闪付交易详情").any {
            joined.contains(it)
        }
        val isBillListScreen = listOf("交易记录", "账单", "筛选").any { joined.contains(it) } &&
            !hasBillDetailAnchor &&
            AmountParser.countStandaloneAmounts(texts) >= 2
        if (isBillListScreen) return null

        val signedAmount = AmountParser.extractSignedAmount(texts, allowStandaloneDecimal = true) ?: return null

        val isRefund = listOf("退款成功", "退货成功", "已退款", "退款入账").any { joined.contains(it) }
        val isTransfer = listOf("信用卡还款", "还款成功", "转账成功", "跨行转账").any { joined.contains(it) }
        val isIncome = listOf("收款成功", "入账成功", "收款到账").any { joined.contains(it) } && signedAmount.sign >= 0
        val isExpense = listOf("付款成功", "支付成功", "消费成功", "交易成功").any { joined.contains(it) }

        if (!isRefund && !isTransfer && !isIncome && !isExpense && !hasBillDetailAnchor) return null

        val type = when {
            isRefund -> TransactionType.REFUND
            isTransfer -> TransactionType.TRANSFER
            signedAmount.sign < 0 -> TransactionType.EXPENSE
            signedAmount.sign > 0 -> TransactionType.INCOME
            isIncome -> TransactionType.INCOME
            else -> TransactionType.EXPENSE
        }

        val rawPaymentMethod = ParserCommon.findValueAfterLabel(texts, listOf("付款方式", "支付方式", "交易卡号", "付款卡"))
            ?: extractUnionPayMethod(texts)

        val labeledMerchant = ParserCommon.findValueAfterLabel(
            texts,
            listOf("商户名称", "收款方", "商户", "交易商户", "收款商户"),
        )
        val merchant = ParserCommon.cleanMerchant(
            labeledMerchant ?: guessUnionPayMerchant(texts, rawPaymentMethod),
            fallback = when (type) {
                TransactionType.TRANSFER -> "云闪付还款/转账"
                TransactionType.REFUND -> "云闪付退款"
                TransactionType.INCOME -> "云闪付入账"
                TransactionType.EXPENSE -> "云闪付商户"
            },
        )

        val txTimestamp = if (hasBillDetailAnchor) {
            ParserCommon.extractTimestampMillis(texts, event.timestampMillis)
        } else {
            event.timestampMillis
        }

        return ParsedTransaction(
            amountCents = signedAmount.cents,
            type = type,
            merchant = merchant,
            rawPaymentMethod = rawPaymentMethod,
            platform = PaymentPlatform.UNIONPAY,
            channel = CaptureChannel.ACCESSIBILITY,
            timestampMillis = txTimestamp,
            externalOrderId = ParserCommon.extractOrderId(texts),
            confidence = if (hasBillDetailAnchor) 95 else 90,
            rawSummary = texts.take(8).joinToString(" | "),
        )
    }

    private fun parseNotification(event: RawCaptureEvent): ParsedTransaction? {
        val title = event.notificationTitle.trim()
        val body = event.notificationText.trim()
        val combined = "$title $body"
        if (combined.isBlank()) return null

        val isTx = listOf("动账", "消费", "支出", "付款", "支付", "入账", "收款", "退款", "退货", "还款", "扣款").any {
            combined.contains(it)
        }
        if (!isTx) return null

        if (listOf("签到", "领券", "优惠券", "抽奖", "积分").any { combined.contains(it) }) {
            return null
        }

        val amountCents = AmountParser.extractAmountFromSingleText(combined) ?: return null

        val type = when {
            listOf("退款", "退货").any { combined.contains(it) } -> TransactionType.REFUND
            listOf("信用卡还款", "还款成功", "转出至本人").any { combined.contains(it) } -> TransactionType.TRANSFER
            listOf("入账", "收款", "到账", "收入").any { combined.contains(it) } -> TransactionType.INCOME
            listOf("消费", "支出", "付款", "支付", "扣款").any { combined.contains(it) } -> TransactionType.EXPENSE
            else -> return null
        }

        val method = extractUnionPayMethod(listOf(title, body))
        val merchant = extractMerchantFromNotice(body, type)

        return ParsedTransaction(
            amountCents = amountCents,
            type = type,
            merchant = merchant,
            rawPaymentMethod = method,
            platform = PaymentPlatform.UNIONPAY,
            channel = CaptureChannel.NOTIFICATION,
            timestampMillis = event.timestampMillis,
            confidence = 88,
            rawSummary = "$title: $body",
        )
    }

    private fun extractUnionPayMethod(texts: List<String>): String {
        for (t in texts) {
            ParserCommon.extractBankPaymentMethod(t)?.let { return it }
        }
        return ""
    }

    private fun guessUnionPayMerchant(texts: List<String>, paymentMethod: String): String? {
        val ignored = setOf(
            "付款成功", "支付成功", "消费成功", "交易成功", "退款成功", "还款成功", "收款成功",
            "完成", "返回", "查看详情", "交易详情", "云闪付交易详情", "交易记录", "云闪付APP",
            "筛选", "客服按钮", "付款方式", "支付方式", "云闪付", "商户名称", "当前状态",
            "优惠金额", "订单金额", "订单时间", "订单编号", "商户订单号", "在此商户的交易",
            paymentMethod,
        )
        return texts.firstOrNull { t ->
            t.length in 2..32 &&
                t !in ignored &&
                !AmountParser.isStandaloneAmount(t) &&
                !t.startsWith("¥") &&
                !t.startsWith("￥") &&
                !t.contains("尾号") &&
                !t.contains("支付成功") &&
                !t.contains("付款成功") &&
                !t.matches(Regex("""^\d{4}[-/年]\d{1,2}.*""")) &&
                !t.matches(Regex("""^\d{10,}$"""))
        }
    }

    private fun extractMerchantFromNotice(body: String, type: TransactionType): String {
        val patterns = listOf(
            Regex("""(?:商户|商家|收款方)[:：]\s*([^，。,；;\n]+)"""),
            Regex("""在\s*([^，。,；;¥￥0-9]{2,24}?)\s*(?:消费|支付|付款)"""),
        )
        for (p in patterns) {
            p.find(body)?.groupValues?.getOrNull(1)?.let {
                return ParserCommon.cleanMerchant(it, "云闪付商户")
            }
        }
        return when (type) {
            TransactionType.TRANSFER -> "云闪付还款/转账"
            TransactionType.REFUND -> "云闪付退款"
            TransactionType.INCOME -> "云闪付入账"
            TransactionType.EXPENSE -> "云闪付商户"
        }
    }
}
