package net.asad.nexa

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

data class PermGroup(val id: String, val title: String, val desc: String, val android: List<String>)

object Perms {
    val groups = listOf(
        PermGroup(
            "calls", "Phone calls", "Make, answer and end calls; read the call log.",
            listOf(Manifest.permission.CALL_PHONE, Manifest.permission.ANSWER_PHONE_CALLS, Manifest.permission.READ_CALL_LOG)
        ),
        PermGroup(
            "sms", "Messages (SMS)", "Send and read text messages.",
            listOf(Manifest.permission.SEND_SMS, Manifest.permission.READ_SMS)
        ),
        PermGroup(
            "contacts", "Contacts", "Find people by name.",
            listOf(Manifest.permission.READ_CONTACTS)
        ),
        PermGroup(
            "notif", "Notifications", "Read and reply to notifications (WhatsApp etc.).",
            emptyList()
        ),
        PermGroup(
            "apps", "Control apps", "Open apps; tap, swipe, type and press buttons for you.",
            emptyList()
        ),
        PermGroup(
            "screen", "Screen reading", "Read what is on screen and take screenshots.",
            emptyList()
        ),
        PermGroup(
            "system", "System controls", "Flashlight, volume, brightness, alarms, timers, settings pages, media keys.",
            emptyList()
        ),
        PermGroup(
            "web", "Web, maps and email", "Open links, search the web, maps, compose email.",
            emptyList()
        ),
        PermGroup(
            "location", "Location", "Read your last known location.",
            listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        )
    )

    fun label(id: String): String = groups.firstOrNull { it.id == id }?.title ?: id

    fun missing(ctx: Context, list: List<String>): List<String> =
        list.filter { ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED }

    fun granted(ctx: Context, list: List<String>): Boolean = missing(ctx, list).isEmpty()

    fun micGranted(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun allRuntime(): List<String> {
        val l = ArrayList<String>()
        groups.forEach { l.addAll(it.android) }
        l.add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) l.add(Manifest.permission.POST_NOTIFICATIONS)
        return l
    }

    fun notificationsPostGranted(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun accessibilityOn(): Boolean = NexaAccessibilityService.instance != null

    fun listenerOn(ctx: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    fun overlayOn(ctx: Context): Boolean = Settings.canDrawOverlays(ctx)

    fun writeSettingsOn(ctx: Context): Boolean = Settings.System.canWrite(ctx)

    fun dndOn(ctx: Context): Boolean {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return nm.isNotificationPolicyAccessGranted
    }

    fun batteryOn(ctx: Context): Boolean {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(ctx.packageName)
    }
}
