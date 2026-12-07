package net.asad.nexa

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Observable state of the live call (read by the UI). */
object LiveState {
    var active by mutableStateOf(false)
    var status by mutableStateOf("Ready")
    var level by mutableStateOf(0f)
    var muted by mutableStateOf(false)
    var speaker by mutableStateOf(true)
    var speaking by mutableStateOf(false)
    var seconds by mutableStateOf(0)
    var userLine by mutableStateOf("")
    var modelLine by mutableStateOf("")
    var lastTool by mutableStateOf("")
    var error by mutableStateOf("")
}

/**
 * Real-time voice call with Gemini Live API.
 * Streams microphone audio (16 kHz PCM) up and plays the model's voice (24 kHz PCM) back,
 * with barge-in, tool calling (phone control) and automatic reconnect.
 */
object Live {
    private const val WS_URL =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"

    private val http = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile private var running = false
    @Volatile private var ready = false
    @Volatile private var ws: WebSocket? = null
    @Volatile private var gen = 0
    @Volatile private var playEndMs = 0L

    private var resumeHandle: String? = null
    private var keyIdx = 0
    private var attempts = 0
    private var modelFixTried = false
    private var startMs = 0L
    private var tickJob: Job? = null

    private val userBuf = StringBuilder()
    private val modelBuf = StringBuilder()

    private var micThread: Thread? = null
    private var playThread: Thread? = null
    private var track: AudioTrack? = null
    private val playQueue = LinkedBlockingQueue<ByteArray>()
    private var focusReq: AudioFocusRequest? = null
    private var prevMode = AudioManager.MODE_NORMAL

    // ---------- start / stop ----------

    /** Returns an error message, or null when the call service was started. */
    fun requestStart(ctx: Context): String? {
        if (LiveState.active) return null
        if (Engine.prefs.keys.isEmpty()) return "Add a Gemini API key first (Settings)."
        if (!Perms.micGranted(ctx)) return "Microphone permission needed (Settings > Access & permissions)."
        return try {
            ContextCompat.startForegroundService(ctx, Intent(ctx, LiveService::class.java))
            null
        } catch (e: Exception) {
            "Android blocked starting the call from the background. Open Nexa and start the call from the Live screen."
        }
    }

    fun begin(ctx: Context) {
        if (running) return
        running = true
        ready = false
        attempts = 0
        modelFixTried = false
        resumeHandle = null
        userBuf.setLength(0)
        modelBuf.setLength(0)
        playQueue.clear()
        playEndMs = 0L
        LiveState.active = true
        LiveState.status = "Connecting…"
        LiveState.error = ""
        LiveState.seconds = 0
        LiveState.userLine = ""
        LiveState.modelLine = ""
        LiveState.lastTool = ""
        LiveState.muted = false
        LiveState.level = 0f
        startMs = System.currentTimeMillis()
        setupAudio(ctx)
        tickJob = scope.launch {
            while (running) {
                delay(1000L)
                LiveState.seconds = ((System.currentTimeMillis() - startMs) / 1000L).toInt()
            }
        }
        connect()
    }

    @Synchronized
    fun end(reason: String?) {
        if (!running && !LiveState.active) return
        running = false
        ready = false
        gen++
        try {
            ws?.close(1000, "bye")
        } catch (e: Exception) {
            // ignore
        }
        ws = null
        tickJob?.cancel()
        tickJob = null
        micThread = null
        flushTurn()
        playQueue.clear()
        try {
            track?.stop()
            track?.release()
        } catch (e: Exception) {
            // ignore
        }
        track = null
        playThread = null
        restoreAudio()
        Engine.prefs.addLiveSeconds(LiveState.seconds)
        LiveState.active = false
        LiveState.speaking = false
        LiveState.level = 0f
        LiveState.status = reason ?: "Call ended"
        if (reason != null) LiveState.error = reason
        try {
            Engine.app.stopService(Intent(Engine.app, LiveService::class.java))
        } catch (e: Exception) {
            // ignore
        }
    }

    // ---------- audio plumbing ----------

    private fun audioManager(): AudioManager =
        Engine.app.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private fun routeAudio(speaker: Boolean) {
        val am = audioManager()
        if (Build.VERSION.SDK_INT >= 31) {
            val wanted = if (speaker) AudioDeviceInfo.TYPE_BUILTIN_SPEAKER else AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
            val dev = am.availableCommunicationDevices.firstOrNull { it.type == wanted }
            if (dev != null) {
                am.setCommunicationDevice(dev)
                return
            }
        }
        am.isSpeakerphoneOn = speaker
    }

