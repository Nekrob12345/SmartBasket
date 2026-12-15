package ru.neftekamsk.smartbasket.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.max
import kotlinx.coroutines.launch
import ru.neftekamsk.smartbasket.ai.OfflineBudgetAdvisor
import ru.neftekamsk.smartbasket.data.*

@Composable
fun BudgetTab(
    dao: SmartBasketDao,
    budget: BudgetSettings?,
    budgetTotal: Double,
    budgetDays: Int,
    budgetLeft: Double,
    pantry: List<PantryItemEntity>,
    products: List<ProductEntity>
) {
    val scope = rememberCoroutineScope()
    var selectedPeriod by remember(budget?.periodType) {
        mutableStateOf(budget?.periodType ?: PeriodType.WEEK)
    }
    var budgetInput by remember(budgetTotal) {
        mutableStateOf(if (budgetTotal > 0) budgetTotal.toInt().toString() else "")
    }
    var daysInput by remember(budgetDays) {
        mutableStateOf(budgetDays.toString())
    }
    var membersInput by remember(budget?.familyMembers) {
        mutableStateOf((budget?.familyMembers ?: 2).toString())
    }

    val parsedDays = (daysInput.toIntOrNull() ?: 1).coerceAtLeast(1)
    val perDay = budgetLeft / parsedDays

    Text("Остаток бюджета: %.2f ₽".format(budgetLeft), style = MaterialTheme.typography.titleMedium)
    Text("На $parsedDays дн. — примерно %.2f ₽ в день".format(perDay))
    Spacer(Modifier.height(10.dp))

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PeriodType.entries.forEach { period ->
            FilterChip(
                selected = selectedPeriod == period,
                onClick = {
                    selectedPeriod = period
                    daysInput = when (period) {
                        PeriodType.WEEK -> "7"
                        PeriodType.MONTH -> "30"
                        PeriodType.CUSTOM -> daysInput
                    }
                },
                label = { Text(period.label) }
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = budgetInput,
        onValueChange = { budgetInput = it.filter(Char::isDigit) },
        label = { Text("Бюджет на период, ₽") },
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = daysInput,
        onValueChange = {
            daysInput = it.filter(Char::isDigit)
            selectedPeriod = PeriodType.CUSTOM
        },
        label = { Text("Количество дней") },
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = membersInput,
        onValueChange = { membersInput = it.filter(Char::isDigit) },
        label = { Text("Человек в семье") },
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(12.dp))
    Button(onClick = {
        val amount = budgetInput.toDoubleOrNull() ?: 0.0
        val days = (daysInput.toIntOrNull() ?: 1).coerceAtLeast(1)
        val people = (membersInput.toIntOrNull() ?: 1).coerceAtLeast(1)
        scope.launch {
            dao.saveBudget(
                BudgetSettings(
                    amountRub = amount,
                    periodType = selectedPeriod,
                    periodDays = days,
                    familyMembers = people
                )
            )
        }
    }) {
        Text("Сохранить бюджет")
    }
    Spacer(Modifier.height(12.dp))
    Text(OfflineBudgetAdvisor.suggestFromPantry(budgetLeft, pantry, products))
}

@Composable
fun RecipesTab(
    dao: SmartBasketDao,
    budgetTotal: Double,
    budgetLeft: Double,
    products: List<ProductEntity>,
    recipes: List<RecipeEntity>,
    ingredients: List<RecipeIngredientEntity>,
    prices: List<StorePriceEntity>
) {
    val scope = rememberCoroutineScope()
    var onlyInBudget by remember { mutableStateOf(true) }
    var recipeTitle by remember { mutableStateOf("") }
    var baseServings by remember { mutableStateOf("4") }
    var ingredientName by remember { mutableStateOf("") }
    var ingredientAmount by remember { mutableStateOf("300") }

    val productMap = products.associateBy { it.id }

    fun estimateRecipePacksRub(recipe: RecipeEntity): Double? {
        val recipeIngs = ingredients.filter { it.recipeId == recipe.id }
        if (recipeIngs.isEmpty()) return null
        var total = 0.0
        var hasAnyPrice = false
        for (ing in recipeIngs) {
            val item = productMap[ing.productId] ?: continue
            val bestPrice = prices
                .filter { it.productId == item.id }
                .minByOrNull { it.promoPriceRub ?: it.priceRub }
            val packSize = bestPrice?.packSize?.takeIf { it > 0.0 } ?: item.defaultPackSize
            val packs = ceil(max(0.0, ing.amountForBaseServings) / packSize).toInt()
            val unitRub = bestPrice?.promoPriceRub ?: bestPrice?.priceRub
            if (unitRub != null) {
                hasAnyPrice = true
                total += packs * unitRub
            }
        }
        return if (hasAnyPrice) total else null
    }

    FilterChip(
        selected = onlyInBudget,
        onClick = { onlyInBudget = !onlyInBudget },
        label = { Text("Укладываются в остаток %.0f ₽".format(budgetLeft)) }
    )
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = recipeTitle,
        onValueChange = { recipeTitle = it },
        label = { Text("Название рецепта") },
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = baseServings,
            onValueChange = { baseServings = it.filter(Char::isDigit) },
            label = { Text("Порций") },
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = ingredientName,
            onValueChange = { ingredientName = it },
            label = { Text("Ингредиент") },
            modifier = Modifier.weight(2f)
        )
        OutlinedTextField(
            value = ingredientAmount,
            onValueChange = { ingredientAmount = it.filter { ch -> ch.isDigit() || ch == '.' } },
            label = { Text("Кол-во, г") },
            modifier = Modifier.weight(1f)
        )
    }
    Spacer(Modifier.height(8.dp))
    Button(onClick = {
        if (recipeTitle.isBlank()) return@Button
        val servings = (baseServings.toIntOrNull() ?: 1).coerceAtLeast(1)
        val amount = ingredientAmount.toDoubleOrNull() ?: 0.0
        scope.launch {
            val rId = dao.upsertRecipe(
                RecipeEntity(title = recipeTitle.trim(), baseServings = servings)
            )
            if (ingredientName.isNotBlank() && amount > 0.0) {
                val existing = products.firstOrNull {
                    it.name.equals(ingredientName.trim(), ignoreCase = true)
                }
                val pId = existing?.id ?: dao.upsertProduct(
                    ProductEntity(
                        name = ingredientName.trim(),
                        unit = UnitType.GRAM,
                        defaultPackSize = 900.0
                    )
                )
                dao.upsertRecipeIngredient(
                    RecipeIngredientEntity(
                        recipeId = rId,
                        productId = pId,
                        amountForBaseServings = amount
                    )
                )
            }
            recipeTitle = ""
            ingredientName = ""
        }
    }) {
        Text("Сохранить рецепт")
    }
    Spacer(Modifier.height(10.dp))

    val filteredRecipes = recipes.filter { recipe ->
        val cost = estimateRecipePacksRub(recipe)
        !onlyInBudget || budgetTotal <= 0.0 || cost == null || cost <= budgetLeft
    }

    if (filteredRecipes.isEmpty()) {
        Text("Под текущий бюджет рецептов пока нет.")
    } else {
        LazyColumn {
            items(filteredRecipes) { recipe ->
                val cost = estimateRecipePacksRub(recipe)
                val costLabel = if (cost != null) {
                    "целыми упаковками ~ %.2f ₽".format(cost)
                } else {
                    "укажите цены во вкладке «Магазины»"
                }
                Text("${if (recipe.isFavorite) "★ " else ""}${recipe.title} (${recipe.baseServings} порц.) — $costLabel")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        scope.launch {
                            dao.upsertMenuEntry(
                                MenuEntryEntity(
                                    dayOffset = 0,
                                    recipeId = recipe.id,
                                    servings = recipe.baseServings
                                )
                            )
                        }
                    }) {
                        Text("В меню")
                    }
                    TextButton(onClick = {
                        scope.launch {
                            dao.upsertRecipe(recipe.copy(isFavorite = !recipe.isFavorite))
                        }
                    }) {
                        Text(if (recipe.isFavorite) "Убрать из избранного" else "В избранное")
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
            }
        }
    }
}
