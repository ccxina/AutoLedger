package com.autoledger.app.data

import androidx.room.withTransaction
import com.autoledger.app.data.backup.BackupManager
import com.autoledger.app.data.db.AccountEntity
import com.autoledger.app.data.db.AutoLedgerDatabase
import com.autoledger.app.data.db.CaptureLogEntity
import com.autoledger.app.data.db.CategoryEntity
import com.autoledger.app.data.db.LedgerSeedData
import com.autoledger.app.data.db.MerchantRuleEntity
import com.autoledger.app.data.db.TransactionEntity
import com.autoledger.app.data.model.CaptureChannel
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.data.model.RuleMatchType
import com.autoledger.app.data.model.TransactionType
import kotlinx.coroutines.flow.Flow

class LedgerRepository(
    private val db: AutoLedgerDatabase,
    private val backupManager: BackupManager,
    private val onTransactionDeleted: ((Long) -> Unit)? = null,
) {
    val transactions: Flow<List<TransactionEntity>> = db.transactionDao().observeAll()
    val categories: Flow<List<CategoryEntity>> = db.categoryDao().observeAll()
    val accounts: Flow<List<AccountEntity>> = db.accountDao().observeAll()
    val merchantRules: Flow<List<MerchantRuleEntity>> = db.merchantRuleDao().observeAll()
    val captureLogs: Flow<List<CaptureLogEntity>> = db.captureLogDao().observeRecent()

    suspend fun ensureSeeded() {
        LedgerSeedData.ensureSeeded(db)
    }

    suspend fun getTransactionById(id: Long): TransactionEntity? = db.transactionDao().getById(id)

    suspend fun saveTransaction(
        tx: TransactionEntity,
        learnMerchantMemory: Boolean = true,
    ): Long {
        val id = if (tx.id == 0L) {
            db.transactionDao().insert(tx)
        } else {
            db.transactionDao().update(tx)
            tx.id
        }

        if (learnMerchantMemory && tx.type.countsInTotals) {
            val merchant = tx.merchant.trim()
            if (merchant.length >= 2 && merchant !in IGNORED_MERCHANTS_FOR_MEMORY) {
                val existingRule = db.merchantRuleDao().findByPattern(merchant, RuleMatchType.MERCHANT_EXACT)
                db.merchantRuleDao().insert(
                    MerchantRuleEntity(
                        id = existingRule?.id ?: 0,
                        pattern = merchant,
                        matchType = RuleMatchType.MERCHANT_EXACT,
                        categoryId = tx.categoryId,
                        transactionType = tx.type,
                        priority = 100,
                        hitCount = (existingRule?.hitCount ?: 0) + 1,
                        updatedAtMillis = System.currentTimeMillis(),
                    ),
                )
            }
        }
        return id
    }

    suspend fun deleteTransaction(id: Long) {
        db.transactionDao().deleteById(id)
        onTransactionDeleted?.invoke(id)
    }

    suspend fun restoreTransaction(tx: TransactionEntity): Long {
        return db.transactionDao().insert(tx)
    }

    suspend fun addCategory(
        name: String,
        type: TransactionType,
        iconKey: String,
        colorHex: Long,
    ): Long? {
        val cleaned = name.trim()
        if (cleaned.isEmpty()) return null
        val existing = db.categoryDao().findByNameAndType(cleaned, type)
        if (existing != null) return existing.id
        val sortOrder = when (type) {
            TransactionType.EXPENSE -> 50
            TransactionType.INCOME -> 150
            TransactionType.TRANSFER -> 250
            TransactionType.REFUND -> 350
        }
        return db.categoryDao().insert(
            CategoryEntity(
                name = cleaned,
                type = type,
                iconKey = iconKey,
                colorHex = colorHex,
                sortOrder = sortOrder,
                isSystem = false,
            ),
        )
    }

    suspend fun deleteCustomCategory(id: Long): Boolean {
        val target = db.categoryDao().getById(id) ?: return false
        if (target.isSystem) return false
        val all = db.categoryDao().getAll()
        val fallbackName = if (target.type == TransactionType.INCOME) "其他收入" else "其他支出"
        val fallback = all.firstOrNull { it.type == target.type && it.name == fallbackName && it.id != id }
            ?: all.firstOrNull { it.type == target.type && it.id != id }
            ?: return false
        db.withTransaction {
            db.transactionDao().reassignCategory(id, fallback.id)
            db.merchantRuleDao().reassignCategory(id, fallback.id)
            db.categoryDao().deleteCustom(id)
        }
        return true
    }

    suspend fun addRule(
        pattern: String,
        matchType: RuleMatchType,
        categoryId: Long,
        transactionType: TransactionType,
    ) {
        val cleaned = pattern.trim()
        if (cleaned.isEmpty()) return
        val existing = db.merchantRuleDao().findByPattern(cleaned, matchType)
        db.merchantRuleDao().insert(
            MerchantRuleEntity(
                id = existing?.id ?: 0,
                pattern = cleaned,
                matchType = matchType,
                categoryId = categoryId,
                transactionType = transactionType,
                priority = if (matchType == RuleMatchType.MERCHANT_EXACT) 100 else 20,
                hitCount = existing?.hitCount ?: 0,
                updatedAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteRule(id: Long) {
        db.merchantRuleDao().deleteById(id)
    }

    suspend fun addAccount(name: String, platform: PaymentPlatform, cardLast4: String? = null, aliases: String = "") {
        val cleaned = name.trim()
        if (cleaned.isEmpty()) return
        db.accountDao().insert(
            AccountEntity(
                name = cleaned,
                platform = platform,
                cardLast4 = cardLast4?.trim()?.takeIf { it.length == 4 },
                aliases = aliases.trim(),
                sortOrder = 50,
                isSystem = false,
            ),
        )
    }

    suspend fun updateAccount(account: AccountEntity) {
        db.accountDao().update(account)
    }

    suspend fun deleteCustomAccount(id: Long) {
        db.accountDao().deleteCustom(id)
    }

    suspend fun clearCaptureLogs() {
        db.captureLogDao().clearAll()
    }

    suspend fun exportCsv(): String = backupManager.exportCsv()

    suspend fun exportJson(): String = backupManager.exportJson()

    suspend fun importJson(content: String): Int = backupManager.importJson(content)

    companion object {
        private val IGNORED_MERCHANTS_FOR_MEMORY = setOf(
            "微信商户", "微信收款", "微信退款", "微信内部转账",
            "支付宝商户", "支付宝收款", "支付宝退款", "支付宝内部转账",
            "云闪付商户", "云闪付入账", "云闪付退款", "云闪付还款/转账",
            "手动记账", "未知商户",
        )
    }
}
