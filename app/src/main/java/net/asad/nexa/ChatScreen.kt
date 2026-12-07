package net.asad.nexa

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val SUGGESTIONS = listOf(
    "What's my battery level?",
    "Open YouTube and search for lo-fi music",
    "Set an alarm for 6:30 AM",
    "Read my notifications",
    "Take a screenshot and describe it",
    "Turn on the flashlight"
)

@Composable
fun ChatScreen(
    onHistory: () -> Unit,
    onSettings: () -> Unit,
    onVoice: () -> Unit,
    onPermissions: () -> Unit,
    onGuide: () -> Unit
) {
    val prefs = Engine.prefs
    val msgs = Engine.messages
    val busy = Engine.busy
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val hasKeys = prefs.keys.isNotEmpty()
    val count = msgs.size + if (busy) 1 else 0

    LaunchedEffect(count) {
        if (count > 0) listState.animateScrollToItem(count - 1)
    }

    Column(Modifier.fillMaxSize().nexaHudBackground().systemBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NexaCore(44.dp, active = busy || Engine.listening)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(prefs.assistantName, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(
                    when {
                        busy -> "WORKING…"
                        Engine.listening -> "LISTENING…"
                        hasKeys -> "ONLINE · ${prefs.keys.size} KEY(S)"
                        else -> "NO API KEY"
                    },
                    color = if (hasKeys) NxCyan else MaterialTheme.colorScheme.error,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp,
                    fontSize = 11.sp
                )
            }
            IconButton(onClick = onHistory) {
                Icon(Icons.Filled.History, contentDescription = "History", tint = NxText)
            }
            IconButton(onClick = { Engine.newChat() }) {
                Icon(Icons.Filled.Add, contentDescription = "New chat", tint = NxText)
            }
            IconButton(onClick = onSettings) {
                Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = NxText)
            }
        }

        if (LiveState.active) {
            Text(
                "● LIVE CALL IN PROGRESS · tap to open",
                color = NxCyan,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onVoice() }
                    .background(NxSurface2)
                    .padding(10.dp)
            )
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (msgs.isEmpty() && !busy) {
                EmptyState(
                    hasKeys = hasKeys,
                    onPick = { input = it },
                    onSettings = onSettings,
                    onPermissions = onPermissions,
                    onGuide = onGuide
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(msgs) { m -> MsgRow(m) }
                    if (busy) {
                        item { TypingBubble() }
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Message or task…") },
                shape = RoundedCornerShape(26.dp),
                maxLines = 4,
                modifier = Modifier.weight(1f)
            )
            if (busy) {
                IconButton(onClick = { Engine.stop() }) {
                    Icon(Icons.Filled.Stop, contentDescription = "Stop", tint = MaterialTheme.colorScheme.error)
                }
            } else {
                IconButton(onClick = onVoice) {
                    Icon(Icons.Filled.Mic, contentDescription = "Live call", tint = NxViolet)
                }
                IconButton(
                    onClick = {
                        if (Engine.send(input, true)) input = ""
                    },
                    enabled = input.isNotBlank()
                ) {
                    Icon(
                        Icons.Filled.Bolt,
                        contentDescription = "Run as phone task",
                        tint = if (input.isNotBlank()) NxCyan else NxMuted
                    )
                }
                IconButton(
                    onClick = {
                        if (Engine.send(input, false)) input = ""
                    },
                    enabled = input.isNotBlank()
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send",
                        tint = if (input.isNotBlank()) NxText else NxMuted
                    )
                }
            }
        }
    }
    ConfirmDialog()
}

@Composable
private fun EmptyState(
    hasKeys: Boolean,
    onPick: (String) -> Unit,
    onSettings: () -> Unit,
    onPermissions: () -> Unit,
    onGuide: () -> Unit
) {
    val prefs = Engine.prefs
    val anyPerm = Perms.groups.any { prefs.perm(it.id) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        NexaCore(150.dp)
        Spacer(Modifier.height(14.dp))
        Text(
            "Hi ${prefs.userName}, I'm ${prefs.assistantName}.",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))
        Text("⚡ runs a phone task · 🎤 live call · ➤ chats", color = NxMuted, fontSize = 13.sp)
        BootLines()
        if (!hasKeys) {
            Spacer(Modifier.height(14.dp))
            Button(onClick = onSettings) { Text("Add your Gemini API key") }
        }
        if (!anyPerm || !Perms.accessibilityOn()) {
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = onPermissions) { Text("Set up phone control") }
        }
        TextButton(onClick = onGuide) { Text("Read the guide") }
        Spacer(Modifier.height(6.dp))
        SUGGESTIONS.forEach { s ->
            TextButton(onClick = { onPick(s) }) {
                Text("› $s", color = NxCyan, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun MsgRow(m: UiMsg) {
    when (m.kind) {
        Kind.TOOL -> Text(
            m.text,
            color = NxCyan.copy(alpha = 0.8f),
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        Kind.USER, Kind.MODEL, Kind.ERROR -> Bubble(m)
    }
}

@Composable
private fun Bubble(m: UiMsg) {
    val fromUser = m.kind == Kind.USER
    val shape = if (fromUser) RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp)
    else RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)
    val brush = when {
        fromUser -> NxAccentBrush
        m.kind == Kind.ERROR -> SolidColor(Color(0xFF3A1620))
        else -> SolidColor(NxSurface2)
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (fromUser) Arrangement.End else Arrangement.Start
    ) {
        Box(
            Modifier
                .widthIn(max = 320.dp)
                .background(brush = brush, shape = shape)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            SelectionContainer {
                Text(m.text.replace("**", ""), color = if (fromUser) Color.White else NxText)
            }
        }
    }
}

@Composable
private fun TypingBubble() {
    Column(
        Modifier
            .background(NxSurface2, RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            "PROCESSING",
            color = NxCyan,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 2.sp,
            fontSize = 11.sp
        )
        Spacer(Modifier.height(8.dp))
        ScanBar()
    }
}

@Composable
private fun ScanBar() {
    val t = rememberInfiniteTransition(label = "scanbar")
    val p by t.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
        label = "scanBarP"
    )
    Canvas(Modifier.width(140.dp).height(4.dp)) {
        val x = size.width * p
        drawRect(Color(0x3322D3EE))
        drawRect(
            brush = Brush.horizontalGradient(
                listOf(Color.Transparent, NxCyan, Color.Transparent),
                startX = x - 50f,
                endX = x + 50f
            )
        )
    }
}

@Composable
private fun BootLines() {
    val lines = listOf(
        "› initializing core … OK",
        "› neural link … OK",
        "› voice module … standby",
        "› awaiting command_"
    )
    var shown by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (shown < lines.size) {
            delay(450)
            shown += 1
        }
    }
    Column(Modifier.padding(top = 14.dp)) {
        lines.take(shown).forEach {
            Text(it, color = NxCyan, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
        }
    }
}
