package com.cucno.app.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import android.media.ExifInterface
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.cucno.app.CucNoApplication
import com.cucno.app.Updater
import com.cucno.app.SpentAsk
import com.cucno.app.openInstallUnknownAppsSettings
import com.cucno.app.orderTitle
import com.cucno.app.ui.create.BillState
import com.cucno.core.domain.engine.BillSplitter
import com.cucno.core.domain.model.Allocation
import com.cucno.core.domain.model.AllocationAssignment
import com.cucno.core.domain.model.AllocationStatus
import com.cucno.core.domain.model.CollectionSession
import com.cucno.core.domain.model.DetectedFaceBox
import com.cucno.core.domain.model.FaceSuggestion
import com.cucno.core.domain.model.FaceSuggestionStatus
import com.cucno.core.domain.model.LedgerEvent
import com.cucno.core.domain.model.ME
import com.cucno.core.domain.model.ME_NAME
import com.cucno.core.domain.model.MoneyVnd
import com.cucno.core.domain.model.MonthRecap
import com.cucno.core.domain.model.NormalizedRect
import com.cucno.core.domain.model.NotificationDraft
import com.cucno.core.domain.model.NotificationParseOutcome
import com.cucno.core.domain.model.ParsedBankCredit
import com.cucno.core.domain.model.ParsedDraftLine
import com.cucno.core.domain.model.Payment
import com.cucno.core.domain.model.PaymentSource
import com.cucno.core.domain.model.Person
import com.cucno.core.domain.model.PersonBalanceSummary
import com.cucno.core.domain.model.ReminderDraft
import com.cucno.core.domain.model.SessionLedgerSummary
import com.cucno.core.domain.model.Settlement
import com.cucno.core.domain.model.SplitComputationResult
import com.cucno.core.domain.model.SplitItemInput
import com.cucno.core.domain.model.SplitMode
import com.cucno.core.domain.model.SplitParticipant
import com.cucno.core.domain.model.payerId
import com.cucno.core.domain.model.sameName
import com.cucno.core.domain.model.TextLineRole
import com.cucno.core.domain.repository.MutationResult
import com.cucno.feature.face.EnrollmentResult
import com.cucno.feature.face.FaceEnrollmentManager
import com.cucno.feature.face.FaceMatcher
import com.cucno.feature.face.ModelManifest
import com.cucno.feature.nlp.VietnameseTextParser
import com.cucno.feature.nlp.checkedBy
import com.cucno.feature.notification.BankAllowlist
import com.cucno.feature.notification.ListenerHealthMonitor
import com.cucno.feature.notification.NotificationRuntime
import com.cucno.feature.notification.NotificationSimulator
import com.cucno.feature.notification.RawNotificationFields
import com.cucno.feature.notification.VietnameseBankNotificationParser
import com.cucno.feature.voice.Speech
import com.cucno.feature.voice.dishesIn
import java.io.File
import java.io.IOException
import java.io.Serializable
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SessionData(
    val summary: SessionLedgerSummary,
    val payments: List<Payment>,
    val activeAllocations: List<Allocation>,
    val events: List<LedgerEvent>,
    val reminders: List<ReminderDraft>
) {
    val revision get() = summary.session.revision
    fun allocationsOf(paymentId: String) = activeAllocations.filter { it.paymentId == paymentId }
}

data class SplitRow(
    val id: String = UUID.randomUUID().toString(),
    val personName: String = "",
    val description: String = "",
    val amountText: String = "",
    val personId: String? = null
) : Serializable

data class SplitDraft(
    val title: String = "",
    /** Whoever paid; [ME_NAME] is the person holding the phone. */
    val payerName: String = ME_NAME,
    val mode: SplitMode = SplitMode.CUSTOM_ITEMS,
    val rows: List<SplitRow> = listOf(SplitRow()),
    val expectedTotalText: String = "",
    val equalTotalText: String = "",
    /** Everybody who shares, whoever paid among them if they had some too. */
    val equalNames: List<String> = emptyList()
) : Serializable {
    val names get() = if (mode == SplitMode.EQUAL) equalNames else rows.map { it.personName.trim() }.filter(String::isNotEmpty).distinctBy(String::lowercase)
    val isBlank get() = rows.all { it.personName.isBlank() && it.amountText.isBlank() } && equalNames.isEmpty() && equalTotalText.isBlank()
}

data class Heard(val text: String = "", val level: Float = 0f, val finishing: Boolean = false)

/** Dishes [who] may have asked for, to be settled by a tap. Empty when nothing could be made out. */
data class Doubt(val who: String, val dishes: List<String>)

data class PhotoState(
    val uri: Uri? = null,
    val image: ImageBitmap? = null,
    val loading: Boolean = false,
    val suggestions: List<FaceSuggestion> = emptyList(),
    val assignments: Map<Int, String> = emptyMap(),
    val extras: List<String> = emptyList(),
    val error: String? = null,
    /** Clear faces by their number in the photo; the only ones worth remembering. */
    val clear: Map<Int, DetectedFaceBox> = emptyMap(),
    /** The user agreed to let the app learn the named faces once the order is saved. */
    val remember: Boolean = false
) {
    val participants: List<String>
        get() = (assignments.values + extras).map(String::trim).filter(String::isNotEmpty).distinctBy { it.lowercase() }
}

/** One person's debt before and after a payment; both are shares of what they owed in full. */
data class PaidShare(val person: Person, val before: Float, val after: Float, val remainingVnd: Long)
data class PaidMoment(val shares: List<PaidShare>, val amountVnd: Long, val allClear: Boolean)

fun paidMoment(summary: SessionLedgerSummary, assignments: List<AllocationAssignment>): PaidMoment? {
    val paid = assignments.associate { it.obligationId to it.amountVnd }
    val shares = summary.personSummaries.mapNotNull { ps ->
        val amount = ps.obligations.sumOf { paid[it.obligation.id] ?: 0L }
        if (amount <= 0 || ps.totalOwedVnd <= 0) return@mapNotNull null
        val left = (ps.remainingVnd - amount).coerceAtLeast(0)
        PaidShare(ps.person, ps.remainingVnd.toFloat() / ps.totalOwedVnd, left.toFloat() / ps.totalOwedVnd, left)
    }
    if (shares.isEmpty()) return null
    val amount = paid.values.sum()
    return PaidMoment(shares, amount, allClear = summary.personSummaries.sumOf { it.remainingVnd } <= amount)
}

/** Resolves typed names to saved people (name or alias); unknown names get one fresh id per call site. */
class PersonResolver(private val people: List<Person>) {
    private val fresh = mutableMapOf<String, String>()
    fun id(name: String): String {
        val key = name.trim()
        if (key.equals(ME_NAME, true)) return ME
        return people.firstOrNull { p -> (p.aliases + p.displayName).any { it.trim().equals(key, true) } }?.id
            ?: fresh.getOrPut(key.lowercase()) { "person-" + UUID.randomUUID() }
    }
}

