package ru.neftekamsk.smartbasket.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.max
import ru.neftekamsk.smartbasket.data.*

enum class StepArt { PREP, BOIL, FRY, BAKE, SERVE }

data class CookingStep(val text: String, val art: StepArt)

object RecipeGuides {
    private val byTitle = mapOf(
        "гречка с курицей" to listOf(
            CookingStep("Нарежьте куриное филе кубиками, лук — мелко.", StepArt.PREP),
            CookingStep("Обжарьте лук и курицу на сковороде 8–10 минут.", StepArt.FRY),
            CookingStep("Всыпьте промытую гречку, залейте водой 1:2 и тушите 20 минут.", StepArt.BOIL),
            CookingStep("Дайте настояться 5 минут под крышкой и подавайте.", StepArt.SERVE)
        ),
        "рис с овощами" to listOf(
            CookingStep("Натрите морковь и нарежьте лук.", StepArt.PREP),
            CookingStep("Пассеруйте овощи 5–7 минут до мягкости.", StepArt.FRY),
            CookingStep("Добавьте промытый рис и воду 1:2, варите под крышкой 18 минут.", StepArt.BOIL),
            CookingStep("Перемешайте вилкой и разложите по тарелкам.", StepArt.SERVE)
        ),
        "макароны по-флотски" to listOf(
            CookingStep("Мелко нарежьте репчатый лук.", StepArt.PREP),
            CookingStep("Отварите макароны в подсоленной воде до готовности.", StepArt.BOIL),
            CookingStep("Обжарьте лук с куриным фаршем 10–12 минут, помешивая.", StepArt.FRY),
            CookingStep("Соедините макароны с фаршем и прогрейте 2 минуты.", StepArt.SERVE)
        ),
        "картофельный суп с курицей" to listOf(
            CookingStep("Нарежьте картофель и курицу, натрите морковь.", StepArt.PREP),
            CookingStep("Варите курицу 20 минут, снимите пену, добавьте картофель и морковь.", StepArt.BOIL),
            CookingStep("Варите ещё 15 минут до мягкости картофеля, посолите.", StepArt.BOIL),
            CookingStep("Дайте супу настояться 10 минут и подавайте горячим.", StepArt.SERVE)
        ),
        "овсяная каша на молоке" to listOf(
            CookingStep("Отмерьте овсяные хлопья и молоко.", StepArt.PREP),
            CookingStep("Доведите молоко до кипения, всыпьте хлопья и варите 5–7 минут.", StepArt.BOIL),
            CookingStep("Накройте крышкой на 3 минуты и подавайте.", StepArt.SERVE)
        ),
        "омлет с сыром" to listOf(
            CookingStep("Натрите сыр, взбейте яйца с молоком и щепоткой соли.", StepArt.PREP),
            CookingStep("Вылейте смесь на разогретую сковороду, готовьте под крышкой 5–6 минут.", StepArt.BAKE),
            CookingStep("Посыпьте сыром, сложите пополам и подавайте.", StepArt.SERVE)
        ),
        "тушёная капуста с курицей" to listOf(
            CookingStep("Нашинкуйте капусту, натрите морковь, нарежьте курицу.", StepArt.PREP),
            CookingStep("Обжарьте курицу с морковью 7 минут.", StepArt.FRY),
            CookingStep("Добавьте капусту, немного воды и тушите 25 минут.", StepArt.BOIL),
            CookingStep("Посолите по вкусу и подавайте.", StepArt.SERVE)
        ),
        "перловка с луком и морковью" to listOf(
            CookingStep("Промойте перловку, нарежьте лук и морковь.", StepArt.PREP),
            CookingStep("Варите перловку в воде 1:3 около 40–45 минут.", StepArt.BOIL),
            CookingStep("Обжарьте лук и морковь 6–8 минут до золотистого цвета.", StepArt.FRY),
            CookingStep("Соедините крупу с овощами и подавайте.", StepArt.SERVE)
        )
    )

    fun stepsFor(title: String): List<CookingStep> =
        byTitle[title.trim().lowercase()] ?: listOf(
            CookingStep("Подготовьте и взвесьте все ингредиенты из списка выше.", StepArt.PREP),
            CookingStep("Проведите основную тепловую обработку до готовности.", StepArt.BOIL),
            CookingStep("Доведите блюдо до вкуса и подавайте к столу.", StepArt.SERVE)
        )
}

