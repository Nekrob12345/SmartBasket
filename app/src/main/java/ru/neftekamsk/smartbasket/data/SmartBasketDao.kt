package ru.neftekamsk.smartbasket.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SmartBasketDao {
    @Query("SELECT * FROM budget_settings WHERE id = 1")
    fun observeBudget(): Flow<BudgetSettings?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveBudget(settings: BudgetSettings)

    @Query("SELECT * FROM products ORDER BY name ASC")
    fun observeProducts(): Flow<List<ProductEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProduct(product: ProductEntity): Long

    @Query("SELECT * FROM pantry_items")
    fun observePantry(): Flow<List<PantryItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPantryItem(item: PantryItemEntity)

    @Query("DELETE FROM pantry_items WHERE productId = :productId")
    suspend fun deletePantryItem(productId: Long)

    @Query("SELECT * FROM recipes ORDER BY isFavorite DESC, title ASC")
    fun observeRecipes(): Flow<List<RecipeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecipe(recipe: RecipeEntity): Long

    @Query("SELECT * FROM recipe_ingredients")
    fun observeRecipeIngredients(): Flow<List<RecipeIngredientEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecipeIngredient(item: RecipeIngredientEntity)

    @Query("SELECT * FROM menu_entries ORDER BY dayOffset ASC")
    fun observeMenu(): Flow<List<MenuEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMenuEntry(entry: MenuEntryEntity)

    @Query("SELECT * FROM stores ORDER BY id ASC")
    fun observeStores(): Flow<List<StoreEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertStores(stores: List<StoreEntity>)

    @Query("SELECT * FROM store_prices")
    fun observePrices(): Flow<List<StorePriceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPrice(price: StorePriceEntity)

    @Query("SELECT * FROM shopping_checks")
    fun observeChecks(): Flow<List<ShoppingCheckEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setBought(check: ShoppingCheckEntity)

    @Query("SELECT * FROM expenses ORDER BY createdAtMillis DESC")
    fun observeExpenses(): Flow<List<ExpenseEntity>>

    @Insert
    suspend fun addExpense(expense: ExpenseEntity)
}
