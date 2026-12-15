package ru.neftekamsk.smartbasket.data

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

object RegionPricesLoader {
    private const val PRICES_URL =
        "https://raw.githubusercontent.com/Nekrob12345/SmartBasket/refs/heads/main/prices.json"

    suspend fun loadForRegion(
        region: String,
        dao: SmartBasketDao,
        stores: List<StoreEntity>,
        products: List<ProductEntity>
    ): String = withContext(Dispatchers.IO) {
        val raw = runCatching {
            val conn = (URL(PRICES_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 7000
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        }.getOrNull()

        val block = raw?.let {
            runCatching { JSONObject(it).optJSONObject("regions")?.optJSONObject(region) }.getOrNull()
        }

        if (block == null) {
            return@withContext if (region == "Республика Башкортостан") {
                val n = BashstatPrices.loadBaseline(dao, stores, products)
                if (n < 0) "Нажмите «Цены» ещё раз" else "Локальный справочник РБ: $n"
            } else {
                "Для региона «$region» нет данных в prices.json"
            }
        }

        val storeName = block.optString("source").ifBlank { "Средние ($region)" }
        val updated = block.optString("updated")
        val storeId = stores.firstOrNull { it.name == storeName }?.id ?: run {
            dao.insertStores(listOf(StoreEntity(name = storeName, city = region)))
            return@withContext "Справочник создан — нажмите «Цены» ещё раз"
        }

        val items = block.optJSONArray("items") ?: return@withContext "Список цен пуст"
        val prodMap = products.associate { it.name.lowercase() to it.id }.toMutableMap()
        var saved = 0

        for (i in 0 until items.length()) {
            val row = items.getJSONObject(i)
            val name = row.optString("name").trim()
            val pack = row.optDouble("pack", 0.0)
            val price = row.optDouble("price", -1.0)
            if (name.isEmpty() || pack <= 0.0 || price < 0.0) continue
            val unit = when (row.optString("unit").trim().lowercase()) {
                "мл", "ml" -> UnitType.MILLILITER
                "шт", "pcs" -> UnitType.PIECE
                else -> UnitType.GRAM
            }
            val pid = prodMap[name.lowercase()] ?: dao.upsertProduct(
                ProductEntity(name = name, unit = unit, defaultPackSize = pack)
            ).also { prodMap[name.lowercase()] = it }
            dao.upsertPrice(
                StorePriceEntity(
                    storeId = storeId,
                    productId = pid,
                    packSize = pack,
                    priceRub = price,
                    source = PriceSource.MANUAL
                )
            )
            saved++
        }
        val dateNote = if (updated.isNotBlank()) " от $updated" else ""
        "Загружено цен ($region): $saved$dateNote"
    }
}
