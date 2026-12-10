package com.herocraft.edgemetrics

import android.app.*
import android.content.*
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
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
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(7), dp(4), dp(9), dp(4))
            background = GradientDrawable().apply {
                setColor(0xE910131B.toInt())
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), 0xFF303A4A.toInt())
            }
            elevation = dp(8).toFloat()
        }

        val toggle = TextView(this).apply {
            text = if (collapsed) "›" else "‹"
            textSize = 17f
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF9EACC0.toInt())
            setPadding(dp(3), 0, dp(5), 0)
            setOnClickListener { collapsed = !collapsed; drawPanel() }
        }
        box.addView(toggle, LinearLayout.LayoutParams(dp(20), dp(24)))

        if (!collapsed) {
            data.forEachIndexed { index, metric ->
                val shortName = when (metric.source) {
                    "battery" -> "BAT"
                    "memory" -> "RAM"
                    "temperature" -> "TEMP"
                    else -> metric.name.take(4).uppercase()
                }
                val value = if (metric.source == "temperature") "${metric.value}°" else "${metric.value}%"
                val label = SpannableString("● $shortName $value")
                label.setSpan(ForegroundColorSpan(metric.color), 0, 1, SpannableString.SPAN_EXCLUSIVE_EXCLUSIVE)
                val item = TextView(this).apply {
                    text = label
                    textSize = 9.5f
                    gravity = Gravity.CENTER
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    setTextColor(Color.WHITE)
                    setPadding(dp(3), 0, dp(3), 0)
                    maxLines = 1
                    includeFontPadding = false
                }
                box.addView(item, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(24)))
                if (index < data.lastIndex) {
                    box.addView(TextView(this).apply {
                        text = "·"
                        textSize = 12f
                        gravity = Gravity.CENTER
                        setTextColor(0xFF536176.toInt())
                    }, LinearLayout.LayoutParams(dp(8), dp(24)))
                }
            }
        }

        box.setOnTouchListener(object : View.OnTouchListener {
            var startX = 0
            var startY = 0
            var downX = 0f
            var downY = 0f
            var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = params.x
                        startY = params.y
                        downX = e.rawX
                        downY = e.rawY
                        moved = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (downX - e.rawX).toInt()
                        val dy = (e.rawY - downY).toInt()
                        if (kotlin.math.abs(dx) > dp(3) || kotlin.math.abs(dy) > dp(3)) moved = true
                        params.x = startX + dx
                        params.y = (startY + dy).coerceIn(minOverlayY(), maxOverlayY(box))
                        try { wm.updateViewLayout(box, params) } catch (_: Exception) {}
                        return true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> return moved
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
