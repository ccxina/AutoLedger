package com.autoledger.app.engine

import com.autoledger.app.data.db.AutoLedgerDatabase
import com.autoledger.app.data.db.CaptureLogEntity
import com.autoledger.app.data.db.LedgerSeedData
import com.autoledger.app.data.db.TransactionEntity
import com.autoledger.app.data.model.CaptureChannel
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.data.prefs.AppPrefs
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface CaptureOutcome {
    data class Inserted(val transaction: TransactionEntity, val categoryName: String, val accountName: String) : CaptureOutcome
    data class Merged(val transaction: TransactionEntity) : CaptureOutcome
    data class DuplicateIgnored(val existingId: Long) : CaptureOutcome
    data class Unmatched(val reason: String) : CaptureOutcome
}

class CapturePipeline(
    private val db: AutoLedgerDatabase,
    private val prefs: AppPrefs,
    private val parsers: List<PlatformParser> = listOf(WeChatParser(), AlipayParser(), UnionPayParser()),
    private val dedupWindowMillis: Long = 90_000L,
    private val onTransactionRecorded: ((TransactionEntity, String, String) -> Unit)? = null,
) {
    private val mutex = Mutex()

    suspend fun process(event: RawCaptureEvent): CaptureOutcome = mutex.withLock {
        LedgerSeedData.ensureSeeded(db)
        val settings = prefs.settings.value
        val forceLogSnapshot = prefs.consumeCaptureNextRawSnapshot()

        if (!settings.autoRecordEnabled && !forceLogSnapshot) {
            return CaptureOutcome.Unmatched("自动记账已关闭")
        }

        val parser = parsers.firstOrNull { it.platform == event.platform }
            ?: return CaptureOutcome.Unmatched("不支持的平台")

        val parsedList = parser.parseAll(event)
        if (parsedList.isEmpty()) {
            if (forceLogSnapshot) {
                recordLog(event, "手动抓取快照（未匹配交易规则）", null)
            }
            return CaptureOutcome.Unmatched("非交易页面或字段不完整")
        }

        if (!settings.autoRecordEnabled) {
            val first = parsedList.first()
            recordLog(event, "仅抓包模式：解析到 ${first.merchant} ${first.amountCents}分", null)
            return CaptureOutcome.Unmatched("自动记账已关闭（已保存调试日志）")
        }

        var primaryOutcome: CaptureOutcome = CaptureOutcome.Unmatched("无变更")
        for ((index, parsed) in parsedList.withIndex()) {
            val outcome = processSingleParsed(event, parsed, settings.debugCaptureLogsEnabled, forceLogSnapshot && index == 0)
            if (index == 0 || outcome is CaptureOutcome.Inserted) {
                if (primaryOutcome !is CaptureOutcome.Inserted) {
                    primaryOutcome = outcome
                }
            }
        }
        return primaryOutcome
    }

    private suspend fun processSingleParsed(
        event: RawCaptureEvent,
        parsed: ParsedTransaction,
        debugLogsEnabled: Boolean,
        forceLogSnapshot: Boolean,
    ): CaptureOutcome {
        val txDao = db.transactionDao()
        val categories = db.categoryDao().getAll()
        val accounts = db.accountDao().getAll()
        val rules = db.merchantRuleDao().getAll()

        val dedupKey = if (!parsed.externalOrderId.isNullOrBlank()) {
            "${parsed.platform.name}|ORDER|${parsed.type.name}|${parsed.amountCents}|${parsed.externalOrderId}"
        } else {
            buildDedupKey(parsed.platform, parsed.type.name, parsed.amountCents)
        }

        val orderMatch = if (!parsed.externalOrderId.isNullOrBlank()) {
            txDao.findByDedupKey(dedupKey)
        } else {
            null
        }
        val candidates = if (orderMatch != null) {
            listOf(orderMatch)
        } else {
            txDao.findRecentCandidates(
                amountCents = parsed.amountCents,
                platform = parsed.platform,
                type = parsed.type,
                minTimestamp = parsed.timestampMillis - dedupWindowMillis,
                maxTimestamp = parsed.timestampMillis + dedupWindowMillis,
            )
        }

        val existing = candidates.firstOrNull()
        if (existing != null) {
            val improvedMerchant = pickRicherMerchant(existing.merchant, parsed.merchant, parsed.platform)
            val improvedMethod = pickRicherPaymentMethod(existing.rawPaymentMethod, parsed.rawPaymentMethod)
            val channelMerged = if (existing.channel != parsed.channel) CaptureChannel.BOTH else existing.channel

            val hasEnrichment = improvedMerchant != existing.merchant ||
                improvedMethod != existing.rawPaymentMethod ||
                channelMerged != existing.channel

            if (!hasEnrichment) {
                if (debugLogsEnabled || forceLogSnapshot) {
                    recordLog(event, "去重忽略（重复捕获 #${existing.id}）", existing.id)
                }
                return CaptureOutcome.DuplicateIgnored(existing.id)
            }

            var updatedAccountId = existing.accountId
            if (improvedMethod != existing.rawPaymentMethod && improvedMethod.isNotBlank()) {
                updatedAccountId = resolveAccountId(improvedMethod, parsed.platform, accounts)
            }

            var updatedCategoryId = existing.categoryId
            var updatedRule = existing.matchedRule
            if (improvedMerchant != existing.merchant) {
                val reclass = TransactionClassifier.classify(improvedMerchant, parsed.rawSummary, parsed.type, categories, rules)
                updatedCategoryId = reclass.categoryId
                updatedRule = reclass.matchedRuleDesc
            }

            val updated = existing.copy(
                merchant = improvedMerchant,
                rawPaymentMethod = improvedMethod,
                accountId = updatedAccountId,
                categoryId = updatedCategoryId,
                matchedRule = updatedRule,
                channel = channelMerged,
            )
            txDao.update(updated)
            if (debugLogsEnabled || forceLogSnapshot) {
                recordLog(event, "双通道增量合并到账单 #${updated.id}", updated.id)
            }
            return CaptureOutcome.Merged(updated)
        }

        val classification = TransactionClassifier.classify(
            merchant = parsed.merchant,
            summary = parsed.rawSummary,
            type = parsed.type,
            categories = categories,
            rules = rules,
        )
        classification.matchedRuleId?.let { db.merchantRuleDao().incrementHit(it) }

        val accountId = resolveAccountId(parsed.rawPaymentMethod, parsed.platform, accounts)
        val accountName = db.accountDao().getById(accountId)?.name ?: parsed.platform.label
        val categoryName = categories.firstOrNull { it.id == classification.categoryId }?.name ?: "未分类"

        val entity = TransactionEntity(
            amountCents = parsed.amountCents,
            type = parsed.type,
            categoryId = classification.categoryId,
            accountId = accountId,
            merchant = parsed.merchant,
            rawPaymentMethod = parsed.rawPaymentMethod,
            platform = parsed.platform,
            channel = parsed.channel,
            dedupKey = dedupKey,
            timestampMillis = parsed.timestampMillis,
            matchedRule = classification.matchedRuleDesc,
        )
        val insertedId = txDao.insert(entity)
        val saved = entity.copy(id = insertedId)

        if (debugLogsEnabled || forceLogSnapshot) {
            recordLog(event, "自动入账 #$insertedId ($categoryName / $accountName)", insertedId)
        }

        if (prefs.settings.value.notifyOnAutoRecord) {
            onTransactionRecorded?.invoke(saved, categoryName, accountName)
        }

        return CaptureOutcome.Inserted(saved, categoryName, accountName)
    }

    private suspend fun resolveAccountId(
        rawMethod: String,
        platform: PaymentPlatform,
        existingAccounts: List<com.autoledger.app.data.db.AccountEntity>,
    ): Long = when (val match = AccountMatcher.match(rawMethod, platform, existingAccounts)) {
        is AccountMatchResult.Existing -> match.account.id
        is AccountMatchResult.CreateNew -> db.accountDao().insert(match.suggestedAccount)
    }

    private suspend fun recordLog(event: RawCaptureEvent, outcome: String, linkedTxId: Long?) {
        val logDao = db.captureLogDao()
        logDao.insert(
            CaptureLogEntity(
                timestampMillis = event.timestampMillis,
                platform = event.platform,
                channel = event.channel,
                packageName = event.packageName,
                summary = event.notificationTitle.ifBlank { event.texts.take(3).joinToString(" | ") }.take(120),
                rawPayload = event.toDebugPayload(),
                outcome = outcome,
                linkedTransactionId = linkedTxId,
            ),
        )
        logDao.trimOld()
    }

    companion object {
        fun buildDedupKey(platform: PaymentPlatform, typeName: String, amountCents: Long): String =
            "${platform.name}|$typeName|$amountCents"

        private val GENERIC_MERCHANTS = setOf(
            "微信商户", "微信收款", "微信退款", "微信内部转账",
            "支付宝商户", "支付宝收款", "支付宝退款", "支付宝内部转账",
            "云闪付商户", "云闪付入账", "云闪付退款", "云闪付还款/转账",
            "收钱码收款", "收钱码付款", "二维码收款", "扫码付款", "个人收款",
        )

        fun pickRicherMerchant(existing: String, incoming: String, platform: PaymentPlatform): String {
            if (incoming.isBlank() || incoming in GENERIC_MERCHANTS) return existing
            if (existing.isBlank() || existing in GENERIC_MERCHANTS) return incoming
            return if (incoming.length > existing.length) incoming else existing
        }

        fun pickRicherPaymentMethod(existing: String, incoming: String): String {
            if (incoming.isBlank()) return existing
            if (existing.isBlank()) return incoming
            val incomingHasLast4 = ParserCommon.CARD_LAST4_REGEX.containsMatchIn(incoming)
            val existingHasLast4 = ParserCommon.CARD_LAST4_REGEX.containsMatchIn(existing)
            return when {
                incomingHasLast4 && !existingHasLast4 -> incoming
                !incomingHasLast4 && existingHasLast4 -> existing
                incoming.length > existing.length -> incoming
                else -> existing
            }
        }
    }
}
