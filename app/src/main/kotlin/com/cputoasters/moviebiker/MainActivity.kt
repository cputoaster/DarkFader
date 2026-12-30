package com.cputoasters.moviebiker

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.cputoasters.moviebiker.ui.MovieBikerScreen
import com.cputoasters.moviebiker.ui.theme.MovieBikerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        val repository = (application as MovieBikerApp).sessionRepository
        setContent {
            MovieBikerTheme {
                MovieBikerScreen(repository = repository)
            }
        }
    }
}
