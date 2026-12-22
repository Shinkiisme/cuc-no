package com.debtflow.feature.notification.service

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.debtflow.feature.notification.BankAllowlist
import com.debtflow.feature.notification.NotificationRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class DebtFlowNotificationListenerService : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        NotificationRuntime.health.onConnecting()
    }

    override fun onListenerConnected() {
        NotificationRuntime.health.onConnected()
        // Replay what is already in the shade; ingestion is idempotent per key, content and postTime.
        val active = try {
            activeNotifications
        } catch (_: RuntimeException) {
            null // access revoked
        }
        active?.forEach(::onNotificationPosted)
    }

    override fun onListenerDisconnected() {
        NotificationRuntime.health.onDisconnected()
        try {
            requestRebind(ComponentName(this, DebtFlowNotificationListenerService::class.java))
        } catch (_: RuntimeException) {
            // Access revoked: nothing to rebind.
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val n = sbn ?: return
        val allowlist = NotificationRuntime.allowlist ?: BankAllowlist.fromContext(this).also { NotificationRuntime.allowlist = it }
        // Allowlist check precedes any read of notification extras.
        if (!allowlist.isAllowed(n.packageName)) return
        val bridge = NotificationRuntime.bridge ?: return
        scope.launch {
            try {
                bridge.processStatusBarNotification(n)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Intentionally silent: exception messages could echo notification content.
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
