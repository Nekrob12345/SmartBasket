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
