package com.cucno.app.ui

import androidx.compose.ui.semantics.role
import com.cucno.core.domain.model.Allocation
import com.cucno.core.domain.model.AllocationAssignment
import com.cucno.core.domain.model.AllocationStatus
import com.cucno.core.domain.model.ME
import com.cucno.core.domain.model.MoneyVnd
import com.cucno.core.domain.model.NormalizedRect
import com.cucno.core.domain.model.NotificationDraft
import com.cucno.core.domain.model.Obligation
import com.cucno.core.domain.model.ObligationBalance
import com.cucno.core.domain.model.ParsedDraftLine
import com.cucno.core.domain.model.Payment
import com.cucno.core.domain.model.PaymentVerificationStatus
import com.cucno.core.domain.model.Person
import com.cucno.core.domain.model.PersonBalanceSummary
import com.cucno.core.domain.model.PersonLedgerState
import com.cucno.core.domain.model.SessionLedgerSummary
import com.cucno.core.domain.model.TextLineRole
import com.cucno.core.domain.model.foldName
import com.cucno.core.domain.model.maybeSameName
import com.cucno.core.domain.model.sameName
import com.cucno.core.domain.model.toId
import kotlin.math.abs

enum class Tone { Positive, Pending, Danger, Neutral }

data class StatusLabel(val text: String, val tone: Tone)

object MainUiFormatting {
    // Only family names that are rarely given names, so a nickname such as "Minh bạn Lan" is never cut.
    private val familyNames = setOf("nguyen", "tran", "le", "pham", "huynh", "phan", "vo", "dang", "bui", "do", "ho", "ngo", "ly")

    /** Short names for under a person: "Nguyễn Hoàng Bảo Châu" is "Bảo Châu", unless that would name two people. */
    fun trayNames(names: List<String>): List<String> {
        val short = names.map { name ->
            val words = name.trim().split(' ').filter(String::isNotEmpty)
            if (words.size > 2 && foldName(words[0]) in familyNames) words.takeLast(2).joinToString(" ") else name
        }
        return names.mapIndexed { i, name -> if (short.count { sameName(it, short[i]) } > 1) name else short[i] }
    }

    /** An amount the way people say it, for places too small for "1.840.000đ": 45k, 1tr840, 2tr. Never rounded. */
    fun shortVnd(amountVnd: Long): String {
        val k = amountVnd / 1000
        return when {
            amountVnd % 1000 != 0L || k == 0L || k >= 1_000_000 -> MoneyVnd.formatVnd(amountVnd)
            k < 1000 -> "${k}k"
            k % 1000 == 0L -> "${k / 1000}tr"
            else -> "${k / 1000}tr${(k % 1000).toString().padStart(3, '0')}"
        }
    }

    /** How far a sum is from what it should be, without a minus sign to puzzle over. */
    fun offBy(diffVnd: Long) = "${if (diffVnd < 0) "Thiếu" else "Dư"} ${MoneyVnd.formatVnd(abs(diffVnd))}"

    fun personStatus(ps: PersonBalanceSummary): StatusLabel = when (ps.state) {
        PersonLedgerState.SETTLED -> StatusLabel("Đã đủ", Tone.Positive)
        PersonLedgerState.AMBIGUOUS_PENDING -> StatusLabel("Chờ xác nhận", Tone.Pending)
        PersonLedgerState.OWING -> StatusLabel("Còn ${MoneyVnd.formatVnd(ps.remainingVnd)}", Tone.Danger)
        PersonLedgerState.OVERPAID_SURPLUS -> StatusLabel("Dư ${MoneyVnd.formatVnd(ps.surplusVnd)}", Tone.Pending)
    }

