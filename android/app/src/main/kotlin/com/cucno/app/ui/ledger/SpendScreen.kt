package com.cucno.app.ui.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cucno.app.ui.CucNoViewModel
import com.cucno.app.ui.MainUiFormatting
import com.cucno.app.ui.components.BackButton
import com.cucno.app.ui.components.Field
import com.cucno.app.ui.components.Lumps
import com.cucno.app.ui.components.MainButton
import com.cucno.app.ui.components.MoneyField
import com.cucno.app.ui.components.SectionHeader
import com.cucno.app.ui.components.SheetScreen
import com.cucno.app.ui.components.TableTitle
import com.cucno.app.ui.components.TextButton
import com.cucno.app.ui.create.PersonPickerDialog
import com.cucno.app.ui.navigation.AppNavigator
import com.cucno.core.domain.model.ME_NAME
import com.cucno.core.domain.model.MoneyVnd

/** One more thing somebody paid for. Whoever that is, the order works out who owes whom. */
@Composable
fun SpendScreen(vm: CucNoViewModel, sessionId: String, nav: AppNavigator) {
    val data by remember(sessionId) { vm.sessionData(sessionId) }.collectAsStateWithLifecycle(remember(sessionId) { vm.shownData(sessionId) })
    val everyone by vm.everyone.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var what by rememberSaveable { mutableStateOf("") }
    var amountText by rememberSaveable { mutableStateOf("") }
    var payer by rememberSaveable { mutableStateOf(ME_NAME) }
    var added by rememberSaveable { mutableStateOf(listOf<String>()) }
    var out by rememberSaveable { mutableStateOf(listOf<String>()) }
    var asking by remember { mutableStateOf<((String) -> Unit)?>(null) }

    val summary = data?.summary
    val here = summary?.let { s -> s.group?.people ?: s.personSummaries.map { it.person } }.orEmpty().map { it.displayName }
    val names = (listOf(ME_NAME) + here + added).distinctBy(String::lowercase)
    val sharers = names.filterNot { it in out }
    val amount = MainUiFormatting.parseVndInput(amountText)

    SheetScreen(header = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BackButton { nav.back() }
            TableTitle("Thêm khoản")
        }
        Spacer(Modifier.height(14.dp))
    }, footer = {
        val each = amount?.let { it / sharers.size.coerceAtLeast(1) }
        MainButton(onClick = { data?.let { d -> amount?.let { vm.addSpend(d, what, it, payer, sharers) { nav.back() } } } },
            enabled = !busy && amount != null && sharers.any { it != payer }) {
            Text(when {
                sharers.none { it != payer } -> "Chưa chọn ai"
                each == null -> "Thêm"
                sharers.size == 1 -> "Thêm, ${sharers[0]} nợ ${MoneyVnd.formatVnd(each)}"
                else -> "Thêm, mỗi người ${MoneyVnd.formatVnd(each)}"
            })
        }
    }) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(what, { what = it }, "Món", Modifier.weight(1f))
                MoneyField(amountText, "Bao nhiêu", Modifier.weight(1f)) { amountText = it }
            }
        }
        item { SectionHeader("Ai ứng?") }
        item { Lumps(names, { it == payer }, onAdd = { asking = { payer = it } }) { payer = it } }
        item {
            SectionHeader("Chia cho ai?") {
                TextButton(onClick = { out = if (sharers.isEmpty()) emptyList() else names }) { Text(if (sharers.isEmpty()) "Cả nhóm" else "Bỏ hết") }
            }
        }
        item { Lumps(names, { it !in out }, Modifier.padding(bottom = 8.dp), many = true, onAdd = { asking = { name -> out = out - name } }) { out = if (it in out) out - it else out + it } }
    }

    asking?.let { then ->
        PersonPickerDialog("Thêm người", null, everyone.filterNot { p -> names.any { it.equals(p.displayName, true) } }, null, onDismiss = { asking = null }, onPick = { name ->
            asking = null
            if (name != null) {
                val known = names.firstOrNull { it.equals(name, true) }
                if (known == null) added = added + name
                then(known ?: name)
            }
        })
    }
}
