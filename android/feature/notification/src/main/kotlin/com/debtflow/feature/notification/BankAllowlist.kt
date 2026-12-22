package com.debtflow.feature.notification

import android.content.Context
import android.content.SharedPreferences
import com.debtflow.core.domain.model.BankAppConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Explicit opt-in set of banking apps whose notifications may be read. Persisted locally. */
class BankAllowlist(
    private val prefs: SharedPreferences,
    val banks: List<BankAppConfig> = DEFAULT_BANKS
) {
    private val _enabled = MutableStateFlow(load())
    val enabledPackages: StateFlow<Set<String>> = _enabled.asStateFlow()

    private fun load(): Set<String> =
        prefs.getStringSet(KEY_ENABLED, null)?.toSet()
            ?: banks.filter { it.enabledByDefault }.map { it.packageName }.toSet()

    private fun save(set: Set<String>) {
        prefs.edit().putStringSet(KEY_ENABLED, HashSet(set)).apply()
        _enabled.value = set
    }

    fun isAllowed(packageName: String?): Boolean = packageName != null && packageName in _enabled.value

    fun setEnabled(packageName: String, enabled: Boolean) {
        if (banks.none { it.packageName == packageName }) return
        save(if (enabled) _enabled.value + packageName else _enabled.value - packageName)
    }

    /** User-initiated "enable all supported apps". */
    fun enableAllDefaults() = save(banks.map { it.packageName }.toSet())

    fun clearAll() = save(emptySet())

    companion object {
        const val PREFS_NAME = "debtflow_bank_allowlist"
        private const val KEY_ENABLED = "enabled_packages"

        const val DEMO_BANK_PACKAGE = "com.debtflow.app"

        val DEFAULT_BANKS = listOf(
            BankAppConfig("com.VCB", "Vietcombank"),
            BankAppConfig("vn.com.techcombank.bb.app", "Techcombank"),
            BankAppConfig("com.mbmobile", "MB Bank"),
            BankAppConfig("com.vnpay.bidv", "BIDV"),
            BankAppConfig("mobile.acb.com.vn", "ACB"),
            BankAppConfig("com.vnpay.vpbankonline", "VPBank"),
            BankAppConfig("com.mservice.momotransfer", "MoMo"),
            BankAppConfig("com.vietinbank.ipay", "VietinBank"),
            BankAppConfig("com.vnpay.Agribank3g", "Agribank"),
            BankAppConfig("com.tpb.mb.gprsandroid", "TPBank"),
            BankAppConfig("com.vib.myvib2", "VIB"),
            BankAppConfig("src.com.sacombank", "Sacombank"),
            BankAppConfig("com.sacombank.ewallet", "Sacombank Pay"),
            BankAppConfig("xyz.be.cake", "Cake"),
            BankAppConfig("vn.com.vng.zalopay", "Zalopay"),
            BankAppConfig("vn.com.msb.smartBanking", "MSB mBank"),
            BankAppConfig("com.msb.digibank.retail", "MSB Digital Bank"),
            BankAppConfig("vn.shb.saha.mbanking", "SHB"),
            BankAppConfig("com.vnpay.hdbank", "HDBank"),
            BankAppConfig("vn.com.ocb.awe", "OCB"),
            BankAppConfig("vn.com.seabank.mb1", "SeABank"),
            BankAppConfig("com.vnpay.EximBankOmni", "Eximbank"),
            BankAppConfig("vn.com.lpbank.digibank", "LPBank"),
            BankAppConfig("ops.namabank.com.vn", "Nam A Bank"),
            BankAppConfig("vn.abbank.retail", "ABBank"),
            BankAppConfig("com.ncb.bank", "NCB"),
            BankAppConfig("com.pvcombank.retail", "PVcomBank"),
            BankAppConfig("com.vnpay.SCB", "SCB"),
            BankAppConfig("com.sunshine.ksbank", "KienlongBank"),
            BankAppConfig("pgbankApp.pgbank.com.vn", "PGBank"),
            BankAppConfig("io.lifestyle.plus", "Timo"),
            BankAppConfig("com.bplus.vtpay", "Viettel Money"),
            BankAppConfig("com.beeasy.toppay", "ShopeePay")
        )

        /** Posts the simulator's fake notifications; only for debug builds. */
        val DEMO_BANK = BankAppConfig(DEMO_BANK_PACKAGE, "Ngân hàng thử")

        fun fromContext(context: Context, banks: List<BankAppConfig> = DEFAULT_BANKS): BankAllowlist =
            BankAllowlist(context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE), banks)
    }
}