    fun paymentStatus(payment: Payment, hasActiveAllocations: Boolean): StatusLabel = when (payment.verificationStatus) {
        PaymentVerificationStatus.PENDING_REVIEW -> StatusLabel("Chờ bạn xem", Tone.Pending)
        PaymentVerificationStatus.VERIFIED_IN_SCOPE -> when {
            payment.isOverpaymentSurplus -> StatusLabel("Trả dư", Tone.Pending)
            hasActiveAllocations -> StatusLabel("Đã trừ nợ", Tone.Positive)
            else -> StatusLabel("Chưa rõ của ai", Tone.Pending)
        }
        PaymentVerificationStatus.OUT_OF_SCOPE -> StatusLabel("Ngoài đơn", Tone.Neutral)
        PaymentVerificationStatus.DUPLICATE_MERGED -> StatusLabel("Đã gộp", Tone.Neutral)
        PaymentVerificationStatus.REVERSED -> StatusLabel("Đã hủy", Tone.Danger)
    }

    /** The existing payment a notification draft probably repeats; without a shared code, only within 10 minutes. */
    fun mergeTarget(draft: NotificationDraft, payments: List<Payment>): Payment? {
        fun same(a: String?, b: String?) = a.isNullOrBlank() || b.isNullOrBlank() || a.trim().equals(b.trim(), true)
        val time = draft.occurredAtMillis ?: draft.receivedAtMillis
        val possible = payments.filter {
            it.amountVnd == draft.amountVnd && it.verificationStatus != PaymentVerificationStatus.DUPLICATE_MERGED &&
                it.verificationStatus != PaymentVerificationStatus.REVERSED && it.toId == ME && it.assignedPersonId != ME && same(it.bankPackage, draft.bankPackage) &&
                same(it.accountMask, draft.accountMask) && same(it.txnCode, draft.txnCode)
        }
        return possible.firstOrNull { !draft.txnCode.isNullOrBlank() && !it.txnCode.isNullOrBlank() }
            ?: possible.filter { maybeSameName(it.senderName, draft.senderName) }
                .map { it to abs((it.occurredAtMillis ?: it.receivedAtMillis) - time) }
                .filter { it.second <= 600_000 }.minByOrNull { it.second }?.first
    }

    /** Only lines the user (or an unambiguous parse) has settled may become debts. */
    fun isReady(line: ParsedDraftLine) = line.role == TextLineRole.OBLIGATION && (line.amountVnd ?: 0L) > 0L &&
        !line.needsReview && line.ambiguousPersonIds.isEmpty()

    /** Half a number is a number too, so the line waits for a "Đúng rồi" instead of leaving at the first digit. */
    fun typeAmount(line: ParsedDraftLine, typed: String): ParsedDraftLine {
        val amount = parseVndInput(typed)
        return line.copy(amountVnd = amount, role = TextLineRole.OBLIGATION, needsReview = true, reviewReason = if (amount == null) "Xem lại số tiền" else null)
    }

    fun nameMatches(person: Person, name: String?) =
        !name.isNullOrBlank() && (person.aliases + person.displayName).any { it.trim().equals(name.trim(), true) }

    /** Like the reconciliation engine: banks send names in capitals without accents. */
    fun senderKnown(people: List<Person>, name: String?) = people.any { p -> (p.aliases + p.displayName).any { sameName(it, name) } }

    /** Who a sender name could be remembered for: the only person this payment covers, if nobody owns the name yet. */
    fun rememberSenderFor(payment: Payment, holders: List<Person>, people: List<Person>): Person? =
        holders.singleOrNull()?.takeIf { !payment.senderName.isNullOrBlank() && !senderKnown(people, payment.senderName) }

    /** Applies the user's choice of person and role to a parsed line; [person] null means a new, typed name. */
    fun editLine(line: ParsedDraftLine, person: Person?, typedName: String, role: TextLineRole): ParsedDraftLine {
        val name = person?.displayName ?: typedName.trim()
        val reason = when {
            name.isEmpty() -> "Cần chọn người"
            role == TextLineRole.OBLIGATION && line.amountVnd == null -> "Xem lại số tiền"
            role == TextLineRole.PAYMENT_CLAIM -> "Chưa chắc đã nhận tiền"
            else -> null
        }
        return line.copy(personName = name.ifEmpty { null }, matchedPersonId = person?.id, ambiguousPersonIds = emptyList(),
            role = role, quantityAmbiguity = line.quantityAmbiguity.takeIf { role == TextLineRole.AMBIGUOUS_QUANTITY },
            needsReview = reason != null, reviewReason = reason)
    }

