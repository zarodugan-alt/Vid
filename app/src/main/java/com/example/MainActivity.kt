package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.theme.TownBuilderTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.rgb(12, 27, 34)
        setContent {
            TownBuilderTheme(darkTheme = true) {
                TownLifeApp()
            }
        }
    }
}

@Composable
private fun TownLifeApp() {
    val game: TownGameViewModel = viewModel()
    val state by game.state.collectAsStateWithLifecycle()
    MaterialTheme {
        TownGameScreen(state = state, onAction = game::act, modifier = Modifier.fillMaxSize())
    }
}
