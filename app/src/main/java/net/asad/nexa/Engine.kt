package net.asad.nexa

import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.util.UUID

class ConfirmReq(val text: String, val result: CompletableDeferred<Boolean>)

object Engine {
    lateinit var app: Context
    lateinit var prefs: Prefs
    lateinit var voice: Voice
    private var inited = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null

    val messages = mutableStateListOf<UiMsg>()
    var busy by mutableStateOf(false)
    var chatId by mutableStateOf("")
    var confirmReq by mutableStateOf<ConfirmReq?>(null)

    var voiceActive by mutableStateOf(false)
    var listening by mutableStateOf(false)
    var voiceStatus by mutableStateOf("Tap the orb to talk")
    var voicePartial by mutableStateOf("")
    var pendingOpenLive by mutableStateOf(false)

    @Volatile
    var stopRequested = false

    fun init(ctx: Context) {
        if (inited) return
        app = ctx.applicationContext
        prefs = Prefs(app)
        voice = Voice(app)
        inited = true
        val id = prefs.currentChatId
        val saved = if (id.isNotEmpty()) ChatStore.load(app, id) else null
        if (saved != null) {
            chatId = id
            messages.clear()
            messages.addAll(saved)
        } else {
            newChatInternal()
        }
    }

    // ---------- chats ----------

    private fun newChatInternal() {
        chatId = UUID.randomUUID().toString()
        prefs.currentChatId = chatId
        messages.clear()
    }

    fun persist() {
        if (!inited) return
        if (messages.none { it.kind == Kind.USER }) return
        ChatStore.save(app, chatId, messages.toList())
    }

    fun newChat() {
        if (busy) return
        persist()
        newChatInternal()
    }

    fun openChat(id: String) {
        if (busy) return
        persist()
        val saved = ChatStore.load(app, id) ?: return
        chatId = id
        prefs.currentChatId = id
        messages.clear()
        messages.addAll(saved)
    }

    fun deleteChat(id: String) {
        ChatStore.delete(app, id)
        if (id == chatId) newChatInternal()
    }

    fun deleteAllChats() {
        ChatStore.deleteAll(app)
        newChatInternal()
    }

    // ---------- confirmation ----------

    suspend fun confirm(text: String): Boolean {
        val req = ConfirmReq(text, CompletableDeferred())
        confirmReq = req
        val r = withTimeoutOrNull(60_000L) { req.result.await() } ?: false
        confirmReq = null
        return r
    }

    // ---------- running a turn ----------

    fun send(text: String, agent: Boolean, speak: Boolean = false, then: (() -> Unit)? = null): Boolean {
        if (busy || text.isBlank()) return false
        stopRequested = false
        busy = true
        if (agent) NexaService.start(app)
        job = scope.launch {
            try {
                runTurn(text.trim(), agent, speak)
            } catch (e: CancellationException) {
                messages.add(UiMsg(Kind.ERROR, "Stopped."))
            } catch (e: Exception) {
                messages.add(UiMsg(Kind.ERROR, "Something went wrong: ${e.message ?: e.javaClass.simpleName}"))
            } finally {
                busy = false
                persist()
                NexaService.maybeStop(app)
                then?.invoke()
            }
        }
        return true
    }

    fun stop() {
        stopRequested = true
        job?.cancel()
        voice.stopSpeaking()
        confirmReq?.result?.complete(false)
    }

    private fun buildContents(): JSONArray {
        val arr = JSONArray()
        val usable = messages.filter { it.kind == Kind.USER || it.kind == Kind.MODEL }.takeLast(24)
        var started = false
        for (m in usable) {
            if (!started && m.kind != Kind.USER) continue
            started = true
            val role = if (m.kind == Kind.USER) "user" else "model"
            arr.put(
                JSONObject().put("role", role)
                    .put("parts", JSONArray().put(JSONObject().put("text", m.text)))
            )
        }
        return arr
    }

