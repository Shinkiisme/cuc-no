package com.debtflow.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.debtflow.app.ui.theme.Hairline
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.Muted
import com.debtflow.app.ui.theme.Table

/** The one screen layout: [header], then rows, on the table. [footer] stays above the dock while the rows scroll, and steps aside for the keyboard. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SheetScreen(header: @Composable ColumnScope.() -> Unit, footer: (@Composable ColumnScope.() -> Unit)? = null, content: LazyListScope.() -> Unit) {
    val state = rememberLazyListState()
    val density = LocalDensity.current
    val bar = WindowInsets.statusBars.getTop(density).toFloat()
    val inset = LocalBottomInset.current
    var footerPx by remember { mutableIntStateOf(0) }
    val showFooter = footer != null && !WindowInsets.isImeVisible
    val under = if (showFooter) with(density) { footerPx.toDp() } else 0.dp
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().drawWithContent {
                drawContent()
                // Keeps the clock readable once rows scroll under it.
                val seen = if (state.firstVisibleItemIndex > 0) 1f else (state.firstVisibleItemScrollOffset / bar.coerceAtLeast(1f)).coerceAtMost(1f)
                drawRect(Table, size = Size(size.width, bar), alpha = seen)
            },
            state = state,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = inset + under + 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") { Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 10.dp, bottom = 6.dp), content = header) }
            content()
        }
        if (showFooter) Column(Modifier.align(Alignment.BottomCenter).padding(bottom = inset).fillMaxWidth().onSizeChanged { footerPx = it.height }.drawBehind { drawRect(Table) }) {
            HorizontalDivider(color = Hairline)
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = footer!!)
        }
    }
}

/** A screen's name, with a piece from the same table set beside it. */
@Composable
fun TableTitle(title: String, modifier: Modifier = Modifier, subtitle: String? = null, @DrawableRes art: Int? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(start = 4.dp, end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = Ink, modifier = Modifier.semantics { heading() })
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Muted)
        }
        if (art != null) Picture(art, 104.dp)
    }
}

@Composable
fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack, modifier = Modifier.offset(x = (-8).dp)) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Quay lại", tint = Ink) }
}
