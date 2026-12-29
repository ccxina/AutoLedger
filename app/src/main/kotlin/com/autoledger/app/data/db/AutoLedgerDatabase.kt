package com.autoledger.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.autoledger.app.data.model.CaptureChannel
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.data.model.RuleMatchType
import com.autoledger.app.data.model.TransactionType
import com.autoledger.app.engine.AccountMatchResult
import com.autoledger.app.engine.AccountMatcher
import com.autoledger.app.engine.ParserCommon

class LedgerTypeConverters {
    @TypeConverter fun fromTransactionType(v: TransactionType): String = v.name
    @TypeConverter fun toTransactionType(v: String): TransactionType = TransactionType.valueOf(v)

    @TypeConverter fun fromPlatform(v: PaymentPlatform): String = v.name
    @TypeConverter fun toPlatform(v: String): PaymentPlatform = PaymentPlatform.valueOf(v)

    @TypeConverter fun fromChannel(v: CaptureChannel): String = v.name
    @TypeConverter fun toChannel(v: String): CaptureChannel = CaptureChannel.valueOf(v)

    @TypeConverter fun fromRuleMatchType(v: RuleMatchType): String = v.name
    @TypeConverter fun toRuleMatchType(v: String): RuleMatchType = RuleMatchType.valueOf(v)
}

@Database(
    entities = [
        CategoryEntity::class,
        AccountEntity::class,
        TransactionEntity::class,
        MerchantRuleEntity::class,
        CaptureLogEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(LedgerTypeConverters::class)
abstract class AutoLedgerDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun accountDao(): AccountDao
    abstract fun transactionDao(): TransactionDao
    abstract fun merchantRuleDao(): MerchantRuleDao
    abstract fun captureLogDao(): CaptureLogDao

    companion object {
        @Volatile
        private var instance: AutoLedgerDatabase? = null

        fun getInstance(context: Context): AutoLedgerDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AutoLedgerDatabase::class.java,
                    "autoledger.db",
                ).build().also { instance = it }
            }
    }
}

