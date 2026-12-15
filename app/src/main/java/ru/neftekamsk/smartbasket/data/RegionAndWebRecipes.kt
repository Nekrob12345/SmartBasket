package ru.neftekamsk.smartbasket.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

object RegionStore {
    private const val PREFS = "smart_basket_region"
    private const val KEY_REGION = "region"

    val regions = listOf(
        "Республика Башкортостан",
        "Республика Татарстан",
        "Удмуртская Республика",
        "Пермский край",
        "Свердловская область",
        "Челябинская область",
        "Москва",
        "Санкт-Петербург"
    )

    fun get(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_REGION, null)

    fun save(context: Context, region: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_REGION, region).apply()
    }
}

object PhotoCache {
    private val cache = LruCache<String, Bitmap>(40)
    private val recipePhotos = mutableMapOf<String, String>()
    private val recipeSteps = mutableMapOf<String, List<String>>()

    fun putMeta(title: String, photoUrl: String?, steps: List<String>) {
        val key = title.trim().lowercase()
        if (!photoUrl.isNullOrBlank()) recipePhotos[key] = photoUrl
        if (steps.isNotEmpty()) recipeSteps[key] = steps
    }

    fun photoFor(title: String): String? = recipePhotos[title.trim().lowercase()]
    fun stepsFor(title: String): List<String>? = recipeSteps[title.trim().lowercase()]

    suspend fun load(url: String): Bitmap? = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim().replace("http://", "https://")
        if (!cleanUrl.startsWith("https://")) return@withContext null
        cache.get(cleanUrl)?.let { return@withContext it }
        runCatching {
            val conn = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "SmartBasketAndroid/1.0")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return@runCatching null
            }
            val bytes = conn.inputStream.use { it.readBytes() }
            conn.disconnect()
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also { cache.put(cleanUrl, it) }
        }.getOrNull()
    }
}

object WebRecipeLoader {
    private val letters = listOf('c', 'b', 'p', 's', 'm', 'a', 'f', 'l', 'r', 't')

    suspend fun loadNextPage(
        page: Int,
        dao: SmartBasketDao,
        existingRecipes: List<RecipeEntity>,
        existingProducts: List<ProductEntity>
    ): Int = withContext(Dispatchers.IO) {
        runCatching {
            val ch = letters.getOrNull(page) ?: return@runCatching 0
            val endpoint = "https://themealdb.com"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "SmartBasketAndroid/1.0")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return@runCatching 0
            }
            val jsonText = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            if (!jsonText.trimStart().startsWith("{")) return@runCatching 0

            val meals: JSONArray = JSONObject(jsonText).optJSONArray("meals") ?: return@runCatching 0
            val titles = existingRecipes.map { it.title.lowercase() }.toMutableSet()
            val prodIds = existingProducts.associate { it.name.lowercase() to it.id }.toMutableMap()
            var added = 0

            for (i in 0 until minOf(meals.length(), 6)) {
                val m = meals.optJSONObject(i) ?: continue
                val title = m.optString("strMeal").trim()
                if (title.isEmpty() || !titles.add(title.lowercase())) continue
                val thumb = m.optString("strMealThumb").trim().takeIf { it.startsWith("http") }
                val rawInstr = m.optString("strInstructions")
                    .split('\n', '\r')
                    .map { it.trim() }
                    .filter { it.length > 15 }
                PhotoCache.putMeta(title, thumb, rawInstr)

                val rid = dao.upsertRecipe(RecipeEntity(title = title, baseServings = 4))
                for (k in 1..12) {
                    val ingName = m.optString("strIngredient$k").trim()
                    if (ingName.isEmpty() || ingName.equals("null", true)) continue
                    val key = ingName.lowercase()
                    val pid = prodIds[key] ?: dao.upsertProduct(
                        ProductEntity(name = ingName, unit = UnitType.GRAM, defaultPackSize = 500.0)
                    ).also { prodIds[key] = it }
                    dao.upsertRecipeIngredient(RecipeIngredientEntity(rid, pid, 200.0))
                }
                added++
            }
            added
        }.getOrDefault(0)
    }
}
