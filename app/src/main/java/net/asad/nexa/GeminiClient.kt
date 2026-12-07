package net.asad.nexa

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

object GeminiClient {

    data class Call(val name: String, val args: JSONObject)

    sealed class Result {
        data class Ok(val content: JSONObject?, val text: String, val calls: List<Call>) : Result()
        data class Fail(val message: String, val retryAfterMs: Long = 0L) : Result()
    }

    private const val BASE = "https://generativelanguage.googleapis.com/v1beta/models"

    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    suspend fun generate(
        prefs: Prefs,
        contents: JSONArray,
        system: String,
        tools: JSONArray?
    ): Result = withContext(Dispatchers.IO) {
        val keys = prefs.keys
        if (keys.isEmpty()) {
            return@withContext Result.Fail("No API key yet. Open Settings and add a free Gemini key.")
        }
        val start = prefs.activeKey.coerceIn(0, keys.size - 1)
        val bodyJson = JSONObject()
            .put("contents", contents)
            .put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system)))
            )
            .put("generationConfig", JSONObject().put("temperature", prefs.temperature.toDouble()))
        if (tools != null) bodyJson.put("tools", tools)
        val body = bodyJson.toString().toRequestBody("application/json".toMediaType())

        var lastError = "All keys are busy. Please try again in a minute."
        var limited = false

        for (i in keys.indices) {
            val idx = (start + i) % keys.size
            val key = keys[idx]
            val wait = prefs.cooldownLeftMs(key)
            if (wait > 0) {
                limited = true
                lastError = "All keys reached their limit. Retry in ${wait / 1000 + 1}s."
                continue
            }
            try {
                val req = Request.Builder()
                    .url("$BASE/${prefs.model.trim()}:generateContent")
                    .header("x-goog-api-key", key)
                    .post(body)
                    .build()
                http.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    when {
                        resp.isSuccessful -> {
                            val parsed = parse(raw)
                            prefs.addTokens(key, parsed.second)
                            prefs.activeKey = idx
                            return@withContext parsed.first
                        }
                        resp.code == 429 -> {
                            prefs.setCooldown(key, 65_000L)
                            limited = true
                            lastError = "Key ${idx + 1} hit its limit."
                        }
                        resp.code == 403 || (resp.code == 400 && raw.contains("API key", ignoreCase = true)) -> {
                            prefs.setCooldown(key, 600_000L)
                            lastError = "Key ${idx + 1} is invalid or blocked."
                        }
                        resp.code == 404 -> {
                            return@withContext Result.Fail("Model '${prefs.model}' was not found. Pick another model in Settings.")
                        }
                        resp.code == 400 -> {
                            return@withContext Result.Fail("Bad request: " + errorMsg(raw))
                        }
                        else -> {
                            lastError = "Server error ${resp.code}. Trying the next key."
                        }
                    }
                    Unit
                }
            } catch (e: IOException) {
                return@withContext Result.Fail("Network problem: ${e.message ?: "check your internet"}")
            } catch (e: JSONException) {
                return@withContext Result.Fail("Unexpected reply from Gemini.")
            }
        }
        val soonest = keys.minOf { prefs.cooldownLeftMs(it) }
        if (limited) Result.Fail(lastError, soonest + 1000L) else Result.Fail(lastError)
    }

    private fun parse(raw: String): Pair<Result.Ok, Int> {
        val j = JSONObject(raw)
        val tokens = j.optJSONObject("usageMetadata")?.optInt("totalTokenCount", 0) ?: 0
        val cands = j.optJSONArray("candidates")
        var content: JSONObject? = null
        val sb = StringBuilder()
        val calls = ArrayList<Call>()
        if (cands != null && cands.length() > 0) {
            content = cands.getJSONObject(0).optJSONObject("content")
            val parts = content?.optJSONArray("parts")
            if (parts != null) {
                for (k in 0 until parts.length()) {
                    val p = parts.getJSONObject(k)
                    val fc = p.optJSONObject("functionCall")
                    if (fc != null) {
                        calls.add(Call(fc.optString("name"), fc.optJSONObject("args") ?: JSONObject()))
                    } else if (!p.optBoolean("thought", false)) {
                        sb.append(p.optString("text", ""))
                    }
                }
            }
        }
        if (content != null && content.optString("role").isEmpty()) {
            content.put("role", "model")
        }
        var text = sb.toString()
        if (text.isBlank() && calls.isEmpty()) {
            val block = j.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
            text = if (block.isNotEmpty()) "That request was blocked ($block)." else ""
        }
        return Pair(Result.Ok(content, text, calls), tokens)
    }

    private fun errorMsg(raw: String): String =
        runCatching { JSONObject(raw).getJSONObject("error").getString("message") }
            .getOrElse { raw.take(200) }

    suspend fun listModels(prefs: Prefs, method: String = "generateContent"): List<String> = withContext(Dispatchers.IO) {
        val key = prefs.keys.firstOrNull() ?: return@withContext emptyList<String>()
        try {
            val req = Request.Builder()
                .url("$BASE?pageSize=200")
                .header("x-goog-api-key", key)
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList<String>()
                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("models")
                    ?: return@withContext emptyList<String>()
                val out = ArrayList<String>()
                for (i in 0 until arr.length()) {
                    val m = arr.getJSONObject(i)
                    val methods = m.optJSONArray("supportedGenerationMethods")
                    var gen = false
                    if (methods != null) {
                        for (k in 0 until methods.length()) {
                            if (methods.getString(k) == method) gen = true
                        }
                    }
                    val name = m.optString("name").removePrefix("models/")
                    if (gen && name.startsWith("gemini")) out.add(name)
                }
                out.sorted()
            }
        } catch (e: Exception) {
            emptyList<String>()
        }
    }
}
