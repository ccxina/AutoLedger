package com.autoledger.app.ui

import com.autoledger.app.data.db.AccountEntity
import com.autoledger.app.data.db.TransactionEntity
import com.autoledger.app.data.model.CaptureChannel
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Test

class LedgerFilterAndAccountRankingTest {

    private val accounts = listOf(
        AccountEntity(id = 1L, name = "微信零钱", platform = PaymentPlatform.WECHAT, sortOrder = 1, isSystem = true),
        AccountEntity(id = 2L, name = "花呗", platform = PaymentPlatform.ALIPAY, sortOrder = 5, isSystem = true),
        AccountEntity(id = 3L, name = "招商银行(1234)", platform = PaymentPlatform.WECHAT, cardLast4 = "1234", sortOrder = 50, isSystem = false),
        AccountEntity(id = 4L, name = "工商银行(8848)", platform = PaymentPlatform.UNIONPAY, cardLast4 = "8848", sortOrder = 51, isSystem = false),
    )

    private fun tx(
        id: Long,
        accountId: Long,
        platform: PaymentPlatform,
        merchant: String,
        timestampMillis: Long,
        amountCents: Long = 1000L,
    ) = TransactionEntity(
        id = id,
        amountCents = amountCents,
        type = TransactionType.EXPENSE,
        categoryId = 1L,
        accountId = accountId,
        merchant = merchant,
        platform = platform,
        channel = CaptureChannel.MANUAL,
        timestampMillis = timestampMillis,
    )

    @Test
    fun frequentAccountsRankedByTotalCountThenRecencyThenSortOrder() {
        val allTxs = listOf(
            // 招商银行(1234): 3 transactions
            tx(1, 3L, PaymentPlatform.WECHAT, "瑞幸咖啡", 1_000L),
            tx(2, 3L, PaymentPlatform.WECHAT, "麦当劳", 2_000L),
            tx(3, 3L, PaymentPlatform.WECHAT, "美团", 3_000L),
            // 花呗: 2 transactions, latest at 5_000L
            tx(4, 2L, PaymentPlatform.ALIPAY, "淘宝", 4_000L),
            tx(5, 2L, PaymentPlatform.ALIPAY, "饿了么", 5_000L),
            // 微信零钱: 2 transactions, latest at 2_500L (older than 花呗)
            tx(6, 1L, PaymentPlatform.WECHAT, "便利店", 1_500L),
            tx(7, 1L, PaymentPlatform.WECHAT, "早餐", 2_500L),
        )
        val monthTxs = allTxs.filter { it.timestampMillis >= 3_000L }

        val ranked = LedgerViewModel.rankFrequentAccounts(
            accounts = accounts,
            allTransactions = allTxs,
            monthTransactions = monthTxs,
        )

        assertEquals(listOf(3L, 2L, 1L, 4L), ranked.map { it.account.id })
        assertEquals(3, ranked[0].totalCount)
        assertEquals(1, ranked[0].monthCount)
        assertEquals(2, ranked[1].totalCount)
        assertEquals(2, ranked[1].monthCount)
        assertEquals(2, ranked[2].totalCount)
        assertEquals(0, ranked[2].monthCount)
        assertEquals(0, ranked[3].totalCount)
    }

    @Test
    fun filterTransactionsSupportsAccountPlatformAndAccountNameQuery() {
        val txs = listOf(
            tx(1, 3L, PaymentPlatform.WECHAT, "瑞幸咖啡", 1_000L),
            tx(2, 1L, PaymentPlatform.WECHAT, "便利店", 2_000L),
            tx(3, 2L, PaymentPlatform.ALIPAY, "淘宝购物", 3_000L),
            tx(4, 4L, PaymentPlatform.UNIONPAY, "地铁出行", 4_000L),
        )
        val accountNames = accounts.associate { it.id to it.name }

        // Filter by account only
        val byAccount = LedgerViewModel.filterTransactions(
            transactions = txs,
            platformFilter = null,
            accountFilterId = 3L,
            searchQuery = "",
            accountNameById = accountNames,
        )
        assertEquals(listOf(1L), byAccount.map { it.id })

        // Filter by platform + account combined
        val mismatch = LedgerViewModel.filterTransactions(
            transactions = txs,
            platformFilter = PaymentPlatform.ALIPAY,
            accountFilterId = 3L,
            searchQuery = "",
            accountNameById = accountNames,
        )
        assertEquals(emptyList<Long>(), mismatch.map { it.id })

        // Search matches account name
        val byQuery = LedgerViewModel.filterTransactions(
            transactions = txs,
            platformFilter = null,
            accountFilterId = null,
            searchQuery = "8848",
            accountNameById = accountNames,
        )
        assertEquals(listOf(4L), byQuery.map { it.id })
    }
}
