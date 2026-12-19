package com.debtflow.app

import android.app.Application
import android.content.Context
import com.debtflow.core.data.DebtFlowDatabase
import com.debtflow.core.data.KeystoreTemplateCipher
import com.debtflow.core.data.LedgerDao
import com.debtflow.core.data.LedgerRepositoryImpl
import com.debtflow.core.domain.repository.LedgerRepository
import com.debtflow.feature.face.FaceEnrollmentManager
import com.debtflow.feature.face.OpenCvFaceEngine
import com.debtflow.feature.notification.BankAllowlist
import com.debtflow.feature.notification.NotificationIngestionBridge
import com.debtflow.feature.notification.NotificationRuntime
import com.debtflow.feature.notification.VietnameseBankNotificationParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Local-only preferences. The LLM helper is OFF by default and never receives notifications or photos. */
class AppSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("debtflow_app_settings", Context.MODE_PRIVATE)

    var llmEnabled: Boolean
        get() = prefs.getBoolean("llm_enabled", false)
        set(value) = prefs.edit().putBoolean("llm_enabled", value).apply()
    var llmBaseUrl: String
        get() = prefs.getString("llm_base_url", "").orEmpty()
        set(value) = prefs.edit().putString("llm_base_url", value.trim()).apply()
    var llmToken: String
        get() = prefs.getString("llm_token", "").orEmpty()
        set(value) = prefs.edit().putString("llm_token", value.trim()).apply()
    var demoSeeded: Boolean
        get() = prefs.getBoolean("demo_seeded", false)
        set(value) = prefs.edit().putBoolean("demo_seeded", value).apply()
}

class AppGraph(
    val repository: LedgerRepository,
    val ledgerDao: LedgerDao,
    val allowlist: BankAllowlist,
    val bridge: NotificationIngestionBridge,
    val faceEngine: OpenCvFaceEngine,
    val enrollment: FaceEnrollmentManager,
    val settings: AppSettingsStore
)

class DebtFlowApplication : Application() {
    lateinit var graph: AppGraph
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        val database = DebtFlowDatabase.create(this)
        val repository = LedgerRepositoryImpl(database, KeystoreTemplateCipher())
        val allowlist = BankAllowlist.fromContext(this)
        val bridge = NotificationIngestionBridge(allowlist, repository, VietnameseBankNotificationParser())
        NotificationRuntime.allowlist = allowlist
        NotificationRuntime.bridge = bridge
        val faceEngine = OpenCvFaceEngine(this)
        graph = AppGraph(
            repository, database.ledgerDao(), allowlist, bridge, faceEngine,
            FaceEnrollmentManager(faceEngine, repository), AppSettingsStore(this)
        )
        appScope.launch { allowlist.enabledPackages.collect { NotificationRuntime.health.setEnabledPackages(it) } }
    }
}
