package com.debtflow.app.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.debtflow.app.DebtFlowApplication
import com.debtflow.core.domain.engine.BillSplitter
import com.debtflow.core.domain.model.Allocation
import com.debtflow.core.domain.model.AllocationAssignment
import com.debtflow.core.domain.model.AllocationStatus
import com.debtflow.core.domain.model.CollectionSession
import com.debtflow.core.domain.model.FaceSuggestion
import com.debtflow.core.domain.model.LedgerEvent
import com.debtflow.core.domain.model.MoneyVnd
import com.debtflow.core.domain.model.NotificationDraft
import com.debtflow.core.domain.model.NotificationParseOutcome
import com.debtflow.core.domain.model.ParsedBankCredit
import com.debtflow.core.domain.model.ParsedDraftLine
import com.debtflow.core.domain.model.Payment
import com.debtflow.core.domain.model.PaymentSource
import com.debtflow.core.domain.model.Person
import com.debtflow.core.domain.model.ReminderDraft
import com.debtflow.core.domain.model.SessionLedgerSummary
import com.debtflow.core.domain.model.SplitAllocationLine
import com.debtflow.core.domain.model.SplitComputationResult
import com.debtflow.core.domain.model.SplitItemInput
import com.debtflow.core.domain.model.SplitMode
import com.debtflow.core.domain.model.SplitParticipant
import com.debtflow.core.domain.repository.MutationResult
import com.debtflow.feature.face.EnrollmentResult
import com.debtflow.feature.face.FaceMatcher
import com.debtflow.feature.face.ModelManifest
import com.debtflow.feature.nlp.VietnameseTextParser
import com.debtflow.feature.notification.BankAllowlist
import com.debtflow.feature.notification.ListenerHealthMonitor
import com.debtflow.feature.notification.NotificationRuntime
import com.debtflow.feature.notification.NotificationSimulator
import com.debtflow.feature.notification.RawNotificationFields
import com.debtflow.feature.notification.VietnameseBankNotificationParser
import java.io.IOException
import java.io.Serializable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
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
    val payerName: String = "",
    val mode: SplitMode = SplitMode.CUSTOM_ITEMS,
    val rows: List<SplitRow> = listOf(SplitRow()),
    val expectedTotalText: String = "",
    val equalTotalText: String = "",
    val equalNames: List<String> = emptyList(),
    val payerIncluded: Boolean = true
) : Serializable

data class PhotoState(
    val uri: Uri? = null,
    val image: ImageBitmap? = null,
    val loading: Boolean = false,
    val suggestions: List<FaceSuggestion> = emptyList(),
    val assignments: Map<Int, String> = emptyMap(),
    val extras: List<String> = emptyList(),
    val error: String? = null
) {
    val participants: List<String>
        get() = (assignments.values + extras).map(String::trim).filter(String::isNotEmpty).distinctBy { it.lowercase() }
}

/** One person's bowl before and after a payment; both are shares of what they owed in full. */
data class PaidBowl(val person: Person, val before: Float, val after: Float, val remainingVnd: Long)
data class PaidMoment(val bowls: List<PaidBowl>, val amountVnd: Long, val allClear: Boolean)

fun paidMoment(summary: SessionLedgerSummary, assignments: List<AllocationAssignment>): PaidMoment? {
    val paid = assignments.associate { it.obligationId to it.amountVnd }
    val bowls = summary.personSummaries.mapNotNull { ps ->
        val amount = ps.obligations.sumOf { paid[it.obligation.id] ?: 0L }
        if (amount <= 0 || ps.totalOwedVnd <= 0) return@mapNotNull null
        val left = (ps.remainingVnd - amount).coerceAtLeast(0)
        PaidBowl(ps.person, ps.remainingVnd.toFloat() / ps.totalOwedVnd, left.toFloat() / ps.totalOwedVnd, left)
    }
    if (bowls.isEmpty()) return null
    val amount = paid.values.sum()
    return PaidMoment(bowls, amount, allClear = summary.personSummaries.sumOf { it.remainingVnd } <= amount)
}

