package com.debtflow.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.debtflow.app.ui.theme.ChiliInk
import com.debtflow.core.domain.model.Banks
import com.debtflow.core.domain.model.PayTo
import com.debtflow.core.domain.model.accountNumber
import com.debtflow.core.domain.model.foldName

/** Where [payer] wants the money; asks for the name too when nobody has been named yet. */
@Composable
fun PayToDialog(payer: String, existing: PayTo?, onDismiss: () -> Unit, onSave: (payer: String, to: PayTo?) -> Unit) {
    var name by remember { mutableStateOf(payer) }
    var bank by remember { mutableStateOf(existing?.bank) }
    var search by remember { mutableStateOf("") }
    var account by remember { mutableStateOf(existing?.account.orEmpty()) }
    var owner by remember { mutableStateOf(existing?.owner.orEmpty()) }
    val number = accountNumber(account)
    // The common ones, or whatever fits what is typed; the chosen one never disappears.
    val shown = (listOfNotNull(bank) + Banks.filter { foldName(search) in foldName(it.name) }.take(8)).distinct()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (payer.isBlank()) "Gửi tiền về đâu?" else "Gửi tiền cho $payer ở đâu?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (payer.isBlank()) Field(name, { name = it }, "Tên bạn trong app", Modifier.fillMaxWidth())
                Wrap { shown.forEach { b -> ChoiceChip(b.name, selected = b == bank) { bank = b } } }
                Field(search, { search = it }, "Tìm ngân hàng khác", Modifier.fillMaxWidth())
                Field(account, { account = it }, "Số tài khoản", Modifier.fillMaxWidth(),
                    support = if (account.isNotBlank() && number == null) "Số này chưa đúng" else null)
                Field(owner, { owner = it }, "Tên chủ tài khoản", Modifier.fillMaxWidth())
                if (existing != null) TextButton(onClick = { onDismiss(); onSave(payer, null) }) { Text("Bỏ tài khoản này", color = ChiliInk) }
            }
        },
        confirmButton = {
            Button(onClick = { onDismiss(); onSave(name, PayTo(bank!!, number!!, foldName(owner).uppercase())) },
                enabled = bank != null && number != null && name.isNotBlank()) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}
