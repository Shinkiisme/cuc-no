package com.debtflow.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.debtflow.app.ui.MainUiFormatting
import com.debtflow.app.ui.Tone
import com.debtflow.app.ui.theme.CardShape
import com.debtflow.app.ui.theme.ChiliInk
import com.debtflow.app.ui.theme.ChiliWash
import com.debtflow.app.ui.theme.Cobalt
import com.debtflow.app.ui.theme.CobaltInk
import com.debtflow.app.ui.theme.CobaltWash
import com.debtflow.app.ui.theme.FieldShape
import com.debtflow.app.ui.theme.Hairline
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.LeafInk
import com.debtflow.app.ui.theme.LeafWash
import com.debtflow.app.ui.theme.Mist
import com.debtflow.app.ui.theme.Muted
import com.debtflow.app.ui.theme.Outline
import com.debtflow.app.ui.theme.Porcelain
import com.debtflow.app.ui.theme.SunInk
import com.debtflow.app.ui.theme.SunWash
import com.debtflow.app.ui.theme.TabularNumbers
import com.debtflow.core.domain.model.MoneyVnd
import com.debtflow.core.domain.model.Person

/** Everyone in the order they were added, so one person keeps one hue on every screen. */
val LocalPeople = compositionLocalOf<List<Person>> { emptyList() }

/** Height taken by the floating dock or the system bar; scrolling content must end above it. */
val LocalBottomInset = compositionLocalOf { 0.dp }

fun toneColors(tone: Tone): Pair<Color, Color> = when (tone) {
    Tone.Positive -> LeafWash to LeafInk
    Tone.Pending -> SunWash to SunInk
    Tone.Danger -> ChiliWash to ChiliInk
    Tone.Neutral -> Mist to Muted
}

// ---------------- Text and money ----------------

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier = modifier.fillMaxWidth().padding(start = 4.dp, top = 18.dp).heightIn(min = 36.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = Ink, modifier = Modifier.weight(1f).semantics { heading() })
        trailing?.invoke()
    }
}

@Composable
fun MutedText(text: String, modifier: Modifier = Modifier, color: Color = Muted) {
    Text(text, style = MaterialTheme.typography.bodySmall.merge(TabularNumbers), color = color, modifier = modifier)
}

/** Every VND amount goes through MoneyVnd.formatVnd with tabular figures. */
@Composable
fun VndText(
    amountVnd: Long,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleSmall,
    color: Color = Ink,
    prefix: String = ""
) {
    Text(prefix + MoneyVnd.formatVnd(amountVnd), style = style.merge(TabularNumbers), color = color, maxLines = 1, modifier = modifier)
}

/** The one large amount on a screen or card. The đ sign is dimmed and long amounts shrink instead of clipping. */
@Composable
fun MoneyFigure(
    amountVnd: Long, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.displaySmall,
    color: Color = Ink, prefix: String = ""
) {
    val text = prefix + MoneyVnd.formatVnd(amountVnd)
    Text(
        buildAnnotatedString {
            // The plus sign in the signboard face is too thin next to its digits.
            if (prefix.isNotEmpty()) withStyle(SpanStyle(fontFamily = MaterialTheme.typography.titleMedium.fontFamily, fontSize = 0.8.em)) { append(prefix) }
            append(text.removePrefix(prefix).removeSuffix("đ"))
            if (text.endsWith("đ")) withStyle(SpanStyle(fontSize = 0.56.em, color = color.copy(alpha = 0.72f))) { append("đ") }
        },
        style = style.merge(TabularNumbers), color = color, maxLines = 1, modifier = modifier,
        autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = style.fontSize)
    )
}

@Composable
fun LabeledAmount(label: String, amountVnd: Long, modifier: Modifier = Modifier, color: Color = Ink, labelColor: Color = Muted) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = labelColor, modifier = Modifier.weight(1f),
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        VndText(amountVnd, color = color)
    }
}

@Composable
fun StatusChip(text: String, tone: Tone, modifier: Modifier = Modifier) {
    val (bg, fg) = toneColors(tone)
    Text(
        text = text,
        color = fg,
        style = MaterialTheme.typography.labelMedium.merge(TabularNumbers),
        maxLines = 1,
        modifier = modifier.background(bg, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

// ---------------- Surfaces ----------------

@Composable
fun AppCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().background(Mist, CardShape).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

/**
 * Rows straight on the sheet, with hairlines that start at the text edge.
 * shortcut: rows are composed together, fine for a group's tens of rows; use per-item shapes in the LazyColumn past a few hundred.
 */
@Composable
fun <T> ListCard(items: List<T>, dividerInset: Dp = 66.dp, row: @Composable (T) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        items.forEachIndexed { i, item ->
            if (i > 0) HorizontalDivider(Modifier.padding(start = dividerInset), color = Hairline)
            row(item)
        }
    }
}

@Composable
fun ListRow(
    title: String, modifier: Modifier = Modifier, meta: String? = null, onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null, trailing: (@Composable () -> Unit)? = null,
    titleEnd: (@Composable () -> Unit)? = null, below: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        modifier.fillMaxWidth().clip(FieldShape).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 64.dp).padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f))
                titleEnd?.invoke()
            }
            if (!meta.isNullOrBlank()) MutedText(meta)
            if (below != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), content = below)
        }
        trailing?.invoke()
    }
}

