package com.autoledger.app.engine

import com.autoledger.app.data.db.AccountEntity
import com.autoledger.app.data.db.CategoryEntity
import com.autoledger.app.data.db.MerchantRuleEntity
import com.autoledger.app.data.model.CaptureChannel
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.data.model.RuleMatchType
import com.autoledger.app.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserAndClassifierTest {

    private val weChatParser = WeChatParser()
    private val alipayParser = AlipayParser()
    private val unionPayParser = UnionPayParser()

    @Test
    fun weChatAccessibilityPaymentSuccessParsesMerchantAmountAndBankCard() {
        val event = RawCaptureEvent(
            platform = PaymentPlatform.WECHAT,
            channel = CaptureChannel.ACCESSIBILITY,
            packageName = "com.tencent.mm",
            texts = listOf("支付成功", "瑞幸咖啡(中关村店)", "¥18.80", "付款方式", "招商银行储蓄卡(1234)", "完成"),
        )
        val parsed = weChatParser.parse(event)
        assertNotNull(parsed)
        assertEquals(1880L, parsed!!.amountCents)
        assertEquals(TransactionType.EXPENSE, parsed.type)
        assertEquals("瑞幸咖啡(中关村店)", parsed.merchant)
        assertEquals("招商银行储蓄卡(1234)", parsed.rawPaymentMethod)
    }

    @Test
    fun weChatPasswordScreenIsBlockedByPrivacyGuard() {
        val event = RawCaptureEvent(
            platform = PaymentPlatform.WECHAT,
            channel = CaptureChannel.ACCESSIBILITY,
            packageName = "com.tencent.mm",
            texts = listOf("请输入支付密码", "支付成功", "¥99.00", "瑞幸咖啡"),
        )
        assertNull(weChatParser.parse(event))
    }

    @Test
    fun weChatWithdrawalIsMarkedAsTransfer() {
        val event = RawCaptureEvent(
            platform = PaymentPlatform.WECHAT,
            channel = CaptureChannel.ACCESSIBILITY,
            packageName = "com.tencent.mm",
            texts = listOf("零钱提现", "提现申请已提交", "¥500.00", "招商银行(1234)"),
        )
        val parsed = weChatParser.parse(event)
        assertNotNull(parsed)
        assertEquals(TransactionType.TRANSFER, parsed!!.type)
        assertEquals(50000L, parsed.amountCents)
    }

    @Test
    fun weChatRefundNotificationIsMarkedAsRefund() {
        val event = RawCaptureEvent(
            platform = PaymentPlatform.WECHAT,
            channel = CaptureChannel.NOTIFICATION,
            packageName = "com.tencent.mm",
            notificationTitle = "微信支付",
            notificationText = "退款通知：收到美团外卖的退款32.50元，已退回零钱",
        )
        val parsed = weChatParser.parse(event)
        assertNotNull(parsed)
        assertEquals(TransactionType.REFUND, parsed!!.type)
        assertEquals(3250L, parsed.amountCents)
        assertEquals("美团外卖", parsed.merchant)
    }

    @Test
    fun alipayNotificationExpenseAndHuabeiParsedCleanly() {
        val event = RawCaptureEvent(
            platform = PaymentPlatform.ALIPAY,
            channel = CaptureChannel.NOTIFICATION,
            packageName = "com.eg.android.AlipayGphone",
            notificationTitle = "支付宝交易提醒",
            notificationText = "你有一笔支出：在星巴克咖啡消费38.00元（花呗）",
        )
        val parsed = alipayParser.parse(event)
        assertNotNull(parsed)
        assertEquals(3800L, parsed!!.amountCents)
        assertEquals(TransactionType.EXPENSE, parsed.type)
        assertEquals("星巴克咖啡", parsed.merchant)
        assertEquals("花呗", parsed.rawPaymentMethod)
    }

    @Test
    fun alipayMarketingPushIsIgnored() {
        val event = RawCaptureEvent(
            platform = PaymentPlatform.ALIPAY,
            channel = CaptureChannel.NOTIFICATION,
            packageName = "com.eg.android.AlipayGphone",
            notificationTitle = "支付宝",
            notificationText = "蚂蚁森林能量成熟，签到免费领8.88元消费券待领取",
        )
        assertNull(alipayParser.parse(event))
    }

    @Test
    fun alipayHuabeiRepaymentIsTransfer() {
        val event = RawCaptureEvent(
            platform = PaymentPlatform.ALIPAY,
            channel = CaptureChannel.NOTIFICATION,
            packageName = "com.eg.android.AlipayGphone",
            notificationTitle = "支付宝动账提醒",
            notificationText = "花呗自动还款成功1,250.00元",
        )
        val parsed = alipayParser.parse(event)
        assertNotNull(parsed)
        assertEquals(TransactionType.TRANSFER, parsed!!.type)
        assertEquals(125000L, parsed.amountCents)
    }

    @Test
    fun unionPayNotificationExtractsBankCardLast4AndMerchant() {
        val event = RawCaptureEvent(
            platform = PaymentPlatform.UNIONPAY,
            channel = CaptureChannel.NOTIFICATION,
            packageName = "com.unionpay",
            notificationTitle = "云闪付动账提醒",
            notificationText = "您尾号8848的工商银行卡消费人民币26.50元，商户：地铁出行",
        )
        val parsed = unionPayParser.parse(event)
        assertNotNull(parsed)
        assertEquals(2650L, parsed!!.amountCents)
        assertEquals(TransactionType.EXPENSE, parsed.type)
        assertEquals("地铁出行", parsed.merchant)
        assertTrue(parsed.rawPaymentMethod.contains("8848"))
    }

    @Test
    fun classifierPrefersMerchantMemoryOverKeyword() {
        val categories = listOf(
            CategoryEntity(id = 1, name = "餐饮美食", type = TransactionType.EXPENSE, iconKey = "restaurant", colorHex = 0xFFE65100),
            CategoryEntity(id = 2, name = "学习办公", type = TransactionType.EXPENSE, iconKey = "school", colorHex = 0xFF283593),
            CategoryEntity(id = 3, name = "其他支出", type = TransactionType.EXPENSE, iconKey = "more_horiz", colorHex = 0xFF546E7A),
        )
        val rules = listOf(
            MerchantRuleEntity(id = 10, pattern = "咖啡", matchType = RuleMatchType.KEYWORD, categoryId = 1, priority = 10),
            MerchantRuleEntity(id = 11, pattern = "公司咖啡厅", matchType = RuleMatchType.MERCHANT_EXACT, categoryId = 2, priority = 100),
        )
        val result = TransactionClassifier.classify("公司咖啡厅", "", TransactionType.EXPENSE, categories, rules)
        assertEquals(2L, result.categoryId)
    }

    @Test
    fun accountMatcherAutoCreatesNewBankCardByLast4() {
        val existing = listOf(
            AccountEntity(id = 1, name = "微信零钱", platform = PaymentPlatform.WECHAT, aliases = "零钱"),
        )
        val match = AccountMatcher.match("招商银行储蓄卡(1234)", PaymentPlatform.WECHAT, existing)
        assertTrue(match is AccountMatchResult.CreateNew)
        val created = (match as AccountMatchResult.CreateNew).suggestedAccount
        assertEquals("招商银行(1234)", created.name)
        assertEquals("1234", created.cardLast4)
    }

    @Test
    fun dedupMergePrefersRicherMerchantAndCardLast4() {
        assertEquals(
            "瑞幸咖啡(中关村店)",
            CapturePipeline.pickRicherMerchant("微信商户", "瑞幸咖啡(中关村店)", PaymentPlatform.WECHAT),
        )
        assertEquals(
            "招商银行储蓄卡(1234)",
            CapturePipeline.pickRicherPaymentMethod("微信零钱", "招商银行储蓄卡(1234)"),
        )
    }

    @Test
    fun weChatHistoricalBillDetailExtractsSignedAmountOrderIdAndTimestamp() {
        val event = RawCaptureEvent(
            platform = PaymentPlatform.WECHAT,
            channel = CaptureChannel.ACCESSIBILITY,
            packageName = "com.tencent.mm",
            windowClassName = "com.tencent.mm.plugin.webview.ui.tools.MMWebViewUI",
            texts = listOf(
                "账单详情",
                "麦当劳",
                "-35.50",
                "当前状态",
                "支付成功",
                "支付时间",
                "2026年12月26日 12:15:30",
                "商品",
                "麦当劳套餐",
                "商户全称",
                "北京麦当劳食品有限公司",
                "支付方式",
                "招商银行储蓄卡(1234)",
                "交易单号",
                "4200002488202612261234567890",
            ),
        )
        val parsed = weChatParser.parse(event)
        assertNotNull(parsed)
        assertEquals(3550L, parsed!!.amountCents)
        assertEquals(TransactionType.EXPENSE, parsed.type)
        assertEquals("北京麦当劳食品有限公司", parsed.merchant)
        assertEquals("招商银行储蓄卡(1234)", parsed.rawPaymentMethod)
        assertEquals("4200002488202612261234567890", parsed.externalOrderId)
    }

    @Test
    fun weChatBillListScreenIsIgnoredToAvoidJunkRecords() {
        val event = RawCaptureEvent(
            platform = PaymentPlatform.WECHAT,
            channel = CaptureChannel.ACCESSIBILITY,
            packageName = "com.tencent.mm",
            texts = listOf(
                "全部账单",
                "筛选",
                "统计",
                "瑞幸咖啡",
                "-18.80",
                "美团外卖",
                "-32.50",
                "微信转账",
                "+100.00",
            ),
        )
        assertNull(weChatParser.parse(event))
    }

    @Test
    fun realWorldAlipayAndUnionPayDetailPagesParseCleanly() {
        val aliEvent = RawCaptureEvent(
            platform = PaymentPlatform.ALIPAY,
            channel = CaptureChannel.ACCESSIBILITY,
            packageName = "com.eg.android.AlipayGphone",
            texts = listOf(
                "美团",
                "-27.50",
                "交易成功",
                "支付时间",
                "2026-12-22 13:46:31",
                "付款方式",
                "招商银行信用卡(2158)",
                "商品说明",
                "塔斯汀·中国汉堡(十里河店)-美团App-26122211200700001302024406643806",
                "收款方全称",
                "北京三快在线科技有限公司",
            ),
        )
        val aliParsed = alipayParser.parse(aliEvent)
        assertNotNull(aliParsed)
        assertEquals(2750L, aliParsed!!.amountCents)
        assertEquals("塔斯汀·中国汉堡(十里河店)", aliParsed.merchant)
        assertEquals("招商银行信用卡(2158)", aliParsed.rawPaymentMethod)

        val upEvent = RawCaptureEvent(
            platform = PaymentPlatform.UNIONPAY,
            channel = CaptureChannel.ACCESSIBILITY,
            packageName = "com.unionpay",
            texts = listOf(
                "交易记录",
                "云闪付APP",
                "筛选",
                "返回",
                "云闪付交易详情",
                "客服按钮",
                "京东商城平台商户",
                "-¥29.89",
                "当前状态",
                "交易成功",
                "订单金额",
                "¥29.89",
                "付款方式",
                "招商银行银联信用卡[2158]",
                "订单时间",
                "2026年12月26日 13:07:44",
                "订单编号",
                "474741413461251623803",
            ),
        )
        val upParsed = unionPayParser.parse(upEvent)
        assertNotNull(upParsed)
        assertEquals(2989L, upParsed!!.amountCents)
        assertEquals("京东商城平台商户", upParsed.merchant)
        assertEquals("474741413461251623803", upParsed.externalOrderId)

        val existing = listOf(
            AccountEntity(id = 10, name = "招商银行(2158)", platform = PaymentPlatform.ALIPAY, cardLast4 = "2158"),
        )
        val accMatch = AccountMatcher.match(upParsed.rawPaymentMethod, PaymentPlatform.UNIONPAY, existing)
        assertTrue(accMatch is AccountMatchResult.Existing)
        assertEquals(10L, (accMatch as AccountMatchResult.Existing).account.id)
    }

    @Test
    fun ocrReadingOrderInterleavesLeftLabelsAndRightValuesForWeChat() {
        val boxes = listOf(
            OfflineOcrEngine.OcrBox("瑞幸咖啡", left = 420, centerY = 300, height = 42),
            OfflineOcrEngine.OcrBox("-18.80", left = 440, centerY = 420, height = 64),
            OfflineOcrEngine.OcrBox("当前状态", left = 60, centerY = 600, height = 36),
            OfflineOcrEngine.OcrBox("支付时间", left = 60, centerY = 700, height = 36),
            OfflineOcrEngine.OcrBox("支付方式", left = 60, centerY = 800, height = 36),
            OfflineOcrEngine.OcrBox("交易单号", left = 60, centerY = 900, height = 36),
            // Right column coming in arbitrary ML Kit block order
            OfflineOcrEngine.OcrBox("支付成功", left = 360, centerY = 604, height = 36),
            OfflineOcrEngine.OcrBox("2026年12月27日 09:12:00", left = 360, centerY = 702, height = 36),
            OfflineOcrEngine.OcrBox("招商银行储蓄卡(2158)", left = 360, centerY = 798, height = 36),
            OfflineOcrEngine.OcrBox("4200002488202612270011223344", left = 360, centerY = 905, height = 36),
        )
        val sorted = OfflineOcrEngine.sortIntoReadingRows(boxes)
        val parsed = weChatParser.parse(
            RawCaptureEvent(
                platform = PaymentPlatform.WECHAT,
                channel = CaptureChannel.ACCESSIBILITY,
                packageName = "com.tencent.mm",
                windowClassName = "MMWebViewUI[OCR]",
                texts = sorted,
            ),
        )
        assertNotNull(parsed)
        assertEquals(1880L, parsed!!.amountCents)
        assertEquals("瑞幸咖啡", parsed.merchant)
        assertEquals("招商银行储蓄卡(2158)", parsed.rawPaymentMethod)
        assertEquals("4200002488202612270011223344", parsed.externalOrderId)
    }

    @Test
    fun weChatRealOcrNoSpaceTimestampAndStoreNumberNotBankCard() {
        val event = RawCaptureEvent(
            platform = PaymentPlatform.WECHAT,
            channel = CaptureChannel.ACCESSIBILITY,
            packageName = "com.tencent.mm",
            windowClassName = "android.webkit.WebView[OCR]",
            timestampMillis = 1_798_431_061_277L, // 2026-12-28 12:11:01
            texts = listOf(
                "中国兰州牛肉拉面",
                "-18.00",
                "当前状态",
                "支付成功",
                "支付时间",
                "2026年12月24日11:49:03",
                "商品",
                "兰州牛肉面(4633)",
                "商戶至称",
                "北京伊品阁香餐饮有限责任公司",
                "支付万式",
                "零钱",
                "交易单号",
                "4500000422202612245448663907",
            ),
        )
        val parsed = weChatParser.parse(event)
        assertNotNull(parsed)
        assertEquals(1800L, parsed!!.amountCents)
        assertEquals("零钱", parsed.rawPaymentMethod)
        assertEquals("北京伊品阁香餐饮有限责任公司", parsed.merchant)
        // Must parse historical Dec 24 timestamp, NOT fallback Dec 28 scan time
        val dt = java.time.Instant.ofEpochMilli(parsed.timestampMillis).atZone(java.time.ZoneId.systemDefault())
        assertEquals(2026, dt.year)
        assertEquals(12, dt.monthValue)
        assertEquals(24, dt.dayOfMonth)
        assertEquals(11, dt.hour)
        assertEquals(49, dt.minute)
    }

    @Test
    fun alipayBillListScreensAreIgnoredEvenWithRefundRowsCommasOrScrolling() {
        // Real captured Alipay bill list (monthly summary + refund item + no standalone amounts + "商户订单号" inside row)
        val fullListEvent = RawCaptureEvent(
            platform = PaymentPlatform.ALIPAY,
            channel = CaptureChannel.ACCESSIBILITY,
            packageName = "com.eg.android.AlipayGphone",
            texts = listOf(
                "搜索", "全部", "支出", "转账", "退款", "筛选",
                "2026年12月", "支出1,844.10", "收入0.00",
                "美团-满香居黄焖鸡米线-美团App-26122511200700001302453000939806，-21.70元，，餐饮美食，，12-25 11:08",
                "蕉内热皮保暖裤，-191.90元，已全额退款，服饰装扮已全额退款，，12-21 10:23",
                "拼多多-商户订单号XP2026121011200644777028007414，-30.53元，，日用百货，，12-10 11:24",
            ),
        )
        assertNull(alipayParser.parse(fullListEvent))

        // Scrolled bill list where month summary & filter bar scrolled away, leaving only list rows
        val scrolledListEvent = RawCaptureEvent(
            platform = PaymentPlatform.ALIPAY,
            channel = CaptureChannel.ACCESSIBILITY,
            packageName = "com.eg.android.AlipayGphone",
            texts = listOf(
                "蕉内热皮保暖裤，-191.90元，已全额退款，服饰装扮已全额退款，，12-21 10:23",
                "回力雪地靴，-99.00元，自动扣款成功，服饰装扮自动扣款成功，，12-14 11:42",
                "加载中",
            ),
        )
        assertNull(alipayParser.parse(scrolledListEvent))

        // Search UI chrome like "搜索" must never be guessed as merchant on payment success page
        val successWithChrome = RawCaptureEvent(
            platform = PaymentPlatform.ALIPAY,
            channel = CaptureChannel.ACCESSIBILITY,
            packageName = "com.eg.android.AlipayGphone",
            texts = listOf("返回", "搜索", "支付成功", "瑞幸咖啡", "¥19.90", "花呗", "完成"),
        )
        val parsed = alipayParser.parse(successWithChrome)
        assertNotNull(parsed)
        assertEquals("瑞幸咖啡", parsed!!.merchant)
        assertEquals(1990L, parsed.amountCents)
        assertEquals("花呗", parsed.rawPaymentMethod)
    }

    @Test
    fun weChatBillWithInlineRefundRecordsBothPaymentAndRefundWithSeparateTimestamps() {
        val event = RawCaptureEvent(
            platform = PaymentPlatform.WECHAT,
            channel = CaptureChannel.ACCESSIBILITY,
            packageName = "com.tencent.mm",
            windowClassName = "MMWebViewUI[OCR]",
            texts = listOf(
                "金源泉信息技术",
                "-2.00",
                "退款记录",
                "已退款¥2.00 >",
                "2026年12月27日 17:26:50",
                "当前状态",
                "已全额退款",
                "支付时间",
                "2026年12月27日 17:25:34",
                "商品",
                "充电订单支付",
                "商户全称",
                "杭州金源泉信息技术有限公司",
                "支付方式",
                "零钱",
                "交易单号",
                "4200003276202612272732314955",
            ),
        )
        val all = weChatParser.parseAll(event)
        assertEquals(2, all.size)

        val expense = all[0]
        assertEquals(TransactionType.EXPENSE, expense.type)
        assertEquals(200L, expense.amountCents)
        val expTime = java.time.Instant.ofEpochMilli(expense.timestampMillis).atZone(java.time.ZoneId.systemDefault())
        assertEquals(17, expTime.hour)
        assertEquals(25, expTime.minute)
        assertEquals(34, expTime.second)

        val refund = all[1]
        assertEquals(TransactionType.REFUND, refund.type)
        assertEquals(200L, refund.amountCents)
        val refTime = java.time.Instant.ofEpochMilli(refund.timestampMillis).atZone(java.time.ZoneId.systemDefault())
        assertEquals(17, refTime.hour)
        assertEquals(26, refTime.minute)
        assertEquals(50, refTime.second)
    }

    @Test
    fun weChatPartialRefundWithOcrLetterOAndPipeLabelsExtractsBothRecords() {
        val event = RawCaptureEvent(
            platform = PaymentPlatform.WECHAT,
            channel = CaptureChannel.ACCESSIBILITY,
            packageName = "com.tencent.mm",
            windowClassName = "android.webkit.WebView[OCR]",
            texts = listOf(
                "X",
                "全源泉信息枝术",
                "-2.00",
                "退款记录",
                "已退款¥O.87>",
                "2026年12月27日 22:50:23",
                "当前状态",
                "己退款(¥0.87)",
                "支付时间",
                "2026年12月27日 17:33:23",
                "商品",
                "充电订单支付",
                "|商戶全称",
                "杭州金源泉信息技术有限公司",
                "支付万式",
                "零钱",
                "交易单号",
                "4200003243202612276868663430",
            ),
        )
        val all = weChatParser.parseAll(event)
        assertEquals(2, all.size)

        val expense = all[0]
        assertEquals(TransactionType.EXPENSE, expense.type)
        assertEquals(200L, expense.amountCents)
        assertEquals("杭州金源泉信息技术有限公司", expense.merchant)
        val expTime = java.time.Instant.ofEpochMilli(expense.timestampMillis).atZone(java.time.ZoneId.systemDefault())
        assertEquals(17, expTime.hour)
        assertEquals(33, expTime.minute)

        val refund = all[1]
        assertEquals(TransactionType.REFUND, refund.type)
        assertEquals(87L, refund.amountCents)
        val refTime = java.time.Instant.ofEpochMilli(refund.timestampMillis).atZone(java.time.ZoneId.systemDefault())
        assertEquals(22, refTime.hour)
        assertEquals(50, refTime.minute)
    }

    @Test
    fun accountMatcherCreatesDistinctAccountForDifferentLast4OfSameBank() {
        val existing = listOf(
            AccountEntity(
                id = 10,
                name = "招商银行(2158)",
                platform = PaymentPlatform.ALIPAY,
                cardLast4 = "2158",
                aliases = "招商银行,2158,尾号2158",
                isSystem = false,
            ),
        )
        val match = AccountMatcher.match("招商银行储蓄卡(8056)", PaymentPlatform.ALIPAY, existing)
        assertTrue(match is AccountMatchResult.CreateNew)
        val created = (match as AccountMatchResult.CreateNew).suggestedAccount
        assertEquals("招商银行(8056)", created.name)
        assertEquals("8056", created.cardLast4)
        assertTrue(!created.aliases.split(",").contains("招商银行"))
    }

    @Test
    fun alipayQrCodeDetailKeepsRealMerchantAndIgnoresMessagesScreen() {
        val detailEvent = RawCaptureEvent(
            platform = PaymentPlatform.ALIPAY,
            channel = CaptureChannel.ACCESSIBILITY,
            packageName = "com.eg.android.AlipayGphone",
            texts = listOf(
                "老五",
                "-18.00",
                "交易成功",
                "支付时间",
                "2026-12-29 11:51:32",
                "付款方式",
                "招商银行储蓄卡(8056)",
                "商品说明",
                "收钱码收款",
                "收款方全称",
                "**权(个人)",
            ),
        )
        val parsed = alipayParser.parse(detailEvent)
        assertNotNull(parsed)
        assertEquals("老五", parsed!!.merchant)
        assertEquals("招商银行储蓄卡(8056)", parsed.rawPaymentMethod)
        assertEquals(1800L, parsed.amountCents)
        assertEquals("老五", CapturePipeline.pickRicherMerchant("老五", "收钱码收款", PaymentPlatform.ALIPAY))

        val messagesTabEvent = RawCaptureEvent(
            platform = PaymentPlatform.ALIPAY,
            channel = CaptureChannel.ACCESSIBILITY,
            packageName = "com.eg.android.AlipayGphone",
            texts = listOf(
                "消息(2)", "清除", "搜索", "通讯录", "全部会话", "通知消息",
                "上午 11:51", "老五 | 付款成功￥18.00",
            ),
        )
        assertNull(alipayParser.parse(messagesTabEvent))

        val homeScreenEvent = RawCaptureEvent(
            platform = PaymentPlatform.ALIPAY,
            channel = CaptureChannel.ACCESSIBILITY,
            packageName = "com.eg.android.AlipayGphone",
            texts = listOf(
                "北京", "扫一扫", "收付款", "出行", "卡包",
                "消息盒子 老五 付款成功￥18.00 1分钟前",
                "最近消息", "老五", "付款成功￥18.00",
            ),
        )
        assertNull(alipayParser.parse(homeScreenEvent))
    }
}
