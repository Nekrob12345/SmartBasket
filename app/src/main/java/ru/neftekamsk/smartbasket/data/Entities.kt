package ru.neftekamsk.smartbasket.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class UnitType(val label: String) {
    GRAM("г"),
    MILLILITER("мл"),
    PIECE("шт")
}

enum class PeriodType(val label: String) {
    WEEK("Неделя"),
    MONTH("Месяц"),
    CUSTOM("Свой период")
}

enum class PriceSource(val label: String) {
    MANUAL("Введено вручную"),
    API_UNAVAILABLE("Нет официального API")
}

@Entity(tableName = "budget_settings")
data class BudgetSettings(
    @PrimaryKey val id: Int = 1,
    val amountRub: Double,
    val periodType: PeriodType,
    val periodDays: Int,
    val familyMembers: Int
)

@Entity(tableName = "products")
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val unit: UnitType,
    val defaultPackSize: Double,
    val excluded: Boolean = false
)

@Entity(tableName = "pantry_items")
data class PantryItemEntity(
    @PrimaryKey val productId: Long,
    val quantity: Double,
    val expiresAtEpochDay: Long? = null
)

@Entity(tableName = "recipes")
data class RecipeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val baseServings: Int,
    val isFavorite: Boolean = false
)

@Entity(
    tableName = "recipe_ingredients",
    primaryKeys = ["recipeId", "productId"]
)
data class RecipeIngredientEntity(
    val recipeId: Long,
    val productId: Long,
    val amountForBaseServings: Double
)

@Entity(tableName = "menu_entries")
data class MenuEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dayOffset: Int,
    val recipeId: Long,
    val servings: Int
)

@Entity(tableName = "stores")
data class StoreEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val city: String = "Нефтекамск",
    val apiAvailable: Boolean = false
)

@Entity(
    tableName = "store_prices",
    primaryKeys = ["storeId", "productId"]
)
data class StorePriceEntity(
    val storeId: Long,
    val productId: Long,
    val packSize: Double,
    val priceRub: Double,
    val promoPriceRub: Double? = null,
    val source: PriceSource = PriceSource.MANUAL,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "shopping_checks")
data class ShoppingCheckEntity(
    @PrimaryKey val productId: Long,
    val isBought: Boolean = false
)

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val storeName: String,
    val totalRub: Double,
    val createdAtMillis: Long = System.currentTimeMillis()
)
