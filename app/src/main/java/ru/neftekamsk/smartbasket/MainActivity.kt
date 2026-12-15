package ru.neftekamsk.smartbasket

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import ru.neftekamsk.smartbasket.data.AppDatabase
import ru.neftekamsk.smartbasket.ui.SmartBasketScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = AppDatabase.get(this)
        setContent {
            SmartBasketScreen(dao = db.dao())
        }
    }
}
