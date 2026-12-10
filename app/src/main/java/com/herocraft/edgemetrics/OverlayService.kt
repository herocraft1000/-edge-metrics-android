package com.herocraft.edgemetrics

import android.app.*
import android.content.*
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.*
import android.view.*
import android.widget.*
import kotlin.math.roundToInt

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private var panel: LinearLayout? = null
    private var collapsed = false
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() { updateAutomatic(); drawPanel(); handler.postDelayed(this, 15000) }
    }

    override fun onBind(intent: Intent?) = null
    override fun onCreate() {
        super.onCreate()
        createNotification()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        drawPanel()
        handler.post(ticker)
    }

    private fun createNotification() {
        val id = "edge_metrics"
        if (Build.VERSION.SDK_INT >= 26) (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
            .createNotificationChannel(NotificationChannel(id, "Edge Metrics", NotificationManager.IMPORTANCE_LOW))
        val notification = if (Build.VERSION.SDK_INT >= 26)
            Notification.Builder(this, id).setContentTitle("Edge Metrics").setContentText("Floating indicators active").setSmallIcon(android.R.drawable.ic_menu_info_details).build()
        else Notification.Builder(this).setContentTitle("Edge Metrics").setContentText("Floating indicators active").setSmallIcon(android.R.drawable.ic_menu_info_details).build()
        startForeground(1, notification)
    }

    private fun updateAutomatic() {
        val data = MetricStore.load(this)
        val batteryIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val battery = (level * 100f / scale.coerceAtLeast(1)).roundToInt().coerceIn(0, 100)
        val memory = ActivityManager.MemoryInfo()
        (getSystemService(ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(memory)
        val ramUsed = (((memory.totalMem - memory.availMem).toDouble() / memory.totalMem.coerceAtLeast(1L)) * 100).roundToInt().coerceIn(0, 100)
        val temperature = ((batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f).roundToInt()
        data.forEach {
            it.value = when (it.source) {
                "battery" -> battery
                "memory" -> ramUsed
                "temperature" -> temperature
                else -> it.value
            }
        }
        MetricStore.save(this, data)
    }

    private fun drawPanel() {
        panel?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        val data = MetricStore.load(this).filter { it.enabled }
        if (!MetricStore.isOverlayEnabled(this)) {
            stopSelf()
            return
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.END or Gravity.TOP; x = 8; y = dp(120) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(9), dp(10), dp(9), dp(10))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xE910131B.toInt()); cornerRadius = dp(24).toFloat(); setStroke(dp(1), 0xFF303A4A.toInt())
            }
        }
        box.addView(TextView(this).apply {
            text = if (collapsed) "‹" else "⋮"; textSize = 20f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            setOnClickListener { collapsed = !collapsed; drawPanel() }
        })
        if (!collapsed) data.forEach { metric ->
            box.addView(MetricRingView(this, metric), LinearLayout.LayoutParams(dp(68), dp(76)))
        }
        box.setOnTouchListener(object : View.OnTouchListener {
            var startX = 0
            var startY = 0
            var downX = 0f
            var downY = 0f
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { startX = params.x; startY = params.y; downX = e.rawX; downY = e.rawY; return true }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = startX + (downX - e.rawX).toInt()
                        params.y = (startY + (e.rawY - downY).toInt()).coerceIn(minOverlayY(), maxOverlayY(box))
                        try { wm.updateViewLayout(box, params) } catch (_: Exception) {}
                        return true
                    }
                }
                return false
            }
        })
        panel = box
        try { wm.addView(box, params) } catch (_: Exception) { panel = null }
    }

    private fun minOverlayY(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        val statusBar = if (id != 0) resources.getDimensionPixelSize(id) else dp(24)
        return statusBar + dp(8)
    }

    private fun maxOverlayY(view: View): Int {
        val navId = resources.getIdentifier("navigation_bar_height", "dimen", "android")
        val navBar = if (navId != 0) resources.getDimensionPixelSize(navId) else dp(48)
        val metrics = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(metrics)
        return (metrics.heightPixels - navBar - view.height - dp(12)).coerceAtLeast(minOverlayY())
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        panel?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        panel = null
        super.onDestroy()
    }
}

private class MetricRingView(context: Context, private val metric: Metric) : View(context) {
    private val density = resources.displayMetrics.density
    private val track = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE; strokeWidth = 4.5f * density
        strokeCap = android.graphics.Paint.Cap.ROUND; color = 0xFF354052.toInt()
    }
    private val progress = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE; strokeWidth = 4.5f * density
        strokeCap = android.graphics.Paint.Cap.ROUND; color = metric.color
    }
    private val valuePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = android.graphics.Paint.Align.CENTER
        textSize = 13f * density; typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
    }
    private val namePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFB9C3D2.toInt(); textAlign = android.graphics.Paint.Align.CENTER; textSize = 9f * density
    }
    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = 29f * density
        val radius = 19f * density
        val bounds = android.graphics.RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawArc(bounds, -90f, 360f, false, track)
        val sweep = if (metric.source == "temperature") 210f else metric.value.coerceIn(0, 100) * 3.6f
        canvas.drawArc(bounds, -90f, sweep, false, progress)
        val baseline = cy - (valuePaint.ascent() + valuePaint.descent()) / 2f
        val display = if (metric.source == "temperature") "${metric.value}°" else "${metric.value}%"
        canvas.drawText(display, cx, baseline, valuePaint)
        canvas.drawText(metric.name.take(10), cx, 69f * density, namePaint)
    }
}
