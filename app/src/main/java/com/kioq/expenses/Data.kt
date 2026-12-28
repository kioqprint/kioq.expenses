package com.kioq.expenses

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "categories")
data class ExpenseCategory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: String = "expense"
)

@Entity(tableName = "transactions", indices = [Index("occurredAt"), Index("categoryId")])
data class MoneyTransaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amount: Long,
    val categoryId: Long,
    val categoryName: String,
    val kind: String,
    val note: String,
    val occurredAt: Long
)

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM transactions ORDER BY occurredAt DESC")
    fun allTransactions(): Flow<List<MoneyTransaction>>

    @Query("SELECT * FROM categories ORDER BY name")
    fun allCategories(): Flow<List<ExpenseCategory>>

    @Insert suspend fun insertTransaction(item: MoneyTransaction)
    @Update suspend fun updateTransaction(item: MoneyTransaction)
    @Query("DELETE FROM transactions WHERE id = :id") suspend fun deleteTransaction(id: Long)

    @Insert suspend fun insertCategory(item: ExpenseCategory)
    @Update suspend fun updateCategory(item: ExpenseCategory)
    @Query("DELETE FROM categories WHERE id = :id") suspend fun deleteCategory(id: Long)
    @Query("SELECT COUNT(*) FROM categories") suspend fun categoryCount(): Int
}

@Database(entities = [ExpenseCategory::class, MoneyTransaction::class], version = 1, exportSchema = true)
abstract class ExpensesDatabase : RoomDatabase() {
    abstract fun dao(): ExpenseDao
    companion object {
        @Volatile private var INSTANCE: ExpensesDatabase? = null
        fun get(context: Context): ExpensesDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext, ExpensesDatabase::class.java, "kioq_expenses.db"
            ).build().also { INSTANCE = it }
        }
    }
}

suspend fun seedCategories(dao: ExpenseDao) {
    if (dao.categoryCount() == 0) {
        listOf("كراء المحل", "الكهرباء والماء", "شراء السلع", "النقل", "الصيانة", "أجور", "اتصالات وإنترنت", "أخرى")
            .forEach { dao.insertCategory(ExpenseCategory(name = it, kind = "expense")) }
        listOf("مبيعات", "خدمات الطباعة", "إصلاح الهواتف", "فليكسي", "مداخيل أخرى")
            .forEach { dao.insertCategory(ExpenseCategory(name = it, kind = "income")) }
    }
}
