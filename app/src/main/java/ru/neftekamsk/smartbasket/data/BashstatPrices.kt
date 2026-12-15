package ru.neftekamsk.smartbasket.data

private data class StatRow(val name: String, val unit: UnitType, val pack: Double, val packRub: Double)

object BashstatPrices {
    const val STORE_NAME = "Башстат (средняя по РБ)"

    private val rows = listOf(
        StatRow("Гречка", UnitType.GRAM, 900.0, 53.81),
        StatRow("Рис", UnitType.GRAM, 900.0, 89.62),
        StatRow("Макароны", UnitType.GRAM, 450.0, 41.68),
        StatRow("Картофель", UnitType.GRAM, 2000.0, 91.60),
        StatRow("Морковь", UnitType.GRAM, 1000.0, 50.82),
        StatRow("Лук репчатый", UnitType.GRAM, 1000.0, 41.65),
        StatRow("Капуста белокочанная", UnitType.GRAM, 1500.0, 55.43),
        StatRow("Молоко", UnitType.MILLILITER, 900.0, 82.05),
        StatRow("Яйца куриные", UnitType.PIECE, 10.0, 96.09),
        StatRow("Сыр твёрдый", UnitType.GRAM, 200.0, 179.10)
    )

    suspend fun loadBaseline(
        dao: SmartBasketDao,
        stores: List<StoreEntity>,
        products: List<ProductEntity>
    ): Int {
        val statStoreId = stores.firstOrNull { it.name == STORE_NAME }?.id ?: run {
            dao.insertStores(listOf(StoreEntity(name = STORE_NAME, city = "Республика Башкортостан")))
            return -1
        }
        val prodMap = products.associate { it.name.lowercase() to it.id }.toMutableMap()
        var saved = 0
        for (row in rows) {
            val pid = prodMap[row.name.lowercase()] ?: dao.upsertProduct(
                ProductEntity(name = row.name, unit = row.unit, defaultPackSize = row.pack)
            ).also { prodMap[row.name.lowercase()] = it }
            dao.upsertPrice(
                StorePriceEntity(
                    storeId = statStoreId,
                    productId = pid,
                    packSize = row.pack,
                    priceRub = row.packRub,
                    source = PriceSource.MANUAL
                )
            )
            saved++
        }
        return saved
    }
}
