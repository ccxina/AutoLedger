package com.autoledger.app.engine

import com.autoledger.app.data.model.CaptureChannel
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.data.model.TransactionType

class WeChatParser : PlatformParser {
    override val platform: PaymentPlatform = PaymentPlatform.WECHAT

    override fun parse(event: RawCaptureEvent): ParsedTransaction? = parseAll(event).firstOrNull()

    override fun parseAll(event: RawCaptureEvent): List<ParsedTransaction> {
        if (event.platform != PaymentPlatform.WECHAT) return emptyList()
        return when (event.channel) {
            CaptureChannel.NOTIFICATION -> listOfNotNull(parseNotification(event))
            CaptureChannel.ACCESSIBILITY -> parseAccessibilityAll(event)
            else -> emptyList()
        }
    }

    private fun parseAccessibilityAll(event: RawCaptureEvent): List<ParsedTransaction> {
        val texts = event.texts.map { it.trim() }.filter { it.isNotEmpty() }
        if (texts.isEmpty() || ParserCommon.containsPrivacyGuard(texts)) return emptyList()

        val joined = texts.joinToString("\n")
        val hasBillDetailAnchor = listOf("当前状态", "退款状态", "交易单号", "转账单号", "商户单号", "支付时间", "转账时间", "收款时间", "退款时间").any {
            joined.contains(it)
        }

        // Guard against the multi-row "全部账单" list screen (avoid recording random rows when scrolling bill list)
        val isBillListScreen = listOf("全部账单", "月账单", "筛选交易", "查找交易", "全部交易类型").any { joined.contains(it) } &&
            !hasBillDetailAnchor &&
            AmountParser.countStandaloneAmounts(texts) >= 2
        if (isBillListScreen) return emptyList()

        val signedAmount = AmountParser.extractSignedAmount(texts, allowStandaloneDecimal = true) ?: return emptyList()

        val isRefund = (signedAmount.sign >= 0 && listOf("退款状态", "退款成功", "已全额退款", "已部分退款", "退款入账", "已退款", "已退回", "退款到账", "-退款").any { joined.contains(it) }) ||
            (signedAmount.sign == 0 && listOf("退款成功", "已全额退款", "退款入账", "退款到账").any { joined.contains(it) })
        val isTransfer = listOf("零钱提现", "提现成功", "提现申请已提交", "提现已到账", "转入零钱通", "零钱通转出", "信用卡还款成功", "信用卡还款").any { joined.contains(it) }
        val isIncomeAnchor = listOf("已收款", "已存入零钱", "收款成功", "二维码收款到账", "已收钱", "已入账", "朋友已收钱").any { joined.contains(it) } &&
            signedAmount.sign >= 0
        val isExpenseAnchor = listOf("支付成功", "付款成功", "已付款", "免密支付成功", "对方已收钱", "已转账", "已支付", "已扣款").any { joined.contains(it) }

        if (!isRefund && !isTransfer && !isIncomeAnchor && !isExpenseAnchor && !hasBillDetailAnchor) return emptyList()

        val type = when {
            isRefund -> TransactionType.REFUND
            isTransfer -> TransactionType.TRANSFER
            signedAmount.sign < 0 -> TransactionType.EXPENSE
            signedAmount.sign > 0 -> TransactionType.INCOME
            isIncomeAnchor -> TransactionType.INCOME
            isExpenseAnchor -> TransactionType.EXPENSE
            else -> return emptyList()
        }

        val rawPaymentMethod = ParserCommon.findValueAfterLabel(
            texts,
            listOf("付款方式", "支付方式", "支付万式", "扣款方式", "收款方式", "退回方式"),
        ) ?: extractWeChatMethod(texts)

        val labeledMerchant = ParserCommon.findValueAfterLabel(
            texts,
            listOf("商户全称", "商戶全称", "商戶至称", "商户至称", "收款方全称", "收款方", "商品", "商品说明", "收款商户", "退款商户", "转账对象"),
        )?.takeIf { it !in setOf("收单机构", "支付方式", "支付万式", "交易单号") }
        val merchant = ParserCommon.cleanMerchant(
            labeledMerchant ?: guessWeChatSuccessMerchant(texts, rawPaymentMethod),
            fallback = when (type) {
                TransactionType.TRANSFER -> "微信内部转账"
                TransactionType.REFUND -> "微信退款"
                TransactionType.INCOME -> "微信收款"
                TransactionType.EXPENSE -> "微信商户"
            },
        )

        val preferredTimeLabels = if (type == TransactionType.REFUND) {
            listOf("退款时间", "到账时间", "支付时间", "交易时间", "创建时间")
        } else {
            listOf("支付时间", "转账时间", "收款时间", "交易时间", "创建时间", "退款时间")
        }
        val txTimestamp = if (hasBillDetailAnchor) {
            ParserCommon.extractTimestampMillis(texts, event.timestampMillis, preferredTimeLabels)
        } else {
            event.timestampMillis
        }
        val orderId = ParserCommon.extractOrderId(texts)

        val primary = ParsedTransaction(
            amountCents = signedAmount.cents,
            type = type,
            merchant = merchant,
            rawPaymentMethod = rawPaymentMethod,
            platform = PaymentPlatform.WECHAT,
            channel = CaptureChannel.ACCESSIBILITY,
            timestampMillis = txTimestamp,
            externalOrderId = orderId,
            confidence = if (hasBillDetailAnchor) 95 else 90,
            rawSummary = texts.take(8).joinToString(" | "),
        )

        val results = mutableListOf(primary)
        // If this is an original EXPENSE bill that also shows an inline "退款记录 / 已退款¥X.XX / <refundTime>" block,
        // automatically emit the companion REFUND offset record using its own refund timestamp!
        if (type == TransactionType.EXPENSE) {
            extractInlineRefundCompanion(texts, primary)?.let { results.add(it) }
        }
        return results
    }

