package com.cucno.feature.notification

import android.content.SharedPreferences
import com.cucno.core.domain.model.*
import com.cucno.core.domain.repository.LedgerRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.lang.reflect.Proxy

private class FakePrefs : SharedPreferences {
    val map = mutableMapOf<String, Any?>()
    override fun getAll() = map.toMap()
    override fun getString(k: String, d: String?) = map[k] as String? ?: d
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(k: String, d: MutableSet<String>?) = (map[k] as Set<String>?)?.toMutableSet() ?: d
    override fun getInt(k: String, d: Int) = d
    override fun getLong(k: String, d: Long) = map[k] as Long? ?: d
    override fun getFloat(k: String, d: Float) = d
    override fun getBoolean(k: String, d: Boolean) = d
    override fun contains(k: String) = k in map
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        override fun putStringSet(k: String, v: MutableSet<String>?) = apply { map[k] = v?.toSet() }
        override fun putString(k: String, v: String?) = apply { map[k] = v }
        override fun putInt(k: String, v: Int) = apply { map[k] = v }
        override fun putLong(k: String, v: Long) = apply { map[k] = v }
        override fun putFloat(k: String, v: Float) = apply { map[k] = v }
        override fun putBoolean(k: String, v: Boolean) = apply { map[k] = v }
        override fun remove(k: String) = apply { map.remove(k) }
        override fun clear() = apply { map.clear() }
        override fun commit() = true
        override fun apply() {}
    }
}

/** Only ingestNotificationCredit is implemented; any other call fails the test. */
private class FakeLedger : LedgerRepository by (Proxy.newProxyInstance(
    LedgerRepository::class.java.classLoader, arrayOf(LedgerRepository::class.java)
) { _, m, _ -> error("unexpected ${m.name}") } as LedgerRepository) {
    val ingested = mutableListOf<ParsedBankCredit>()
    override suspend fun ingestNotificationCredit(credit: ParsedBankCredit): NotificationDraft {
        ingested += credit
        return NotificationDraft(
            "d${ingested.size}", credit.notificationKey, credit.bankPackage, credit.accountMask, credit.txnCode,
            credit.amountVnd, credit.senderName, credit.note, null, credit.receivedAtMillis, DedupStatus.UNIQUE, null, DraftStatus.PENDING
        )
    }
}

class ParserTest {
    private val parser = VietnameseBankNotificationParser()
    private val all = (BankAllowlist.DEFAULT_BANKS + BankAllowlist.DEMO_BANK).map { it.packageName }.toSet()

    private fun parse(pkg: String, text: String, title: String? = "Thông báo", big: String? = null, allowed: Set<String> = all) =
        parser.parse(pkg, title, text, big, "k1", 1000L, allowed)

    private fun credit(o: NotificationParseOutcome) = (o as NotificationParseOutcome.ParsedCredit).credit

    @Test fun unaccentedCodeIsNotPartOfTheNote() {
        val r = VietnameseBankNotificationParser().parsePasted("TK 0123456742 +70,000 VND from LE VAN A. ND: com. Ma GD Z70", 0)
        val credit = (r as NotificationParseOutcome.ParsedCredit).credit
        assertEquals("com", credit.note)
        assertEquals("Z70", credit.txnCode)
    }

    @Test fun noteBlankingDoesNotCorruptAmount() {
        assertEquals(150_000L, credit(parser.parsePasted("TK ••42 +150.000 VND. So du: 2.000.000 VND. ND: 1", 0)).amountVnd)
        assertEquals(50_000L, credit(parser.parsePasted("TK ••42 +50.000 VND. ND: 50.000", 0)).amountVnd)
    }

