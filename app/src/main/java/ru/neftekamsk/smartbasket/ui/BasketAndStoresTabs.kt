package ru.neftekamsk.smartbasket.ui

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.neftekamsk.smartbasket.data.*
import ru.neftekamsk.smartbasket.domain.BasketCalculator

@Composable
fun BasketTab(
    context: Context,
    products: List<ProductEntity>,
    recipes: List<RecipeEntity>,
    ingredients: List<RecipeIngredientEntity>,
    menu: List<MenuEntryEntity>,
    pantry: List<PantryItemEntity>,
    prices: List<StorePriceEntity>
) {
    val lines = BasketCalculator.buildShoppingList(products, recipes, ingredients, menu, pantry, prices, null)
    if (lines.isEmpty()) {
        Text("Список покупок пуст. Добавьте рецепты в меню.")
        return
    }
    LazyColumn {
        items(lines) { line ->
            Text("${line.product.name}: ${line.missingAmount} ${line.product.unit.label}, упаковок: ${line.packsToBuy} × ${line.packSizeUsed}")
            Row {
                TextButton(onClick = { PriceTools.openStoreSearch(context, "Пятёрочка", line.product.name) }) { Text("Пятёрочка") }
                TextButton(onClick = { PriceTools.openStoreSearch(context, "Магнит", line.product.name) }) { Text("Магнит") }
            }
            HorizontalDivider()
        }
    }
}

@Composable
fun PantryTab(dao: SmartBasketDao) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var qty by remember { mutableStateOf("") }
    var pack by remember { mutableStateOf("900") }
    OutlinedTextField(name, { name = it }, label = { Text("Продукт") }, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(qty, { qty = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Остаток, г") }, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(pack, { pack = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Упаковка, г") }, modifier = Modifier.fillMaxWidth())
    Button(onClick = {
        val q = qty.toDoubleOrNull() ?: return@Button
        val p = pack.toDoubleOrNull()?.takeIf { it > 0 } ?: 1.0
        if (name.isBlank()) return@Button
        scope.launch {
            val id = dao.upsertProduct(ProductEntity(name = name.trim(), unit = UnitType.GRAM, defaultPackSize = p))
            dao.upsertPantryItem(PantryItemEntity(productId = id, quantity = q))
            name = ""
            qty = ""
        }
    }) { Text("Добавить в запасы") }
}

@Composable
fun StoresTab(
    context: Context,
    dao: SmartBasketDao,
    stores: List<StoreEntity>,
    products: List<ProductEntity>,
    recipes: List<RecipeEntity>,
    ingredients: List<RecipeIngredientEntity>,
    menu: List<MenuEntryEntity>,
    pantry: List<PantryItemEntity>,
    prices: List<StorePriceEntity>
) {
    val scope = rememberCoroutineScope()
    var storeId by remember(stores) { mutableStateOf(stores.firstOrNull()?.id) }
    var product by remember { mutableStateOf("") }
    var pack by remember { mutableStateOf("900") }
    var regular by remember { mutableStateOf("") }
    var promo by remember { mutableStateOf("") }
    var csv by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            csv = runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty() }.getOrDefault("")
        }
    }
    val comparison = BasketCalculator.compareStores(stores, products, recipes, ingredients, menu, pantry, prices)
    LazyColumn {
        item {
            Row {
                stores.forEach { s ->
                    FilterChip(selected = storeId == s.id, onClick = { storeId = s.id }, label = { Text(s.name.take(5)) })
                }
            }
            OutlinedTextField(product, { product = it }, label = { Text("Товар") }, modifier = Modifier.fillMaxWidth())
            Row {
                TextButton(onClick = { if (product.isNotBlank()) PriceTools.openStoreSearch(context, "Пятёрочка", product) }) { Text("Поиск 5ка") }
                TextButton(onClick = { if (product.isNotBlank()) PriceTools.openStoreSearch(context, "Магнит", product) }) { Text("Поиск Магнит") }
            }
            Row {
                OutlinedTextField(pack, { pack = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Вес") }, modifier = Modifier.weight(1f))
                OutlinedTextField(regular, { regular = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Цена") }, modifier = Modifier.weight(1f))
                OutlinedTextField(promo, { promo = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Акция") }, modifier = Modifier.weight(1f))
            }
            Button(onClick = {
                val sid = storeId ?: return@Button
                val p = pack.toDoubleOrNull()?.takeIf { it > 0 } ?: return@Button
                val r = regular.toDoubleOrNull() ?: return@Button
                if (product.isBlank()) return@Button
                scope.launch {
                    val pid = products.firstOrNull { it.name.equals(product.trim(), true) }?.id
                        ?: dao.upsertProduct(ProductEntity(name = product.trim(), unit = UnitType.GRAM, defaultPackSize = p))
                    dao.upsertPrice(StorePriceEntity(sid, pid, p, r, promo.toDoubleOrNull()))
                    status = "Сохранено: ${product.trim()}"
                }
            }) { Text("Сохранить цену") }
            OutlinedTextField(csv, { csv = it }, label = { Text("CSV: Магазин;Товар;г;Вес;Цена;Акция") }, modifier = Modifier.fillMaxWidth())
            Row {
                OutlinedButton(onClick = { picker.launch("text/*") }) { Text("Файл CSV") }
                Button(onClick = {
                    scope.launch {
                        val res = PriceTools.importCsv(csv, dao, stores, products)
                        status = "Ок: ${res.importedRows}, пропуск: ${res.skippedRows}"
                    }
                }) { Text("Импорт") }
            }
            if (status.isNotEmpty()) Text(status)
        }
        items(comparison) { item ->
            Text("${item.store.name}: %.2f ₽ (без цены: ${item.missingPricesCount}, скидка: %.2f ₽)".format(item.totalRub, item.promoSavingsRub))
            HorizontalDivider()
        }
    }
}
