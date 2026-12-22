package com.debtflow.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.LocalTable
import com.debtflow.app.ui.theme.Porcelain
import com.debtflow.app.ui.theme.SheetRadius

/** The one screen layout: [header] sits on the order's table color, everything else on a white sheet pulled over it. */
@Composable
fun SheetScreen(header: @Composable ColumnScope.() -> Unit, content: LazyListScope.() -> Unit) {
    val state = rememberLazyListState()
    val table = LocalTable.current
    val bar = WindowInsets.statusBars.getTop(LocalDensity.current).toFloat()
    LazyColumn(
        Modifier.fillMaxSize().drawWithContent {
            // The sheet is drawn behind the rows, so it stays whole however the list recycles them.
            val edge = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "sheet" }?.offset?.toFloat()
                ?: if (state.firstVisibleItemIndex > 0) -SheetRadius.toPx() else size.height
            drawRect(table)
            drawRoundRect(Porcelain, Offset(0f, edge), Size(size.width, size.height + SheetRadius.toPx() * 2), CornerRadius(SheetRadius.toPx()))
            drawContent()
            // Keeps the clock readable once rows scroll under it.
            val under = if (state.firstVisibleItemIndex > 0) 1f else (state.firstVisibleItemScrollOffset / bar.coerceAtLeast(1f)).coerceAtMost(1f)
            drawRect(if (edge < bar / 2) Porcelain else table, size = Size(size.width, bar), alpha = under)
        },
        state = state,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = LocalBottomInset.current + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") { Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 12.dp, bottom = 10.dp), content = header) }
        item(key = "sheet") { Spacer(Modifier.height(8.dp)) }
        content()
    }
}

/** Lets a side-scrolling row run to the screen edges although the header is inset. */
fun Modifier.bleed() = layout { measurable, constraints ->
    val edge = 20.dp.roundToPx()
    val row = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + edge * 2, minWidth = 0))
    layout(constraints.maxWidth, row.height) { row.place(-edge, 0) }
}

/** A screen's name on the table. */
@Composable
fun TableTitle(title: String, modifier: Modifier = Modifier, subtitle: String? = null, art: TableArt? = null, trailing: (@Composable () -> Unit)? = null) {
    Box(modifier.fillMaxWidth()) {
        if (art != null) TableArt(art)
        Column(if (art != null) Modifier.heightIn(min = 104.dp).padding(end = 104.dp) else Modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(title, style = MaterialTheme.typography.headlineMedium, color = Ink, modifier = Modifier.weight(1f).padding(start = 4.dp).semantics { heading() })
                trailing?.invoke()
            }
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Ink, modifier = Modifier.padding(start = 4.dp))
        }
    }
}

@Composable
fun BackButton(onBack: () -> Unit) {
    Surface(onClick = onBack, shape = CircleShape, color = Porcelain, modifier = Modifier.padding(bottom = 10.dp).size(48.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Quay lại", tint = Ink) }
    }
}
