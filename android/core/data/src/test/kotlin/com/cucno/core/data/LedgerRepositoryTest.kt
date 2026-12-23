package com.cucno.core.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.cucno.core.domain.model.*
import com.cucno.core.domain.repository.MutationResult.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LedgerRepositoryTest {
    private lateinit var db: CucNoDatabase
    private lateinit var repo: LedgerRepositoryImpl
    private lateinit var session: CollectionSession
    private val huy = listOf(AllocationAssignment("O3", 50000))
    private val lan = listOf(AllocationAssignment("O4", 50000))

    @Before fun setup() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), CucNoDatabase::class.java).build()
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        repo = LedgerRepositoryImpl(db, AesTemplateCipher(key))
        session = runBlocking { repo.seedPhucDemoScenario() }
    }

    @After fun close() = db.close()

    private suspend fun summary() = repo.observeSessionSummary("S1").first()!!
    private fun credit(key: String, code: String? = "A81", amount: Long = 50000, name: String = "Lê Văn Thanh") =
        ParsedBankCredit("com.cucno.app", "••42", code, amount, name,
            receivedAtMillis = session.createdAtMillis, notificationKey = key)

    @Test fun seedIsIdempotent() = runBlocking {
        assertEquals(session, repo.seedPhucDemoScenario())
        assertEquals(4, repo.observePeople().first().size)
        assertEquals(5, db.ledgerDao().items("S1").size)
        assertEquals(3, db.ledgerDao().payments("S1").size)
        val s = summary()
        assertEquals(215000L, s.totalObligationsVnd)
        assertEquals(105000L, s.allocatedTotalVnd)
        assertEquals(50000L, s.pendingScopeUnallocatedVnd)
        assertEquals(60000L, s.groupRemainingVnd)
        assertEquals("T3", s.unassignedInScopePayments.single().id)
        assertEquals(10000L, s.personSummaries.last().remainingVnd)
        assertTrue(repo.observePendingNotificationDrafts().first().isEmpty())
    }

    @Test fun doubleTapAndStale() = runBlocking {
        assertTrue(repo.confirmAllocations("S1", "T3", huy, session.revision, "x") is Success)
        assertEquals(AlreadyProcessed("x"), repo.confirmAllocations("S1","T3",huy,session.revision,"x"))
        assertEquals(RevisionConflict(session.revision,session.revision+1),
            repo.reassignPayment("S1","T3",lan,session.revision,"y"))
        assertEquals(1, db.ledgerDao().allocations("S1").count { it.value.paymentId == "T3" })
    }

    @Test fun reassignAndUndo() = runBlocking {
        val payment = db.ledgerDao().payment("T3")
        for (person in listOf("P01", "P02", "P03"))
            assertTrue(repo.generateReminderDraft("S1",person) is ValidationError)
        val assigned = repo.confirmAllocations("S1","T3",huy,session.revision,"a") as Success
        assertEquals(60000L, assigned.value.groupRemainingVnd)
        assertEquals(0L, assigned.value.personSummaries[1].remainingVnd)
        val changed = repo.reassignPayment("S1","T3",lan,assigned.newRevision,"b") as Success
        assertEquals(60000L, changed.value.groupRemainingVnd)
        assertEquals(50000L, changed.value.personSummaries[1].remainingVnd)
        assertEquals(0L, changed.value.personSummaries[2].remainingVnd)
        val history = db.ledgerDao().allocations("S1").map { it.value }.filter { it.paymentId == "T3" }
        val old = history.single { it.status == AllocationStatus.REVERSED }
        val new = history.single { it.status == AllocationStatus.ACTIVE }
        assertNotNull(old.reversedAtMillis)
        assertEquals(old.id, new.replacesAllocationId)
        assertEquals(old.version + 1, new.version)
        val undone = repo.undoPaymentAllocations("S1","T3",changed.newRevision,"c") as Success
        assertEquals(60000L, undone.value.groupRemainingVnd)
        assertEquals(50000L, undone.value.pendingScopeUnallocatedVnd)
        assertEquals(2, undone.value.personSummaries.count { it.state == PersonLedgerState.AMBIGUOUS_PENDING })
        assertEquals(payment, db.ledgerDao().payment("T3"))
        assertEquals(3, db.ledgerDao().payments("S1").size)
        assertEquals(4, repo.observeLedgerEvents("S1").first().size)
    }

    @Test fun reminderSaysWhereToPay() = runBlocking {
        val withAccount = (repo.generateReminderDraft("S1", "P04", PayTo(Banks.first(), "0123456789", "")) as Success).value
        assertTrue(withAccount.messageText, withAccount.messageText.contains("\nVietcombank 0123456789\nGhi: ${payCode("S1", "P04")}\nCảm ơn bạn!"))
    }

    @Test fun remindersArePrivateAndInvalidated() = runBlocking {
        val draft = (repo.generateReminderDraft("S1","P04") as Success).value
        assertTrue(draft.messageText.contains("10.000đ") && draft.messageText.contains(session.title))
        for (secret in listOf("Minh","Huy","Lan","Thanh","50.000","75.000","T3"))
            assertFalse(draft.messageText.contains(secret))
        repo.confirmAllocations("S1","T3",huy,session.revision,"x")
        assertTrue(repo.observeReminderDrafts("S1").first().single().isInvalidated)
    }

    @Test fun minhCombinedNotDuplicated() = runBlocking {
        val a = credit("minh","A75",75000,"Nguyễn Văn Minh")
        for (key in listOf("minh", "minh-update"))
            assertEquals("T1", repo.ingestNotificationCredit(a.copy(notificationKey = key)).linkedPaymentId)
        assertEquals("T1",repo.createManualOrPastedPayment("S1",75000,PaymentSource.PASTE,
            a.bankPackage,a.accountMask,a.txnCode,a.senderName).id)
        assertEquals(1, db.ledgerDao().payments("S1").count { it.value.txnCode == "A75" })
        assertEquals(2, db.ledgerDao().allocations("S1").count { it.value.paymentId == "T1" })
        assertEquals(0L, summary().personSummaries.first().remainingVnd)
    }

    @Test fun notificationDedup() = runBlocking {
        val linked = repo.ingestNotificationCredit(credit("a"))
        assertEquals(linked, repo.ingestNotificationCredit(credit("a")))
        assertEquals("T3", linked.linkedPaymentId)
        assertEquals(DedupStatus.LINKED_TO_PAYMENT, repo.ingestNotificationCredit(credit("update")).dedupStatus)
        assertEquals(DedupStatus.CONFLICT, repo.ingestNotificationCredit(credit("conflict",amount=51000)).dedupStatus)
        assertEquals(DedupStatus.CONFLICT, repo.ingestNotificationCredit(credit("wrong-sender",name="Lan")).dedupStatus)
        val unique = repo.ingestNotificationCredit(credit("other","A82"))
        assertEquals(DedupStatus.UNIQUE, unique.dedupStatus)
        assertEquals(unique, repo.ingestNotificationCredit(credit("other-update","A82")))
        assertEquals(DedupStatus.CONFLICT, repo.ingestNotificationCredit(credit("other-conflict","A82",51000)).dedupStatus)
        assertEquals(DedupStatus.SUSPECT_DUPLICATE, repo.ingestNotificationCredit(credit("unknown",null)).dedupStatus)
        assertEquals(3, db.ledgerDao().payments("S1").size)
    }

    @Test fun manualDuplicateResolution() = runBlocking {
        val a = repo.ingestNotificationCredit(credit("a", null))
        val b = repo.ingestNotificationCredit(credit("b", null))
        assertNotEquals(a.id, b.id)
        assertTrue(repo.resolveSuspectDuplicate(a.id,"T3") is Success)
        assertTrue(repo.resolveSuspectDuplicate(a.id,"T3") is AlreadyProcessed)
        val result = repo.resolveSuspectDuplicate(b.id,null,"S1") as Success
        assertEquals(PaymentVerificationStatus.PENDING_REVIEW, result.value!!.verificationStatus)
        assertEquals(60000L, summary().groupRemainingVnd)
        assertEquals(4, db.ledgerDao().payments("S1").size)
        assertTrue(repo.observePendingNotificationDrafts().first().isEmpty())
    }

    @Test fun validationAndRollback() = runBlocking {
        for (parts in listOf(listOf(AllocationAssignment("O3",0)), huy + lan, listOf(AllocationAssignment("O5",11000)))) {
            assertTrue(repo.confirmAllocations("S1","T3",parts,session.revision,"x") is ValidationError)
        }
        val p = repo.createManualOrPastedPayment("S1",50000)
        val revision = summary().session.revision
        assertTrue(repo.confirmAllocations("S1",p.id,huy,revision,"x") is ValidationError)
        val confirmed = repo.confirmAllocations("S1","T3",huy,revision,"x") as Success
        assertTrue(repo.reassignPayment("S1","T3",huy+lan,confirmed.newRevision,"bad") is ValidationError)
        assertEquals(confirmed.value, summary())
    }

    @Test fun deleteOnlyFaceRows() = runBlocking {
        val before = summary()
        val links = db.ledgerDao().allocations("S1")
        val payments = db.ledgerDao().payments("S1")
        val record = repo.saveFaceTemplate("P01","m",floatArrayOf(1f,2f))
        assertEquals(record, repo.getAllFaceTemplates("m").single())
        assertTrue(db.templateDao().templates("m").single().encryptedEmbedding.size > 8)
        assertEquals(1, repo.deleteFaceTemplatesForPerson("P01"))
        assertTrue(repo.getAllFaceTemplates("m").isEmpty())
        assertEquals(before,summary())
        assertEquals(links, db.ledgerDao().allocations("S1"))
        assertEquals(payments, db.ledgerDao().payments("S1"))
        assertNotNull(db.ledgerDao().person("P01"))
    }

    @Test fun faceFromAnOlderModelIsNotLearned() = runBlocking {
        val before = summary()
        repo.saveFaceTemplate("P01", "sface-2021dec-int8", floatArrayOf(1f, 2f))
        assertTrue(repo.observeFaceTemplateCounts().first().isEmpty())
        repo.saveFaceTemplate("P02", FaceRecognitionConfig.MODEL_VERSION, floatArrayOf(1f))
        assertEquals(mapOf("P02" to 1), repo.observeFaceTemplateCounts().first())
        assertEquals("P02", repo.getAllFaceTemplates(FaceRecognitionConfig.MODEL_VERSION).single().personId)
        assertEquals(before, summary())
        assertTrue(repo.getAllFaceTemplates("sface-2021dec-int8").isEmpty())
    }

    @Test fun aggregateOverflowRollsBackNewPeopleAndItems() = runBlocking {
        val before = summary()
        val line = SplitAllocationLine("new","An",false,"Vé",Long.MAX_VALUE)
        assertTrue(repo.addObligationsToSession("S1", listOf(line),session.revision,"add") is ValidationError)
        assertEquals(before,summary())
        assertNull(db.ledgerDao().person("new"))
        assertTrue(repo.addObligationsToSession("S1", listOf(line.copy(amountVnd = 1)),session.revision,"add") is Success)
    }

    @Test fun recheckWhenManualEntryArrivesBeforeConfirmation() = runBlocking {
        val draft = repo.ingestNotificationCredit(credit("new","A82"))
        val manual = repo.createManualOrPastedPayment("S1",draft.amountVnd,PaymentSource.MANUAL,
            draft.bankPackage,draft.accountMask,draft.txnCode,draft.senderName)
        assertTrue(repo.resolveSuspectDuplicate(draft.id,null,"S1") is ValidationError)
        assertTrue(repo.resolveSuspectDuplicate(draft.id,manual.id) is Success)
        assertEquals(1, db.ledgerDao().payments("S1").count { it.value.txnCode == "A82" })
    }

    @Test fun scopeAndSurplus() = runBlocking {
        val payment = repo.createManualOrPastedPayment("S1",20000)
        val start = summary()
        val verified = repo.verifyPaymentInScope("S1",payment.id,start.session.revision,"scope",true,"P01") as Success
        assertEquals(60000L,summary().groupRemainingVnd)
        assertEquals(20000L,summary().personSummaries.first().surplusVnd)
        assertTrue(repo.markPaymentOutOfScope("S1",payment.id,verified.newRevision,"outside") is Success)
        assertEquals(0L,summary().overpaymentSurplusVnd)
        assertEquals(60000L,summary().groupRemainingVnd)
    }

    @Test fun manualEntryAndBankNotificationAreOneTransfer() = runBlocking {
        assertEquals("T3", repo.createManualOrPastedPayment("S1",50000,txnCode = "a81").id)
        val manual = repo.createManualOrPastedPayment("S1",20000,txnCode = "X1",senderName = "An")
        assertEquals(manual.id, repo.ingestNotificationCredit(credit("x1","X1",20000,"An")).linkedPaymentId)
        val other = repo.ingestNotificationCredit(credit("x1b","X1",20000,"Nguyễn An"))
        assertEquals(DedupStatus.SUSPECT_DUPLICATE, other.dedupStatus)
        assertTrue(repo.resolveSuspectDuplicate(other.id,null,"S1") is ValidationError)
        assertTrue(repo.resolveSuspectDuplicate(other.id,manual.id) is Success)
        repo.createManualOrPastedPayment("S1",33000,receivedAtMillis = session.createdAtMillis)
        assertEquals(DedupStatus.SUSPECT_DUPLICATE, repo.ingestNotificationCredit(credit("no-code","Z9",33000)).dedupStatus)
        assertEquals(5, db.ledgerDao().payments("S1").size)
    }

    @Test fun reusedNotificationKeyKeepsEveryTransfer() = runBlocking {
        val first = repo.ingestNotificationCredit(credit("same","B1"))
        val second = repo.ingestNotificationCredit(credit("same","B2"))
        assertNotEquals(first.id, second.id)
        assertEquals(second, repo.ingestNotificationCredit(credit("same","B2")))
        val plain = credit("plain",null,12000)
        val a = repo.ingestNotificationCredit(plain)
        assertEquals(a, repo.ingestNotificationCredit(plain.copy(receivedAtMillis = plain.receivedAtMillis + 1000)))
        assertNotEquals(a.id, repo.ingestNotificationCredit(plain.copy(receivedAtMillis = plain.receivedAtMillis + 3_600_000)).id)
        assertEquals(4, repo.observePendingNotificationDrafts().first().size)
    }

    @Test fun surplusAndOutOfScopeCanBeReverted() = runBlocking {
        val surplus = repo.verifyPaymentInScope("S1","T3",session.revision,"a",true) as Success
        val back = repo.verifyPaymentInScope("S1","T3",surplus.newRevision,"b") as Success
        val out = repo.markPaymentOutOfScope("S1","T3",back.newRevision,"c") as Success
        assertTrue(repo.verifyPaymentInScope("S1","T3",out.newRevision,"d") is Success)
        assertEquals(60000L, summary().groupRemainingVnd)
        assertEquals(50000L, summary().pendingScopeUnallocatedVnd)
    }

    @Test fun editAndVoidItemsRespectAllocatedMoney() = runBlocking {
        // O5 is Vy's 40k with 30k already allocated.
        assertTrue(repo.updateObligation("S1","O5","Cơm",29000,session.revision,"low") is ValidationError)
        assertTrue(repo.voidObligations("S1",listOf("O5"),session.revision,"paid") is ValidationError)
        val edited = repo.updateObligation("S1","O5"," Cơm gà ",35000,session.revision,"edit") as Success
        assertEquals("Cơm gà", edited.value.description)
        assertEquals(5000L, summary().personSummaries.last().remainingVnd)
        assertEquals(55000L, summary().groupRemainingVnd)
        assertTrue(repo.voidObligations("S1",listOf("O3"),session.revision,"stale") is RevisionConflict)
        assertTrue(repo.voidObligations("S1",listOf("O3"),edited.newRevision,"void") is Success)
        assertEquals(listOf("Minh","Lan","Vy"), summary().personSummaries.map { it.person.displayName })
        assertEquals(160000L, summary().totalObligationsVnd)
        assertTrue(repo.updateObligation("S1","O3","Cơm",1000,summary().session.revision,"gone") is ValidationError)
        assertEquals(5, db.ledgerDao().items("S1").size)
    }

    @Test fun rememberedSenderIsMatchedNextTime() = runBlocking {
        val huyPerson = db.ledgerDao().person("P02")!!.value
        repo.upsertPerson(huyPerson.copy(aliases = listOf("Lê Văn Thanh")))
        val states = summary().personSummaries.associate { it.person.id to it.state }
        assertEquals(PersonLedgerState.AMBIGUOUS_PENDING, states["P02"])
        assertEquals(60000L, summary().groupRemainingVnd)
    }

    @Test fun foldedSenderIsASuspectDuplicate() = runBlocking {
        repo.createManualOrPastedPayment("S1",33000,senderName = "Lê Văn Thanh",receivedAtMillis = session.createdAtMillis)
        assertEquals(DedupStatus.SUSPECT_DUPLICATE,
            repo.ingestNotificationCredit(credit("folded",null,33000,"LE VAN THANH")).dedupStatus)
        assertEquals(DedupStatus.UNIQUE,
            repo.ingestNotificationCredit(credit("other",null,33000,"TRAN AN")).dedupStatus)
        repo.createManualOrPastedPayment("S1",34000,receivedAtMillis = session.createdAtMillis)
        assertEquals(DedupStatus.SUSPECT_DUPLICATE,
            repo.ingestNotificationCredit(credit("no-sender",null,34000)).dedupStatus)
        assertEquals("T3", repo.ingestNotificationCredit(credit("t3",name = "LE VAN THANH")).linkedPaymentId)
    }

    private suspend fun secondSession() = repo.createSessionWithObligations("Xem phim", "Phúc",
        listOf(SplitAllocationLine("P01","Minh",false,"Vé",90000), SplitAllocationLine("P09","An",false,"Vé",90000)))

    private suspend fun rejects(block: suspend () -> Unit): String = try {
        block()
        throw AssertionError("expected rejection")
    } catch (e: IllegalArgumentException) {
        e.message!!
    }

    @Test fun renameSession() = runBlocking {
        repo.generateReminderDraft("S1","P04")
        rejects { repo.renameSession("S1","  ") }
        repo.renameSession("S1","  Ăn tối ")
        assertEquals("Ăn tối", summary().session.title)
        assertEquals(session.revision + 1, summary().session.revision)
        assertTrue(repo.observeReminderDrafts("S1").first().single().isInvalidated)
    }

    @Test fun deleteSessionKeepsTheRest() = runBlocking {
        val other = secondSession()
        repo.saveFaceTemplate("P01","m",floatArrayOf(1f))
        repo.generateReminderDraft("S1","P04")
        val note = repo.ingestNotificationCredit(credit("linked"))
        val before = repo.observeSessionSummary(other.id).first()
        repo.deleteSession("S1")
        assertNull(repo.observeSessionSummary("S1").first())
        assertEquals(before, repo.observeSessionSummary(other.id).first())
        assertTrue(db.ledgerDao().payments("S1").isEmpty() && db.ledgerDao().items("S1").isEmpty())
        assertTrue(repo.observeLedgerEvents("S1").first().isEmpty())
        assertTrue(repo.observeReminderDrafts("S1").first().isEmpty())
        assertEquals(5, repo.observePeople().first().size)
        assertEquals(1, repo.getAllFaceTemplates("m").size)
        // The same notification is not offered again, and the backup stays restorable.
        assertEquals(note.copy(linkedPaymentId = null), repo.ingestNotificationCredit(credit("linked")))
        assertTrue(repo.observePendingNotificationDrafts().first().isEmpty())
        repo.restoreBackup(repo.exportBackup())
    }

    @Test fun renamePersonRules() = runBlocking {
        for (taken in listOf("", " huy ", "trần thị vy")) rejects { repo.renamePerson("P01", taken) }
        repo.renamePerson("P01", " Lân ")
        assertEquals("Lân", summary().personSummaries.first().person.displayName)
        repo.renamePerson("P01", "LÂN")
        assertEquals("LÂN", db.ledgerDao().person("P01")!!.value.displayName)
    }

    @Test fun deletePersonRules() = runBlocking {
        val item = secondSession()
        rejects { repo.deletePerson("P09") }
        val voided = db.ledgerDao().items(item.id).single { it.value.personId == "P09" }.value
        repo.voidObligations(item.id, listOf(voided.id), item.revision, "v")
        assertEquals("Người này còn trong một đơn, chưa xóa được", rejects { repo.deletePerson("P09") })
        repo.upsertPerson(Person("P10","Bo",createdAtMillis = 0))
        val payment = repo.createManualOrPastedPayment("S1",1000)
        repo.verifyPaymentInScope("S1",payment.id,summary().session.revision,"s",false,"P10")
        rejects { repo.deletePerson("P10") }
        repo.upsertPerson(Person("P11","Ti",createdAtMillis = 0))
        repo.saveFaceTemplate("P11","m",floatArrayOf(1f))
        repo.deletePerson("P11")
        assertNull(db.ledgerDao().person("P11"))
        assertTrue(repo.getAllFaceTemplates("m").isEmpty())
    }

    @Test fun backupRoundTrip() = runBlocking {
        val other = secondSession()
        val confirmed = repo.confirmAllocations("S1","T3",huy,session.revision,"a") as Success
        repo.undoPaymentAllocations("S1","T3",confirmed.newRevision,"b")
        val extra = repo.createManualOrPastedPayment(other.id,200000,senderName = "An")
        repo.verifyPaymentInScope(other.id,extra.id,other.revision + 1,"c",true,"P09")
        val pending = repo.ingestNotificationCredit(credit("new","A90"))
        val ids = listOf("S1", other.id)
        suspend fun state() = ids.map { repo.observeSessionSummary(it).first() to repo.observeLedgerEvents(it).first() } to
            (repo.observePeople().first() to repo.observePendingNotificationDrafts().first())
        val before = state()
        val file = repo.exportBackup()

        // Everything done after the export is replaced.
        assertTrue(repo.resolveSuspectDuplicate(pending.id,null,"S1") is Success)
        repo.deleteSession(other.id)
        repo.createSessionWithObligations("Mới", "Phúc", listOf(SplitAllocationLine("new","Mới",false,"Vé",1)))
        repo.restoreBackup(file.replaceFirst("{", "{\"extra\":1,"))
        assertEquals(before, state())
        assertEquals(2, repo.observeSessions().first().size)
        assertNull(db.ledgerDao().person("new"))
        assertTrue(repo.resolveSuspectDuplicate(pending.id,null,"S1") is Success)
    }

    @Test fun brokenBackupChangesNothing() = runBlocking {
        repo.ingestNotificationCredit(credit("new","A90"))
        val file = repo.exportBackup()
        val before = summary()
        fun broken(old: String, new: String) = file.replaceFirst(old, new).also { assertNotEquals(old, file, it) }
        val files = listOf(
            "", "[]", "{", file.dropLast(10),
            broken("cucno-backup", "something-else"),
            broken("\"version\":2", "\"version\":3"),
            broken("\"amountVnd\":45000", "\"amountVnd\":0"),
            broken("\"amountVnd\":45000", "\"amountVnd\":44000"), // obligation below its allocation
            broken("\"amountVnd\":75000", "\"amountVnd\":74000"), // payment below its allocations
            broken("\"id\":\"O2\"", "\"id\":\"O1\""),
            broken("\"personId\":\"P01\"", "\"personId\":\"nobody\""),
            broken("\"obligationId\":\"O1\"", "\"obligationId\":\"nothing\""),
            broken("\"people\":", "\"persons\":")
        )
        for (json in files) rejects { repo.restoreBackup(json) }
        val other = secondSession()
        val two = repo.exportBackup()
        val item = db.ledgerDao().items(other.id).first().value.id
        rejects { repo.restoreBackup(two.replaceFirst("\"obligationId\":\"O1\"", "\"obligationId\":\"$item\"")) }
        assertEquals(before, summary())
        assertEquals(2, repo.observeSessions().first().size)
        assertEquals(1, repo.observePendingNotificationDrafts().first().size)
    }

    @Test fun restoreKeepsFacesOfPeopleInTheBackup() = runBlocking {
        val file = repo.exportBackup()
        repo.saveFaceTemplate("P01","m",floatArrayOf(1f))
        repo.upsertPerson(Person("P10","Bo",createdAtMillis = 0))
        repo.saveFaceTemplate("P10","m",floatArrayOf(2f))
        repo.restoreBackup(file)
        assertEquals("P01", repo.getAllFaceTemplates("m").single().personId)
        assertNull(db.ledgerDao().person("P10"))
    }

    private fun line(id: String, name: String, amount: Long, payer: Boolean = false) = SplitAllocationLine(id, name, payer, "Lẩu", amount)
    private val lan2 = Person("P03", "Lan", createdAtMillis = 0)
    /** Lan paid 260k; 45k of it was mine. */
    private suspend fun lanPaid() = repo.createSessionWithObligations("Lẩu", "Lan",
        listOf(line("P03", "Lan", 65_000, true), line(ME, "Tôi", 45_000), line("P01", "Minh", 150_000)), payer = lan2)
    private suspend fun group(id: String) = repo.observeSessionSummary(id).first()!!.group!!

    @Test fun whatIOweIsSettledAndTakenBack() = runBlocking {
        val order = lanPaid()
        assertEquals(260_000L, group(order.id).totalVnd)
        assertEquals("Tôi", db.ledgerDao().person(ME)!!.value.displayName)
        val mine = Settlement(order.id, ME, "P03", 45_000)
        assertTrue(repo.settle(listOf(mine.copy(amountVnd = 45_001)), "much") is ValidationError)
        val paid = (repo.settle(listOf(mine), "pay") as Success).value.single()
        assertEquals(AlreadyProcessed("pay"), repo.settle(listOf(mine), "pay"))
        assertEquals(listOf(Transfer("P01", "P03", 150_000)), group(order.id).transfers)
        assertTrue(repo.settle(listOf(mine), "again") is ValidationError)
        // Money that I sent is not money that came in.
        assertEquals(DedupStatus.UNIQUE, repo.ingestNotificationCredit(credit("in", null, 45_000, "TOI")).dedupStatus)
        assertTrue(repo.undoSettlement(paid.id, "undo") is Success)
        assertTrue(repo.undoSettlement(paid.id, "undo2") is ValidationError)
        assertEquals(2, group(order.id).transfers.size)
        rejects { repo.deletePerson("P03") }
        repo.restoreBackup(repo.exportBackup())
        assertEquals(2, group(order.id).transfers.size)
    }

    @Test fun twoDebtsAreSetOffTogether() = runBlocking {
        val order = lanPaid()
        val both = listOf(Settlement("S1", "P03", ME, 45_000), Settlement(order.id, ME, "P03", 45_000))
        // All or nothing: the second one asks for too much, so the first must not stay.
        assertTrue(repo.settle(listOf(both[0], both[1].copy(amountVnd = 50_000)), "bad", netted = true) is ValidationError)
        assertEquals(3, db.ledgerDao().payments("S1").size)
        val before = summary()
        val done = (repo.settle(both, "net", netted = true) as Success).value
        assertTrue(done.all { it.id.startsWith(NETTED) })
        assertEquals(5_000L, summary().personSummaries.single { it.person.id == "P03" }.remainingVnd)
        assertTrue(group(order.id).transfers.none { it.fromId == ME })
        assertTrue(repo.undoSettlement(done[1].id, "undo") is Success)
        assertEquals(before.personSummaries, summary().personSummaries)
        assertEquals(1, group(order.id).transfers.count { it.fromId == ME })
    }

    @Test fun somebodyElsePayingLaterChangesTheOrder() = runBlocking {
        val lines = listOf("P01" to "Minh", "P02" to "Huy", "P03" to "Lan", "P04" to "Vy").map { (id, name) -> line(id, name, 120_000) }
        assertNull(summary().group)
        val added = repo.addObligationsToSession("S1", lines + line("new", "Thanh", 120_000, true), session.revision, "a", payer = Person("new", "Thanh", createdAtMillis = 0)) as Success
        assertEquals("new", added.value.first().creditorId)
        assertEquals("Thanh", db.ledgerDao().person("new")!!.value.displayName)
        // Minh had paid me everything, and T3's stranger is now known to be the one who paid.
        assertEquals(-120_000L, group("S1").balances["P01"])
        assertTrue(repo.voidObligations("S1", added.value.map { it.id }, summary().session.revision, "v") is Success)
        assertNull(summary().group)
        assertEquals(60_000L, summary().groupRemainingVnd)
    }

    @Test fun recapOfTheMonth() = runBlocking {
        val t = session.createdAtMillis
        assertEquals("P01", repo.monthRecap(t, t + 1)!!.biggest.person.id)
        assertNull(repo.monthRecap(t + 1, t + 2))
    }

    @Test fun backupsAndBooksOfTheFirstVersionStillOpen() = runBlocking {
        val before = summary()
        val old = repo.exportBackup().replaceFirst("\"version\":2", "\"version\":1").replace(",\"creditorId\":null", "").replace(",\"receiverId\":null", "")
        assertFalse("creditorId" in old)
        repo.restoreBackup(old)
        assertEquals(before, summary())

        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val schema = org.json.JSONObject(java.io.File("schemas/com.cucno.core.data.CucNoDatabase/1.json").readText()).getJSONObject("database")
        context.openOrCreateDatabase("old.db", 0, null).use { book ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val table = tables.getJSONObject(i)
                fun run(sql: String) = book.execSQL(sql.replace("\${TABLE_NAME}", table.getString("tableName")))
                run(table.getString("createSql"))
                table.optJSONArray("indices")?.let { all -> for (k in 0 until all.length()) run(all.getJSONObject(k).getString("createSql")) }
            }
            schema.getJSONArray("setupQueries").let { all -> for (i in 0 until all.length()) book.execSQL(all.getString(i)) }
            book.execSQL("INSERT INTO people VALUES('p','Minh','[]',1)")
            book.execSQL("INSERT INTO sessions VALUES('s','Cơm','Phúc',1,1)")
            book.execSQL("INSERT INTO obligations(id,sessionId,personId,description,amountVnd,createdAtMillis,isVoided) VALUES('o','s','p','Cơm',45000,1,0)")
            book.version = 1
        }
        val migrated = CucNoDatabase.create(context, "old.db")
        val s = LedgerRepositoryImpl(migrated, AesTemplateCipher(KeyGenerator.getInstance("AES").generateKey())).observeSessionSummary("s").first()!!
        assertEquals(45_000L, s.groupRemainingVnd)
        assertNull(s.group)
        migrated.close()
    }

    @Test fun peopleKeepTheOrderTheyWereEntered() = runBlocking {
        val names = listOf("Vy", "An", "Minh", "Bo")
        val saved = repo.createSessionWithObligations("Mới", "Phúc", names.mapIndexed { i, n -> SplitAllocationLine("${9 - i}", n, false, "Vé", 1000) })
        assertEquals(names, repo.observeSessionSummary(saved.id).first()!!.personSummaries.map { it.person.displayName })
        assertEquals(names, repo.observePeople().first().takeLast(4).map { it.displayName })
    }
}
