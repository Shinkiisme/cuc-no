package com.cucno.feature.notification

import android.content.Context
import com.cucno.feature.notification.service.CucNoNotificationListenerService

/** Process-wide hooks the app sets at startup so the system-instantiated listener service can reach them. */
object NotificationRuntime {
    val health = ListenerHealthMonitor()

    @Volatile var allowlist: BankAllowlist? = null
    @Volatile var bridge: NotificationIngestionBridge? = null

    fun refreshAndRebind(context: Context, force: Boolean = false) {
        val granted = ListenerHealthMonitor.isNotificationListenerPermissionGranted(context)
        if (health.onPermissionChanged(granted, forceRebind = force)) {
            CucNoNotificationListenerService.requestRebind(context)
        }
    }
}
