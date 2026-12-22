package com.debtflow.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog as MaterialAlertDialog
import androidx.compose.material3.Button as MaterialButton
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton as MaterialTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton as MaterialTextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.debtflow.app.ui.MainUiFormatting
import com.debtflow.app.ui.Tone
import com.debtflow.app.ui.theme.ButtonShape
import com.debtflow.app.ui.theme.Card
import com.debtflow.app.ui.theme.CardShape
import com.debtflow.app.ui.theme.ChiliInk
import com.debtflow.app.ui.theme.ChiliSolid
import com.debtflow.app.ui.theme.ChiliWash
import com.debtflow.app.ui.theme.ChipShape
import com.debtflow.app.ui.theme.FieldShape
import com.debtflow.app.ui.theme.Glaze
import com.debtflow.app.ui.theme.GlazeInk
import com.debtflow.app.ui.theme.GlazeWash
import com.debtflow.app.ui.theme.Hairline
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.LeafInk
import com.debtflow.app.ui.theme.LeafWash
import com.debtflow.app.ui.theme.Mist
import com.debtflow.app.ui.theme.Muted
import com.debtflow.app.ui.theme.OnGlaze
import com.debtflow.app.ui.theme.Outline
import com.debtflow.app.ui.theme.Plain
import com.debtflow.app.ui.theme.SunInk
import com.debtflow.app.ui.theme.SunWash
import com.debtflow.app.ui.theme.TabularNumbers
import com.debtflow.core.domain.model.MoneyVnd
import com.debtflow.core.domain.model.Person

/** Everyone in the order they were added, so one person keeps one dish on every screen. */
val LocalPeople = compositionLocalOf<List<Person>> { emptyList() }

/** Height taken by the dock or the system bar; scrolling content must end above it. */
val LocalBottomInset = compositionLocalOf { 0.dp }

fun toneColors(tone: Tone): Pair<Color, Color> = when (tone) {
    Tone.Positive -> LeafWash to LeafInk
    Tone.Pending -> SunWash to SunInk
    Tone.Danger -> ChiliWash to ChiliInk
    Tone.Neutral -> Mist to Muted
}

// ---------------- Text and money ----------------

/** The control beside a title moves below it when large text leaves no room for both. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    FlowRow(
        modifier = modifier.fillMaxWidth().padding(start = 4.dp, top = 18.dp).heightIn(min = 36.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically), itemVerticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = Ink, modifier = Modifier.padding(end = 12.dp).semantics { heading() })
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

/** The one large amount on a screen or card. The đ sign is small and long amounts shrink instead of clipping. */
@Composable
fun MoneyFigure(
    amountVnd: Long, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.displaySmall,
    color: Color = GlazeInk, prefix: String = ""
) {
    Text(
        buildAnnotatedString {
            // The plus sign and the đ of the signboard face do not sit well next to its digits.
            if (prefix.isNotEmpty()) withStyle(SpanStyle(fontFamily = Plain, fontSize = 0.8.em)) { append(prefix) }
            append(MoneyVnd.formatVnd(amountVnd).removeSuffix("đ"))
            withStyle(SpanStyle(fontFamily = Plain, fontWeight = FontWeight.SemiBold, fontSize = 0.5.em)) { append("\u200Ađ") }
        },
        style = style.merge(TabularNumbers), color = color, maxLines = 1,
        // Read as one plain amount, without the hair space.
        modifier = modifier.semantics { contentDescription = prefix + MoneyVnd.formatVnd(amountVnd) },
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
        modifier = modifier.background(bg, ChipShape).padding(horizontal = 9.dp, vertical = 4.dp)
    )
}

// ---------------- Surfaces ----------------

/** White on the table, held by a hairline instead of a shadow: only porcelain casts shadows. */
fun Modifier.surface() = clip(CardShape).background(Card).border(1.dp, Hairline, CardShape)

@Composable
fun AppCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().surface().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

/**
 * Rows on one white surface, with hairlines that start at the text edge.
 * shortcut: rows are composed together, fine for a group's tens of rows; use per-item shapes in the LazyColumn past a few hundred.
 */
@Composable
fun <T> ListCard(items: List<T>, dividerInset: Dp = 76.dp, row: @Composable (T) -> Unit) {
    Column(Modifier.fillMaxWidth().surface()) {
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
        modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 13.dp),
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

/** Tinted message: sun waits for the user, chili is a problem, leaf is fine. */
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
        modifier.fillMaxWidth().clip(CardShape).background(bg).padding(18.dp),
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
fun Modifier.cta() = fillMaxWidth().heightIn(min = 54.dp)

@Composable
fun Button(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, colors: ButtonColors = ButtonDefaults.buttonColors(), content: @Composable RowScope.() -> Unit) =
    MaterialButton(onClick, modifier.heightIn(min = 48.dp), enabled, ButtonShape, colors, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp), content = content)

