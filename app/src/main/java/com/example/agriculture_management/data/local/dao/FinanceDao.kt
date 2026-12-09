package com.example.agriculture_management.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.agriculture_management.data.local.entity.ExpenseEntity
import com.example.agriculture_management.data.local.entity.SaleEntity
import com.example.agriculture_management.data.local.entity.SaleItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FinanceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSale(sale: SaleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSaleItem(item: SaleItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity)

    @Query("SELECT * FROM sales WHERE farmId = :farmId ORDER BY soldAt DESC")
    fun observeSales(farmId: String): Flow<List<SaleEntity>>

    @Query("SELECT * FROM expenses WHERE farmId = :farmId ORDER BY paidAt DESC")
    fun observeExpenses(farmId: String): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM sales WHERE id = :saleId LIMIT 1")
    suspend fun findSaleById(saleId: String): SaleEntity?

    @Query("SELECT * FROM sale_items WHERE saleId = :saleId")
    suspend fun findSaleItemsBySaleId(saleId: String): List<SaleItemEntity>

    @Query("UPDATE sales SET status = 'VOID', voidedAt = :voidedAt WHERE id = :saleId")
    suspend fun voidSale(saleId: String, voidedAt: Long)

    @Query("SELECT * FROM expenses WHERE id = :expenseId LIMIT 1")
    suspend fun findExpenseById(expenseId: String): ExpenseEntity?

    @Query("UPDATE expenses SET status = 'VOID' WHERE id = :expenseId")
    suspend fun voidExpense(expenseId: String)

    @Query("SELECT * FROM sales ORDER BY soldAt DESC")
    suspend fun listAllSales(): List<SaleEntity>

    @Query("SELECT * FROM sale_items")
    suspend fun listAllSaleItems(): List<SaleItemEntity>

    @Query("SELECT * FROM expenses ORDER BY paidAt DESC")
    suspend fun listAllExpenses(): List<ExpenseEntity>
}