/** Tinted message: sun waits for the user, coral is a problem, mint is fine. */
@Composable
fun Callout(
    tone: Tone,
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    icon: ImageVector = Icons.Outlined.Info,
    actions: (@Composable () -> Unit)? = null
) {
    val (bg, fg) = toneColors(tone)
    Column(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(bg).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = fg, style = MaterialTheme.typography.titleSmall.merge(TabularNumbers))
                if (body != null) Text(body, color = Ink, style = MaterialTheme.typography.bodyMedium.merge(TabularNumbers))
            }
        }
        actions?.invoke()
    }
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier) {
    AppCard(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Ink)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = Muted)
        }
    }
}

// ---------------- Controls ----------------

/** Full-width main action. */
fun Modifier.cta() = fillMaxWidth().heightIn(min = 56.dp)

@Composable
fun DangerButton(text: String, onClick: () -> Unit) {
    Button(onClick, colors = ButtonDefaults.buttonColors(containerColor = ChiliInk)) { Text(text) }
}

@Composable
fun ConfirmDialog(title: String, body: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(body) },
        confirmButton = { DangerButton(action) { onDismiss(); onConfirm() } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}

@Composable
fun NameDialog(title: String, label: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) },
        text = { Field(name, { name = it }, label, Modifier.fillMaxWidth()) },
        confirmButton = { Button(onClick = { onDismiss(); onSave(name) }, enabled = name.isNotBlank()) { Text("Lưu") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}

@Composable
fun Segmented(labels: List<String>, selected: Int, track: Color = Mist, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().background(track, CircleShape).padding(4.dp).selectableGroup()) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.weight(1f).then(if (on) Modifier.background(Ink, CircleShape) else Modifier)
                    .clip(CircleShape).selectable(on, role = Role.Tab) { onSelect(i) }.height(48.dp),
                contentAlignment = Alignment.Center
            ) { Text(label, style = MaterialTheme.typography.titleSmall, color = if (on) Porcelain else Ink, maxLines = 1) }
        }
    }
}

@Composable
fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected, onClick = onClick, shape = CircleShape, border = null,
        label = { Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(vertical = 8.dp)) },
        colors = FilterChipDefaults.filterChipColors(containerColor = CobaltWash, labelColor = Ink,
            selectedContainerColor = Ink, selectedLabelColor = Porcelain)
    )
}

@Composable
fun RemovableChip(name: String, onRemove: () -> Unit) {
    InputChip(
        selected = true, onClick = onRemove, shape = CircleShape, border = null,
        label = { Text(name, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(vertical = 8.dp)) },
        trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = "Bỏ $name", Modifier.size(18.dp)) },
        colors = InputChipDefaults.inputChipColors(selectedContainerColor = CobaltWash, selectedLabelColor = CobaltInk, selectedTrailingIconColor = CobaltInk)
    )
}

/** White field with a thin outline that turns cobalt on focus; it reads on the sheet and inside a card. */
@Composable
fun Field(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, support: String? = null,
    enabled: Boolean = true, singleLine: Boolean = true, minLines: Int = 1, maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    keyboard: KeyboardType = KeyboardType.Text, visual: VisualTransformation = VisualTransformation.None
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val number = keyboard == KeyboardType.Number
    Column(modifier) {
        TextField(
            value, onChange, enabled = enabled, singleLine = singleLine, minLines = minLines, maxLines = maxLines,
            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }, shape = FieldShape, interactionSource = interaction,
            textStyle = if (number) MaterialTheme.typography.titleMedium.merge(TabularNumbers) else MaterialTheme.typography.bodyLarge,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard), visualTransformation = visual,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Porcelain, unfocusedContainerColor = Porcelain, disabledContainerColor = Mist,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
                focusedLabelColor = CobaltInk
            ),
            modifier = Modifier.fillMaxWidth().border(if (focused) 2.dp else 1.dp, if (focused) Cobalt else Outline, FieldShape)
        )
        if (support != null) MutedText(support, Modifier.padding(start = 16.dp, top = 4.dp))
    }
}

/** Digits only, with the formatted amount underneath. */
@Composable
fun MoneyField(value: String, label: String, modifier: Modifier = Modifier.fillMaxWidth(), onChange: (String) -> Unit) {
    Field(value, { onChange(it.filter(Char::isDigit)) }, label, modifier, keyboard = KeyboardType.Number,
        support = MainUiFormatting.parseVndInput(value)?.let(MoneyVnd::formatVnd))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Wrap(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically) { content() }
}
