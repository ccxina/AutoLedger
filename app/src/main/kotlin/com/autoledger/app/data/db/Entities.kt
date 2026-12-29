package com.autoledger.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.autoledger.app.data.model.CaptureChannel
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.data.model.RuleMatchType
import com.autoledger.app.data.model.TransactionType
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: TransactionType,
    val iconKey: String,
    val colorHex: Long,
    val sortOrder: Int = 0,
    val isSystem: Boolean = false,
)

@Serializable
@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val platform: PaymentPlatform,
    val cardLast4: String? = null,
    val aliases: String = "",
    val sortOrder: Int = 0,
    val isSystem: Boolean = false,
)

@Serializable
@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["timestampMillis"]),
        Index(value = ["dedupKey"]),
        Index(value = ["categoryId"]),
        Index(value = ["accountId"]),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountCents: Long,
    val type: TransactionType,
    val categoryId: Long,
    val accountId: Long,
    val merchant: String,
    val rawPaymentMethod: String = "",
    val platform: PaymentPlatform,
    val channel: CaptureChannel,
    val dedupKey: String = "",
    val timestampMillis: Long,
    val note: String = "",
    val matchedRule: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(
    tableName = "merchant_rules",
    indices = [Index(value = ["pattern", "matchType"], unique = true)],
)
data class MerchantRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pattern: String,
    val matchType: RuleMatchType,
    val categoryId: Long,
    val transactionType: TransactionType = TransactionType.EXPENSE,
    val priority: Int = 10,
    val hitCount: Int = 0,
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(
    tableName = "capture_logs",
    indices = [Index(value = ["timestampMillis"])],
)
data class CaptureLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMillis: Long,
    val platform: PaymentPlatform,
    val channel: CaptureChannel,
    val packageName: String,
    val summary: String,
    val rawPayload: String,
    val outcome: String,
    val linkedTransactionId: Long? = null,
)
