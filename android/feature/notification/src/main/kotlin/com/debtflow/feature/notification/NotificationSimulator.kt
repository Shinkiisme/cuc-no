package com.debtflow.feature.notification

/** Synthetic (fake-data) Vietnamese bank notifications from the demo script, posted as the Demo Bank app. */
object NotificationSimulator {
    enum class Expect { CREDIT, DEBIT, OTP_OR_PROMO, MASKED }

    data class SimulatedNotification(
        val label: String,
        val key: String,
        val title: String,
        val bigText: String,
        val expect: Expect,
        val packageName: String = BankAllowlist.DEMO_BANK_PACKAGE
    )

    private const val TITLE = "DebtFlow Demo Bank"

    private fun credit(amount: String, who: String, note: String, code: String, balance: String = "2.480.000") =
        "Tài khoản ••42 nhận $amount VND\n$who · $note\nSố dư $balance VND · Mã GD $code"

    fun scenario(): List<SimulatedNotification> = listOf(
        SimulatedNotification("Minh gộp 75k", "sim-a75", TITLE, credit("75.000", "Nguyễn Văn Minh", "Com va tra sua", "A75"), Expect.CREDIT),
        SimulatedNotification("Minh cập nhật A75 (trùng)", "sim-a75-upd", TITLE, credit("75.000", "Nguyễn Văn Minh", "Com va tra sua", "A75", "2.555.000"), Expect.CREDIT),
        SimulatedNotification("Vy trả một phần 30k", "sim-v30", TITLE, credit("30.000", "Trần Thị Vy", "Com trua", "V30", "2.585.000"), Expect.CREDIT),
        SimulatedNotification("Thanh 50k (bẫy số dư)", "sim-a81", TITLE, credit("50.000", "Lê Văn Thanh", "Tiền cơm", "A81", "1.250.000"), Expect.CREDIT),
        SimulatedNotification("Thanh cập nhật A81 (trùng)", "sim-a81-upd", TITLE, credit("50.000", "Lê Văn Thanh", "Tiền cơm", "A81", "1.250.000"), Expect.CREDIT),
        SimulatedNotification("Thanh 50k mã khác A82", "sim-a82", TITLE, credit("50.000", "Lê Văn Thanh", "Tiền cơm", "A82", "1.300.000"), Expect.CREDIT),
        SimulatedNotification("Bẫy ghi nợ", "sim-debit", TITLE, "Tài khoản ••42 -120.000 VND\nThanh toán hóa đơn\nSố dư 1.130.000 VND · Mã GD D12", Expect.DEBIT),
        SimulatedNotification("Bẫy OTP", "sim-otp", TITLE, "Mã OTP xác thực giao dịch là 123456", Expect.OTP_OR_PROMO),
        SimulatedNotification("Bẫy khuyến mãi", "sim-promo", TITLE, "Ưu đãi hoàn tiền lên đến 50.000 VND", Expect.OTP_OR_PROMO),
        SimulatedNotification("Bẫy nội dung bị ẩn", "sim-hidden", TITLE, "Nội dung bị ẩn", Expect.MASKED)
    )

    suspend fun runAll(bridge: NotificationIngestionBridge, now: Long = System.currentTimeMillis()): List<IngestionResult> =
        scenario().mapIndexed { i, n ->
            bridge.processNotification(n.packageName, n.key, now + i) { RawNotificationFields(n.title, null, n.bigText) }
        }
}
