package com.autoledger.app.data.backup

import androidx.room.withTransaction
import com.autoledger.app.data.db.AccountEntity
import com.autoledger.app.data.db.AutoLedgerDatabase
import com.autoledger.app.data.db.CategoryEntity
import com.autoledger.app.data.db.MerchantRuleEntity
import com.autoledger.app.data.db.TransactionEntity
import com.autoledger.app.data.model.MoneyFormat
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Serializable
data class AutoLedgerBackup(
    val schemaVersion: Int = 1,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val categories: List<CategoryEntity>,
    val accounts: List<AccountEntity>,
    val transactions: List<TransactionEntity>,
    val merchantRules: List<MerchantRuleEntity>,
)

class BackupManager(private val db: AutoLedgerDatabase) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportJson(): String {
        val backup = AutoLedgerBackup(
            categories = db.categoryDao().getAll(),
            accounts = db.accountDao().getAll(),
            transactions = db.transactionDao().getAll(),
            merchantRules = db.merchantRuleDao().getAll(),
        )
        return json.encodeToString(backup)
    }

    suspend fun importJson(content: String): Int {
        val backup = json.decodeFromString<AutoLedgerBackup>(content)
        db.withTransaction {
            db.transactionDao().deleteAll()
            db.merchantRuleDao().deleteAll()
            db.accountDao().deleteAll()
            db.categoryDao().deleteAll()

            if (backup.categories.isNotEmpty()) db.categoryDao().insertAll(backup.categories)
            if (backup.accounts.isNotEmpty()) db.accountDao().insertAll(backup.accounts)
            if (backup.merchantRules.isNotEmpty()) db.merchantRuleDao().insertAllIgnore(backup.merchantRules)
            if (backup.transactions.isNotEmpty()) db.transactionDao().insertAll(backup.transactions)
        }
        return backup.transactions.size
    }

    suspend fun exportCsv(): String {
        val categories = db.categoryDao().getAll().associateBy { it.id }
        val accounts = db.accountDao().getAll().associateBy { it.id }
        val transactions = db.transactionDao().getAll()
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

        val sb = StringBuilder()
        // UTF-8 BOM for clean Chinese display in Excel
        sb.append('\uFEFF')
        sb.appendLine("时间,收支类型,金额(元),分类,账户,商户,来源平台,采集渠道,原始支付方式,备注")
        for (tx in transactions) {
            val cols = listOf(
                sdf.format(Date(tx.timestampMillis)),
                tx.type.label,
                MoneyFormat.formatYuan(tx.amountCents),
                categories[tx.categoryId]?.name ?: "未分类",
                accounts[tx.accountId]?.name ?: "未知账户",
                tx.merchant,
                tx.platform.label,
                tx.channel.label,
                tx.rawPaymentMethod,
                tx.note,
            )
            sb.appendLine(cols.joinToString(",") { escapeCsv(it) })
        }
        return sb.toString()
    }

    private fun escapeCsv(value: String): String {
        val cleaned = value.replace("\r", " ").replace("\n", " ")
        return if (cleaned.contains(',') || cleaned.contains('"')) {
            "\"${cleaned.replace("\"", "\"\"")}\""
        } else {
            cleaned
        }
    }
}
