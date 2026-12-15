package ru.neftekamsk.smartbasket.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ru.neftekamsk.smartbasket.data.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartBasketScreen(dao: SmartBasketDao) {
    val context = LocalContext.current
    var region by remember { mutableStateOf(RegionStore.get(context)) }
    if (region == null) {
        Column(Modifier.padding(16.dp).fillMaxSize()) {
            Text("Выберите регион", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(RegionStore.regions) { r ->
                    Button(
                        onClick = {
                            RegionStore.save(context, r)
                            region = r
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(r) }
                }
            }
        }
        return
    }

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

    val budgetTotal = budget?.amountRub ?: 0.0
    val budgetDays = (budget?.periodDays ?: 7).coerceAtLeast(1)
    val budgetLeft = budgetTotal - expenses.sumOf { it.totalRub }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Умная корзина") },
                actions = { TextButton(onClick = { region = null }) { Text("Регион") } }
            )
        },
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
        Column(modifier = Modifier.padding(padding).padding(16.dp).fillMaxSize()) {
            when (tab) {
                0 -> BudgetTab(dao, budget, budgetTotal, budgetDays, budgetLeft, pantry, products)
                1 -> RecipesTab(dao, budgetTotal, budgetLeft, products, recipes, ingredients, prices)
                2 -> BasketTab(context, products, recipes, ingredients, menu, pantry, prices)
                3 -> PantryTab(dao)
                4 -> StoresTab(context, dao, stores, products, recipes, ingredients, menu, pantry, prices)
            }
        }
    }
}
