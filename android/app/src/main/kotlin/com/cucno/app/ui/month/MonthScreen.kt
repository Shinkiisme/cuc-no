package com.cucno.app.ui.month

import android.content.Context
import android.graphics.Picture
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import com.cucno.app.R
import com.cucno.app.ui.CucNoViewModel
import com.cucno.app.ui.components.BackTitle
import com.cucno.app.ui.components.EggSwitch
import com.cucno.app.ui.components.LocalLooks
import com.cucno.app.ui.components.Loading
import com.cucno.app.ui.components.MainButton
import com.cucno.app.ui.components.MutedText
import com.cucno.app.ui.components.SheetScreen
import com.cucno.app.ui.components.freeLook
import com.cucno.app.ui.components.lookOf
import com.cucno.app.ui.navigation.AppNavigator
import com.cucno.app.ui.pictureChooser
import com.cucno.app.ui.theme.CardShape
import com.cucno.app.ui.theme.FieldShape
import com.cucno.app.ui.theme.Ink
import com.cucno.core.domain.model.MonthRecap
import com.cucno.core.domain.model.MoneyVnd
import com.cucno.core.domain.model.RecapPerson
import java.time.YearMonth
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.Canvas as ComposeCanvas

private class Loaded(val recap: MonthRecap?)

/** The month's picture for the group chat. */
@Composable
fun MonthScreen(vm: CucNoViewModel, month: YearMonth, nav: AppNavigator) {
    val loaded by produceState<Loaded?>(null, month) { value = Loaded(vm.recap(month)) }
    val recap = loaded?.recap
    // Only last month's is offered on the home page; a peek at a month that is still running does not count.
    LaunchedEffect(recap) { if (recap != null && month == YearMonth.now().minusMonths(1)) vm.settings.recapSeen = "$month" }
    var hide by rememberSaveable { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val font = remember { checkNotNull(ResourcesCompat.getFont(context, R.font.plus_jakarta_sans)) }
    val poster = recap?.let { posterOf(it, month, hide) }

    SheetScreen(header = {
        BackTitle("Tháng ${month.monthValue}") { nav.back() }
    }) {
        when {
            loaded == null -> item { Box(Modifier.fillMaxWidth(), Alignment.Center) { Loading() } }
            poster == null -> item { MutedText("Tháng này chưa có gì để kể.", Modifier.padding(start = 4.dp)) }
            else -> {
                item {
                    Canvas(Modifier.fillMaxWidth().aspectRatio(PosterRatio).clip(CardShape).semantics { contentDescription = poster.words }) {
                        drawPoster(poster, font)
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth().clip(FieldShape).toggleable(hide, role = Role.Switch, onValueChange = { hide = it }).heightIn(min = 56.dp).padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Giấu số tiền", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = Ink)
                        EggSwitch(hide)
                    }
                }
                item {
                    MainButton(enabled = !sending, onClick = {
                        sending = true
                        scope.launch {
                            try {
                                send(context, poster, font)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Throwable) {
                                vm.notify("Chưa gửi được ảnh. Thử lại.")
                            } finally {
                                sending = false
                            }
                        }
                    }) { Text("Gửi vào nhóm") }
                }
            }
        }
    }
}

@Composable
private fun posterOf(recap: MonthRecap, month: YearMonth, hide: Boolean): Poster {
    val looks = LocalLooks.current
    @Composable
    fun person(p: RecapPerson, vararg lines: String) =
        PosterPerson(p.person.displayName, lookOf(p.person.id, p.person.displayName) ?: freeLook(looks.values), lines.toList(), MoneyVnd.formatVnd(p.amountVnd).takeUnless { hide })
    // The one who owes most is often the slowest too: once on the picture is enough.
    fun RecapPerson.again() = person.id == recap.biggest.person.id
    val more = listOfNotNull(recap.fastest?.takeIf { it.again() }?.let { "nhanh nhất, ${durationWords(it.millis)}" }, recap.slowest?.takeIf { it.again() }?.let { "lì nhất, ${durationWords(it.millis)}" })
    return Poster(
        title = "Cục nợ của tháng ${month.monthValue}",
        foot = "Cục Nợ · ${recap.orders} đơn trong tháng",
        biggest = person(recap.biggest, "nợ ${recap.biggest.times} lần" + if (more.isEmpty()) "" else ",", *more.toTypedArray()),
        fastest = recap.fastest?.takeUnless { it.again() }?.let { person(it, "nhanh nhất,", durationWords(it.millis)) },
        slowest = recap.slowest?.takeUnless { it.again() }?.let { person(it, "lì nhất,", durationWords(it.millis)) }
    )
}

private suspend fun send(context: Context, poster: Poster, font: Typeface) {
    // The bodies share paths with what is on screen, so they are recorded here and only turned into pixels elsewhere.
    val drawing = Picture()
    val width = 1080
    val height = (width / PosterRatio).toInt()
    val canvas = ComposeCanvas(drawing.beginRecording(width, height))
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(width.toFloat(), height.toFloat())) { drawPoster(poster, font) }
    drawing.endRecording()
    val chooser = withContext(Dispatchers.IO) {
        val bitmap = createBitmap(width, height)
        android.graphics.Canvas(bitmap).drawPicture(drawing)
        pictureChooser(context, bitmap, "Gửi vào nhóm")
    }
    context.startActivity(chooser)
}
