package com.debtflow.core.domain.repository

import com.debtflow.core.domain.model.AllocationAssignment
import com.debtflow.core.domain.model.CollectionSession
import com.debtflow.core.domain.model.FaceTemplateRecord
import com.debtflow.core.domain.model.LedgerEvent
import com.debtflow.core.domain.model.NotificationDraft
import com.debtflow.core.domain.model.Obligation
import com.debtflow.core.domain.model.ParsedBankCredit
import com.debtflow.core.domain.model.PayTo
import com.debtflow.core.domain.model.Payment
import com.debtflow.core.domain.model.PaymentSource
import com.debtflow.core.domain.model.Person
import com.debtflow.core.domain.model.ReminderDraft
import com.debtflow.core.domain.model.SessionLedgerSummary
import com.debtflow.core.domain.model.SplitAllocationLine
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

    suspend fun createSessionWithObligations(
        title: String,
        payerName: String,
        collectibleLines: List<SplitAllocationLine>,
        createdAtMillis: Long = System.currentTimeMillis()
    ): CollectionSession

    suspend fun addObligationsToSession(
        sessionId: String,
        lines: List<SplitAllocationLine>,
        expectedRevision: Long,
        actionId: String,
        createdAtMillis: Long = System.currentTimeMillis()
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

    /** Keeps the row for history; rejected while money is still allocated to it. */
    suspend fun voidObligation(
        sessionId: String,
        obligationId: String,
        expectedRevision: Long,
        actionId: String
    ): MutationResult<Obligation>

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