/** Resolves typed names to saved people (name or alias); unknown names get one fresh id per call site. */
class PersonResolver(private val people: List<Person>) {
    private val fresh = mutableMapOf<String, String>()
    fun id(name: String): String {
        val key = name.trim()
        return people.firstOrNull { p -> (p.aliases + p.displayName).any { it.trim().equals(key, true) } }?.id
            ?: fresh.getOrPut(key.lowercase()) { "person-" + UUID.randomUUID() }
    }
}

fun computeSplit(draft: SplitDraft, people: List<Person>, resolver: PersonResolver = PersonResolver(people)): SplitComputationResult {
    val splitter = BillSplitter()
    val payer = draft.payerName.trim()
    if (payer.isEmpty()) return SplitComputationResult.ValidationError("Nhập tên người ứng tiền")
    return when (draft.mode) {
        SplitMode.EQUAL -> {
            val total = MainUiFormatting.parseVndInput(draft.equalTotalText)
                ?: return SplitComputationResult.ValidationError("Nhập tổng hóa đơn")
            val others = draft.equalNames.map(String::trim).filter(String::isNotEmpty)
                .map { SplitParticipant(resolver.id(it), it) }
            if (draft.payerIncluded) {
                splitter.splitEqual(total, listOf(SplitParticipant(resolver.id(payer), payer, isPayer = true)) + others)
            } else {
                // splitEqual needs exactly one payer: borrow the flag for remainder order, then make every share collectible.
                when (val r = splitter.splitEqual(total, others.mapIndexed { i, p -> p.copy(isPayer = i == 0) })) {
                    is SplitComputationResult.Valid -> {
                        val lines = r.lines.map { it.copy(isPayer = false) }
                        SplitComputationResult.Valid(lines, lines, r.grandTotalVnd, r.grandTotalVnd)
                    }
                    is SplitComputationResult.ValidationError -> r
                }
            }
        }
        SplitMode.CUSTOM_ITEMS -> {
            val rows = draft.rows.filter { it.personName.isNotBlank() || it.amountText.isNotBlank() }
            if (rows.any { it.personName.isBlank() }) return SplitComputationResult.ValidationError("Nhập tên cho từng dòng")
            val items = rows.map {
                SplitItemInput(it.id, it.personId ?: resolver.id(it.personName), it.personName.trim(),
                    it.description.trim().ifEmpty { "Khoản phải thu" }, MainUiFormatting.parseVndInput(it.amountText) ?: 0L)
            }
            splitter.splitCustom(items, MainUiFormatting.parseVndInput(draft.expectedTotalText), resolver.id(payer))
        }
    }
}

private const val MaxPasteChars = 20_000

