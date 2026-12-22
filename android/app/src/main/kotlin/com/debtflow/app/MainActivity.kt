package com.debtflow.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toDrawable
import com.debtflow.app.ui.navigation.DebtFlowApp
import com.debtflow.app.ui.theme.DebtFlowTheme
import com.debtflow.app.ui.theme.Table

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val settings = (application as DebtFlowApplication).graph.settings
        setContent {
            val night = settings.dark ?: isSystemInDarkTheme()
            DebtFlowTheme(night) {
                // The clock and the window behind the app follow the app's theme, which may differ from the phone's.
                LaunchedEffect(night) {
                    val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { night }
                    enableEdgeToEdge(bars, bars)
                    window.setBackgroundDrawable(Table.toArgb().toDrawable())
                }
                DebtFlowApp()
            }
        }
    }
}