    private fun extractInlineRefundCompanion(
        texts: List<String>,
        expenseTx: ParsedTransaction,
    ): ParsedTransaction? {
        val refundIdx = texts.indexOfFirst {
            it.contains("退款记录") || it.contains("已退款") || it.contains("己退款")
        }
        if (refundIdx < 0) return null

        val window = texts.subList(refundIdx, (refundIdx + 7).coerceAtMost(texts.size))
        var refundLine: String? = null
        var refundCents: Long? = null
        for (line in window) {
            if (line.contains("支付时间") || line.contains("交易单号")) break
            if (line.contains("退款") || line.contains("¥") || line.contains("￥")) {
                val cents = AmountParser.extractAmountFromSingleText(line)
                if (cents != null) {
                    refundLine = line
                    refundCents = cents
                    break
                }
            }
        }
        if (refundCents == null || refundLine == null) return null

        // Look for the refund timestamp right after "退款记录" / "已退款¥..." (before "当前状态" / "支付时间")
        var refundTimeMillis = expenseTx.timestampMillis
        for (line in window) {
            if (line.contains("当前状态") || line.contains("支付时间")) break
            ParserCommon.extractDateTimeMillis(line)?.let {
                refundTimeMillis = it
                break
            }
        }

        return expenseTx.copy(
            amountCents = refundCents,
            type = TransactionType.REFUND,
            timestampMillis = refundTimeMillis,
            rawSummary = "关联退款: $refundLine",
        )
    }

    private fun parseNotification(event: RawCaptureEvent): ParsedTransaction? {
        val title = event.notificationTitle.trim()
        val body = event.notificationText.trim()
        val combined = "$title $body"
        if (combined.isBlank()) return null

        val isPaymentNotice = listOf(
            "微信支付", "微信收款助手", "支付凭证", "扣费凭证", "免密", "消费", "付款", "收款",
            "到账", "退款", "提现", "零钱通", "转账", "红包",
        ).any { combined.contains(it) }
        if (!isPaymentNotice) return null

        if (listOf("发来一条消息", "语音通话", "视频通话", "撤回了一条消息").any { combined.contains(it) }) {
            return null
        }

        val amountCents = AmountParser.extractAmountFromSingleText(combined) ?: return null

        val type = when {
            listOf("退款", "退回").any { combined.contains(it) } -> TransactionType.REFUND
            listOf("提现", "零钱通转入", "零钱通转出", "信用卡还款", "还信用卡").any { combined.contains(it) } -> TransactionType.TRANSFER
            listOf("收款", "到账", "存入零钱", "入账", "向你付款", "收到转账").any { combined.contains(it) } -> TransactionType.INCOME
            listOf("支付", "付款", "消费", "扣款", "扣费", "支出").any { combined.contains(it) } -> TransactionType.EXPENSE
            else -> return null
        }

        val merchant = extractMerchantFromNotice(title, body, type)
        val method = extractWeChatMethod(listOf(title, body))

        return ParsedTransaction(
            amountCents = amountCents,
            type = type,
            merchant = merchant,
            rawPaymentMethod = method,
            platform = PaymentPlatform.WECHAT,
            channel = CaptureChannel.NOTIFICATION,
            timestampMillis = event.timestampMillis,
            confidence = 85,
            rawSummary = "$title: $body",
        )
    }