    @Test fun debitsAndCreditMarkersDoNotFlipSigns() {
        assertTrue(parse("com.VCB", "Thanh toán 200.000 VND tại Highlands Coffee. Số dư: 1.500.000 VND", title = "Xác nhận giao dịch") is NotificationParseOutcome.IgnoredDebit)
        assertTrue(parser.parsePasted("Chuyển tiền 500.000 VND đến TK nhận 1903123456", 0) is NotificationParseOutcome.IgnoredDebit)
        assertTrue(parse("com.vnpay.vpbankonline", "TK ••42 thanh toán 150.000 VND tại G+ Coffee. Hotline +841900545415") is NotificationParseOutcome.IgnoredDebit)
        assertEquals(200_000L, credit(parser.parsePasted("TK thẻ ghi nợ ••42 +200.000 VND. Số dư: 1.500.000 VND", 0)).amountVnd)
    }

    @Test fun shortCodeSurvivesWhateverTheBankGluesAroundIt() {
        listOf(
            "TK 0123xxx456|GD: +50,000VND|ND: CN7K2P-FT26339012345678|SD: 1,000,000VND",
            "TK 215xx888 +50,000 VND. ND: REM Tfr Ac:0071000123 O@L_020097_HA.CN7K2P.CT DEN",
            "SD TK 0071xxxx123 +50,000VND. SD 8,000,000VND. Ref MBVCB.123456.LAN tra com.CN7K2P.CT tu 0123456789 NGUYEN THI LAN toi 0071 LE B",
            "Số dư TK VCB 0011001234567 +50,000 VND. Ref 0200970405ab12.IBFT-CN7K2P-GD 123456",
            "TK ••42 +50,000 VND\nLE VAN A chuyen tien-CN7K2P",
            "Tài khoản ••42 nhận 50.000 VND. Nội dung: " + "x".repeat(100) + ".CN7K2P"
        ).forEach {
            val note = credit(parse("com.VCB", it)).note
            assertTrue("$it -> $note", note.orEmpty().contains("CN7K2P"))
        }
    }

    @Test fun balanceTrapFromSpec() {
        val c = credit(parse("com.cucno.app", "x", big = "Tài khoản ••42 nhận 50.000 VND\nLê Văn Thanh · Tiền cơm\nSố dư 1.250.000 VND · Mã GD A81"))
        assertEquals(50_000L, c.amountVnd)
        assertEquals("••42", c.accountMask)
        assertEquals("A81", c.txnCode)
        assertEquals("Lê Văn Thanh", c.senderName)
        assertEquals("Tiền cơm", c.note)
        assertEquals("k1", c.notificationKey)
        assertEquals(1000L, c.receivedAtMillis)
    }

    @Test fun balanceBeforeCredit() {
        assertEquals(50_000L, credit(parse("com.mbmobile", "Số dư: 1.250.000 VND. TK 0123456742 nhận 50.000 VND")).amountVnd)
        assertEquals(50_000L, credit(parse("com.mbmobile", "SD 1,250,000d | nhận +50,000d")).amountVnd)
        assertEquals(50_000L, credit(parse("com.mbmobile", "Nhận 50000 VNĐ. Balance: 9.999.999 VND")).amountVnd)
    }

    @Test fun eightBankFormats() {
        val cases = mapOf(
            "com.VCB" to "Vietcombank: TK 0011001234 GD: +50.000 VND 12/05 ND: Tien com. SD 1.250.000 VND",
            "vn.com.techcombank.bb.app" to "Ghi có 50.000 VND vào TK 1903****42. Số dư khả dụng 1.250.000 VND",
            "com.mbmobile" to "TK 0987654342 +50,000đ. Mã GD: FT123 ND: Com trua. SD cuối 1.250.000đ",
            "com.vnpay.bidv" to "BIDV: Tài khoản ••42 tăng 50.000d. So du 1.250.000d",
            "mobile.acb.com.vn" to "ACB: TK 8899**42 ghi có +50.000 VND. Số dư 1.250.000 VND",
            "com.vnpay.vpbankonline" to "VPBank Biến động số dư: +50.000 VNĐ lúc 10:00. Số dư 1.250.000 VNĐ",
            "com.mservice.momotransfer" to "Bạn đã nhận 50.000đ từ Lê Văn Thanh. Số dư ví 1.250.000đ",
            "com.cucno.app" to "Tài khoản ••42 nhận 50000 VND. Balance 1.250.000 VND"
        )
        assertEquals(8, cases.size)
        for ((pkg, text) in cases) {
            val o = parse(pkg, text)
            assertTrue("$pkg -> $o", o is NotificationParseOutcome.ParsedCredit)
            assertEquals(pkg, 50_000L, credit(o).amountVnd)
            assertEquals(pkg, credit(o).bankPackage, pkg)
        }
        assertEquals("FT123", credit(parse("com.mbmobile", cases.getValue("com.mbmobile"))).txnCode)
        assertEquals("Lê Văn Thanh", credit(parse("com.mservice.momotransfer", cases.getValue("com.mservice.momotransfer"))).senderName)
    }

