package com.debtflow.app.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.debtflow.core.domain.model.Person

/** Saved people as chips (aliases tell namesakes apart) plus a field for a new name. */
@Composable
fun PersonPicker(people: List<Person>, selected: Person?, typedName: String, onChange: (Person?, String) -> Unit) {
    Wrap {
        people.forEach { p ->
            ChoiceChip(if (people.count { it.displayName.equals(p.displayName, true) } > 1)
                (listOf(p.displayName) + p.aliases).joinToString(" · ") else p.displayName,
                selected = p.id == selected?.id) { onChange(p, "") }
        }
    }
    Field(typedName, { onChange(null, it) }, "Hoặc tên mới", Modifier.fillMaxWidth())
}
