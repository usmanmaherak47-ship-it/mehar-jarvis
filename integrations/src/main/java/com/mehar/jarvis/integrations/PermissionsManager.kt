package com.mehar.jarvis.integrations

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

enum class AppPermissionState {
    GRANTED,
    DENIED,
    NOT_APPLICABLE
}

data class PermissionItem(
    val key: String,
    val title: String,
    val description: String,
    val state: AppPermissionState,
    val runtimePermission: String? = null
)

/**
 * Real Android permission inspection and settings-intent helpers for the Integrations screen.
 * No permission is reported as granted unless the platform says so.
 */
object PermissionsManager {

    fun snapshot(context: Context): List<PermissionItem> {
        val app = context.applicationContext
        val items = mutableListOf<PermissionItem>()

        items += runtimeItem(
            app,
            key = "microphone",
            title = "Microphone",
            description = "Voice input, wake word and live conversation capture.",
            permission = Manifest.permission.RECORD_AUDIO
        )
        items += runtimeItem(
            app,
            key = "camera",
            title = "Camera",
            description = "Live vision capture when explicitly invoked by the Owner.",
            permission = Manifest.permission.CAMERA
        )
        items += runtimeItem(
            app,
            key = "location",
            title = "Location",
            description = "Location-aware tasks when requested by the Owner.",
            permission = Manifest.permission.ACCESS_FINE_LOCATION
        )
        items += runtimeItem(
            app,
            key = "contacts",
            title = "Contacts",
            description = "Contact lookup for approved communication actions.",
            permission = Manifest.permission.READ_CONTACTS
        )
        items += runtimeItem(
            app,
            key = "phone",
            title = "Phone calls",
            description = "Placing calls requires per-action confirmation.",
            permission = Manifest.permission.CALL_PHONE
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            items += runtimeItem(
                app,
                key = "notifications",
                title = "Notifications",
                description = "Foreground task and completion alerts.",
                permission = Manifest.permission.POST_NOTIFICATIONS
            )
        } else {
            items += PermissionItem(
                key = "notifications",
                title = "Notifications",
                description = "Foreground task and completion alerts.",
                state = AppPermissionState.GRANTED
            )
        }

        items += PermissionItem(
            key = "overlay",
            title = "Display over other apps",
            description = "Floating task progress overlay for approved automations.",
            state = if (canDrawOverlays(app)) AppPermissionState.GRANTED else AppPermissionState.DENIED
        )
        items += PermissionItem(
            key = "battery",
            title = "Ignore battery optimizations",
            description = "Optional long-running voice session stability.",
            state = if (isIgnoringBatteryOptimizations(app)) AppPermissionState.GRANTED else AppPermissionState.DENIED
        )
        return items
    }

    fun runtimePermissionsToRequest(): Array<String> {
        val permissions = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions += Manifest.permission.POST_NOTIFICATIONS
        }
        return permissions.toTypedArray()
    }

    fun openAppSettings(context: Context): Boolean =
        launchSettings(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        })

    fun openOverlaySettings(context: Context): Boolean =
        launchSettings(context, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
            data = Uri.fromParts("package", context.packageName, null)
        })

    fun openBatteryOptimizationSettings(context: Context): Boolean =
        launchSettings(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))

    fun openAccessibilitySettings(context: Context): Boolean =
        launchSettings(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    private fun runtimeItem(
        context: Context,
        key: String,
        title: String,
        description: String,
        permission: String
    ): PermissionItem {
        val granted = ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
        return PermissionItem(
            key = key,
            title = title,
            description = description,
            state = if (granted) AppPermissionState.GRANTED else AppPermissionState.DENIED,
            runtimePermission = permission
        )
    }

    private fun canDrawOverlays(context: Context): Boolean =
        runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)

    private fun isIgnoringBatteryOptimizations(context: Context): Boolean = runCatching {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
    }.getOrDefault(false)

    private fun launchSettings(context: Context, intent: Intent): Boolean = runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}
