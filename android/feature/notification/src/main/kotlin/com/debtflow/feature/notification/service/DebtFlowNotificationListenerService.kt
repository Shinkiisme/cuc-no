package com.debtflow.feature.notification.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Stub NotificationListenerService for Stage 0 compilation.
 * Full allowlist gating, parsing, health tracking, and IO ingestion are implemented in Stage 1.
 */
class DebtFlowNotificationListenerService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        // Stage 1 implementation replaces this stub.
    }
}
