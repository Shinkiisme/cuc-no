package com.cucno.app.ui.scan

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cucno.app.canAskPermission
import com.cucno.app.eachShare
import com.cucno.app.markPermissionAsked
import com.cucno.app.openAppSettings
import com.cucno.app.ui.CucNoViewModel
import com.cucno.app.ui.MainUiFormatting
import com.cucno.app.ui.SplitDraft
import com.cucno.app.ui.components.FilledTonalButton
import com.cucno.app.ui.components.Lumps
import com.cucno.app.ui.components.MainButton
import com.cucno.app.ui.components.SymbolIcon
import com.cucno.app.ui.components.Symbols
import com.cucno.app.ui.components.TextButton
import com.cucno.app.ui.components.looksFor
import com.cucno.app.ui.computeSplit
import com.cucno.app.ui.create.BillState
import com.cucno.app.ui.create.PersonPickerDialog
import com.cucno.app.ui.create.RememberFaces
import com.cucno.app.ui.navigation.AppNavigator
import com.cucno.app.ui.navigation.CreateRoute
import com.cucno.app.ui.nextPayer
import com.cucno.app.ui.owesMe
import com.cucno.app.ui.sendGroupPicture
import com.cucno.app.ui.theme.Card
import com.cucno.app.ui.theme.FaceInk
import com.cucno.app.ui.theme.Ink
import com.cucno.app.ui.theme.Muted
import com.cucno.app.ui.theme.TabularNumbers
import com.cucno.core.domain.model.FaceTemplateRecord
import com.cucno.core.domain.model.ME
import com.cucno.core.domain.model.ME_NAME
import com.cucno.core.domain.model.MoneyVnd
import com.cucno.core.domain.model.SplitComputationResult
import com.cucno.core.domain.model.SplitMode
import com.cucno.feature.face.FaceMatcher
import com.cucno.feature.face.LiveFaces
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What the screen knows about the table. It outlives a turn of the phone, not the screen. */
class ScanModel : ViewModel() {
    val faces = LiveFaces()
    val sprites = Sprites()
    var templates: List<FaceTemplateRecord>? = null
    var frame by mutableStateOf<Frame?>(null)
    var table by mutableStateOf(listOf<String>())
    var remember by mutableStateOf(false)
    var front by mutableStateOf(false)
    val aim = Aim()
    /** The face the phone is pointed at, as it was when that was noticed: the box is not kept up to date. */
    var aimed by mutableStateOf<LiveFaces.Seen?>(null)
    /** The last one the dishes were turned to because of the phone, not a finger. */
    var turnedTo: Any? = null
    /** When something was last tapped below the picture. */
    var touched = 0L
    /** The bill as last drawn, to tell which dishes are new. */
    var bill: BillState? = null
    /** Why there is nothing to see, when it is not a matter of permission. */
    var broken by mutableStateOf<String?>(null)

    fun refresh() {
        table = faces.table
    }

    fun touch() { touched = SystemClock.elapsedRealtime() }
}

/**
 * Point the phone at the table: everybody it knows gets their part of the bill dropped on their head.
 * With [dishes] the photographed bill is shared out by pointing at one person after another and saying what they had.
 */
