package com.cucno.app.ui.ledger

import androidx.compose.runtime.Composable
import com.cucno.app.ui.CucNoViewModel
import com.cucno.app.ui.components.BackButton
import com.cucno.app.ui.components.SheetScreen
import com.cucno.app.ui.navigation.AppNavigator

@Composable
fun SpendScreen(vm: CucNoViewModel, sessionId: String, nav: AppNavigator) {
    SheetScreen(header = { BackButton { nav.back() } }) { }
}
