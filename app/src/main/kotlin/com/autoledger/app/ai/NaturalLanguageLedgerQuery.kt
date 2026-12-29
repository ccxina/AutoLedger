package com.autoledger.app.ai

import com.autoledger.app.data.db.AccountEntity
import com.autoledger.app.data.db.CategoryEntity
import com.autoledger.app.data.db.TransactionEntity
import com.autoledger.app.data.model.MoneyFormat
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.data.model.TransactionType
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

data class LedgerQueryAnswer(
    val question: String,
    val scopeDescription: String,
    val exactSummary: String,
    val totalCents: Long,
    val matchedCount: Int,
    val matchedTransactions: List<TransactionEntity>,
    val structuredFactsForSlm: String,
)

object NaturalLanguageLedgerQuery {

    private val CATEGORY_SYNONYMS = mapOf(
        "餐饮美食" to listOf("餐饮", "吃饭", "饭", "外卖", "美食", "咖啡", "奶茶", "早餐", "午饭", "晚饭", "宵夜", "火锅", "拉面"),
        "交通出行" to listOf("交通", "打车", "滴滴", "地铁", "公交", "出行", "加油", "停车", "高速", "高铁", "火车", "通勤"),
        "购物消费" to listOf("购物", "网购", "买衣服", "京东", "淘宝", "天猫", "拼多多", "衣服", "鞋"),
        "生鲜日用" to listOf("生鲜", "买菜", "超市", "日用", "水果", "便利店", "盒马", "山姆"),
        "居家缴费" to listOf("居家", "水电", "电费", "水费", "燃气", "话费", "宽带", "房租", "物业", "缴费", "快递"),
        "休闲娱乐" to listOf("娱乐", "电影", "游戏", "会员", "视频", "音乐", "健身", "旅游"),
        "医疗健康" to listOf("医疗", "看病", "医院", "药", "体检", "健康"),
        "人情社交" to listOf("人情", "红包", "礼物", "请客", "礼金"),
        "学习办公" to listOf("学习", "书", "办公", "培训", "打印"),
        "旅行住宿" to listOf("旅行", "酒店", "机票", "住宿", "民宿"),
    )

