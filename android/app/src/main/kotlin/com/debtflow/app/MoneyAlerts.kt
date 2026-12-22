package com.debtflow.app

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.debtflow.core.domain.model.MoneyVnd
import com.debtflow.core.domain.model.NotificationDraft
import kotlinx.coroutines.flow.Flow

/** Says that money came in, so the user can clear the debt without opening the app every day to look. */
class MoneyAlerts(private val context: Context) {
    private val since = System.currentTimeMillis()

    /** One alert per new transfer, taken away again once the user has dealt with it. */
    @SuppressLint("MissingPermission") // notify() does nothing without the permission.
    suspend fun follow(waiting: Flow<List<NotificationDraft>>, wanted: () -> Boolean) {
        val manager = NotificationManagerCompat.from(context)
        val shown = mutableSetOf<String>()
        waiting.collect { drafts ->
            val gone = shown - drafts.map { it.id }.toSet()
            gone.forEach { manager.cancel(it, 0) }
            shown -= gone
            // Transfers from before this start were already there to be seen.
            val fresh = drafts.filter { it.receivedAtMillis >= since && it.id !in shown }
            if (fresh.isEmpty() || !wanted() || !manager.areNotificationsEnabled()) return@collect
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Có tiền về", NotificationManager.IMPORTANCE_DEFAULT))
            fresh.forEach { manager.notify(it.id, 0, alert(it)) }
            shown += fresh.map { it.id }
        }
    }

    private fun alert(draft: NotificationDraft) = NotificationCompat.Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_money_in)
        .setContentTitle("${draft.senderName ?: "Ai đó"} gửi ${MoneyVnd.formatVnd(draft.amountVnd)}")
        .setContentText("Trả nợ à? Vào xem.")
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE) // Names and amounts stay off a locked screen.
        .setAutoCancel(true)
        .setContentIntent(PendingIntent.getActivity(context, 0,
            Intent(context, MainActivity::class.java).setAction(OPEN_INCOMING).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        .build()

    companion object {
        const val OPEN_INCOMING = "com.debtflow.app.OPEN_INCOMING"
        private const val CHANNEL = "money_in"
    }
}
