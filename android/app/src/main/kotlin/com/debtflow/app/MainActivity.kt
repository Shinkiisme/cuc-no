package com.debtflow.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.debtflow.app.ui.navigation.DebtFlowApp
import com.debtflow.app.ui.theme.DebtFlowTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { DebtFlowTheme { DebtFlowApp() } }
    }
}
