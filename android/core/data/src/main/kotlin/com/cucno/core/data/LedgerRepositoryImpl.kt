package com.cucno.core.data

import androidx.room.withTransaction
import com.cucno.core.domain.engine.LedgerCalculator
import com.cucno.core.domain.engine.RecapOrder
import com.cucno.core.domain.engine.monthRecap
import com.cucno.core.domain.model.*
import com.cucno.core.domain.repository.LedgerRepository
import com.cucno.core.domain.repository.MutationResult
import com.cucno.core.domain.repository.MutationResult.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.GeneralSecurityException
import java.util.UUID
import kotlin.math.abs

class LedgerRepositoryImpl(
    private val database: CucNoDatabase,
    private val templateCipher: TemplateCipher = KeystoreTemplateCipher()
) : LedgerRepository {
    private val ledger = database.ledgerDao()
    private val drafts = database.notificationDao()
    private val templates = database.templateDao()
    private val calculator = LedgerCalculator()
    private fun id() = UUID.randomUUID().toString()

    override fun observeSessions() = ledger.sessions().map { rows -> rows.map { it.value } }
    override fun observePeople() = ledger.people().map { rows -> rows.map { it.value } }
    override fun observePendingNotificationDrafts() = drafts.pending().map { rows -> rows.map { it.value } }
    override fun observeLedgerEvents(sessionId: String) = ledger.events(sessionId).map { rows -> rows.map { it.value } }
    override fun observeReminderDrafts(sessionId: String) = ledger.reminders(sessionId).map { rows -> rows.map { it.value } }
    override fun observeFaceTemplateCounts() = templates.counts(FaceRecognitionConfig.MODEL_VERSION).map { rows -> rows.associate { it.personId to it.count } }
    override fun observeSessionSummary(sessionId: String) = database.invalidationTracker
        .createFlow("sessions", "people", "obligations", "payments", "allocations")
        .map { database.withTransaction { ledger.session(sessionId)?.value?.let { summary(it) } } }

    private suspend fun summary(session: CollectionSession) = calculator.calculate(session,
        ledger.participants(session.id).map { it.value }, ledger.items(session.id).map { it.value },
        ledger.payments(session.id).map { it.value }, ledger.allocations(session.id).map { it.value })

    private suspend fun session(id: String) = requireNotNull(ledger.session(id)?.value) { "Không thấy đơn này" }

    private suspend fun record(session: CollectionSession, action: String, type: String, detail: String): CollectionSession {
        val next = session.copy(revision = Math.incrementExact(session.revision))
        ledger.revise(session.id, next.revision)
        ledger.insert(ProcessedActionEntity(action))
        ledger.insert(LedgerEventEntity(LedgerEvent(id(), session.id, action, type, detail, System.currentTimeMillis())))
        ledger.invalidate(session.id)
        return next
    }

    // Throw on invalid input inside the transaction, convert to a UI result only after rollback.
    private suspend fun <T> transaction(block: suspend () -> MutationResult<T>): MutationResult<T> = try {
        database.withTransaction { block() }
    } catch (e: IllegalArgumentException) {
        ValidationError(e.message ?: "Dữ liệu không hợp lệ")
    } catch (_: ArithmeticException) {
        ValidationError("Tổng tiền lớn quá")
    }

    private suspend fun <T> mutate(
        sessionId: String, revision: Long, action: String, type: String, detail: String,
        write: suspend (CollectionSession) -> T
    ): MutationResult<T> = transaction {
        if (ledger.processed(action)) return@transaction AlreadyProcessed(action)
        require(action.isNotBlank()) { "Thiếu mã thao tác" }
        val before = session(sessionId)
        if (before.revision != revision) return@transaction RevisionConflict(revision, before.revision)
        val value = write(before)
        val after = record(before, action, type, detail)
        Success(value, after.revision)
    }

    override suspend fun upsertPerson(person: Person): Person {
        require(person.id.isNotBlank() && person.displayName.isNotBlank())
        ledger.save(PersonEntity(person))
        return person
    }

    override suspend fun renameSession(sessionId: String, title: String) = database.withTransaction {
        val name = title.trim()
        require(name.isNotEmpty()) { "Đơn phải có tên" }
        val before = session(sessionId)
        ledger.rename(sessionId, name)
        record(before, id(), "RENAME_SESSION", name) // Also invalidates reminders quoting the old title.
        Unit
    }

    override suspend fun deleteSession(sessionId: String) = database.withTransaction {
        drafts.unlink(sessionId)
        ledger.deleteReminders(sessionId)
        ledger.deleteEvents(sessionId)
        ledger.deleteAllocations(sessionId)
        ledger.deletePayments(sessionId)
        ledger.deleteItems(sessionId)
        ledger.deleteSession(sessionId)
    }

    override suspend fun renamePerson(personId: String, name: String) = database.withTransaction {
        val newName = name.trim()
        require(newName.isNotEmpty()) { "Phải có tên" }
        val person = requireNotNull(ledger.person(personId)?.value) { "Không thấy người này" }
        require(ledger.allPeople().map { it.value }.filter { it.id != personId }
            .none { other -> (other.aliases + other.displayName).any { it.trim().equals(newName, true) } }) {
            "Có người tên này rồi"
        }
        ledger.save(PersonEntity(person.copy(displayName = newName)))
    }

    override suspend fun deletePerson(personId: String) = database.withTransaction {
        require(!ledger.referenced(personId)) { "Người này còn trong một đơn, chưa xóa được" }
        removePerson(personId)
    }

    private suspend fun removePerson(personId: String) {
        templates.delete(personId)
        ledger.deletePerson(personId)
    }

    override suspend fun exportBackup() = withContext(Dispatchers.Default) {
        database.withTransaction {
            Backup(BACKUP_FORMAT, BACKUP_VERSION, System.currentTimeMillis(),
                ledger.allPeople().map { it.value }, ledger.allSessions().map { it.value },
                ledger.allItems().map { it.value }, ledger.allPayments().map { it.value },
                ledger.allAllocations().map { it.value }, ledger.allEvents().map { it.value },
                drafts.all().map { it.value })
        }.encode()
    }

    override suspend fun restoreBackup(json: String) = withContext(Dispatchers.Default) {
        val backup = decodeBackup(json)
        database.withTransaction {
            ledger.allSessions().forEach { deleteSession(it.value.id) }
            drafts.clear()
            // A restored pending draft may have been confirmed since the export; its action id must be free again.
            ledger.clearProcessed()
            val kept = backup.people.map { it.id }.toSet()
            ledger.allPeople().filter { it.value.id !in kept }.forEach { removePerson(it.value.id) }
            backup.people.forEach { ledger.save(PersonEntity(it)) }
            backup.sessions.forEach { ledger.insert(CollectionSessionEntity(it)) }
            ledger.insertItems(backup.obligations.map(::ObligationEntity))
            backup.payments.forEach { ledger.insert(PaymentEntity(it)) }
            ledger.insertAllocations(backup.allocations.map(::AllocationEntity))
            backup.ledgerEvents.forEach { ledger.insert(LedgerEventEntity(it)) }
            backup.notificationDrafts.forEach { drafts.insert(NotificationDraftEntity(it)) }
        }
    }

    private suspend fun ensure(id: String, name: String, time: Long) {
        if (ledger.person(id) == null) upsertPerson(Person(id, name, createdAtMillis = time))
    }

    private suspend fun addItems(sessionId: String, lines: List<SplitAllocationLine>, time: Long, payer: Person?): List<Obligation> {
        require(lines.isNotEmpty() && lines.all { it.amountVnd > 0 } && lines.any { !it.isPayer && it.personId != (payer?.id ?: ME) }) { "Xem lại các khoản" }
        MoneyVnd.safeSumVnd(lines.map { it.amountVnd })
        if (payer != null) ensure(payer.id, payer.displayName, time)
        val items = lines.map {
            val who = if (it.isPayer) payer?.id ?: ME else it.personId
            ensure(who, if (who == ME) ME_NAME else it.displayName, time)
            Obligation(id(), sessionId, who, it.description, it.amountVnd, time, creditorId = payer?.id?.takeIf { id -> id != ME })
        }
        ledger.insertItems(items.map(::ObligationEntity))
        return items
    }

    override suspend fun createSessionWithObligations(
        title: String, payerName: String, lines: List<SplitAllocationLine>, createdAtMillis: Long, payer: Person?
    ) = database.withTransaction {
        require(title.isNotBlank() && payerName.isNotBlank())
        val session = CollectionSession(id(), title, payerName, createdAtMillis)
        ledger.insert(CollectionSessionEntity(session))
        addItems(session.id, lines, createdAtMillis, payer)
        record(session, id(), "CREATE_SESSION", title)
    }

    override suspend fun addObligationsToSession(
        sessionId: String, lines: List<SplitAllocationLine>, expectedRevision: Long, actionId: String, createdAtMillis: Long, payer: Person?
    ) = mutate(sessionId, expectedRevision, actionId, "ADD_ITEMS", "Thêm ${lines.size} khoản") {
        val items = addItems(sessionId, lines, createdAtMillis, payer)
        summary(it) // Reject aggregate overflow before commit.
        items
    }

    private suspend fun change(sessionId: String, obligationId: String, edit: (item: Obligation, allocatedVnd: Long) -> Obligation): Obligation {
        val currentSession = session(sessionId)
        val item = requireNotNull(ledger.items(sessionId).map { it.value }.find { it.id == obligationId && !it.isVoided }) {
            "Khoản này không còn trong đơn"
        }
        val activeAllocations = ledger.allocations(sessionId).map { it.value }.filter { it.status == AllocationStatus.ACTIVE }
        if (summary(currentSession).group != null) {
            val allocatedPaymentIds = activeAllocations.map { it.paymentId }.toSet()
            val hasGroupPayment = ledger.payments(sessionId).map { it.value }.any {
                it.verificationStatus == PaymentVerificationStatus.VERIFIED_IN_SCOPE &&
                    !it.isOverpaymentSurplus &&
                    it.id !in allocatedPaymentIds &&
                    (it.assignedPersonId == item.personId || it.receiverId == item.personId ||
                        it.assignedPersonId == item.payerId || it.receiverId == item.payerId)
            }
            require(!hasGroupPayment) { "Đơn này đã ghi thanh toán. Hoàn tác thanh toán rồi hãy sửa hoặc xóa." }
        }
        val allocated = MoneyVnd.safeSumVnd(activeAllocations
            .filter { it.obligationId == obligationId }.map { it.amountVnd })
        return edit(item, allocated).also { ledger.update(ObligationEntity(it)) }
    }

    override suspend fun updateObligation(
        sessionId: String, obligationId: String, description: String, amountVnd: Long, expectedRevision: Long, actionId: String
    ) = mutate(sessionId, expectedRevision, actionId, "EDIT_ITEM", obligationId) {
        val updated = change(sessionId, obligationId) { item, allocated ->
            require(description.isNotBlank() && amountVnd > 0) { "Cần tên món và số tiền" }
            require(amountVnd >= allocated) { "Khoản này đã trả ${MoneyVnd.formatVnd(allocated)}. Hoàn tác tiền đó rồi hãy giảm." }
            item.copy(description = description.trim(), amountVnd = amountVnd)
        }
        summary(it) // Reject aggregate overflow before commit.
        updated
    }

    override suspend fun voidObligations(
        sessionId: String, obligationIds: List<String>, expectedRevision: Long, actionId: String
    ) = mutate(sessionId, expectedRevision, actionId, "VOID_ITEM", obligationIds.joinToString()) {
        obligationIds.map { id ->
            change(sessionId, id) { item, allocated ->
                require(allocated == 0L) { "Khoản này đã có người trả. Hoàn tác tiền đó rồi hãy xóa." }
                item.copy(isVoided = true)
            }
        }
    }

    override suspend fun createManualOrPastedPayment(
        sessionId: String, amountVnd: Long, source: PaymentSource, bankPackage: String?, accountMask: String?,
        txnCode: String?, senderName: String?, note: String?, occurredAtMillis: Long?, receivedAtMillis: Long,
        verifyInScopeImmediately: Boolean
    ) = database.withTransaction {
        require(amountVnd > 0)
        val session = session(sessionId)
        val code = txnCode?.trim()?.takeIf { it.isNotEmpty() }
        val existing = code?.let { drafts.payment(bankPackage, accountMask, it)?.value }
        if (existing != null) {
            require(existing.sessionId == sessionId && existing.amountVnd == amountVnd &&
                compatibleSender(existing.senderName, senderName)) { "Mã giao dịch này đã ghi với thông tin khác" }
            return@withTransaction existing
        }
        val payment = Payment(id(), sessionId, amountVnd, source, bankPackage, accountMask, code,
            senderName, note, occurredAtMillis, receivedAtMillis,
            if (verifyInScopeImmediately) PaymentVerificationStatus.VERIFIED_IN_SCOPE
            else PaymentVerificationStatus.PENDING_REVIEW)
        ledger.insert(PaymentEntity(payment))
        summary(record(session, id(), "ADD_PAYMENT", payment.id))
        payment
    }

    private suspend fun payment(sessionId: String, paymentId: String): Payment =
        requireNotNull(ledger.payment(paymentId)?.value?.takeIf { it.sessionId == sessionId }) {
            "Không thấy khoản tiền này trong đơn"
        }

    private suspend fun changeScope(
        sessionId: String, paymentId: String, expectedRevision: Long, actionId: String,
        status: PaymentVerificationStatus, surplus: Boolean, owner: String?
    ) = mutate(sessionId, expectedRevision, actionId, status.name, paymentId) {
        val old = payment(sessionId, paymentId)
        require(old.verificationStatus != PaymentVerificationStatus.REVERSED &&
            old.verificationStatus != PaymentVerificationStatus.DUPLICATE_MERGED) { "Khoản tiền này đã hủy hoặc gộp" }
        require(ledger.allocations(sessionId).none {
            it.value.paymentId == paymentId && it.value.status == AllocationStatus.ACTIVE
        }) { "Hoàn tác trước đã" }
        require(owner == null || ledger.person(owner) != null) { "Không thấy người này" }
        val updated = old.copy(verificationStatus = status, assignedPersonId = owner, isOverpaymentSurplus = surplus)
        ledger.update(PaymentEntity(updated))
        summary(it)
        updated
    }

    override suspend fun verifyPaymentInScope(
        sessionId: String, paymentId: String, expectedRevision: Long, actionId: String,
        isOverpaymentSurplus: Boolean, assignedPersonId: String?
    ) = changeScope(sessionId, paymentId, expectedRevision, actionId,
        PaymentVerificationStatus.VERIFIED_IN_SCOPE, isOverpaymentSurplus, assignedPersonId)

    override suspend fun markPaymentOutOfScope(
        sessionId: String, paymentId: String, expectedRevision: Long, actionId: String
    ) = changeScope(sessionId, paymentId, expectedRevision, actionId, PaymentVerificationStatus.OUT_OF_SCOPE, false, null)

    override suspend fun confirmAllocations(
        sessionId: String, paymentId: String, assignments: List<AllocationAssignment>, expectedRevision: Long, actionId: String
    ) = allocate(sessionId, paymentId, assignments, expectedRevision, actionId, Change.CONFIRM)

    override suspend fun reassignPayment(
        sessionId: String, paymentId: String, newAssignments: List<AllocationAssignment>, expectedRevision: Long, actionId: String
    ) = allocate(sessionId, paymentId, newAssignments, expectedRevision, actionId, Change.REASSIGN)

    override suspend fun undoPaymentAllocations(
        sessionId: String, paymentId: String, expectedRevision: Long, actionId: String
    ) = allocate(sessionId, paymentId, emptyList(), expectedRevision, actionId, Change.UNDO)

    private enum class Change { CONFIRM, REASSIGN, UNDO }

    private suspend fun allocate(
        sessionId: String, paymentId: String, assignments: List<AllocationAssignment>, revision: Long,
        actionId: String, change: Change
    ): MutationResult<SessionLedgerSummary> = mutate(sessionId, revision, actionId, change.name, paymentId) { before ->
        val payment = payment(sessionId, paymentId)
        require(payment.verificationStatus == PaymentVerificationStatus.VERIFIED_IN_SCOPE) { "Xác nhận tiền này của đơn nào trước đã" }
        val history = ledger.allocations(sessionId).map { it.value }
        val active = history.filter { it.status == AllocationStatus.ACTIVE }
        val previous = active.filter { it.paymentId == paymentId }
        require((change == Change.CONFIRM) == previous.isEmpty()) { "Khoản tiền này vừa đổi, xem lại đi" }
        val now = System.currentTimeMillis()
        if (change != Change.UNDO) {
            require(!payment.isOverpaymentSurplus) { "Bỏ đánh dấu trả dư trước đã" }
            require(assignments.isNotEmpty() && assignments.all { it.amountVnd > 0 }) { "Số tiền phải lớn hơn 0" }
            require(MoneyVnd.safeSumVnd(assignments.map { it.amountVnd }) <= payment.amountVnd) { "Nhiều hơn tiền nhận được" }
            val items = ledger.items(sessionId).map { it.value }.filterNot { it.isVoided }.associateBy { it.id }
            val others = active.filter { it.paymentId != paymentId }.groupBy { it.obligationId }
            for ((id, parts) in assignments.groupBy { it.obligationId }) {
                val item = requireNotNull(items[id]) { "Khoản này không còn trong đơn" }
                require(!item.isOwnShare) { "Không trừ vào phần của mình" }
                val paid = MoneyVnd.safeSumVnd(others[id].orEmpty().map { it.amountVnd })
                require(MoneyVnd.safeSumVnd(parts.map { it.amountVnd }) <= MoneyVnd.safeSubVnd(item.amountVnd, paid)) {
                    "Nhiều hơn số còn nợ"
                }
            }
        }
        if (previous.isNotEmpty()) ledger.reverse(paymentId, now)
        if (change != Change.UNDO) {
            val version = Math.incrementExact(history.filter { it.paymentId == paymentId }.maxOfOrNull { it.version } ?: 0L)
            ledger.insertAllocations(assignments.mapIndexed { i, part ->
                val old = previous.find { it.obligationId == part.obligationId } ?: previous.getOrNull(i) ?: previous.firstOrNull()
                AllocationEntity(Allocation(id(), paymentId, part.obligationId, part.amountVnd, version,
                    AllocationStatus.ACTIVE, now, replacesAllocationId = old?.id))
            })
        }
        summary(before.copy(revision = Math.incrementExact(before.revision)))
    }

    override suspend fun recordDirectPayment(
        sessionId: String, personId: String, senderName: String, amountVnd: Long, expectedRevision: Long, actionId: String
    ): MutationResult<List<AllocationAssignment>> = mutate(sessionId, expectedRevision, actionId, "CONFIRM", "direct:$personId") { before ->
        require(amountVnd > 0) { "Số tiền phải lớn hơn 0" }
        val open = summary(before).personSummaries.firstOrNull { it.person.id == personId }?.obligations
            ?.filter { it.remainingVnd > 0 }?.sortedBy { it.obligation.createdAtMillis }.orEmpty()
        require(open.isNotEmpty()) { "Khoản nợ này vừa đổi, xem lại đi" }
        var left = amountVnd
        val parts = open.mapNotNull { ob ->
            val part = minOf(left, ob.remainingVnd)
            left -= part
            if (part > 0L) AllocationAssignment(ob.obligation.id, part) else null
        }
        require(parts.isNotEmpty() && MoneyVnd.safeSumVnd(parts.map { it.amountVnd }) == amountVnd) { "Nhiều hơn số còn nợ" }
        val now = System.currentTimeMillis()
        val payment = Payment(id(), sessionId, amountVnd, PaymentSource.MANUAL, senderName = senderName, note = "Trả tận tay",
            receivedAtMillis = now, verificationStatus = PaymentVerificationStatus.VERIFIED_IN_SCOPE)
        ledger.insert(PaymentEntity(payment))
        ledger.insertAllocations(parts.map { AllocationEntity(Allocation(id(), payment.id, it.obligationId, it.amountVnd, 1L, AllocationStatus.ACTIVE, now)) })
        parts
    }

    override suspend fun acceptDraftAndAllocate(
        draftId: String, sessionId: String, personId: String, assignments: List<AllocationAssignment>, actionId: String
    ): MutationResult<Payment> = transaction {
        if (ledger.processed(actionId)) return@transaction AlreadyProcessed(actionId)
        val row = requireNotNull(drafts.draft(draftId)?.value) { "Không thấy thông báo này" }
        if (row.status != DraftStatus.PENDING) return@transaction AlreadyProcessed(draftId)
        val matching = row.txnCode?.let { drafts.payment(row.bankPackage, row.accountMask, it)?.value }
        require(matching == null && row.dedupStatus != DedupStatus.CONFLICT) { "Trùng mã, xem lại trong app ngân hàng" }
        val target = session(sessionId)
        val beforeSummary = summary(target)
        val isGroup = beforeSummary.group != null
        val payment = Payment(id(), target.id, row.amountVnd, PaymentSource.NOTIFICATION, row.bankPackage,
            row.accountMask, row.txnCode, row.senderName, row.note, row.occurredAtMillis, row.receivedAtMillis,
            PaymentVerificationStatus.VERIFIED_IN_SCOPE, assignedPersonId = if (isGroup) personId else null)
        ledger.insert(PaymentEntity(payment))
        if (isGroup) {
            require(ledger.person(personId) != null) { "Không thấy người này" }
        } else {
            require(assignments.isNotEmpty() && assignments.all { it.amountVnd > 0 }) { "Số tiền phải lớn hơn 0" }
            require(MoneyVnd.safeSumVnd(assignments.map { it.amountVnd }) <= payment.amountVnd) { "Nhiều hơn tiền nhận được" }
            val items = ledger.items(sessionId).map { it.value }.filterNot { it.isVoided }.associateBy { it.id }
            val others = ledger.allocations(sessionId).map { it.value }.filter { it.status == AllocationStatus.ACTIVE }.groupBy { it.obligationId }
            for ((itemId, parts) in assignments.groupBy { it.obligationId }) {
                val item = requireNotNull(items[itemId]) { "Khoản này không còn trong đơn" }
                require(!item.isOwnShare) { "Không trừ vào phần của mình" }
                val paid = MoneyVnd.safeSumVnd(others[itemId].orEmpty().map { it.amountVnd })
                require(MoneyVnd.safeSumVnd(parts.map { it.amountVnd }) <= MoneyVnd.safeSubVnd(item.amountVnd, paid)) { "Nhiều hơn số còn nợ" }
            }
            val now = System.currentTimeMillis()
            ledger.insertAllocations(assignments.map { AllocationEntity(Allocation(id(), payment.id, it.obligationId, it.amountVnd, 1L, AllocationStatus.ACTIVE, now)) })
        }
        val next = record(target, actionId, "CONFIRM", payment.id)
        drafts.update(NotificationDraftEntity(row.copy(status = DraftStatus.CONFIRMED,
            linkedPaymentId = payment.id, dedupStatus = DedupStatus.LINKED_TO_PAYMENT)))
        Success(payment, next.revision)
    }

    override suspend fun settle(moves: List<Settlement>, actionId: String, netted: Boolean) = transaction {
        if (ledger.processed(actionId)) return@transaction AlreadyProcessed(actionId)
        require(moves.isNotEmpty() && actionId.isNotBlank()) { "Không có gì để trừ" }
        val now = System.currentTimeMillis()
        val payments = moves.mapIndexed { i, move ->
            val session = session(move.sessionId)
            val before = summary(session)
            val from = requireNotNull(ledger.person(move.fromId)?.value) { "Không thấy người này" }
            val payment = Payment("${if (netted) NETTED else TICKED}$actionId:$i", session.id, move.amountVnd, PaymentSource.MANUAL,
                senderName = from.displayName, note = if (netted) "Cấn trừ" else "Trả rồi", receivedAtMillis = now,
                verificationStatus = PaymentVerificationStatus.VERIFIED_IN_SCOPE, assignedPersonId = from.id, receiverId = move.toId.takeIf { it != ME })
            ledger.insert(PaymentEntity(payment))
            val group = before.group
            val owed = if (group != null) minOf(-(group.balances[move.fromId] ?: 0), group.balances[move.toId] ?: 0)
                else before.personSummaries.find { it.person.id == move.fromId && move.toId == ME }?.remainingVnd ?: 0
            require(move.amountVnd in 1..owed) { "Nhiều hơn số còn nợ" }
            if (group == null) {
                var left = move.amountVnd
                val open = before.personSummaries.first { it.person.id == move.fromId }.obligations.filter { it.remainingVnd > 0 }.sortedBy { it.obligation.createdAtMillis }
                ledger.insertAllocations(open.mapNotNull {
                    val part = minOf(left, it.remainingVnd)
                    left -= part
                    if (part == 0L) null else AllocationEntity(Allocation(id(), payment.id, it.obligation.id, part, 1, AllocationStatus.ACTIVE, now))
                })
            }
            record(session, "$actionId:$i", if (netted) "NET" else "SETTLE", payment.id)
            payment
        }
        ledger.insert(ProcessedActionEntity(actionId))
        Success(payments, session(moves[0].sessionId).revision)
    }

    override suspend fun undoSettlement(paymentId: String, actionId: String) = transaction {
        if (ledger.processed(actionId)) return@transaction AlreadyProcessed(actionId)
        // Only what the user ticked off can vanish; money the bank reported stays in the book.
        val together = if (paymentId.startsWith(TICKED)) ledger.paymentsFrom(paymentId.substringBeforeLast(':') + ":").map { it.value }
            .filter { it.verificationStatus == PaymentVerificationStatus.VERIFIED_IN_SCOPE } else emptyList()
        require(together.isNotEmpty()) { "Cái này hoàn tác rồi" }
        val now = System.currentTimeMillis()
        val undone = together.mapIndexed { i, payment ->
            ledger.reverse(payment.id, now)
            val gone = payment.copy(verificationStatus = PaymentVerificationStatus.REVERSED)
            ledger.update(PaymentEntity(gone))
            record(session(payment.sessionId), "$actionId:$i", "UNDO", payment.id)
            gone
        }
        ledger.insert(ProcessedActionEntity(actionId))
        Success(undone, session(together[0].sessionId).revision)
    }

    override suspend fun monthRecap(fromMillis: Long, untilMillis: Long, nowMillis: Long) = database.withTransaction {
        monthRecap(ledger.allSessions().map { it.value }.filter { it.createdAtMillis in fromMillis until untilMillis }.map { s ->
            RecapOrder(summary(s), ledger.items(s.id).map { it.value }, ledger.payments(s.id).map { it.value }, ledger.allocations(s.id).map { it.value })
        }, nowMillis)
    }

    override suspend fun generateReminderDraft(sessionId: String, personId: String, payTo: PayTo?) = transaction {
        val session = session(sessionId)
        val person = requireNotNull(summary(session).personSummaries.find { it.person.id == personId }) { "Người này chưa nợ gì" }
        require(person.canRemindIndividually) { person.blockRemindReason ?: "Chưa nhắc được" }
        val where = payTo?.let { "\n${it.bank.name} ${it.account} ${it.owner}".trimEnd() + "\nGhi: ${payCode(sessionId, personId)}\n" } ?: " "
        val message = "Bạn ơi, “${session.title}” còn ${MoneyVnd.formatVnd(person.remainingVnd)} nha.${where}Cảm ơn bạn!"
        val draft = ReminderDraft(id(), sessionId, personId, session.revision, message, false, System.currentTimeMillis())
        ledger.insert(ReminderDraftEntity(draft))
        Success(draft, session.revision)
    }

    private fun compatible(a: String?, b: String?) =
        a.isNullOrBlank() || b.isNullOrBlank() || a.trim().equals(b.trim(), true)

    private fun compatibleSender(a: String?, b: String?) = a.isNullOrBlank() || b.isNullOrBlank() || sameName(a, b)

    override suspend fun ingestNotificationCredit(credit: ParsedBankCredit) = database.withTransaction {
        require(credit.amountVnd > 0)
        val code = credit.txnCode?.takeIf { it.isNotBlank() }
        // The key identifies the notification, not the transfer: banks may reuse it for the next credit.
        val sameKey = drafts.byKey(credit.notificationKey).map { it.value }
        sameKey.find {
            it.amountVnd == credit.amountVnd && it.txnCode == code && it.senderName == credit.senderName &&
                it.note == credit.note && it.occurredAtMillis == credit.occurredAtMillis &&
                (code != null || abs(it.receivedAtMillis - credit.receivedAtMillis) <= 600_000)
        }?.let { return@withTransaction it }
        val payment = code?.let { drafts.payment(credit.bankPackage, credit.accountMask, it)?.value }
        val prior = code?.let { drafts.matching(credit.bankPackage, credit.accountMask, it)?.value }
        fun matches(amount: Long, sender: String?, note: String?, time: Long?) =
            amount == credit.amountVnd && compatibleSender(sender, credit.senderName) && compatible(note, credit.note) &&
                (time == null || credit.occurredAtMillis == null || time == credit.occurredAtMillis)
        val status = when {
            payment != null -> if (matches(payment.amountVnd, payment.senderName, payment.note, payment.occurredAtMillis))
                DedupStatus.LINKED_TO_PAYMENT
                // Hand-typed sender/note rarely equals the bank's wording: let the user merge.
                else if (payment.bankPackage == null && payment.amountVnd == credit.amountVnd) DedupStatus.SUSPECT_DUPLICATE
                else DedupStatus.CONFLICT
            prior != null -> {
                if (matches(prior.amountVnd, prior.senderName, prior.note, prior.occurredAtMillis))
                    return@withTransaction prior
                DedupStatus.CONFLICT
            }
            drafts.nearSenders(credit.amountVnd, credit.occurredAtMillis ?: credit.receivedAtMillis, code)
                .any { maybeSameName(it, credit.senderName) } ->
                DedupStatus.SUSPECT_DUPLICATE
            else -> DedupStatus.UNIQUE
        }
        val linked = status == DedupStatus.LINKED_TO_PAYMENT
        val key = if (sameKey.isEmpty()) credit.notificationKey else "${credit.notificationKey}#${sameKey.size}"
        val row = NotificationDraft(id(), key, credit.bankPackage, credit.accountMask,
            code, credit.amountVnd, credit.senderName, credit.note, credit.occurredAtMillis, credit.receivedAtMillis,
            status, if (linked) payment?.id else null, if (linked) DraftStatus.CONFIRMED else DraftStatus.PENDING)
        drafts.insert(NotificationDraftEntity(row))
        row
    }

    override suspend fun resolveSuspectDuplicate(
        draftId: String, mergeIntoPaymentId: String?, targetSessionId: String?
    ): MutationResult<Payment?> = transaction {
        val row = requireNotNull(drafts.draft(draftId)?.value) { "Không thấy thông báo này" }
        if (row.status != DraftStatus.PENDING) return@transaction AlreadyProcessed(draftId)
        val matching = row.txnCode?.let { drafts.payment(row.bankPackage, row.accountMask, it)?.value }
        val payment = if (mergeIntoPaymentId != null) {
            val existing = requireNotNull(ledger.payment(mergeIntoPaymentId)?.value) { "Không thấy khoản tiền này" }
            require(existing.verificationStatus != PaymentVerificationStatus.REVERSED &&
                existing.verificationStatus != PaymentVerificationStatus.DUPLICATE_MERGED) { "Khoản tiền này đã hủy hoặc gộp" }
            require((matching == null || existing.id == matching.id) && existing.amountVnd == row.amountVnd &&
                (targetSessionId == null || existing.sessionId == targetSessionId) &&
                compatible(existing.bankPackage, row.bankPackage) && compatible(existing.accountMask, row.accountMask) &&
                compatible(existing.txnCode, row.txnCode)) { "Hai khoản không giống nhau" }
            existing
        } else {
            val target = session(requireNotNull(targetSessionId) { "Chọn đơn trước" })
            require(matching == null && row.dedupStatus != DedupStatus.CONFLICT) { "Trùng mã, xem lại trong app ngân hàng" }
            val incoming = Payment(id(), target.id, row.amountVnd, PaymentSource.NOTIFICATION, row.bankPackage,
                row.accountMask, row.txnCode, row.senderName, row.note, row.occurredAtMillis, row.receivedAtMillis,
                PaymentVerificationStatus.PENDING_REVIEW)
            ledger.insert(PaymentEntity(incoming))
            record(target, "draft:$draftId", "ADD_NOTIFICATION", incoming.id)
            incoming
        }
        drafts.update(NotificationDraftEntity(row.copy(status = DraftStatus.CONFIRMED,
            linkedPaymentId = payment.id, dedupStatus = DedupStatus.LINKED_TO_PAYMENT)))
        Success(payment, session(payment.sessionId).revision)
    }

    override suspend fun dismissNotificationDraft(draftId: String) = database.withTransaction {
        val row = drafts.draft(draftId)?.value ?: return@withTransaction false
        if (row.status != DraftStatus.PENDING) return@withTransaction false
        drafts.update(NotificationDraftEntity(row.copy(status = DraftStatus.DISMISSED)))
        true
    }

    override suspend fun saveFaceTemplate(
        personId: String, modelVersion: String, embedding: FloatArray, createdAtMillis: Long
    ) = withContext(Dispatchers.IO) {
        require(embedding.isNotEmpty() && embedding.all { it.isFinite() })
        val record = FaceTemplateRecord(id(), personId, modelVersion, embedding.copyOf(), createdAtMillis)
        val bytes = ByteBuffer.allocate(Math.multiplyExact(embedding.size, 4)).order(ByteOrder.LITTLE_ENDIAN)
        bytes.asFloatBuffer().put(record.embedding)
        templates.deleteOthers(modelVersion)
        templates.insert(FaceTemplateEntity(record.id, personId, modelVersion,
            templateCipher.encrypt(bytes.array()), createdAtMillis))
        record
    }

    override suspend fun deleteFaceTemplatesForPerson(personId: String) = templates.delete(personId)

    override suspend fun getAllFaceTemplates(modelVersion: String) = withContext(Dispatchers.IO) {
        templates.templates(modelVersion).mapNotNull {
            val bytes = try {
                templateCipher.decrypt(it.encryptedEmbedding)
            } catch (_: GeneralSecurityException) {
                templates.deleteById(it.id)
                return@mapNotNull null
            } catch (_: IllegalArgumentException) {
                templates.deleteById(it.id)
                return@mapNotNull null
            }
            if (bytes.size % 4 != 0) {
                templates.deleteById(it.id)
                return@mapNotNull null
            }
            val floats = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            FaceTemplateRecord(it.id, it.personId, modelVersion, FloatArray(floats.remaining()).also(floats::get), it.createdAtMillis)
        }
    }

    /**
     * Phúc's S1 starts at 215k owed and 105k allocated. T1 (A75) pays both Minh items,
     * T2 (V30) leaves Vy 10k. T3 (A81) is already verified, with 50k awaiting Huy/Lan
     * assignment, leaving 60k for the group. No pending notification is generated for T3.
     * Seeding again returns the live session, preserving all user edits.
     */
    override suspend fun seedPhucDemoScenario() = database.withTransaction {
        ledger.session("S1")?.let { return@withTransaction it.value }
        val time = System.currentTimeMillis()
        val session = CollectionSession("S1", "Cơm trưa & trà sữa", ME_NAME, time)
        ledger.insert(CollectionSessionEntity(session))
        listOf(Person("P01", "Minh", listOf("Nguyễn Văn Minh"), time),
            Person("P02", "Huy", createdAtMillis = time), Person("P03", "Lan", createdAtMillis = time),
            Person("P04", "Vy", listOf("Trần Thị Vy"), time)).forEach {
            if (ledger.person(it.id) == null) upsertPerson(it)
        }
        fun item(id: String, person: String, amount: Long, label: String = "Cơm") =
            ObligationEntity(Obligation(id, session.id, person, label, amount, time))
        ledger.insertItems(listOf(item("O1","P01",45000), item("O2","P01",30000,"Trà sữa"),
            item("O3","P02",50000), item("O4","P03",50000), item("O5","P04",40000)))
        suspend fun transfer(id: String, code: String, amount: Long, sender: String, note: String) {
            ledger.insert(PaymentEntity(Payment(id, session.id, amount, PaymentSource.NOTIFICATION,
                "com.cucno.app", "••42", code, sender, note, receivedAtMillis = time,
                verificationStatus = PaymentVerificationStatus.VERIFIED_IN_SCOPE)))
        }
        transfer("T1", "A75", 75000, "Nguyễn Văn Minh", "Com va tra sua")
        transfer("T2", "V30", 30000, "Trần Thị Vy", "Com trua")
        transfer("T3", "A81", 50000, "Lê Văn Thanh", "Tiền cơm")
        fun link(payment: String, item: String, amount: Long) =
            AllocationEntity(Allocation(id(), payment, item, amount, 1, AllocationStatus.ACTIVE, time))
        ledger.insertAllocations(listOf(link("T1","O1",45000), link("T1","O2",30000), link("T2","O5",30000)))
        record(session, id(), "SEED_DEMO", session.title)
    }
}
