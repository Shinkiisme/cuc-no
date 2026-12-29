package com.cucno.feature.notification

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import com.cucno.core.domain.model.ListenerConnectionState
import com.cucno.core.domain.model.ListenerHealthSnapshot
import com.cucno.feature.notification.service.CucNoNotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet

class ListenerHealthMonitor(private val clock: () -> Long = System::currentTimeMillis) {
    private val _snapshot = MutableStateFlow(ListenerHealthSnapshot(ListenerConnectionState.NOT_ENABLED))
    val snapshot: StateFlow<ListenerHealthSnapshot> = _snapshot.asStateFlow()

    @Volatile private var lastRebindAtMillis: Long = Long.MIN_VALUE

    /**
     * Called with [isNotificationListenerPermissionGranted].
     * Returns true when permission is granted, the listener is not connected, and a rebind should be requested.
     */
    fun onPermissionChanged(granted: Boolean, forceRebind: Boolean = false): Boolean {
        val state = _snapshot.updateAndGet {
            when {
                !granted -> it.copy(state = ListenerConnectionState.NOT_ENABLED)
                it.state == ListenerConnectionState.NOT_ENABLED -> it.copy(state = ListenerConnectionState.CONNECTING)
                else -> it
            }
        }.state
        if (!granted || state == ListenerConnectionState.CONNECTED) return false
        val now = clock()
        if (!forceRebind && lastRebindAtMillis != Long.MIN_VALUE && now - lastRebindAtMillis < REBIND_COOLDOWN_MS) return false
        lastRebindAtMillis = now
        return true
    }

    fun onConnecting() = _snapshot.update { it.copy(state = ListenerConnectionState.CONNECTING) }

    fun onConnected() {
        lastRebindAtMillis = Long.MIN_VALUE
        _snapshot.update {
            it.copy(ListenerConnectionState.CONNECTED, lastConnectedAtMillis = clock(), disconnectedSinceMillis = null)
        }
    }

    fun onDisconnected() = _snapshot.update {
        it.copy(state = ListenerConnectionState.DISCONNECTED, disconnectedSinceMillis = clock())
    }

    fun setEnabledPackages(packages: Set<String>) = _snapshot.update { it.copy(enabledPackages = packages) }

    companion object {
        const val REBIND_COOLDOWN_MS = 3_000L

        fun isNotificationListenerPermissionGranted(context: Context): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                val manager = context.getSystemService(NotificationManager::class.java)
                if (manager != null) {
                    return manager.isNotificationListenerAccessGranted(
                        ComponentName(context.applicationContext, CucNoNotificationListenerService::class.java)
                    )
                }
            }
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
                ?: return false
            val pkg = context.packageName
            return flat.split(':').any { it.substringBefore('/') == pkg }
        }

        fun buildNotificationListenerSettingsIntent(): Intent =
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
