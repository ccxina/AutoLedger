package com.autoledger.app.ai

import com.autoledger.app.data.db.CategoryEntity
import com.autoledger.app.data.db.TransactionEntity
import com.autoledger.app.data.model.MoneyFormat
import com.autoledger.app.data.model.TransactionType
import java.time.DayOfWeek
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

data class AnomalyItem(
    val transaction: TransactionEntity,
    val categoryName: String,
    val ratioToAverage: Double,
    val reason: String,
)

data class RecurringPaymentItem(
    val merchant: String,
    val categoryName: String,
    val estimatedAmountCents: Long,
    val occurrences: Int,
    val cadenceLabel: String,
    val lastTimestampMillis: Long,
)

data class MerchantSpendRank(
    val merchant: String,
    val totalCents: Long,
    val count: Int,
)

data class FinancialInsightSummary(
    val periodLabel: String,
    val grossExpenseCents: Long,
    val refundOffsetCents: Long,
    val netExpenseCents: Long,
    val incomeCents: Long,
    val transferCents: Long,
    val prevPeriodNetExpenseCents: Long,
    val expenseChangePct: Double?, // null if no previous period data
    val expenseCount: Int,
    val avgExpenseCents: Long,
    val foodRatioPct: Int,
    val weekendRatioPct: Int,
    val lateNightCount: Int,
    val lateNightTotalCents: Long,
    val topCategories: List<Triple<String, Long, Int>>, // name, cents, pct
    val topMerchants: List<MerchantSpendRank>,
    val anomalies: List<AnomalyItem>,
    val recurringPayments: List<RecurringPaymentItem>,
    val unclassifiedExpenseCount: Int,
) {
    fun buildPromptContext(): String = buildString {
        appendLine("账单周期：$periodLabel")
        appendLine("净支出：¥${MoneyFormat.formatYuan(netExpenseCents)}（总支出 ¥${MoneyFormat.formatYuan(grossExpenseCents)}，退款冲销 ¥${MoneyFormat.formatYuan(refundOffsetCents)}，共 $expenseCount 笔支出，笔均 ¥${MoneyFormat.formatYuan(avgExpenseCents)}）")
        appendLine("总收入：¥${MoneyFormat.formatYuan(incomeCents)}，内部转账(不计收支)：¥${MoneyFormat.formatYuan(transferCents)}")
        expenseChangePct?.let { pct ->
            val dir = if (pct >= 0) "上升" else "下降"
            appendLine("对比上期：净支出$dir ${"%.1f".format(abs(pct))}%（上期 ¥${MoneyFormat.formatYuan(prevPeriodNetExpenseCents)}）")
        }
        if (topCategories.isNotEmpty()) {
            appendLine("支出分类前几名：" + topCategories.take(5).joinToString("；") { "${it.first} ¥${MoneyFormat.formatYuan(it.second)}(${it.third}%)" })
        }
        if (topMerchants.isNotEmpty()) {
            appendLine("高频/高额商户：" + topMerchants.take(5).joinToString("；") { "${it.merchant} ${it.count}笔 ¥${MoneyFormat.formatYuan(it.totalCents)}" })
        }
        appendLine("消费习惯：餐饮占比 $foodRatioPct%，周末消费占比 $weekendRatioPct%，深夜(22点后)消费 $lateNightCount 笔共 ¥${MoneyFormat.formatYuan(lateNightTotalCents)}")
        if (anomalies.isNotEmpty()) {
            appendLine("异常大额消费：" + anomalies.take(3).joinToString("；") { "${it.transaction.merchant} ¥${MoneyFormat.formatYuan(it.transaction.amountCents)}(${it.reason})" })
        }
        if (recurringPayments.isNotEmpty()) {
            appendLine("识别到的固定/周期性扣款：" + recurringPayments.take(4).joinToString("；") { "${it.merchant} 约¥${MoneyFormat.formatYuan(it.estimatedAmountCents)}/${it.cadenceLabel}(${it.occurrences}次)" })
        }
    }

    fun buildInstantRuleReport(): String = buildString {
        if (expenseCount == 0 && incomeCents == 0L) {
            append("$periodLabel 暂无收支数据，开始自动记账或手动记一笔后即可生成财务洞察。")
            return@buildString
        }
        appendLine("【$periodLabel 消费速览】")
        append("本周期净支出 ¥${MoneyFormat.formatYuan(netExpenseCents)}（$expenseCount 笔，笔均 ¥${MoneyFormat.formatYuan(avgExpenseCents)}）")
        if (refundOffsetCents > 0L) {
            append("，已自动冲销退款 ¥${MoneyFormat.formatYuan(refundOffsetCents)}")
        }
        expenseChangePct?.let { pct ->
            val trend = if (pct >= 0) "较上期增加 ${"%.1f".format(pct)}%" else "较上期节省 ${"%.1f".format(abs(pct))}%"
            append("，$trend")
        }
        appendLine("。")

        topCategories.firstOrNull()?.let { top ->
            appendLine("• 头号开支：「${top.first}」占总支出的 ${top.third}%（¥${MoneyFormat.formatYuan(top.second)}）。")
        }
        if (foodRatioPct >= 45) {
            appendLine("• 餐饮提醒：餐饮占比偏高（$foodRatioPct%），可关注高频外卖/咖啡支出。")
        }
        if (anomalies.isNotEmpty()) {
            val first = anomalies.first()
            appendLine("• 异常大额：检测到 ${anomalies.size} 笔显著高于日常水平的消费，最大为「${first.transaction.merchant}」¥${MoneyFormat.formatYuan(first.transaction.amountCents)}（${first.reason}）。")
        }
        if (recurringPayments.isNotEmpty()) {
            val monthlyFixed = recurringPayments.sumOf { it.estimatedAmountCents }
            appendLine("• 固定扣款：识别到 ${recurringPayments.size} 项周期性/订阅类开支，预计每周期约 ¥${MoneyFormat.formatYuan(monthlyFixed)}，建议定期清理闲置会员。")
        }
        if (lateNightCount >= 3) {
            appendLine("• 夜间消费：22点后发生 $lateNightCount 笔消费（共 ¥${MoneyFormat.formatYuan(lateNightTotalCents)}），注意减少深夜冲动下单。")
        }
        if (unclassifiedExpenseCount > 0) {
            appendLine("• 智能分类建议：还有 $unclassifiedExpenseCount 笔支出归在「其他支出」，可点击下方「智能分类」交由端侧小模型识别并永久记住商户。")
        }
    }.trim()
}

