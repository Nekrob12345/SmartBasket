package ru.neftekamsk.smartbasket.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlin.math.max
import ru.neftekamsk.smartbasket.data.*

object RecipeGuides {
    private val localSteps = mapOf(
        "гречка с курицей" to listOf(
            "Нарежьте куриное филе кубиками, лук — мелко.",
            "Обжарьте лук и курицу на сковороде 8–10 минут.",
            "Всыпьте промытую гречку, залейте водой 1:2 и тушите 20 минут.",
            "Дайте настояться 5 минут под крышкой и подавайте."
        ),
        "рис с овощами" to listOf(
            "Натрите морковь и нарежьте лук.",
            "Пассеруйте овощи 5–7 минут до мягкости.",
            "Добавьте промытый рис и воду 1:2, варите под крышкой 18 минут.",
            "Перемешайте вилкой и разложите по тарелкам."
        ),
        "макароны по-флотски" to listOf(
            "Мелко нарежьте репчатый лук.",
            "Отварите макароны в подсоленной воде до готовности.",
            "Обжарьте лук с куриным фаршем 10–12 минут, помешивая.",
            "Соедините макароны с фаршем и прогрейте 2 минуты."
        ),
        "картофельный суп с курицей" to listOf(
            "Нарежьте картофель и курицу, натрите морковь.",
            "Варите курицу 20 минут, снимите пену, добавьте картофель и морковь.",
            "Варите ещё 15 минут до мягкости картофеля, посолите.",
            "Дайте супу настояться 10 минут и подавайте горячим."
        ),
        "овсяная каша на молоке" to listOf(
            "Отмерьте овсяные хлопья и молоко.",
            "Доведите молоко до кипения, всыпьте хлопья и варите 5–7 минут.",
            "Накройте крышкой на 3 минуты и подавайте."
        ),
        "омлет с сыром" to listOf(
            "Натрите сыр, взбейте яйца с молоком и щепоткой соли.",
            "Вылейте смесь на разогретую сковороду, готовьте под крышкой 5–6 минут.",
            "Посыпьте сыром, сложите пополам и подавайте."
        ),
        "тушёная капуста с курицей" to listOf(
            "Нашинкуйте капусту, натрите морковь, нарежьте курицу.",
            "Обжарьте курицу с морковью 7 минут.",
            "Добавьте капусту, немного воды и тушите 25 минут.",
            "Посолите по вкусу и подавайте."
        ),
        "перловка с луком и морковью" to listOf(
            "Промойте перловку, нарежьте лук и морковь.",
            "Варите перловку в воде 1:3 около 40–45 минут.",
            "Обжарьте лук и морковь 6–8 минут до золотистого цвета.",
            "Соедините крупу с овощами и подавайте."
        )
    )

    fun stepsFor(title: String): List<String> =
        PhotoCache.stepsFor(title)
            ?: localSteps[title.trim().lowercase()]
            ?: listOf(
                "Подготовьте и взвесьте ингредиенты из списка выше.",
                "Выполните тепловую обработку до готовности.",
                "Доведите блюдо до вкуса и подавайте к столу."
            )
}

@Composable
fun RecipePhoto(title: String, modifier: Modifier) {
    val url = PhotoCache.photoFor(title) ?: return
    var bmp by remember(url) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(url) { bmp = PhotoCache.load(url) }
    val img = bmp ?: return
    Image(
        bitmap = img.asImageBitmap(),
        contentDescription = title,
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(RoundedCornerShape(12.dp))
    )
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
            RecipePhoto(recipe.title, Modifier.fillMaxWidth().height(200.dp))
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
            Text("${idx + 1}. $step")
        }
    }
}
