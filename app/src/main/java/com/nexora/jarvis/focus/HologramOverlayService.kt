package com.nexora.jarvis.focus

import android.app.Service
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlin.math.min
import kotlin.math.sin

/** A user-enabled, time-limited holographic mentor overlay. No camera or identity sensing. */
class HologramOverlayService : Service() {
    private var windowManager: WindowManager? = null
    private var overlay: View? = null
    private val handler = Handler(Looper.getMainLooper())
    private val dismissRunnable = Runnable { stopSelf() }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISMISS) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Enable JARVIS display-over-other-apps permission first.", Toast.LENGTH_LONG).show()
            stopSelf()
            return START_NOT_STICKY
        }
        showOverlay(
            intent?.getStringExtra(EXTRA_MESSAGE)?.take(240)
                ?: "Return to your active study mission. Take the next small step."
        )
        handler.removeCallbacks(dismissRunnable)
        handler.postDelayed(dismissRunnable, DISPLAY_DURATION_MS)
        return START_NOT_STICKY
    }

    private fun showOverlay(message: String) {
        if (overlay != null) {
            (overlay as? LinearLayout)?.let { root ->
                (root.getChildAt(2) as? TextView)?.text = message
            }
            return
        }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(5, 18, 34), Color.rgb(8, 35, 53), Color.rgb(4, 12, 25))
            ).apply {
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), Color.rgb(61, 205, 238))
            }
        }
        val header = TextView(this).apply {
            text = "J.A.R.V.I.S.  //  MENTOR INTERVENTION"
            setTextColor(Color.rgb(113, 231, 255))
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        val figure = HologramFigureView(this)
        val prompt = TextView(this).apply {
            text = "Hey Hanan. $message"
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(8), dp(8), dp(12))
        }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val dismiss = Button(this).apply {
            text = "DISMISS"
            setOnClickListener { stopSelf() }
        }
        val open = Button(this).apply {
            text = "OPEN JARVIS"
            setOnClickListener {
                val launch = packageManager.getLaunchIntentForPackage(packageName)
                launch?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                if (launch != null) startActivity(launch)
                stopSelf()
            }
        }
        controls.addView(dismiss, LinearLayout.LayoutParams(0, dp(48), 1f))
        controls.addView(open, LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(header, LinearLayout.LayoutParams(-1, dp(30)))
        root.addView(figure, LinearLayout.LayoutParams(-1, dp(270)))
        root.addView(prompt, LinearLayout.LayoutParams(-1, -2))
        root.addView(controls, LinearLayout.LayoutParams(-1, dp(52)))

        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            x = 0
            y = 0
        }
        try {
            windowManager?.addView(root, params)
            overlay = root
        } catch (_: Exception) {
            stopSelf()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        (overlay as? LinearLayout)?.let { root ->
            (root.getChildAt(1) as? HologramFigureView)?.stop()
        }
        try { overlay?.let { windowManager?.removeView(it) } } catch (_: Exception) { }
        overlay = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_SHOW = "com.nexora.jarvis.action.SHOW_HOLOGRAM"
        const val ACTION_DISMISS = "com.nexora.jarvis.action.DISMISS_HOLOGRAM"
        const val EXTRA_MESSAGE = "message"
        const val PREFS = "jarvis_hologram_overlay"
        const val KEY_ENABLED = "enabled"
        private const val DISPLAY_DURATION_MS = 35_000L
    }
}

/** Lightweight animated humanoid silhouette, drawn locally without image or camera access. */
private class HologramFigureView(context: android.content.Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cyan = Color.rgb(91, 230, 255)
    private val handler = Handler(Looper.getMainLooper())
    private var phase = 0f
    private val animate = object : Runnable {
        override fun run() {
            phase += .055f
            invalidate()
            handler.postDelayed(this, 50L)
        }
    }

    init { handler.post(animate) }
    fun stop() { handler.removeCallbacksAndMessages(null) }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val scale = min(width / 340f, height / 270f)
        val cx = width / 2f
        val cy = height * .48f
        val pulse = 1f + .025f * sin(phase.toDouble()).toFloat()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f * scale
        paint.color = cyan
        paint.alpha = 95
        canvas.drawCircle(cx, cy, 104f * scale * pulse, paint)
        paint.alpha = 190
        canvas.drawArc(RectF(cx - 118f * scale, cy - 118f * scale, cx + 118f * scale, cy + 118f * scale),
            phase * 45f, 105f, false, paint)
        paint.style = Paint.Style.FILL
        paint.alpha = 65
        canvas.drawOval(RectF(cx - 70f * scale, cy + 18f * scale, cx + 70f * scale, cy + 130f * scale), paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f * scale
        paint.alpha = 220
        canvas.drawRoundRect(RectF(cx - 58f * scale, cy + 20f * scale, cx + 58f * scale, cy + 124f * scale),
            28f * scale, 28f * scale, paint)
        canvas.drawCircle(cx, cy - 42f * scale, 48f * scale, paint)
        canvas.drawLine(cx - 30f * scale, cy + 48f * scale, cx - 86f * scale, cy + 102f * scale, paint)
        canvas.drawLine(cx + 30f * scale, cy + 48f * scale, cx + 86f * scale, cy + 102f * scale, paint)
        paint.style = Paint.Style.FILL
        paint.alpha = 255
        canvas.drawCircle(cx - 18f * scale, cy - 48f * scale, 5f * scale, paint)
        canvas.drawCircle(cx + 18f * scale, cy - 48f * scale, 5f * scale, paint)
        paint.strokeWidth = 2f * scale
        canvas.drawLine(cx - 12f * scale, cy - 19f * scale, cx + 12f * scale, cy - 19f * scale, paint)
        paint.alpha = 120
        for (i in 0..5) {
            val y = cy - 105f * scale + i * 38f * scale
            canvas.drawLine(cx - 112f * scale, y, cx + 112f * scale, y, paint)
        }
    }
}