    fun answer(
        question: String,
        allTransactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        accounts: List<AccountEntity>,
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): LedgerQueryAnswer {
        val q = question.trim()
        val catMap = categories.associateBy { it.id }
        val accMap = accounts.associateBy { it.id }

        // 1. Parse time range
        val (startMillis, endMillis, timeLabel) = parseTimeRange(q, today, zone)

        // 2. Parse transaction type filter
        val typeFilter: TransactionType? = when {
            q.contains("退款") -> TransactionType.REFUND
            q.contains("转账") || q.contains("还款") -> TransactionType.TRANSFER
            q.contains("收入") || q.contains("赚") || q.contains("进账") || q.contains("收款") -> TransactionType.INCOME
            q.contains("花") || q.contains("支出") || q.contains("消费") || q.contains("买") || q.contains("扣款") -> TransactionType.EXPENSE
            else -> TransactionType.EXPENSE
        }

        // 3. Parse platform filter
        val platformFilter: PaymentPlatform? = when {
            q.contains("微信") -> PaymentPlatform.WECHAT
            q.contains("支付宝") -> PaymentPlatform.ALIPAY
            q.contains("云闪付") -> PaymentPlatform.UNIONPAY
            else -> null
        }

        // 4. Parse category filter
        val matchedCategoryName = CATEGORY_SYNONYMS.entries.firstOrNull { (catName, syns) ->
            q.contains(catName) || syns.any { q.contains(it) }
        }?.key
        val matchedCategoryIds = if (matchedCategoryName != null) {
            categories.filter { it.name == matchedCategoryName }.map { it.id }.toSet()
        } else {
            emptySet()
        }

        // 5. Parse account / card filter (e.g. "招行", "2158", "花呗", "零钱")
        val matchedAccountIds = accounts.filter { acc ->
            q.contains(acc.name, ignoreCase = true) ||
                (acc.cardLast4 != null && q.contains(acc.cardLast4)) ||
                acc.aliases.split(",").map { it.trim() }.filter { it.length >= 2 }.any { q.contains(it, ignoreCase = true) }
        }.map { it.id }.toSet()

        // 6. Specific merchant keyword match against actual merchants in ledger
        val merchantTokens = allTransactions
            .map { it.merchant.trim() }
            .filter { it.length >= 2 }
            .distinct()
            .filter { m ->
                val shortKey = m.take(4)
                q.contains(m, ignoreCase = true) || (shortKey.length >= 2 && q.contains(shortKey, ignoreCase = true))
            }
        val extraSpecificKeywords = listOf("瑞幸", "星巴克", "美团", "饿了么", "滴滴", "京东", "淘宝", "拼多多", "麦当劳", "肯德基", "海底捞", "盒马", "山姆", "咖啡", "奶茶", "外卖", "充电", "打车", "地铁")
            .filter { q.contains(it, ignoreCase = true) }

        val inRange = allTransactions.filter { it.timestampMillis in startMillis..endMillis }

        // Special intent: recurring / anomalies
        if (q.contains("固定") || q.contains("订阅") || q.contains("周期") || q.contains("自动扣")) {
            val recurring = FinancialInsightEngine.detectRecurringPayments(allTransactions, catMap, zone)
            val totalEst = recurring.sumOf { it.estimatedAmountCents }
            val text = if (recurring.isEmpty()) {
                "暂未检测到明显的周期性固定扣款或订阅记录，随着账单积累会自动识别。"
            } else {
                "共识别到 ${recurring.size} 项周期性/订阅类扣款（预计合计约 ¥${MoneyFormat.formatYuan(totalEst)}）：\n" +
                    recurring.joinToString("\n") { "• ${it.merchant}：约 ¥${MoneyFormat.formatYuan(it.estimatedAmountCents)}（${it.cadenceLabel}，共 ${it.occurrences} 次）" }
            }
            return LedgerQueryAnswer(
                question = q,
                scopeDescription = "全历史周期扣款识别",
                exactSummary = text,
                totalCents = totalEst,
                matchedCount = recurring.size,
                matchedTransactions = emptyList(),
                structuredFactsForSlm = text,
            )
        }

        if (q.contains("异常") || q.contains("大额")) {
            val insight = FinancialInsightEngine.analyze(allTransactions, categories, YearMonth.from(today), yearlyMode = q.contains("今年") || q.contains("年"), zone = zone)
            val text = if (insight.anomalies.isEmpty()) {
                "${insight.periodLabel}未发现明显偏离日常水平的异常大额消费。"
            } else {
                "${insight.periodLabel}检测到 ${insight.anomalies.size} 笔偏高大额支出：\n" +
                    insight.anomalies.joinToString("\n") {
                        "• ${LedgerDateFormatter.shortTime(it.transaction.timestampMillis)} ${it.transaction.merchant} -¥${MoneyFormat.formatYuan(it.transaction.amountCents)}（${it.reason}）"
                    }
            }
            return LedgerQueryAnswer(
                question = q,
                scopeDescription = "${insight.periodLabel}异常大额分析",
                exactSummary = text,
                totalCents = insight.anomalies.sumOf { it.transaction.amountCents },
                matchedCount = insight.anomalies.size,
                matchedTransactions = insight.anomalies.map { it.transaction },
                structuredFactsForSlm = text,
            )
        }

        // Standard filtered query
        val filtered = inRange.filter { tx ->
            val typeOk = typeFilter == null || tx.type == typeFilter
            val platOk = platformFilter == null || tx.platform == platformFilter
            val accOk = matchedAccountIds.isEmpty() || tx.accountId in matchedAccountIds
            val catOrKeywordOk = when {
                merchantTokens.isNotEmpty() -> merchantTokens.any { tx.merchant.contains(it, ignoreCase = true) }
                extraSpecificKeywords.isNotEmpty() -> extraSpecificKeywords.any { kw ->
                    tx.merchant.contains(kw, ignoreCase = true) ||
                        tx.note.contains(kw, ignoreCase = true) ||
                        (catMap[tx.categoryId]?.name?.contains(kw, ignoreCase = true) == true)
                } || (matchedCategoryIds.isNotEmpty() && tx.categoryId in matchedCategoryIds)
                matchedCategoryIds.isNotEmpty() -> tx.categoryId in matchedCategoryIds
                else -> true
            }
            typeOk && platOk && accOk && catOrKeywordOk
        }.sortedByDescending { it.timestampMillis }

        val refundInScope = if (typeFilter == TransactionType.EXPENSE && matchedCategoryIds.isEmpty() && merchantTokens.isEmpty() && extraSpecificKeywords.isEmpty() && matchedAccountIds.isEmpty()) {
            inRange.filter { it.type == TransactionType.REFUND && (platformFilter == null || it.platform == platformFilter) }.sumOf { it.amountCents }
        } else {
            0L
        }

        val grossTotal = filtered.sumOf { it.amountCents }
        val netTotal = (grossTotal - refundInScope).coerceAtLeast(0L)

        val scopeParts = buildList {
            add(timeLabel)
            platformFilter?.let { add(it.label) }
            if (matchedAccountIds.isNotEmpty()) {
                add(accounts.filter { it.id in matchedAccountIds }.joinToString("/") { it.name })
            }
            if (merchantTokens.isNotEmpty()) add(merchantTokens.first())
            else if (extraSpecificKeywords.isNotEmpty()) add(extraSpecificKeywords.joinToString("/"))
            else matchedCategoryName?.let { add(it) }
            typeFilter?.let { add(it.label) }
        }
        val scopeDesc = scopeParts.joinToString(" · ")

        // Special rankings / max single
        val exactText = when {
            filtered.isEmpty() -> "$scopeDesc：暂无匹配记录（¥0.00）。"
            q.contains("最大") || q.contains("最贵") || q.contains("最高") -> {
                val maxTx = filtered.maxBy { it.amountCents }
                "$scopeDesc 中最大的一笔是 ${LedgerDateFormatter.shortTime(maxTx.timestampMillis)} 在「${maxTx.merchant}」的 ¥${MoneyFormat.formatYuan(maxTx.amountCents)}（${catMap[maxTx.categoryId]?.name ?: "其他"} · ${accMap[maxTx.accountId]?.name ?: maxTx.platform.label}）。"
            }
            q.contains("哪类") || q.contains("排行") || q.contains("最多") -> {
                val byCat = filtered.groupBy { catMap[it.categoryId]?.name ?: "其他" }
                    .mapValues { (_, list) -> list.sumOf { it.amountCents } to list.size }
                    .entries.sortedByDescending { it.value.first }
                val byAcc = filtered.groupBy { accMap[it.accountId]?.name ?: it.platform.label }
                    .mapValues { (_, list) -> list.sumOf { it.amountCents } to list.size }
                    .entries.sortedByDescending { it.value.first }
                if (q.contains("卡") || q.contains("账户")) {
                    "$scopeDesc 按账户排行（共 ${filtered.size} 笔，合计 ¥${MoneyFormat.formatYuan(netTotal)}）：\n" +
                        byAcc.take(5).joinToString("\n") { "• ${it.key}：¥${MoneyFormat.formatYuan(it.value.first)}（${it.value.second} 笔）" }
                } else {
                    "$scopeDesc 按分类排行（共 ${filtered.size} 笔，净合计 ¥${MoneyFormat.formatYuan(netTotal)}）：\n" +
                        byCat.take(5).joinToString("\n") { "• ${it.key}：¥${MoneyFormat.formatYuan(it.value.first)}（${it.value.second} 笔）" }
                }
            }
            else -> buildString {
                append("$scopeDesc：共 ${filtered.size} 笔，")
                if (refundInScope > 0L) {
                    append("净支出 ¥${MoneyFormat.formatYuan(netTotal)}（总支出 ¥${MoneyFormat.formatYuan(grossTotal)}，已冲销退款 ¥${MoneyFormat.formatYuan(refundInScope)}）。")
                } else {
                    append("合计 ¥${MoneyFormat.formatYuan(grossTotal)}。")
                }
                val top3 = filtered.sortedByDescending { it.amountCents }.take(3)
                if (top3.isNotEmpty()) {
                    append("\n主要明细：")
                    append(top3.joinToString("；") { "${it.merchant} ¥${MoneyFormat.formatYuan(it.amountCents)}" })
                }
            }
        }

        val facts = buildString {
            appendLine("问题：$q")
            appendLine("查询范围：$scopeDesc")
            appendLine("精确统计结果：$exactText")
        }

        return LedgerQueryAnswer(
            question = q,
            scopeDescription = scopeDesc,
            exactSummary = exactText,
            totalCents = netTotal,
            matchedCount = filtered.size,
            matchedTransactions = filtered.take(10),
            structuredFactsForSlm = facts,
        )
    }

