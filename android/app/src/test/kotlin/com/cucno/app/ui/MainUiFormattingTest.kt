package com.cucno.app.ui

import com.cucno.core.domain.engine.LedgerCalculator
import com.cucno.core.domain.engine.ReconciliationEngine
import com.cucno.core.domain.model.Allocation
import com.cucno.core.domain.model.AllocationAssignment
import com.cucno.core.domain.model.AllocationStatus
import com.cucno.core.domain.model.CollectionSession
import com.cucno.core.domain.model.DedupStatus
import com.cucno.core.domain.model.DraftStatus
import com.cucno.core.domain.model.ME
import com.cucno.core.domain.model.NormalizedRect
import com.cucno.core.domain.model.NotificationDraft
import com.cucno.core.domain.model.Obligation
import com.cucno.core.domain.model.ParsedDraftLine
import com.cucno.core.domain.model.Payment
import com.cucno.core.domain.model.PaymentSource
import com.cucno.core.domain.model.PaymentVerificationStatus
import com.cucno.core.domain.model.Person
import com.cucno.core.domain.model.SessionLedgerSummary
import com.cucno.core.domain.model.SplitComputationResult
import com.cucno.core.domain.model.SplitMode
import com.cucno.core.domain.model.TextLineRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MainUiFormattingTest {
    @Test fun trayNamesDropTheFamilyNameOnlyWhenNobodyIsConfused() {
        assertEquals(listOf("Bảo Châu", "Minh bạn Lan", "Lê An", ""), MainUiFormatting.trayNames(listOf("Nguyễn Hoàng Bảo Châu", "Minh bạn Lan", "Lê An", "")))
        assertEquals(listOf("Trần Thị Thu Hà", "Lê Thu Hà"), MainUiFormatting.trayNames(listOf("Trần Thị Thu Hà", "Lê Thu Hà")))
    }

    private val session = CollectionSession("S1", "Cơm trưa & trà sữa", "Phúc", 0)
    private val people = listOf(
        Person("P01", "Minh", listOf("Nguyễn Văn Minh"), 0), Person("P02", "Huy", createdAtMillis = 0),
        Person("P03", "Lan", createdAtMillis = 0), Person("P04", "Vy", listOf("Trần Thị Vy"), 0)
    )
    private val obligations = listOf(
        Obligation("O1", "S1", "P01", "Cơm", 45_000, 0), Obligation("O2", "S1", "P01", "Trà sữa", 30_000, 0),
        Obligation("O3", "S1", "P02", "Cơm", 50_000, 0), Obligation("O4", "S1", "P03", "Cơm", 50_000, 0),
        Obligation("O5", "S1", "P04", "Cơm", 40_000, 0)
    )
    private fun pay(id: String, amount: Long, sender: String, code: String) = Payment(id, "S1", amount, PaymentSource.NOTIFICATION,
        "com.cucno.app", "••42", code, sender, "Tiền cơm", receivedAtMillis = 0,
        verificationStatus = PaymentVerificationStatus.VERIFIED_IN_SCOPE)
    private val t3 = pay("T3", 50_000, "Lê Văn Thanh", "A81")
    private val payments = listOf(pay("T1", 75_000, "Nguyễn Văn Minh", "A75"), pay("T2", 30_000, "Trần Thị Vy", "V30"), t3)
    private fun link(id: String, payment: String, item: String, amount: Long) =
        Allocation(id, payment, item, amount, 1, AllocationStatus.ACTIVE, 0)
    private val seeded = listOf(link("a1", "T1", "O1", 45_000), link("a2", "T1", "O2", 30_000), link("a3", "T2", "O5", 30_000))

    private fun summary(allocations: List<Allocation>): SessionLedgerSummary =
        LedgerCalculator().calculate(session, people, obligations, payments, allocations)

    @Test fun seedTotalsAndStatusLabels() {
        val s = summary(seeded)
        assertEquals(listOf(215_000L, 105_000L, 50_000L, 60_000L),
            listOf(s.totalObligationsVnd, s.allocatedTotalVnd, s.pendingScopeUnallocatedVnd, s.groupRemainingVnd))
        val labels = s.personSummaries.associate { it.person.displayName to MainUiFormatting.personStatus(it).text }
        assertEquals("Đã đủ", labels["Minh"])
        assertEquals("Chờ xác nhận", labels["Huy"])
        assertEquals("Chờ xác nhận", labels["Lan"])
        assertEquals("Còn 10.000đ", labels["Vy"])
    }

    @Test fun paidMomentShowsTheBowlBeforeAndAfter() {
        val s = summary(seeded)
        val full = paidMoment(s, listOf(AllocationAssignment("O3", 50_000)))!!
        assertEquals(listOf("Huy", 1f, 0f, 0L), full.shares.single().let { listOf(it.person.displayName, it.before, it.after, it.remainingVnd) })
        assertEquals(false, full.allClear)
        val part = paidMoment(s, listOf(AllocationAssignment("O4", 20_000), AllocationAssignment("O5", 10_000)))!!
        assertEquals(listOf(30_000L, 0L), part.shares.map { it.remainingVnd })
        assertEquals(0.6f, part.shares.first().after, 0.001f)
        val all = listOf("O3" to 50_000L, "O4" to 50_000L, "O5" to 10_000L).map { AllocationAssignment(it.first, it.second) }
        assertTrue(paidMoment(s, all)!!.allClear)
        assertNull(paidMoment(s, emptyList()))
    }

    @Test fun syntheticAllocationsPreserveExactRemainingBalances() {
        val s = summary(seeded)
        val synthetic = ReconcileInputs.syntheticAllocations(s)
        assertEquals(s.allocatedTotalVnd, synthetic.sumOf { it.amountVnd })
        assertTrue(synthetic.all { it.paymentId == ReconcileInputs.OTHER_PAYMENT_ID && it.status == AllocationStatus.ACTIVE })
        val rebuilt = LedgerCalculator().calculate(session, people, ReconcileInputs.obligations(s),
            payments + pay(ReconcileInputs.OTHER_PAYMENT_ID, 105_000, "x", "X"), synthetic)
        val before = s.personSummaries.flatMap { it.obligations }.associate { it.obligation.id to it.remainingVnd }
        val after = rebuilt.personSummaries.flatMap { it.obligations }.associate { it.obligation.id to it.remainingVnd }
        assertEquals(before, after)
        assertEquals(mapOf("O3" to 50_000L, "O4" to 50_000L, "O5" to 10_000L),
            ReconcileInputs.openObligations(s).associate { it.obligation.id to it.remainingVnd })
    }

    @Test fun unassignedPaymentAsksHuyOrLan() {
        val s = summary(seeded)
        val result = ReconciliationEngine().reconcile(t3, s.personSummaries.map { it.person },
            ReconcileInputs.obligations(s), ReconcileInputs.syntheticAllocations(s))
        assertTrue(result.isAmbiguous)
        assertEquals("Lê Văn Thanh chuyển 50.000đ trả hộ Huy hay Lan?", result.decisionQuestion)
    }

    @Test fun reassignHuyToLanCleanly() {
        val own = link("a4", "T3", "O3", 50_000)
        val s = summary(seeded + own)
        assertEquals(60_000L, s.groupRemainingVnd)
        // Engine preview: the payment's own 50k is held, so only Lan's open item is an exact match.
        val preview = ReconciliationEngine().reconcile(t3.copy(assignedPersonId = null), s.personSummaries.map { it.person },
            ReconcileInputs.obligations(s), ReconcileInputs.syntheticAllocations(s))
        val exact = preview.candidates.filter { it.isExactMatch }
        assertEquals(listOf("Lan"), exact.map { it.personName })
        assertEquals(listOf(AllocationAssignment("O4", 50_000)), exact.single().assignments)
        // One-tap target button: released own amount, holder excluded.
        val targets = ReconcileInputs.openForReassign(s, listOf(own)).filter { it.obligation.personId != "P02" }
            .groupBy { it.obligation.personId }
        val lan = ReconcileInputs.fillAssignments(targets.getValue("P03"), t3.amountVnd)
        assertEquals(listOf(AllocationAssignment("O4", 50_000)), lan)
        val swapped = summary(seeded + own.copy(status = AllocationStatus.REVERSED) + link("a5", "T3", "O4", 50_000))
        val remaining = swapped.personSummaries.associate { it.person.displayName to it.remainingVnd }
        assertEquals(50_000L, remaining["Huy"])
        assertEquals(0L, remaining["Lan"])
        assertEquals(60_000L, swapped.groupRemainingVnd)
    }

    @Test fun fillAssignmentsNeverExceedsBudgetOrRow() {
        val s = summary(seeded)
        val rows = ReconcileInputs.openObligations(s)
        assertEquals(listOf(AllocationAssignment("O3", 50_000), AllocationAssignment("O4", 20_000)),
            ReconcileInputs.fillAssignments(rows, 70_000))
    }

    @Test fun equalSplitCountsThePayerOnlyWhenTheyShare() {
        val draft = SplitDraft(mode = SplitMode.EQUAL, equalTotalText = "100000", equalNames = listOf("Tôi", "Minh", "Vy"))
        val r = computeSplit(draft, people) as SplitComputationResult.Valid
        assertEquals(listOf(33_334L, 33_333L, 33_333L), r.lines.map { it.amountVnd })
        assertEquals(66_666L, r.collectibleTotalVnd)
        val away = computeSplit(draft.copy(equalNames = listOf("Minh", "Vy")), people) as SplitComputationResult.Valid
        assertEquals(100_000L, away.collectibleTotalVnd)
        assertEquals(listOf("P01", "P04"), away.collectibleLines.map { it.personId })
        // Somebody else paid: my share is one of the debts, theirs is not.
        val minhPaid = computeSplit(draft.copy(payerName = "Minh"), people) as SplitComputationResult.Valid
        assertEquals(listOf(ME, "P04"), minhPaid.collectibleLines.map { it.personId })
        assertTrue(computeSplit(draft.copy(equalNames = emptyList()), people) is SplitComputationResult.ValidationError)
    }

    @Test fun customSplitComparesWithTheWholeBill() {
        val draft = SplitDraft(rows = listOf(SplitRow(personName = "Tôi", amountText = "5000"), SplitRow(personName = "Minh", amountText = "45000"), SplitRow(personName = "Vy", amountText = "40000")),
            expectedTotalText = "95000")
        assertEquals(-5_000L, (computeSplit(draft, people) as SplitComputationResult.ValidationError).diffVnd)
        assertEquals(85_000L, (computeSplit(draft.copy(expectedTotalText = "90000"), people) as SplitComputationResult.Valid).collectibleTotalVnd)
    }

    @Test fun parseVndInputAndFitGeometry() {
        assertEquals(50_000L, MainUiFormatting.parseVndInput("50.000đ"))
        assertNull(MainUiFormatting.parseVndInput("0"))
        assertNull(MainUiFormatting.parseVndInput("99999999999999999999"))
        val frame = ImageGeometry.fit(1000f, 500f, 4000f, 1000f) // letterboxed vertically
        assertEquals(ImageFrame(0f, 125f, 1000f, 250f), frame)
        assertEquals(ImageFrame(500f, 187.5f, 250f, 125f), ImageGeometry.map(NormalizedRect(0.5f, 0.25f, 0.75f, 0.75f), frame))
    }

    @Test fun mergeTargetNeedsSameCodeOrCloseTime() {
        val draft = NotificationDraft("d", "k", "bank", "••1", null, 50_000, "An", null, null, 1_000_000,
            DedupStatus.SUSPECT_DUPLICATE, null, DraftStatus.PENDING)
        fun manual(id: String, time: Long, sender: String? = "An", code: String? = null) =
            Payment(id, "S1", 50_000, PaymentSource.MANUAL, txnCode = code, senderName = sender, receivedAtMillis = time,
                verificationStatus = PaymentVerificationStatus.VERIFIED_IN_SCOPE)
        assertNull(MainUiFormatting.mergeTarget(draft, listOf(manual("old", 0))))
        assertEquals("folded", MainUiFormatting.mergeTarget(draft.copy(senderName = "LE AN"), listOf(manual("folded", 900_000, "Lê Ân")))?.id)
        assertEquals("near", MainUiFormatting.mergeTarget(draft, listOf(manual("far", 500_000), manual("near", 900_000)))?.id)
        val coded = draft.copy(txnCode = "X1")
        assertEquals("code", MainUiFormatting.mergeTarget(coded, listOf(manual("near", 900_000), manual("code", 0, "Khác", "x1")))?.id)
        assertNull(MainUiFormatting.mergeTarget(coded, listOf(manual("other", 1_000_000, code = "Y2"))))
    }

    @Test fun onlySettledLinesAreReadyAndChosenPersonIsKept() {
        val line = ParsedDraftLine("l", rawClause = "Minh 45k", personName = "Minh", description = "Cơm", amountVnd = 45_000,
            role = TextLineRole.OBLIGATION, needsReview = false)
        assertTrue(MainUiFormatting.isReady(line))
        assertTrue(listOf(line.copy(needsReview = true), line.copy(ambiguousPersonIds = listOf("P01", "P09")), line.copy(amountVnd = null))
            .none(MainUiFormatting::isReady))
        val draft = SplitDraft(rows = listOf(SplitRow(personName = "Minh", amountText = "45000", personId = "P09")), expectedTotalText = "45000")
        val r = computeSplit(draft, people) as SplitComputationResult.Valid
        assertEquals("P09", r.collectibleLines.single().personId)
        assertTrue(computeSplit(draft.copy(expectedTotalText = ""), people) is SplitComputationResult.Valid)
        assertTrue(computeSplit(draft.copy(expectedTotalText = "0"), people) is SplitComputationResult.ValidationError)
    }

    @Test fun editedLineTakesChosenPersonAndRole() {
        val line = ParsedDraftLine("l", rawClause = "lan 50k", description = "Cơm", amountVnd = 50_000,
            role = TextLineRole.OBLIGATION, needsReview = true, reviewReason = "Cần chọn người")
        val lan = MainUiFormatting.editLine(line, people[2], "", TextLineRole.OBLIGATION)
        assertEquals("P03", lan.matchedPersonId)
        assertTrue(MainUiFormatting.isReady(lan))
        assertEquals("An", MainUiFormatting.editLine(line, null, " An ", TextLineRole.OBLIGATION).personName)
        assertTrue(MainUiFormatting.editLine(line.copy(amountVnd = null), people[2], "", TextLineRole.OBLIGATION).needsReview)
        assertTrue(!MainUiFormatting.isReady(MainUiFormatting.editLine(line, people[2], "", TextLineRole.PAYMENT_CLAIM)))
    }

    @Test fun aLineStaysOpenWhileItsAmountIsTyped() {
        val line = ParsedDraftLine("l", rawClause = "Huy com", personName = "Huy", description = "Cơm", role = TextLineRole.OBLIGATION, needsReview = true)
        val typed = "45000".indices.map { MainUiFormatting.typeAmount(line, "45000".take(it + 1)) }
        assertTrue(typed.none(MainUiFormatting::isReady))
        assertEquals(45_000L, typed.last().amountVnd)
        assertTrue(MainUiFormatting.isReady(typed.last().copy(needsReview = false)))
        assertNull(MainUiFormatting.typeAmount(line, "").amountVnd)
    }

    @Test fun senderIsOfferedOnlyForOneHolderAndUnknownName() {
        assertEquals("P02", MainUiFormatting.rememberSenderFor(t3, listOf(people[1]), people)?.id)
        assertNull(MainUiFormatting.rememberSenderFor(t3, people.take(2), people))
        assertNull(MainUiFormatting.rememberSenderFor(payments[0], listOf(people[1]), people))
        assertNull(MainUiFormatting.rememberSenderFor(t3.copy(senderName = "NGUYEN VAN MINH"), listOf(people[0]), people))
    }
}
