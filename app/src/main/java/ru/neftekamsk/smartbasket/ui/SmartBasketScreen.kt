package ru.neftekamsk.smartbasket.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import ru.neftekamsk.smartbasket.domain.BasketCalculator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartBasketScreen(dao: SmartBasketDao) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Бюджет", "Рецепты", "Корзина", "Запасы", "Магазины")

    val budget by dao.observeBudget().collectAsState(initial = null)
    val products by dao.observeProducts().collectAsState(initial = emptyList())
    val pantry by dao.observePantry().collectAsState(initial = emptyList())
    val recipes by dao.observeRecipes().collectAsState(initial = emptyList())
    val ingredients by dao.observeRecipeIngredients().collectAsState(initial = emptyList())
    val menu by dao.observeMenu().collectAsState(initial = emptyList())
    val stores by dao.observeStores().collectAsState(initial = emptyList())
    val prices by dao.observePrices().collectAsState(initial = emptyList())
    val expenses by dao.observeExpenses().collectAsState(initial = emptyList())

    val spent = expenses.sumOf { it.totalRub }
    val budgetTotal = budget?.amountRub ?: 0.0
    val budgetDays = (budget?.periodDays ?: 7).coerceAtLeast(1)
    val budgetLeft = budgetTotal - spent

    Scaffold(
        topBar = { TopAppBar(title = { Text("Умная корзина · Нефтекамск") }) },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, title ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        icon = { Text(title.take(1)) },
                        label = { Text(title) }
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .fillMaxSize()
        ) {
            when (tab) {
                0 -> {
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

                1 -> {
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
                            val prod = productMap[ing.productId] ?: continue
                            val bestPrice = prices
                                .filter { it.productId == prod.id }
                                .minByOrNull { it.promoPriceRub ?: it.priceRub }
                            val packSize = bestPrice?.packSize?.takeIf { it > 0.0 } ?: prod.defaultPackSize
                            val packs = ceil(max(0.0, ing.amountForBaseServings) / packSize).toInt()
                            val unitRub = bestPrice?.promoPriceRub ?: bestPrice?.priceRub
                            if (unitRub != null) {
                                hasAnyPrice = true
                                total += packs * unitRub
                            }
                        }
                        return if (hasAnyPrice) total else null
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = onlyInBudget,
                            onClick = { onlyInBudget = !onlyInBudget },
                            label = { Text("Укладываются в остаток %.0f ₽".format(budgetLeft)) }
                        )
                    }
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
2 -> {
val lines = BasketCalculator.buildShoppingList(
products, recipes, ingredients, menu, pantry, prices, null
)
if (lines.isEmpty()) {
Text("Список покупок пуст. Добавьте рецепты в меню.")
} else {
LazyColumn {
items(lines) { line ->
Text(
"${line.product.name}: нужно ${line.missingAmount} ${line.product.unit.label}, " +
"упаковок: ${line.packsToBuy} × ${line.packSizeUsed} ${line.product.unit.label}"
)
Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
TextButton(onClick = {
PriceTools.openStoreSearch(context, "Пятёрочка", line.product.name)
}) {
Text("Найти в Пятёрочке")
}
TextButton(onClick = {
PriceTools.openStoreSearch(context, "Магнит", line.product.name)
}) {
Text("Найти в Магните")
}
}
HorizontalDivider(Modifier.padding(vertical = 6.dp))
}
}
}
}
3 -> {
var name by remember { mutableStateOf("") }
var qty by remember { mutableStateOf("") }
var pack by remember { mutableStateOf("900") }
OutlinedTextField(
value = name,
onValueChange = { name = it },
label = { Text("Продукт (например, Рис)") },
modifier = Modifier.fillMaxWidth()
)
Spacer(Modifier.height(8.dp))
OutlinedTextField(
value = qty,
onValueChange = { qty = it.filter { ch -> ch.isDigit() || ch == '.' } },
label = { Text("Остаток дома, г") },
modifier = Modifier.fillMaxWidth()
)
Spacer(Modifier.height(8.dp))
OutlinedTextField(
value = pack,
onValueChange = { pack = it.filter { ch -> ch.isDigit() || ch == '.' } },
label = { Text("Размер упаковки в магазине, г") },
modifier = Modifier.fillMaxWidth()
)
Spacer(Modifier.height(8.dp))
Button(onClick = {
val q = qty.toDoubleOrNull() ?: return@Button
val p = pack.toDoubleOrNull()?.takeIf { it > 0 } ?: 1.0
if (name.isBlank()) return@Button
scope.launch {
val id = dao.upsertProduct(
ProductEntity(
name = name.trim(),
unit = UnitType.GRAM,
defaultPackSize = p
)
)
dao.upsertPantryItem(PantryItemEntity(productId = id, quantity = q))
name = ""
qty = ""
}
}) {
Text("Добавить в запасы")
}
}
4 -> {
var selectedStoreId by remember(stores) {
mutableStateOf(stores.firstOrNull()?.id)
}
var priceProduct by remember { mutableStateOf("") }
var pricePack by remember { mutableStateOf("900") }
var priceRegular by remember { mutableStateOf("") }
var pricePromo by remember { mutableStateOf("") }
var csvText by remember { mutableStateOf("") }
var importStatus by remember { mutableStateOf("") }
val csvPicker = rememberLauncherForActivityResult(
contract = ActivityResultContracts.GetContent()
) { uri ->
if (uri != null) {
val text = runCatching {
context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
}.getOrDefault("")
csvText = text
}
}
LazyColumn {
item {
Text("Закрытые API «Пятёрочки» и «Магнита» недоступны: используйте быстрый поиск, ручной ввод или импорт CSV.")
Spacer(Modifier.height(8.dp))
Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
stores.take(3).forEach { store ->
FilterChip(
selected = selectedStoreId == store.id,
onClick = { selectedStoreId = store.id },
label = { Text(store.name) }
)
}
}
Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
stores.drop(3).forEach { store ->
FilterChip(
selected = selectedStoreId == store.id,
onClick = { selectedStoreId = store.id },
label = { Text(store.name) }
)
}
}
Spacer(Modifier.height(6.dp))
OutlinedTextField(
value = priceProduct,
onValueChange = { priceProduct = it },
label = { Text("Товар") },
modifier = Modifier.fillMaxWidth()
)
Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
Button(onClick = {
if (priceProduct.isNotBlank()) {
PriceTools.openStoreSearch(context, "Пятёрочка", priceProduct)
}
}) {
Text("Поиск Пятёрочка")
}
Button(onClick = {
if (priceProduct.isNotBlank()) {
PriceTools.openStoreSearch(context, "Магнит", priceProduct)
}
}) {
Text("Поиск Магнит")
}
}
Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
OutlinedTextField(
value = pricePack,
onValueChange = { pricePack = it.filter { ch -> ch.isDigit() || ch == '.' } },
label = { Text("Упаковка, г") },
modifier = Modifier.weight(1f)
)
OutlinedTextField(
value = priceRegular,
onValueChange = { priceRegular = it.filter { ch -> ch.isDigit() || ch == '.' } },
label = { Text("Цена, ₽") },
modifier = Modifier.weight(1f)
)
OutlinedTextField(
value = pricePromo,
onValueChange = { pricePromo = it.filter { ch -> ch.isDigit() || ch == '.' } },
label = { Text("Акция, ₽") },
modifier = Modifier.weight(1f)
)
}
Spacer(Modifier.height(6.dp))
Button(onClick = {
val storeId = selectedStoreId ?: return@Button
val pack = pricePack.toDoubleOrNull()?.takeIf { it > 0 } ?: return@Button
val regular = priceRegular.toDoubleOrNull() ?: return@Button
val promo = pricePromo.toDoubleOrNull()
if (priceProduct.isBlank()) return@Button
scope.launch {
val existing = products.firstOrNull {
it.name.equals(priceProduct.trim(), ignoreCase = true)
}
val prodId = existing?.id ?: dao.upsertProduct(
ProductEntity(
name = priceProduct.trim(),
unit = UnitType.GRAM,
defaultPackSize = pack
)
)
dao.upsertPrice(
StorePriceEntity(
storeId = storeId,
productId = prodId,
packSize = pack,
priceRub = regular,
promoPriceRub = promo,
source = PriceSource.MANUAL,
updatedAtMillis = System.currentTimeMillis()
)
)
importStatus = "Сохранено: ${priceProduct.trim()}"
}
}) {
Text("Сохранить цену")
}
Spacer(Modifier.height(10.dp))
Text("Импорт CSV: Магазин;Продукт;г;Упаковка;Цена;Акция")
OutlinedTextField(
value = csvText,
onValueChange = { csvText = it },
label = { Text("Строки CSV") },
modifier = Modifier.fillMaxWidth().height(90.dp)
)
Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
OutlinedButton(onClick = { csvPicker.launch("text/*") }) {
Text("Выбрать CSV-файл")
}
Button(onClick = {
scope.launch {
val res = PriceTools.importCsv(csvText, dao, stores, products)
importStatus = "Импортировано: ${res.importedRows}, пропущено: ${res.skippedRows}"
}
}) {
Text("Импортировать")
}
}
if (importStatus.isNotEmpty()) {
Spacer(Modifier.height(4.dp))
Text(importStatus)
}
Spacer(Modifier.height(10.dp))
}
val comparison = BasketCalculator.compareStores(
stores, products, recipes, ingredients, menu, pantry, prices
)
items(comparison) { item ->
Text(
"${item.store.name}: %.2f ₽ (без цены позиций: ${item.missingPricesCount}, выгода по акциям: %.2f ₽)"
.format(item.totalRub, item.promoSavingsRub)
)
HorizontalDivider(Modifier.padding(vertical = 6.dp))
}
}
}
}
}
}
}
