package net.asad.nexa

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class Kind { USER, MODEL, TOOL, ERROR }

data class UiMsg(val kind: Kind, val text: String)

object ChatStore {
    data class Meta(val id: String, val title: String, val updated: Long)

    private fun dir(ctx: Context): File {
        val d = File(ctx.filesDir, "chats")
        if (!d.exists()) d.mkdirs()
        return d
    }

    fun list(ctx: Context): List<Meta> {
        val out = ArrayList<Meta>()
        val files = dir(ctx).listFiles() ?: return out
        for (f in files) {
            try {
                val o = JSONObject(f.readText())
                out.add(Meta(o.getString("id"), o.optString("title", "Chat"), o.optLong("updated", 0L)))
            } catch (e: Exception) {
                // skip broken file
            }
        }
        return out.sortedByDescending { it.updated }
    }

    fun load(ctx: Context, id: String): List<UiMsg>? {
        val f = File(dir(ctx), "$id.json")
        if (!f.exists()) return null
        return try {
            val o = JSONObject(f.readText())
            val arr = o.getJSONArray("msgs")
            val out = ArrayList<UiMsg>()
            for (i in 0 until arr.length()) {
                val m = arr.getJSONObject(i)
                out.add(UiMsg(Kind.valueOf(m.getString("k")), m.getString("t")))
            }
            out
        } catch (e: Exception) {
            null
        }
    }

    fun save(ctx: Context, id: String, msgs: List<UiMsg>) {
        val title = msgs.firstOrNull { it.kind == Kind.USER }?.text?.take(40) ?: "New chat"
        val arr = JSONArray()
        for (m in msgs) {
            arr.put(JSONObject().put("k", m.kind.name).put("t", m.text))
        }
        val o = JSONObject()
            .put("id", id)
            .put("title", title)
            .put("updated", System.currentTimeMillis())
            .put("msgs", arr)
        File(dir(ctx), "$id.json").writeText(o.toString())
    }

    fun delete(ctx: Context, id: String) {
        File(dir(ctx), "$id.json").delete()
    }

    fun deleteAll(ctx: Context) {
        dir(ctx).listFiles()?.forEach { it.delete() }
    }
}