@Composable
fun FilledTonalButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) =
    MaterialTonalButton(onClick, modifier.heightIn(min = 48.dp), enabled, ButtonShape, contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp), content = content)

@Composable
fun TextButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 8.dp), content: @Composable RowScope.() -> Unit) =
    MaterialTextButton(onClick, modifier.heightIn(min = 48.dp), enabled, ButtonShape, colors = ButtonDefaults.textButtonColors(contentColor = GlazeInk), contentPadding = contentPadding, content = content)

/** A quiet action beside a heading. */
@Composable
fun AddButton(text: String, enabled: Boolean = true, onClick: () -> Unit) = TextButton(onClick, enabled = enabled, contentPadding = PaddingValues(horizontal = 8.dp)) {
    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(20.dp))
    Text(text, modifier = Modifier.padding(start = 4.dp))
}

@Composable
fun DangerButton(text: String, onClick: () -> Unit) {
    Button(onClick, colors = ButtonDefaults.buttonColors(containerColor = ChiliSolid)) { Text(text) }
}

/** Stays between the status bar and the keyboard, so its buttons can always be reached; long content scrolls. */
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit, title: @Composable () -> Unit, text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit, dismissButton: (@Composable () -> Unit)? = null
) = MaterialAlertDialog(onDismissRequest, confirmButton, Modifier.safeDrawingPadding().padding(vertical = 12.dp), dismissButton, title = title, text = text,
    properties = DialogProperties(decorFitsSystemWindows = false))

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

/** Two or three ways to do one thing. */
@Composable
fun Segmented(labels: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    Row(modifier.background(Mist, FieldShape).padding(3.dp).selectableGroup()) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.clip(ChipShape).then(if (on) Modifier.background(Card) else Modifier).selectable(on, role = Role.Tab) { onSelect(i) }.heightIn(min = 42.dp).padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) Ink else Muted, maxLines = 1) }
        }
    }
}

/** The parts of one screen, with a line that slides under the open one. */
@Composable
fun Tabs(labels: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val spots = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val x by animateFloatAsState(spots[selected]?.first ?: 0f, spring(0.8f, 500f), label = "tab x")
    val w by animateFloatAsState(spots[selected]?.second ?: 0f, spring(0.8f, 500f), label = "tab width")
    val scroll = rememberScrollState()
    LaunchedEffect(selected, spots[selected]) { spots[selected]?.let { (from, width) -> if (from + width > scroll.value + scroll.viewportSize || from < scroll.value) scroll.animateScrollTo(from.toInt()) } }
    Row(modifier.fillMaxWidth().horizontalScroll(scroll).selectableGroup().drawBehind {
        val line = 1.dp.toPx(); val mark = 3.dp.toPx(); val pad = 4.dp.toPx()
        drawRect(Hairline, Offset(pad, size.height - line), Size(size.width - pad * 2, line))
        drawRoundRect(GlazeInk, Offset(x + pad, size.height - mark), Size((w - pad * 2).coerceAtLeast(0f), mark), CornerRadius(mark))
    }, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Box(Modifier.onGloballyPositioned { spots[i] = it.positionInParent().x to it.size.width.toFloat() }.clip(ChipShape).selectable(on, role = Role.Tab) { onSelect(i) }.heightIn(min = 48.dp).padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center) {
                Text(label, style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal), color = if (on) GlazeInk else Muted, maxLines = 1)
            }
        }
    }
}

@Composable
fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected, onClick = onClick, shape = ChipShape, border = null,
        label = { Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(vertical = 8.dp)) },
        colors = FilterChipDefaults.filterChipColors(containerColor = GlazeWash, labelColor = GlazeInk,
            selectedContainerColor = Glaze, selectedLabelColor = OnGlaze)
    )
}

@Composable
fun RemovableChip(name: String, onRemove: () -> Unit) {
    InputChip(
        selected = true, onClick = onRemove, shape = ChipShape, border = null,
        label = { Text(name, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(vertical = 8.dp)) },
        trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = "Bỏ $name", Modifier.size(18.dp)) },
        colors = InputChipDefaults.inputChipColors(selectedContainerColor = GlazeWash, selectedLabelColor = GlazeInk, selectedTrailingIconColor = GlazeInk)
    )
}

/** White field with a thin outline that turns blue on focus; it reads on the table and inside a card. */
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
                focusedContainerColor = Card, unfocusedContainerColor = Card, disabledContainerColor = Mist,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
                focusedLabelColor = GlazeInk, cursorColor = GlazeInk
            ),
            modifier = Modifier.fillMaxWidth().border(if (focused) 2.dp else 1.dp, if (focused) GlazeInk else Outline, FieldShape)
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
fun Wrap(gap: Dp = 8.dp, content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically) { content() }
}
