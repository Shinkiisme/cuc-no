package com.debtflow.app.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.debtflow.app.ui.reconcile.FlowRow2
import com.debtflow.core.domain.model.Person

/** Saved people as chips (aliases tell namesakes apart) plus a field for a new name. */
@Composable
fun PersonPicker(people: List<Person>, selected: Person?, typedName: String, onChange: (Person?, String) -> Unit) {
    FlowRow2 {
        people.forEach { p ->
            FilterChip(selected = p.id == selected?.id, onClick = { onChange(p, "") },
                label = { Text(if (people.count { it.displayName.equals(p.displayName, true) } > 1)
                    (listOf(p.displayName) + p.aliases).joinToString(" · ") else p.displayName) })
        }
    }
    OutlinedTextField(typedName, { onChange(null, it) }, label = { Text("Hoặc tên mới") }, singleLine = true, modifier = Modifier.fillMaxWidth())
}
