package com.debtflow.app

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.debtflow.core.data.DebtFlowDatabase
import com.debtflow.core.data.KeystoreTemplateCipher
import com.debtflow.core.data.LedgerDao
import com.debtflow.core.data.LedgerRepositoryImpl
import com.debtflow.core.domain.model.Banks
import com.debtflow.core.domain.model.PayTo
import com.debtflow.core.domain.model.sameName
import com.debtflow.core.domain.repository.LedgerRepository
import com.debtflow.feature.face.FaceEnrollmentManager
import com.debtflow.feature.face.OpenCvFaceEngine
import com.debtflow.feature.notification.BankAllowlist
import com.debtflow.feature.notification.NotificationIngestionBridge
import com.debtflow.feature.notification.NotificationRuntime
import com.debtflow.feature.notification.VietnameseBankNotificationParser
import com.debtflow.feature.scan.BillPhotoReader
import com.debtflow.feature.voice.SpeechReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("debtflow_app_settings", Context.MODE_PRIVATE)

    /** Who paid last time; almost always the phone's owner, so it prefills the next order. */
    var payerName: String
        get() = prefs.getString("payer_name", "").orEmpty()
        set(value) = prefs.edit().putString("payer_name", value).apply()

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

    private val lookPrefs = context.getSharedPreferences("debtflow_looks", Context.MODE_PRIVATE)

    /** Which food or animal each person is, by person id. */
    var looks by mutableStateOf(lookPrefs.all.mapNotNull { (id, look) -> (look as? Int)?.let { id to it } }.toMap())
        private set

    fun saveLooks(all: Map<String, Int>) {
        looks = all
        lookPrefs.edit().clear().apply { all.forEach { (id, look) -> putInt(id, look) } }.apply()
    }

    private val payPrefs = context.getSharedPreferences("debtflow_pay_to", Context.MODE_PRIVATE)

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

    private val alertsState = mutableStateOf(prefs.getBoolean("alerts", false))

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
    val speech: SpeechReader
)

class DebtFlowApplication : Application() {
    lateinit var graph: AppGraph
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        val database = DebtFlowDatabase.create(this)
        val repository = LedgerRepositoryImpl(database, KeystoreTemplateCipher())
        val allowlist = BankAllowlist.fromContext(this, BankAllowlist.DEFAULT_BANKS + listOfNotNull(BankAllowlist.DEMO_BANK.takeIf { BuildConfig.DEBUG }))
        val bridge = NotificationIngestionBridge(allowlist, repository, VietnameseBankNotificationParser())
        NotificationRuntime.allowlist = allowlist
        NotificationRuntime.bridge = bridge
        val faceEngine = OpenCvFaceEngine(this)
        graph = AppGraph(
            repository, database.ledgerDao(), allowlist, bridge, faceEngine,
            FaceEnrollmentManager(faceEngine, repository), AppSettingsStore(this),
            BillPhotoReader(this), SpeechReader(this)
        )
        appScope.launch { allowlist.enabledPackages.collect { NotificationRuntime.health.setEnabledPackages(it) } }
        appScope.launch { MoneyAlerts(this@DebtFlowApplication).follow(repository.observePendingNotificationDrafts()) { graph.settings.alerts } }
    }
}