    private fun extractWeChatMethod(texts: List<String>): String {
        for (t in texts) {
            ParserCommon.extractBankPaymentMethod(t)?.let { return it }
            when {
                t.contains("零钱通") -> return "零钱通"
                t.contains("微信零钱") || t == "零钱" -> return "微信零钱"
                t.contains("分付") -> return "微信分付"
                t.contains("亲属卡") -> return "亲属卡"
            }
        }
        return ""
    }

    private fun guessWeChatSuccessMerchant(texts: List<String>, paymentMethod: String): String? {
        val ignored = setOf(
            "支付成功", "付款成功", "已付款", "已收款", "收款成功", "退款成功", "已存入零钱",
            "对方已收钱", "朋友已收钱", "已转账", "已收钱", "已全额退款", "账单详情", "全部账单",
            "完成", "返回", "关闭", "查看账单", "付款方式", "支付方式", "优惠", "已优惠",
            "收款方", "商家小程序", "当前状态", "支付时间", "转账时间", "收款时间",
            "交易单号", "商户单号", "转账单号", "账单服务", "对订单有疑惑", "常见问题",
            "在此商户的交易", "标签和备注", "零钱", "微信零钱", "零钱通", paymentMethod,
        )
        return texts.firstOrNull { t ->
            t.length in 2..36 &&
                t !in ignored &&
                !AmountParser.isStandaloneAmount(t) &&
                !t.startsWith("¥") &&
                !t.startsWith("￥") &&
                !t.startsWith("-") &&
                !t.startsWith("+") &&
                !t.contains("付款方式") &&
                !t.contains("支付方式") &&
                !t.contains("支付成功") &&
                !t.contains("优惠") &&
                !t.contains("联系商户") &&
                !t.matches(Regex("""^\d{1,2}:\d{2}$""")) &&
                !t.matches(Regex("""^.*%.*$""")) &&
                !t.matches(Regex("""^\d{4}[-/年]\d{1,2}.*""")) &&
                !t.matches(Regex("""^[A-Za-z0-9]{12,}$"""))
        }
    }

    private fun extractMerchantFromNotice(title: String, body: String, type: TransactionType): String {
        val patterns = listOf(
            Regex("""(?:收款方|商户|商家|付款给|收款商户)[:：]\s*([^，。,；;\n]+)"""),
            Regex("""在\s*([^，。,；;\n¥￥0-9]{2,24}?)\s*(?:消费|支付|付款)"""),
            Regex("""向\s*([^，。,；;\n¥￥0-9]{2,24}?)\s*(?:付款|支付|转账)"""),
            Regex("""收到\s*([^，。,；;\n¥￥0-9]{2,24}?)\s*(?:的)?(?:退款|转账|付款)"""),
        )
        for (p in patterns) {
            p.find(body)?.groupValues?.getOrNull(1)?.let {
                return ParserCommon.cleanMerchant(it, "微信商户")
            }
        }
        val cleanTitle = title.replace("微信支付", "").replace("微信收款助手", "").replace("服务通知", "").trim()
        return ParserCommon.cleanMerchant(
            cleanTitle.ifBlank { null },
            fallback = when (type) {
                TransactionType.TRANSFER -> "微信内部转账"
                TransactionType.REFUND -> "微信退款"
                TransactionType.INCOME -> "微信收款"
                TransactionType.EXPENSE -> "微信商户"
            },
        )
    }
}