    @Test fun prefersBigTextOverTruncatedText() {
        assertEquals(75_000L, credit(parse("com.cucno.app", "Tài khoản ••42 nhận 7…", big = "Tài khoản ••42 nhận 75.000 VND")).amountVnd)
    }

    @Test fun rejectsDebits() {
        listOf("TK ••42 -120.000 VND", "Biến động: -120.000 VND", "TK trừ 120.000 VND", "Thanh toán 120.000 VND tại Shop", "Rút tiền 500.000 VND tại ATM", "Mua hàng 120.000 VND", "Chuyển tiền 120.000 VND tới A")
            .forEach { assertTrue(it, parse("com.VCB", it) is NotificationParseOutcome.IgnoredDebit) }
    }

    @Test fun outgoingMoneyIsNeverACredit() {
        listOf(
            "Chuyển tiền thành công 120.000đ. Người nhận: NGUYEN VAN A",
            "Thanh toán thành công. Tổng cộng 120.000 VND",
            "Quý khách đã chuyển 500.000 VND đến người nhận B",
            "Chuyen tien thanh cong 120.000d. Nguoi nhan: NGUYEN VAN A",
            "Thanh toan thanh cong. Tong cong 120.000 VND",
            "Quy khach da chuyen 500.000 VND den nguoi nhan B"
        ).forEach { text ->
            all.forEach { pkg -> assertFalse("$pkg $text", parse(pkg, text) is NotificationParseOutcome.ParsedCredit) }
        }
    }

    @Test fun balanceIsNeverTheCredit() {
        listOf(
            "Số dư TK 0123456742: 1.250.000 VND. Nhận 50.000 VND",
            "So du TK 0123456742: 1.250.000 VND. Nhan 50.000 VND",
            "GD: +50,000 luc 10:00. Số dư hiện tại 1.250.000 VND",
            "GD: +50,000 luc 10:00. So du hien tai 1.250.000 VND"
        ).forEach { assertEquals(it, 50_000L, credit(parse("com.VCB", it)).amountVnd) }
        listOf(
            "Nhận 50,000. Số dư của quý khách là 1.250.000 VND",
            "Nhan 50,000. So du cua quy khach la 1.250.000 VND",
            "Còn lại 1.250.000 VND. Nhận 50.000 VND",
            "Con lai 1.250.000 VND. Nhan 50.000 VND"
        ).forEach { assertTrue(it, parse("com.VCB", it) is NotificationParseOutcome.IgnoredMaskedOrUnknown) }
    }

    @Test fun pastedCredit() {
        val c = credit(parser.parsePasted("TK ••42 +50,000 VND từ Le Van Thanh. ND: Tien com. Mã GD: A81", 2000L))
        assertEquals(50_000L, c.amountVnd)
        assertEquals("Le Van Thanh", c.senderName)
        assertEquals("Tien com", c.note)
        assertEquals("A81", c.txnCode)
        assertEquals("", c.bankPackage)
        assertEquals("", c.notificationKey)
        assertEquals(2000L, c.receivedAtMillis)
    }

