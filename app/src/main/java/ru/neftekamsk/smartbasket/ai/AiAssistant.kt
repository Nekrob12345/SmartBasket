package ru.neftekamsk.smartbasket.ai

import ru.neftekamsk.smartbasket.data.PantryItemEntity
import ru.neftekamsk.smartbasket.data.ProductEntity

interface AiAssistantClient {
    suspend fun ask(prompt: String): Result<String>
}

object OfflineBudgetAdvisor {
    fun suggestFromPantry(
        budgetLeftRub: Double,
        pantry: List<PantryItemEntity>,
        products: List<ProductEntity>
    ): String {
        val names = pantry
            .filter { it.quantity > 0.0 }
            .mapNotNull { item -> products.firstOrNull { it.id == item.productId }?.name }
        val pantryText = if (names.isEmpty()) {
            "Домашние запасы пока не заполнены."
        } else {
            "В наличии дома: ${names.joinToString(", ")}."
        }
        return "Остаток бюджета: %.0f ₽. %s Для онлайн-ответов ИИ укажите свой API-ключ в настройках."
            .format(budgetLeftRub, pantryText)
    }
}