fun computeSplit(draft: SplitDraft, people: List<Person>, resolver: PersonResolver = PersonResolver(people)): SplitComputationResult {
    val splitter = BillSplitter()
    val payer = draft.payerName.trim()
    if (payer.isEmpty()) return SplitComputationResult.ValidationError("Ai ứng tiền?")
    return when (draft.mode) {
        SplitMode.EQUAL -> {
            val total = MainUiFormatting.parseVndInput(draft.equalTotalText)
                ?: return SplitComputationResult.ValidationError("Nhập tổng hóa đơn")
            val sharers = draft.equalNames.map(String::trim).filter(String::isNotEmpty).map { SplitParticipant(resolver.id(it), it) }.distinctBy { it.personId }
            if (sharers.isEmpty()) return SplitComputationResult.ValidationError("Chia cho ai?")
            val payerId = resolver.id(payer)
            // splitEqual needs exactly one payer, also when the payer had nothing: borrow the flag, then set it right.
            val lead = sharers.indexOfFirst { it.personId == payerId }.coerceAtLeast(0)
            when (val r = splitter.splitEqual(total, sharers.mapIndexed { i, p -> p.copy(isPayer = i == lead) })) {
                is SplitComputationResult.Valid -> {
                    val lines = r.lines.map { it.copy(isPayer = it.personId == payerId) }
                    val friends = lines.filterNot { it.isPayer }
                    SplitComputationResult.Valid(lines, friends, r.grandTotalVnd, friends.sumOf { it.amountVnd })
                }
                is SplitComputationResult.ValidationError -> r
            }
        }
        SplitMode.CUSTOM_ITEMS -> {
            val rows = draft.rows.filter { it.personName.isNotBlank() || it.amountText.isNotBlank() }
            if (rows.isEmpty()) return SplitComputationResult.ValidationError("Chưa ghi món nào")
            if (rows.any { it.personName.isBlank() }) return SplitComputationResult.ValidationError("Có dòng chưa có tên")
            val items = rows.map {
                SplitItemInput(it.id, it.personId ?: resolver.id(it.personName), it.personName.trim(),
                    it.description.trim().ifEmpty { "Khoản nợ" }, MainUiFormatting.parseVndInput(it.amountText) ?: 0L)
            }
            // A total is only worth typing when there is a bill to compare with.
            val expected = MainUiFormatting.parseVndInput(draft.expectedTotalText)
            if (expected == null && draft.expectedTotalText.isNotBlank()) return SplitComputationResult.ValidationError("Tổng chưa đúng")
            splitter.splitCustom(items, payerPersonId = resolver.id(payer), expectedGrandTotalVnd = expected)
        }
    }
}

private const val MaxPasteChars = 20_000
private const val READ_AFTER_MILLIS = 200L

