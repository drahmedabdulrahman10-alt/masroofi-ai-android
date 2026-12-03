package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface MasroofiDao {

    // --- Categories ---
    @Query("SELECT * FROM categories ORDER BY isDefault DESC, createdAt ASC")
    fun observeAllCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY isDefault DESC, createdAt ASC")
    suspend fun getAllCategories(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE isArchived = 0 ORDER BY isDefault DESC, createdAt ASC")
    suspend fun getActiveCategories(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getCategoryById(id: String): CategoryEntity?

    /**
     * Uses @Upsert (INSERT ... ON CONFLICT DO UPDATE) rather than OnConflictStrategy.REPLACE.
     * SQLite's INSERT OR REPLACE deletes the existing parent row before inserting, which would
     * otherwise trigger ForeignKey.SET_NULL on linked transactions!
     */
    @Upsert
    suspend fun upsertCategory(category: CategoryEntity)

    @Upsert
    suspend fun upsertCategories(categories: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategoriesIgnore(categories: List<CategoryEntity>)

    @Query("DELETE FROM categories WHERE id = :categoryId")
    suspend fun deleteCategoryById(categoryId: String)

    @Query("SELECT COUNT(*) FROM transactions WHERE categoryId = :categoryId")
    suspend fun countTransactionsForCategory(categoryId: String): Int

    @Transaction
    suspend fun deleteCategoryAndCleanupOrphans(categoryId: String): Int {
        val linkedTransactions = countTransactionsForCategory(categoryId)
        deleteBudgetsByCategoryId(categoryId)
        deleteCategoryRulesByCategoryId(categoryId)
        deleteCategoryById(categoryId)
        return linkedTransactions
    }

    // --- Transactions ---
    @Query("SELECT * FROM transactions ORDER BY transactionDate DESC, createdAt DESC")
    fun observeAllTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY transactionDate DESC, createdAt DESC")
    suspend fun getAllTransactions(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionById(id: String): TransactionEntity?

    @Query("SELECT COUNT(*) FROM transactions WHERE batchOperationId = :batchOperationId")
    suspend fun countByBatchOperationId(batchOperationId: String): Int

    @Upsert
    suspend fun upsertTransaction(transaction: TransactionEntity)

    @Upsert
    suspend fun upsertTransactions(transactions: List<TransactionEntity>)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTransactionById(id: String)

    @Query("DELETE FROM transactions")
    suspend fun deleteAllTransactions()

    /**
     * Atomically saves a batch of AI or multi-entry transactions while preventing duplicate
     * batch operations if the same batchOperationId was already committed.
     * Returns true if committed, false if skipped due to idempotency match.
     */
    @Transaction
    suspend fun insertBatchWithIdempotency(
        batchOperationId: String,
        transactions: List<TransactionEntity>,
        rulesToUpsert: List<CategoryRuleEntity> = emptyList()
    ): Boolean {
        if (transactions.isEmpty()) return false
        val existingCount = countByBatchOperationId(batchOperationId)
        if (existingCount > 0) {
            return false
        }
        val tagged = transactions.map { it.copy(batchOperationId = batchOperationId) }
        upsertTransactions(tagged)
        if (rulesToUpsert.isNotEmpty()) {
            upsertCategoryRules(rulesToUpsert)
        }
        return true
    }

    // --- Budgets ---
    @Query("SELECT * FROM budgets ORDER BY yearMonth DESC")
    fun observeAllBudgets(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets")
    suspend fun getAllBudgets(): List<BudgetEntity>

    @Upsert
    suspend fun upsertBudget(budget: BudgetEntity)

    @Upsert
    suspend fun upsertBudgets(budgets: List<BudgetEntity>)

    @Query("DELETE FROM budgets WHERE id = :budgetId")
    suspend fun deleteBudgetById(budgetId: String)

    @Query("DELETE FROM budgets WHERE categoryId = :categoryId")
    suspend fun deleteBudgetsByCategoryId(categoryId: String)

    @Query("DELETE FROM budgets")
    suspend fun deleteAllBudgets()

    // --- Learned Category Rules ---
    @Query("SELECT * FROM category_rules ORDER BY updatedAt DESC")
    fun observeCategoryRules(): Flow<List<CategoryRuleEntity>>

    @Query("SELECT * FROM category_rules")
    suspend fun getAllCategoryRules(): List<CategoryRuleEntity>

    @Upsert
    suspend fun upsertCategoryRule(rule: CategoryRuleEntity)

    @Upsert
    suspend fun upsertCategoryRules(rules: List<CategoryRuleEntity>)

    @Query("DELETE FROM category_rules WHERE keyword = :keyword")
    suspend fun deleteCategoryRule(keyword: String)

    @Query("DELETE FROM category_rules WHERE categoryId = :categoryId")
    suspend fun deleteCategoryRulesByCategoryId(categoryId: String)

    @Query("DELETE FROM category_rules")
    suspend fun deleteAllCategoryRules()

    @Query("DELETE FROM categories")
    suspend fun deleteAllCategories()

    // --- People & Debt Entries (ليا وعليا) ---
    @Query("SELECT * FROM people ORDER BY isArchived ASC, name COLLATE NOCASE ASC, createdAt ASC")
    fun observeAllPeople(): Flow<List<PersonEntity>>

    @Query("SELECT * FROM people ORDER BY createdAt ASC")
    suspend fun getAllPeople(): List<PersonEntity>

    @Query("SELECT * FROM people WHERE id = :personId LIMIT 1")
    suspend fun getPersonById(personId: String): PersonEntity?

    /**
     * Uses @Upsert (INSERT ... ON CONFLICT DO UPDATE) rather than OnConflictStrategy.REPLACE
     * so updating or merging a PersonEntity NEVER deletes the parent row or triggers
     * ForeignKey.CASCADE on linked debt_entries.
     */
    @Upsert
    suspend fun upsertPerson(person: PersonEntity)

    @Upsert
    suspend fun upsertPeople(people: List<PersonEntity>)

    @Query("DELETE FROM people WHERE id = :personId")
    suspend fun deletePersonById(personId: String)

    @Query("DELETE FROM people")
    suspend fun deleteAllPeople()

    @Query("SELECT * FROM debt_entries ORDER BY entryDate DESC, createdAt DESC")
    fun observeAllDebtEntries(): Flow<List<DebtEntryEntity>>

    @Query("SELECT * FROM debt_entries ORDER BY entryDate DESC, createdAt DESC")
    suspend fun getAllDebtEntries(): List<DebtEntryEntity>

    @Query("SELECT * FROM debt_entries WHERE personId = :personId ORDER BY entryDate DESC, createdAt DESC")
    fun observeDebtEntriesForPerson(personId: String): Flow<List<DebtEntryEntity>>

    @Query("SELECT * FROM debt_entries WHERE personId = :personId ORDER BY entryDate DESC, createdAt DESC")
    suspend fun getDebtEntriesForPerson(personId: String): List<DebtEntryEntity>

    @Query("SELECT * FROM debt_entries WHERE id = :entryId LIMIT 1")
    suspend fun getDebtEntryById(entryId: String): DebtEntryEntity?

    @Upsert
    suspend fun upsertDebtEntry(entry: DebtEntryEntity)

    @Upsert
    suspend fun upsertDebtEntries(entries: List<DebtEntryEntity>)

    @Query("DELETE FROM debt_entries WHERE id = :entryId")
    suspend fun deleteDebtEntryById(entryId: String)

    @Query("DELETE FROM debt_entries")
    suspend fun deleteAllDebtEntries()

    // --- Backup Restore Transactions ---
    @Transaction
    suspend fun replaceAllDataTransaction(
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>,
        budgets: List<BudgetEntity>,
        rules: List<CategoryRuleEntity>,
        people: List<PersonEntity> = emptyList(),
        debtEntries: List<DebtEntryEntity> = emptyList()
    ) {
        deleteAllDebtEntries()
        deleteAllPeople()
        deleteAllTransactions()
        deleteAllBudgets()
        deleteAllCategoryRules()
        deleteAllCategories()
        upsertCategories(categories)
        upsertTransactions(transactions)
        upsertBudgets(budgets)
        upsertCategoryRules(rules)
        upsertPeople(people)
        upsertDebtEntries(debtEntries)
    }

    @Transaction
    suspend fun mergeBackupDataTransaction(
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>,
        budgets: List<BudgetEntity>,
        rules: List<CategoryRuleEntity>,
        people: List<PersonEntity> = emptyList(),
        debtEntries: List<DebtEntryEntity> = emptyList()
    ) {
        upsertCategories(categories)
        upsertTransactions(transactions)
        upsertBudgets(budgets)
        upsertCategoryRules(rules)
        upsertPeople(people)
        upsertDebtEntries(debtEntries)
    }
}
