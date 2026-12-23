package com.cucno.core.data

import com.cucno.core.domain.engine.LedgerCalculator
import com.cucno.core.domain.model.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal const val BACKUP_FORMAT = "cucno-backup"
/** 2 added who paid and who got the money. An older app would read those debts as owed to its owner, so it has to refuse the file. */
internal const val BACKUP_VERSION = 2

@Serializable
internal data class Backup(
    val format: String,
    val version: Int,
    val createdAtMillis: Long,
    val people: List<Person>,
    val sessions: List<CollectionSession>,
    val obligations: List<Obligation>,
    val payments: List<Payment>,
    val allocations: List<Allocation>,
    val ledgerEvents: List<LedgerEvent>,
    val notificationDrafts: List<NotificationDraft>
) {
    fun encode() = backupJson.encodeToString(serializer(), this)
}

private val backupJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

private const val UNREADABLE = "File bị hỏng hoặc không đúng loại"

/** Parses and fully checks a file, so nothing is deleted for a file that cannot be restored. */
internal fun decodeBackup(json: String): Backup {
    fun <T> read(block: () -> T): T = try {
        block()
    } catch (e: IllegalArgumentException) { // Includes SerializationException.
        throw IllegalArgumentException(UNREADABLE, e)
    }
    val root = read { backupJson.parseToJsonElement(json).jsonObject }
    require(read { root["format"]?.jsonPrimitive?.content } == BACKUP_FORMAT) { "Đây không phải bản sao của app" }
    val version = read { requireNotNull(root["version"]).jsonPrimitive.int }
    require(version <= BACKUP_VERSION) { "File từ bản app mới hơn. Cập nhật app trước đã." }
    require(version >= 1) { UNREADABLE }
    val backup = read { backupJson.decodeFromJsonElement<Backup>(root) }
    try {
        backup.check()
    } catch (e: ArithmeticException) {
        throw IllegalArgumentException("Tổng tiền trong file lớn quá", e)
    }
    return backup
}

private fun Backup.check() {
    fun rule(ok: Boolean) = require(ok) { "Dữ liệu trong file bị sai" }
    fun <T> unique(rows: List<T>, key: (T) -> Any) = rule(rows.map(key).toSet().size == rows.size)
    unique(people) { it.id }
    unique(sessions) { it.id }
    unique(obligations) { it.id }
    unique(payments) { it.id }
    unique(allocations) { it.id }
    unique(ledgerEvents) { it.id }
    unique(notificationDrafts) { it.id }
    unique(notificationDrafts) { it.notificationKey }
    unique(payments.filter { it.bankPackage != null && it.accountMask != null && it.txnCode != null }) {
        Triple(it.bankPackage, it.accountMask, it.txnCode)
    }

    val personIds = people.map { it.id }.toSet()
    val sessionIds = sessions.map { it.id }.toSet()
    val items = obligations.associateBy { it.id }
    val incoming = payments.associateBy { it.id }
    val allocationIds = allocations.map { it.id }.toSet()
    rule(obligations.all { it.amountVnd > 0 && it.sessionId in sessionIds && it.personId in personIds &&
        (it.creditorId == null || it.creditorId in personIds) })
    rule(payments.all {
        it.amountVnd > 0 && it.sessionId in sessionIds && (it.assignedPersonId == null || it.assignedPersonId in personIds) &&
            (it.receiverId == null || it.receiverId in personIds)
    })
    rule(ledgerEvents.all { it.sessionId in sessionIds })
    rule(notificationDrafts.all { it.amountVnd > 0 && (it.linkedPaymentId == null || it.linkedPaymentId in incoming) })
    rule(allocations.all {
        val item = items[it.obligationId]
        val payment = incoming[it.paymentId]
        it.amountVnd > 0 && item != null && payment != null && item.sessionId == payment.sessionId &&
            (it.replacesAllocationId == null || it.replacesAllocationId in allocationIds) &&
            (it.status != AllocationStatus.ACTIVE ||
                (!item.isVoided && payment.verificationStatus == PaymentVerificationStatus.VERIFIED_IN_SCOPE))
    })
    val active = allocations.filter { it.status == AllocationStatus.ACTIVE }
    fun total(rows: List<Allocation>) = MoneyVnd.safeSumVnd(rows.map { it.amountVnd })
    rule(active.groupBy { it.paymentId }.all { total(it.value) <= incoming.getValue(it.key).amountVnd })
    rule(active.groupBy { it.obligationId }.all { total(it.value) <= items.getValue(it.key).amountVnd })
    // Throws ArithmeticException on totals the app could not display.
    sessions.forEach { LedgerCalculator().calculate(it, people, obligations, payments, allocations) }
}
