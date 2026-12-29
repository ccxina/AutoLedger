package com.autoledger.app.util

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.autoledger.app.service.AutoBookkeepingAccessibilityService
import com.autoledger.app.service.PaymentNotificationListenerService

data class PermissionHealth(
    val accessibilityEnabled: Boolean,
    val accessibilityLive: Boolean,
    val notificationListenerEnabled: Boolean,
    val notificationListenerLive: Boolean,
    val postNotificationsGranted: Boolean,
    val ignoringBatteryOptimizations: Boolean,
) {
    val coreReady: Boolean
        get() = accessibilityEnabled && notificationListenerEnabled && postNotificationsGranted
}

object PermissionHelper {

    fun checkHealth(context: Context): PermissionHealth {
        val accessibilitySetting = isAccessibilityServiceEnabled(context)
        val notifListener = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        val postNotif = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        val pm = context.getSystemService(PowerManager::class.java)
        val batteryIgnored = pm?.isIgnoringBatteryOptimizations(context.packageName) == true

        return PermissionHealth(
            accessibilityEnabled = accessibilitySetting,
            accessibilityLive = AutoBookkeepingAccessibilityService.isConnected.value || accessibilitySetting,
            notificationListenerEnabled = notifListener,
            notificationListenerLive = PaymentNotificationListenerService.isConnected.value || notifListener,
            postNotificationsGranted = postNotif,
            ignoringBatteryOptimizations = batteryIgnored,
        )
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        val expected = ComponentName(context, AutoBookkeepingAccessibilityService::class.java)
        return enabled.split(':').any { entry ->
            val comp = ComponentName.unflattenFromString(entry)
            comp == expected
        }
    }

    fun openAccessibilitySettings(context: Context) {
        startSafe(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    fun openNotificationListenerSettings(context: Context) {
        startSafe(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        startSafe(context, intent)
    }

    fun openXiaomiAutoStart(context: Context) {
        val miuiIntent = Intent().apply {
            component = ComponentName(
                "com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity",
            )
        }
        if (!tryStart(context, miuiIntent)) {
            openAppDetailsSettings(context)
        }
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val miuiPower = Intent().apply {
            component = ComponentName(
                "com.miui.powerkeeper",
                "com.miui.powerkeeper.ui.HiddenAppsConfigActivity",
            )
            putExtra("package_name", context.packageName)
            putExtra("package_label", "轻松记")
        }
        if (tryStart(context, miuiPower)) return

        val requestIgnore = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        if (tryStart(context, requestIgnore)) return

        startSafe(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }

    private fun tryStart(context: Context, intent: Intent): Boolean = try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }

    private fun startSafe(context: Context, intent: Intent) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Exception) {
            // Fallback to general settings
            try {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
            }
        }
    }
}
