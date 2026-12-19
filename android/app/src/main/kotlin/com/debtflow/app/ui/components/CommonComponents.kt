package com.debtflow.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.debtflow.app.ui.Tone
import com.debtflow.app.ui.theme.Amber
import com.debtflow.app.ui.theme.AmberContainer
import com.debtflow.app.ui.theme.CardSurface
import com.debtflow.app.ui.theme.Emerald
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.Mint
import com.debtflow.app.ui.theme.Muted
import com.debtflow.app.ui.theme.Outline
import com.debtflow.app.ui.theme.TabularNumbers
import com.debtflow.app.ui.theme.Terracotta
import com.debtflow.app.ui.theme.TerracottaContainer
import com.debtflow.core.domain.model.MoneyVnd

fun toneColors(tone: Tone): Pair<Color, Color> = when (tone) {
    Tone.Positive -> Mint to Emerald
    Tone.Pending -> AmberContainer to Amber
    Tone.Danger -> TerracottaContainer to Terracotta
    Tone.Neutral -> Color(0xFFEDF2F1) to Muted
}

@Composable
fun StatusChip(text: String, tone: Tone, modifier: Modifier = Modifier) {
    val (bg, fg) = toneColors(tone)
    Text(
        text = text,
        color = fg,
        style = MaterialTheme.typography.labelMedium.merge(TabularNumbers),
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = modifier
            .background(bg, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

/** Every VND amount goes through MoneyVnd.formatVnd with tabular figures. */
@Composable
fun VndText(
    amountVnd: Long,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    color: Color = Ink,
    prefix: String = "",
    fontWeight: FontWeight? = FontWeight.SemiBold
) {
    Text(
        text = prefix + MoneyVnd.formatVnd(amountVnd),
        style = style.merge(TabularNumbers),
        color = color,
        fontWeight = fontWeight,
        maxLines = 1,
        modifier = modifier
    )
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier = modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun AppCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val colors = CardDefaults.outlinedCardColors(containerColor = CardSurface)
    val border = BorderStroke(1.dp, Outline)
    val inner: @Composable ColumnScope.() -> Unit = {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
    if (onClick != null) OutlinedCard(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = shape, colors = colors, border = border, content = inner)
    else OutlinedCard(modifier = modifier.fillMaxWidth(), shape = shape, colors = colors, border = border, content = inner)
}

/** Tinted callout for pending (amber), error (terracotta) or success (mint) messages. */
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
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = bg)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, color = fg, style = MaterialTheme.typography.titleSmall.merge(TabularNumbers), fontWeight = FontWeight.SemiBold)
                    if (body != null) Text(body, color = Ink, style = MaterialTheme.typography.bodyMedium.merge(TabularNumbers))
                }
            }
            actions?.invoke()
        }
    }
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier) {
    AppCard(modifier) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = Ink)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = Muted)
    }
}

@Composable
fun LabeledAmount(label: String, amountVnd: Long, modifier: Modifier = Modifier, color: Color = Ink) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.weight(1f),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        VndText(amountVnd, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

@Composable
fun MutedText(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = Muted, modifier = modifier)
}
