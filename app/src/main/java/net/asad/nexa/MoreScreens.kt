package net.asad.nexa

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VoiceScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    BackHandler {
        Engine.stopVoice()
        onBack()
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) Engine.startVoice()
    }
    LaunchedEffect(Unit) {
        if (Perms.micGranted(ctx)) Engine.startVoice() else launcher.launch(Manifest.permission.RECORD_AUDIO)
    }
    DisposableEffect(Unit) {
        onDispose { Engine.stopVoice() }
    }

    val lastReply = Engine.messages.lastOrNull { it.kind == Kind.MODEL }?.text ?: ""
    val lastTool = Engine.messages.lastOrNull { it.kind == Kind.TOOL }?.text ?: ""

    Column(
        Modifier.fillMaxSize().nexaHudBackground().systemBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TopBar("Voice agent") {
            Engine.stopVoice()
            onBack()
        }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.clickable {
                if (Engine.voiceActive) Engine.stopVoice() else Engine.startVoice()
            }
        ) {
            NexaCore(230.dp, active = Engine.busy || Engine.listening)
        }
        Spacer(Modifier.height(24.dp))
        Text(
            Engine.voiceStatus,
            color = NxCyan,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
        if (Engine.voicePartial.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(
                "“" + Engine.voicePartial + "”",
                color = NxText,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        if (Engine.busy && lastTool.isNotEmpty()) {
            Text(
                lastTool,
                color = NxCyan.copy(alpha = 0.8f),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        } else if (lastReply.isNotEmpty()) {
            Text(
                lastReply.replace("**", "").take(320),
                color = NxMuted,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                maxLines = 7,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = {
                    if (Engine.voiceActive) Engine.stopVoice() else Engine.startVoice()
                }
            ) { Text(if (Engine.voiceActive) "Stop listening" else "Start listening") }
            if (Engine.busy) {
                OutlinedButton(onClick = { Engine.stop() }) { Text("Stop task") }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    ConfirmDialog()
}

@Composable
fun HistoryScreen(onBack: () -> Unit, onOpen: () -> Unit) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    var chats by remember { mutableStateOf(emptyList<ChatStore.Meta>()) }
    LaunchedEffect(Unit) {
        Engine.persist()
        chats = ChatStore.list(ctx)
    }
    val fmt = remember { SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()) }

    Column(Modifier.fillMaxSize().nexaHudBackground().systemBarsPadding()) {
        TopBar("Chat history", onBack)
        Button(
            onClick = {
                Engine.newChat()
                onOpen()
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        ) { Text("New chat") }
        Spacer(Modifier.height(10.dp))
        if (chats.isEmpty()) {
            Text("No saved chats yet.", color = NxMuted, modifier = Modifier.padding(16.dp))
        }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(chats) { m ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            Engine.openChat(m.id)
                            onOpen()
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(m.title, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(fmt.format(Date(m.updated)), color = NxMuted, fontSize = 12.sp)
                    }
                    IconButton(onClick = {
                        Engine.deleteChat(m.id)
                        chats = ChatStore.list(ctx)
                    }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = NxMuted)
                    }
                }
            }
        }
    }
}
