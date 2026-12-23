package com.cucno.core.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class Person(
    val id: String,
    val displayName: String,
    val aliases: List<String> = emptyList(),
    val createdAtMillis: Long
)

@Serializable
data class CollectionSession(
    val id: String,
    val title: String,
    val payerName: String,
    val createdAtMillis: Long,
    val revision: Long = 0L
)

@Serializable
data class Obligation(
    val id: String,
    val sessionId: String,
    val personId: String,
    val description: String,
    val amountVnd: Long,
    val createdAtMillis: Long,
    val isVoided: Boolean = false,
    /** Who paid and gets the money back; null is the person holding the phone. */
    val creditorId: String? = null
)

enum class PaymentSource {
    NOTIFICATION,
    MANUAL,
    PASTE
}

enum class PaymentVerificationStatus {
    PENDING_REVIEW,
    VERIFIED_IN_SCOPE,
    OUT_OF_SCOPE,
    DUPLICATE_MERGED,
    REVERSED
}

@Serializable
data class Payment(
    val id: String,
    val sessionId: String,
    val amountVnd: Long,
    val source: PaymentSource,
    val bankPackage: String? = null,
    val accountMask: String? = null,
    val txnCode: String? = null,
    val senderName: String? = null,
    val note: String? = null,
    val occurredAtMillis: Long? = null,
    val receivedAtMillis: Long,
    val verificationStatus: PaymentVerificationStatus,
    val assignedPersonId: String? = null,
    val isOverpaymentSurplus: Boolean = false,
    /** Who got it; null is the person holding the phone. */
    val receiverId: String? = null
)

enum class AllocationStatus {
    ACTIVE,
    REVERSED
}

@Serializable
data class Allocation(
    val id: String,
    val paymentId: String,
    val obligationId: String,
    val amountVnd: Long,
    val version: Long,
    val status: AllocationStatus,
    val createdAtMillis: Long,
    val reversedAtMillis: Long? = null,
    val replacesAllocationId: String? = null
)

@Serializable
data class LedgerEvent(
    val id: String,
    val sessionId: String,
    val actionId: String,
    val eventType: String,
    val summary: String,
    val createdAtMillis: Long
)

data class ReminderDraft(
    val id: String,
    val sessionId: String,
    val personId: String,
    val sessionRevision: Long,
    val messageText: String,
    val isInvalidated: Boolean,
    val createdAtMillis: Long
)

enum class DedupStatus {
    UNIQUE,
    SUSPECT_DUPLICATE,
    CONFLICT,
    LINKED_TO_PAYMENT
}

enum class DraftStatus {
    PENDING,
    CONFIRMED,
    DISMISSED
}

@Serializable
data class NotificationDraft(
    val id: String,
    val notificationKey: String,
    val bankPackage: String,
    val accountMask: String? = null,
    val txnCode: String? = null,
    val amountVnd: Long,
    val senderName: String? = null,
    val note: String? = null,
    val occurredAtMillis: Long? = null,
    val receivedAtMillis: Long,
    val dedupStatus: DedupStatus,
    val linkedPaymentId: String? = null,
    val status: DraftStatus
)

data class ObligationBalance(
    val obligation: Obligation,
    val allocatedVnd: Long,
    val remainingVnd: Long
)

enum class PersonLedgerState {
    SETTLED,
    OWING,
    AMBIGUOUS_PENDING,
    OVERPAID_SURPLUS
}

data class PersonBalanceSummary(
    val person: Person,
    val obligations: List<ObligationBalance>,
    val totalOwedVnd: Long,
    val allocatedVnd: Long,
    val remainingVnd: Long,
    val surplusVnd: Long,
    val state: PersonLedgerState,
    val canRemindIndividually: Boolean,
    val blockRemindReason: String? = null
)

data class SessionLedgerSummary(
    val session: CollectionSession,
    val totalObligationsVnd: Long,
    val allocatedTotalVnd: Long,
    val pendingScopeUnallocatedVnd: Long,
    val overpaymentSurplusVnd: Long,
    val groupRemainingVnd: Long,
    val personSummaries: List<PersonBalanceSummary>,
    val unassignedInScopePayments: List<Payment>,
    val pendingReviewPayments: List<Payment>,
    /** Set when somebody else paid for something. [personSummaries] then holds only who has to send money to the phone's owner, without single dishes. */
    val group: GroupLedger? = null
)

data class FaceTemplateRecord(
    val id: String,
    val personId: String,
    val modelVersion: String,
    val embedding: FloatArray,
    val createdAtMillis: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is FaceTemplateRecord) return false
        return id == other.id &&
            personId == other.personId &&
            modelVersion == other.modelVersion &&
            embedding.contentEquals(other.embedding) &&
            createdAtMillis == other.createdAtMillis
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + personId.hashCode()
        result = 31 * result + modelVersion.hashCode()
        result = 31 * result + embedding.contentHashCode()
        result = 31 * result + createdAtMillis.hashCode()
        return result
    }
}
