package com.debtflow.feature.notification

/** Process-wide hooks the app sets at startup so the system-instantiated listener service can reach them. */
object NotificationRuntime {
    val health = ListenerHealthMonitor()

    @Volatile var allowlist: BankAllowlist? = null
    @Volatile var bridge: NotificationIngestionBridge? = null
}
