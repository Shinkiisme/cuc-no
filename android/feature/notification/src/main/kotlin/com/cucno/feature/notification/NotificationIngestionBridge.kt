package com.cucno.feature.notification

import android.app.Notification
import android.content.SharedPreferences
import android.service.notification.StatusBarNotification
import com.cucno.core.domain.model.NotificationDraft
import com.cucno.core.domain.model.NotificationParseOutcome
import com.cucno.core.domain.model.Spent
import com.cucno.core.domain.repository.LedgerRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

data class RawNotificationFields(val title: String?, val text: String?, val bigText: String?)

data class IngestionResult(val outcome: NotificationParseOutcome, val draft: NotificationDraft? = null)

/** Smaller payments are rarely for a group. */
private const val AskFromVnd = 100_000L
private const val SamePaymentMillis = 5 * 60_000L
private const val TooOldMillis = 30 * 60_000L

/** Allowlist-gated path from notification fields to [LedgerRepository.ingestNotificationCredit]. No logging by design. */
class NotificationIngestionBridge(
    private val allowlist: BankAllowlist,
    private val repository: LedgerRepository,
    private val parser: VietnameseBankNotificationParser = VietnameseBankNotificationParser(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val onSpent: (suspend (Spent) -> Unit)? = null,
    /** The payments already asked about, kept on disk because the shade is replayed after a restart. */
    private val asked: SharedPreferences? = null,
    private val now: () -> Long = System::currentTimeMillis
) {
    suspend fun processNotification(
        packageName: String,
        notificationKey: String,
        postedAtMillis: Long,
        readFields: () -> RawNotificationFields
    ): IngestionResult = withContext(dispatcher) {
        // Gate BEFORE touching any notification content.
        if (!allowlist.isAllowed(packageName)) return@withContext IngestionResult(NotificationParseOutcome.IgnoredUnallowedPackage)
        val f = readFields()
        val outcome = parser.parse(
            packageName, f.title, f.text, f.bigText, notificationKey, postedAtMillis, allowlist.enabledPackages.value
        )
        val draft = (outcome as? NotificationParseOutcome.ParsedCredit)?.let { repository.ingestNotificationCredit(it.credit) }
        val spent = (outcome as? NotificationParseOutcome.IgnoredDebit)?.amountVnd
        if (onSpent != null && spent != null && spent >= AskFromVnd && firstSight(spent, postedAtMillis)) onSpent.invoke(Spent(spent, postedAtMillis))
        IngestionResult(outcome, draft)
    }

    /** False for one too old to ask about, and for a second sighting: the same amount within minutes, from a bank and a wallet or a replay. */
    @Synchronized
    private fun firstSight(amountVnd: Long, atMillis: Long): Boolean {
        val oldest = now() - TooOldMillis
        if (atMillis < oldest) return false
        val seen = asked ?: return true
        val all = seen.all
        if (all.any { (key, at) -> key.startsWith("$amountVnd@") && abs((at as Long) - atMillis) < SamePaymentMillis }) return false
        seen.edit().apply {
            all.forEach { (key, at) -> if ((at as Long) < oldest - SamePaymentMillis) remove(key) }
            putLong("$amountVnd@$atMillis", atMillis)
        }.apply()
        return true
    }

    suspend fun processStatusBarNotification(sbn: StatusBarNotification): IngestionResult =
        processNotification(sbn.packageName, sbn.key, sbn.postTime) {
            val e = sbn.notification.extras
            RawNotificationFields(
                e?.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
                e?.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
                e?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            )
        }
}
