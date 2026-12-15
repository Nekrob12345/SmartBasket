package ru.neftekamsk.smartbasket.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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

    Text("Остаток: %.2f ₽ (%.2f ₽/день)".format(budgetLeft, budgetLeft / d))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PeriodType.entries.forEach { p ->
            FilterChip(
                selected = period == p,
                onClick = {
                    period = p
                    days = when (p) { PeriodType.WEEK -> "7"; PeriodType.MONTH -> "30"; PeriodType.CUSTOM -> days }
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
