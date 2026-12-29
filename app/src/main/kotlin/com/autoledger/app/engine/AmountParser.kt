package com.autoledger.app.engine

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDateTime
import java.time.ZoneId

data class SignedAmount(
    val cents: Long,
    val sign: Int, // -1 negative/expense, +1 positive/income, 0 unsigned
)

object AmountParser {
    private val SIGNED_CURRENCY_REGEX = Regex("""([+\-])?\s*[¥￥]\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]{1,8}(?:\.[0-9]{1,2})?)""")
    private val CONTEXT_AMOUNT_REGEX = Regex(
        """(?:人民币|RMB|CNY|金额[:：]?|实付|支付|付款|消费|支出|收入|收款|到账|入账|扣款|扣费|退款|转账|还款|提现|转入|转出)\s*([+\-])?\s*[¥￥]?\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]{1,8}(?:\.[0-9]{1,2})?)\s*元?""",
    )
    private val YUAN_SUFFIX_REGEX = Regex("""(?<![0-9])([+\-])?\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]{1,7}(?:\.[0-9]{1,2})?)\s*元""")
    private val STANDALONE_DECIMAL_REGEX = Regex("""^([+\-])?\s*[¥￥]?\s*([0-9]{1,3}(?:,[0-9]{3})*\.[0-9]{2}|[0-9]{1,7}\.[0-9]{2})$""")

    private const val MAX_REASONABLE_CENTS = 50_000_000_00L // 50,000,000.00 yuan

    fun extractSignedAmount(texts: List<String>, allowStandaloneDecimal: Boolean = true): SignedAmount? {
        val normalizedTexts = texts.map { normalizeOcrMoney(it) }
        if (allowStandaloneDecimal) {
            // 1. Prefer explicit signed standalone headline amounts (e.g. "-2.00", "-¥29.89", "+0.87")
            // so inline refund/discount snippets like "已退款¥0.87" never override the main bill amount.
            for (raw in normalizedTexts) {
                val s = raw.trim()
                if (s.isEmpty()) continue
                STANDALONE_DECIMAL_REGEX.find(s)?.let { m ->
                    val signStr = m.groupValues.getOrNull(1)
                    if (signStr == "-" || signStr == "+") {
                        val num = m.groupValues.getOrNull(2) ?: return@let
                        toCents(num)?.let { cents ->
                            return SignedAmount(cents, parseSign(signStr))
                        }
                    }
                }
            }
        }
        for (raw in normalizedTexts) {
            val s = raw.trim()
            if (s.isEmpty()) continue
            SIGNED_CURRENCY_REGEX.find(s)?.let { m ->
                val num = m.groupValues.getOrNull(2) ?: return@let
                toCents(num)?.let { cents ->
                    return SignedAmount(cents, parseSign(m.groupValues.getOrNull(1)))
                }
            }
        }
        for (raw in normalizedTexts) {
            val s = raw.trim()
            if (s.isEmpty()) continue
            CONTEXT_AMOUNT_REGEX.find(s)?.let { m ->
                val num = m.groupValues.getOrNull(2) ?: return@let
                toCents(num)?.let { cents ->
                    return SignedAmount(cents, parseSign(m.groupValues.getOrNull(1)))
                }
            }
        }
        for (raw in normalizedTexts) {
            val s = raw.trim()
            if (s.isEmpty()) continue
            YUAN_SUFFIX_REGEX.find(s)?.let { m ->
                val num = m.groupValues.getOrNull(2) ?: return@let
                toCents(num)?.let { cents ->
                    return SignedAmount(cents, parseSign(m.groupValues.getOrNull(1)))
                }
            }
        }
        if (allowStandaloneDecimal) {
            for (raw in normalizedTexts) {
                val s = raw.trim()
                if (s.isEmpty()) continue
                STANDALONE_DECIMAL_REGEX.find(s)?.let { m ->
                    val num = m.groupValues.getOrNull(2) ?: return@let
                    toCents(num)?.let { cents ->
                        return SignedAmount(cents, parseSign(m.groupValues.getOrNull(1)))
                    }
                }
            }
        }
        return null
    }

    /**
     * Fixes common OCR glyph confusions in money strings such as "已退款¥O.87>" -> "已退款¥0.87>".
     */
    internal fun normalizeOcrMoney(input: String): String = input
        .replace(Regex("""([¥￥+\-\s(（]|款)[Oo〇](\.\d{1,2})"""), "$10$2")
        .replace(Regex("""^([+\-])?[Oo〇](\.\d{1,2})$"""), "$10$2")
        .replace(Regex("""(\d)[Oo〇](\.\d{1,2})"""), "$10$2")
        .replace(Regex("""(\d\.)[Oo〇](\d)"""), "$10$2")
        .replace(Regex("""(\d\.\d)[Oo〇](?!\w)"""), "$10")

    fun extractAmountCents(texts: List<String>, allowStandaloneDecimal: Boolean = true): Long? =
        extractSignedAmount(texts, allowStandaloneDecimal)?.cents

    fun extractAmountFromSingleText(text: String): Long? =
        extractSignedAmount(listOf(text), allowStandaloneDecimal = true)?.cents

    fun countStandaloneAmounts(texts: List<String>): Int =
        texts.count { isStandaloneAmount(it) }

    fun isStandaloneAmount(text: String): Boolean {
        val s = text.trim()
        return STANDALONE_DECIMAL_REGEX.matches(s) ||
            Regex("""^[+\-]?\s*[¥￥]\s*[0-9,]+(?:\.[0-9]{1,2})?$""").matches(s)
    }

    private fun parseSign(s: String?): Int = when (s) {
        "-" -> -1
        "+" -> 1
        else -> 0
    }