    /** Digits-only VND input ("50.000", "50000đ") -> 50000; null when empty, zero or overflowing. */
    fun parseVndInput(text: String): Long? =
        text.filter(Char::isDigit).takeIf { it.isNotEmpty() && it.length <= 15 }?.toLongOrNull()?.takeIf { it > 0 }
}

/**
 * Builds ReconciliationEngine inputs from a [SessionLedgerSummary] alone. Every already-allocated amount is
 * represented as one synthetic ACTIVE allocation owned by "__other__", so remaining balances are exact.
 * For an already-allocated payment, its own allocations are therefore treated as holding the amount, which
 * lets the engine suggest OTHER people's open obligations for a reassignment (e.g. Huy -> Lan).
 */
object ReconcileInputs {
    const val OTHER_PAYMENT_ID = "__other__"

    fun obligations(summary: SessionLedgerSummary): List<Obligation> =
        summary.personSummaries.flatMap { ps -> ps.obligations.map { it.obligation } }

    fun syntheticAllocations(summary: SessionLedgerSummary): List<Allocation> =
        summary.personSummaries.flatMap { it.obligations }.filter { it.allocatedVnd > 0 }.map { ob ->
            Allocation(
                id = "alloc-${ob.obligation.id}", paymentId = OTHER_PAYMENT_ID, obligationId = ob.obligation.id,
                amountVnd = ob.allocatedVnd, version = 1, status = AllocationStatus.ACTIVE, createdAtMillis = 0
            )
        }

    fun openObligations(summary: SessionLedgerSummary): List<ObligationBalance> =
        summary.personSummaries.flatMap { it.obligations }.filter { it.remainingVnd > 0 }

    /**
     * Open rows for a reassignment preview: other payments' allocations still count, but the amounts this payment
     * currently holds are released back (it is about to be reversed atomically by reassignPayment).
     */
    fun openForReassign(summary: SessionLedgerSummary, own: List<Allocation>): List<ObligationBalance> {
        val held = own.filter { it.status == AllocationStatus.ACTIVE }.groupBy { it.obligationId }
            .mapValues { (_, rows) -> MoneyVnd.safeSumVnd(rows.map { it.amountVnd }) }
        return summary.personSummaries.flatMap { it.obligations }.map { ob ->
            val released = held[ob.obligation.id] ?: 0L
            ob.copy(
                allocatedVnd = MoneyVnd.safeSubVnd(ob.allocatedVnd, released),
                remainingVnd = MoneyVnd.safeAddVnd(ob.remainingVnd, released)
            )
        }.filter { it.remainingVnd > 0 }
    }

    /** Fills rows in order up to [budgetVnd]; never assigns more than a row's remaining amount. */
    fun fillAssignments(rows: List<ObligationBalance>, budgetVnd: Long): List<AllocationAssignment> {
        var left = budgetVnd
        val result = mutableListOf<AllocationAssignment>()
        for (row in rows) {
            if (left <= 0) break
            val amount = minOf(left, row.remainingVnd)
            if (amount > 0) {
                result += AllocationAssignment(row.obligation.id, amount)
                left = MoneyVnd.safeSubVnd(left, amount)
            }
        }
        return result
    }
}

data class ImageFrame(val left: Float, val top: Float, val width: Float, val height: Float)

object ImageGeometry {
    /** Where an image of [imageW]x[imageH] lands inside a container when drawn with ContentScale.Fit. */
    fun fit(containerW: Float, containerH: Float, imageW: Float, imageH: Float): ImageFrame {
        if (imageW <= 0f || imageH <= 0f) return ImageFrame(0f, 0f, 0f, 0f)
        val scale = minOf(containerW / imageW, containerH / imageH)
        val w = imageW * scale
        val h = imageH * scale
        return ImageFrame((containerW - w) / 2f, (containerH - h) / 2f, w, h)
    }

    fun map(rect: NormalizedRect, frame: ImageFrame): ImageFrame = ImageFrame(
        frame.left + rect.left * frame.width,
        frame.top + rect.top * frame.height,
        (rect.right - rect.left) * frame.width,
        (rect.bottom - rect.top) * frame.height
    )
}