object LedgerSeedData {
    suspend fun ensureSeeded(db: AutoLedgerDatabase) {
        val catDao = db.categoryDao()
        if (catDao.getAll().isEmpty()) {
            val defaults = listOf(
                // Expense categories
                CategoryEntity(name = "餐饮美食", type = TransactionType.EXPENSE, iconKey = "restaurant", colorHex = 0xFFE65100, sortOrder = 1, isSystem = true),
                CategoryEntity(name = "交通出行", type = TransactionType.EXPENSE, iconKey = "directions_car", colorHex = 0xFF1565C0, sortOrder = 2, isSystem = true),
                CategoryEntity(name = "购物消费", type = TransactionType.EXPENSE, iconKey = "shopping_bag", colorHex = 0xFFC2185B, sortOrder = 3, isSystem = true),
                CategoryEntity(name = "生鲜日用", type = TransactionType.EXPENSE, iconKey = "local_grocery_store", colorHex = 0xFF2E7D32, sortOrder = 4, isSystem = true),
                CategoryEntity(name = "居家缴费", type = TransactionType.EXPENSE, iconKey = "home", colorHex = 0xFF00838F, sortOrder = 5, isSystem = true),
                CategoryEntity(name = "休闲娱乐", type = TransactionType.EXPENSE, iconKey = "sports_esports", colorHex = 0xFF6A1B9A, sortOrder = 6, isSystem = true),
                CategoryEntity(name = "医疗健康", type = TransactionType.EXPENSE, iconKey = "medical_services", colorHex = 0xFFC62828, sortOrder = 7, isSystem = true),
                CategoryEntity(name = "人情社交", type = TransactionType.EXPENSE, iconKey = "card_giftcard", colorHex = 0xFFAD1457, sortOrder = 8, isSystem = true),
                CategoryEntity(name = "学习办公", type = TransactionType.EXPENSE, iconKey = "school", colorHex = 0xFF283593, sortOrder = 9, isSystem = true),
                CategoryEntity(name = "旅行住宿", type = TransactionType.EXPENSE, iconKey = "flight", colorHex = 0xFF00695C, sortOrder = 10, isSystem = true),
                CategoryEntity(name = "其他支出", type = TransactionType.EXPENSE, iconKey = "more_horiz", colorHex = 0xFF546E7A, sortOrder = 99, isSystem = true),
                // Income categories
                CategoryEntity(name = "工资薪资", type = TransactionType.INCOME, iconKey = "work", colorHex = 0xFF2E7D32, sortOrder = 101, isSystem = true),
                CategoryEntity(name = "转账收款", type = TransactionType.INCOME, iconKey = "payments", colorHex = 0xFF00796B, sortOrder = 102, isSystem = true),
                CategoryEntity(name = "红包礼金", type = TransactionType.INCOME, iconKey = "redeem", colorHex = 0xFFD84315, sortOrder = 103, isSystem = true),
                CategoryEntity(name = "理财收益", type = TransactionType.INCOME, iconKey = "trending_up", colorHex = 0xFF1976D2, sortOrder = 104, isSystem = true),
                CategoryEntity(name = "其他收入", type = TransactionType.INCOME, iconKey = "add_circle", colorHex = 0xFF455A64, sortOrder = 199, isSystem = true),
                // Transfer & Refund categories
                CategoryEntity(name = "内部转账", type = TransactionType.TRANSFER, iconKey = "swap_horiz", colorHex = 0xFF5C6BC0, sortOrder = 201, isSystem = true),
                CategoryEntity(name = "信用卡/花呗还款", type = TransactionType.TRANSFER, iconKey = "credit_card", colorHex = 0xFF3949AB, sortOrder = 202, isSystem = true),
                CategoryEntity(name = "退款", type = TransactionType.REFUND, iconKey = "undo", colorHex = 0xFF00897B, sortOrder = 301, isSystem = true),
            )
            catDao.insertAll(defaults)
        } else {
            catDao.renameByNameAndType("退款冲销", "退款", TransactionType.REFUND)
        }

        val accDao = db.accountDao()
        if (accDao.getAll().isEmpty()) {
            val defaultAccounts = listOf(
                AccountEntity(name = "微信零钱", platform = PaymentPlatform.WECHAT, aliases = "零钱,微信钱包", sortOrder = 1, isSystem = true),
                AccountEntity(name = "零钱通", platform = PaymentPlatform.WECHAT, aliases = "微信零钱通", sortOrder = 2, isSystem = true),
                AccountEntity(name = "支付宝余额", platform = PaymentPlatform.ALIPAY, aliases = "账户余额,支付宝钱包", sortOrder = 3, isSystem = true),
                AccountEntity(name = "余额宝", platform = PaymentPlatform.ALIPAY, aliases = "天弘余额宝", sortOrder = 4, isSystem = true),
                AccountEntity(name = "花呗", platform = PaymentPlatform.ALIPAY, aliases = "蚂蚁花呗,花呗分期", sortOrder = 5, isSystem = true),
                AccountEntity(name = "云闪付默认卡", platform = PaymentPlatform.UNIONPAY, aliases = "云闪付,银联", sortOrder = 6, isSystem = true),
                AccountEntity(name = "其他账户", platform = PaymentPlatform.MANUAL, aliases = "现金,其他", sortOrder = 99, isSystem = true),
            )
            accDao.insertAll(defaultAccounts)
        }

        val ruleDao = db.merchantRuleDao()
        if (ruleDao.getAll().isEmpty()) {
            val cats = catDao.getAll().associateBy { it.name to it.type }
            fun catId(name: String, type: TransactionType = TransactionType.EXPENSE): Long =
                cats[name to type]?.id ?: cats.values.first().id

            val keywordMap = listOf(
                "餐饮美食" to listOf("美团", "饿了么", "瑞幸", "星巴克", "库迪", "蜜雪冰城", "霸王茶姬", "喜茶", "奈雪", "麦当劳", "肯德基", "汉堡王", "必胜客", "海底捞", "食堂", "餐饮", "饭店", "咖啡", "奶茶", "烧烤", "拉面", "火锅", "早餐", "快餐", "面包"),
                "交通出行" to listOf("滴滴", "高德打车", "花小猪", "T3出行", "曹操出行", "地铁", "公交", "通卡", "12306", "铁路", "中石化", "中石油", "加油", "充电桩", "特来电", "星星充电", "停车", "ETC", "高速", "哈啰", "青桔"),
                "购物消费" to listOf("淘宝", "天猫", "京东", "拼多多", "抖音电商", "唯品会", "得物", "小米商城", "Apple", "优衣库", "名创优品", "屈臣氏", "百货", "旗舰店", "商城"),
                "生鲜日用" to listOf("盒马", "山姆", "朴朴", "叮咚买菜", "永辉", "沃尔玛", "大润发", "全家", "罗森", "7-ELEVEN", "711", "便利店", "超市", "菜市场", "水果", "百果园"),
                "居家缴费" to listOf("国家电网", "电费", "水费", "燃气", "物业", "房租", "中国移动", "中国联通", "中国电信", "话费", "宽带", "顺丰", "菜鸟", "快递"),
                "休闲娱乐" to listOf("猫眼", "淘票票", "影城", "电影", "Steam", "网易云", "QQ音乐", "哔哩哔哩", "B站", "爱奇艺", "腾讯视频", "优酷", "健身", "KTV", "剧本杀", "游戏"),
                "医疗健康" to listOf("医院", "药房", "大药房", "诊所", "体检", "口腔", "门诊", "医保", "美团买药", "叮当快药"),
                "学习办公" to listOf("书店", "当当", "得到", "极客时间", "WPS", "打印", "文具", "培训", "考试"),
                "旅行住宿" to listOf("携程", "飞猪", "去哪儿", "同程", "酒店", "民宿", "亚朵", "全季", "汉庭", "如家", "航空", "机票"),
            )

            val rules = keywordMap.flatMap { (categoryName, keywords) ->
                val cid = catId(categoryName)
                keywords.map { kw ->
                    MerchantRuleEntity(
                        pattern = kw,
                        matchType = RuleMatchType.KEYWORD,
                        categoryId = cid,
                        transactionType = TransactionType.EXPENSE,
                        priority = 10,
                    )
                }
            }
            ruleDao.insertAllIgnore(rules)
        }

        repairMismatchedBankCardAccounts(db)
    }

