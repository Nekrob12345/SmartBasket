package ru.neftekamsk.smartbasket.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URLEncoder

private data class SeedIng(val name: String, val unit: UnitType, val pack: Double, val amount: Double)
private data class SeedDish(val title: String, val servings: Int, val items: List<SeedIng>)

object StarterRecipes {
    private val dishes = listOf(
        SeedDish("Гречка с курицей", 4, listOf(
            SeedIng("Гречка", UnitType.GRAM, 900.0, 320.0),
            SeedIng("Куриное филе", UnitType.GRAM, 800.0, 500.0),
            SeedIng("Лук репчатый", UnitType.GRAM, 1000.0, 150.0)
        )),
        SeedDish("Рис с овощами", 4, listOf(
            SeedIng("Рис", UnitType.GRAM, 900.0, 300.0),
            SeedIng("Морковь", UnitType.GRAM, 1000.0, 200.0),
            SeedIng("Лук репчатый", UnitType.GRAM, 1000.0, 150.0)
        )),
        SeedDish("Макароны по-флотски", 4, listOf(
            SeedIng("Макароны", UnitType.GRAM, 450.0, 400.0),
            SeedIng("Фарш куриный", UnitType.GRAM, 500.0, 400.0),
            SeedIng("Лук репчатый", UnitType.GRAM, 1000.0, 150.0)
        )),
        SeedDish("Картофельный суп с курицей", 6, listOf(
            SeedIng("Картофель", UnitType.GRAM, 2000.0, 700.0),
            SeedIng("Куриное филе", UnitType.GRAM, 800.0, 400.0),
            SeedIng("Морковь", UnitType.GRAM, 1000.0, 150.0)
        )),
        SeedDish("Овсяная каша на молоке", 2, listOf(
            SeedIng("Овсяные хлопья", UnitType.GRAM, 500.0, 120.0),
            SeedIng("Молоко", UnitType.MILLILITER, 900.0, 500.0)
        )),
        SeedDish("Омлет с сыром", 2, listOf(
            SeedIng("Яйца куриные", UnitType.PIECE, 10.0, 4.0),
            SeedIng("Молоко", UnitType.MILLILITER, 900.0, 100.0),
            SeedIng("Сыр твёрдый", UnitType.GRAM, 200.0, 80.0)
        )),
        SeedDish("Тушёная капуста с курицей", 4, listOf(
            SeedIng("Капуста белокочанная", UnitType.GRAM, 1500.0, 700.0),
            SeedIng("Куриное филе", UnitType.GRAM, 800.0, 400.0),
            SeedIng("Морковь", UnitType.GRAM, 1000.0, 150.0)
        )),
        SeedDish("Перловка с луком и морковью", 4, listOf(
            SeedIng("Перловка", UnitType.GRAM, 800.0, 300.0),
            SeedIng("Морковь", UnitType.GRAM, 1000.0, 200.0),
            SeedIng("Лук репчатый", UnitType.GRAM, 1000.0, 150.0)
        ))
    )

    suspend fun install(
        dao: SmartBasketDao,
        existingRecipes: List<RecipeEntity>,
        existingProducts: List<ProductEntity>
    ): Int {
        val prodIds = existingProducts.associate { it.name.lowercase() to it.id }.toMutableMap()
        val recipeTitles = existingRecipes.map { it.title.lowercase() }.toMutableSet()
        var added = 0
        for (dish in dishes) {
            if (!recipeTitles.add(dish.title.lowercase())) continue
            val rid = dao.upsertRecipe(RecipeEntity(title = dish.title, baseServings = dish.servings))
            for (ing in dish.items) {
                val key = ing.name.lowercase()
                val pid = prodIds[key] ?: dao.upsertProduct(
                    ProductEntity(name = ing.name, unit = ing.unit, defaultPackSize = ing.pack)
                ).also { prodIds[key] = it }
                dao.upsertRecipeIngredient(RecipeIngredientEntity(rid, pid, ing.amount))
            }
            added++
        }
        return added
    }

    fun searchWeb(context: Context, queryText: String) {
        val clean = queryText.trim().ifEmpty { "недорогие домашние рецепты" }
        val encoded = URLEncoder.encode("рецепт $clean", "UTF-8")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://yandex.ru")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