    fun setSpeaker(on: Boolean) {
        LiveState.speaker = on
        try {
            routeAudio(on)
        } catch (e: Exception) {
            // ignore
        }
    }

    private fun headsetConnected(): Boolean {
        val am = audioManager()
        for (d in am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            when (d.type) {
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_USB_HEADSET -> return true
            }
        }
        return false
    }

    private fun setupAudio(ctx: Context) {
        val am = audioManager()
        prevMode = am.mode
        am.mode = AudioManager.MODE_IN_COMMUNICATION
        try {
            routeAudio(LiveState.speaker)
        } catch (e: Exception) {
            // ignore
        }
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener { change ->
                    if (change == AudioManager.AUDIOFOCUS_LOSS) {
                        end("Call ended: another app took the audio.")
                    }
                }
                .build()
            am.requestAudioFocus(req)
            focusReq = req
        } catch (e: Exception) {
            // ignore
        }

        val minBuf = AudioTrack.getMinBufferSize(24000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(24000)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(max(minBuf, 24000))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        t.play()
        track = t

        val th = Thread {
            while (running) {
                val chunk = try {
                    playQueue.poll(200, TimeUnit.MILLISECONDS)
                } catch (e: InterruptedException) {
                    null
                }
                if (chunk == null) {
                    LiveState.speaking = System.currentTimeMillis() < playEndMs
                    continue
                }
                LiveState.speaking = true
                var off = 0
                while (off < chunk.size && running) {
                    val tr = track ?: break
                    val n = tr.write(chunk, off, min(1920, chunk.size - off))
                    if (n <= 0) break
                    off += n
                }
            }
        }
        th.isDaemon = true
        th.start()
        playThread = th
    }

    private fun restoreAudio() {
        try {
            val am = audioManager()
            if (Build.VERSION.SDK_INT >= 31) {
                am.clearCommunicationDevice()
            } else {
                am.isSpeakerphoneOn = false
            }
            am.mode = prevMode
            val f = focusReq
            if (f != null) am.abandonAudioFocusRequest(f)
            focusReq = null
        } catch (e: Exception) {
            // ignore
        }
    }

    private fun flushPlayback() {
        playQueue.clear()
        playEndMs = 0L
        try {
            track?.pause()
            track?.flush()
            track?.play()
        } catch (e: Exception) {
            // ignore
        }
        LiveState.speaking = false
    }

    private fun enqueueAudio(b64: String) {
        val bytes = try {
            Base64.decode(b64, Base64.DEFAULT)
        } catch (e: IllegalArgumentException) {
            return
        }
        if (bytes.isEmpty()) return
        playQueue.offer(bytes)
        val now = System.currentTimeMillis()
        playEndMs = max(now, playEndMs) + bytes.size / 48L
    }