    private fun buildSystem(agent: Boolean, speak: Boolean): String {
        val sb = StringBuilder()
        sb.append("You are ${prefs.assistantName}, an advanced, friendly and capable AI assistant that lives inside the user's Android phone. ")
        sb.append("The user's name is ${prefs.userName}. Reply in ${prefs.replyLang}. ")
        sb.append("Current local time: ${LocalDateTime.now()}. Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}. ")
        if (agent) {
            sb.append("\nYou can control the phone with tools. When the user asks for an action, DO it with tools instead of explaining how. ")
            sb.append("Work step by step until the task is finished. The user already gave permission in Settings, so do not ask for confirmation unless something is ambiguous. ")
            sb.append("Before tapping anything on screen, call read_screen to see what is there and use the coordinates it shows. ")
            sb.append("After open_app or a tap, the screen may need a moment: call read_screen again to confirm. ")
            sb.append("To message someone on WhatsApp, open the chat with open_url (https://wa.me/<number>?text=<text>) then tap Send, or use reply_notification. ")
            sb.append("If a tool returns BLOCKED or a missing permission, tell the user exactly what to enable in Nexa > Access & permissions, then stop. ")
            sb.append("Never claim an action succeeded unless a tool result confirms it. Keep going through several tool calls if needed, then give a short final answer.")
        } else {
            sb.append("\nThis is a normal chat (no phone tools). If the user wants a phone action, tell them to use the lightning (Task) button. ")
        }
        if (speak) {
            sb.append("\nYour answer will be spoken aloud: use short, natural sentences, no markdown, no lists, no emojis.")
        } else {
            sb.append("\nKeep answers clear and concise.")
        }
        sb.append(memoryBlock())
        if (prefs.customPrompt.isNotBlank()) {
            sb.append("\nExtra instructions from the user: ").append(prefs.customPrompt)
        }
        return sb.toString()
    }

    private fun memoryBlock(): String {
        val mem = prefs.memory
        if (mem.isEmpty()) return ""
        val sb = StringBuilder("\nThings you remember about the user (long-term memory; use the remember tool to add new lasting facts):")
        for (m in mem) sb.append("\n- ").append(m)
        return sb.toString()
    }

    /** System prompt for the real-time voice call. */
    fun liveSystem(): String {
        val sb = StringBuilder()
        sb.append("You are ${prefs.assistantName}, the user's personal AI assistant, speaking with them on a LIVE voice call from inside their Android phone. ")
        sb.append("The user's name is ${prefs.userName}. Talk like a warm, quick, natural person on a phone call: short spoken sentences, no markdown, no lists, no emojis. ")
        sb.append("Always answer in the language the user is speaking (Urdu, English, Arabic or others); if they mix languages, mix naturally. ")
        sb.append("Current local time: ${LocalDateTime.now()}. Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}. ")
        sb.append("\nYou can control the phone with tools (calls, SMS, apps, screen taps, settings, alarms, web, notifications). When asked to do something, do it with tools, say briefly what you are doing, then confirm the result. ")
        sb.append("Before tapping on screen call read_screen first. Never claim success unless a tool result confirms it. If a tool says BLOCKED or permission missing, tell the user which switch to turn on in Nexa under Access and permissions. ")
        sb.append("For news, scores, prices or anything recent, use Google Search or the lookup tool. ")
        sb.append("When the user tells you something lasting about themselves, call the remember tool. ")
        if (prefs.askBefore) {
            sb.append("Before calls, SMS, email or replying to messages, ask the user out loud to confirm and wait for a clear yes. ")
        } else {
            sb.append("The user already allowed actions in Settings, so do not ask permission before acting. ")
        }
        sb.append(memoryBlock())
        if (prefs.customPrompt.isNotBlank()) {
            sb.append("\nExtra instructions from the user: ").append(prefs.customPrompt)
        }
        return sb.toString()
    }

