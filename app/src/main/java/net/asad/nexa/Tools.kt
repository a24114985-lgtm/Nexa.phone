package net.asad.nexa

import android.Manifest
import android.app.Notification
import android.app.RemoteInput
import android.app.SearchManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.service.notification.StatusBarNotification
import android.telecom.TelecomManager
import android.telephony.SmsManager
import android.util.Base64
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.roundToInt

object Tools {

    class P(val name: String, val type: String, val desc: String, val required: Boolean = true)

    class Def(
        val name: String,
        val desc: String,
        val perm: String,
        val params: List<P> = emptyList(),
        val sensitive: Boolean = false
    )

    class Res(val ok: Boolean, val text: String, val image: String? = null)

    private fun ok(t: String) = Res(true, t)
    private fun err(t: String) = Res(false, t)

    private const val ACC_MSG =
        "Accessibility service is OFF. Ask the user to enable Nexa under Settings > Accessibility (Nexa > Access & permissions)."
    private const val NOTIF_MSG =
        "Notification access is OFF. Ask the user to enable it in Nexa > Access & permissions."

    private const val S = "STRING"
    private const val I = "INTEGER"
    private const val N = "NUMBER"
    private const val B = "BOOLEAN"

    val defs: List<Def> = listOf(
        Def("call", "Place a phone call to a number or a contact name.", "calls",
            listOf(P("to", S, "Phone number or contact name")), true),
        Def("end_call", "End the current phone call.", "calls"),
        Def("answer_call", "Answer the ringing phone call.", "calls"),
        Def("recent_calls", "List recent calls from the call log.", "calls",
            listOf(P("limit", I, "How many (default 5)", false))),
        Def("send_sms", "Send a text message (SMS) to a number or contact name.", "sms",
            listOf(P("to", S, "Phone number or contact name"), P("message", S, "Message text")), true),
        Def("read_sms", "Read recent received text messages.", "sms",
            listOf(P("limit", I, "How many (default 5)", false), P("from", S, "Only from this sender (optional)", false))),
        Def("find_contact", "Search contacts by name and return phone numbers.", "contacts",
            listOf(P("query", S, "Name to search"))),
        Def("read_notifications", "List current notifications with ids.", "notif",
            listOf(P("limit", I, "How many (default 8)", false))),
        Def("reply_notification", "Reply to a notification (e.g. WhatsApp) by its id from read_notifications.", "notif",
            listOf(P("id", I, "Notification id"), P("message", S, "Reply text")), true),
        Def("dismiss_notification", "Dismiss a notification by id.", "notif",
            listOf(P("id", I, "Notification id"))),
        Def("open_app", "Open an installed app by its name (e.g. YouTube, WhatsApp, Settings).", "apps",
            listOf(P("name", S, "App name"))),
        Def("list_apps", "List installed apps (to find exact names).", "apps",
            listOf(P("filter", S, "Optional text filter", false))),
        Def("press_button", "Press a system button: back, home, recents, notifications, quick_settings, power_menu, lock_screen.", "apps",
            listOf(P("button", S, "Which button"))),
        Def("read_screen", "Read the visible screen: elements with text, flags and tap coordinates. Use before tapping.", "screen"),
        Def("take_screenshot", "Take a screenshot, save it to Pictures/Nexa and look at it.", "screen"),
        Def("tap_text", "Tap the on-screen element whose text or description contains this text.", "apps",
            listOf(P("text", S, "Text to find"))),
        Def("tap_xy", "Tap at screen coordinates (from read_screen).", "apps",
            listOf(P("x", I, "X"), P("y", I, "Y"), P("duration_ms", I, "Press time; use 700+ for long press", false))),
        Def("swipe", "Swipe from one point to another.", "apps",
            listOf(P("x1", I, "Start X"), P("y1", I, "Start Y"), P("x2", I, "End X"), P("y2", I, "End Y"), P("duration_ms", I, "Default 350", false))),
        Def("scroll", "Scroll the screen: down (see more below), up, left, right.", "apps",
            listOf(P("direction", S, "down, up, left or right"))),
        Def("type_text", "Type text into the focused or first text field. Set submit=true to press enter/search.", "apps",
            listOf(P("text", S, "Text to type"), P("submit", B, "Press enter after typing", false))),
        Def("open_settings", "Open a system settings page: wifi, bluetooth, airplane, display, sound, battery, apps, location, nfc, hotspot, date, accessibility, storage, main.", "system",
            listOf(P("page", S, "Settings page name"))),
        Def("set_flashlight", "Turn the flashlight on or off.", "system",
            listOf(P("on", B, "true = on"))),
        Def("set_volume", "Set volume percent for media, ring, alarm or notification.", "system",
            listOf(P("stream", S, "media, ring, alarm or notification"), P("percent", I, "0-100"))),
        Def("set_brightness", "Set screen brightness percent (needs Modify system settings access).", "system",
            listOf(P("percent", I, "0-100"))),
        Def("set_ringer_mode", "Set ringer mode: normal, vibrate or silent.", "system",
            listOf(P("mode", S, "normal, vibrate or silent"))),
        Def("media_control", "Control media playback: play_pause, next, previous, stop.", "system",
            listOf(P("action", S, "Action"))),
        Def("set_alarm", "Set an alarm at a time (24h clock).", "system",
            listOf(P("hour", I, "0-23"), P("minute", I, "0-59"), P("label", S, "Label", false))),
        Def("set_timer", "Start a countdown timer.", "system",
            listOf(P("seconds", I, "Duration in seconds"), P("label", S, "Label", false))),
        Def("add_calendar_event", "Open a new calendar event form. Start time format: 2026-12-31T18:30.", "system",
            listOf(P("title", S, "Title"), P("start", S, "Start, ISO local time"), P("duration_minutes", I, "Default 60", false))),
        Def("device_status", "Get time, battery, charging and network status.", "system"),
        Def("set_clipboard", "Copy text to the clipboard.", "system",
            listOf(P("text", S, "Text"))),
        Def("open_url", "Open a web link in the browser.", "web",
            listOf(P("url", S, "Full URL"))),
        Def("web_search", "Search Google in the browser. Then use read_screen to read results.", "web",
            listOf(P("query", S, "Search query"))),
        Def("open_maps", "Search a place or get directions in Maps.", "web",
            listOf(P("query", S, "Place or address"))),
        Def("send_email", "Open an email draft (user or you must still press send).", "web",
            listOf(P("to", S, "Recipient email"), P("subject", S, "Subject"), P("body", S, "Body")), true),
        Def("open_camera", "Open the camera app.", "apps"),
        Def("get_location", "Get the last known GPS location.", "location"),
        Def("lookup", "Look up current facts, news, scores, prices or any question using live Google Search and return a short answer.", "web",
            listOf(P("query", S, "What to find out"))),
        Def("remember", "Save a lasting fact about the user (name of family, preferences, routines) to long-term memory.", "none",
            listOf(P("fact", S, "The fact to remember"))),
        Def("forget", "Remove remembered facts that contain this text.", "none",
            listOf(P("text", S, "Text to match"))),
        Def("wait", "Wait for the screen to load.", "none",
            listOf(P("seconds", N, "1 to 10")))
    )

