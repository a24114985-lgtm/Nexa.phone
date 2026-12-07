package net.asad.nexa

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import android.widget.ImageView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlin.math.abs

class NexaService : Service() {

    companion object {
        const val CHANNEL = "nexa_bg"
        const val NOTIF_ID = 4242
        const val ACTION_STOP_TASK = "net.asad.nexa.STOP_TASK"

        fun start(ctx: Context) {
            try {
                ContextCompat.startForegroundService(ctx, Intent(ctx, NexaService::class.java))
            } catch (e: Exception) {
                // not allowed right now
            }
        }

        fun maybeStop(ctx: Context) {
            if (!Engine.prefs.bubble) {
                try {
                    ctx.stopService(Intent(ctx, NexaService::class.java))
                } catch (e: Exception) {
                    // ignore
                }
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var bubbleView: ImageView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private val ticker = object : Runnable {
        override fun run() {
            val v = bubbleView
            if (v != null) {
                val s = if (LiveState.active) (if (LiveState.speaking) 1.3f else 1.15f) else if (Engine.listening) 1.3f else if (Engine.busy) 1.12f else 1.0f
                v.animate().scaleX(s).scaleY(s).setDuration(300L).start()
                v.alpha = if (Engine.busy || Engine.listening || LiveState.active) 1.0f else 0.85f
            }
            handler.postDelayed(this, 500L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Engine.init(applicationContext)
        createChannel()
        startForeground(NOTIF_ID, buildNotification())
        if (Engine.prefs.bubble) showBubble()
        handler.post(ticker)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_TASK) {
            Engine.stop()
        } else if (Engine.prefs.bubble && bubbleView == null) {
            showBubble()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        removeBubble()
        super.onDestroy()
    }

    private fun createChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(CHANNEL, "Nexa background", NotificationManager.IMPORTANCE_LOW)
        nm.createNotificationChannel(ch)
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, NexaService::class.java).setAction(ACTION_STOP_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_nexa)
            .setContentTitle("Nexa is active")
            .setContentText("Ready for your commands")
            .setContentIntent(open)
            .addAction(0, "Stop task", stop)
            .setOngoing(true)
            .build()
    }

    private fun showBubble() {
        if (!Settings.canDrawOverlays(this)) return
        if (bubbleView != null) return
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val size = (56 * resources.displayMetrics.density).toInt()
        val view = ImageView(this)
        view.setImageResource(R.drawable.nexa_logo)
        view.alpha = 0.85f
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = 24
        lp.y = 420

        view.setOnTouchListener(object : View.OnTouchListener {
            var startX = 0
            var startY = 0
            var touchX = 0f
            var touchY = 0f
            var moved = false

            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = lp.x
                        startY = lp.y
                        touchX = e.rawX
                        touchY = e.rawY
                        moved = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - touchX).toInt()
                        val dy = (e.rawY - touchY).toInt()
                        if (abs(dx) > 10 || abs(dy) > 10) moved = true
                        lp.x = startX + dx
                        lp.y = startY + dy
                        wm.updateViewLayout(v, lp)
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) onBubbleTap()
                    }
                }
                return true
            }
        })

        try {
            wm.addView(view, lp)
            windowManager = wm
            bubbleView = view
            bubbleParams = lp
        } catch (e: Exception) {
            // overlay not allowed
        }
    }

    private fun onBubbleTap() {
        if (LiveState.active) {
            Live.end(null)
        } else if (Engine.prefs.bubbleLive) {
            val err = Live.requestStart(this)
            if (err != null) Toast.makeText(this, err, Toast.LENGTH_LONG).show()
        } else if (Engine.busy) {
            Engine.stop()
        } else {
            Engine.voiceOnce()
        }
    }

    private fun removeBubble() {
        val v = bubbleView
        val wm = windowManager
        if (v != null && wm != null) {
            try {
                wm.removeView(v)
            } catch (e: Exception) {
                // ignore
            }
        }
        bubbleView = null
    }
}
