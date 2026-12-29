package com.autoledger.app.engine

import com.autoledger.app.data.db.AccountEntity
import com.autoledger.app.data.db.CategoryEntity
import com.autoledger.app.data.db.MerchantRuleEntity
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.data.model.RuleMatchType
import com.autoledger.app.data.model.TransactionType

data class ClassificationResult(
    val categoryId: Long,
    val matchedRuleId: Long? = null,
    val matchedRuleDesc: String = "",
)

object TransactionClassifier {
    fun classify(
        merchant: String,
        summary: String,
        type: TransactionType,
        categories: List<CategoryEntity>,
        rules: List<MerchantRuleEntity>,
    ): ClassificationResult {
        if (type == TransactionType.TRANSFER) {
            val combined = "$merchant $summary"
            val repayCat = if (listOf("还款", "花呗", "信用卡").any { combined.contains(it) }) {
                categories.firstOrNull { it.type == TransactionType.TRANSFER && it.name.contains("还款") }
            } else {
                null
            }
            val transferCat = repayCat
                ?: categories.firstOrNull { it.type == TransactionType.TRANSFER }
                ?: categories.first()
            return ClassificationResult(transferCat.id, matchedRuleDesc = "转账默认规则")
        }

        if (type == TransactionType.REFUND) {
            val refundCat = categories.firstOrNull { it.type == TransactionType.REFUND }
                ?: categories.first()
            return ClassificationResult(refundCat.id, matchedRuleDesc = "退款默认规则")
        }

        val normalizedMerchant = merchant.trim().lowercase()
        val combinedText = "$merchant $summary".lowercase()
        val validCategoryIds = categories.filter { it.type == type }.map { it.id }.toSet()

        // 1. Exact merchant memory rules (highest priority)
        val exactMatch = rules
            .filter { it.matchType == RuleMatchType.MERCHANT_EXACT && it.categoryId in validCategoryIds }
            .sortedByDescending { it.priority }
            .firstOrNull { rule ->
                val p = rule.pattern.trim().lowercase()
                p.isNotEmpty() && (normalizedMerchant == p || normalizedMerchant.contains(p))
            }
        if (exactMatch != null) {
            return ClassificationResult(
                categoryId = exactMatch.categoryId,
                matchedRuleId = exactMatch.id,
                matchedRuleDesc = "商户记忆: ${exactMatch.pattern}",
            )
        }

        // 2. Keyword rules (prioritize higher priority, then longer more specific keywords)
        val keywordMatch = rules
            .filter { it.matchType == RuleMatchType.KEYWORD && it.categoryId in validCategoryIds }
            .sortedWith(compareByDescending<MerchantRuleEntity> { it.priority }.thenByDescending { it.pattern.length })
            .firstOrNull { rule ->
                val p = rule.pattern.trim().lowercase()
                p.isNotEmpty() && combinedText.contains(p)
            }
        if (keywordMatch != null) {
            return ClassificationResult(
                categoryId = keywordMatch.categoryId,
                matchedRuleId = keywordMatch.id,
                matchedRuleDesc = "关键词: ${keywordMatch.pattern}",
            )
        }

        // 3. Fallback category
        val fallbackName = if (type == TransactionType.INCOME) "其他收入" else "其他支出"
        val fallback = categories.firstOrNull { it.type == type && it.name == fallbackName }
            ?: categories.firstOrNull { it.type == type }
            ?: categories.first()
        return ClassificationResult(fallback.id, matchedRuleDesc = "默认分类")
    }
}

sealed interface AccountMatchResult {
    data class Existing(val account: AccountEntity) : AccountMatchResult
    data class CreateNew(val suggestedAccount: AccountEntity) : AccountMatchResult
}

object AccountMatcher {
    private val BANK_SHORT_NAMES = listOf(
        "招商银行", "工商银行", "建设银行", "农业银行", "中国银行", "交通银行",
        "邮储银行", "邮政储蓄银行", "浦发银行", "中信银行", "光大银行", "平安银行",
        "民生银行", "兴业银行", "广发银行", "华夏银行", "北京银行", "上海银行",
        "宁波银行", "南京银行", "杭州银行", "江苏银行", "浙商银行", "微众银行", "网商银行",
    )

    fun match(
        rawPaymentMethod: String,
        platform: PaymentPlatform,
        accounts: List<AccountEntity>,
    ): AccountMatchResult {
        val raw = rawPaymentMethod.trim()
        val last4 = ParserCommon.CARD_LAST4_REGEX.find(raw)?.groupValues?.getOrNull(1)

        // 1. When a specific bank card last-4 is present, NEVER fall back to another card with a different last-4
        if (last4 != null) {
            accounts.firstOrNull { it.cardLast4 == last4 }?.let {
                return AccountMatchResult.Existing(it)
            }
            // Fallback for manually created accounts where user put last-4 in the name without filling cardLast4
            accounts.firstOrNull { it.cardLast4 == null && it.name.contains(last4) }?.let {
                return AccountMatchResult.Existing(it)
            }
            val bankName = BANK_SHORT_NAMES.firstOrNull { raw.contains(it) }
                ?: Regex("""([\u4e00-\u9fa5]{2,6}银行)""").find(raw)?.value
                ?: "银行卡"
            val cleanName = "$bankName($last4)"
            return AccountMatchResult.CreateNew(
                AccountEntity(
                    name = cleanName,
                    platform = platform,
                    cardLast4 = last4,
                    aliases = "$last4,尾号$last4",
                    sortOrder = 20,
                    isSystem = false,
                ),
            )
        }

        // 2. Match by exact name or aliases when no card last-4 is present
        if (raw.isNotEmpty()) {
            val lower = raw.lowercase()
            accounts.firstOrNull { acc ->
                lower.contains(acc.name.lowercase()) ||
                    acc.aliases.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }.any { lower.contains(it) }
            }?.let { return AccountMatchResult.Existing(it) }
        }

        // 3. Platform default account
        val defaultName = when (platform) {
            PaymentPlatform.WECHAT -> "微信零钱"
            PaymentPlatform.ALIPAY -> "支付宝余额"
            PaymentPlatform.UNIONPAY -> "云闪付默认卡"
            PaymentPlatform.MANUAL -> "其他账户"
        }
        val fallback = accounts.firstOrNull { it.name == defaultName }
            ?: accounts.firstOrNull { it.platform == platform }
            ?: accounts.first()
        return AccountMatchResult.Existing(fallback)
    }

    internal fun stripGenericBankAliases(aliases: String): String =
        aliases.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() && it !in BANK_SHORT_NAMES && it != "银行卡" }
            .joinToString(",")
}