    fun declarations(blocking: Boolean = false): JSONArray {
        val fns = JSONArray()
        for (d in defs) {
            val fn = JSONObject().put("name", d.name).put("description", d.desc)
            if (blocking) fn.put("behavior", "BLOCKING")
            if (d.params.isNotEmpty()) {
                val props = JSONObject()
                val req = JSONArray()
                for (p in d.params) {
                    props.put(p.name, JSONObject().put("type", p.type).put("description", p.desc))
                    if (p.required) req.put(p.name)
                }
                val schema = JSONObject().put("type", "OBJECT").put("properties", props)
                if (req.length() > 0) schema.put("required", req)
                fn.put("parameters", schema)
            }
            fns.put(fn)
        }
        return JSONArray().put(JSONObject().put("functionDeclarations", fns))
    }

    fun describe(name: String, args: JSONObject): String {
        val a = args.toString()
        return name + "(" + (if (a.length > 90) a.take(90) + "…" else a) + ")"
    }

    suspend fun execute(name: String, a: JSONObject, interactive: Boolean = true): Res {
        val def = defs.firstOrNull { it.name == name } ?: return err("Unknown tool: $name")
        val prefs = Engine.prefs
        if (def.perm != "none" && !prefs.perm(def.perm)) {
            return err("BLOCKED: '${Perms.label(def.perm)}' access is OFF in Nexa Settings > Access & permissions. Tell the user to turn it on.")
        }
        if (def.sensitive && prefs.askBefore && interactive) {
            val allowed = Engine.confirm("Allow Nexa to run:\n" + describe(name, a))
            if (!allowed) return err("The user denied this action.")
        }
        val c = Engine.app
        return try {
            withContext(Dispatchers.IO) { dispatch(c, name, a) }
        } catch (e: SecurityException) {
            err("Blocked by Android: ${e.message}")
        } catch (e: Exception) {
            err("Failed: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private suspend fun dispatch(c: Context, name: String, a: JSONObject): Res = when (name) {
        "call" -> tCall(c, a)
        "end_call" -> tEndCall(c)
        "answer_call" -> tAnswerCall(c)
        "recent_calls" -> tRecentCalls(c, a)
        "send_sms" -> tSendSms(c, a)
        "read_sms" -> tReadSms(c, a)
        "find_contact" -> tFindContact(c, a)
        "read_notifications" -> tReadNotifs(c, a)
        "reply_notification" -> tReplyNotif(c, a)
        "dismiss_notification" -> tDismissNotif(a)
        "open_app" -> tOpenApp(c, a)
        "list_apps" -> tListApps(c, a)
        "press_button" -> tPress(a)
        "read_screen" -> tReadScreen()
        "take_screenshot" -> tScreenshot(c)
        "tap_text" -> tTapText(a)
        "tap_xy" -> tTapXY(a)
        "swipe" -> tSwipe(a)
        "scroll" -> tScroll(a)
        "type_text" -> tType(a)
        "open_settings" -> tOpenSettings(c, a)
        "set_flashlight" -> tFlashlight(c, a)
        "set_volume" -> tVolume(c, a)
        "set_brightness" -> tBrightness(c, a)
        "set_ringer_mode" -> tRinger(c, a)
        "media_control" -> tMedia(c, a)
        "set_alarm" -> tAlarm(c, a)
        "set_timer" -> tTimer(c, a)
        "add_calendar_event" -> tCalendar(c, a)
        "device_status" -> tStatus(c)
        "set_clipboard" -> tClipboard(c, a)
        "open_url" -> tOpenUrl(c, a)
        "web_search" -> tWebSearch(c, a)
        "open_maps" -> tMaps(c, a)
        "send_email" -> tEmail(c, a)
        "open_camera" -> tCamera(c)
        "get_location" -> tLocation(c)
        "lookup" -> tLookup(a)
        "remember" -> tRemember(a)
        "forget" -> tForget(a)
        "wait" -> tWait(a)
        else -> err("Unknown tool: $name")
    }

    // ---------- helpers ----------

    private fun need(c: Context, vararg perms: String): String? {
        val miss = perms.filter { ContextCompat.checkSelfPermission(c, it) != PackageManager.PERMISSION_GRANTED }
        if (miss.isEmpty()) return null
        return "Android permission missing: " + miss.joinToString { it.substringAfterLast('.') } +
            ". Tell the user to grant it in Nexa > Access & permissions."
    }

    private fun startIntent(c: Context, i: Intent): Res {
        return try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            c.startActivity(i)
            ok("Done.")
        } catch (e: Exception) {
            err("Could not open: ${e.message}")
        }
    }

    private fun looksLikeNumber(s: String): Boolean =
        s.count { it.isDigit() } >= 5 && s.all { it.isDigit() || it == '+' || it == '-' || it == '(' || it == ')' || it == ' ' }

    private fun contactsFor(c: Context, q: String): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        if (ContextCompat.checkSelfPermission(c, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return out
        }
        val nameCol = ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
        val numCol = ContactsContract.CommonDataKinds.Phone.NUMBER
        c.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(nameCol, numCol),
            "$nameCol LIKE ?",
            arrayOf("%$q%"),
            null
        )?.use { cur ->
            while (cur.moveToNext() && out.size < 10) {
                out.add(Pair(cur.getString(0) ?: "", cur.getString(1) ?: ""))
            }
        }
        return out
    }

