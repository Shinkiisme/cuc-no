package com.cucno.app

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import com.cucno.feature.notification.service.CucNoNotificationListenerService

/** Snapshot of every permission and special access the app uses. */
data class PermissionSnapshot(
    val notifications: Boolean,
    val camera: Boolean,
    val microphone: Boolean,
    val installUnknown: Boolean,
    val hasCamera: Boolean,
    val hasMicrophone: Boolean
)

fun readPermissions(context: Context): PermissionSnapshot {
    val pm = context.packageManager
    return PermissionSnapshot(
        notifications = NotificationManagerCompat.from(context).areNotificationsEnabled(),
        camera = context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        microphone = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
        installUnknown = pm.canRequestPackageInstalls(),
        hasCamera = pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY),
        hasMicrophone = pm.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
    )
}

private const val PERM_PREFS = "cucno_perm_asked"

fun markPermissionAsked(context: Context, permission: String) {
    context.getSharedPreferences(PERM_PREFS, Context.MODE_PRIVATE).edit().putBoolean(permission, true).apply()
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * True when the system permission dialog can still appear: either never asked yet,
 * or Android says a rationale should be shown. False when already granted or permanently denied.
 */
fun canAskPermission(context: Context, permission: String): Boolean {
    if (context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) return false
    val asked = context.getSharedPreferences(PERM_PREFS, Context.MODE_PRIVATE).getBoolean(permission, false)
    if (!asked) return true
    val activity = context.findActivity() ?: return false
    return ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
}

inline fun safeLaunch(onUnavailable: () -> Unit = {}, block: () -> Unit) {
    try {
        block()
    } catch (_: ActivityNotFoundException) {
        onUnavailable()
    } catch (_: SecurityException) {
        onUnavailable()
    }
}

private fun Intent.forContext(context: Context): Intent =
    if (context is Activity) this else addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

private fun startAny(context: Context, vararg intents: Intent): Boolean {
    for (intent in intents) {
        try {
            context.startActivity(intent.forContext(context))
            return true
        } catch (_: ActivityNotFoundException) {
        } catch (_: SecurityException) {
        }
    }
    return false
}

fun openAppSettings(context: Context): Boolean = startAny(
    context,
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
)

fun openNotificationSettings(context: Context): Boolean = startAny(
    context,
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
)

fun openNotificationListenerSettings(context: Context): Boolean {
    val component = ComponentName(context.applicationContext, CucNoNotificationListenerService::class.java).flattenToString()
    val candidates = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            add(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component))
        }
        add(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }
    return startAny(context, *candidates.toTypedArray())
}

fun openInstallUnknownAppsSettings(context: Context): Boolean = startAny(
    context,
    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", context.packageName, null)),
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
)
