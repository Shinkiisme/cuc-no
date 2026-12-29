package com.cucno.app

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import com.cucno.app.ui.MainUiFormatting
import com.cucno.app.ui.SplitDraft
import com.cucno.app.ui.computeSplit
import com.cucno.app.ui.usualCrowd
import com.cucno.app.ui.withMe
import com.cucno.core.domain.model.ME_NAME
import com.cucno.core.domain.model.MoneyVnd
import com.cucno.core.domain.model.SplitComputationResult
import com.cucno.core.domain.model.SplitMode
import com.cucno.core.domain.model.Spent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

fun spentTitle(amountVnd: Long) = "Vừa trả ${MoneyVnd.formatVnd(amountVnd)}. Ai ăn cùng?"

/** The button that stands for the usual crowd: "Huy, Lan, Vy", or "Huy, Lan +2" when that is too long. Null when there is nobody yet. */
fun crowdLabel(names: List<String>): String? {
    if (names.isEmpty()) return null
    val short = MainUiFormatting.trayNames(names)
    val all = short.joinToString(", ")
    return if (all.length <= 12 || short.size <= 2) all else "${short[0]}, ${short[1]} +${short.size - 2}"
}

fun eachShare(amounts: List<Long>) = "Mỗi người " + (if (amounts.distinct().size > 1) "khoảng " else "") + MoneyVnd.formatVnd(amounts.min())

fun orderTitle(atMillis: Long): String = "Đơn " + SimpleDateFormat("dd/MM", Locale.ROOT).format(Date(atMillis))

/** Asks who a payment was for the moment it is made, and writes the order from the notification itself. */
class SpentAsk(private val context: Context) {
    private val graph = (context.applicationContext as CucNoApplication).graph
    private val manager = NotificationManagerCompat.from(context)

    suspend fun ask(spent: Spent) {
        graph.settings.spent = spent
        if (!graph.settings.alerts || !manager.areNotificationsEnabled()) return
        val crowd = usualCrowd(graph.repository.observeSessions().first().take(60).mapNotNull { graph.repository.observeSessionSummary(it.id).first() })
        val at = spent.atMillis
        val who = open(at, OPEN_WHO) { putExtra(AMOUNT, spent.amountVnd).putExtra(AT, at) }
        val question = builder(spentTitle(spent.amountVnd)).setContentIntent(who).setAutoCancel(true)
        crowdLabel(crowd.map { it.displayName })?.let { label ->
            question.addAction(0, label, send(at, WRITE) { putExtra(AMOUNT, spent.amountVnd).putExtra(IDS, crowd.map { it.id }.toTypedArray()) })
        }
        post(at, question.addAction(0, "Người khác", who).addAction(0, "Của tôi", send(at, MINE)))
    }

    /** The payment has its answer: stop asking, in the app and in the shade. */
    fun answered(atMillis: Long) {
        forget(atMillis)
        dismiss(atMillis)
    }

    fun dismiss(atMillis: Long) = manager.cancel(atMillis.toString(), ID)

    private fun forget(atMillis: Long) {
        if (graph.settings.spent?.atMillis == atMillis) graph.settings.spent = null
    }

    suspend fun handle(intent: Intent) {
        val at = intent.getLongExtra(AT, 0)
        when (intent.action) {
            WRITE -> writing.withLock { write(at, intent.getLongExtra(AMOUNT, 0), intent.getStringArrayExtra(IDS).orEmpty()) }
            UNDO -> undo(at, intent.getStringExtra(SESSION).orEmpty(), intent.getLongExtra(REVISION, 0))
            MINE -> answered(at)
        }
    }

    private suspend fun write(at: Long, amountVnd: Long, ids: Array<out String>) {
        val repository = graph.repository
        // The order carries the time of its payment, so a second tap finds it already written.
        if (repository.observeSessions().first().any { it.createdAtMillis == at }) return
        val people = withMe(repository.observePeople().first())
        val friends = ids.map { id ->
            people.firstOrNull { it.id == id }?.displayName ?: run { dismiss(at); return }
        }
        val draft = SplitDraft(mode = SplitMode.EQUAL, equalTotalText = amountVnd.toString(), equalNames = listOf(ME_NAME) + friends)
        val result = computeSplit(draft, people) as? SplitComputationResult.Valid ?: return
        val session = repository.createSessionWithObligations(orderTitle(at), ME_NAME, result.lines, at)
        forget(at)
        val revision = repository.observeSessionSummary(session.id).first()?.session?.revision ?: return
        post(at, builder("Ghi rồi. ${eachShare(result.lines.map { it.amountVnd })}")
            .setAutoCancel(true)
            .setContentIntent(open(at, OPEN_SESSION) { putExtra(SESSION, session.id).putExtra(AT, at) })
            .addAction(0, "Gửi vào nhóm", open(at, OPEN_PICTURE) { putExtra(SESSION, session.id).putExtra(AT, at) })
            .addAction(0, "Hoàn tác", send(at, UNDO) { putExtra(SESSION, session.id).putExtra(REVISION, revision) }))
    }

    private suspend fun undo(at: Long, sessionId: String, revision: Long) {
        val now = graph.repository.observeSessionSummary(sessionId).first()?.session?.revision
        // Deleting an order somebody has worked on since would take their changes and the money recorded with it.
        if (now != null && now != revision) return post(at, builder("Đơn đã sửa. Vào app mà xóa.").setContentIntent(open(at, null) {}).setAutoCancel(true))
        if (now != null) graph.repository.deleteSession(sessionId)
        dismiss(at)
    }

    private fun builder(title: String) = NotificationCompat.Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_money_in)
        .setContentTitle(title)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE) // Amounts stay off a locked screen.
        .setOnlyAlertOnce(true)

    @SuppressLint("MissingPermission") // notify() does nothing without the permission.
    private fun post(at: Long, notification: NotificationCompat.Builder) {
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Vừa trả tiền", NotificationManager.IMPORTANCE_DEFAULT))
        manager.notify(at.toString(), ID, notification.build())
    }

    // The data keeps the buttons of one payment from taking over those of another.
    private fun open(at: Long, action: String?, fill: Intent.() -> Unit) = PendingIntent.getActivity(context, 0,
        Intent(context, MainActivity::class.java).setAction(action).setData("cucno:spent/$at".toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).apply(fill),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun send(at: Long, action: String, fill: Intent.() -> Unit = {}) = PendingIntent.getBroadcast(context, 0,
        Intent(context, SpentReceiver::class.java).setAction(action).setData("cucno:spent/$at".toUri()).putExtra(AT, at).apply(fill),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    companion object {
        const val OPEN_WHO = "com.cucno.app.OPEN_SPENT"
        const val OPEN_PICTURE = "com.cucno.app.OPEN_PICTURE"
        const val OPEN_SESSION = "com.cucno.app.OPEN_SESSION"
        const val AMOUNT = "amount"
        const val AT = "at"
        const val SESSION = "session"
        private const val WRITE = "com.cucno.app.SPENT_WRITE"
        private const val UNDO = "com.cucno.app.SPENT_UNDO"
        private const val MINE = "com.cucno.app.SPENT_MINE"
        private const val IDS = "ids"
        private const val REVISION = "revision"
        private const val CHANNEL = "spent"
        private const val ID = 1
        private val writing = Mutex()
    }
}

/** The buttons that answer without opening the app. */
class SpentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                SpentAsk(context.applicationContext).handle(intent)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                withContext(Dispatchers.Main) { Toast.makeText(context.applicationContext, "Chưa được. Bấm lại đi.", Toast.LENGTH_SHORT).show() }
            } finally {
                pending.finish()
            }
        }
    }
}