    @Test fun pastedDebitAndBalance() {
        assertTrue(parser.parsePasted("TK ••42 -120.000 VND", 1L) is NotificationParseOutcome.IgnoredDebit)
        assertEquals(50_000L, credit(parser.parsePasted("Nhận 50.000 VND. Số dư 1.250.000 VND", 1L)).amountVnd)
        assertTrue(parser.parsePasted("Số dư 1.250.000 VND", 1L) is NotificationParseOutcome.IgnoredMaskedOrUnknown)
    }

    @Test fun rejectsOtpAndPromo() {
        listOf("Mã OTP xác thực giao dịch là 123456", "Mã xác thực 50.000 VND", "Your verification code 482913", "Mã bảo mật của bạn",
            "Ưu đãi hoàn tiền lên đến 50.000 VND", "Voucher giảm giá 50.000 VND", "Thông báo tổng hợp: nhận 50.000 VND", "Khuyến mãi nhận 50.000 VND")
            .forEach { assertTrue(it, parse("com.VCB", it) is NotificationParseOutcome.IgnoredOtpOrPromo) }
    }

    @Test fun rejectsMaskedAndUnknown() {
        listOf("Nội dung bị ẩn", "Hidden content", "***", "   ", "", "Bạn có giao dịch mới", "nhận 99999999999999999999 VND", "nhận 0 VND")
            .forEach { assertTrue(it, parse("com.VCB", it) is NotificationParseOutcome.IgnoredMaskedOrUnknown) }
        assertTrue(parse("com.VCB", "", big = null) is NotificationParseOutcome.IgnoredMaskedOrUnknown)
    }

    @Test fun rejectsUnallowedPackageWithoutInspectingText() {
        val o = parse("com.VCB", "nhận 50.000 VND", allowed = setOf("com.mbmobile"))
        assertEquals(NotificationParseOutcome.IgnoredUnallowedPackage, o)
        assertEquals(NotificationParseOutcome.IgnoredUnallowedPackage, parse("evil.app", "nhận 50.000 VND"))
    }

    /** Typical message shapes, written by hand: not yet compared with real messages from these banks. */
    @Test fun otherBanksUseTheSharedRules() {
        for ((bank, text) in listOf(
            "com.vietinbank.ipay" to "Thời gian: 22/12/2026 10:20\nTài khoản: 108812345678\nGiao dịch: +50,000VND\nSố dư hiện tại: 1,250,000VND\nNội dung: LE VAN THANH chuyen tien",
            "com.vnpay.Agribank3g" to "Agribank: 10h20 22/12 TK 1234205012345: +50,000VND (LE VAN THANH chuyen tien). SD: 1,250,000VND.",
            "com.tpb.mb.gprsandroid" to "(TPBank): 22/12/26;10:20\nTK: xxxx1234567\nPS:+50.000VND\nSD KHA DUNG: 1.250.000VND\nND: LE VAN THANH chuyen tien",
            "com.vib.myvib2" to "TK 012345678 tăng 50,000 VND. Số dư: 1,250,000 VND. ND: tien com",
            "vn.com.vng.zalopay" to "Bạn đã nhận 50.000đ từ Lê Văn Thanh. Số dư ví: 1.250.000đ"
        )) {
            assertEquals(bank, 50_000L, (parse(bank, text) as NotificationParseOutcome.ParsedCredit).credit.amountVnd)
            assertTrue(bank, parse(bank, text.replace("+", "-").replace("tăng", "trừ").replace("đã nhận", "đã thanh toán")) !is NotificationParseOutcome.ParsedCredit)
        }
    }
}