object FinancialInsightEngine {

    private val SUBSCRIPTION_KEYWORDS = listOf(
        "会员", "续费", "自动扣款", "话费", "宽带", "水费", "电费", "燃气", "物业", "房租",
        "国家电网", "中国移动", "中国联通", "中国电信", "爱奇艺", "腾讯视频", "优酷", "芒果",
        "网易云", "QQ音乐", "哔哩哔哩", "B站", "WPS", "百度网盘", "夸克", "iCloud", "Apple", "健身",
    )

    fun analyze(
        allTransactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        selectedMonth: YearMonth,
        yearlyMode: Boolean,
        zone: ZoneId = ZoneId.systemDefault(),
    ): FinancialInsightSummary {
        val catMap = categories.associateBy { it.id }

        val (startMillis, endMillis, prevStart, prevEnd, label) = if (yearlyMode) {
            val y = selectedMonth.year
            val s = YearMonth.of(y, 1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val e = YearMonth.of(y + 1, 1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
            val ps = YearMonth.of(y - 1, 1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val pe = s - 1L
            Quint(s, e, ps, pe, "${y}年")
        } else {
            val s = selectedMonth.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val e = selectedMonth.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
            val ps = selectedMonth.minusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val pe = s - 1L
            Quint(s, e, ps, pe, "${selectedMonth.year}年${selectedMonth.monthValue}月")
        }

        val currentTxs = allTransactions.filter { it.timestampMillis in startMillis..endMillis }
        val prevTxs = allTransactions.filter { it.timestampMillis in prevStart..prevEnd }

        val expenses = currentTxs.filter { it.type == TransactionType.EXPENSE }
        val grossExpense = expenses.sumOf { it.amountCents }
        val refundOffset = currentTxs.filter { it.type == TransactionType.REFUND }.sumOf { it.amountCents }
        val netExpense = (grossExpense - refundOffset).coerceAtLeast(0L)
        val income = currentTxs.filter { it.type == TransactionType.INCOME }.sumOf { it.amountCents }
        val transfer = currentTxs.filter { it.type == TransactionType.TRANSFER }.sumOf { it.amountCents }

        val prevGross = prevTxs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountCents }
        val prevRefund = prevTxs.filter { it.type == TransactionType.REFUND }.sumOf { it.amountCents }
        val prevNet = (prevGross - prevRefund).coerceAtLeast(0L)
        val changePct = if (prevNet > 0L) ((netExpense - prevNet).toDouble() / prevNet.toDouble()) * 100.0 else null

        val avgExpense = if (expenses.isNotEmpty()) grossExpense / expenses.size else 0L
        val denom = grossExpense.coerceAtLeast(1L)

        val topCategories = expenses
            .groupBy { it.categoryId }
            .map { (catId, list) ->
                val sum = list.sumOf { it.amountCents }
                val name = catMap[catId]?.name ?: "其他支出"
                Triple(name, sum, ((sum * 100) / denom).toInt())
            }
            .sortedByDescending { it.second }

        val topMerchants = expenses
            .groupBy { it.merchant.trim().ifEmpty { "未知商户" } }
            .map { (m, list) -> MerchantSpendRank(m, list.sumOf { it.amountCents }, list.size) }
            .sortedByDescending { it.totalCents }

        val foodTotal = expenses.filter { catMap[it.categoryId]?.name?.contains("餐饮") == true }.sumOf { it.amountCents }
        val foodRatioPct = ((foodTotal * 100) / denom).toInt()

        var weekendTotal = 0L
        var lateNightCount = 0
        var lateNightTotal = 0L
        for (tx in expenses) {
            val zdt = Instant.ofEpochMilli(tx.timestampMillis).atZone(zone)
            if (zdt.dayOfWeek == DayOfWeek.SATURDAY || zdt.dayOfWeek == DayOfWeek.SUNDAY) {
                weekendTotal += tx.amountCents
            }
            if (zdt.hour >= 22 || zdt.hour < 5) {
                lateNightCount++
                lateNightTotal += tx.amountCents
            }
        }
        val weekendRatioPct = ((weekendTotal * 100) / denom).toInt()

        val anomalies = detectAnomalies(expenses, catMap)
        val recurring = detectRecurringPayments(allTransactions, catMap, zone)
        val otherExpenseCatId = categories.firstOrNull { it.type == TransactionType.EXPENSE && it.name == "其他支出" }?.id
        val unclassifiedCount = if (otherExpenseCatId != null) {
            expenses.count { it.categoryId == otherExpenseCatId }
        } else {
            0
        }

        return FinancialInsightSummary(
            periodLabel = label,
            grossExpenseCents = grossExpense,
            refundOffsetCents = refundOffset,
            netExpenseCents = netExpense,
            incomeCents = income,
            transferCents = transfer,
            prevPeriodNetExpenseCents = prevNet,
            expenseChangePct = changePct,
            expenseCount = expenses.size,
            avgExpenseCents = avgExpense,
            foodRatioPct = foodRatioPct,
            weekendRatioPct = weekendRatioPct,
            lateNightCount = lateNightCount,
            lateNightTotalCents = lateNightTotal,
            topCategories = topCategories,
            topMerchants = topMerchants,
            anomalies = anomalies,
            recurringPayments = recurring,
            unclassifiedExpenseCount = unclassifiedCount,
        )
    }

    internal fun detectAnomalies(
        expenses: List<TransactionEntity>,
        catMap: Map<Long, CategoryEntity>,
    ): List<AnomalyItem> {
        if (expenses.size < 3) {
            // Even with few items, flag single expenses >= 500 yuan as notable large spends
            return expenses
                .filter { it.amountCents >= 500_00L }
                .sortedByDescending { it.amountCents }
                .map { tx ->
                    AnomalyItem(
                        transaction = tx,
                        categoryName = catMap[tx.categoryId]?.name ?: "其他支出",
                        ratioToAverage = 1.0,
                        reason = "单笔超过 ¥500",
                    )
                }
        }
        val amounts = expenses.map { it.amountCents.toDouble() }
        val mean = amounts.average()
        val sorted = amounts.sorted()
        val median = sorted[sorted.size / 2]
        val variance = amounts.map { (it - mean) * (it - mean) }.average()
        val stdDev = sqrt(variance)

        val threshold = max(max(mean + 1.5 * stdDev, median * 2.5), 100_00.0)
        return expenses
            .filter { it.amountCents.toDouble() >= threshold }
            .sortedByDescending { it.amountCents }
            .take(5)
            .map { tx ->
                val ratio = if (mean > 0) tx.amountCents / mean else 1.0
                val catName = catMap[tx.categoryId]?.name ?: "其他支出"
                AnomalyItem(
                    transaction = tx,
                    categoryName = catName,
                    ratioToAverage = ratio,
                    reason = "为当期笔均支出的 ${"%.1f".format(ratio)} 倍",
                )
            }
    }

    internal fun detectRecurringPayments(
        allTransactions: List<TransactionEntity>,
        catMap: Map<Long, CategoryEntity>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<RecurringPaymentItem> {
        val expenses = allTransactions.filter { it.type == TransactionType.EXPENSE }
        if (expenses.isEmpty()) return emptyList()

        val grouped = expenses.groupBy { normalizeMerchantKey(it.merchant) }
        val results = mutableListOf<RecurringPaymentItem>()

        for ((key, txs) in grouped) {
            if (key.length < 2) continue
            val sorted = txs.sortedBy { it.timestampMillis }
            val sampleMerchant = sorted.last().merchant
            val catName = catMap[sorted.last().categoryId]?.name ?: "其他支出"
            val isSubKeyword = SUBSCRIPTION_KEYWORDS.any { sampleMerchant.contains(it, ignoreCase = true) || sorted.last().note.contains(it) }

            val distinctMonths = sorted.map {
                val z = Instant.ofEpochMilli(it.timestampMillis).atZone(zone)
                YearMonth.of(z.year, z.monthValue)
            }.distinct()

            val amounts = sorted.map { it.amountCents }
            val avgAmount = amounts.average().toLong()
            val stableAmount = amounts.all { abs(it - avgAmount) <= max(avgAmount * 0.15, 500.0) }

            val intervalsDays = sorted.zipWithNext { a, b ->
                (b.timestampMillis - a.timestampMillis) / 86_400_000L
            }
            val isMonthlyCadence = distinctMonths.size >= 2 && (stableAmount || isSubKeyword)
            val isWeeklyCadence = sorted.size >= 3 && intervalsDays.isNotEmpty() && intervalsDays.average() in 5.0..9.0 && stableAmount

            if (isMonthlyCadence) {
                results.add(
                    RecurringPaymentItem(
                        merchant = sampleMerchant,
                        categoryName = catName,
                        estimatedAmountCents = avgAmount,
                        occurrences = sorted.size,
                        cadenceLabel = "月度固定",
                        lastTimestampMillis = sorted.last().timestampMillis,
                    ),
                )
            } else if (isWeeklyCadence) {
                results.add(
                    RecurringPaymentItem(
                        merchant = sampleMerchant,
                        categoryName = catName,
                        estimatedAmountCents = avgAmount,
                        occurrences = sorted.size,
                        cadenceLabel = "每周周期",
                        lastTimestampMillis = sorted.last().timestampMillis,
                    ),
                )
            } else if (isSubKeyword && sorted.size >= 1) {
                results.add(
                    RecurringPaymentItem(
                        merchant = sampleMerchant,
                        categoryName = catName,
                        estimatedAmountCents = avgAmount,
                        occurrences = sorted.size,
                        cadenceLabel = "疑似订阅/缴费",
                        lastTimestampMillis = sorted.last().timestampMillis,
                    ),
                )
            }
        }

        return results.sortedWith(compareByDescending<RecurringPaymentItem> { it.occurrences }.thenByDescending { it.estimatedAmountCents })
            .take(8)
    }

    private fun normalizeMerchantKey(merchant: String): String =
        merchant.trim()
            .replace(Regex("""[\(（][^\)）]{1,12}[\)）]"""), "")
            .replace(Regex("""\d{4,}$"""), "")
            .trim()
            .lowercase()

    private data class Quint<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)
}

object LedgerDateFormatter {
    private val FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm")
    fun shortTime(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(FMT)
}
