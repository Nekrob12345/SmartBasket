package ru.neftekamsk.smartbasket.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.max
import kotlinx.coroutines.launch
import ru.neftekamsk.smartbasket.data.*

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
    val region = RegionStore.get(context) ?: "Республика Башкортостан"
    val pantry by dao.observePantry().collectAsState(initial = emptyList())
    val stores by dao.observeStores().collectAsState(initial = emptyList())
    var openedId by remember { mutableStateOf<Long?>(null) }
    val opened = recipes.firstOrNull { it.id == openedId }
    if (opened != null) {
        RecipeDetailView(
            recipe = opened,
            ingredients = ingredients,
            products = products,
            onBack = { openedId = null },
            onAddToMenu = { srv ->
                scope.launch {
                    dao.upsertMenuEntry(MenuEntryEntity(dayOffset = 0, recipeId = opened.id, servings = srv))
                    openedId = null
                }
            }
        )
        return
    }
    var limitText by remember(budgetLeft) { mutableStateOf(if (budgetLeft > 0) budgetLeft.toInt().toString() else "1000") }
    var picked by remember { mutableStateOf<List<Long>>(emptyList()) }
    var summary by remember { mutableStateOf("") }
    var webPage by remember { mutableIntStateOf(0) }
    var loadingWeb by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var servings by remember { mutableStateOf("4") }
    var ingName by remember { mutableStateOf("") }
    var ingAmt by remember { mutableStateOf("300") }
    val pMap = products.associateBy { it.id }
    val hMap = pantry.associateBy { it.productId }
    val chainNames = setOf("Пятёрочка", "Магнит", "Монетка", "Чижик", "Эссен")
    val factStoreIds = stores.filter { it.name in chainNames }.map { it.id }.toSet()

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
            val fact = all.filter { it.storeId in factStoreIds }
            val best = (fact.ifEmpty { all }).minByOrNull { it.promoPriceRub ?: it.priceRub }
            val pack = best?.packSize?.takeIf { it > 0.0 } ?: p.defaultPackSize
            val rub = best?.promoPriceRub ?: best?.priceRub
            if (rub == null) noPrice++ else total += ceil(miss / pack).toInt() * rub
        }
        return total to noPrice
    }

    LazyColumn {
        item {
            OutlinedTextField(limitText, { limitText = it.filter(Char::isDigit) }, label = { Text("Сумма, ₽") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = {
                    val limit = limitText.toDoubleOrNull() ?: max(0.0, budgetTotal)
                    val sorted = recipes.sortedWith(compareByDescending<RecipeEntity> { it.isFavorite }.thenBy { costOf(listOf(it)).first })
                    val chosen = mutableListOf<RecipeEntity>()
                    var miss = 0
                    for (r in sorted) {
                        val (c, u) = costOf(chosen + r)
                        if (c <= limit) { chosen.add(r); miss = u }
                    }
                    picked = chosen.map { it.id }
                    val (fin, _) = costOf(chosen)
                    summary = if (chosen.isEmpty()) "Пусто для %.0f ₽".format(limit)
                    else "Блюд: ${chosen.size}, %.2f ₽ (без цен: $miss)".format(fin)
                }) { Text("Подобрать") }
                if (picked.isNotEmpty()) {
                    OutlinedButton(onClick = {
                        scope.launch {
                            picked.forEachIndexed { i, id ->
                                val r = recipes.firstOrNull { it.id == id } ?: return@forEachIndexed
                                dao.upsertMenuEntry(MenuEntryEntity(dayOffset = i, recipeId = r.id, servings = r.baseServings))
                            }
                            summary = "Добавлено в меню."
                        }
                    }) { Text("В меню") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { scope.launch { summary = "Рецептов: ${StarterRecipes.install(dao, recipes, products)}" } }) { Text("База") }
                OutlinedButton(onClick = {
                    scope.launch { summary = RegionPricesLoader.loadForRegion(region, dao, stores, products) }
                }) { Text("Цены") }
            }
            if (summary.isNotEmpty()) Text(summary)
            OutlinedTextField(title, { title = it }, label = { Text("Новый рецепт") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(servings, { servings = it.filter(Char::isDigit) }, label = { Text("Порц.") }, modifier = Modifier.weight(1f))
                OutlinedTextField(ingName, { ingName = it }, label = { Text("Продукт") }, modifier = Modifier.weight(2f))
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
            }) { Text("Сохранить") }
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
        }
        itemsIndexed(recipes) { idx, r ->
            if (idx >= recipes.lastIndex && !loadingWeb && webPage < 10) {
                LaunchedEffect(webPage, recipes.size) {
                    loadingWeb = true
                    WebRecipeLoader.loadNextPage(webPage, dao, recipes, products)
                    webPage++
                    loadingWeb = false
                }
            }
            val (cost, noPrice) = costOf(listOf(r))
            val mark = if (r.id in picked) "✓ " else ""
            val priceText = if (noPrice > 0 && cost == 0.0) "нет цен" else "%.2f ₽".format(cost)
            Column(Modifier.fillMaxWidth().clickable { openedId = r.id }.padding(vertical = 4.dp)) {
                RecipePhoto(r.title, Modifier.fillMaxWidth().height(120.dp))
                Text("$mark${if (r.isFavorite) "★ " else ""}${r.title} (${r.baseServings}) — $priceText")
                Row {
                    TextButton(onClick = { openedId = r.id }) { Text("Открыть") }
                    TextButton(onClick = { scope.launch { dao.upsertMenuEntry(MenuEntryEntity(dayOffset = 0, recipeId = r.id, servings = r.baseServings)) } }) { Text("В меню") }
                    TextButton(onClick = { scope.launch { dao.upsertRecipe(r.copy(isFavorite = !r.isFavorite)) } }) { Text(if (r.isFavorite) "Убрать ★" else "★") }
                }
            }
            HorizontalDivider()
        }
    }
}
