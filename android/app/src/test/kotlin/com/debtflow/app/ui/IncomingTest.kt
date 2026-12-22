package com.debtflow.app.ui

import com.debtflow.core.domain.engine.LedgerCalculator
import com.debtflow.core.domain.model.Banks
import com.debtflow.core.domain.model.CollectionSession
import com.debtflow.core.domain.model.DedupStatus
import com.debtflow.core.domain.model.DraftStatus
import com.debtflow.core.domain.model.NotificationDraft
import com.debtflow.core.domain.model.Obligation
import com.debtflow.core.domain.model.PayTo
import com.debtflow.core.domain.model.Payment
import com.debtflow.core.domain.model.PaymentSource
import com.debtflow.core.domain.model.PaymentVerificationStatus
import com.debtflow.core.domain.model.Person
import com.debtflow.core.domain.model.payCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IncomingTest {
    private val people = listOf("Huy", "Lan", "Vy").map { Person(it, it, createdAtMillis = 0) }
    private fun order(id: String, vararg debts: Pair<String, Long>, payments: List<Payment> = emptyList()) = LedgerCalculator().calculate(
        CollectionSession(id, "Đơn $id", "Phúc", 0), people, debts.mapIndexed { i, (who, amount) -> Obligation("$id-$i", id, who, "Cơm", amount, 0) }, payments, emptyList())
    private fun draft(amount: Long, sender: String?, note: String? = null) = NotificationDraft("d", "k", "bank", amountVnd = amount, senderName = sender,
        note = note, receivedAtMillis = 1, dedupStatus = DedupStatus.UNIQUE, status = DraftStatus.PENDING)

    @Test fun findsTheOrderTheMoneyIsFor() {
        val orders = listOf(order("a", "Huy" to 50000, "Lan" to 45000), order("b", "Lan" to 60000))
        assertEquals("b", guessOrder(draft(60000, "NGUYEN THI LAN"), orders)?.sessionId)
        assertEquals("a", guessOrder(draft(45000, "NGUYEN THI LAN"), orders)?.sessionId)
        assertEquals("Huy", guessOrder(draft(50000, null, "${payCode("a", "Huy")} HUY"), orders)?.candidate?.personId)
    }

    @Test fun staysQuietWithoutARealReason() {
        val orders = listOf(order("a", "Huy" to 50000), order("b", "Lan" to 50000))
        // Only the amount fits.
        assertNull(guessOrder(draft(50000, "LE VAN THANH"), orders))
        // Two orders fit equally well.
        assertNull(guessOrder(draft(50000, "LAN"), listOf(order("a", "Lan" to 50000), order("b", "Lan" to 50000))))
        assertNull(guessOrder(draft(50000, "LAN"), emptyList()))
    }

    @Test fun groupMessageLeavesOutUnclearPeople() {
        val to = PayTo(Banks.first(), "0123456789", "NGUYEN VAN PHUC")
        val text = groupMessage(order("a", "Huy" to 50000, "Lan" to 45000), to)!!
        assertTrue(text, text.contains("• Huy 50.000đ, ghi ${payCode("a", "Huy")}"))
        assertTrue(text, text.contains("Vietcombank 0123456789 NGUYEN VAN PHUC"))
        assertFalse(groupMessage(order("a", "Huy" to 50000), null)!!.contains("ghi"))
        val unclear = Payment("p", "a", 45000, PaymentSource.MANUAL, senderName = "Ai đó", receivedAtMillis = 0, verificationStatus = PaymentVerificationStatus.VERIFIED_IN_SCOPE)
        assertNull(groupMessage(order("a", "Huy" to 45000, payments = listOf(unclear)), null))
        assertNull(groupMessage(order("a"), null))
    }
}
