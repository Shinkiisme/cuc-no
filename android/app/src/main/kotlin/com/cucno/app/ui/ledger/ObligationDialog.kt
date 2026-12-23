package com.cucno.app.ui.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cucno.app.ui.MainUiFormatting
import com.cucno.app.ui.components.AlertDialog
import com.cucno.app.ui.components.Button
import com.cucno.app.ui.components.Field
import com.cucno.app.ui.components.MoneyField
import com.cucno.app.ui.components.TextButton
import com.cucno.core.domain.model.Obligation

@Composable
fun ObligationDialog(existing: Obligation, onDismiss: () -> Unit, onSave: (description: String, amountVnd: Long) -> Unit) {
    var description by remember { mutableStateOf(existing.description) }
    var amountText by remember { mutableStateOf(existing.amountVnd.toString()) }
    val amount = MainUiFormatting.parseVndInput(amountText)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sửa khoản") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Field(description, { description = it }, "Món", Modifier.fillMaxWidth())
                MoneyField(amountText, "Số tiền") { amountText = it }
            }
        },
        confirmButton = { Button(onClick = { amount?.let { onSave(description, it) } }, enabled = amount != null && description.isNotBlank()) { Text("Lưu") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}
