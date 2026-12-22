package com.debtflow.app.ui.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.debtflow.app.ui.components.AlertDialog
import com.debtflow.app.ui.components.Button
import androidx.compose.material3.Text
import com.debtflow.app.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.debtflow.app.ui.MainUiFormatting
import com.debtflow.app.ui.components.Field
import com.debtflow.app.ui.components.MoneyField
import com.debtflow.app.ui.components.PersonPicker
import com.debtflow.core.domain.model.Obligation
import com.debtflow.core.domain.model.Person

/** Adds an item when [existing] is null (person required), otherwise edits its description and amount. */
@Composable
fun ObligationDialog(
    existing: Obligation?, people: List<Person>, onDismiss: () -> Unit,
    onSave: (person: Person?, name: String, description: String, amountVnd: Long) -> Unit
) {
    var person by remember { mutableStateOf<Person?>(null) }
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }
    var amountText by remember { mutableStateOf(existing?.amountVnd?.toString().orEmpty()) }
    val amount = MainUiFormatting.parseVndInput(amountText)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Thêm khoản phải thu" else "Sửa khoản") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (existing == null) PersonPicker(people, person, name) { p, n -> person = p; name = n }
                Field(description, { description = it }, "Món", Modifier.fillMaxWidth())
                MoneyField(amountText, "Số tiền (đ)") { amountText = it }
            }
        },
        confirmButton = {
            Button(onClick = { amount?.let { onSave(person, name, description, it) } },
                enabled = amount != null && description.isNotBlank() && (existing != null || person != null || name.isNotBlank())) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}