    private fun resolve(c: Context, to: String): Pair<String, String>? {
        val t = to.trim()
        if (looksLikeNumber(t)) return Pair(t, t.filter { it.isDigit() || it == '+' })
        val hit = contactsFor(c, t).firstOrNull() ?: return null
        return Pair(hit.first, hit.second.filter { it.isDigit() || it == '+' })
    }

    // ---------- calls / sms / contacts ----------

    private fun tCall(c: Context, a: JSONObject): Res {
        need(c, Manifest.permission.CALL_PHONE)?.let { return err(it) }
        val to = a.optString("to")
        val r = resolve(c, to) ?: return err("Could not find a phone number for '$to'.")
        val tm = c.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        tm.placeCall(Uri.fromParts("tel", r.second, null), Bundle())
        return ok("Calling ${r.first} (${r.second}).")
    }

    private fun tEndCall(c: Context): Res {
        need(c, Manifest.permission.ANSWER_PHONE_CALLS)?.let { return err(it) }
        val tm = c.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        val done = tm.endCall()
        return if (done) ok("Call ended.") else err("There is no active call to end.")
    }

    private fun tAnswerCall(c: Context): Res {
        need(c, Manifest.permission.ANSWER_PHONE_CALLS)?.let { return err(it) }
        val tm = c.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        tm.acceptRingingCall()
        return ok("Answered the ringing call (if any).")
    }

