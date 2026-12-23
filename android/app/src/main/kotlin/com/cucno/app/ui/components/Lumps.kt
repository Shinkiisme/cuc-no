package com.cucno.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cucno.app.ui.MainUiFormatting
import com.cucno.app.ui.theme.Action
import com.cucno.app.ui.theme.ButtonShape
import com.cucno.app.ui.theme.CardShape
import com.cucno.app.ui.theme.FieldShape
import com.cucno.app.ui.theme.Ink
import com.cucno.app.ui.theme.OnAction
import com.cucno.app.ui.theme.Soft

/**
 * People to pick by tapping them: exactly one, or with [many] any number. Whoever is picked stands on a tinted plate, the others fade.
 * Without [picked] each one is a button.
 * [onAdd] puts "Thêm" at the end, for somebody who is not here yet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Lumps(names: List<String>, picked: ((String) -> Boolean)?, modifier: Modifier = Modifier, many: Boolean = false, onAdd: (() -> Unit)? = null, onPick: (String) -> Unit) {
    val short = MainUiFormatting.trayNames(names)
    FlowRow(modifier.fillMaxWidth().then(if (many || picked == null) Modifier else Modifier.selectableGroup()), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        looksFor(names).forEachIndexed { i, look ->
            val name = names[i]
            val on = picked?.invoke(name) == true
            Lump(short[i], on, when {
                picked == null -> Modifier.clickable(role = Role.Button) { onPick(name) }
                many -> Modifier.toggleable(on, role = Role.Checkbox) { onPick(name) }
                else -> Modifier.selectable(on, role = Role.RadioButton) { onPick(name) }
            }.semantics { contentDescription = name }, faded = picked != null && !on) { Buddy(look, 44.dp) }
        }
        if (onAdd != null) Lump("Thêm", false, Modifier.clickable(role = Role.Button, onClick = onAdd), faded = false) { SymbolIcon(Symbols.Add, 44.dp) }
    }
}

@Composable
private fun Lump(name: String, on: Boolean, touch: Modifier, faded: Boolean, picture: @Composable () -> Unit) {
    Column(Modifier.clip(FieldShape).background(if (on) Soft else Color.Transparent).then(touch).widthIn(min = 58.dp, max = 92.dp).padding(horizontal = 5.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Column(Modifier.alpha(if (faded) 0.55f else 1f)) { picture() }
        Text(name, style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold), color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A few people side by side, for a card that is about all of them. */
@Composable
fun Cluster(names: List<String>, size: Dp = 30.dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(size * -0.3f), verticalAlignment = Alignment.Bottom) { looksFor(names).take(4).forEach { Buddy(it, size) } }
}

/** Something that turned up by itself and is one tap away. The whole card is the button, unless there is no [action] just now. */
@Composable
fun Offer(title: String, body: String, action: String?, onClick: () -> Unit, picture: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(CardShape).background(Soft).clickable(enabled = action != null, role = Role.Button, onClick = onClick).padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        picture()
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Ink)
            MutedText(body)
        }
        if (action != null) Text(action, style = MaterialTheme.typography.labelLarge, color = OnAction, modifier = Modifier.background(Action, ButtonShape).padding(horizontal = 18.dp, vertical = 12.dp))
    }
}