    private fun startMic() {
        if (micThread != null) return
        val ctx = Engine.app
        if (!Perms.micGranted(ctx)) {
            end("Microphone permission is missing.")
            return
        }
        val minBuf = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                16000,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                max(minBuf, 6400)
            )
        } catch (e: Exception) {
            null
        }
        if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) {
            end("Could not open the microphone.")
            return
        }
        try {
            AcousticEchoCanceler.create(rec.audioSessionId)?.setEnabled(true)
            NoiseSuppressor.create(rec.audioSessionId)?.setEnabled(true)
        } catch (e: Exception) {
            // not available on this device
        }
        val th = Thread {
            try {
                rec.startRecording()
                val buf = ByteArray(1600)
                var headset = headsetConnected()
                var loops = 0
                while (running) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n < 0) break
                    if (n == 0) continue
                    loops++
                    if (loops % 40 == 0) headset = headsetConnected()

                    var sum = 0.0
                    var i = 0
                    while (i + 1 < n) {
                        val s = ((buf[i + 1].toInt() shl 8) or (buf[i].toInt() and 0xFF)).toShort().toInt()
                        sum += (s * s).toDouble()
                        i += 2
                    }
                    val rms = sqrt(sum / max(1, n / 2))
                    LiveState.level = min(1f, (rms / 6000.0).toFloat())

                    val guard = Engine.prefs.echoGuard && !headset &&
                        System.currentTimeMillis() < playEndMs + 350L
                    if (ready && !LiveState.muted && !guard) {
                        val b64 = Base64.encodeToString(buf, 0, n, Base64.NO_WRAP)
                        ws?.send(
                            "{\"realtimeInput\":{\"audio\":{\"data\":\"" + b64 +
                                "\",\"mimeType\":\"audio/pcm;rate=16000\"}}}"
                        )
                    }
                }
            } catch (e: Exception) {
                // ignore
            } finally {
                try {
                    rec.stop()
                } catch (e: Exception) {
                    // ignore
                }
                rec.release()
                micThread = null
            }
        }
        th.isDaemon = true
        micThread = th
        th.start()
    }

    // ---------- websocket ----------

    private fun currentKey(): String? {
        val keys = Engine.prefs.keys
        if (keys.isEmpty()) return null
        return keys[keyIdx.coerceIn(0, keys.size - 1)]
    }

    private fun connect() {
        if (!running) return
        val keys = Engine.prefs.keys
        if (keys.isEmpty()) {
            end("No API key.")
            return
        }
        var chosen = -1
        for (i in keys.indices) {
            val idx = (keyIdx + i) % keys.size
            if (Engine.prefs.cooldownLeftMs(keys[idx]) == 0L) {
                chosen = idx
                break
            }
        }
        if (chosen == -1) {
            end("All API keys are at their limit. Try again in a minute.")
            return
        }
        keyIdx = chosen
        gen++
        val myGen = gen
        ready = false
        LiveState.status = if (resumeHandle != null) "Reconnecting…" else "Connecting…"
        val req = Request.Builder().url(WS_URL + "?key=" + keys[chosen]).build()
        ws = http.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (myGen != gen) return
                webSocket.send(buildSetup().toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handle(text, myGen)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                handle(bytes.utf8(), myGen)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                try {
                    webSocket.close(1000, null)
                } catch (e: Exception) {
                    // ignore
                }
                dropped(myGen, code, reason)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                dropped(myGen, response?.code ?: -1, t.message ?: "")
            }
        })
    }

    private fun dropped(myGen: Int, code: Int, reason: String) {
        if (!running || myGen != gen) return
        gen++
        ready = false
        val keys = Engine.prefs.keys
        val key = currentKey()
        val r = reason.lowercase()
        var modelProblem = false
        if (key != null) {
            if (code == 429 || r.contains("quota") || r.contains("exhausted") || r.contains("rate limit")) {
                Engine.prefs.setCooldown(key, 65_000L)
                keyIdx = (keyIdx + 1) % max(1, keys.size)
            } else if (code == 401 || code == 403 || r.contains("api key") || r.contains("permission")) {
                Engine.prefs.setCooldown(key, 600_000L)
                keyIdx = (keyIdx + 1) % max(1, keys.size)
            } else if (r.contains("not found") || r.contains("not supported") || r.contains("model")) {
                modelProblem = true
            }
        }
        attempts++
        if (modelProblem && !modelFixTried) {
            modelFixTried = true
            LiveState.status = "Finding a live model…"
            scope.launch {
                val m = detectLiveModel()
                if (m != null) Engine.prefs.liveModel = m
                main.post { if (running) connect() }
            }
            return
        }
        if (attempts > 4) {
            end("Call dropped. " + reason.take(140) + " If live calls do not work on your key, use the classic voice agent.")
            return
        }
        LiveState.status = "Reconnecting…"
        main.postDelayed({ if (running) connect() }, 900L)
    }

    private suspend fun detectLiveModel(): String? {
        val list = GeminiClient.listModels(Engine.prefs, "bidiGenerateContent")
            .filter { !it.contains("translate") }
        return list.firstOrNull { it.contains("live") && it.contains("flash") }
            ?: list.firstOrNull { it.contains("live") }
            ?: list.firstOrNull()
    }

    private fun buildSetup(): JSONObject {
        val p = Engine.prefs
        val voice = JSONObject().put(
            "voiceConfig",
            JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", p.liveVoice))
        )
        val genCfg = JSONObject()
            .put("responseModalities", JSONArray().put("AUDIO"))
            .put("speechConfig", voice)
        val tools = JSONArray()
        if (p.liveSearch) tools.put(JSONObject().put("googleSearch", JSONObject()))
        tools.put(Tools.declarations(p.liveModel.contains("3.8")).getJSONObject(0))
        val resumption = JSONObject()
        val h = resumeHandle
        if (h != null) resumption.put("handle", h)
        val setup = JSONObject()
            .put("model", "models/" + p.liveModel.trim())
            .put("generationConfig", genCfg)
            .put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", Engine.liveSystem())))
            )
            .put("tools", tools)
            .put("inputAudioTranscription", JSONObject())
            .put("outputAudioTranscription", JSONObject())
            .put("sessionResumption", resumption)
            .put("contextWindowCompression", JSONObject().put("slidingWindow", JSONObject()))
        return JSONObject().put("setup", setup)
    }

    private fun handle(raw: String, myGen: Int) {
        if (myGen != gen || !running) return
        val j = try {
            JSONObject(raw)
        } catch (e: JSONException) {
            return
        }
        if (j.has("setupComplete")) {
            ready = true
            attempts = 0
            LiveState.status = "Live — just speak"
            startMic()
            return
        }
        val upd = j.optJSONObject("sessionResumptionUpdate")
        if (upd != null && upd.optBoolean("resumable", false)) {
            val h = upd.optString("newHandle", "")
            if (h.isNotEmpty()) resumeHandle = h
        }
        val sc = j.optJSONObject("serverContent")
        if (sc != null) onServerContent(sc)
        val tc = j.optJSONObject("toolCall")
        if (tc != null) onToolCall(tc, myGen)
    }

    private fun onServerContent(sc: JSONObject) {
        if (sc.optBoolean("interrupted", false)) {
            flushPlayback()
        }
        val inT = sc.optJSONObject("inputTranscription")?.optString("text", "").orEmpty()
        if (inT.isNotEmpty()) {
            if (userBuf.isEmpty()) {
                LiveState.modelLine = ""
            }
            userBuf.append(inT)
            LiveState.userLine = userBuf.toString().trim()
        }
        val outT = sc.optJSONObject("outputTranscription")?.optString("text", "").orEmpty()
        if (outT.isNotEmpty()) {
            modelBuf.append(outT)
            LiveState.modelLine = modelBuf.toString().trim()
        }
        val parts = sc.optJSONObject("modelTurn")?.optJSONArray("parts")
        if (parts != null) {
            for (k in 0 until parts.length()) {
                val d = parts.getJSONObject(k).optJSONObject("inlineData") ?: continue
                val b64 = d.optString("data", "")
                if (b64.isNotEmpty()) enqueueAudio(b64)
            }
        }
        if (sc.optBoolean("turnComplete", false)) {
            flushTurn()
        }
    }

    private fun flushTurn() {
        val u = userBuf.toString().trim()
        val m = modelBuf.toString().trim()
        userBuf.setLength(0)
        modelBuf.setLength(0)
        if (u.isEmpty() && m.isEmpty()) return
        main.post {
            if (u.isNotEmpty()) Engine.messages.add(UiMsg(Kind.USER, u))
            if (m.isNotEmpty()) Engine.messages.add(UiMsg(Kind.MODEL, m))
            Engine.persist()
        }
    }

    private fun postTool(text: String) {
        LiveState.lastTool = text
        main.post { Engine.messages.add(UiMsg(Kind.TOOL, text)) }
    }

    private fun onToolCall(tc: JSONObject, myGen: Int) {
        val calls = tc.optJSONArray("functionCalls") ?: return
        val list = ArrayList<Triple<String, String, JSONObject>>()
        for (i in 0 until calls.length()) {
            val c = calls.getJSONObject(i)
            list.add(Triple(c.optString("id"), c.optString("name"), c.optJSONObject("args") ?: JSONObject()))
        }
        if (list.isEmpty()) return
        LiveState.status = "Working…"
        scope.launch {
            val responses = JSONArray()
            for ((id, name, args) in list) {
                postTool("▶ " + Tools.describe(name, args))
                val res = Tools.execute(name, args, interactive = false)
                postTool((if (res.ok) "✓ " else "✗ ") + res.text.replace("\n", " ").take(160))
                val body = JSONObject().put(if (res.ok) "result" else "error", res.text.take(6000))
                responses.put(JSONObject().put("id", id).put("name", name).put("response", body))
            }
            if (running && myGen == gen) {
                ws?.send(
                    JSONObject().put("toolResponse", JSONObject().put("functionResponses", responses)).toString()
                )
                LiveState.status = "Live — just speak"
            }
        }
    }
}
