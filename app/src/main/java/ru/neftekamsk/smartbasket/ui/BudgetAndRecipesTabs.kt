package ru.neftekamsk.smartbasket.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
    var period by remember(budget?.periodType) { mutableStateOf(budget?.periodType ?: PeriodType.WEEK) }
    var sum by remember(budgetTotal) { mutableStateOf(if (budgetTotal > 0) budgetTotal.toInt().toString() else "") }
    var days by remember(budgetDays) { mutableStateOf(budgetDays.toString()) }
    var people by remember(budget?.familyMembers) { mutableStateOf((budget?.familyMembers ?: 2).toString()) }
    val d = (days.toIntOrNull() ?: 1).coerceAtLeast(1)

    Text("Остаток бюджета: %.2f ₽ (%.2f ₽/день)".format(budgetLeft, budgetLeft / d))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PeriodType.entries.forEach { p ->
            FilterChip(
                selected = period == p,
                onClick = {
                    period = p
                    days = when (p) {
                        PeriodType.WEEK -> "7"
                        PeriodType.MONTH -> "30"
                        PeriodType.CUSTOM -> days
                    }
                },
                label = { Text(p.label) }
            )
        }
    }
    OutlinedTextField(sum, { sum = it.filter(Char::isDigit) }, label = { Text("Бюджет, ₽") }, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(days, { days = it.filter(Char::isDigit); period = PeriodType.CUSTOM }, label = { Text("Дней") }, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(people, { people = it.filter(Char::isDigit) }, label = { Text("Человек") }, modifier = Modifier.fillMaxWidth())
    Button(onClick = {
        val a = sum.toDoubleOrNull() ?: 0.0
        val cnt = (people.toIntOrNull() ?: 1).coerceAtLeast(1)
        scope.launch { dao.saveBudget(BudgetSettings(amountRub = a, periodType = period, periodDays = d, familyMembers = cnt)) }
    }) { Text("Сохранить бюджет") }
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
    val context = LocalContext.current
    val pantry by dao.observePantry().collectAsState(initial = emptyList())
    val stores by dao.observeStores().collectAsState(initial = emptyList())
    var limitText by remember(budgetLeft) { mutableStateOf(if (budgetLeft > 0) budgetLeft.toInt().toString() else "1000") }
    var picked by remember { mutableStateOf<List<Long>>(emptyList()) }
    var summary by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var servings by remember { mutableStateOf("4") }
    var ingName by remember { mutableStateOf("") }
    var ingAmt by remember { mutableStateOf("300") }
    val pMap = products.associateBy { it.id }
    val hMap = pantry.associateBy { it.productId }
    val statStoreId = stores.firstOrNull { it.name == BashstatPrices.STORE_NAME }?.id

    fun costOf(list: List<RecipeEntity>): Pair<Double, Int> {
        val need = mutableMapOf<Long, Double>()
        list.forEach { r ->
            ingredients.filter { it.recipeId == r.id }.forEach { i ->
                val p = pMap[i.productId] ?: return@forEach
                if (!p.excluded) need[p.id] = (need[p.id] ?: 0.0) + i.amountForBaseServings
            }
        }
        var total = 0.0
        var noPrice = 0
        need.forEach { (pid, amt) ->
            val p = pMap[pid] ?: return@forEach
            val miss = max(0.0, amt - (hMap[pid]?.quantity ?: 0.0))
            if (miss <= 0.0) return@forEach
            val all = prices.filter { it.productId == pid }
            val fact = all.filter { it.storeId != statStoreId }
            val best = (fact.ifEmpty { all }).minByOrNull { it.promoPriceRub ?: it.priceRub }
            val pack = best?.packSize?.takeIf { it > 0.0 } ?: p.defaultPackSize
            val rub = best?.promoPriceRub ?: best?.priceRub
            if (rub == null) noPrice++ else total += ceil(miss / pack).toInt() * rub
        }
        return total to noPrice
    }

    LazyColumn {
        item {
            OutlinedTextField(limitText, { limitText = it.filter(Char::isDigit) }, label = { Text("Сумма на подборку, ₽") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = {
                    val limit = limitText.toDoubleOrNull() ?: max(0.0, budgetTotal)
                    val sorted = recipes.sortedWith(compareByDescending<RecipeEntity> { it.isFavorite }.thenBy { costOf(listOf(it)).first })
                    val chosen = mutableListOf<RecipeEntity>()
                    var missing = 0
                    for (r in sorted) {
                        val (c, u) = costOf(chosen + r)
                        if (c <= limit) {
                            chosen.add(r)
                            missing = u
                        }
                    }
                    picked = chosen.map { it.id }
                    val (fin, _) = costOf(chosen)
                    summary = if (chosen.isEmpty()) "В %.0f ₽ ничего не уложилось.".format(limit)
                    else "Блюд: ${chosen.size}, упаковками: %.2f ₽ из %.0f ₽ (без цен: $missing)".format(fin, limit)
                }) { Text("Подобрать") }
                if (picked.isNotEmpty()) {
                    OutlinedButton(onClick = {
                        scope.launch {
                            picked.forEachIndexed { idx, id ->
                                val r = recipes.firstOrNull { it.id == id } ?: return@forEachIndexed
                                dao.upsertMenuEntry(MenuEntryEntity(dayOffset = idx, recipeId = r.id, servings = r.baseServings))
                            }
                            summary = "Подборка добавлена в меню."
                        }
                    }) { Text("В меню") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = {
                    scope.launch {
                        val n = StarterRecipes.install(dao, recipes, products)
                        summary = if (n > 0) "Добавлено рецептов: $n" else "База уже загружена."
                    }
                }) { Text("База рецептов") }
                OutlinedButton(onClick = {
                    scope.launch {
                        val n = BashstatPrices.loadBaseline(dao, stores, products)
                        summary = if (n < 0) "Нажмите «Цены РБ» ещё раз." else "Загружено цен РБ: $n"
                    }
                }) { Text("Цены РБ") }
                OutlinedButton(onClick = { StarterRecipes.searchWeb(context, title.ifBlank { ingName }) }) { Text("Сеть") }
            }
            if (summary.isNotEmpty()) Text(summary)
            OutlinedTextField(title, { title = it }, label = { Text("Новый рецепт") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(servings, { servings = it.filter(Char::isDigit) }, label = { Text("Порц.") }, modifier = Modifier.weight(1f))
                OutlinedTextField(ingName, { ingName = it }, label = { Text("Ингредиент") }, modifier = Modifier.weight(2f))
                OutlinedTextField(ingAmt, { ingAmt = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("г") }, modifier = Modifier.weight(1f))
            }
            Button(onClick = {
                if (title.isBlank()) return@Button
                val s = (servings.toIntOrNull() ?: 1).coerceAtLeast(1)
                val a = ingAmt.toDoubleOrNull() ?: 0.0
                scope.launch {
                    val rid = dao.upsertRecipe(RecipeEntity(title = title.trim(), baseServings = s))
                    if (ingName.isNotBlank() && a > 0.0) {
                        val pid = products.firstOrNull { it.name.equals(ingName.trim(), true) }?.id
                            ?: dao.upsertProduct(ProductEntity(name = ingName.trim(), unit = UnitType.GRAM, defaultPackSize = 900.0))
                        dao.upsertRecipeIngredient(RecipeIngredientEntity(rid, pid, a))
                    }
                    title = ""
                    ingName = ""
                }
            }) { Text("Сохранить рецепт") }
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
        }
        items(recipes) { r ->
            val (cost, noPrice) = costOf(listOf(r))
            val mark = if (r.id in picked) "✓ " else ""
            val priceText = if (noPrice > 0 && cost == 0.0) "нет цен" else "%.2f ₽".format(cost)
            Text("$mark${if (r.isFavorite) "★ " else ""}${r.title} (${r.baseServings} порц.) — $priceText")
            Row {
                TextButton(onClick = { scope.launch { dao.upsertMenuEntry(MenuEntryEntity(dayOffset = 0, recipeId = r.id, servings = r.baseServings)) } }) { Text("В меню") }
                TextButton(onClick = { scope.launch { dao.upsertRecipe(r.copy(isFavorite = !r.isFavorite)) } }) { Text(if (r.isFavorite) "Убрать ★" else "В избранное") }
}
HorizontalDivider()
}
}
}
