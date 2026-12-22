package com.debtflow.app.ui.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.debtflow.app.ui.MainUiFormatting
import com.debtflow.app.ui.components.PersonPicker
import com.debtflow.app.ui.theme.TabularNumbers
import com.debtflow.core.domain.model.MoneyVnd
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
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (existing == null) PersonPicker(people, person, name) { p, n -> person = p; name = n }
                OutlinedTextField(description, { description = it }, label = { Text("Món") }, singleLine = true)
                OutlinedTextField(amountText, { amountText = it.filter(Char::isDigit) }, label = { Text("Số tiền (đ)") }, singleLine = true,
                    textStyle = TabularNumbers, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    supportingText = { amount?.let { Text(MoneyVnd.formatVnd(it), style = TabularNumbers) } })
            }
        },
        confirmButton = {
            Button(onClick = { amount?.let { onSave(person, name, description, it) } },
                enabled = amount != null && description.isNotBlank() && (existing != null || person != null || name.isNotBlank())) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}