class BankAllowlistTest {
    @Test fun optInDefaultAndPersistence() {
        val prefs = FakePrefs()
        val a = BankAllowlist(prefs)
        assertTrue(a.banks.none { it.packageName == BankAllowlist.DEMO_BANK_PACKAGE })
        assertTrue(a.banks.none { it.enabledByDefault })
        assertTrue(a.enabledPackages.value.isEmpty())
        assertFalse(a.isAllowed("com.VCB"))
        a.setEnabled("com.VCB", true)
        a.setEnabled("not.a.bank", true)
        assertTrue(a.isAllowed("com.VCB"))
        assertFalse(a.isAllowed("not.a.bank"))
        assertTrue(BankAllowlist(prefs).isAllowed("com.VCB")) // reloaded from prefs
        a.setEnabled("com.VCB", false)
        assertFalse(BankAllowlist(prefs).isAllowed("com.VCB"))
        a.enableAllDefaults()
        assertEquals(a.banks.size, BankAllowlist(prefs).enabledPackages.value.size)
        a.clearAll()
        assertTrue(BankAllowlist(prefs).enabledPackages.value.isEmpty())
    }
}

class ListenerHealthMonitorTest {
    @Test fun transitions() {
        var now = 100L
        val m = ListenerHealthMonitor { now }
        assertEquals(ListenerConnectionState.NOT_ENABLED, m.snapshot.value.state)
        m.onPermissionChanged(true)
        assertEquals(ListenerConnectionState.CONNECTING, m.snapshot.value.state)
        now = 200; m.onConnected()
        assertEquals(ListenerConnectionState.CONNECTED, m.snapshot.value.state)
        assertEquals(200L, m.snapshot.value.lastConnectedAtMillis)
        now = 300; m.onDisconnected()
        with(m.snapshot.value) {
            assertEquals(ListenerConnectionState.DISCONNECTED, state)
            assertEquals(300L, disconnectedSinceMillis)
            assertEquals(200L, lastConnectedAtMillis)
        }
        m.onConnected()
        assertNull(m.snapshot.value.disconnectedSinceMillis)
        m.onPermissionChanged(false)
        assertEquals(ListenerConnectionState.NOT_ENABLED, m.snapshot.value.state)
    }

    @Test fun rebindThrottling() {
        var now = 100L
        val m = ListenerHealthMonitor { now }
        assertTrue(m.onPermissionChanged(true))
        assertEquals(ListenerConnectionState.CONNECTING, m.snapshot.value.state)
        now = 500L
        assertFalse(m.onPermissionChanged(true))
        assertTrue(m.onPermissionChanged(true, forceRebind = true))
        now = 3_600L
        assertTrue(m.onPermissionChanged(true))
        m.onConnected()
        assertFalse(m.onPermissionChanged(true))
        m.onDisconnected()
        assertTrue(m.onPermissionChanged(true))
        assertFalse(m.onPermissionChanged(false))
        assertEquals(ListenerConnectionState.NOT_ENABLED, m.snapshot.value.state)
    }
}

class SpentTest {
    private val parser = VietnameseBankNotificationParser()
    private fun debit(text: String) = (parser.parsePasted(text, 0) as NotificationParseOutcome.IgnoredDebit).amountVnd

    @Test fun readsWhatLeftTheAccount() {
        // From bank-notifications.txt.
        assertEquals(120_000L, debit("Số dư TK VCB 0011001234567 -120,000 VND lúc 12-12-2026 09:15:02. Số dư 1,130,000 VND. Ref MBVCB.1.TRAN THI B chuyen tien"))
        assertEquals(200_000L, debit("Tài khoản: 19031234567890 Số tiền GD: -200,000 Số dư: 3,250,000 Nội dung GD: nhan tien ho"))
        assertEquals(100_000L, debit("TK 09xxx789|GD: -100,000VND 20/12/26 19:05|SD: 1,100,000VND|ND: nhan tien com"))
        assertEquals(89_000L, debit("Thanh toán thành công 89.000đ cho Highlands Coffee. Số dư ví: 100.000đ"))
    }

    @Test fun saysNothingWhenTheAmountIsUnclear() {
        assertNull(debit("Thanh toán 600.000đ, phí 1.100đ"))
        assertNull(debit("TK ••42 ghi nợ 500,000 VND. SD TK còn đến nay là 2,000,000 VND"))
        assertNull(debit("Rút tiền ATM. TK ••42 -500,000 VND"))
        assertNull(debit("TK ••42 -500,000 VND. ND: RUT TIEN"))
    }
}