@Composable
fun StepIllustration(art: StepArt) {
    Canvas(modifier = Modifier.size(64.dp)) {
        val w = size.width
        val h = size.height
        drawRoundRect(Color(0xFFF1F5F9), cornerRadius = CornerRadius(14f, 14f))
        when (art) {
            StepArt.PREP -> {
                drawRoundRect(Color(0xFFD9A066), Offset(w * 0.14f, h * 0.56f), Size(w * 0.72f, h * 0.24f), CornerRadius(8f, 8f))
                drawCircle(Color(0xFFEF6C00), radius = w * 0.11f, center = Offset(w * 0.36f, h * 0.44f))
                drawCircle(Color(0xFF43A047), radius = w * 0.09f, center = Offset(w * 0.62f, h * 0.46f))
            }
            StepArt.BOIL -> {
                drawRoundRect(Color(0xFF546E7A), Offset(w * 0.18f, h * 0.42f), Size(w * 0.64f, h * 0.38f), CornerRadius(10f, 10f))
                drawCircle(Color(0xFF90CAF9), radius = w * 0.06f, center = Offset(w * 0.38f, h * 0.26f))
                drawCircle(Color(0xFF90CAF9), radius = w * 0.05f, center = Offset(w * 0.58f, h * 0.22f))
            }
            StepArt.FRY -> {
                drawRoundRect(Color(0xFF37474F), Offset(w * 0.14f, h * 0.54f), Size(w * 0.56f, h * 0.18f), CornerRadius(8f, 8f))
                drawRoundRect(Color(0xFF37474F), Offset(w * 0.68f, h * 0.56f), Size(w * 0.20f, h * 0.08f), CornerRadius(4f, 4f))
                drawCircle(Color(0xFFFFA726), radius = w * 0.09f, center = Offset(w * 0.42f, h * 0.44f))
            }
            StepArt.BAKE -> {
                drawRoundRect(Color(0xFFFFD54F), Offset(w * 0.18f, h * 0.44f), Size(w * 0.64f, h * 0.30f), CornerRadius(18f, 18f))
                drawCircle(Color(0xFFFF7043), radius = w * 0.08f, center = Offset(w * 0.50f, h * 0.58f))
            }
            StepArt.SERVE -> {
                drawCircle(Color(0xFFFFFFFF), radius = w * 0.32f, center = Offset(w * 0.50f, h * 0.54f))
                drawCircle(Color(0xFF66BB6A), radius = w * 0.16f, center = Offset(w * 0.50f, h * 0.54f))
            }
        }
    }
}

@Composable
fun RecipeDetailView(
    recipe: RecipeEntity,
    ingredients: List<RecipeIngredientEntity>,
    products: List<ProductEntity>,
    onBack: () -> Unit,
    onAddToMenu: (Int) -> Unit
) {
    var servings by remember(recipe.id) { mutableIntStateOf(max(1, recipe.baseServings)) }
    val pMap = products.associateBy { it.id }
    val recipeIngs = ingredients.filter { it.recipeId == recipe.id }
    val factor = servings.toDouble() / max(1, recipe.baseServings)
    val steps = RecipeGuides.stepsFor(recipe.title)

    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            TextButton(onClick = onBack) { Text("← Назад к рецептам") }
            Text(recipe.title, style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { if (servings > 1) servings-- }) { Text("−") }
                Text("Порций: $servings", modifier = Modifier.padding(top = 10.dp))
                OutlinedButton(onClick = { servings++ }) { Text("+") }
                Button(onClick = { onAddToMenu(servings) }) { Text("В меню") }
            }
            HorizontalDivider()
            Text("Ингредиенты", style = MaterialTheme.typography.titleMedium)
        }
        itemsIndexed(recipeIngs) { _, ing ->
            val p = pMap[ing.productId]
            val qty = ing.amountForBaseServings * factor
            val label = if (p != null) "${p.name}: %.0f ${p.unit.label}".format(qty) else "Позиция: %.0f".format(qty)
            Text("• $label")
        }
        item {
            HorizontalDivider()
            Text("Пошаговое приготовление", style = MaterialTheme.typography.titleMedium)
        }
        itemsIndexed(steps) { idx, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StepIllustration(step.art)
                Text("${idx + 1}. ${step.text}", modifier = Modifier.weight(1f))
            }
        }
    }
}
