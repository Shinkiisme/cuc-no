package com.debtflow.core.domain.engine

import com.debtflow.core.domain.model.*

internal val session = CollectionSession("s", "Cơm", "Phúc", 0)
internal val friends = listOf("Minh", "Huy", "Lan", "Vy").map { Person(it, it, createdAtMillis = 0) }
internal fun item(id: String, who: String, amount: Long, description: String = "Cơm", time: Long = 0) =
    Obligation(id, "s", who, description, amount, time)
internal val food = listOf(item("1", "Minh", 45000), item("2", "Minh", 30000, "Trà"),
    item("3", "Huy", 50000), item("4", "Lan", 50000), item("5", "Vy", 40000))
internal fun payment(sender: String, amount: Long) = Payment(sender, "s", amount, PaymentSource.MANUAL,
    senderName = sender, receivedAtMillis = 1, verificationStatus = PaymentVerificationStatus.VERIFIED_IN_SCOPE)
internal val transfers = listOf(payment("Minh", 75000), payment("Vy", 30000), payment("Thanh", 50000))
internal fun paid(who: String, id: String, amount: Long) =
    Allocation(who + id, who, id, amount, 1, AllocationStatus.ACTIVE, 2)
internal val links = listOf(paid("Minh", "1", 45000), paid("Minh", "2", 30000), paid("Vy", "5", 30000))
