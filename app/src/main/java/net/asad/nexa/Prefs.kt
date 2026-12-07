package net.asad.nexa

import android.content.Context
import org.json.JSONArray
import java.time.LocalDate

class Prefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("nexa_prefs", Context.MODE_PRIVATE)

    var unlocked: Boolean
        get() = sp.getBoolean("unlocked", false)
        set(v) { sp.edit().putBoolean("unlocked", v).apply() }

    var userName: String
        get() = sp.getString("userName", "") ?: ""
        set(v) { sp.edit().putString("userName", v).apply() }

    var assistantName: String
        get() = sp.getString("assistantName", "Nexa") ?: "Nexa"
        set(v) { sp.edit().putString("assistantName", v).apply() }

    var model: String
        get() = sp.getString("model", "gemini-2.5-flash") ?: "gemini-2.5-flash"
        set(v) { sp.edit().putString("model", v).apply() }

    var replyLang: String
        get() = sp.getString("replyLang", "English") ?: "English"
        set(v) { sp.edit().putString("replyLang", v).apply() }

    var askBefore: Boolean
        get() = sp.getBoolean("askBefore", false)
        set(v) { sp.edit().putBoolean("askBefore", v).apply() }

    var temperature: Float
        get() = sp.getFloat("temperature", 0.7f)
        set(v) { sp.edit().putFloat("temperature", v).apply() }

    var maxSteps: Int
        get() = sp.getInt("maxSteps", 15)
        set(v) { sp.edit().putInt("maxSteps", v).apply() }

    var customPrompt: String
        get() = sp.getString("customPrompt", "") ?: ""
        set(v) { sp.edit().putString("customPrompt", v).apply() }

    var voiceLang: String
        get() = sp.getString("voiceLang", "en-US") ?: "en-US"
        set(v) { sp.edit().putString("voiceLang", v).apply() }

    var speakReplies: Boolean
        get() = sp.getBoolean("speakReplies", false)
        set(v) { sp.edit().putBoolean("speakReplies", v).apply() }

    var speechRate: Float
        get() = sp.getFloat("speechRate", 1.0f)
        set(v) { sp.edit().putFloat("speechRate", v).apply() }

    var bubble: Boolean
        get() = sp.getBoolean("bubble", false)
        set(v) { sp.edit().putBoolean("bubble", v).apply() }

    var currentChatId: String
        get() = sp.getString("currentChatId", "") ?: ""
        set(v) { sp.edit().putString("currentChatId", v).apply() }

    var activeKey: Int
        get() = sp.getInt("activeKey", 0)
        set(v) { sp.edit().putInt("activeKey", v).apply() }

    var keys: List<String>
        get() {
            val a = JSONArray(sp.getString("keys", "[]"))
            return List(a.length()) { a.getString(it) }
        }
        set(v) { sp.edit().putString("keys", JSONArray(v).toString()).apply() }

    var liveModel: String
        get() = sp.getString("liveModel", "gemini-3.8-live") ?: "gemini-3.8-live"
        set(v) { sp.edit().putString("liveModel", v).apply() }

    var liveVoice: String
        get() = sp.getString("liveVoice", "Puck") ?: "Puck"
        set(v) { sp.edit().putString("liveVoice", v).apply() }

    var echoGuard: Boolean
        get() = sp.getBoolean("echoGuard", true)
        set(v) { sp.edit().putBoolean("echoGuard", v).apply() }

    var bubbleLive: Boolean
        get() = sp.getBoolean("bubbleLive", true)
        set(v) { sp.edit().putBoolean("bubbleLive", v).apply() }

    var liveSearch: Boolean
        get() = sp.getBoolean("liveSearch", true)
        set(v) { sp.edit().putBoolean("liveSearch", v).apply() }

    var updateLink: String
        get() = sp.getString("updateLink", "") ?: ""
        set(v) { sp.edit().putString("updateLink", v).apply() }

    var memory: List<String>
        get() {
            val a = JSONArray(sp.getString("memory", "[]"))
            return List(a.length()) { a.getString(it) }
        }
        set(v) { sp.edit().putString("memory", JSONArray(v).toString()).apply() }

    fun liveSecondsToday(): Int = sp.getInt("live_${LocalDate.now()}", 0)

    fun addLiveSeconds(n: Int) {
        sp.edit().putInt("live_${LocalDate.now()}", liveSecondsToday() + n).apply()
    }

    private fun today(): String = LocalDate.now().toString()

    fun tokensToday(key: String): Int = sp.getInt("tok_${today()}_${key.hashCode()}", 0)

    fun addTokens(key: String, n: Int) {
        sp.edit().putInt("tok_${today()}_${key.hashCode()}", tokensToday(key) + n).apply()
    }

    fun totalTokensToday(): Int = keys.sumOf { tokensToday(it) }

    fun cooldownLeftMs(key: String): Long {
        val until = sp.getLong("cd_${key.hashCode()}", 0L)
        return (until - System.currentTimeMillis()).coerceAtLeast(0L)
    }

    fun setCooldown(key: String, ms: Long) {
        sp.edit().putLong("cd_${key.hashCode()}", System.currentTimeMillis() + ms).apply()
    }

    fun perm(id: String): Boolean = sp.getBoolean("perm_$id", false)

    fun setPerm(id: String, v: Boolean) {
        sp.edit().putBoolean("perm_$id", v).apply()
    }
}
