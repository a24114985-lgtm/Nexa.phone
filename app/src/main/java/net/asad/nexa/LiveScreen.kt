package net.asad.nexa

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun LiveScreen(onBack: () -> Unit, onClassic: () -> Unit) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    var msg by remember { mutableStateOf("") }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        msg = if (Perms.micGranted(ctx)) {
            Live.requestStart(ctx) ?: ""
        } else {
            "Microphone permission is needed for a live call."
        }
    }

    fun startCall() {
        if (!Perms.micGranted(ctx)) {
            val list = ArrayList<String>()
            list.add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) list.add(Manifest.permission.POST_NOTIFICATIONS)
            launcher.launch(list.toTypedArray())
        } else {
            msg = Live.requestStart(ctx) ?: ""
        }
    }

    val active = LiveState.active
    val secs = LiveState.seconds
    val talking = active && (LiveState.speaking || LiveState.level > 0.12f)

    Column(
        Modifier.fillMaxSize().nexaHudBackground().systemBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TopBar("Live agent", onBack)
        Spacer(Modifier.weight(1f))
        NexaCore(250.dp, active = talking)
        Spacer(Modifier.height(18.dp))
        Text(
            if (active) LiveState.status else "Talk to Nexa like a phone call",
            color = NxCyan,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
        if (active) {
            Text(
                "%02d:%02d".format(secs / 60, secs % 60),
                color = NxText,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(10.dp))

        if (active && (LiveState.userLine.isNotEmpty() || LiveState.modelLine.isNotEmpty())) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .background(NxSurface, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (LiveState.userLine.isNotEmpty()) {
                    Text("You: " + LiveState.userLine, color = NxMuted, fontSize = 13.sp, maxLines = 3)
                }
                if (LiveState.modelLine.isNotEmpty()) {
                    Text("Nexa: " + LiveState.modelLine, color = NxText, fontSize = 14.sp, maxLines = 5)
                }
            }
        }
        if (active && LiveState.lastTool.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                LiveState.lastTool,
                color = NxCyan.copy(alpha = 0.8f),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        }
        val err = if (msg.isNotEmpty()) msg else LiveState.error
        if (err.isNotEmpty() && !active) {
            Spacer(Modifier.height(8.dp))
            Text(
                err,
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        }

        Spacer(Modifier.weight(1f))

        if (!active) {
            Button(
                onClick = { startCall() },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp).height(56.dp)
            ) {
                Icon(Icons.Filled.Call, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Start live call", fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = onClassic) { Text("Use classic voice agent instead") }
            Text(
                "Keeps running if you leave the app. Headphones give the best experience.",
                color = NxMuted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 6.dp)
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { LiveState.muted = !LiveState.muted }) {
                    Text(if (LiveState.muted) "Unmute" else "Mute")
                }
                OutlinedButton(onClick = { Live.setSpeaker(!LiveState.speaker) }) {
                    Text(if (LiveState.speaker) "Speaker" else "Earpiece")
                }
                Button(
                    onClick = { Live.end(null) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Filled.CallEnd, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("End")
                }
            }
            Text(
                "You can leave this screen; the call continues in the background.",
                color = NxMuted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 10.dp)
            )
        }
        Spacer(Modifier.height(18.dp))
    }
}
