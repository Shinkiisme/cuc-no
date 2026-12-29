package com.cucno.app.ui

import com.cucno.core.domain.engine.ReconciliationEngine
import com.cucno.core.domain.model.MoneyVnd
import com.cucno.core.domain.model.NotificationDraft
import com.cucno.core.domain.model.Obligation
import com.cucno.core.domain.model.PayTo
import com.cucno.core.domain.model.Payment
import com.cucno.core.domain.model.PaymentSource
import com.cucno.core.domain.model.PaymentVerificationStatus
import com.cucno.core.domain.model.ReconciliationCandidate
import com.cucno.core.domain.model.SessionLedgerSummary
import com.cucno.core.domain.model.payCode

/** The order and person a transfer is most likely for. The user still has to say so. */
data class DraftGuess(val sessionId: String, val sessionTitle: String, val candidate: ReconciliationCandidate)

/** Looks through every order; null when nothing but the amount speaks for somebody, or when two fits are equally good. */
fun guessOrder(draft: NotificationDraft, orders: List<SessionLedgerSummary>): DraftGuess? {
    val fits = orders.flatMap { s ->
        val payment = Payment(draft.id, s.session.id, draft.amountVnd, PaymentSource.NOTIFICATION, txnCode = draft.txnCode, senderName = draft.senderName,
            note = draft.note, receivedAtMillis = draft.receivedAtMillis, verificationStatus = PaymentVerificationStatus.VERIFIED_IN_SCOPE)
        // Where several people paid there are no dishes to match, only what each still has to send me.
        val debts = if (s.group == null) ReconcileInputs.obligations(s) else s.personSummaries.map { Obligation("sum-" + it.person.id, s.session.id, it.person.id, "Phần của ${it.person.displayName}", it.remainingVnd, s.session.createdAtMillis) }
        ReconciliationEngine().reconcile(payment, s.group?.people ?: s.personSummaries.map { it.person }, debts, ReconcileInputs.syntheticAllocations(s))
            .candidates.take(2).map { DraftGuess(s.session.id, s.session.title, it) }
    }.sortedWith(compareByDescending<DraftGuess> { it.candidate.score }.thenBy { it.candidate.unallocatedRemainderVnd })
    val top = fits.firstOrNull()?.takeIf { it.candidate.knownPayer } ?: return null
    val second = fits.getOrNull(1) ?: return top
    return top.takeIf { second.candidate.score < it.candidate.score || second.candidate.unallocatedRemainderVnd > it.candidate.unallocatedRemainderVnd }
}

/** One message for the group chat: who still owes what. People with money of unclear origin are left out, as in private reminders. */
fun groupMessage(summary: SessionLedgerSummary, payTo: PayTo?): String? {
    val owing = summary.personSummaries.filter { it.canRemindIndividually }.sortedByDescending { it.remainingVnd }
    if (owing.isEmpty()) return null
    return buildString {
        appendLine("“${summary.session.title}” còn:")
        owing.forEach { ps ->
            append("• ${ps.person.displayName} ${MoneyVnd.formatVnd(ps.remainingVnd)}")
            appendLine(if (payTo != null) ", ghi ${payCode(summary.session.id, ps.person.id)}" else "")
        }
        if (payTo != null) appendLine("Gửi về ${payTo.bank.name} ${payTo.account} ${payTo.owner}".trimEnd())
        append("Cảm ơn cả nhà!")
    }
}
