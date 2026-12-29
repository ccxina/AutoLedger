package com.autoledger.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.autoledger.app.data.LedgerRepository
import com.autoledger.app.data.backup.BackupManager
import com.autoledger.app.data.db.AutoLedgerDatabase
import com.autoledger.app.data.db.LedgerSeedData
import com.autoledger.app.data.model.CaptureChannel
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.data.model.TransactionType
import com.autoledger.app.data.prefs.AppPrefs
import com.autoledger.app.engine.CaptureOutcome
import com.autoledger.app.engine.CapturePipeline
import com.autoledger.app.engine.RawCaptureEvent
import com.autoledger.app.service.BookkeepingNotifier
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AutoLedgerInstrumentedTest {

    private lateinit var context: Context
    private lateinit var db: AutoLedgerDatabase
    private lateinit var prefs: AppPrefs
    private lateinit var backupManager: BackupManager
    private lateinit var repository: LedgerRepository
    private lateinit var pipeline: CapturePipeline

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AutoLedgerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = AppPrefs(context)
        prefs.setAutoRecordEnabled(true)
        backupManager = BackupManager(db)
        repository = LedgerRepository(db, backupManager)
        pipeline = CapturePipeline(db = db, prefs = prefs)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun endToEndThreePlatformsDedupMergeAndMerchantMemory() = runBlocking {
        LedgerSeedData.ensureSeeded(db)
        assertTrue(db.categoryDao().getAll().size >= 18)
        assertTrue(db.accountDao().getAll().size >= 7)
        assertTrue(db.merchantRuleDao().getAll().size >= 80)

        val t0 = System.currentTimeMillis()

        // 1. WeChat Accessibility capture -> auto-create bank card & classify 餐饮美食
        val weChatRes = pipeline.process(
            RawCaptureEvent(
                platform = PaymentPlatform.WECHAT,
                channel = CaptureChannel.ACCESSIBILITY,
                packageName = "com.tencent.mm",
                timestampMillis = t0,
                texts = listOf("支付成功", "瑞幸咖啡(中关村店)", "¥18.80", "付款方式", "招商银行储蓄卡(1234)", "完成"),
            ),
        )
        assertTrue(weChatRes is CaptureOutcome.Inserted)
        val wxTx = (weChatRes as CaptureOutcome.Inserted).transaction
        assertEquals("餐饮美食", weChatRes.categoryName)
        assertEquals("招商银行(1234)", weChatRes.accountName)

        // 2. Duplicate same WeChat event 3s later -> ignored!
        val wxDup = pipeline.process(
            RawCaptureEvent(
                platform = PaymentPlatform.WECHAT,
                channel = CaptureChannel.ACCESSIBILITY,
                packageName = "com.tencent.mm",
                timestampMillis = t0 + 3_000L,
                texts = listOf("支付成功", "瑞幸咖啡(中关村店)", "¥18.80", "付款方式", "招商银行储蓄卡(1234)", "完成"),
            ),
        )
        assertTrue(wxDup is CaptureOutcome.DuplicateIgnored)

        // 3. Cross-channel Alipay enrichment: Accessibility (generic) + Notification (merchant + 花呗)
        val ali1 = pipeline.process(
            RawCaptureEvent(
                platform = PaymentPlatform.ALIPAY,
                channel = CaptureChannel.ACCESSIBILITY,
                packageName = "com.eg.android.AlipayGphone",
                timestampMillis = t0 + 5_000L,
                texts = listOf("支付成功", "¥32.50", "完成"),
            ),
        )
        assertTrue(ali1 is CaptureOutcome.Inserted)
        val ali2 = pipeline.process(
            RawCaptureEvent(
                platform = PaymentPlatform.ALIPAY,
                channel = CaptureChannel.NOTIFICATION,
                packageName = "com.eg.android.AlipayGphone",
                timestampMillis = t0 + 8_000L,
                notificationTitle = "支付宝交易提醒",
                notificationText = "你有一笔支出：在美团外卖消费32.50元（花呗）",
            ),
        )
        assertTrue(ali2 is CaptureOutcome.Merged)
        val mergedAli = (ali2 as CaptureOutcome.Merged).transaction
        assertEquals("美团外卖", mergedAli.merchant)
        assertEquals(CaptureChannel.BOTH, mergedAli.channel)
        assertEquals("花呗", db.accountDao().getById(mergedAli.accountId)?.name)

        // 4. UnionPay notification -> auto-create 工商银行(8848) & classify 交通出行
        val upRes = pipeline.process(
            RawCaptureEvent(
                platform = PaymentPlatform.UNIONPAY,
                channel = CaptureChannel.NOTIFICATION,
                packageName = "com.unionpay",
                timestampMillis = t0 + 10_000L,
                notificationTitle = "云闪付动账提醒",
                notificationText = "您尾号8848的工商银行卡消费人民币26.50元，商户：地铁出行",
            ),
        )
        assertTrue(upRes is CaptureOutcome.Inserted)
        assertEquals("交通出行", (upRes as CaptureOutcome.Inserted).categoryName)
        assertEquals("工商银行(8848)", upRes.accountName)

        // 5. Special types: Transfer & Refund
        val transferRes = pipeline.process(
            RawCaptureEvent(
                platform = PaymentPlatform.ALIPAY,
                channel = CaptureChannel.NOTIFICATION,
                packageName = "com.eg.android.AlipayGphone",
                timestampMillis = t0 + 12_000L,
                notificationTitle = "支付宝动账提醒",
                notificationText = "花呗自动还款成功500.00元",
            ),
        )
        assertTrue(transferRes is CaptureOutcome.Inserted)
        assertEquals(TransactionType.TRANSFER, (transferRes as CaptureOutcome.Inserted).transaction.type)

        val refundRes = pipeline.process(
            RawCaptureEvent(
                platform = PaymentPlatform.WECHAT,
                channel = CaptureChannel.NOTIFICATION,
                packageName = "com.tencent.mm",
                timestampMillis = t0 + 15_000L,
                notificationTitle = "微信支付",
                notificationText = "退款通知：收到美团外卖的退款10.00元",
            ),
        )
        assertTrue(refundRes is CaptureOutcome.Inserted)
        assertEquals(TransactionType.REFUND, (refundRes as CaptureOutcome.Inserted).transaction.type)

        // 6. Merchant memory learning: edit category for a custom merchant, verify next capture auto-matches
        val studyCat = db.categoryDao().getAll().first { it.name == "学习办公" }
        repository.saveTransaction(
            wxTx.copy(id = 0, merchant = "神秘小店测试", categoryId = studyCat.id, timestampMillis = t0 + 20_000L),
            learnMerchantMemory = true,
        )
        val learnedRes = pipeline.process(
            RawCaptureEvent(
                platform = PaymentPlatform.WECHAT,
                channel = CaptureChannel.ACCESSIBILITY,
                packageName = "com.tencent.mm",
                timestampMillis = t0 + 25_000L,
                texts = listOf("支付成功", "神秘小店测试", "¥45.00", "微信零钱", "完成"),
            ),
        )
        assertTrue(learnedRes is CaptureOutcome.Inserted)
        assertEquals("学习办公", (learnedRes as CaptureOutcome.Inserted).categoryName)

        // 7. Offline CSV & JSON Backup/Restore round-trip
        val csv = backupManager.exportCsv()
        assertTrue(csv.startsWith("\uFEFF时间,收支类型"))
        assertTrue(csv.contains("瑞幸咖啡(中关村店)"))
        assertTrue(csv.contains("工商银行(8848)"))

        val totalBefore = db.transactionDao().getAll().size
        assertEquals(7, totalBefore)
        val json = backupManager.exportJson()
        db.transactionDao().deleteAll()
        assertEquals(0, db.transactionDao().getAll().size)

        val restoredCount = backupManager.importJson(json)
        assertEquals(7, restoredCount)
        assertEquals(7, db.transactionDao().getAll().size)
    }

    @Test
    fun notificationIdsAreDistinctForConsecutiveTransactions() {
        val id1 = BookkeepingNotifier.notificationIdFor(1L)
        val id2 = BookkeepingNotifier.notificationIdFor(2L)
        val id3 = BookkeepingNotifier.notificationIdFor(3L)
        assertNotEquals(id1, id2)
        assertNotEquals(id2, id3)
        assertNotEquals(id1, id3)
    }
}
