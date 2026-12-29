package com.cucno.app.ui.ledger

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.cucno.app.SpentAsk
import com.cucno.app.ui.CucNoViewModel
import com.cucno.app.ui.components.Buddy
import com.cucno.app.ui.components.ConfirmDialog
import com.cucno.app.ui.components.Offer
import com.cucno.app.ui.components.TextButton
import com.cucno.app.ui.navigation.AppNavigator
import com.cucno.core.domain.model.ME_NAME
import com.cucno.core.domain.model.MoneyVnd
import com.cucno.core.domain.model.SplitMode

private const val OfferedForMillis = 12 * 3_600_000L

/** "Vừa trả 600k. Ai ăn cùng?", for as long as nobody has answered. */
@Composable
fun SpentOffer(vm: CucNoViewModel, nav: AppNavigator) {
    val spent = vm.settings.spent ?: return
    if (System.currentTimeMillis() - spent.atMillis > OfferedForMillis) {
        LaunchedEffect(spent) { vm.settings.spent = null }
        return
    }
    val context = LocalContext.current
    var picking by remember { mutableStateOf(false) }
    Column {
        Offer("Vừa trả ${MoneyVnd.formatVnd(spent.amountVnd)}", "Ai ăn cùng?", "Chọn", { picking = true }) { Buddy(6, 50.dp) }
        TextButton(onClick = { SpentAsk(context).answered(spent.atMillis) }, modifier = Modifier.align(Alignment.End)) { Text("Của tôi") }
    }
    if (picking) SpentScan(vm, nav, spent.amountVnd) { picking = false }
}

/** Writing it down is what gets forgotten, so once there is an order the phone offers to notice payments by itself. Made once. */
@Composable
fun ListenOffer(vm: CucNoViewModel, nav: AppNavigator) = Column {
    Offer("Khỏi sợ quên ghi", "Trả tiền xong, máy tự hỏi ai ăn cùng", "Bật", { vm.settings.listenHintSeen = true; nav.tab("settings") }) { Buddy(6, 50.dp) }
    TextButton(onClick = { vm.settings.listenHintSeen = true }, modifier = Modifier.align(Alignment.End)) { Text("Thôi") }
}

/** Off to the camera with the amount filled in, after asking when that would throw away an order being written. */
@Composable
fun SpentScan(vm: CucNoViewModel, nav: AppNavigator, amountVnd: Long, onDone: () -> Unit) {
    val unfinished = remember(amountVnd) {
        val d = vm.split.value
        // What an earlier visit filled in for this same payment is nothing to lose.
        !d.isBlank && !(d.mode == SplitMode.EQUAL && d.rows.all { it.personName.isBlank() && it.amountText.isBlank() } &&
            d.title.isBlank() && d.payerName == ME_NAME &&
            d.equalTotalText == amountVnd.toString() && d.equalNames == listOf(ME_NAME))
    }
    val go = { vm.startSpent(amountVnd); nav.scan() }
    if (unfinished) ConfirmDialog("Đang có đơn viết dở", "Ghi khoản mới thì đơn đó mất.", "Ghi khoản mới", onDone, go)
    else LaunchedEffect(amountVnd) { go(); onDone() }
}