@OptIn(ExperimentalCoroutinesApi::class)
class CucNoViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private val graph = (app as CucNoApplication).graph
    val repository = graph.repository
    val allowlist: BankAllowlist = graph.allowlist
    val health: ListenerHealthMonitor = NotificationRuntime.health
    val settings = graph.settings
    val updater = graph.updater

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()
    fun notify(message: String) { _messages.trySend(message) }

    /** By itself once a day and without a word; [byHand] at once, saying what came of it. */
    fun checkUpdate(byHand: Boolean = false) {
        viewModelScope.launch {
            val answered = updater.check(byHand)
            if (byHand && !answered) notify("Chưa hỏi được. Xem lại mạng nhé.") else if (byHand && updater.found == null) notify("Đang là bản mới nhất rồi")
        }
    }

    /** Fetches the new version, or installs it when it is here. */
    fun update() {
        try {
            if (updater.step != Updater.Step.Ready) {
                updater.download(byHand = true)
            } else if (!updater.canInstall()) {
                if (!openInstallUnknownAppsSettings(getApplication())) notify("Không mở được cài đặt nguồn cài ứng dụng")
                else notify("Bật “Cho phép từ nguồn này” rồi bấm Cài lại nhé.")
            } else if (!updater.install()) {
                notify("File hỏng rồi. Tải lại nhé.")
            }
        } catch (_: RuntimeException) {
            // No download service, no shared storage or no installer.
            notify("Máy này không tự cập nhật được")
        }
    }

    /** One look at how far the download is. */
    suspend fun followUpdate() {
        val before = updater.step
        val wrong = updater.follow()
        // The installer only comes up by itself for somebody who asked for it.
        if (wrong != null) notify(wrong) else if (before is Updater.Step.Loading && updater.step == Updater.Step.Ready && updater.wanted) update()
    }

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    val sessions: StateFlow<List<CollectionSession>> =
        repository.observeSessions().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    /** False until the database has answered once, so an empty ledger is not shown as "no orders yet" too early. */
    val loaded: StateFlow<Boolean> =
        repository.observeSessions().map { true }.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    /** The phone's owner first, then everybody saved; empty until the database has answered. */
    val everyone: StateFlow<List<Person>> =
        repository.observePeople().map(::withMe).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    /** Everybody but the phone's owner. */
    val people: StateFlow<List<Person>> =
        repository.observePeople().map { all -> all.filter { it.id != ME } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val pendingDrafts: StateFlow<List<NotificationDraft>> =
        repository.observePendingNotificationDrafts().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val faceCounts: StateFlow<Map<String, Int>> =
        repository.observeFaceTemplateCounts().stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val selected = MutableStateFlow<String?>(null)
    val currentSessionId: StateFlow<String?> = combine(sessions, selected) { list, sel ->
        sel?.takeIf { id -> list.any { it.id == id } } ?: list.firstOrNull()?.id
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val currentData: StateFlow<SessionData?> = currentSessionId
        .flatMapLatest { id -> if (id == null) flowOf(null) else sessionData(id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun selectSession(id: String) { selected.value = id }

    /** What is owed in every order. shortcut: the 60 newest orders, enough until somebody keeps years of them. */
    val orders: StateFlow<List<SessionLedgerSummary>> = sessions
        .flatMapLatest { list ->
            if (list.isEmpty()) flowOf(emptyList()) else combine(list.take(60).map { repository.observeSessionSummary(it.id) }) { it.filterNotNull() }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** For each waiting transfer, the order and person it most likely belongs to. */
    val guesses: StateFlow<Map<String, DraftGuess>> = combine(pendingDrafts, orders) { drafts, orders ->
        drafts.mapNotNull { d -> guessOrder(d, orders)?.let { d.id to it } }.toMap()
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val livePayments: StateFlow<List<Payment>> = graph.ledgerDao.livePayments()
        .map { rows -> rows.map { it.value } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Matching existing payment across all orders, for cross-order duplicate merging. */
    val mergeTargets: StateFlow<Map<String, Payment>> = combine(pendingDrafts, livePayments) { drafts, payments ->
        drafts.mapNotNull { d -> MainUiFormatting.mergeTarget(d, payments)?.let { d.id to it } }.toMap()
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** The order already on screen, so a page opened from it has its rows in the first frame. */
    fun shownData(sessionId: String): SessionData? = currentData.value?.takeIf { it.summary.session.id == sessionId }

    /** Summary re-emits on every ledger table change; payments and allocations are re-read alongside it. */
    fun sessionData(sessionId: String): Flow<SessionData?> = combine(
        repository.observeSessionSummary(sessionId).map { summary ->
            summary?.let {
                Triple(it, graph.ledgerDao.payments(sessionId).map { e -> e.value },
                    graph.ledgerDao.allocations(sessionId).map { e -> e.value }.filter { a -> a.status == AllocationStatus.ACTIVE })
            }
        },
        repository.observeLedgerEvents(sessionId),
        repository.observeReminderDrafts(sessionId)
    ) { core, events, reminders ->
        core?.let { (summary, payments, allocations) ->
            SessionData(summary, payments.sortedByDescending { it.receivedAtMillis }, allocations, events, reminders)
        }
    }

    // ---------- Mutations ----------

    private fun describe(result: MutationResult<*>, success: String): String = when (result) {
        is MutationResult.Success -> success
        is MutationResult.AlreadyProcessed -> "Cái này ghi rồi"
        is MutationResult.RevisionConflict ->
            "Sổ vừa đổi. Xem lại rồi thử lần nữa."
        is MutationResult.ValidationError -> result.message
    }

    private fun mutate(success: String, onSuccess: () -> Unit = {}, block: suspend (actionId: String) -> MutationResult<*>) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                val result = block(UUID.randomUUID().toString())
                notify(describe(result, success))
                if (result is MutationResult.Success) onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                notify(e.message ?: "Có chỗ chưa đúng, xem lại đi")
            } catch (e: IllegalStateException) {
                notify(e.message ?: "Chưa được, thử lại đi")
            } finally {
                _busy.value = false
            }
        }
    }

    fun verifyInScope(data: SessionData, payment: Payment, surplus: Boolean) =
        mutate(if (surplus) "Đã ghi là trả dư" else "Đã nhận vào đơn") { action ->
            repository.verifyPaymentInScope(payment.sessionId, payment.id, data.revision, action, isOverpaymentSurplus = surplus)
        }

    fun markOutOfScope(data: SessionData, payment: Payment) = mutate("Đã bỏ khỏi đơn") { action ->
        repository.markPaymentOutOfScope(payment.sessionId, payment.id, data.revision, action)
    }

    private val _paid = MutableStateFlow<PaidMoment?>(null)
    val paid: StateFlow<PaidMoment?> = _paid.asStateFlow()
    fun paidShown() { _paid.value = null }

    fun confirmAllocations(data: SessionData, payment: Payment, assignments: List<AllocationAssignment>, onDone: () -> Unit) =
        mutate("Đã trừ nợ", { _paid.value = paidMoment(data.summary, assignments); onDone() }) { action ->
            repository.confirmAllocations(payment.sessionId, payment.id, assignments, data.revision, action)
        }

    fun reassign(data: SessionData, payment: Payment, assignments: List<AllocationAssignment>, onDone: () -> Unit) =
        mutate("Đã chuyển người", onDone) { action ->
            repository.reassignPayment(payment.sessionId, payment.id, assignments, data.revision, action)
        }

    fun undo(data: SessionData, payment: Payment) = mutate("Đã hoàn tác") { action ->
        repository.undoPaymentAllocations(payment.sessionId, payment.id, data.revision, action)
    }

    /** Something somebody paid for, shared equally by [names]. */
    fun addSpend(data: SessionData, what: String, amountVnd: Long, payerName: String, names: List<String>, onDone: () -> Unit) {
        val known = everyone.value
        val resolver = PersonResolver(known)
        val draft = SplitDraft(payerName = payerName, mode = SplitMode.EQUAL, equalTotalText = amountVnd.toString(), equalNames = names)
        val result = computeSplit(draft, known, resolver)
        if (result !is SplitComputationResult.Valid || result.collectibleLines.isEmpty()) return notify("Chọn thêm người chia đã")
        val title = what.trim().ifEmpty { "Khoản" }
        val payer = payer(payerName, resolver)
        val turns = data.summary.group.let { g -> if (g != null) g.payers.size == 1 && g.payers[0] != (payer?.id ?: ME) else payer != null }
        mutate(if (turns) "Có hơn một người ứng. App tính giùm rồi." else "Đã thêm $title", onDone) { action ->
            repository.addObligationsToSession(data.summary.session.id, result.lines.map { it.copy(description = title) }, data.revision, action, payer = payer)
        }
    }

    /** Null for the phone's owner. */
    private fun payer(name: String, resolver: PersonResolver): Person? {
        val id = resolver.id(name).takeIf { it != ME } ?: return null
        return everyone.value.firstOrNull { it.id == id } ?: Person(id, name.trim(), createdAtMillis = System.currentTimeMillis())
    }

    /** The user says this money changed hands. */
    fun settle(move: Settlement, onDone: () -> Unit = {}) = mutate(if (move.fromId == ME) "Tôi trả rồi" else "Đã trừ nợ ${nameOf(move.fromId)}", onDone) { action ->
        repository.settle(listOf(move), action)
    }

    /** Sets off what two people owe each other; only ever on request. */
    fun setOff(person: Person, both: BothWays) = mutate("Đã cấn trừ. ${restWords(person.displayName, both.theyOweVnd - both.iOweVnd)}") { action -> repository.settle(both.moves, action, netted = true) }

    /** The bill whose turn it was, shared equally by [names]. What the payer and I owe each other because of it is set off right away. */
    fun payTurn(payerName: String, amountVnd: Long, names: List<String>, onDone: () -> Unit) {
        val known = everyone.value
        val resolver = PersonResolver(known)
        val result = computeSplit(SplitDraft(payerName = payerName, mode = SplitMode.EQUAL, equalTotalText = amountVnd.toString(), equalNames = names), known, resolver)
        if (result !is SplitComputationResult.Valid || result.collectibleLines.isEmpty()) return notify("Chọn thêm người chia đã")
        val payer = payer(payerName, resolver)
        val before = orders.value
        mutate(if (payer == null) "Đã ghi tôi trả" else "Đã ghi $payerName trả", onDone) { action ->
            val session = repository.createSessionWithObligations(orderTitle(System.currentTimeMillis()), payer?.displayName ?: ME_NAME, result.lines, payer = payer)
            selectSession(session.id)
            val all = before + listOfNotNull(repository.observeSessionSummary(session.id).first())
            val targets = when {
                payer != null -> if (result.lines.any { it.personId == ME }) listOf(payer.id) else emptyList()
                else -> result.collectibleLines.map { it.personId }.distinct()
            }
            // Settle each friend under their own action id so undoing one netting never reverses another friend's.
            var latest = all
            for (personId in targets) {
                val moves = bothWays(latest, personId)?.moves.orEmpty()
                if (moves.isNotEmpty()) {
                    try {
                        repository.settle(moves, "$action-$personId", netted = true)
                        latest = latest.map { o -> repository.observeSessionSummary(o.session.id).first() ?: o }
                    } catch (_: IllegalArgumentException) {
                    }
                }
            }
            MutationResult.Success(Unit, session.revision)
        }
    }

    fun undoSettlement(payment: Payment, onDone: () -> Unit = {}) = mutate("Đã hoàn tác", onDone) { action -> repository.undoSettlement(payment.id, action) }

    /** Says who sent a payment in an order where only the sum counts, not the dishes. */
    fun assignSender(data: SessionData, payment: Payment, person: Person, onDone: () -> Unit) = mutate("Đã trừ nợ ${person.displayName}", onDone) { action ->
        repository.verifyPaymentInScope(payment.sessionId, payment.id, data.revision, action, assignedPersonId = person.id)
    }

    private fun nameOf(id: String) = everyone.value.firstOrNull { it.id == id }?.displayName.orEmpty()

    fun updateObligation(data: SessionData, obligationId: String, description: String, amountVnd: Long) = mutate("Đã sửa khoản") { action ->
        repository.updateObligation(data.summary.session.id, obligationId, description, amountVnd, data.revision, action)
    }

    fun voidObligations(data: SessionData, obligationIds: List<String>) = mutate("Đã xóa khoản") { action ->
        repository.voidObligations(data.summary.session.id, obligationIds, data.revision, action)
    }

    fun addAlias(person: Person, alias: String) = launchSafely {
        val name = alias.trim()
        val owner = everyone.value.find { MainUiFormatting.nameMatches(it, name) }
        when {
            name.isEmpty() -> Unit
            owner != null -> notify("“$name” đã là tên của ${owner.displayName}")
            else -> {
                repository.upsertPerson(person.copy(aliases = person.aliases + name))
                notify("Đã nhớ “$name” là ${person.displayName}")
            }
        }
    }

    fun removeAlias(person: Person, alias: String) = launchSafely {
        repository.upsertPerson(person.copy(aliases = person.aliases - alias))
        notify("Đã bỏ “$alias”")
    }

    fun renamePerson(person: Person, name: String) = launchSafely {
        repository.renamePerson(person.id, name)
        notify("Đã đổi tên thành ${name.trim()}")
    }

    fun deletePerson(person: Person, onDeleted: () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        launchSafely {
            try {
                repository.deletePerson(person.id)
                notify("Đã xóa ${person.displayName}")
                onDeleted()
            } finally {
                _busy.value = false
            }
        }
    }

    fun renameSession(sessionId: String, title: String) = launchSafely {
        repository.renameSession(sessionId, title)
        notify("Đã đổi tên đơn")
    }

    fun deleteSession(session: CollectionSession) = launchSafely {
        repository.deleteSession(session.id)
        if (session.id == DEMO_SESSION) people.value.filter { it.id in DEMO_PEOPLE && faceCounts.value[it.id] == null }.forEach {
            // The example's people go with it, unless the user has put them in a real order.
            try { repository.deletePerson(it.id) } catch (_: IllegalArgumentException) { }
        }
        notify("Đã xóa “${session.title}”")
    }

    fun generateReminder(sessionId: String, personId: String) = mutate("Đã soạn lời nhắc") {
        val summary = repository.observeSessionSummary(sessionId).first()
        val payee = if (summary?.group != null) ME_NAME else summary?.session?.payerName ?: ME_NAME
        repository.generateReminderDraft(sessionId, personId, settings.payTo(payee))
    }

    private fun launchSafely(block: suspend () -> Unit) = viewModelScope.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            notify(e.message ?: "Chưa được, thử lại đi")
        }
    }

    private val bankParser = VietnameseBankNotificationParser()

    /** One transaction line pasted by the user; null when it is not clearly money coming in. */
    fun parsePasted(text: String): ParsedBankCredit? =
        (bankParser.parsePasted(text, System.currentTimeMillis()) as? NotificationParseOutcome.ParsedCredit)?.credit

    fun createManualPayment(
        sessionId: String, amountVnd: Long, sender: String, note: String, txnCode: String,
        verifyNow: Boolean, pasted: ParsedBankCredit?, onCreated: (Payment) -> Unit
    ) {
        if (_busy.value) return
        _busy.value = true
        launchSafely {
            try {
                val before = graph.ledgerDao.payments(sessionId).map { it.value.id }.toSet()
                val payment = repository.createManualOrPastedPayment(
                    sessionId, amountVnd, if (pasted == null) PaymentSource.MANUAL else PaymentSource.PASTE,
                    accountMask = pasted?.accountMask, occurredAtMillis = pasted?.occurredAtMillis, txnCode = txnCode.ifBlank { null },
                    senderName = sender.ifBlank { null }, note = note.ifBlank { null }, verifyInScopeImmediately = verifyNow
                )
                notify(if (payment.id in before) "Khoản này có trong sổ rồi"
                    else "Đã thêm ${MoneyVnd.formatVnd(payment.amountVnd)}")
                onCreated(payment)
            } finally {
                _busy.value = false
            }
        }
    }

    fun acceptDraft(draft: NotificationDraft, sessionId: String, onPayment: (Payment) -> Unit) = launchSafely {
        val result = repository.resolveSuspectDuplicate(draft.id, null, sessionId)
        notify(describe(result, "Đã đưa vào đơn"))
        ((result as? MutationResult.Success)?.value)?.let(onPayment)
    }

    /** The user agreed with the guess: takes the money into that order and clears the debt in one go. */
    fun acceptGuess(draft: NotificationDraft, guess: DraftGuess, onPayment: (Payment) -> Unit) {
        var payment: Payment? = null
        mutate("Đã trừ nợ ${guess.candidate.personName}", { payment?.let(onPayment) }) { action ->
            val before = repository.observeSessionSummary(guess.sessionId).first()
            val result = repository.acceptDraftAndAllocate(draft.id, guess.sessionId, guess.candidate.personId, guess.candidate.assignments, action)
            if (result is MutationResult.Success) {
                payment = result.value
                if (before != null && before.group == null) _paid.value = paidMoment(before, guess.candidate.assignments)
            }
            result
        }
    }

    /** Cash in hand, or money the app never saw: records it and clears the person's debts, oldest first. */
    fun markPaid(data: SessionData, ps: PersonBalanceSummary, amountVnd: Long, onPaid: () -> Unit = {}) = mutate("Đã trừ nợ ${ps.person.displayName}", onPaid) { action ->
        val id = data.summary.session.id
        if (data.summary.group != null) return@mutate repository.settle(listOf(Settlement(id, ps.person.id, ME, amountVnd)), action)
        val before = repository.observeSessionSummary(id).first()
        val result = repository.recordDirectPayment(id, ps.person.id, ps.person.displayName, amountVnd, data.revision, action)
        if (result is MutationResult.Success && before != null) _paid.value = paidMoment(before, result.value)
        result
    }

    fun mergeDraft(draft: NotificationDraft, paymentId: String) = launchSafely {
        notify(describe(repository.resolveSuspectDuplicate(draft.id, paymentId, null), "Đã gộp"))
    }

    fun dismissDraft(draft: NotificationDraft) = launchSafely {
        notify(if (repository.dismissNotificationDraft(draft.id)) "Đã bỏ qua" else "Cái này xử lý rồi")
    }

    // ---------- Notification simulator ----------

    private val _simResults = MutableStateFlow<Map<String, String>>(emptyMap())
    val simResults: StateFlow<Map<String, String>> = _simResults.asStateFlow()

    private fun outcomeLabel(outcome: NotificationParseOutcome, draft: NotificationDraft?): String = when (outcome) {
        is NotificationParseOutcome.ParsedCredit -> when {
            draft == null -> "Đã tạo nháp"
            draft.linkedPaymentId != null -> "Đã liên kết GD có sẵn"
            else -> "Đã tạo nháp"
        }
        is NotificationParseOutcome.IgnoredDebit -> "Đã bỏ qua: Ghi nợ"
        is NotificationParseOutcome.IgnoredOtpOrPromo -> if (outcome.reason == "otp") "Đã bỏ qua: OTP" else "Đã bỏ qua: Khuyến mãi"
        is NotificationParseOutcome.IgnoredMaskedOrUnknown -> "Đã bỏ qua: Nội dung ẩn"
        NotificationParseOutcome.IgnoredUnallowedPackage -> "Đã bỏ qua: Ứng dụng chưa bật"
    }

    fun simulate(n: NotificationSimulator.SimulatedNotification) = launchSafely {
        allowlist.setEnabled(BankAllowlist.DEMO_BANK_PACKAGE, true)
        val r = graph.bridge.processNotification(n.packageName, n.key, System.currentTimeMillis()) {
            RawNotificationFields(n.title, null, n.bigText)
        }
        _simResults.update { it + (n.key to outcomeLabel(r.outcome, r.draft)) }
    }

    fun simulateAll() = launchSafely {
        allowlist.setEnabled(BankAllowlist.DEMO_BANK_PACKAGE, true)
        val results = NotificationSimulator.runAll(graph.bridge)
        _simResults.value = NotificationSimulator.scenario().zip(results).associate { (n, r) -> n.key to outcomeLabel(r.outcome, r.draft) }
    }

    fun refreshListenerPermission(forceRebind: Boolean = false) {
        NotificationRuntime.refreshAndRebind(getApplication(), force = forceRebind)
    }

    // ---------- Create: split ----------

    // Unsaved input lives in the saved state: Android may kill the app while the user copies a message elsewhere.
    private val _split = saved.getMutableStateFlow("split", SplitDraft())
    val split: StateFlow<SplitDraft> = _split.asStateFlow()
    private val _createTab = saved.getMutableStateFlow("createTab", 0)
    val createTab: StateFlow<Int> = _createTab.asStateFlow()
    fun setCreateTab(tab: Int) { _createTab.value = tab }

    /** Text or a picture shared from another app starts a new order. */
    fun openShared(text: String?, image: Uri?) {
        if (image != null) { setCreateTab(TAB_BILL); readBill(image) }
        else if (!text.isNullOrBlank()) { setPasteText(text); setCreateTab(TAB_TEXT) }
    }
    /** A bill that has just been paid, before it is known who had some of it. */
    fun startSpent(amountVnd: Long) {
        clearPhoto()
        _split.value = SplitDraft(mode = SplitMode.EQUAL, equalTotalText = amountVnd.toString(), equalNames = listOf(ME_NAME))
    }
    fun updateSplit(transform: (SplitDraft) -> SplitDraft) = _split.update(transform)
    fun removeRow(id: String) = updateSplit { d -> d.copy(rows = d.rows.filterNot { it.id == id }) }

    fun saveSplit(onSaved: () -> Unit) {
        if (_busy.value) return
        val draft = _split.value
        val resolver = PersonResolver(everyone.value)
        val result = computeSplit(draft, everyone.value, resolver)
        if (result !is SplitComputationResult.Valid || result.collectibleLines.isEmpty()) {
            notify("Chưa lưu được, xem lại tổng và các dòng")
            return
        }
        val payer = payer(draft.payerName, resolver)
        _busy.value = true
        launchSafely {
            try {
                val session = repository.createSessionWithObligations(draft.title.trim().ifEmpty { orderTitle(System.currentTimeMillis()) },
                    payer?.displayName ?: ME_NAME, result.lines, payer = payer)
                // An order for exactly that much is the answer to "who was it for".
                settings.spent?.takeIf { it.amountVnd == result.grandTotalVnd }?.let { SpentAsk(getApplication()).answered(it.atMillis) }
                selectSession(session.id)
                _split.value = SplitDraft()
                _pasteText.value = ""
                _draftLines.value = emptyList()
                _draftPayer.value = null
                notify("Đã lưu “${session.title}”")
                onSaved()
                learnFaces()
                _photo.value = PhotoState()
            } finally {
                _busy.value = false
            }
        }
    }

    /** Fills the form with an order the group has had before; whoever is not there today is taken out by hand. */
    fun repeatOrder(sessionId: String) = launchSafely {
        val session = sessions.value.first { it.id == sessionId }
        val names = everyone.value.associate { it.id to it.displayName }
        val items = graph.ledgerDao.items(sessionId).map { it.value }.filterNot { it.isVoided }
        // A name made up from the date says nothing about today.
        val title = session.title.takeUnless { Regex("Đơn \\d\\d/\\d\\d").matches(it) }.orEmpty()
        _split.value = SplitDraft(title, items.firstOrNull()?.payerId?.let(names::get) ?: ME_NAME, SplitMode.CUSTOM_ITEMS,
            items.map { SplitRow(personName = names[it.personId].orEmpty(), description = it.description, amountText = it.amountVnd.toString(), personId = it.personId) })
        _createTab.value = TAB_SPLIT
        notify("Chép rồi. Ai không ăn thì bỏ ra.")
    }

    // ---------- Create: paste text ----------

    private val parser by lazy { VietnameseTextParser() } // loads its model, so first used off the main thread
    private var reading: Job? = null
    private var hearings = listOf<Speech>()
    private val _pasteText = saved.getMutableStateFlow("pasteText", "")
    val pasteText: StateFlow<String> = _pasteText.asStateFlow()
    private val _draftLines = saved.getMutableStateFlow<List<ParsedDraftLine>>("draftLines", emptyList())
    val draftLines: StateFlow<List<ParsedDraftLine>> = _draftLines.asStateFlow()
    private val _draftPayer = saved.getMutableStateFlow<String?>("draftPayer", null)
    private val _newcomers = saved.getMutableStateFlow<List<String>>("newcomers", emptyList())
    /** A name in the message nobody goes by yet; the app asks once and remembers the answer. */
    val askWho: StateFlow<String?> = combine(_draftLines, _draftPayer, everyone, _newcomers, ::nameToAsk)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** [person] null means somebody new. */
    fun answerWho(name: String, person: Person?) {
        if (person == null) return _newcomers.update { it + name }
        if (sameName(_draftPayer.value, name)) _draftPayer.value = person.displayName
        _draftLines.update { lines -> lines.map {
            if (it.matchedPersonId == null && it.ambiguousPersonIds.isEmpty() && sameName(it.personName, name)) it.copy(personName = person.displayName, matchedPersonId = person.id) else it
        } }
        learn(name, person)
    }

    /** What the user says about a line; a name they had to put right is remembered for next time. */
    fun correctLine(line: ParsedDraftLine, person: Person?, typed: String, role: TextLineRole, amountVnd: Long?) {
        val before = everyone.value.firstOrNull { it.id == line.matchedPersonId }
        val heard = if (before != null) heardAs(line, before) else line.personName.takeIf { line.ambiguousPersonIds.isEmpty() }
        editLine(line.id) { MainUiFormatting.editLine(it.copy(amountVnd = amountVnd), person, typed, role) }
        if (person != null && heard != null && person.id != line.matchedPersonId) learn(heard, person)
    }

    private fun learn(name: String, person: Person) = launchSafely {
        val all = everyone.value
        if (all.any { sameName(it.displayName, name) }) return@launchSafely
        all.filter { it.id != person.id && it.aliases.any { a -> sameName(a, name) } }
            .forEach { repository.upsertPerson(it.copy(aliases = it.aliases.filterNot { a -> sameName(a, name) })) }
        if (person.aliases.none { sameName(it, name) }) repository.upsertPerson(person.copy(aliases = person.aliases + name, createdAtMillis = if (person.createdAtMillis == 0L) System.currentTimeMillis() else person.createdAtMillis))
        notify("Nhớ rồi: $name là ${person.displayName}")
    }

    fun setPasteText(input: String) {
        // Saved state must stay well under Android's 1 MB limit.
        val text = input.take(MaxPasteChars)
        if (text.length < input.length) notify("Dài quá, chỉ giữ $MaxPasteChars ký tự đầu")
        _pasteText.value = text
        reading?.cancel()
        reading = viewModelScope.launch {
            if (text.isNotBlank()) delay(READ_AFTER_MILLIS)
            val read = withContext(Dispatchers.Default) {
                // "toi" may just be the evening, so the phone's owner only takes part under the names others call them.
                val known = everyone.value.mapNotNull { p -> if (p.id != ME) p else p.aliases.firstOrNull()?.let { p.copy(displayName = it) } }
                fun parse(t: String) = parser.parse(t, known, _photo.value.participants.filterNot { it == ME_NAME })
                val spoken = hearings.filter { it.text in text }
                parse(text).let { r -> if (spoken.isEmpty()) r else r.checkedBy(spoken.flatMap { s -> s.otherwise.map { parse(text.replace(s.text, it)) } }) }
            }
            _draftLines.value = withOwnParts(read, everyone.value)
            _draftPayer.value = read.payerName
        }
    }

    fun editLine(lineId: String, edit: (ParsedDraftLine) -> ParsedDraftLine) =
        _draftLines.update { lines -> lines.map { if (it.id == lineId) edit(it) else it } }

    fun dropLine(lineId: String) = _draftLines.update { lines -> lines.filter { it.id != lineId } }

    fun transferTextToSplit() {
        // Lines of the text before the last key press must not be used.
        reading?.takeIf { it.isActive }?.let { job -> viewModelScope.launch { job.join(); transferTextToSplit() }; return }
        val known = everyone.value.associateBy { it.id }
        val rows = _draftLines.value.filter(MainUiFormatting::isReady).map {
            SplitRow(personName = it.matchedPersonId?.let(known::get)?.displayName ?: it.personName ?: "",
                description = it.description, amountText = it.amountVnd.toString(), personId = it.matchedPersonId)
        }
        if (rows.isEmpty()) return notify("Chưa có dòng nào dùng được")
        // A bill total in the message that agrees with the lines has already done the checking.
        val checked = _draftLines.value.any { it.role == TextLineRole.BILL_TOTAL && !it.needsReview } && _draftLines.value.none { it.role != TextLineRole.PAYMENT_CLAIM && it.needsReview }
        val payer = _draftPayer.value?.let { name -> known.values.firstOrNull { MainUiFormatting.nameMatches(it, name) }?.displayName ?: name }
        _split.update { it.copy(mode = SplitMode.CUSTOM_ITEMS, rows = rows, payerName = payer ?: it.payerName,
            expectedTotalText = if (checked) rows.sumOf { r -> r.amountText.toLong() }.toString() else "") }
        _createTab.value = TAB_SPLIT
    }

    // ---------- Create: speak ----------

    private val _heard = MutableStateFlow<Heard?>(null)
    /** What has been heard so far; null when not listening. */
    val heard: StateFlow<Heard?> = _heard.asStateFlow()
    @Volatile private var stopListening = false
    private var listenJob: Job? = null

    /** Needs the microphone permission. The words end up in the message box, where they are read like any other message. */
    fun listen() = hear(people.value.map { it.displayName } + _photo.value.participants) { speech ->
        hearings = hearings + speech
        setPasteText(listOf(_pasteText.value.trim(), speech.text).filter(String::isNotEmpty).joinToString("\n"))
    }

    private fun hear(names: List<String>, dishes: List<String> = emptyList(), onSpeech: (Speech) -> Unit) {
        if (_heard.value != null) return
        stopListening = false
        _heard.value = Heard()
        listenJob = viewModelScope.launch {
            try {
                val speech = graph.speech.listen(names, { stopListening }, onLevel = { v -> _heard.update { it?.copy(level = v) } },
                    onHeard = { t -> _heard.update { it?.copy(text = t) } }, dishes = dishes)
                if (speech.text.isBlank()) notify("Chưa nghe được gì. Nói gần máy hơn.") else onSpeech(speech)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Microphone taken by a call, or the speech library cannot load on this phone.
                notify("Máy này chưa nghe được. Gõ hoặc chạm giúp.")
            } finally {
                listenJob = null
                _heard.value = null
            }
        }
    }

    fun stopListening() { stopListening = true; _heard.update { it?.copy(finishing = true) } }

    fun cancelListening() {
        stopListening = true
        listenJob?.cancel()
        listenJob = null
        _heard.value = null
    }

    // ---------- Create: bill ----------

    private val _bill = saved.getMutableStateFlow<BillState?>("bill", null)
    val bill: StateFlow<BillState?> = _bill.asStateFlow()
    private val _billReading = MutableStateFlow(false)
    val billReading: StateFlow<Boolean> = _billReading.asStateFlow()
    private val _billError = MutableStateFlow<String?>(null)
    val billError: StateFlow<String?> = _billError.asStateFlow()
    private val _billBrush = saved.getMutableStateFlow<String?>("billBrush", null)
    /** Who the next tapped dish is for: a name, [EVERYBODY], or nobody yet. */
    val billBrush: StateFlow<String?> = _billBrush.asStateFlow()

    private val shots get() = File(getApplication<Application>().cacheDir, "shots")

    /** Where the camera should put the next photo of a bill. */
    fun newShot(): Uri {
        val app = getApplication<Application>()
        shots.mkdirs()
        return FileProvider.getUriForFile(app, app.packageName + ".files", File(shots, "bill-${System.currentTimeMillis()}.jpg"))
    }

    fun readBill(uri: Uri) {
        if (_billReading.value) return
        _billReading.value = true
        _billError.value = null
        viewModelScope.launch {
            try {
                val draft = graph.billReader.readBill(uri, people.value)
                if (draft.items.isEmpty()) _billError.value = "Không đọc được món nào. Chụp thẳng, đủ sáng, rõ cột giá."
                else {
                    val payer = _split.value.payerName.trim().ifEmpty { ME_NAME }
                    _bill.value = BillState.of(draft, payer, _photo.value.participants)
                    _billBrush.value = _bill.value?.eaters?.firstOrNull { it != payer } ?: payer
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                _billError.value = "Không mở được ảnh này. Chọn ảnh khác."
            } finally {
                // Photos taken for reading are not kept.
                withContext(Dispatchers.IO) { shots.deleteRecursively() }
                _billReading.value = false
            }
        }
    }

    fun updateBill(change: (BillState) -> BillState) = _bill.update { it?.let(change) }
    fun clearBill() { _bill.value = null; _billBrush.value = null; _billError.value = null; _doubt.value = null }
    /** Picks who the next dish is for, bringing them to the table first. Tapping somebody who has had nothing sends them away again. */
    fun pickEater(name: String) {
        val s = _bill.value ?: return
        if (name == EVERYBODY) { _billBrush.value = name; return }
        if (_billBrush.value == name && s.owners.values.none { name in it }) { _bill.value = s.withoutEater(name); _billBrush.value = null; return }
        aimAt(name)
    }
    /** The next dishes are for [name], whom the camera is pointed at; null while it is not clear who that is. */
    fun aimAt(name: String?) {
        val s = _bill.value ?: return
        val next = if (name == null) s else s.withEater(name)
        _bill.value = next
        val who = next.eaters.firstOrNull { it.equals(name, true) }
        // A question about the one before would only be in the way; their dish still counts as left.
        if (who != _billBrush.value) _doubt.value = null
        _billBrush.value = who
    }
    fun giveItem(itemId: String) {
        val who = _billBrush.value ?: return notify("Chọn người trước đã")
        _doubt.value = null
        updateBill { if (who == EVERYBODY) it.toggleAll(itemId) else it.toggle(itemId, who) }
    }
    /** One more portion of something they already have. */
    fun giveMore(itemId: String) = updateBill { s -> _billBrush.value?.let { s.give(itemId, it) } ?: s }

    private val _doubt = MutableStateFlow<Doubt?>(null)
    /** What was said but not made out for certain. */
    val doubt: StateFlow<Doubt?> = _doubt.asStateFlow()

    /** What the one picked now had, said aloud. Only what is certain is written down, the rest is asked. */
    fun hearDishes() {
        val who = _billBrush.value ?: return
        val menu = _bill.value?.bill?.items?.map { it.name }?.filter(String::isNotBlank)?.distinct() ?: return
        _doubt.value = null
        hear(emptyList(), menu) { speech ->
            val heard = dishesIn(speech, menu)
            val eater = if (heard.everybody) EVERYBODY else who
            updateBill { heard.sure.entries.fold(it) { s, (dish, portions) -> s.giveNamed(menu[dish], eater, portions) } }
            if (heard.maybe.isNotEmpty() || heard.sure.isEmpty()) _doubt.value = Doubt(eater, heard.maybe.map(menu::get))
        }
    }

    /** The user says which dish it was. */
    fun settleDoubt(dish: String) {
        val who = _doubt.value?.who ?: return
        _doubt.value = null
        updateBill { it.giveNamed(dish, who, 1) }
    }

    /** The bill can have the same dish on two lines; the one with a portion left goes first. */
    private fun BillState.giveNamed(dish: String, who: String, portions: Int): BillState {
        val item = bill.items.filter { it.name == dish }.let { same -> same.firstOrNull { free(it) > 0 } ?: same.firstOrNull() } ?: return this
        return if (who != EVERYBODY) give(item.id, who, portions) else if (item.id in shared) this else toggleAll(item.id)
    }

    fun transferBillToSplit() {
        val s = _bill.value ?: return
        val lines = try {
            s.lines()
        } catch (_: IllegalArgumentException) {
            return notify("Giảm giá lớn hơn cả hóa đơn rồi")
        } catch (_: ArithmeticException) {
            return notify("Số tiền lớn quá")
        }
        if (lines.isEmpty()) return notify("Hóa đơn 0đ rồi, không cần chia")
        val rows = lines.map { SplitRow(personName = it.displayName, description = it.description, amountText = it.amountVnd.toString()) }
        _split.update { it.copy(title = it.title.ifBlank { s.bill.title.orEmpty() }, mode = SplitMode.CUSTOM_ITEMS, rows = rows,
            expectedTotalText = s.whole(lines).toString()) }
        clearBill()
        _createTab.value = TAB_SPLIT
    }

    // ---------- Create: photo ----------

    private val _photo = MutableStateFlow(PhotoState())
    val photo: StateFlow<PhotoState> = _photo.asStateFlow()

    private var photoJob: Job? = null

    fun clearPhoto() { photoJob?.cancel(); _photo.value = PhotoState() }
    fun assignFace(index: Int, name: String?) = _photo.update {
        it.copy(assignments = if (name.isNullOrBlank()) it.assignments - index else it.assignments + (index to name.trim()))
    }
    fun addExtraParticipant(name: String) = _photo.update { if (name.isBlank()) it else it.copy(extras = it.extras + name.trim()) }
    fun rememberFaces(on: Boolean) = _photo.update { it.copy(remember = on) }

    /** Faces the user named that the app would not have recognised by itself. */
    fun newFaces(photo: PhotoState): Map<Int, String> = photo.assignments.filter { (index, name) ->
        val s = photo.suggestions.firstOrNull { it.faceIndex == index }
        index in photo.clear && (s?.status != FaceSuggestionStatus.SUGGESTED || !s.suggestedPersonName.equals(name, true))
    }

    /** One camera frame of the scan screen. */
    suspend fun lookAt(frame: Bitmap, wanted: (NormalizedRect) -> Boolean) = graph.faceEngine.look(frame, wanted)

    suspend fun faceTemplates() = repository.getAllFaceTemplates(ModelManifest.RECOGNIZER_VERSION)

    /** Who the scan screen found, as if they had been named in a photo: the split page and face learning take it from there. */
    fun fromScan(names: List<String>, faces: Map<String, DetectedFaceBox>, remember: Boolean) {
        photoJob?.cancel()
        val seen = faces.filterKeys { it in names }.entries.toList()
        _photo.value = PhotoState(
            assignments = seen.indices.associateWith { seen[it].key },
            clear = seen.indices.associateWith { seen[it].value },
            extras = names - faces.keys,
            remember = remember
        )
    }

    private suspend fun learnFaces() {
        val photo = _photo.value
        if (!photo.remember) return
        var learned = 0
        val known = repository.observePeople().first()
        for ((index, name) in newFaces(photo)) {
            val person = known.filter { MainUiFormatting.nameMatches(it, name) }.singleOrNull() ?: continue
            if ((faceCounts.value[person.id] ?: 0) >= FaceEnrollmentManager.MAX_PHOTOS) continue
            graph.enrollment.remember(person.id, photo.clear.getValue(index))
            learned++
        }
        _photo.value = PhotoState()
        if (learned > 0) notify("Đã nhớ mặt $learned người")
    }

    fun removeParticipant(name: String) = _photo.update { s ->
        s.copy(assignments = s.assignments.filterValues { !it.equals(name, true) }, extras = s.extras.filterNot { it.equals(name, true) })
    }

    fun onPhotoPicked(uri: Uri) {
        photoJob?.cancel()
        _photo.value = PhotoState(uri = uri, loading = true)
        photoJob = viewModelScope.launch {
            val image = try {
                withContext(Dispatchers.IO) { decodeForDisplay(uri) }.asImageBitmap()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
            if (image == null) {
                _photo.update { it.copy(uri = null, loading = false, error = "Không đọc được ảnh này. Chọn ảnh khác.") }
                return@launch
            }
            try {
                val faces = graph.faceEngine.detectAndExtract(uri.toString())
                val templates = repository.getAllFaceTemplates(ModelManifest.RECOGNIZER_VERSION)
                val suggestions = FaceMatcher.match(faces, templates, everyone.value.associateBy { it.id })
                val clear = suggestions.zip(faces).filter { (_, face) -> graph.enrollment.isClear(face) }.associate { (s, face) -> s.faceIndex to face }
                _photo.update { it.copy(image = image, loading = false, suggestions = suggestions, clear = clear,
                    assignments = suggestions.mapNotNull { s -> s.suggestedPersonName?.let { s.faceIndex to it } }.toMap(),
                    error = if (suggestions.isEmpty()) "Không thấy mặt ai. Tự thêm tên ở dưới." else null) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Missing native library, model or corrupt image: keep the photo, offer manual entry.
                ensureActive()
                _photo.update { it.copy(image = image, loading = false,
                    error = "Máy này không nhận mặt được. Tự thêm tên ở dưới.") }
            }
        }
    }

    private fun decodeForDisplay(uri: Uri): Bitmap {
        val resolver = getApplication<Application>().contentResolver
        val maxSide = 1600
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                val longest = max(info.size.width, info.size.height)
                if (longest > maxSide) decoder.setTargetSampleSize(ceil(longest / maxSide.toDouble()).toInt())
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        val sample = max(1, ceil(max(bounds.outWidth, bounds.outHeight) / maxSide.toDouble()).toInt())
        val decoded = resolver.openInputStream(uri).use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: error("decode failed")
        val orientation = try {
            resolver.openInputStream(uri).use {
                if (it == null) ExifInterface.ORIENTATION_NORMAL
                else ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        } catch (_: Throwable) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val m = android.graphics.Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
        }
        if (m.isIdentity) return decoded
        return try {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true).also { if (it !== decoded) decoded.recycle() }
        } catch (_: Throwable) {
            decoded
        }
    }

    fun transferPhotoToSplit() {
        val names = _photo.value.participants
        if (names.isEmpty()) return notify("Chưa chọn ai")
        // Whoever holds the camera ate too.
        _split.update { it.copy(mode = SplitMode.EQUAL, equalNames = (listOf(ME_NAME) + names).distinctBy(String::lowercase)) }
        _createTab.value = TAB_SPLIT
    }

    /** The newest order that can be had again, as long as nothing has been entered for a new one. */
    val again: StateFlow<LastOrder?> = combine(orders, combine(_split, _pasteText, _bill, _photo) { split, text, bill, photo ->
        split.isBlank && text.isBlank() && bill == null && photo.image == null && !photo.loading && photo.participants.isEmpty()
    }) { orders, blank ->
        orders.firstOrNull { it.canRepeat() }?.takeIf { blank }?.let { o ->
            LastOrder(o.session, o.group?.people ?: o.personSummaries.map { it.person }, againHeading(o.session.createdAtMillis, System.currentTimeMillis()))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setSplitMode(mode: SplitMode) = updateSplit { d ->
        d.copy(mode = mode, equalNames = if (mode == SplitMode.EQUAL && d.equalNames.isEmpty()) (listOf(ME_NAME) + d.names).distinctBy(String::lowercase) else d.equalNames)
    }

    // ---------- The month ----------

    /** Last month, for as long as its picture is worth offering: the first days of the new one, until it has been looked at. */
    val monthToShow: StateFlow<YearMonth?> = sessions.map {
        val today = LocalDate.now()
        val month = YearMonth.from(today).minusMonths(1)
        month.takeIf { today.dayOfMonth <= 10 && settings.recapSeen != "$it" && (recap(it)?.orders ?: 0) >= 2 }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    suspend fun recap(month: YearMonth): MonthRecap? {
        fun start(m: YearMonth) = m.atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return repository.monthRecap(start(month), start(month.plusMonths(1)))
    }

    // ---------- Face profiles ----------

    private val _faceBusy = MutableStateFlow(false)
    val faceBusy: StateFlow<Boolean> = _faceBusy.asStateFlow()

    fun enrollFace(personId: String, uris: List<Uri>) {
        if (uris.isEmpty() || _faceBusy.value) return
        _faceBusy.value = true
        viewModelScope.launch {
            try {
                when (val r = graph.enrollment.enroll(personId, uris.map(Uri::toString))) {
                    is EnrollmentResult.Success -> notify("Đã nhớ ${r.templates.size} mẫu mặt")
                    is EnrollmentResult.Rejected -> notify(r.message)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                notify("Chưa nhớ được mặt. Thử ảnh khác.")
            } finally {
                _faceBusy.value = false
            }
        }
    }

    fun deleteFaceTemplates(personId: String) = launchSafely {
        val n = graph.enrollment.deleteTemplates(personId)
        notify("Đã xóa $n mẫu mặt")
    }

    // ---------- Example and backup ----------

    fun openExample() = launchSafely {
        val session = repository.seedPhucDemoScenario()
        selectSession(session.id)
        notify("Đơn mẫu đây, nghịch thoải mái")
    }

    fun saveBackup(uri: Uri) = launchSafely {
        val json = repository.exportBackup()
        val saved = withContext(Dispatchers.IO) {
            try {
                getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.toByteArray()) } != null
            } catch (_: IOException) {
                false
            }
        }
        notify(if (saved) "Đã lưu bản sao. File có tên và số tiền, cất kỹ nha." else "Không ghi được vào đây. Chọn chỗ khác.")
    }

    fun restoreBackup(uri: Uri) = launchSafely {
        val json = withContext(Dispatchers.IO) {
            try {
                getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                    buildString {
                        val chunk = CharArray(8192)
                        while (true) {
                            val n = reader.read(chunk)
                            if (n < 0) break
                            append(chunk, 0, n)
                            require(length <= MAX_BACKUP_CHARS) { "File to quá, không phải bản sao của app" }
                        }
                    }
                }
            } catch (_: IOException) {
                null
            }
        } ?: return@launchSafely notify("Không đọc được file này")
        repository.restoreBackup(json)
        notify("Đã khôi phục sổ")
    }

    companion object {
        const val TAB_PHOTO = 0
        const val TAB_BILL = 1
        const val TAB_TEXT = 2
        const val TAB_SPLIT = 3
        const val EVERYBODY = "Cả nhóm"
        private const val MAX_BACKUP_CHARS = 20_000_000
        private const val DEMO_SESSION = "S1"
        private val DEMO_PEOPLE = setOf("P01", "P02", "P03", "P04")
    }
}
