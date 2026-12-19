package com.debtflow.feature.notification.service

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

    override fun onListenerConnected() = NotificationRuntime.health.onConnected()

    override fun onListenerDisconnected() = NotificationRuntime.health.onDisconnected()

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
