package com.cucno.app

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.cucno.core.domain.model.MoneyVnd
import com.cucno.core.domain.model.NotificationDraft
import kotlinx.coroutines.flow.Flow

/** Says that money came in, so the user can clear the debt without opening the app every day to look. */
class MoneyAlerts(private val context: Context) {
    private val prefs = context.getSharedPreferences("cucno_money_alerts", Context.MODE_PRIVATE)

    /** One alert per new transfer, taken away again once the user has dealt with it. */
    @SuppressLint("MissingPermission") // notify() does nothing without the permission.
    suspend fun follow(waiting: Flow<List<NotificationDraft>>, wanted: () -> Boolean) {
        val manager = NotificationManagerCompat.from(context)
        val shown = mutableSetOf<String>()
        waiting.collect { drafts ->
            val currentIds = drafts.map { it.id }.toSet()
            val gone = shown - currentIds
            gone.forEach { manager.cancel(it, 0) }
            shown -= gone
            if (!prefs.getBoolean(INIT, false)) {
                prefs.edit().putBoolean(INIT, true).putStringSet(SEEN, currentIds).apply()
                return@collect
            }
            val savedSeen = prefs.getStringSet(SEEN, emptySet()).orEmpty().toMutableSet()
            // Drop handled IDs so preferences stay small.
            val trimmed = savedSeen.intersect(currentIds).toMutableSet()
            val fresh = drafts.filter { it.id !in trimmed && it.id !in shown }
            if (trimmed.size != savedSeen.size) prefs.edit().putStringSet(SEEN, trimmed).apply()
            if (fresh.isEmpty() || !wanted() || !manager.areNotificationsEnabled()) return@collect
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Có tiền về", NotificationManager.IMPORTANCE_DEFAULT))
            fresh.forEach { manager.notify(it.id, 0, alert(it)) }
            val ids = fresh.map { it.id }
            shown += ids
            trimmed += ids
            prefs.edit().putStringSet(SEEN, trimmed).apply()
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
        const val OPEN_INCOMING = "com.cucno.app.OPEN_INCOMING"
        private const val CHANNEL = "money_in"
        private const val INIT = "init"
        private const val SEEN = "seen"
    }
}
