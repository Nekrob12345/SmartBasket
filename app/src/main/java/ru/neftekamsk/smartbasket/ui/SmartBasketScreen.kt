package ru.neftekamsk.smartbasket.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.neftekamsk.smartbasket.ai.OfflineBudgetAdvisor
import ru.neftekamsk.smartbasket.data.*
import ru.neftekamsk.smartbasket.domain.BasketCalculator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartBasketScreen(dao: SmartBasketDao) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Бюджет", "Корзина", "Запасы", "Магазины", "ИИ")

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
                    var budgetInput by remember(budgetTotal) {
                        mutableStateOf(if (budgetTotal > 0) budgetTotal.toInt().toString() else "")
                    }
                    var membersInput by remember(budget?.familyMembers) {
                        mutableStateOf((budget?.familyMembers ?: 2).toString())
                    }
                    Text("Остаток бюджета: %.2f ₽".format(budgetLeft), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = budgetInput,
                        onValueChange = { budgetInput = it.filter(Char::isDigit) },
                        label = { Text("Бюджет, ₽") },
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
                        val people = (membersInput.toIntOrNull() ?: 1).coerceAtLeast(1)
                        scope.launch {
                            dao.saveBudget(
                                BudgetSettings(
                                    amountRub = amount,
                                    periodType = PeriodType.WEEK,
                                    periodDays = 7,
                                    familyMembers = people
                                )
                            )
                        }
                    }) {
                        Text("Сохранить бюджет")
                    }
                }

                1 -> {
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
                                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                            }
                        }
                    }
                }

                2 -> {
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

                3 -> {
                    Text("Официальных публичных API цен нет — цены вводятся вручную и хранятся локально.")
                    Spacer(Modifier.height(8.dp))
                    val comparison = BasketCalculator.compareStores(
                        stores, products, recipes, ingredients, menu, pantry, prices
                    )
                    LazyColumn {
                        items(comparison) { item ->
                            Text(
                                "${item.store.name}: %.2f ₽ (без цены позиций: ${item.missingPricesCount}, выгода по акциям: %.2f ₽)"
                                    .format(item.totalRub, item.promoSavingsRub)
                            )
                            HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        }
                    }
                }

                4 -> {
                    Text(OfflineBudgetAdvisor.suggestFromPantry(budgetLeft, pantry, products))
                }
            }
        }
    }
}
