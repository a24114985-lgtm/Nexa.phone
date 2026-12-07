package net.asad.nexa

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val GUIDE = listOf(
    "What is Nexa?" to
        "Nexa is your personal AI assistant powered by Google Gemini. You can chat with it, talk to it, and let it operate your phone for you: calls, messages, apps, settings, screen taps and more.",

    "1. First-time setup" to
        "1) Settings > Gemini API keys: paste a free key from aistudio.google.com/apikey (you can add several; Nexa switches automatically when one runs out).\n" +
        "2) Settings > Access & permissions: switch on what Nexa may do, tap \"Grant all Android permissions\", then enable Accessibility and Notification access.\n" +
        "3) Optional but recommended: allow \"Display over other apps\" and \"Unrestricted battery\".",

    "Accessibility greyed out?" to
        "On Android 13+ open App info > three dots > \"Allow restricted settings\", then go back to Accessibility and enable Nexa. This is an Android rule for apps installed from an APK.",

    "2. Three ways to talk" to
        "➤ Send: normal chat, no phone control (fast and cheap).\n" +
        "⚡ Task: Nexa uses its tools to actually do things on your phone, step by step, and you can watch every step.\n" +
        "🎤 Live call: talk to Nexa like a real phone call. You can interrupt it anytime, and it can do tasks while you talk.",

    "Live call (real-time agent)" to
        "Tap the 🎤 button, then \"Start live call\". Nexa listens continuously and answers instantly in her own voice, in the language you speak (Urdu, English, Arabic and more). Interrupt her by talking.\n" +
        "• The call keeps running if you press Home, open another app, or swipe Nexa away. A notification with \"End call\" stays on screen.\n" +
        "• With the floating bubble on, tap the bubble from any app to start or end a call.\n" +
        "• Nexa can use Google Search for news and current facts, and remembers lasting facts you tell her (see Settings > Nexa memory).\n" +
        "• Use headphones for the best result. On the speaker, \"Echo guard\" mutes the mic while Nexa speaks so she does not hear herself.\n" +
        "• Live calls use the Gemini Live API. If it does not work on your key, use \"classic voice agent\" on the Live screen.",

    "3. What Nexa can do" to
        "• Calls: call, answer, end, recent calls\n" +
        "• Messages: send SMS, read SMS, reply to WhatsApp/other notifications\n" +
        "• Apps: open any app, press back/home/recents, tap, swipe, scroll, type\n" +
        "• Screen: read what is on screen, take screenshots and understand them\n" +
        "• System: flashlight, volume, brightness, ringer mode, media keys, alarms, timers, calendar, settings pages\n" +
        "• Web: open links, search Google, Maps, email drafts\n" +
        "• Info: battery, network, time, last known location",

    "4. Example commands" to
        "• \"Call Ali\"\n• \"Send SMS to Mom: I will be late\"\n• \"Open YouTube and search for Quran recitation\"\n• \"Set an alarm for 5:15 AM\"\n• \"Read my notifications and reply to the WhatsApp one: ok\"\n• \"Take a screenshot and tell me what is on it\"\n• \"Turn the flashlight on\"\n• \"Set media volume to 40 percent\"",

    "5. Floating bubble" to
        "Settings > Background > Floating Nexa bubble. A small Nexa logo floats over every app. Tap it, say a command, and Nexa does it. Tap it again while it is working to stop. Drag it anywhere.",

    "6. Models and keys" to
        "Settings > AI model: choose a preset, type any Gemini model name, or tap \"Fetch available models\" to see exactly what your key can use. Flash-Lite models are fastest and have the highest free limits; Pro models are smarter but slower.\n" +
        "Google does not tell apps the remaining quota. Nexa shows tokens used today and which key is active, and moves to the next key when a limit is hit.",

    "7. Chat history" to
        "Every conversation is saved on your phone. Tap the clock icon to open old chats, tap + for a new chat. History never leaves your device (only the messages you send are sent to Gemini).",

    "8. Privacy and safety" to
        "• You decide each permission. Switch it off and Nexa cannot use it.\n" +
        "• Settings > Safety > \"Ask before sensitive actions\" makes Nexa ask before calls, SMS, email and notification replies.\n" +
        "• Your API keys stay on your phone.\n" +
        "• Anything on your screen that Nexa reads or screenshots during a task is sent to Gemini to understand it. Do not run tasks on screens with private data unless you are comfortable with that.",

    "9. Troubleshooting" to
        "• \"BLOCKED\" in a step: the switch for that power is off in Access & permissions.\n" +
        "• \"Accessibility service is OFF\": enable it in Android settings (see above). It can switch off after an app update.\n" +
        "• App does not open in the background: allow \"Display over other apps\".\n" +
        "• Rate limit waiting: your free key hit its per-minute limit. Add another key or wait.\n" +
        "• Voice not hearing you: grant the Microphone permission and set the voice language in Settings > Voice.\n" +
        "• Wrong or old model name: pick another in Settings > AI model.",

    "10. Honest limits" to
        "• Android does not let any app silently switch Wi-Fi or Bluetooth on Android 10+. Nexa opens the settings page and taps the switch for you instead.\n" +
        "• Screenshots need Android 11 or newer.\n" +
        "• Some apps (banking, some payment apps) block screen reading for security; Nexa cannot see inside them.\n" +
        "• Speech recognition quality depends on your phone's Google speech service and language.\n" +
        "• AI can make mistakes. Check important actions, especially calls and messages."
)

@Composable
fun GuideScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().nexaHudBackground().systemBarsPadding()) {
        TopBar("Nexa guide", onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GUIDE.forEach { (title, body) ->
                Section(title) {
                    Text(body, color = NxText, fontSize = 14.sp, lineHeight = 21.sp)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
