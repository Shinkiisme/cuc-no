package com.debtflow.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

private val DebtFlowLightColors = lightColorScheme(
    primary = Color(0xFF006954),
    onPrimary = Color(0xFFF5FAF6),
    primaryContainer = Color(0xFFDBF1E8),
    onPrimaryContainer = Color(0xFF112D34),
    secondary = Color(0xFF885311),
    secondaryContainer = Color(0xFFFFF2D7),
    background = Color(0xFFF5FAF6),
    surface = Color(0xFFFFFFFF),
    onBackground = Color(0xFF112D34),
    onSurface = Color(0xFF112D34),
    outline = Color(0xFFCBD7D5)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = DebtFlowLightColors) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "DebtFlow MVP",
                            style = MaterialTheme.typography.headlineSmall
                        )
                    }
                }
            }
        }
    }
}
