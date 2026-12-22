package com.debtflow.app

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.IntentCompat
import androidx.core.graphics.drawable.toDrawable
import com.debtflow.app.ui.navigation.DebtFlowApp
import com.debtflow.app.ui.theme.DebtFlowTheme
import com.debtflow.app.ui.theme.Table

class MainActivity : ComponentActivity() {
    private val handled = setOf(Intent.ACTION_SEND, MoneyAlerts.OPEN_INCOMING)

    /** What another app shared with this one, or a tapped alert, until the screen has taken it. */
    private val shared = mutableStateOf<Intent?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        shared.value = intent.takeIf { it.action in handled }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Not again when the activity is only recreated.
        if (savedInstanceState == null) shared.value = intent.takeIf { it.action in handled }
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
                DebtFlowApp(shared.value?.getStringExtra(Intent.EXTRA_TEXT), shared.value?.let { IntentCompat.getParcelableExtra(it, Intent.EXTRA_STREAM, Uri::class.java) },
                    openIncoming = shared.value?.action == MoneyAlerts.OPEN_INCOMING) { shared.value = null }
            }
        }
    }
}