class SpentBridgeTest {
    private val allowlist = BankAllowlist(FakePrefs(), listOf(BankAllowlist.DEMO_BANK)).also { it.setEnabled("com.cucno.app", true) }
    private val prefs = FakePrefs()
    private val asked = mutableListOf<Spent>()
    private var clock = 10_000_000_000L

    private fun bridge() = NotificationIngestionBridge(allowlist, FakeLedger(), dispatcher = Dispatchers.Unconfined,
        onSpent = { asked += it }, asked = prefs, now = { clock })

    private suspend fun NotificationIngestionBridge.post(text: String, at: Long = clock, key: String = "k") =
        processNotification("com.cucno.app", key, at) { RawNotificationFields("Thông báo", text, null) }

    @Test fun asksOncePerPayment() = runTest {
        val at = clock
        bridge().post("TK ••42 -600,000 VND", at)
        bridge().post("TK ••42 -600,000 VND", at) // replayed after a restart
        clock += 60_000
        bridge().post("Thanh toán thành công 600.000đ cho quán", key = "wallet")
        assertEquals(listOf(Spent(600_000, at)), asked)
        clock += 10 * 60_000
        bridge().post("TK ••42 -600,000 VND")
        bridge().post("TK ••42 -600,000 VND", at) // the first one again, after the second
        assertEquals(2, asked.size)
    }

    @Test fun leavesSmallOldAndWithdrawnMoneyAlone() = runTest {
        bridge().post("TK ••42 -99,000 VND")
        bridge().post("TK ••42 -600,000 VND", clock - 31 * 60_000)
        bridge().post("Rút tiền ATM. TK ••42 -500,000 VND")
        assertTrue(asked.isEmpty())
    }
}

class IngestionBridgeTest {
    private val ledger = FakeLedger()
    private val allowlist = BankAllowlist(FakePrefs(), listOf(BankAllowlist.DEMO_BANK)).also { it.setEnabled("com.cucno.app", true) }
    private val bridge = NotificationIngestionBridge(allowlist, ledger, dispatcher = Dispatchers.Unconfined)

    @Test fun unallowedPackageNeverReadsExtras() = runTest {
        var read = false
        val r = bridge.processNotification("com.VCB", "k", 1L) { read = true; RawNotificationFields("t", "nhận 50.000 VND", null) }
        assertFalse(read)
        assertEquals(NotificationParseOutcome.IgnoredUnallowedPackage, r.outcome)
        assertTrue(ledger.ingested.isEmpty())
    }

    @Test fun simulatorScenario() = runTest {
        val results = NotificationSimulator.runAll(bridge, 5000L)
        val sc = NotificationSimulator.scenario()
        sc.zip(results).forEach { (n, r) ->
            val ok = when (n.expect) {
                NotificationSimulator.Expect.CREDIT -> r.outcome is NotificationParseOutcome.ParsedCredit && r.draft != null
                NotificationSimulator.Expect.DEBIT -> r.outcome is NotificationParseOutcome.IgnoredDebit
                NotificationSimulator.Expect.OTP_OR_PROMO -> r.outcome is NotificationParseOutcome.IgnoredOtpOrPromo
                NotificationSimulator.Expect.MASKED -> r.outcome is NotificationParseOutcome.IgnoredMaskedOrUnknown
            }
            assertTrue("${n.label}: ${r.outcome}", ok)
        }
        assertEquals(listOf(75_000L, 75_000L, 30_000L, 50_000L, 50_000L, 50_000L), ledger.ingested.map { it.amountVnd })
        assertEquals(listOf("A75", "A75", "V30", "A81", "A81", "A82"), ledger.ingested.map { it.txnCode })
        assertEquals("Com va tra sua", ledger.ingested[0].note)
    }
}
