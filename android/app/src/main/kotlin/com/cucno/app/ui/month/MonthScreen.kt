package com.cucno.app.ui.month

import androidx.compose.runtime.Composable
import com.cucno.app.ui.CucNoViewModel
import com.cucno.app.ui.components.BackButton
import com.cucno.app.ui.components.SheetScreen
import com.cucno.app.ui.navigation.AppNavigator
import java.time.YearMonth

/** The month's picture for the group chat. */
@Composable
fun MonthScreen(vm: CucNoViewModel, month: YearMonth, nav: AppNavigator) {
    SheetScreen(header = { BackButton { nav.back() } }) { }
}