@Composable
fun ScanScreen(vm: CucNoViewModel, nav: AppNavigator, dishes: Boolean = false) {
    val context = LocalContext.current
    val model: ScanModel = viewModel()
    val draft by vm.split.collectAsStateWithLifecycle()
    val everyone by vm.everyone.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    val orders by vm.orders.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val bill = vm.bill.collectAsStateWithLifecycle().value.takeIf { dishes }
    val standIn = remember { standInFrame(context) }
    val scope = rememberCoroutineScope()
    // The clock lies on the picture here, which is mostly dark.
    val window = LocalActivity.current?.window
    DisposableEffect(window) {
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val before = bars?.isAppearanceLightStatusBars
        bars?.isAppearanceLightStatusBars = false
        onDispose { before?.let { bars.isAppearanceLightStatusBars = it } }
    }

    fun may() = context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    val hasCamera = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    var allowed by remember { mutableStateOf(may()) }
    var refused by rememberSaveable { mutableStateOf(false) }
    var askable by remember { mutableStateOf(canAskPermission(context, Manifest.permission.CAMERA)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        markPermissionAsked(context, Manifest.permission.CAMERA)
        allowed = it
        refused = !it
        askable = canAskPermission(context, Manifest.permission.CAMERA)
    }
    LaunchedEffect(hasCamera) { if (hasCamera && !allowed && !refused && standIn == null) ask.launch(Manifest.permission.CAMERA) }
    // Back from the phone's settings.
    LifecycleResumeEffect(Unit) {
        allowed = may()
        askable = canAskPermission(context, Manifest.permission.CAMERA)
        if (allowed) refused = false
        model.broken = null
        onPauseOrDispose {}
    }
    val seeing = model.broken == null && (standIn != null || allowed && hasCamera)

    // Once the bill is in the book the form is empty again, but everybody keeps their part on their head.
    var written by rememberSaveable { mutableStateOf<Long?>(null) }
    val amount = written ?: draft.equalTotalText.takeIf { draft.mode == SplitMode.EQUAL }?.let(MainUiFormatting::parseVndInput)
    // What everybody had, still on their heads after the bill has gone into the book.
    var eaten by rememberSaveable { mutableStateOf(HashMap<String, Long>()) }
    if (bill != null) LaunchedEffect(bill) {
        val before = model.bill ?: bill
        // Only what is new falls; several at once come one after another.
        bill.bill.items.flatMap { item -> bill.eaters.filter { bill.had(item.id, it) > before.had(item.id, it) }.map { it to item.name } }
            .groupBy({ it.first }, { it.second }).forEach { (who, had) -> had.forEachIndexed { i, dish -> model.sprites.falling += Falling(who, dish, 320f + 90f * i) } }
        model.bill = bill
        eaten = HashMap(runCatching(bill::shares).getOrDefault(emptyMap()))
    }
    // The order was not saved, or it needs another look: the next page has it.
    if (dishes && bill == null && written == null && !busy) LaunchedEffect(Unit) { nav.back() }
    val names = listOf(ME_NAME) + model.table
    // Everybody at the table and me share it equally.
    val parts: Map<String, Long> = remember(amount, names, everyone) {
        if (amount == null) emptyMap() else (computeSplit(SplitDraft(mode = SplitMode.EQUAL, equalTotalText = amount.toString(), equalNames = names), everyone) as? SplitComputationResult.Valid)
            ?.lines?.associate { it.displayName to it.amountVnd }.orEmpty()
    }
    val owed: Map<String, Long> = if (dishes) model.table.associateWith { name -> eaten.entries.firstOrNull { it.key.equals(name, true) }?.value ?: 0L } else if (amount != null) parts else remember(model.table, people, orders) {
        model.table.associateWith { name -> people.firstOrNull { MainUiFormatting.nameMatches(it, name) }?.let { maxOf(0L, owesMe(orders, it.id)) } ?: 0L }
    }

    suspend fun look(bitmap: Bitmap, frame: Frame) {
        try {
            val templates = model.templates ?: vm.faceTemplates().also { model.templates = it }
            val faces = vm.lookAt(bitmap) { model.faces.wants(it, SystemClock.elapsedRealtime(), model.aimed?.id) }
            val known = FaceMatcher.match(faces, templates, vm.everyone.value.associateBy { it.id })
            model.faces.update(faces, known, SystemClock.elapsedRealtime())
            model.frame = frame
            model.refresh()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // A missing native library or model.
            model.broken = "Máy này không nhận mặt được."
        }
    }

    var picking by remember { mutableStateOf<LiveFaces.Seen?>(null) }
    var byHand by rememberSaveable { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var hasFront by remember { mutableStateOf(false) }

    var sheet by remember { mutableIntStateOf(0) }

    BoxWithConstraints(Modifier.fillMaxSize().background(FaceInk)) {
        val tallest = maxHeight * 0.6f
        if (seeing) {
            if (standIn != null) {
                Image(standIn.asImageBitmap(), "Ảnh thử", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                LaunchedEffect(standIn) { while (model.broken == null) { look(standIn, Frame(standIn.width, standIn.height, 0, false)); delay(100) } }
            } else ScanCamera(model.front, { hasFront = it }, ::look, { model.broken = "Không mở được máy ảnh." }, Modifier.fillMaxSize())
            ScanOverlay(model, owed, amount != null || dishes, looksFor(model.table), middle = ((constraints.maxHeight - sheet) / 2f).takeIf { bill != null }, onTap = {
                // The first tap says who it is about, the second that the name is wrong.
                if (bill != null && it.name != null && vm.billBrush.value != it.name) { model.touch(); vm.aimAt(it.name) } else if (written == null) picking = it
            })
        } else Column(Modifier.fillMaxWidth().align(Alignment.TopCenter).statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 72.dp)
            .clip(RoundedCornerShape(24.dp)).background(Card).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(when {
                model.broken != null -> model.broken.orEmpty()
                !hasCamera -> "Máy này không có máy ảnh."
                else -> "Chưa được dùng máy ảnh."
            }, style = MaterialTheme.typography.titleSmall, color = Ink, textAlign = TextAlign.Center)
            if (model.broken != null) FilledTonalButton(onClick = { model.broken = null }) { Text("Thử lại") }
            else if (hasCamera) {
                if (askable) FilledTonalButton(onClick = { ask.launch(Manifest.permission.CAMERA) }) { Text("Cho phép") }
                else FilledTonalButton(onClick = { if (!openAppSettings(context)) vm.notify("Không mở được cài đặt quyền máy ảnh") }) { Text("Mở cài đặt") }
            }
        }

        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onClick = { nav.back() }, modifier = Modifier.size(48.dp).background(Card, CircleShape)) { SymbolIcon(Symbols.Close, 32.dp, description = "Đóng") }
            if (seeing) Text("Không lưu ảnh.", style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.background(Card, CircleShape).padding(horizontal = 12.dp, vertical = 4.dp))
            if (seeing && hasFront) FilledTonalButton(onClick = { model.front = !model.front }) { Text(if (model.front) "Máy sau" else "Máy trước") }
            else Box(Modifier.size(48.dp))
        }

        // Said aloud as people are found; the row under "Chọn tay" is the way to work with them.
        model.table.lastOrNull()?.let { name ->
            val part = owed[name] ?: 0L
            val said = "Thấy $name" + if (part > 0) ", ${MoneyVnd.formatVnd(part)}" else ""
            Box(Modifier.size(1.dp).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = said })
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = tallest).onSizeChanged { sheet = it.height }
            .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(Card).then(if (bill != null) Modifier else Modifier.verticalScroll(rememberScrollState()))
            .navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (bill != null) {
                DishSheet(vm, model, bill, onWho = { picking = it }) {
                    if (model.remember) vm.fromScan(model.table, model.faces.learnable.filterKeys { it in model.table }, true)
                    val total = bill.total
                    val right = (bill.offBy ?: 0L) == 0L
                    vm.transferBillToSplit()
                    // Still there when the discount is bigger than the bill.
                    if (right && vm.bill.value == null) vm.saveSplit { written = total }
                }
                return@Column
            }
            if (amount != null) Text(when {
                written != null -> "Ghi rồi." + if (dishes) "" else " " + eachShare(parts.values.toList())
                names.size == 1 -> "${MainUiFormatting.shortVnd(amount)}, ai ăn cùng?"
                else -> "${MainUiFormatting.shortVnd(amount)} chia ${names.size}"
            }, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge.merge(TabularNumbers), color = Ink)
            else nextPayer(orders, people.filter { p -> model.table.any { MainUiFormatting.nameMatches(p, it) } }.map { it.id } + ME)?.takeIf { model.table.isNotEmpty() }?.let { id ->
                Text("Bữa này để ${if (id == ME) "tôi" else people.first { it.id == id }.displayName} trả", style = MaterialTheme.typography.titleLarge, color = Ink, textAlign = TextAlign.Center)
            }
            if (written != null) {
                var sending by remember { mutableStateOf(false) }
                MainButton(enabled = !sending, onClick = {
                    sending = true
                    scope.launch {
                        try {
                            val order = vm.currentSessionId.value?.let { vm.repository.observeSessionSummary(it).first() }
                            // Leaving first would cancel the picture halfway.
                            if (order == null || !sendGroupPicture(context, vm.settings, order)) vm.notify("Không còn gì để gửi")
                            nav.back(); nav.tab("ledger")
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            vm.notify("Chưa gửi được ảnh. Thử lại.")
                        } finally {
                            sending = false
                        }
                    }
                }) { Text("Gửi vào nhóm") }
                TextButton(onClick = { nav.back(); nav.tab("ledger") }) { Text("Để sau") }
                return@Column
            }
            val fresh = model.faces.learnable.filterKeys { it in model.table }
            if (fresh.isNotEmpty()) RememberFaces(fresh.keys, model.remember) { model.remember = it }
            if (model.table.isNotEmpty()) MainButton(enabled = !busy, onClick = {
                if (amount != null) {
                    // Only for learning; without consent nothing of the faces goes any further.
                    if (model.remember) vm.fromScan(model.table, fresh, true)
                    vm.updateSplit { it.copy(equalNames = names) }
                    vm.saveSplit { written = amount }
                } else {
                    vm.fromScan(model.table, fresh, model.remember)
                    vm.transferPhotoToSplit()
                    nav.back(); nav.tab(CreateRoute)
                }
            }) { Text(if (amount != null) "Chia luôn" else "Chia tiền") }
            TextButton(onClick = { byHand = !byHand }) { Text("Chọn tay", style = MaterialTheme.typography.labelMedium) }
            if (byHand || !seeing) Lumps((people.map { it.displayName } + model.table).distinct(), { it in model.table }, many = true, onAdd = { adding = true }) { name ->
                if (name in model.table) model.faces.remove(name) else model.faces.add(name)
                model.refresh()
            }
        }
    }

    picking?.let { seen ->
        PersonPickerDialog("Ai đây?", null, people, seen.name,
            onPick = { name ->
                val old = seen.name
                if (name == null) old?.let(model.faces::remove) else model.faces.name(seen, name)
                if (dishes && old != null) {
                    vm.updateBill { if (name == null) it.withoutEater(old) else it.instead(old, name) }
                    if (vm.billBrush.value == old) vm.aimAt(name)
                }
                model.refresh(); picking = null
            },
            onDismiss = {
                if (seen.state == LiveFaces.State.STRANGER) { model.faces.ignore(seen.id); model.refresh() }
                picking = null
            })
    }
    if (adding) PersonPickerDialog("Thêm người", null, people, null,
        onPick = { it?.let(model.faces::add); model.refresh(); adding = false }, onDismiss = { adding = false })
}