    private fun tRecentCalls(c: Context, a: JSONObject): Res {
        need(c, Manifest.permission.READ_CALL_LOG)?.let { return err(it) }
        val limit = a.optInt("limit", 5).coerceIn(1, 20)
        val sb = StringBuilder()
        c.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION),
            null, null, CallLog.Calls.DATE + " DESC"
        )?.use { cur ->
            var n = 0
            while (cur.moveToNext() && n < limit) {
                val type = when (cur.getInt(2)) {
                    CallLog.Calls.INCOMING_TYPE -> "incoming"
                    CallLog.Calls.OUTGOING_TYPE -> "outgoing"
                    CallLog.Calls.MISSED_TYPE -> "missed"
                    else -> "other"
                }
                val who = cur.getString(1) ?: cur.getString(0) ?: "unknown"
                sb.append("$type | $who | ${java.util.Date(cur.getLong(3))} | ${cur.getInt(4)}s\n")
                n++
            }
        }
        return ok(if (sb.isEmpty()) "No calls found." else sb.toString())
    }

    private fun tSendSms(c: Context, a: JSONObject): Res {
        need(c, Manifest.permission.SEND_SMS)?.let { return err(it) }
        val to = a.optString("to")
        val msg = a.optString("message")
        if (msg.isBlank()) return err("Message is empty.")
        val r = resolve(c, to) ?: return err("Could not find a phone number for '$to'.")
        val sm = if (Build.VERSION.SDK_INT >= 31) c.getSystemService(SmsManager::class.java) else SmsManager.getDefault()
        val parts = sm.divideMessage(msg)
        sm.sendMultipartTextMessage(r.second, null, parts, null, null)
        return ok("SMS sent to ${r.first} (${r.second}).")
    }

    private fun tReadSms(c: Context, a: JSONObject): Res {
        need(c, Manifest.permission.READ_SMS)?.let { return err(it) }
        val limit = a.optInt("limit", 5).coerceIn(1, 20)
        val from = a.optString("from").lowercase()
        val sb = StringBuilder()
        c.contentResolver.query(
            Uri.parse("content://sms/inbox"),
            arrayOf("address", "body", "date"),
            null, null, "date DESC"
        )?.use { cur ->
            var n = 0
            while (cur.moveToNext() && n < limit) {
                val addr = cur.getString(0) ?: ""
                if (from.isNotEmpty() && !addr.lowercase().contains(from)) continue
                sb.append("$addr | ${java.util.Date(cur.getLong(2))} | ${(cur.getString(1) ?: "").take(300)}\n")
                n++
            }
        }
        return ok(if (sb.isEmpty()) "No messages found." else sb.toString())
    }

    private fun tFindContact(c: Context, a: JSONObject): Res {
        need(c, Manifest.permission.READ_CONTACTS)?.let { return err(it) }
        val hits = contactsFor(c, a.optString("query"))
        if (hits.isEmpty()) return ok("No contact found.")
        return ok(hits.joinToString("\n") { it.first + ": " + it.second })
    }

    // ---------- notifications ----------

    private fun sortedNotifs(): List<StatusBarNotification>? {
        val l = NexaNotificationListener.instance ?: return null
        val arr = l.activeNotifications ?: return emptyList()
        return arr.filter { !it.isOngoing }.sortedByDescending { it.postTime }
    }

    private fun appLabel(c: Context, pkg: String): String {
        return try {
            c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) {
            pkg
        }
    }

    private fun tReadNotifs(c: Context, a: JSONObject): Res {
        val list = sortedNotifs() ?: return err(NOTIF_MSG)
        val limit = a.optInt("limit", 8).coerceIn(1, 25)
        if (list.isEmpty()) return ok("No notifications.")
        val sb = StringBuilder()
        list.take(limit).forEachIndexed { i, sbn ->
            val ex = sbn.notification.extras
            val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
            val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
            var canReply = false
            val acts = sbn.notification.actions
            if (acts != null) {
                for (act in acts) {
                    val ri = act.remoteInputs
                    if (ri != null && ri.isNotEmpty()) canReply = true
                }
            }
            sb.append("id=$i | ${appLabel(c, sbn.packageName)} | $title | ${text.take(200)} | replyable=$canReply\n")
        }
        return ok(sb.toString())
    }

    private fun tReplyNotif(c: Context, a: JSONObject): Res {
        val list = sortedNotifs() ?: return err(NOTIF_MSG)
        val id = a.optInt("id", -1)
        val msg = a.optString("message")
        if (id < 0 || id >= list.size) return err("No notification with id=$id. Call read_notifications again.")
        val acts = list[id].notification.actions ?: return err("This notification has no reply action.")
        for (act in acts) {
            val ri = act.remoteInputs
            if (ri != null && ri.isNotEmpty()) {
                val intent = Intent()
                val bundle = Bundle()
                for (r in ri) {
                    bundle.putCharSequence(r.resultKey, msg)
                }
                RemoteInput.addResultsToIntent(ri, intent, bundle)
                return try {
                    act.actionIntent.send(c, 0, intent)
                    ok("Reply sent.")
                } catch (e: Exception) {
                    err("Could not send reply: ${e.message}")
                }
            }
        }
        return err("This notification cannot be replied to.")
    }

    private fun tDismissNotif(a: JSONObject): Res {
        val l = NexaNotificationListener.instance ?: return err(NOTIF_MSG)
        val list = sortedNotifs() ?: return err(NOTIF_MSG)
        val id = a.optInt("id", -1)
        if (id < 0 || id >= list.size) return err("No notification with id=$id.")
        l.cancelNotification(list[id].key)
        return ok("Dismissed.")
    }

    // ---------- apps & accessibility ----------

    private fun launcherApps(c: Context): List<ResolveInfo> {
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return c.packageManager.queryIntentActivities(main, 0)
    }

    private suspend fun tOpenApp(c: Context, a: JSONObject): Res {
        val name = a.optString("name").trim()
        if (name.isEmpty()) return err("App name is empty.")
        val pm = c.packageManager
        val apps = launcherApps(c)
        val best: ResolveInfo? =
            apps.firstOrNull { it.loadLabel(pm).toString().equals(name, ignoreCase = true) }
                ?: apps.firstOrNull { it.loadLabel(pm).toString().contains(name, ignoreCase = true) }
                ?: apps.firstOrNull { it.activityInfo.packageName.contains(name.replace(" ", ""), ignoreCase = true) }
        if (best == null) return err("No installed app matches '$name'. Use list_apps to see names.")
        val pkg = best.activityInfo.packageName
        val i = pm.getLaunchIntentForPackage(pkg) ?: return err("Cannot launch ${best.loadLabel(pm)}.")
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
        delay(1600L)
        val fg = NexaAccessibilityService.instance?.foregroundPackage()
        return if (fg == null || fg == pkg) {
            ok("Opened ${best.loadLabel(pm)}. Call read_screen to see it.")
        } else {
            ok("Launch requested for ${best.loadLabel(pm)}, but the foreground app is $fg. Android may block background launches: ask the user to allow 'Display over other apps' for Nexa. You can also try again.")
        }
    }

    private fun tListApps(c: Context, a: JSONObject): Res {
        val f = a.optString("filter").lowercase()
        val pm = c.packageManager
        val names = launcherApps(c).map { it.loadLabel(pm).toString() }
            .filter { f.isEmpty() || it.lowercase().contains(f) }
            .distinct().sorted().take(80)
        return ok(if (names.isEmpty()) "No apps found." else names.joinToString(", "))
    }

    private fun tPress(a: JSONObject): Res {
        val s = NexaAccessibilityService.instance ?: return err(ACC_MSG)
        val b = a.optString("button")
        return if (s.global(b)) ok("Pressed $b.") else err("Unknown or failed button '$b'.")
    }

    private fun tReadScreen(): Res {
        val s = NexaAccessibilityService.instance ?: return err(ACC_MSG)
        return ok(s.readScreen())
    }

    private fun scaleDown(b: Bitmap, maxSide: Int): Bitmap {
        val m = max(b.width, b.height)
        if (m <= maxSide) return b
        val f = maxSide.toFloat() / m
        return Bitmap.createScaledBitmap(b, (b.width * f).toInt(), (b.height * f).toInt(), true)
    }

    private fun tScreenshot(c: Context): Res {
        val s = NexaAccessibilityService.instance ?: return err(ACC_MSG)
        val bmp = s.screenshotBlocking() ?: return err("Screenshot failed. It needs Android 11+ and the Accessibility service.")
        var saved = false
        try {
            val cv = ContentValues()
            cv.put(MediaStore.Images.Media.DISPLAY_NAME, "Nexa_" + System.currentTimeMillis() + ".png")
            cv.put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= 29) cv.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Nexa")
            val uri = c.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)
            if (uri != null) {
                c.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                saved = true
            }
        } catch (e: Exception) {
            saved = false
        }
        val small = scaleDown(bmp, 768)
        val bos = ByteArrayOutputStream()
        small.compress(Bitmap.CompressFormat.JPEG, 70, bos)
        val b64 = Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
        return Res(true, if (saved) "Screenshot saved to Pictures/Nexa. The image is attached." else "Screenshot taken (could not save). The image is attached.", b64)
    }

    private suspend fun tTapText(a: JSONObject): Res {
        val s = NexaAccessibilityService.instance ?: return err(ACC_MSG)
        val t = a.optString("text")
        val done = s.tapText(t)
        delay(700L)
        return if (done) ok("Tapped '$t'.") else err("Could not find a tappable element with '$t'. Call read_screen.")
    }

    private suspend fun tTapXY(a: JSONObject): Res {
        val s = NexaAccessibilityService.instance ?: return err(ACC_MSG)
        val done = s.tap(a.optInt("x").toFloat(), a.optInt("y").toFloat(), a.optInt("duration_ms", 60).toLong())
        delay(600L)
        return if (done) ok("Tapped.") else err("Tap failed.")
    }

    private suspend fun tSwipe(a: JSONObject): Res {
        val s = NexaAccessibilityService.instance ?: return err(ACC_MSG)
        val done = s.swipe(
            a.optInt("x1").toFloat(), a.optInt("y1").toFloat(),
            a.optInt("x2").toFloat(), a.optInt("y2").toFloat(),
            a.optInt("duration_ms", 350).toLong()
        )
        delay(600L)
        return if (done) ok("Swiped.") else err("Swipe failed.")
    }

    private suspend fun tScroll(a: JSONObject): Res {
        val s = NexaAccessibilityService.instance ?: return err(ACC_MSG)
        val d = a.optString("direction")
        val done = s.scroll(d)
        delay(600L)
        return if (done) ok("Scrolled $d.") else err("Scroll failed. Use down, up, left or right.")
    }

    private suspend fun tType(a: JSONObject): Res {
        val s = NexaAccessibilityService.instance ?: return err(ACC_MSG)
        val msg = s.typeText(a.optString("text"), a.optBoolean("submit", false))
        delay(500L)
        return ok(msg)
    }

    private suspend fun tLookup(a: JSONObject): Res {
        val q = a.optString("query").trim()
        if (q.isEmpty()) return err("Query is empty.")
        val contents = JSONArray().put(
            JSONObject().put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", q)))
        )
        val tools = JSONArray().put(JSONObject().put("google_search", JSONObject()))
        val r = GeminiClient.generate(
            Engine.prefs, contents,
            "Answer briefly and factually using Google Search. Mention dates for news. Today is " + LocalDateTime.now() + ".",
            tools
        )
        return when (r) {
            is GeminiClient.Result.Ok -> if (r.text.isBlank()) err("No answer found.") else ok(r.text.take(3500))
            is GeminiClient.Result.Fail -> err(r.message)
        }
    }

    private fun tRemember(a: JSONObject): Res {
        val f = a.optString("fact").trim()
        if (f.isEmpty()) return err("Nothing to remember.")
        val cur = Engine.prefs.memory
        if (cur.any { it.equals(f, ignoreCase = true) }) return ok("Already remembered.")
        Engine.prefs.memory = (cur + f).takeLast(60)
        return ok("Remembered.")
    }

    private fun tForget(a: JSONObject): Res {
        val t = a.optString("text").trim().lowercase()
        if (t.isEmpty()) return err("Nothing to forget.")
        val cur = Engine.prefs.memory
        val keep = cur.filter { !it.lowercase().contains(t) }
        Engine.prefs.memory = keep
        return ok("Removed ${cur.size - keep.size} item(s).")
    }

    private suspend fun tWait(a: JSONObject): Res {
        val sec = a.optDouble("seconds", 1.0).coerceIn(0.5, 10.0)
        delay((sec * 1000).toLong())
        return ok("Waited ${sec}s.")
    }

    // ---------- system ----------

    private fun tOpenSettings(c: Context, a: JSONObject): Res {
        val action = when (a.optString("page").lowercase()) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "battery" -> Intent.ACTION_POWER_USAGE_SUMMARY
            "apps" -> Settings.ACTION_APPLICATION_SETTINGS
            "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "nfc" -> Settings.ACTION_NFC_SETTINGS
            "hotspot" -> Settings.ACTION_WIRELESS_SETTINGS
            "date" -> Settings.ACTION_DATE_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "storage" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val r = startIntent(c, Intent(action))
        return if (r.ok) ok("Opened settings page. Android does not allow apps to switch Wi-Fi/Bluetooth silently, so use tap_text on the toggle now (call read_screen first).") else r
    }

    private fun tFlashlight(c: Context, a: JSONObject): Res {
        val cm = c.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.firstOrNull {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return err("No flashlight on this device.")
        val on = a.optBoolean("on", true)
        cm.setTorchMode(id, on)
        return ok(if (on) "Flashlight on." else "Flashlight off.")
    }

    private fun tVolume(c: Context, a: JSONObject): Res {
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val stream = when (a.optString("stream").lowercase()) {
            "ring" -> AudioManager.STREAM_RING
            "alarm" -> AudioManager.STREAM_ALARM
            "notification" -> AudioManager.STREAM_NOTIFICATION
            else -> AudioManager.STREAM_MUSIC
        }
        val pct = a.optInt("percent", 50).coerceIn(0, 100)
        val maxV = am.getStreamMaxVolume(stream)
        am.setStreamVolume(stream, (maxV * pct / 100.0).roundToInt(), 0)
        return ok("Volume set to $pct%.")
    }

    private fun tBrightness(c: Context, a: JSONObject): Res {
        if (!Settings.System.canWrite(c)) {
            return err("Modify system settings access is OFF. Tell the user to enable it in Nexa > Access & permissions.")
        }
        val pct = a.optInt("percent", 50).coerceIn(0, 100)
        Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (pct * 255 / 100).coerceAtLeast(1))
        return ok("Brightness set to $pct%.")
    }

    private fun tRinger(c: Context, a: JSONObject): Res {
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val mode = when (a.optString("mode").lowercase()) {
            "vibrate" -> AudioManager.RINGER_MODE_VIBRATE
            "silent" -> AudioManager.RINGER_MODE_SILENT
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        am.ringerMode = mode
        return ok("Ringer mode changed.")
    }

    private fun tMedia(c: Context, a: JSONObject): Res {
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val code = when (a.optString("action").lowercase()) {
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        return ok("Media key sent.")
    }

    private fun tAlarm(c: Context, a: JSONObject): Res {
        val h = a.optInt("hour", 7).coerceIn(0, 23)
        val m = a.optInt("minute", 0).coerceIn(0, 59)
        val i = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, h)
            .putExtra(AlarmClock.EXTRA_MINUTES, m)
            .putExtra(AlarmClock.EXTRA_MESSAGE, a.optString("label", "Nexa alarm"))
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        val r = startIntent(c, i)
        return if (r.ok) ok("Alarm set for %02d:%02d.".format(h, m)) else r
    }

    private fun tTimer(c: Context, a: JSONObject): Res {
        val secs = a.optInt("seconds", 60).coerceIn(1, 86400)
        val i = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, secs)
            .putExtra(AlarmClock.EXTRA_MESSAGE, a.optString("label", "Nexa timer"))
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        val r = startIntent(c, i)
        return if (r.ok) ok("Timer started for $secs seconds.") else r
    }

    private fun tCalendar(c: Context, a: JSONObject): Res {
        val start = try {
            LocalDateTime.parse(a.optString("start")).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        } catch (e: Exception) {
            return err("Bad start time. Use format 2026-12-31T18:30.")
        }
        val dur = a.optInt("duration_minutes", 60).coerceIn(5, 1440)
        val i = Intent(Intent.ACTION_INSERT)
            .setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, a.optString("title"))
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + dur * 60_000L)
        val r = startIntent(c, i)
        return if (r.ok) ok("Calendar form opened. Tap Save to finish (use tap_text 'Save').") else r
    }

    private fun tStatus(c: Context): Res {
        val bm = c.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val charging = bm.isCharging
        val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val net = when {
            caps == null -> "offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile data"
            else -> "connected"
        }
        return ok("Time: ${LocalDateTime.now()} | Battery: $level% ${if (charging) "(charging)" else ""} | Network: $net")
    }

    private fun tClipboard(c: Context, a: JSONObject): Res {
        val cb = c.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cb.setPrimaryClip(android.content.ClipData.newPlainText("Nexa", a.optString("text")))
        return ok("Copied to clipboard.")
    }

    // ---------- web / misc ----------

    private fun tOpenUrl(c: Context, a: JSONObject): Res {
        var u = a.optString("url").trim()
        if (u.isEmpty()) return err("URL is empty.")
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://$u"
        return startIntent(c, Intent(Intent.ACTION_VIEW, Uri.parse(u)))
    }

    private fun tWebSearch(c: Context, a: JSONObject): Res {
        val q = a.optString("query")
        return startIntent(c, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))))
    }

    private fun tMaps(c: Context, a: JSONObject): Res {
        val q = a.optString("query")
        return startIntent(c, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(q))))
    }

    private fun tEmail(c: Context, a: JSONObject): Res {
        val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
            .putExtra(Intent.EXTRA_EMAIL, arrayOf(a.optString("to")))
            .putExtra(Intent.EXTRA_SUBJECT, a.optString("subject"))
            .putExtra(Intent.EXTRA_TEXT, a.optString("body"))
        val r = startIntent(c, i)
        return if (r.ok) ok("Email draft opened. Use tap_text 'Send' to send it.") else r
    }

    private fun tCamera(c: Context): Res =
        startIntent(c, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))

    private fun tLocation(c: Context): Res {
        need(c, Manifest.permission.ACCESS_FINE_LOCATION)?.let { return err(it) }
        val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var best: android.location.Location? = null
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)) {
            try {
                val l = lm.getLastKnownLocation(p)
                if (l != null && (best == null || l.time > best.time)) best = l
            } catch (e: Exception) {
                // provider not available
            }
        }
        val b = best ?: return err("No location available. Open Maps once or turn on GPS.")
        return ok("Latitude ${b.latitude}, longitude ${b.longitude} (accuracy ${b.accuracy.roundToInt()} m, ${java.util.Date(b.time)}).")
    }
}
