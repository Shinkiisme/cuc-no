package com.cucno.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.cucno.app.ui.theme.Card
import com.cucno.app.ui.theme.Hairline
import com.cucno.app.ui.theme.Ink
import com.cucno.app.ui.theme.Muted
import com.cucno.app.ui.theme.Table
import com.cucno.app.ui.theme.TableLow

/**
 * The one screen layout: [header] stands on the pale floor, the rows lie on a white sheet that scrolls up over it.
 * [footer] stays above the dock while the rows scroll, and steps aside for the keyboard
 * unless it is only a button ([footerWhileTyping]).
 */
@Composable
fun SheetScreen(header: @Composable ColumnScope.() -> Unit, footer: (@Composable ColumnScope.() -> Unit)? = null, top: String = "", footerWhileTyping: Boolean = false, content: LazyListScope.() -> Unit) {
    val state = rememberLazyListState()
    // A new [top] means new content under the same header: start reading it from the top.
    var shown by rememberSaveable { mutableStateOf(top) }
    LaunchedEffect(top) { if (top != shown) { shown = top; state.scrollToItem(0) } }
    val density = LocalDensity.current
    val bar = WindowInsets.statusBars.getTop(density).toFloat()
    val inset = LocalBottomInset.current
    var footerPx by remember { mutableIntStateOf(0) }
    val showFooter = footer != null && (footerWhileTyping || !isTyping())
    val under = if (showFooter) with(density) { footerPx.toDp() } else 0.dp
    /** The top edge of the sheet; above the screen once the header has scrolled away. */
    fun edge(): Float = state.layoutInfo.visibleItemsInfo.firstOrNull()?.takeIf { it.index == 0 }?.let { (it.offset + it.size).toFloat() } ?: -200f
    Box(Modifier.fillMaxSize().drawBehind { drawRect(Brush.verticalGradient(listOf(Table, TableLow), endY = size.height * 0.8f)) }) {
        LazyColumn(
            Modifier.fillMaxSize().drawWithContent {
                val top = edge()
                drawRoundRect(Card, Offset(0f, top), Size(size.width, size.height + 200f - top), CornerRadius(30.dp.toPx()))
                drawContent()
                // Keeps the clock readable once rows scroll under it.
                val seen = if (state.firstVisibleItemIndex > 0) 1f else (state.firstVisibleItemScrollOffset / bar.coerceAtLeast(1f)).coerceAtMost(1f)
                drawRect(if (top < bar) Card else Table, size = Size(size.width, bar), alpha = seen)
            },
            state = state,
            contentPadding = PaddingValues(start = Side, end = Side, bottom = inset + under + 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") { Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 10.dp), content = header) }
            item(key = "edge") { Spacer(Modifier.height(1.dp)) }
            content()
        }
        if (showFooter) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().drawBehind { drawRect(Card) }.padding(bottom = inset).onSizeChanged { footerPx = it.height }) {
            HorizontalDivider(color = Hairline)
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = footer!!)
        }
    }
}

/**
 * The keyboard is up for this screen. When it is up for a dialog the screen behind must stay as it is:
 * whatever it drops to make room takes its open dialog, and the keyboard, along.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun isTyping(): Boolean = LocalWindowInfo.current.isWindowFocused && WindowInsets.isImeVisible

private val Side = 20.dp

/** Lets part of a header reach the edges of the screen. */
fun Modifier.toEdges() = layout { it, constraints ->
    val side = Side.roundToPx()
    val placed = it.measure(constraints.copy(minWidth = constraints.maxWidth + side * 2, maxWidth = constraints.maxWidth + side * 2))
    layout(constraints.maxWidth, placed.height) { placed.place(-side, 0) }
}

/** A screen's name, with somebody standing next to it on the edge of the sheet. */
@Composable
fun TableTitle(title: String, modifier: Modifier = Modifier, subtitle: String? = null, symbol: Symbol? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f).padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = Ink, modifier = Modifier.semantics { heading() })
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Muted)
        }
        if (symbol != null) SymbolIcon(symbol, 104.dp, Modifier.offset(y = 9.dp))
    }
}

@Composable
fun BackButton(onBack: () -> Unit) {
    TextButton(onClick = onBack, modifier = Modifier.offset(x = (-8).dp), contentPadding = PaddingValues(start = 6.dp, end = 12.dp)) {
        SymbolIcon(Symbols.Back, 40.dp)
        Text("Quay lại", Modifier.padding(start = 6.dp))
    }
}

/** The top of a page opened from another: the way back, and where this is. */
@Composable
fun BackTitle(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        BackButton(onBack)
        Text(title, Modifier.padding(start = 4.dp).semantics { heading() }, style = MaterialTheme.typography.headlineMedium, color = Ink)
    }
}
