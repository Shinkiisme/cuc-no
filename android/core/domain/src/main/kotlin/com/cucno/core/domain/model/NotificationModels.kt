package com.cucno.core.domain.model

data class BankAppConfig(
    val packageName: String,
    val displayName: String,
    val enabledByDefault: Boolean = false
)

data class ParsedBankCredit(
    val bankPackage: String,
    val accountMask: String? = null,
    val txnCode: String? = null,
    val amountVnd: Long,
    val senderName: String? = null,
    val note: String? = null,
    val occurredAtMillis: Long? = null,
    val receivedAtMillis: Long,
    val notificationKey: String
)

/** Money that just left the account; perhaps a bill for more people than one. */
data class Spent(val amountVnd: Long, val atMillis: Long)

sealed interface NotificationParseOutcome {
    data class ParsedCredit(val credit: ParsedBankCredit) : NotificationParseOutcome
    /** [amountVnd] is null when the message does not say for certain what left the account. */
    data class IgnoredDebit(val reason: String, val amountVnd: Long? = null) : NotificationParseOutcome
    data class IgnoredOtpOrPromo(val reason: String) : NotificationParseOutcome
    data class IgnoredMaskedOrUnknown(val reason: String) : NotificationParseOutcome
    data object IgnoredUnallowedPackage : NotificationParseOutcome
}

enum class ListenerConnectionState {
    NOT_ENABLED,
    CONNECTING,
    CONNECTED,
    DISCONNECTED
}

data class ListenerHealthSnapshot(
    val state: ListenerConnectionState,
    val lastConnectedAtMillis: Long? = null,
    val disconnectedSinceMillis: Long? = null,
    val enabledPackages: Set<String> = emptySet()
)
