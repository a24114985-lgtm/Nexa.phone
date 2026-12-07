package net.asad.nexa

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private fun openSettings(ctx: Context, intent: Intent) {
    try {
        ctx.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(ctx, "Could not open that settings page", Toast.LENGTH_SHORT).show()
    }
}

private fun pkgUri(ctx: Context): Uri = Uri.parse("package:" + ctx.packageName)

@Composable
fun PermissionsScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    val prefs = Engine.prefs
    var tick by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1200)
            tick += 1
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        tick += 1
    }

    val toggles = remember {
        mutableStateMapOf<String, Boolean>().apply {
            Perms.groups.forEach { put(it.id, prefs.perm(it.id)) }
        }
    }

    // read tick so this screen refreshes while the user is in system settings
    val refresh = tick
    val accOn = Perms.accessibilityOn()
    val listenerOn = Perms.listenerOn(ctx)
    val allOn = toggles.values.all { it }

    Column(Modifier.fillMaxSize().nexaHudBackground().systemBarsPadding()) {
        TopBar("Access & permissions", onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Section("You are in control") {
                Text(
                    "Nexa can only do what you switch on here. Each switch is yours: turn it off and Nexa cannot use that power.",
                    color = NxMuted,
                    fontSize = 13.sp
                )
                SwitchRow("Allow everything", allOn) { on ->
                    Perms.groups.forEach {
                        toggles[it.id] = on
                        prefs.setPerm(it.id, on)
                    }
                }
                Button(
                    onClick = {
                        val miss = Perms.missing(ctx, Perms.allRuntime())
                        if (miss.isEmpty()) {
                            Toast.makeText(ctx, "All Android permissions are already granted", Toast.LENGTH_SHORT).show()
                        } else {
                            launcher.launch(miss.toTypedArray())
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Grant all Android permissions") }
            }

            Section("What Nexa may do") {
                Perms.groups.forEach { g ->
                    val on = toggles[g.id] ?: false
                    SwitchRow(g.title, on, sub = g.desc) {
                        toggles[g.id] = it
                        prefs.setPerm(g.id, it)
                    }
                    if (g.android.isNotEmpty()) {
                        val ok = Perms.granted(ctx, g.android)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (ok) "Android: granted" else "Android: missing",
                                color = if (ok) NxCyan else MaterialTheme.colorScheme.error,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (!ok) {
                                TextButton(onClick = {
                                    launcher.launch(Perms.missing(ctx, g.android).toTypedArray())
                                }) { Text("Grant") }
                            }
                        }
                    }
                    if (g.id == "apps" || g.id == "screen") {
                        Text(
                            if (accOn) "Accessibility: ON" else "Accessibility: OFF (see below)",
                            color = if (accOn) NxCyan else MaterialTheme.colorScheme.error,
                            fontSize = 12.sp
                        )
                    }
                    if (g.id == "notif") {
                        Text(
                            if (listenerOn) "Notification access: ON" else "Notification access: OFF (see below)",
                            color = if (listenerOn) NxCyan else MaterialTheme.colorScheme.error,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Section("Android special access") {
                SpecialRow(
                    "Accessibility service",
                    "Needed to read the screen, tap, swipe and type in other apps.",
                    accOn
                ) { openSettings(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                SpecialRow(
                    "Notification access",
                    "Needed to read and reply to notifications.",
                    listenerOn
                ) { openSettings(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                SpecialRow(
                    "Display over other apps",
                    "Lets Nexa open apps while working in the background and show the floating bubble.",
                    Perms.overlayOn(ctx)
                ) { openSettings(ctx, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri(ctx))) }
                SpecialRow(
                    "Modify system settings",
                    "Needed to change brightness.",
                    Perms.writeSettingsOn(ctx)
                ) { openSettings(ctx, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkgUri(ctx))) }
                SpecialRow(
                    "Do Not Disturb access",
                    "Needed to switch the phone to silent mode.",
                    Perms.dndOn(ctx)
                ) { openSettings(ctx, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
                SpecialRow(
                    "Unrestricted battery",
                    "Stops Android from killing Nexa during long tasks.",
                    Perms.batteryOn(ctx)
                ) { openSettings(ctx, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkgUri(ctx))) }
            }

            Section("If Accessibility is greyed out") {
                Text(
                    "On Android 13 and newer, apps installed from an APK are restricted. Open App info, tap the three dots at the top right, choose \"Allow restricted settings\", then enable Nexa in Accessibility and Notification access.",
                    color = NxMuted,
                    fontSize = 13.sp
                )
                OutlinedButton(
                    onClick = { openSettings(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri(ctx))) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Open App info") }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (refresh < 0) Text("")
}

@Composable
private fun SpecialRow(title: String, desc: String, on: Boolean, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(desc, color = NxMuted, fontSize = 12.sp)
            Text(
                if (on) "ON" else "OFF",
                color = if (on) NxCyan else MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
        TextButton(onClick = onOpen) { Text(if (on) "Manage" else "Enable") }
    }
}
