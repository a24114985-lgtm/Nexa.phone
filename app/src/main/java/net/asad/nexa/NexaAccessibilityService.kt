package net.asad.nexa

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class NexaAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: NexaAccessibilityService? = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    }

    override fun onInterrupt() {
    }

    fun readScreen(): String {
        val root = rootInActiveWindow ?: return "Screen is not readable right now (no active window). Try again."
        val dm = resources.displayMetrics
        val sb = StringBuilder()
        sb.append("App: ").append(root.packageName)
            .append("  Screen: ").append(dm.widthPixels).append("x").append(dm.heightPixels).append("\n")
        var count = 0

        fun walk(n: AccessibilityNodeInfo?) {
            if (n == null || count >= 150) return
            val label = (n.text ?: n.contentDescription)?.toString()?.trim().orEmpty()
            if (n.isVisibleToUser && (label.isNotEmpty() || n.isClickable || n.isEditable)) {
                val r = Rect()
                n.getBoundsInScreen(r)
                count++
                sb.append("- ")
                if (label.isNotEmpty()) sb.append('"').append(label.take(80)).append("\" ")
                val flags = ArrayList<String>()
                if (n.isClickable) flags.add("tap")
                if (n.isEditable) flags.add("input")
                if (n.isScrollable) flags.add("scroll")
                if (n.isChecked) flags.add("checked")
                sb.append("[").append(flags.joinToString(",")).append("] @(")
                    .append(r.centerX()).append(",").append(r.centerY()).append(")\n")
            }
            for (i in 0 until n.childCount) {
                walk(n.getChild(i))
            }
        }

        walk(root)
        if (count == 0) sb.append("(no readable elements; the app may block screen reading. Try take_screenshot.)\n")
        return sb.toString()
    }

    private fun gesture(path: Path, durationMs: Long): Boolean {
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceAtLeast(1L))
        val g = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(g, null, null)
    }

    fun tap(x: Float, y: Float, durationMs: Long): Boolean {
        val p = Path()
        p.moveTo(x, y)
        return gesture(p, durationMs)
    }

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): Boolean {
        val p = Path()
        p.moveTo(x1, y1)
        p.lineTo(x2, y2)
        return gesture(p, durationMs)
    }

    fun scroll(direction: String): Boolean {
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()
        return when (direction.lowercase()) {
            "down" -> swipe(w / 2, h * 0.72f, w / 2, h * 0.28f, 400L)
            "up" -> swipe(w / 2, h * 0.28f, w / 2, h * 0.72f, 400L)
            "left" -> swipe(w * 0.8f, h / 2, w * 0.2f, h / 2, 400L)
            "right" -> swipe(w * 0.2f, h / 2, w * 0.8f, h / 2, 400L)
            else -> false
        }
    }

    fun tapText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val list = root.findAccessibilityNodeInfosByText(text)
        var target: AccessibilityNodeInfo? = list.firstOrNull { it.isVisibleToUser }
        if (target == null) {
            target = findByDescription(root, text)
        }
        if (target == null) return false
        var c: AccessibilityNodeInfo? = target
        while (c != null && !c.isClickable) {
            c = c.parent
        }
        if (c != null) {
            return c.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
        val r = Rect()
        target.getBoundsInScreen(r)
        return tap(r.centerX().toFloat(), r.centerY().toFloat(), 60L)
    }

    private fun findByDescription(n: AccessibilityNodeInfo?, text: String): AccessibilityNodeInfo? {
        if (n == null) return null
        val d = n.contentDescription?.toString()
        if (d != null && d.contains(text, ignoreCase = true) && n.isVisibleToUser) return n
        for (i in 0 until n.childCount) {
            val f = findByDescription(n.getChild(i), text)
            if (f != null) return f
        }
        return null
    }

    private fun findEditable(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (n == null) return null
        if (n.isEditable && n.isVisibleToUser) return n
        for (i in 0 until n.childCount) {
            val f = findEditable(n.getChild(i))
            if (f != null) return f
        }
        return null
    }

    fun typeText(text: String, submit: Boolean): String {
        val root = rootInActiveWindow ?: return "No active window."
        var node: AccessibilityNodeInfo? = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (node == null || !node.isEditable) {
            node = findEditable(root)
        }
        if (node == null) return "No text field found. Tap a text field first, then call type_text."
        val args = Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        val ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!ok) return "Could not type into the field."
        if (submit) {
            if (Build.VERSION.SDK_INT >= 30) {
                node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
            }
        }
        return "Typed the text."
    }

    fun global(action: String): Boolean {
        val code = when (action.lowercase()) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents" -> GLOBAL_ACTION_RECENTS
            "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings" -> GLOBAL_ACTION_QUICK_SETTINGS
            "power_menu" -> GLOBAL_ACTION_POWER_DIALOG
            "lock_screen" -> GLOBAL_ACTION_LOCK_SCREEN
            else -> -1
        }
        if (code == -1) return false
        return performGlobalAction(code)
    }

    fun foregroundPackage(): String? = rootInActiveWindow?.packageName?.toString()

    fun screenshotBlocking(): Bitmap? {
        if (Build.VERSION.SDK_INT < 30) return null
        var bmp: Bitmap? = null
        val latch = CountDownLatch(1)
        try {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                        try {
                            val hb = result.hardwareBuffer
                            val b = Bitmap.wrapHardwareBuffer(hb, result.colorSpace)
                            bmp = b?.copy(Bitmap.Config.ARGB_8888, false)
                            hb.close()
                        } catch (e: Exception) {
                            // ignore
                        }
                        latch.countDown()
                    }

                    override fun onFailure(errorCode: Int) {
                        latch.countDown()
                    }
                }
            )
            latch.await(6, TimeUnit.SECONDS)
        } catch (e: Exception) {
            return null
        }
        return bmp
    }
}
