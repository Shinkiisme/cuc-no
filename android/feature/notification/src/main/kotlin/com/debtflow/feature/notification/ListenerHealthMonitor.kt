package com.debtflow.feature.notification

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.debtflow.core.domain.model.ListenerConnectionState
import com.debtflow.core.domain.model.ListenerHealthSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class ListenerHealthMonitor(private val clock: () -> Long = System::currentTimeMillis) {
    private val _snapshot = MutableStateFlow(ListenerHealthSnapshot(ListenerConnectionState.NOT_ENABLED))
    val snapshot: StateFlow<ListenerHealthSnapshot> = _snapshot.asStateFlow()

    /** Called by the UI with [isNotificationListenerPermissionGranted]. */
    fun onPermissionChanged(granted: Boolean) = _snapshot.update {
        when {
            !granted -> it.copy(state = ListenerConnectionState.NOT_ENABLED)
            it.state == ListenerConnectionState.NOT_ENABLED -> it.copy(state = ListenerConnectionState.CONNECTING)
            else -> it
        }
    }

    fun onConnecting() = _snapshot.update { it.copy(state = ListenerConnectionState.CONNECTING) }

    fun onConnected() = _snapshot.update {
        it.copy(ListenerConnectionState.CONNECTED, lastConnectedAtMillis = clock(), disconnectedSinceMillis = null)
    }

    fun onDisconnected() = _snapshot.update {
        it.copy(state = ListenerConnectionState.DISCONNECTED, disconnectedSinceMillis = clock())
    }

    fun setEnabledPackages(packages: Set<String>) = _snapshot.update { it.copy(enabledPackages = packages) }

    companion object {
        fun isNotificationListenerPermissionGranted(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
                ?: return false
            val pkg = context.packageName
            return flat.split(':').any { it.substringBefore('/') == pkg }
        }

        fun buildNotificationListenerSettingsIntent(): Intent =
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
