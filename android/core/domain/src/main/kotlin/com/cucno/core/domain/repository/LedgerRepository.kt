package com.cucno.core.domain.repository

import com.cucno.core.domain.model.AllocationAssignment
import com.cucno.core.domain.model.CollectionSession
import com.cucno.core.domain.model.FaceTemplateRecord
import com.cucno.core.domain.model.LedgerEvent
import com.cucno.core.domain.model.MonthRecap
import com.cucno.core.domain.model.NotificationDraft
import com.cucno.core.domain.model.Obligation
import com.cucno.core.domain.model.ParsedBankCredit
import com.cucno.core.domain.model.PayTo
import com.cucno.core.domain.model.Payment
import com.cucno.core.domain.model.PaymentSource
import com.cucno.core.domain.model.Person
import com.cucno.core.domain.model.ReminderDraft
import com.cucno.core.domain.model.SessionLedgerSummary
import com.cucno.core.domain.model.Settlement
import com.cucno.core.domain.model.SplitAllocationLine
import kotlinx.coroutines.flow.Flow

sealed interface MutationResult<out T> {
    data class Success<T>(val value: T, val newRevision: Long) : MutationResult<T>
    data class AlreadyProcessed(val actionId: String) : MutationResult<Nothing>
    data class RevisionConflict(val expectedRevision: Long, val actualRevision: Long) : MutationResult<Nothing>
    data class ValidationError(val message: String) : MutationResult<Nothing>
}

interface LedgerRepository {
    fun observeSessions(): Flow<List<CollectionSession>>
    fun observeSessionSummary(sessionId: String): Flow<SessionLedgerSummary?>
    fun observePeople(): Flow<List<Person>>
    fun observePendingNotificationDrafts(): Flow<List<NotificationDraft>>
    fun observeLedgerEvents(sessionId: String): Flow<List<LedgerEvent>>
    fun observeReminderDrafts(sessionId: String): Flow<List<ReminderDraft>>
    fun observeFaceTemplateCounts(): Flow<Map<String, Int>>

    suspend fun upsertPerson(person: Person): Person

    /** Throws IllegalArgumentException with a user-facing message, as do the other functions below. */
    suspend fun renameSession(sessionId: String, title: String)

    /** Removes the session and its ledger; people and face templates stay. */
    suspend fun deleteSession(sessionId: String)

    suspend fun renamePerson(personId: String, name: String)

    /** Rejected while any item or payment still references the person. */
    suspend fun deletePerson(personId: String)

    suspend fun exportBackup(): String

    /** Replaces all ledger data, or nothing when the file is rejected. */
    suspend fun restoreBackup(json: String)

    /** [payer] null is the phone's owner. A line marked as the payer's is their own part: kept, but owed by nobody. */
    suspend fun createSessionWithObligations(
        title: String,
        payerName: String,
        lines: List<SplitAllocationLine>,
        createdAtMillis: Long = System.currentTimeMillis(),
        payer: Person? = null
    ): CollectionSession

    suspend fun addObligationsToSession(
        sessionId: String,
        lines: List<SplitAllocationLine>,
        expectedRevision: Long,
        actionId: String,
        createdAtMillis: Long = System.currentTimeMillis(),
        payer: Person? = null
    ): MutationResult<List<Obligation>>

    /** Rejected when the new amount is below what is already allocated to the item. */
    suspend fun updateObligation(
        sessionId: String,
        obligationId: String,
        description: String,
        amountVnd: Long,
        expectedRevision: Long,
        actionId: String
    ): MutationResult<Obligation>

    /** Keeps the rows for history; rejected while money is still allocated to any of them. */
    suspend fun voidObligations(
        sessionId: String,
        obligationIds: List<String>,
        expectedRevision: Long,
        actionId: String
    ): MutationResult<List<Obligation>>

    suspend fun ingestNotificationCredit(credit: ParsedBankCredit): NotificationDraft

    suspend fun createManualOrPastedPayment(
        sessionId: String,
        amountVnd: Long,
        source: PaymentSource = PaymentSource.MANUAL,
        bankPackage: String? = null,
        accountMask: String? = null,
        txnCode: String? = null,
        senderName: String? = null,
        note: String? = null,
        occurredAtMillis: Long? = null,
        receivedAtMillis: Long = System.currentTimeMillis(),
        verifyInScopeImmediately: Boolean = false
    ): Payment

    suspend fun verifyPaymentInScope(
        sessionId: String,
        paymentId: String,
        expectedRevision: Long,
        actionId: String,
        isOverpaymentSurplus: Boolean = false,
        assignedPersonId: String? = null
    ): MutationResult<Payment>

    suspend fun markPaymentOutOfScope(
        sessionId: String,
        paymentId: String,
        expectedRevision: Long,
        actionId: String
    ): MutationResult<Payment>

    suspend fun resolveSuspectDuplicate(
        draftId: String,
        mergeIntoPaymentId: String?,
        targetSessionId: String? = null
    ): MutationResult<Payment?>

    suspend fun dismissNotificationDraft(draftId: String): Boolean

    suspend fun confirmAllocations(
        sessionId: String,
        paymentId: String,
        assignments: List<AllocationAssignment>,
        expectedRevision: Long,
        actionId: String
    ): MutationResult<SessionLedgerSummary>

    suspend fun reassignPayment(
        sessionId: String,
        paymentId: String,
        newAssignments: List<AllocationAssignment>,
        expectedRevision: Long,
        actionId: String
    ): MutationResult<SessionLedgerSummary>

    suspend fun undoPaymentAllocations(
        sessionId: String,
        paymentId: String,
        expectedRevision: Long,
        actionId: String
    ): MutationResult<SessionLedgerSummary>

    /** Records a direct payment and allocates it to [personId]'s open debts atomically. */
    suspend fun recordDirectPayment(
        sessionId: String,
        personId: String,
        senderName: String,
        amountVnd: Long,
        expectedRevision: Long,
        actionId: String
    ): MutationResult<List<AllocationAssignment>>

    /** Takes a notification draft into [sessionId], verifies it, and allocates [assignments] (or assigns sender in group mode) atomically. */
    suspend fun acceptDraftAndAllocate(
        draftId: String,
        sessionId: String,
        personId: String,
        assignments: List<AllocationAssignment>,
        actionId: String
    ): MutationResult<Payment>

    /** Debts the user says are paid, all or none; [netted] when no money moved. [undoSettlement] with any of the returned payments takes all of them back. */
    suspend fun settle(moves: List<Settlement>, actionId: String, netted: Boolean = false): MutationResult<List<Payment>>

    suspend fun undoSettlement(paymentId: String, actionId: String): MutationResult<List<Payment>>

    /** Orders made in [fromMillis] until just before [untilMillis]; null when nobody owed anything. */
    suspend fun monthRecap(fromMillis: Long, untilMillis: Long, nowMillis: Long = System.currentTimeMillis()): MonthRecap?

    suspend fun generateReminderDraft(
        sessionId: String,
        personId: String,
        payTo: PayTo? = null
    ): MutationResult<ReminderDraft>

    suspend fun saveFaceTemplate(
        personId: String,
        modelVersion: String,
        embedding: FloatArray,
        createdAtMillis: Long = System.currentTimeMillis()
    ): FaceTemplateRecord

    suspend fun deleteFaceTemplatesForPerson(personId: String): Int

    suspend fun getAllFaceTemplates(modelVersion: String): List<FaceTemplateRecord>

    suspend fun seedPhucDemoScenario(): CollectionSession
}
