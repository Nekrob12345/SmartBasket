package ru.neftekamsk.smartbasket.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        BudgetSettings::class,
        ProductEntity::class,
        PantryItemEntity::class,
        RecipeEntity::class,
        RecipeIngredientEntity::class,
        MenuEntryEntity::class,
        StoreEntity::class,
        StorePriceEntity::class,
        ShoppingCheckEntity::class,
        ExpenseEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): SmartBasketDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "smart_basket.db"
                ).addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(Dispatchers.IO).launch {
                            get(context).dao().insertStores(
                                listOf(
                                    StoreEntity(name = "Пятёрочка"),
                                    StoreEntity(name = "Магнит"),
                                    StoreEntity(name = "Монетка"),
                                    StoreEntity(name = "Чижик"),
                                    StoreEntity(name = "Эссен")
                                )
                            )
                        }
                    }
                }).build().also { instance = it }
            }
    }
}