    private fun parseTimeRange(q: String, today: LocalDate, zone: ZoneId): Triple<Long, Long, String> {
        fun rangeOf(startDate: LocalDate, endDateInclusive: LocalDate, label: String): Triple<Long, Long, String> {
            val s = startDate.atStartOfDay(zone).toInstant().toEpochMilli()
            val e = endDateInclusive.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
            return Triple(s, e, label)
        }

        // Explicit "最近N天" / "近N天"
        Regex("""(?:最近|近)\s*(\d{1,3})\s*天""").find(q)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { days ->
            val d = days.coerceIn(1, 365)
            return rangeOf(today.minusDays(d.toLong() - 1L), today, "最近${d}天")
        }

        // Explicit month like "11月" / "2026年11月"
        Regex("""(?:(20\d{2})\s*年\s*)?(\d{1,2})\s*月""").find(q)?.let { m ->
            val year = m.groupValues[1].toIntOrNull() ?: today.year
            val month = m.groupValues[2].toIntOrNull()
            if (month != null && month in 1..12) {
                val ym = YearMonth.of(year, month)
                return rangeOf(ym.atDay(1), ym.atEndOfMonth(), "${year}年${month}月")
            }
        }

        return when {
            q.contains("今天") || q.contains("今日") -> rangeOf(today, today, "今天")
            q.contains("昨天") || q.contains("昨日") -> rangeOf(today.minusDays(1), today.minusDays(1), "昨天")
            q.contains("前天") -> rangeOf(today.minusDays(2), today.minusDays(2), "前天")
            q.contains("本周") || q.contains("这周") -> {
                val mon = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                rangeOf(mon, today, "本周")
            }
            q.contains("上周") -> {
                val prevMon = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1)
                rangeOf(prevMon, prevMon.plusDays(6), "上周")
            }
            q.contains("上个月") || q.contains("上月") -> {
                val prev = YearMonth.from(today).minusMonths(1)
                rangeOf(prev.atDay(1), prev.atEndOfMonth(), "上个月")
            }
            q.contains("今年") || q.contains("本年") -> {
                rangeOf(LocalDate.of(today.year, 1, 1), LocalDate.of(today.year, 12, 31), "${today.year}年")
            }
            q.contains("去年") -> {
                rangeOf(LocalDate.of(today.year - 1, 1, 1), LocalDate.of(today.year - 1, 12, 31), "${today.year - 1}年")
            }
            q.contains("全部") || q.contains("所有") || q.contains("总共") -> {
                rangeOf(LocalDate.of(2020, 1, 1), today.plusDays(1), "全部历史")
            }
            else -> {
                val ym = YearMonth.from(today)
                rangeOf(ym.atDay(1), ym.atEndOfMonth(), "本月")
            }
        }
    }
}
