package com.debtflow.feature.notification

import android.app.Notification
import android.service.notification.StatusBarNotification
import com.debtflow.core.domain.model.NotificationDraft
import com.debtflow.core.domain.model.NotificationParseOutcome
import com.debtflow.core.domain.repository.LedgerRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class RawNotificationFields(val title: String?, val text: String?, val bigText: String?)

data class IngestionResult(val outcome: NotificationParseOutcome, val draft: NotificationDraft? = null)

/** Allowlist-gated path from notification fields to [LedgerRepository.ingestNotificationCredit]. No logging by design. */
class NotificationIngestionBridge(
    private val allowlist: BankAllowlist,
    private val repository: LedgerRepository,
    private val parser: VietnameseBankNotificationParser = VietnameseBankNotificationParser(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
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
        IngestionResult(outcome, draft)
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
