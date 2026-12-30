package com.cputoasters.darkfader

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.cputoasters.darkfader.ui.DarkFaderScreen
import com.cputoasters.darkfader.ui.theme.DarkFaderTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        val repository = (application as DarkFaderApp).sessionRepository
        setContent {
            DarkFaderTheme {
                DarkFaderScreen(repository = repository)
            }
        }
    }
}
