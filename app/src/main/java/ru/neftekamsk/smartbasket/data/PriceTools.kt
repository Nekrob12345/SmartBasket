package ru.neftekamsk.smartbasket.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URLEncoder

data class CsvImportResult(
    val importedRows: Int,
    val skippedRows: Int
)

object PriceTools {
    fun openStoreSearch(context: Context, storeName: String, productName: String) {
        val encoded = URLEncoder.encode(productName, "UTF-8")
        val url = when {
            storeName.contains("Пятёрочка", ignoreCase = true) ||
                storeName.contains("Пятерочка", ignoreCase = true) ->
                "https://5ka.ru"
            storeName.contains("Магнит", ignoreCase = true) ->
                "https://magnit.ru"
            else ->
                "https://yandex.ru{URLEncoder.encode("$storeName Нефтекамск $productName цена", "UTF-8")}"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    suspend fun importCsv(
        rawCsv: String,
        dao: SmartBasketDao,
        currentStores: List<StoreEntity>,
        currentProducts: List<ProductEntity>
    ): CsvImportResult {
        val storesByName = currentStores.associateBy { it.name.trim().lowercase() }.toMutableMap()
        val productsByName = currentProducts.associateBy { it.name.trim().lowercase() }.toMutableMap()
        var imported = 0
        var skipped = 0

        rawCsv.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .forEach { line ->
                val parts = line.split(';', ',', '\t').map { it.trim() }
                if (parts.size < 5) {
                    skipped++
                    return@forEach
                }
                val storeName = parts[0]
                val productName = parts[1]
                val unit = parseUnit(parts[2])
                val packSize = parts[3].replace(',', '.').toDoubleOrNull()
                val price = parts[4].replace(',', '.').toDoubleOrNull()
                val promo = parts.getOrNull(5)?.takeIf { it.isNotBlank() }?.replace(',', '.')?.toDoubleOrNull()

                if (storeName.isBlank() || productName.isBlank() || packSize == null || packSize <= 0.0 || price == null || price < 0.0) {
                    skipped++
                    return@forEach
                }

                val storeKey = storeName.lowercase()
                val storeId = storesByName[storeKey]?.id ?: run {
                    dao.insertStores(listOf(StoreEntity(name = storeName)))
                    val placeholder = StoreEntity(id = -(storesByName.size + 1L), name = storeName)
                    storesByName[storeKey] = placeholder
                    skipped++
                    return@forEach
                }

                val prodKey = productName.lowercase()
                val productId = productsByName[prodKey]?.id ?: dao.upsertProduct(
                    ProductEntity(
                        name = productName,
                        unit = unit,
                        defaultPackSize = packSize
                    )
                ).also { newId ->
                    productsByName[prodKey] = ProductEntity(
                        id = newId,
                        name = productName,
                        unit = unit,
                        defaultPackSize = packSize
                    )
                }

                dao.upsertPrice(
                    StorePriceEntity(
                        storeId = storeId,
                        productId = productId,
                        packSize = packSize,
                        priceRub = price,
                        promoPriceRub = promo,
                        source = PriceSource.MANUAL,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
                imported++
            }

        return CsvImportResult(importedRows = imported, skippedRows = skipped)
    }

    private fun parseUnit(raw: String): UnitType = when (raw.trim().lowercase()) {
        "мл", "ml" -> UnitType.MILLILITER
        "шт", "pcs", "pc" -> UnitType.PIECE
        else -> UnitType.GRAM
    }
}
