package ru.neftekamsk.smartbasket.domain

import kotlin.math.ceil
import kotlin.math.max
import ru.neftekamsk.smartbasket.data.*

data class ShoppingLine(
    val product: ProductEntity,
    val requiredTotal: Double,
    val inPantry: Double,
    val missingAmount: Double,
    val packsToBuy: Int,
    val packSizeUsed: Double,
    val unitPackPriceRub: Double?,
    val promoSavingsRub: Double,
    val lineTotalRub: Double?
)

data class StoreBasketComparison(
    val store: StoreEntity,
    val totalRub: Double,
    val promoSavingsRub: Double,
    val missingPricesCount: Int
)

object BasketCalculator {
    fun buildShoppingList(
        products: List<ProductEntity>,
        recipes: List<RecipeEntity>,
        ingredients: List<RecipeIngredientEntity>,
        menu: List<MenuEntryEntity>,
        pantry: List<PantryItemEntity>,
        prices: List<StorePriceEntity>,
        selectedStoreId: Long?
    ): List<ShoppingLine> {
        val recipeMap = recipes.associateBy { it.id }
        val productMap = products.associateBy { it.id }
        val pantryMap = pantry.associateBy { it.productId }
        val groupedNeed = mutableMapOf<Long, Double>()

        for (entry in menu) {
            val recipe = recipeMap[entry.recipeId] ?: continue
            val factor = entry.servings.toDouble() / max(1, recipe.baseServings)
            ingredients
                .filter { it.recipeId == recipe.id }
                .forEach { ing ->
                    val product = productMap[ing.productId] ?: return@forEach
                    if (!product.excluded) {
                        groupedNeed[ing.productId] =
                            (groupedNeed[ing.productId] ?: 0.0) + ing.amountForBaseServings * factor
                    }
                }
        }

        return groupedNeed.entries.mapNotNull { (productId, need) ->
            val product = productMap[productId] ?: return@mapNotNull null
            val inHome = pantryMap[productId]?.quantity ?: 0.0
            val missing = max(0.0, need - inHome)
            val storePrice = prices.firstOrNull {
                it.productId == productId && (selectedStoreId == null || it.storeId == selectedStoreId)
            }
            val packSize = storePrice?.packSize?.takeIf { it > 0.0 } ?: product.defaultPackSize
            val packs = if (missing <= 0.0) 0 else ceil(missing / packSize).toInt()
            val effectivePrice = storePrice?.promoPriceRub ?: storePrice?.priceRub
            val savingsPerPack = if (storePrice?.promoPriceRub != null) {
                max(0.0, storePrice.priceRub - storePrice.promoPriceRub)
            } else {
                0.0
            }

            ShoppingLine(
                product = product,
                requiredTotal = need,
                inPantry = inHome,
                missingAmount = missing,
                packsToBuy = packs,
                packSizeUsed = packSize,
                unitPackPriceRub = effectivePrice,
                promoSavingsRub = packs * savingsPerPack,
                lineTotalRub = effectivePrice?.let { packs * it }
            )
        }.sortedBy { it.product.name }
    }

    fun compareStores(
        stores: List<StoreEntity>,
        products: List<ProductEntity>,
        recipes: List<RecipeEntity>,
        ingredients: List<RecipeIngredientEntity>,
        menu: List<MenuEntryEntity>,
        pantry: List<PantryItemEntity>,
        prices: List<StorePriceEntity>
    ): List<StoreBasketComparison> = stores.map { store ->
        val lines = buildShoppingList(
            products, recipes, ingredients, menu, pantry, prices, store.id
        ).filter { it.packsToBuy > 0 }

        StoreBasketComparison(
            store = store,
            totalRub = lines.sumOf { it.lineTotalRub ?: 0.0 },
            promoSavingsRub = lines.sumOf { it.promoSavingsRub },
            missingPricesCount = lines.count { it.unitPackPriceRub == null }
        )
    }.sortedWith(compareBy({ it.missingPricesCount }, { it.totalRub }))
}
