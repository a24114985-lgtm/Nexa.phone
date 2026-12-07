package net.asad.nexa

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

class Voice(private val ctx: Context) {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var recognizer: SpeechRecognizer? = null

    init {
        tts = TextToSpeech(ctx) { status ->
            ttsReady = (status == TextToSpeech.SUCCESS)
        }
    }

    private fun applyVoiceSettings() {
        val loc = Locale.forLanguageTag(Engine.prefs.voiceLang)
        val r = tts?.setLanguage(loc)
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.setLanguage(Locale.US)
        }
        tts?.setSpeechRate(Engine.prefs.speechRate)
    }

    private fun clean(text: String): String =
        text.replace(Regex("[*_`#>~|]"), "").replace(Regex("\\s+"), " ").trim().take(3500)

    suspend fun speakSuspend(text: String) {
        val t = clean(text)
        if (!ttsReady || t.isEmpty()) return
        withTimeoutOrNull(90_000L) {
            suspendCancellableCoroutine<Unit> { cont ->
                val id = "u" + System.nanoTime()
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                    }

                    override fun onDone(utteranceId: String?) {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (cont.isActive) cont.resume(Unit)
                    }
                })
                applyVoiceSettings()
                val res = tts?.speak(t, TextToSpeech.QUEUE_FLUSH, null, id)
                if (res != TextToSpeech.SUCCESS && cont.isActive) cont.resume(Unit)
                cont.invokeOnCancellation { tts?.stop() }
            }
        }
    }

    fun stopSpeaking() {
        tts?.stop()
    }

    fun listen(
        onPartial: (String) -> Unit,
        onResult: (String) -> Unit,
        onFail: (Int) -> Unit
    ) {
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            onFail(-1)
            return
        }
        stopListening()
        val r = SpeechRecognizer.createSpeechRecognizer(ctx)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
            }

            override fun onBeginningOfSpeech() {
            }

            override fun onRmsChanged(rmsdB: Float) {
            }

            override fun onBufferReceived(buffer: ByteArray?) {
            }

            override fun onEndOfSpeech() {
            }

            override fun onError(error: Int) {
                onFail(error)
            }

            override fun onResults(results: Bundle?) {
                val t = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                onResult(t)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val t = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (t.isNotEmpty()) onPartial(t)
            }

            override fun onEvent(eventType: Int, params: Bundle?) {
            }
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Engine.prefs.voiceLang)
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        r.startListening(i)
    }

    fun stopListening() {
        val r = recognizer
        recognizer = null
        if (r != null) {
            try {
                r.cancel()
                r.destroy()
            } catch (e: Exception) {
                // ignore
            }
        }
    }
}
