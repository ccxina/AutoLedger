package com.autoledger.app.engine

import com.autoledger.app.data.model.CaptureChannel
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.data.model.TransactionType

class AlipayParser : PlatformParser {
    override val platform: PaymentPlatform = PaymentPlatform.ALIPAY

    override fun parse(event: RawCaptureEvent): ParsedTransaction? {
        if (event.platform != PaymentPlatform.ALIPAY) return null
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
        val hasBillDetailAnchor = texts.any { t ->
            BILL_DETAIL_LABELS.any { label ->
                t == label || t.startsWith("$label:") || t.startsWith("$label：") || t.startsWith("$label ")
            }
        }
        val billListRowCount = texts.count { BILL_LIST_ROW_REGEX.containsMatchIn(it) }
        val hasMonthSummaryHeader =
            MONTH_EXPENSE_REGEX.containsMatchIn(joined) && MONTH_INCOME_REGEX.containsMatchIn(joined)
        val hasFilterTabs =
            texts.contains("筛选") && BILL_LIST_FILTER_TABS.count { texts.contains(it) } >= 2
        val hasBillListBottomBar =
            texts.contains("列表") && texts.contains("分析") && texts.contains("记账")

        val isBillListScreen = billListRowCount >= 2 || (
            !hasBillDetailAnchor && (
                billListRowCount >= 1 ||
                    (listOf("账单", "全部账单", "筛选", "统计").any { joined.contains(it) } && AmountParser.countStandaloneAmounts(texts) >= 2) ||
                    hasMonthSummaryHeader ||
                    hasFilterTabs ||
                    hasBillListBottomBar
                )
            )
        val isHomeOrMessagesScreen = !hasBillDetailAnchor && (
            listOf("全部会话", "通知消息", "消息盒子", "最近消息").any { joined.contains(it) } ||
                (texts.contains("扫一扫") && texts.contains("收付款")) ||
                (texts.contains("通讯录") && texts.any { it.startsWith("消息(") || it == "消息" })
            )
        if (isBillListScreen || isHomeOrMessagesScreen) return null

        val signedAmount = AmountParser.extractSignedAmount(texts, allowStandaloneDecimal = true) ?: return null

        val isRefund = listOf("退款成功", "已退款", "退款到账", "已全额退款").any { joined.contains(it) }
        val isTransfer = listOf("花呗还款", "信用卡还款", "还款成功", "余额宝转入", "余额宝转出", "提现成功", "转到银行卡", "转账到银行卡").any { joined.contains(it) }
        val isIncome = listOf("收款成功", "已收款", "收钱码收款", "收到一笔转账").any { joined.contains(it) } && signedAmount.sign >= 0
        val isExpense = listOf("支付成功", "付款成功", "交易成功", "已扣款").any { joined.contains(it) }

        if (!isRefund && !isTransfer && !isIncome && !isExpense && !hasBillDetailAnchor) return null

        val type = when {
            isRefund -> TransactionType.REFUND
            isTransfer -> TransactionType.TRANSFER
            signedAmount.sign < 0 -> TransactionType.EXPENSE
            signedAmount.sign > 0 -> TransactionType.INCOME
            isIncome -> TransactionType.INCOME
            else -> TransactionType.EXPENSE
        }

        val rawPaymentMethod = ParserCommon.findValueAfterLabel(texts, listOf("付款方式", "支付方式", "扣款方式"))
            ?: extractAlipayMethod(texts)

        val labeledMerchant = findSpecificAlipayMerchant(texts)
        val merchant = ParserCommon.cleanMerchant(
            labeledMerchant ?: guessAlipayMerchant(texts, rawPaymentMethod),
            fallback = when (type) {
                TransactionType.TRANSFER -> "支付宝内部转账"
                TransactionType.REFUND -> "支付宝退款"
                TransactionType.INCOME -> "支付宝收款"
                TransactionType.EXPENSE -> "支付宝商户"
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
            platform = PaymentPlatform.ALIPAY,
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

        val isTransactionNotice = listOf(
            "交易提醒", "动账提醒", "支出", "付款", "消费", "支付成功", "自动扣款", "免密",
            "收款", "收入", "到账", "退款", "花呗还款", "信用卡还款", "余额宝", "提现",
        ).any { combined.contains(it) }
        if (!isTransactionNotice) return null

        // Ignore promotional / marketing pushes from Alipay
        if (listOf("领取红包", "免费领", "签到", "蚂蚁森林", "芭芭农场", "消费券待领取", "账单已出").any { combined.contains(it) }) {
            return null
        }

        val amountCents = AmountParser.extractAmountFromSingleText(combined) ?: return null

        val type = when {
            listOf("退款", "退回").any { combined.contains(it) } -> TransactionType.REFUND
            listOf("花呗还款", "信用卡还款", "自动还款", "余额宝转入", "余额宝转出", "提现").any { combined.contains(it) } -> TransactionType.TRANSFER
            listOf("收款", "收入", "到账", "入账", "向你付款", "收到转账").any { combined.contains(it) } -> TransactionType.INCOME
            listOf("支出", "付款", "支付", "消费", "扣款", "扣费").any { combined.contains(it) } -> TransactionType.EXPENSE
            else -> return null
        }

        val method = extractAlipayMethod(listOf(title, body))
        val merchant = extractMerchantFromNotice(body, type)

        return ParsedTransaction(
            amountCents = amountCents,
            type = type,
            merchant = merchant,
            rawPaymentMethod = method,
            platform = PaymentPlatform.ALIPAY,
            channel = CaptureChannel.NOTIFICATION,
            timestampMillis = event.timestampMillis,
            confidence = 86,
            rawSummary = "$title: $body",
        )
    }

    private fun extractAlipayMethod(texts: List<String>): String {
        for (t in texts) {
            ParserCommon.extractBankPaymentMethod(t)?.let { return it }
            when {
                t.contains("花呗") -> return "花呗"
                t.contains("余额宝") -> return "余额宝"
                t.contains("账户余额") || t.contains("支付宝余额") || t == "余额" -> return "支付宝余额"
            }
        }
        return ""
    }

    private fun guessAlipayMerchant(texts: List<String>, paymentMethod: String): String? {
        val ignored = setOf(
            "支付成功", "付款成功", "交易成功", "收款成功", "退款成功", "还款成功",
            "完成", "返回", "关闭", "取消", "更多", "搜索", "筛选", "全部", "支出", "收入",
            "转账", "退款", "订单", "列表", "分析", "记账", "账单", "全部账单", "查看账单",
            "账单详情", "账单管理", "账单分类", "付款方式", "支付方式", "支付时间", "创建时间",
            "花呗", "余额宝", "账户余额", "支付宝余额", "余额", "支付宝", "商家服务", "优惠明细",
            "收款方", "收款方全称", "付款方", "交易对象", "商品说明", "加载中", "请选择",
            "为您推荐", "计入收支", "开关", "备注", "添加", "联系商家", "查看往来记录",
            "往来流水证明", "申请电子回单", "对此订单有疑问", paymentMethod,
        )
        return texts.firstOrNull { t ->
            t.length in 2..32 &&
                t !in ignored &&
                !AmountParser.isStandaloneAmount(t) &&
                !t.startsWith("¥") &&
                !t.startsWith("￥") &&
                !t.startsWith("-") &&
                !t.startsWith("+") &&
                !t.contains("支付成功") &&
                !t.contains("付款方式") &&
                !t.contains("优惠") &&
                !t.matches(Regex("""^\d{1,2}:\d{2}$""")) &&
                !t.matches(Regex("""^\d{4}[-/年]\d{1,2}.*""")) &&
                !t.matches(Regex("""^[A-Za-z0-9]{10,}$"""))
        }
    }

    private fun findSpecificAlipayMerchant(texts: List<String>): String? {
        val labels = listOf("商品说明", "收款方", "商户全称", "收款方全称", "付款给", "交易对象", "退款方")
        for (label in labels) {
            val value = ParserCommon.findValueAfterLabel(texts, listOf(label))?.trim() ?: continue
            if (value in GENERIC_ALIPAY_DESCRIPTIONS) continue
            if (value.startsWith("*") || value.contains("**")) continue
            return value
        }
        return null
    }

    companion object {
        private val GENERIC_ALIPAY_DESCRIPTIONS = setOf(
            "收钱码收款", "收钱码付款", "二维码收款", "扫码付款", "个人收款", "消费", "转账",
        )
        private val BILL_DETAIL_LABELS = listOf(
            "订单号", "交易单号", "商户订单号", "创建时间", "支付时间", "付款方式", "商品说明",
        )
        private val BILL_LIST_FILTER_TABS = listOf("全部", "支出", "转账", "退款", "搜索")
        private val MONTH_EXPENSE_REGEX = Regex("""支出\s*[¥￥]?\s*[0-9,]+(?:\.[0-9]{1,2})?""")
        private val MONTH_INCOME_REGEX = Regex("""收入\s*[¥￥]?\s*[0-9,]+(?:\.[0-9]{1,2})?""")
        private val BILL_LIST_ROW_REGEX = Regex(
            """[+\-]?\s*[¥￥]?\s*[0-9,]+(?:\.[0-9]{1,2})?\s*元.*[0-9]{1,2}-[0-9]{2}\s+[0-9]{2}:[0-9]{2}""",
        )
    }

    private fun extractMerchantFromNotice(body: String, type: TransactionType): String {
        val patterns = listOf(
            Regex("""(?:收款方|商户|商家|商品说明)[:：]\s*([^，。,；;（(\n]+)"""),
            Regex("""在\s*([^，。,；;（(¥￥0-9]{2,24}?)\s*(?:消费|支付|付款)"""),
            Regex("""向\s*([^，。,；;（(¥￥0-9]{2,24}?)\s*(?:付款|支付|转账)"""),
            Regex("""收到\s*([^，。,；;（(¥￥0-9]{2,24}?)\s*(?:的)?(?:退款|转账|付款)"""),
            Regex("""([^，。,；;（(¥￥0-9]{2,24}?)\s*(?:自动扣款|免密扣款)"""),
        )
        for (p in patterns) {
            p.find(body)?.groupValues?.getOrNull(1)?.let {
                return ParserCommon.cleanMerchant(it, "支付宝商户")
            }
        }
        return when (type) {
            TransactionType.TRANSFER -> "支付宝内部转账"
            TransactionType.REFUND -> "支付宝退款"
            TransactionType.INCOME -> "支付宝收款"
            TransactionType.EXPENSE -> "支付宝商户"
        }
    }
}
