package com.cucno.app

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cucno.core.data.CucNoDatabase
import com.cucno.core.data.KeystoreTemplateCipher
import com.cucno.core.data.LedgerDao
import com.cucno.core.data.LedgerRepositoryImpl
import com.cucno.core.domain.model.Banks
import com.cucno.core.domain.model.PayTo
import com.cucno.core.domain.model.Spent
import com.cucno.core.domain.model.sameName
import com.cucno.core.domain.repository.LedgerRepository
import com.cucno.feature.face.FaceEnrollmentManager
import com.cucno.feature.face.OpenCvFaceEngine
import com.cucno.feature.notification.BankAllowlist
import com.cucno.feature.notification.NotificationIngestionBridge
import com.cucno.feature.notification.NotificationRuntime
import com.cucno.feature.notification.VietnameseBankNotificationParser
import com.cucno.feature.scan.BillPhotoReader
import com.cucno.feature.voice.SpeechReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("cucno_app_settings", Context.MODE_PRIVATE)

    private val recapState = mutableStateOf(prefs.getString("recap_seen", null))

    /** The last month whose picture has been looked at, as "2026-11"; it is offered only once. */
    var recapSeen: String?
        get() = recapState.value
        set(value) { recapState.value = value; prefs.edit().putString("recap_seen", value).apply() }

    private val spentState = mutableStateOf(prefs.getLong("spent_amount", 0).takeIf { it > 0 }?.let { Spent(it, prefs.getLong("spent_at", 0)) })

    /** The last payment nobody has said yet who it was for. */
    var spent: Spent?
        get() = spentState.value
        set(value) { spentState.value = value; prefs.edit().putLong("spent_amount", value?.amountVnd ?: 0).putLong("spent_at", value?.atMillis ?: 0).apply() }

    private val darkState = mutableStateOf(if (prefs.contains("dark")) prefs.getBoolean("dark", false) else null)

    /** Dark or light theme; null follows the phone. */
    var dark: Boolean?
        get() = darkState.value
        set(value) {
            darkState.value = value
            prefs.edit().apply { if (value == null) remove("dark") else putBoolean("dark", value) }.apply()
        }

    private val calmState = mutableStateOf(prefs.getBoolean("calm", false))

    /** "Bớt vô tri": the people on screen stand still. */
    var calm: Boolean
        get() = calmState.value
        set(value) { calmState.value = value; prefs.edit().putBoolean("calm", value).apply() }

    private val lookPrefs = context.getSharedPreferences("cucno_looks", Context.MODE_PRIVATE)

    /** Which food or animal each person is, by person id. */
    var looks by mutableStateOf(lookPrefs.all.mapNotNull { (id, look) -> (look as? Int)?.let { id to it } }.toMap())
        private set

    fun saveLooks(all: Map<String, Int>) {
        looks = all
        lookPrefs.edit().clear().apply { all.forEach { (id, look) -> putInt(id, look) } }.apply()
    }

    private val payPrefs = context.getSharedPreferences("cucno_pay_to", Context.MODE_PRIVATE)

    /** Where each person who pays for the group wants the money, by their name. */
    var payTos by mutableStateOf(payPrefs.all.mapNotNull { (payer, saved) ->
        val (bin, account, owner) = (saved as? String)?.split('|', limit = 3)?.takeIf { it.size == 3 } ?: return@mapNotNull null
        Banks.firstOrNull { it.bin == bin }?.let { payer to PayTo(it, account, owner) }
    }.toMap())
        private set

    fun payTo(payer: String): PayTo? = payTos.entries.firstOrNull { sameName(it.key, payer) }?.value

    fun savePayTo(payer: String, to: PayTo?) {
        payTos = payTos.filterKeys { !sameName(it, payer) } + listOfNotNull(to?.let { payer.trim() to it })
        payPrefs.edit().clear().apply { payTos.forEach { (name, p) -> putString(name, "${p.bank.bin}|${p.account}|${p.owner}") } }.apply()
    }

    private val listenHintState = mutableStateOf(prefs.getBoolean("listen_hint_seen", false))
    /** Whether the user has answered the offer to let the phone notice payments; it is made only once. */
    var listenHintSeen: Boolean
        get() = listenHintState.value
        set(value) { listenHintState.value = value; prefs.edit().putBoolean("listen_hint_seen", value).apply() }

    private val alertsState = mutableStateOf(prefs.getBoolean("alerts", false))
    /** False until the switch has been touched once, by the user or by [alerts] coming on with bank notifications. */
    val alertsChosen get() = prefs.contains("alerts")

    /** Tell the user when money comes in while the app is closed. */
    var alerts: Boolean
        get() = alertsState.value
        set(value) { alertsState.value = value; prefs.edit().putBoolean("alerts", value).apply() }
}

class AppGraph(
    val repository: LedgerRepository,
    val ledgerDao: LedgerDao,
    val allowlist: BankAllowlist,
    val bridge: NotificationIngestionBridge,
    val faceEngine: OpenCvFaceEngine,
    val enrollment: FaceEnrollmentManager,
    val settings: AppSettingsStore,
    val billReader: BillPhotoReader,
    val speech: SpeechReader,
    val updater: Updater
)

class CucNoApplication : Application() {
    lateinit var graph: AppGraph
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        val database = CucNoDatabase.create(this)
        val repository = LedgerRepositoryImpl(database, KeystoreTemplateCipher())
        val allowlist = BankAllowlist.fromContext(this, BankAllowlist.DEFAULT_BANKS + listOfNotNull(BankAllowlist.DEMO_BANK.takeIf { BuildConfig.DEBUG }))
        val bridge = NotificationIngestionBridge(allowlist, repository, VietnameseBankNotificationParser(),
            onSpent = { SpentAsk(this).ask(it) }, asked = getSharedPreferences("cucno_spent_seen", Context.MODE_PRIVATE))
        NotificationRuntime.allowlist = allowlist
        NotificationRuntime.bridge = bridge
        NotificationRuntime.refreshAndRebind(this)
        val faceEngine = OpenCvFaceEngine(this)
        graph = AppGraph(
            repository, database.ledgerDao(), allowlist, bridge, faceEngine,
            FaceEnrollmentManager(faceEngine, repository), AppSettingsStore(this),
            BillPhotoReader(this), SpeechReader(this), Updater(this)
        )
        appScope.launch { allowlist.enabledPackages.collect { NotificationRuntime.health.setEnabledPackages(it) } }
        appScope.launch { MoneyAlerts(this@CucNoApplication).follow(repository.observePendingNotificationDrafts()) { graph.settings.alerts } }
    }
}
