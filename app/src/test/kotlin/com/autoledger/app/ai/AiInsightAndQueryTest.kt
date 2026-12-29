package com.autoledger.app.ai

import com.autoledger.app.data.db.AccountEntity
import com.autoledger.app.data.db.CategoryEntity
import com.autoledger.app.data.db.TransactionEntity
import com.autoledger.app.data.model.CaptureChannel
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class AiInsightAndQueryTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    private val categories = listOf(
        CategoryEntity(id = 1, name = "餐饮美食", type = TransactionType.EXPENSE, iconKey = "restaurant", colorHex = 0xFFE65100),
        CategoryEntity(id = 2, name = "交通出行", type = TransactionType.EXPENSE, iconKey = "directions_car", colorHex = 0xFF1565C0),
        CategoryEntity(id = 3, name = "购物消费", type = TransactionType.EXPENSE, iconKey = "shopping_bag", colorHex = 0xFFC2185B),
        CategoryEntity(id = 4, name = "居家缴费", type = TransactionType.EXPENSE, iconKey = "home", colorHex = 0xFF00838F),
        CategoryEntity(id = 5, name = "其他支出", type = TransactionType.EXPENSE, iconKey = "more_horiz", colorHex = 0xFF546E7A),
        CategoryEntity(id = 6, name = "退款冲销", type = TransactionType.REFUND, iconKey = "undo", colorHex = 0xFF00897B),
    )

    private val accounts = listOf(
        AccountEntity(id = 1, name = "微信零钱", platform = PaymentPlatform.WECHAT, aliases = "零钱"),
        AccountEntity(id = 2, name = "招商银行(2158)", platform = PaymentPlatform.ALIPAY, cardLast4 = "2158", aliases = "招行,2158"),
    )

    private fun ts(year: Int, month: Int, day: Int, hour: Int = 12): Long =
        LocalDateTime.of(year, month, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun tx(
        id: Long,
        amountCents: Long,
        catId: Long,
        merchant: String,
        timestampMillis: Long,
        type: TransactionType = TransactionType.EXPENSE,
        platform: PaymentPlatform = PaymentPlatform.WECHAT,
        accountId: Long = 1L,
    ) = TransactionEntity(
        id = id,
        amountCents = amountCents,
        type = type,
        categoryId = catId,
        accountId = accountId,
        merchant = merchant,
        platform = platform,
        channel = CaptureChannel.ACCESSIBILITY,
        timestampMillis = timestampMillis,
    )

    @Test
    fun detectsAnomaliesAndRecurringPaymentsAccurately() {
        val txs = listOf(
            // Nov + Dec recurring Netflix/Video VIP & Electricity
            tx(1, 2500L, 4, "腾讯视频VIP自动续费", ts(2026, 11, 5)),
            tx(2, 2500L, 4, "腾讯视频VIP自动续费", ts(2026, 12, 5)),
            // Daily small meals in Dec
            tx(3, 1800L, 1, "瑞幸咖啡", ts(2026, 12, 10, 9)),
            tx(4, 2200L, 1, "美团外卖", ts(2026, 12, 11, 12)),
            tx(5, 2000L, 1, "兰州拉面", ts(2026, 12, 12, 13)),
            tx(6, 1900L, 1, "瑞幸咖啡", ts(2026, 12, 13, 10)),
            // Huge anomaly purchase in Dec
            tx(7, 159900L, 3, "京东商城", ts(2026, 12, 15, 23), platform = PaymentPlatform.UNIONPAY, accountId = 2L),
            // Unknown merchant
            tx(8, 200L, 5, "杭州金源泉信息技术有限公司", ts(2026, 12, 20, 17)),
        )

        val insight = FinancialInsightEngine.analyze(txs, categories, YearMonth.of(2026, 12), yearlyMode = false, zone = zone)
        assertEquals(1, insight.unclassifiedExpenseCount)
        assertTrue(insight.anomalies.any { it.transaction.merchant == "京东商城" })
        assertTrue(insight.recurringPayments.any { it.merchant.contains("腾讯视频") && it.cadenceLabel == "月度固定" })
        assertTrue(insight.buildPromptContext().contains("京东商城"))
    }

    @Test
    fun naturalLanguageQueryAnswersCategoryCardAndMaxQuestionsExactly() {
        val txs = listOf(
            tx(1, 1800L, 1, "瑞幸咖啡", ts(2026, 12, 25, 9)),
            tx(2, 3200L, 1, "美团外卖", ts(2026, 12, 26, 12), platform = PaymentPlatform.ALIPAY, accountId = 2L),
            tx(3, 15800L, 3, "京东商城", ts(2026, 12, 27, 20), platform = PaymentPlatform.UNIONPAY, accountId = 2L),
        )
        val today = LocalDate.of(2026, 12, 28)

        val foodAns = NaturalLanguageLedgerQuery.answer("本月餐饮花了多少？", txs, categories, accounts, today, zone)
        assertEquals(5000L, foodAns.totalCents)
        assertEquals(2, foodAns.matchedCount)

        val cardAns = NaturalLanguageLedgerQuery.answer("本月2158刷了多少钱？", txs, categories, accounts, today, zone)
        assertEquals(19000L, cardAns.totalCents)

        val maxAns = NaturalLanguageLedgerQuery.answer("本月最大的一笔支出是什么？", txs, categories, accounts, today, zone)
        assertTrue(maxAns.exactSummary.contains("京东商城"))
        assertTrue(maxAns.exactSummary.contains("158.00"))
    }

    @Test
    fun stripThinkingRemovesQwen3ReasoningBlocksCleanly() {
        val raw = "<think>\n让我分析一下这个商户。\n</think>\n交通出行"
        assertEquals("交通出行", LocalSlmEngine.stripThinking(raw))
        assertEquals("", LocalSlmEngine.stripThinkingStreaming("<think>还在思考"))
        assertEquals("餐饮", LocalSlmEngine.stripThinkingStreaming("<think>思考完</think>餐饮"))
    }
}