@OptIn(ExperimentalCoroutinesApi::class)
class DebtFlowViewModel(app: Application, saved: SavedStateHandle) : AndroidViewModel(app) {
    private val graph = (app as DebtFlowApplication).graph
    val repository = graph.repository
    val allowlist: BankAllowlist = graph.allowlist
    val health: ListenerHealthMonitor = NotificationRuntime.health
    private val settings = graph.settings

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()
    fun notify(message: String) { _messages.trySend(message) }

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    val sessions: StateFlow<List<CollectionSession>> =
        repository.observeSessions().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    /** False until the database has answered once, so an empty ledger is not shown as "no orders yet" too early. */
    val loaded: StateFlow<Boolean> =
        repository.observeSessions().map { true }.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val people: StateFlow<List<Person>> =
        repository.observePeople().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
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
        is MutationResult.AlreadyProcessed -> "Thao tác này đã được ghi trước đó"
        is MutationResult.RevisionConflict ->
            "Sổ vừa thay đổi (bản ${result.expectedRevision} → ${result.actualRevision}). Đã làm mới, hãy kiểm tra rồi thử lại."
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
                notify(e.message ?: "Dữ liệu không hợp lệ")
            } catch (e: IllegalStateException) {
                notify(e.message ?: "Không thực hiện được")
            } finally {
                _busy.value = false
            }
        }
    }

    fun verifyInScope(data: SessionData, payment: Payment, surplus: Boolean) =
        mutate(if (surplus) "Đã ghi nhận là tiền trả dư" else "Đã xác nhận thuộc đợt thu") { action ->
            repository.verifyPaymentInScope(payment.sessionId, payment.id, data.revision, action, isOverpaymentSurplus = surplus)
        }

    fun markOutOfScope(data: SessionData, payment: Payment) = mutate("Đã đánh dấu ngoài đợt thu") { action ->
        repository.markPaymentOutOfScope(payment.sessionId, payment.id, data.revision, action)
    }

    private val _paid = MutableStateFlow<PaidMoment?>(null)
    val paid: StateFlow<PaidMoment?> = _paid.asStateFlow()
    fun paidShown() { _paid.value = null }

    fun confirmAllocations(data: SessionData, payment: Payment, assignments: List<AllocationAssignment>, onDone: () -> Unit) =
        mutate("Đã xác nhận phân bổ", { _paid.value = paidMoment(data.summary, assignments); onDone() }) { action ->
            repository.confirmAllocations(payment.sessionId, payment.id, assignments, data.revision, action)
        }

    fun reassign(data: SessionData, payment: Payment, assignments: List<AllocationAssignment>, onDone: () -> Unit) =
        mutate("Đã đổi người gán", onDone) { action ->
            repository.reassignPayment(payment.sessionId, payment.id, assignments, data.revision, action)
        }

    fun undo(data: SessionData, payment: Payment) = mutate("Đã hoàn tác phân bổ") { action ->
        repository.undoPaymentAllocations(payment.sessionId, payment.id, data.revision, action)
    }

    /** [person] null creates a new person, or uses the only saved one with that name. */
    fun addObligation(data: SessionData, person: Person?, name: String, description: String, amountVnd: Long) {
        val same = people.value.filter { MainUiFormatting.nameMatches(it, name) }
        if (person == null && same.size > 1) return notify("Trùng tên, hãy chọn người trong danh sách")
        val target = person ?: same.singleOrNull()
        val display = target?.displayName ?: name.trim()
        if (display.equals(data.summary.session.payerName.trim(), true)) return notify("Người ứng tiền không cần trả lại cho chính mình")
        mutate("Đã thêm khoản cho $display") { action ->
            repository.addObligationsToSession(data.summary.session.id, listOf(SplitAllocationLine(
                target?.id ?: "person-${UUID.randomUUID()}", display, false, description.trim(), amountVnd)), data.revision, action)
        }
    }

    fun updateObligation(data: SessionData, obligationId: String, description: String, amountVnd: Long) = mutate("Đã sửa khoản") { action ->
        repository.updateObligation(data.summary.session.id, obligationId, description, amountVnd, data.revision, action)
    }

    fun voidObligation(data: SessionData, obligationId: String) = mutate("Đã xóa khoản khỏi đợt thu") { action ->
        repository.voidObligation(data.summary.session.id, obligationId, data.revision, action)
    }

    fun addAlias(person: Person, alias: String) = launchSafely {
        val name = alias.trim()
        val owner = people.value.find { MainUiFormatting.nameMatches(it, name) }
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

    fun deletePerson(person: Person, onDeleted: () -> Unit) = launchSafely {
        repository.deletePerson(person.id)
        notify("Đã xóa ${person.displayName}")
        onDeleted()
    }

    fun renameSession(sessionId: String, title: String) = launchSafely {
        repository.renameSession(sessionId, title)
        notify("Đã đổi tên đợt thu")
    }

    fun deleteSession(session: CollectionSession) = launchSafely {
        repository.deleteSession(session.id)
        if (session.id == DEMO_SESSION) people.value.filter { it.id in DEMO_PEOPLE && faceCounts.value[it.id] == null }.forEach {
            // The example's people go with it, unless the user has put them in a real order.
            try { repository.deletePerson(it.id) } catch (_: IllegalArgumentException) { }
        }
        notify("Đã xóa “${session.title}”")
    }

    fun generateReminder(sessionId: String, personId: String) = mutate("Đã tạo nháp nhắc riêng") {
        repository.generateReminderDraft(sessionId, personId)
    }

    private fun launchSafely(block: suspend () -> Unit) = viewModelScope.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            notify(e.message ?: "Không thực hiện được")
        }
    }

    private val bankParser = VietnameseBankNotificationParser()

    /** One transaction line pasted by the user; null when it is not clearly money coming in. */
    fun parsePasted(text: String): ParsedBankCredit? =
        (bankParser.parsePasted(text, System.currentTimeMillis()) as? NotificationParseOutcome.ParsedCredit)?.credit

    fun createManualPayment(
        sessionId: String, amountVnd: Long, sender: String, note: String, txnCode: String,
        verifyNow: Boolean, pasted: ParsedBankCredit?, onCreated: (Payment) -> Unit
    ) = launchSafely {
        val before = graph.ledgerDao.payments(sessionId).map { it.value.id }.toSet()
        val payment = repository.createManualOrPastedPayment(
            sessionId, amountVnd, if (pasted == null) PaymentSource.MANUAL else PaymentSource.PASTE,
            accountMask = pasted?.accountMask, occurredAtMillis = pasted?.occurredAtMillis, txnCode = txnCode.ifBlank { null },
            senderName = sender.ifBlank { null }, note = note.ifBlank { null }, verifyInScopeImmediately = verifyNow
        )
        notify(if (payment.id in before) "Mã giao dịch này đã có trong sổ, không thêm lần nữa"
            else "Đã thêm giao dịch ${MoneyVnd.formatVnd(payment.amountVnd)}")
        onCreated(payment)
    }

    fun acceptDraft(draft: NotificationDraft, sessionId: String, onPayment: (Payment) -> Unit) = launchSafely {
        val result = repository.resolveSuspectDuplicate(draft.id, null, sessionId)
        notify(describe(result, "Đã đưa vào đợt thu, hãy kiểm tra và xác nhận"))
        ((result as? MutationResult.Success)?.value)?.let(onPayment)
    }

    fun mergeDraft(draft: NotificationDraft, paymentId: String) = launchSafely {
        notify(describe(repository.resolveSuspectDuplicate(draft.id, paymentId, null), "Đã gộp vào giao dịch có sẵn"))
    }

    fun dismissDraft(draft: NotificationDraft) = launchSafely {
        notify(if (repository.dismissNotificationDraft(draft.id)) "Đã bỏ qua thông báo" else "Thông báo đã được xử lý")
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

    fun refreshListenerPermission() {
        health.onPermissionChanged(ListenerHealthMonitor.isNotificationListenerPermissionGranted(getApplication()))
    }

    // ---------- Create: split ----------

    // Unsaved input lives in the saved state: Android may kill the app while the user copies a message elsewhere.
    private val _split = saved.getMutableStateFlow("split", SplitDraft(payerName = settings.payerName))
    val split: StateFlow<SplitDraft> = _split.asStateFlow()
    private val _createTab = saved.getMutableStateFlow("createTab", 0)
    val createTab: StateFlow<Int> = _createTab.asStateFlow()
    fun setCreateTab(tab: Int) { _createTab.value = tab }
    fun updateSplit(transform: (SplitDraft) -> SplitDraft) = _split.update(transform)
    fun removeRow(id: String) = updateSplit { d -> d.copy(rows = d.rows.filterNot { it.id == id }) }

    fun saveSplit(onSaved: () -> Unit) {
        if (_busy.value) return
        val draft = _split.value
        val result = computeSplit(draft, people.value)
        if (result !is SplitComputationResult.Valid || result.collectibleLines.isEmpty()) {
            notify("Chưa thể lưu: hãy kiểm tra tổng và các dòng")
            return
        }
        _busy.value = true
        launchSafely {
            try {
                val session = repository.createSessionWithObligations(draft.title.trim().ifEmpty { "Đợt thu " + SimpleDateFormat("dd/MM", Locale.ROOT).format(Date()) },
                    draft.payerName.trim(), result.collectibleLines)
                selectSession(session.id)
                settings.payerName = draft.payerName.trim()
                _split.value = SplitDraft(payerName = settings.payerName)
                notify("Đã lưu “${session.title}” vào sổ nợ")
                onSaved()
            } finally {
                _busy.value = false
            }
        }
    }

    // ---------- Create: paste text ----------

    private val parser = VietnameseTextParser()
    private val _pasteText = saved.getMutableStateFlow("pasteText", "")
    val pasteText: StateFlow<String> = _pasteText.asStateFlow()
    private val _draftLines = saved.getMutableStateFlow<List<ParsedDraftLine>>("draftLines", emptyList())
    val draftLines: StateFlow<List<ParsedDraftLine>> = _draftLines.asStateFlow()

    fun setPasteText(input: String) {
        // Saved state must stay well under Android's 1 MB limit.
        val text = input.take(MaxPasteChars)
        if (text.length < input.length) notify("Tin nhắn quá dài, chỉ giữ $MaxPasteChars ký tự đầu")
        _pasteText.value = text
        _draftLines.value = parser.parse(text, people.value, _photo.value.participants).lines
    }

    fun editLine(lineId: String, edit: (ParsedDraftLine) -> ParsedDraftLine) =
        _draftLines.update { lines -> lines.map { if (it.id == lineId) edit(it) else it } }

    fun transferTextToSplit() {
        val known = people.value.associateBy { it.id }
        val rows = _draftLines.value.filter(MainUiFormatting::isReady).map {
            SplitRow(personName = it.matchedPersonId?.let(known::get)?.displayName ?: it.personName ?: "",
                description = it.description, amountText = it.amountVnd.toString(), personId = it.matchedPersonId)
        }
        if (rows.isEmpty()) return notify("Chưa có khoản nợ hợp lệ để chuyển")
        _split.update { it.copy(mode = SplitMode.CUSTOM_ITEMS, rows = rows, expectedTotalText = "") }
        notify("Nhập tổng cần thu để đối chiếu trước khi lưu")
        _createTab.value = 2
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
                _photo.update { it.copy(uri = null, loading = false, error = "Không đọc được ảnh này. Hãy chọn ảnh khác.") }
                return@launch
            }
            try {
                val faces = graph.faceEngine.detectAndExtract(uri.toString())
                val templates = repository.getAllFaceTemplates(ModelManifest.SFACE_VERSION)
                val suggestions = FaceMatcher.match(faces, templates, people.value.associateBy { it.id })
                _photo.update { it.copy(image = image, loading = false, suggestions = suggestions,
                    assignments = suggestions.mapNotNull { s -> s.suggestedPersonName?.let { s.faceIndex to it } }.toMap(),
                    error = if (suggestions.isEmpty()) "Không thấy khuôn mặt nào. Bạn vẫn có thể thêm người thủ công." else null) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Missing native library, model or corrupt image: keep the photo, offer manual entry.
                ensureActive()
                _photo.update { it.copy(image = image, loading = false,
                    error = "Không nhận diện được khuôn mặt trên thiết bị này. Hãy thêm người thủ công.") }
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
        return resolver.openInputStream(uri).use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: error("decode failed")
    }

    fun transferPhotoToSplit() {
        val names = _photo.value.participants
        if (names.isEmpty()) return notify("Chưa có người nào được chọn")
        _split.update { it.copy(mode = SplitMode.EQUAL, equalNames = names.filterNot { n -> n.equals(it.payerName.trim(), true) }) }
        _createTab.value = 2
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
                    is EnrollmentResult.Success -> notify("Đã lưu ${r.templates.size} mẫu khuôn mặt (đã mã hóa trên máy)")
                    is EnrollmentResult.Rejected -> notify(r.message)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                notify("Không đăng ký được: thiếu mô hình nhận diện hoặc ảnh lỗi")
            } finally {
                _faceBusy.value = false
            }
        }
    }

    fun deleteFaceTemplates(personId: String) = launchSafely {
        val n = graph.enrollment.deleteTemplates(personId)
        notify("Đã xóa $n mẫu khuôn mặt. Lịch sử sổ nợ vẫn giữ nguyên.")
    }

    // ---------- Example and backup ----------

    fun openExample() = launchSafely {
        val session = repository.seedPhucDemoScenario()
        selectSession(session.id)
        notify("Đã mở ví dụ “${session.title}”")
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
        notify(if (saved) "Đã lưu bản sao. File chứa tên và số tiền, hãy cất ở nơi riêng tư." else "Không ghi được file, hãy chọn nơi khác")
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
                            require(length <= MAX_BACKUP_CHARS) { "File quá lớn, không phải bản sao DebtFlow" }
                        }
                    }
                }
            } catch (_: IOException) {
                null
            }
        } ?: return@launchSafely notify("Không đọc được file này")
        repository.restoreBackup(json)
        notify("Đã khôi phục sổ từ bản sao")
    }

    private companion object {
        const val MAX_BACKUP_CHARS = 20_000_000
        const val DEMO_SESSION = "S1"
        val DEMO_PEOPLE = setOf("P01", "P02", "P03", "P04")
    }
}
