package com.debtflow.app.ui

import com.debtflow.core.domain.engine.ReconciliationEngine
import com.debtflow.core.domain.model.MoneyVnd
import com.debtflow.core.domain.model.NotificationDraft
import com.debtflow.core.domain.model.PayTo
import com.debtflow.core.domain.model.Payment
import com.debtflow.core.domain.model.PaymentSource
import com.debtflow.core.domain.model.PaymentVerificationStatus
import com.debtflow.core.domain.model.ReconciliationCandidate
import com.debtflow.core.domain.model.SessionLedgerSummary
import com.debtflow.core.domain.model.payCode

/** The order and person a transfer is most likely for. The user still has to say so. */
data class DraftGuess(val sessionId: String, val sessionTitle: String, val candidate: ReconciliationCandidate)

/** Looks through every order; null when nothing but the amount speaks for somebody, or when two fits are equally good. */
fun guessOrder(draft: NotificationDraft, orders: List<SessionLedgerSummary>): DraftGuess? {
    val fits = orders.flatMap { s ->
        val payment = Payment(draft.id, s.session.id, draft.amountVnd, PaymentSource.NOTIFICATION, txnCode = draft.txnCode, senderName = draft.senderName,
            note = draft.note, receivedAtMillis = draft.receivedAtMillis, verificationStatus = PaymentVerificationStatus.VERIFIED_IN_SCOPE)
        ReconciliationEngine().reconcile(payment, s.personSummaries.map { it.person }, ReconcileInputs.obligations(s), ReconcileInputs.syntheticAllocations(s))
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
