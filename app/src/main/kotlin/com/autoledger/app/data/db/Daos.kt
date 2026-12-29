package com.autoledger.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.data.model.RuleMatchType
import com.autoledger.app.data.model.TransactionType
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, id ASC")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CategoryEntity?

    @Query("SELECT * FROM categories WHERE name = :name AND type = :type LIMIT 1")
    suspend fun findByNameAndType(name: String, type: TransactionType): CategoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<CategoryEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: CategoryEntity): Long

    @Query("UPDATE categories SET name = :newName WHERE name = :oldName AND type = :type")
    suspend fun renameByNameAndType(oldName: String, newName: String, type: TransactionType)

    @Query("DELETE FROM categories WHERE id = :id AND isSystem = 0")
    suspend fun deleteCustom(id: Long)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY sortOrder ASC, id ASC")
    suspend fun getAll(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<AccountEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: AccountEntity): Long

    @Update
    suspend fun update(item: AccountEntity)

    @Query("DELETE FROM accounts WHERE id = :id AND isSystem = 0")
    suspend fun deleteCustom(id: Long)

    @Query("DELETE FROM accounts")
    suspend fun deleteAll()
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY timestampMillis DESC, id DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE timestampMillis BETWEEN :startMillis AND :endMillis ORDER BY timestampMillis DESC, id DESC")
    fun observeInRange(startMillis: Long, endMillis: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY timestampMillis DESC, id DESC")
    suspend fun getAll(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE dedupKey = :dedupKey LIMIT 1")
    suspend fun findByDedupKey(dedupKey: String): TransactionEntity?

    @Query(
        """
        SELECT * FROM transactions
        WHERE amountCents = :amountCents
          AND platform = :platform
          AND type = :type
          AND timestampMillis BETWEEN :minTimestamp AND :maxTimestamp
        ORDER BY timestampMillis DESC
        LIMIT 5
        """,
    )
    suspend fun findRecentCandidates(
        amountCents: Long,
        platform: PaymentPlatform,
        type: TransactionType,
        minTimestamp: Long,
        maxTimestamp: Long,
    ): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<TransactionEntity>)

    @Update
    suspend fun update(item: TransactionEntity)

    @Query("UPDATE transactions SET categoryId = :newCategoryId WHERE categoryId = :oldCategoryId")
    suspend fun reassignCategory(oldCategoryId: Long, newCategoryId: Long)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

@Dao
interface MerchantRuleDao {
    @Query("SELECT * FROM merchant_rules ORDER BY priority DESC, hitCount DESC, updatedAtMillis DESC")
    fun observeAll(): Flow<List<MerchantRuleEntity>>

    @Query("SELECT * FROM merchant_rules ORDER BY priority DESC, hitCount DESC, updatedAtMillis DESC")
    suspend fun getAll(): List<MerchantRuleEntity>

    @Query("SELECT * FROM merchant_rules WHERE pattern = :pattern AND matchType = :matchType LIMIT 1")
    suspend fun findByPattern(pattern: String, matchType: RuleMatchType): MerchantRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: MerchantRuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(items: List<MerchantRuleEntity>)

    @Query("UPDATE merchant_rules SET hitCount = hitCount + 1, updatedAtMillis = :now WHERE id = :id")
    suspend fun incrementHit(id: Long, now: Long = System.currentTimeMillis())

    @Query("UPDATE merchant_rules SET categoryId = :newCategoryId WHERE categoryId = :oldCategoryId")
    suspend fun reassignCategory(oldCategoryId: Long, newCategoryId: Long)

    @Query("DELETE FROM merchant_rules WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM merchant_rules")
    suspend fun deleteAll()
}

@Dao
interface CaptureLogDao {
    @Query("SELECT * FROM capture_logs ORDER BY timestampMillis DESC, id DESC LIMIT 200")
    fun observeRecent(): Flow<List<CaptureLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: CaptureLogEntity): Long

    @Query("DELETE FROM capture_logs WHERE id NOT IN (SELECT id FROM capture_logs ORDER BY timestampMillis DESC LIMIT 200)")
    suspend fun trimOld()

    @Query("DELETE FROM capture_logs")
    suspend fun clearAll()
}