    /**
     * Repairs historical bank-card accounts that previously matched a different card's last-4
     * due to generic bank-name aliases (e.g. 招商银行(8056) wrongly linked to 招商银行(2158)).
     */
    private suspend fun repairMismatchedBankCardAccounts(db: AutoLedgerDatabase) {
        val accDao = db.accountDao()
        val txDao = db.transactionDao()

        val accounts = accDao.getAll().toMutableList()
        var accountsMutated = false
        for (i in accounts.indices) {
            val acc = accounts[i]
            if (!acc.isSystem && !acc.cardLast4.isNullOrBlank()) {
                val cleanedAliases = AccountMatcher.stripGenericBankAliases(acc.aliases)
                if (cleanedAliases != acc.aliases) {
                    val updated = acc.copy(aliases = cleanedAliases)
                    accDao.update(updated)
                    accounts[i] = updated
                    accountsMutated = true
                }
            }
        }
        val accountMap = (if (accountsMutated) accDao.getAll() else accounts).associateBy { it.id }.toMutableMap()
        val allAccounts = accountMap.values.toMutableList()

        val txs = txDao.getAll()
        for (tx in txs) {
            val raw = tx.rawPaymentMethod.trim()
            if (raw.isEmpty()) continue
            val txLast4 = ParserCommon.CARD_LAST4_REGEX.find(raw)?.groupValues?.getOrNull(1) ?: continue
            val currentAcc = accountMap[tx.accountId]
            if (currentAcc?.cardLast4 == txLast4) continue

            val newAccId = when (val res = AccountMatcher.match(raw, tx.platform, allAccounts)) {
                is AccountMatchResult.Existing -> res.account.id
                is AccountMatchResult.CreateNew -> {
                    val insertedId = accDao.insert(res.suggestedAccount)
                    val created = res.suggestedAccount.copy(id = insertedId)
                    allAccounts.add(created)
                    accountMap[insertedId] = created
                    insertedId
                }
            }
            if (newAccId != tx.accountId) {
                txDao.update(tx.copy(accountId = newAccId))
            }
        }
    }
}
