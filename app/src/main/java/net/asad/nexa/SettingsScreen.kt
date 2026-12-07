package net.asad.nexa

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val MODEL_PRESETS = listOf(
    "gemini-2.5-flash",
    "gemini-2.5-flash-lite",
    "gemini-2.5-pro",
    "gemini-2.0-flash",
    "gemini-flash-latest",
    "gemini-flash-lite-latest"
)

private val LANGS = listOf("English", "Urdu", "Roman Urdu", "Arabic")
private val LIVE_MODELS = listOf("gemini-3.8-live", "gemini-3.1-flash-live-preview")
private val LIVE_VOICES = listOf("Puck", "Charon", "Kore", "Fenrir", "Aoede", "Zephyr")
private val VOICE_LANGS = listOf("English" to "en-US", "Urdu" to "ur-PK", "Arabic" to "ar-SA")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onLock: () -> Unit,
    onPermissions: () -> Unit,
    onGuide: () -> Unit
) {
    BackHandler(onBack = onBack)
    val prefs = Engine.prefs
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var keys by remember { mutableStateOf(prefs.keys) }
    var newKey by remember { mutableStateOf("") }
    var userName by remember { mutableStateOf(prefs.userName) }
    var assistantName by remember { mutableStateOf(prefs.assistantName) }
    var model by remember { mutableStateOf(prefs.model) }
    var lang by remember { mutableStateOf(prefs.replyLang) }
    var voiceLang by remember { mutableStateOf(prefs.voiceLang) }
    var askBefore by remember { mutableStateOf(prefs.askBefore) }
    var speak by remember { mutableStateOf(prefs.speakReplies) }
    var bubble by remember { mutableStateOf(prefs.bubble) }
    var temp by remember { mutableStateOf(prefs.temperature) }
    var steps by remember { mutableStateOf(prefs.maxSteps.toFloat()) }
    var rate by remember { mutableStateOf(prefs.speechRate) }
    var custom by remember { mutableStateOf(prefs.customPrompt) }
    var fetched by remember { mutableStateOf(emptyList<String>()) }
    var fetching by remember { mutableStateOf(false) }
    var showModels by remember { mutableStateOf(false) }
    var fetchMsg by remember { mutableStateOf("") }
    var liveModel by remember { mutableStateOf(prefs.liveModel) }
    var liveVoice by remember { mutableStateOf(prefs.liveVoice) }
    var echoGuard by remember { mutableStateOf(prefs.echoGuard) }
    var liveSearch by remember { mutableStateOf(prefs.liveSearch) }
    var bubbleLive by remember { mutableStateOf(prefs.bubbleLive) }
    var memory by remember { mutableStateOf(prefs.memory) }
    var newMemory by remember { mutableStateOf("") }
    var updateLink by remember { mutableStateOf(prefs.updateLink) }
    var liveFetching by remember { mutableStateOf(false) }
    var liveFetched by remember { mutableStateOf(emptyList<String>()) }
    var showLiveModels by remember { mutableStateOf(false) }
    var liveMsg by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().nexaHudBackground().systemBarsPadding()) {
        TopBar("Settings", onBack)

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onPermissions, modifier = Modifier.weight(1f)) { Text("Access & permissions") }
                OutlinedButton(onClick = onGuide, modifier = Modifier.weight(1f)) { Text("Guide") }
            }

            Section("Profile") {
                OutlinedTextField(
                    value = userName,
                    onValueChange = { userName = it; prefs.userName = it },
                    label = { Text("Your name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = assistantName,
                    onValueChange = { assistantName = it; prefs.assistantName = it },
                    label = { Text("Assistant name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Reply language", color = NxMuted, fontSize = 13.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LANGS.forEach { l ->
                        FilterChip(
                            selected = lang == l,
                            onClick = { lang = l; prefs.replyLang = l },
                            label = { Text(l) }
                        )
                    }
                }
            }

            Section("AI model") {
                Text("Pick a preset, type any Gemini model name, or fetch the list your key can use.", color = NxMuted, fontSize = 13.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MODEL_PRESETS.forEach { m ->
                        FilterChip(
                            selected = model == m,
                            onClick = { model = m; prefs.model = m },
                            label = { Text(m) }
                        )
                    }
                }
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it; prefs.model = it.trim() },
                    label = { Text("Custom model name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            fetching = true
                            fetchMsg = ""
                            fetched = GeminiClient.listModels(prefs)
                            fetching = false
                            if (fetched.isEmpty()) fetchMsg = "Could not fetch models. Check your API key and internet." else showModels = true
                        }
                    },
                    enabled = !fetching,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (fetching) "Fetching…" else "Fetch available models") }
                if (fetchMsg.isNotEmpty()) Text(fetchMsg, color = NxMuted, fontSize = 12.sp)
                Text("Creativity (temperature): ${"%.1f".format(temp)}", color = NxMuted, fontSize = 13.sp)
                Slider(
                    value = temp,
                    onValueChange = { temp = it; prefs.temperature = it },
                    valueRange = 0f..2f
                )
                Text("Max steps per phone task: ${steps.roundToInt()}", color = NxMuted, fontSize = 13.sp)
                Slider(
                    value = steps,
                    onValueChange = { steps = it; prefs.maxSteps = it.roundToInt() },
                    valueRange = 3f..30f
                )
                OutlinedTextField(
                    value = custom,
                    onValueChange = { custom = it; prefs.customPrompt = it },
                    label = { Text("Custom instructions (optional)") },
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp)
                )
            }

            Section("Gemini API keys") {
                Text(
                    "Add one or more free keys from aistudio.google.com/apikey. " +
                        "When a key hits its limit, Nexa switches to the next one automatically.",
                    color = NxMuted,
                    fontSize = 13.sp
                )
                Text(
                    "Total tokens used today: ${prefs.totalTokensToday()}",
                    color = NxCyan,
                    fontWeight = FontWeight.SemiBold
                )
                keys.forEachIndexed { i, key ->
                    val cd = prefs.cooldownLeftMs(key)
                    val status = when {
                        cd > 0 -> "Limit reached · retry in ${cd / 1000}s"
                        i == prefs.activeKey.coerceIn(0, keys.lastIndex) -> "Active"
                        else -> "Ready"
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(NxSurface2, RoundedCornerShape(12.dp))
                            .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Key ${i + 1}  ••••${key.takeLast(4)}", fontWeight = FontWeight.SemiBold)
                            Text("$status · ${prefs.tokensToday(key)} tokens today", color = NxMuted, fontSize = 12.sp)
                        }
                        IconButton(onClick = {
                            keys = keys.filterIndexed { j, _ -> j != i }
                            prefs.keys = keys
                            prefs.activeKey = 0
                        }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete key", tint = NxMuted)
                        }
                    }
                }
                OutlinedTextField(
                    value = newKey,
                    onValueChange = { newKey = it },
                    label = { Text("Paste API key(s)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val added = newKey.split(Regex("[\\s,]+"))
                            .map { it.trim() }
                            .filter { it.length > 20 && it !in keys }
                            .distinct()
                        if (added.isNotEmpty()) {
                            keys = keys + added
                            prefs.keys = keys
                            newKey = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Add key(s)") }
                Text(
                    "Google does not report remaining quota, so Nexa shows tokens used and key status.",
                    color = NxMuted,
                    fontSize = 12.sp
                )
            }

            Section("Voice") {
                Text("Voice language", color = NxMuted, fontSize = 13.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VOICE_LANGS.forEach { (label, tag) ->
                        FilterChip(
                            selected = voiceLang == tag,
                            onClick = { voiceLang = tag; prefs.voiceLang = tag },
                            label = { Text(label) }
                        )
                    }
                }
                SwitchRow("Speak replies aloud in chat", speak) {
                    speak = it
                    prefs.speakReplies = it
                }
                Text("Speech speed: ${"%.1f".format(rate)}x", color = NxMuted, fontSize = 13.sp)
                Slider(
                    value = rate,
                    onValueChange = { rate = it; prefs.speechRate = it },
                    valueRange = 0.5f..1.5f
                )
            }

            Section("Live call") {
                Text(
                    "Real-time voice conversation, like a phone call. It keeps running in the background and can control your phone.",
                    color = NxMuted,
                    fontSize = 13.sp
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LIVE_MODELS.forEach { m ->
                        FilterChip(
                            selected = liveModel == m,
                            onClick = { liveModel = m; prefs.liveModel = m },
                            label = { Text(m) }
                        )
                    }
                }
                OutlinedTextField(
                    value = liveModel,
                    onValueChange = { liveModel = it; prefs.liveModel = it.trim() },
                    label = { Text("Live model name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            liveFetching = true
                            liveMsg = ""
                            liveFetched = GeminiClient.listModels(prefs, "bidiGenerateContent")
                            liveFetching = false
                            if (liveFetched.isEmpty()) {
                                liveMsg = "No live models found for your key."
                            } else {
                                showLiveModels = true
                            }
                        }
                    },
                    enabled = !liveFetching,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (liveFetching) "Fetching…" else "Detect live models for my key") }
                if (liveMsg.isNotEmpty()) Text(liveMsg, color = NxMuted, fontSize = 12.sp)
                Text("Nexa's voice", color = NxMuted, fontSize = 13.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LIVE_VOICES.forEach { v ->
                        FilterChip(
                            selected = liveVoice == v,
                            onClick = { liveVoice = v; prefs.liveVoice = v },
                            label = { Text(v) }
                        )
                    }
                }
                SwitchRow(
                    "Echo guard",
                    echoGuard,
                    sub = "Mutes the mic while Nexa speaks so the speaker does not feed back. Turn off with headphones to interrupt freely."
                ) {
                    echoGuard = it
                    prefs.echoGuard = it
                }
                SwitchRow("Use Google Search in live calls", liveSearch, sub = "Lets Nexa answer news, scores and current facts.") {
                    liveSearch = it
                    prefs.liveSearch = it
                }
                SwitchRow("Bubble starts a live call", bubbleLive, sub = "Tap the floating bubble to start or end a call from any app.") {
                    bubbleLive = it
                    prefs.bubbleLive = it
                }
                Text(
                    "Live call time today: ${prefs.liveSecondsToday() / 60} min",
                    color = NxCyan,
                    fontSize = 13.sp
                )
            }

            Section("Nexa memory") {
                Text(
                    "Things Nexa remembers about you. It saves lasting facts itself when you tell it, and you can edit them here.",
                    color = NxMuted,
                    fontSize = 13.sp
                )
                if (memory.isEmpty()) Text("Nothing saved yet.", color = NxMuted, fontSize = 12.sp)
                memory.forEachIndexed { i, item ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(NxSurface2, RoundedCornerShape(12.dp))
                            .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(item, modifier = Modifier.weight(1f), fontSize = 13.sp)
                        IconButton(onClick = {
                            memory = memory.filterIndexed { j, _ -> j != i }
                            prefs.memory = memory
                        }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = NxMuted)
                        }
                    }
                }
                OutlinedTextField(
                    value = newMemory,
                    onValueChange = { newMemory = it },
                    label = { Text("Add something to remember") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val t = newMemory.trim()
                        if (t.isNotEmpty()) {
                            memory = (memory + t).takeLast(60)
                            prefs.memory = memory
                            newMemory = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save to memory") }
            }

            Section("Background") {
                SwitchRow(
                    "Floating Nexa bubble",
                    bubble,
                    sub = "Tap the bubble from any app, speak a command, and Nexa does it."
                ) { on ->
                    if (on) {
                        if (!Settings.canDrawOverlays(ctx)) {
                            try {
                                ctx.startActivity(
                                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName))
                                )
                            } catch (e: Exception) {
                                // ignore
                            }
                        } else {
                            bubble = true
                            prefs.bubble = true
                            NexaService.start(ctx)
                        }
                    } else {
                        bubble = false
                        prefs.bubble = false
                        if (!Engine.busy) NexaService.maybeStop(ctx)
                    }
                }
            }

            Section("Safety") {
                SwitchRow(
                    "Ask before sensitive actions",
                    askBefore,
                    sub = "Calls, SMS, email and notification replies need your tap. Off = fully automatic."
                ) {
                    askBefore = it
                    prefs.askBefore = it
                }
            }

            Section("Data") {
                OutlinedButton(
                    onClick = { Engine.deleteAllChats() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Delete all chat history") }
                OutlinedTextField(
                    value = updateLink,
                    onValueChange = { updateLink = it; prefs.updateLink = it.trim() },
                    label = { Text("Update link (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        val u = updateLink.trim()
                        if (u.isNotEmpty()) {
                            try {
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            } catch (e: Exception) {
                                // ignore
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Check for updates") }
                OutlinedButton(onClick = onLock, modifier = Modifier.fillMaxWidth()) { Text("Lock app") }
            }

            Text("Nexa v3.0", color = NxMuted, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showLiveModels) {
        AlertDialog(
            onDismissRequest = { showLiveModels = false },
            title = { Text("Live models for your key") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    liveFetched.forEach { m ->
                        TextButton(onClick = {
                            liveModel = m
                            prefs.liveModel = m
                            showLiveModels = false
                        }) { Text(m) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLiveModels = false }) { Text("Close") } }
        )
    }

    if (showModels) {
        AlertDialog(
            onDismissRequest = { showModels = false },
            title = { Text("Available models") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    fetched.forEach { m ->
                        TextButton(onClick = {
                            model = m
                            prefs.model = m
                            showModels = false
                        }) { Text(m) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showModels = false }) { Text("Close") } }
        )
    }
}