    private fun toCents(numberText: String): Long? {
        val normalized = numberText.replace(",", "")
        val bd = normalized.toBigDecimalOrNull() ?: return null
        if (bd <= BigDecimal.ZERO) return null
        val cents = bd.movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()
        return if (cents in 1..MAX_REASONABLE_CENTS) cents else null
    }
}

object ParserCommon {
    val PRIVACY_GUARD_KEYWORDS = listOf(
        "请输入支付密码",
        "输入支付密码",
        "验证支付密码",
        "请输入密码",
        "安全键盘",
        "指纹支付",
        "验证指纹",
        "面容支付",
        "刷脸验证",
    )

    val BANK_PAYMENT_REGEX = Regex(
        """((?:中国)?(?:工商|农业|中国|建设|交通|招商|邮储|邮政储蓄|浦发|中信|光大|平安|民生|兴业|广发|华夏|北京|上海|宁波|南京|杭州|江苏|浙商|渤海|恒丰|微众|网商|汇丰|花旗)银行(?:银联)?(?:储蓄卡|信用卡|借记卡|贷记卡)?(?:\s*[\(（\[]\d{4}[\)）\]]|\s*尾号\d{4})?)""",
    )

    val CARD_LAST4_REGEX = Regex("""(?:尾号\s*|[\(（\[]\s*|\*{2,4}\s*)(\d{4})[\)）\]]?""")

    private val DATETIME_REGEX = Regex(
        """(20\d{2})\s*[-/年]\s*(\d{1,2})\s*[-/月]\s*(\d{1,2})\s*日?\s*(\d{1,2})\s*[:：]\s*(\d{2})(?:\s*[:：]\s*(\d{2}))?""",
    )

    private val ORDER_ID_REGEX = Regex("""^[A-Za-z0-9]{14,48}$""")

    fun extractBankPaymentMethod(text: String): String? {
        val bankMatch = BANK_PAYMENT_REGEX.find(text)?.value
        val last4 = CARD_LAST4_REGEX.find(text)?.groupValues?.getOrNull(1)
        if (bankMatch != null) {
            return if (last4 != null && !bankMatch.contains(last4)) {
                "$bankMatch($last4)"
            } else {
                bankMatch
            }
        }
        // Only treat 4 digits as a bank card suffix when explicit card/bank context is present
        // (avoids turning store numbers like "兰州牛肉面(4633)" into "银行卡(4633)")
        val hasCardContext = listOf("银行", "储蓄卡", "信用卡", "借记卡", "尾号", "****", "银联").any { text.contains(it) }
        return if (last4 != null && hasCardContext) "银行卡($last4)" else null
    }

    fun extractDateTimeMillis(text: String): Long? {
        val m = DATETIME_REGEX.find(text) ?: return null
        return runCatching {
            val dt = LocalDateTime.of(
                m.groupValues[1].toInt(),
                m.groupValues[2].toInt(),
                m.groupValues[3].toInt(),
                m.groupValues[4].toInt(),
                m.groupValues[5].toInt(),
                m.groupValues.getOrNull(6)?.takeIf { it.isNotEmpty() }?.toInt() ?: 0,
            )
            dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.getOrNull()
    }

    fun extractTimestampMillis(
        texts: List<String>,
        fallbackMillis: Long,
        preferredLabels: List<String> = listOf("支付时间", "订单时间", "转账时间", "收款时间", "交易时间", "创建时间", "退款时间", "到账时间", "扣款时间"),
    ): Long {
        val labeled = findValueAfterLabel(texts, preferredLabels)
        val candidates = listOfNotNull(labeled) + texts
        for (s in candidates) {
            extractDateTimeMillis(s)?.let { return it }
        }
        return fallbackMillis
    }

    fun extractOrderId(texts: List<String>): String? {
        val raw = findValueAfterLabel(texts, listOf("交易单号", "订单编号", "转账单号", "订单号", "商户订单号", "商户单号", "流水号"))
            ?.replace(" ", "")
            ?.trim()
            ?: return null
        return if (ORDER_ID_REGEX.matches(raw)) raw else null
    }

    fun containsPrivacyGuard(texts: List<String>): Boolean =
        texts.any { t -> PRIVACY_GUARD_KEYWORDS.any { guard -> t.contains(guard) } }

    fun findValueAfterLabel(texts: List<String>, labels: List<String>): String? {
        for (label in labels) {
            for (i in texts.indices) {
                val current = texts[i].trim().trimStart('|', '｜', '•', '·', ' ')
                if (current == label || current == "$label:" || current == "$label：") {
                    val next = texts.getOrNull(i + 1)?.trim()?.trimStart('|', '｜', ' ')
                    if (!next.isNullOrBlank() && next !in labels) return next
                }
                if (current.startsWith("$label:") || current.startsWith("$label：")) {
                    val value = current.substringAfter(":").substringAfter("：").trim()
                    if (value.isNotBlank()) return value
                }
            }
        }
        return null
    }

    fun cleanMerchant(raw: String?, fallback: String): String {
        val cleaned = raw
            ?.trim()
            ?.replace(Regex("""-(?:美团App|美团外卖|饿了么|支付宝|微信支付)?-?\d{12,}$"""), "")
            ?.replace(Regex("""-\d{12,}$"""), "")
            ?.removePrefix("向")
            ?.removePrefix("在")
            ?.removePrefix("扫二维码付款-给")
            ?.removePrefix("扫二维码付款-")
            ?.removePrefix("收款方：")
            ?.removePrefix("收款方:")
            ?.removePrefix("商户：")
            ?.removePrefix("商户:")
            ?.removeSuffix("付款")
            ?.removeSuffix("消费")
            ?.trim()
            .orEmpty()
        return if (cleaned.isNotEmpty()) cleaned.take(48) else fallback
    }
}