    private suspend fun runTurn(text: String, agent: Boolean, speak: Boolean) {
        messages.add(UiMsg(Kind.USER, text))
        val contents = buildContents()
        val tools = if (agent) Tools.declarations() else null
        val system = buildSystem(agent, speak)
        val maxSteps = if (agent) prefs.maxSteps else 1
        var step = 0
        var waits = 0
        while (step < maxSteps && !stopRequested) {
            step++
            val r = GeminiClient.generate(prefs, contents, system, tools)
            if (r is GeminiClient.Result.Fail) {
                if (r.retryAfterMs in 1L..70_000L && waits < 4) {
                    waits++
                    messages.add(UiMsg(Kind.TOOL, "⏳ Rate limit reached. Waiting ${r.retryAfterMs / 1000}s…"))
                    delay(r.retryAfterMs)
                    step--
                    continue
                }
                messages.add(UiMsg(Kind.ERROR, r.message))
                return
            }
            val ok = r as GeminiClient.Result.Ok
            if (ok.calls.isEmpty()) {
                val t = ok.text.ifBlank { "Done." }
                messages.add(UiMsg(Kind.MODEL, t))
                if (speak || prefs.speakReplies) {
                    if (voiceActive) voiceStatus = "Speaking…"
                    voice.speakSuspend(t)
                }
                return
            }
            if (ok.text.isNotBlank()) messages.add(UiMsg(Kind.MODEL, ok.text))
            contents.put(
                ok.content ?: JSONObject().put("role", "model").put("parts", JSONArray())
            )
            val parts = JSONArray()
            var image: String? = null
            for (call in ok.calls) {
                if (stopRequested) break
                messages.add(UiMsg(Kind.TOOL, "▶ " + Tools.describe(call.name, call.args)))
                val res = Tools.execute(call.name, call.args)
                val shown = res.text.replace("\n", " ").take(160)
                messages.add(UiMsg(Kind.TOOL, (if (res.ok) "✓ " else "✗ ") + shown))
                val key = if (res.ok) "result" else "error"
                parts.put(
                    JSONObject().put(
                        "functionResponse",
                        JSONObject().put("name", call.name)
                            .put("response", JSONObject().put(key, res.text.take(6000)))
                    )
                )
                if (res.image != null) image = res.image
            }
            if (image != null) {
                parts.put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject().put("mimeType", "image/jpeg").put("data", image)
                    )
                )
            }
            contents.put(JSONObject().put("role", "user").put("parts", parts))
        }
        if (!stopRequested) {
            messages.add(UiMsg(Kind.MODEL, "I reached the step limit for this task. Tell me to continue if it is not finished."))
        }
    }

    // ---------- voice ----------

    private fun micOk(): Boolean = Perms.micGranted(app)

    fun startVoice() {
        if (voiceActive) return
        if (!micOk()) {
            voiceStatus = "Microphone permission needed (Settings > Access & permissions)"
            return
        }
        voiceActive = true
        listenLoop()
    }

    fun stopVoice() {
        voiceActive = false
        listening = false
        voice.stopListening()
        voice.stopSpeaking()
        voiceStatus = "Tap the orb to talk"
        voicePartial = ""
    }

    private fun retryListen(delayMs: Long) {
        scope.launch {
            delay(delayMs)
            if (voiceActive && !busy) listenLoop()
        }
    }

    private fun listenLoop() {
        if (!voiceActive) return
        voiceStatus = "Listening…"
        voicePartial = ""
        listening = true
        voice.listen(
            onPartial = { voicePartial = it },
            onResult = { text ->
                listening = false
                if (text.isBlank()) {
                    retryListen(300L)
                } else {
                    voicePartial = text
                    voiceStatus = "Thinking…"
                    val started = send(text, true, true) {
                        if (voiceActive) {
                            voiceStatus = "Listening…"
                            retryListen(400L)
                        }
                    }
                    if (!started) retryListen(1500L)
                }
            },
            onFail = { code ->
                listening = false
                when (code) {
                    -1 -> {
                        voiceStatus = "Speech recognition is not available on this phone (install/update the Google app)."
                        voiceActive = false
                    }
                    9 -> {
                        voiceStatus = "Microphone permission needed (Settings > Access & permissions)"
                        voiceActive = false
                    }
                    else -> retryListen(500L)
                }
            }
        )
    }

    /** One-shot voice command (used by the floating bubble). */
    fun voiceOnce() {
        if (busy || listening) return
        if (!micOk()) {
            Toast.makeText(app, "Microphone permission needed", Toast.LENGTH_SHORT).show()
            return
        }
        listening = true
        Toast.makeText(app, "Listening…", Toast.LENGTH_SHORT).show()
        voice.listen(
            onPartial = { },
            onResult = { text ->
                listening = false
                if (text.isNotBlank()) send(text, true, true)
            },
            onFail = { listening = false }
        )
    }
}
