package com.herocraft.edgemetrics

import android.app.*
import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.view.*
import android.widget.*
import kotlin.math.abs
import kotlin.math.roundToInt

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private var overlayRoot: LinearLayout? = null
    private var bar: EdgeBarLayout? = null
    private var collapsed = false
    private var positionX = 0
    private var positionY = 0
    private var batteryLevel = 0
    private var batteryColor = Color.GREEN
    private var chargingColor = Color.TRANSPARENT
    private var isCharging = false
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            updateAutomatic()
            drawPanel()
            handler.postDelayed(this, 15000)
        }
    }

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        createNotification()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        updateAutomatic()
        drawPanel()
        handler.postDelayed(ticker, 15000)
    }

    private fun createNotification() {
        val id = "edge_metrics"
        if (Build.VERSION.SDK_INT >= 26) {
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(NotificationChannel(id, "Edge Metrics", NotificationManager.IMPORTANCE_LOW))
        }
        val notification = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, id).setContentTitle("Edge Metrics")
                .setContentText("Floating indicators active")
                .setSmallIcon(android.R.drawable.ic_menu_info_details).build()
        } else {
            Notification.Builder(this).setContentTitle("Edge Metrics")
                .setContentText("Floating indicators active")
                .setSmallIcon(android.R.drawable.ic_menu_info_details).build()
        }
        startForeground(1, notification)
    }

    private fun updateAutomatic() {
        val data = MetricStore.load(this)
        val batteryIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        batteryLevel = (level * 100f / scale.coerceAtLeast(1)).roundToInt().coerceIn(0, 100)

        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        isCharging = plugged != 0 && (status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL)

        val batteryManager = getSystemService(BATTERY_SERVICE) as BatteryManager
        val currentMicroAmps = abs(batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW).toLong())
        val voltageMilliVolts = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val chargingWatts = currentMicroAmps.toDouble() * voltageMilliVolts.toDouble() / 1_000_000_000.0
        chargingColor = when {
            !isCharging -> Color.TRANSPARENT
            chargingWatts >= 25.0 -> Color.rgb(181, 107, 255)
            chargingWatts >= 10.0 -> Color.rgb(53, 183, 255)
            else -> Color.rgb(32, 200, 120)
        }
        batteryColor = if (isCharging) chargingColor else when {
            batteryLevel >= 60 -> Color.rgb(32, 200, 120)
            batteryLevel >= 20 -> Color.rgb(245, 166, 35)
            else -> Color.rgb(240, 68, 68)
        }

        val memory = ActivityManager.MemoryInfo()
        (getSystemService(ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(memory)
        val ramUsed = (((memory.totalMem - memory.availMem).toDouble() /
            memory.totalMem.coerceAtLeast(1L)) * 100).roundToInt().coerceIn(0, 100)
        val temperature = ((batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f).roundToInt()

        data.forEach {
            it.value = when (it.source) {
                "battery" -> batteryLevel
                "memory" -> ramUsed
                "temperature" -> temperature
                else -> it.value
            }
        }
        MetricStore.save(this, data)
    }

    private fun drawPanel() {
        overlayRoot?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        if (!MetricStore.isOverlayEnabled(this)) {
            stopSelf()
            return
        }

        val metrics = MetricStore.load(this).filter { it.enabled }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            clipChildren = false
            clipToPadding = false
        }

        val sidebar = EdgeBarLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(7), dp(9), dp(7), dp(9))
            glowColor = chargingColor
            cornerRadius = if (collapsed) dp(36).toFloat() else dp(24).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                if (collapsed) dp(76) else dp(116),
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnTouchListener(dragListener)
        }

        val toggle = TextView(this).apply {
            text = if (collapsed) "‹" else "›"
            textSize = 18f
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFFB8C4D8.toInt())
            includeFontPadding = false
        }
        sidebar.addView(toggle, LinearLayout.LayoutParams(-1, dp(20)))

        metrics.forEach { metric ->
            sidebar.addView(metricRow(metric, collapsed), LinearLayout.LayoutParams(-1, if (collapsed) dp(34) else dp(48)))
        }

        val settingsButton = TextView(this).apply {
            text = "⚙"
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(0xFF080808.toInt())
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), 0xFF3B4658.toInt())
            }
            elevation = dp(7).toFloat()
            contentDescription = "Open Edge Metrics settings"
            setOnClickListener {
                val launch = Intent(this@OverlayService, MainActivity::class.java).apply {
                    putExtra(MainActivity.EXTRA_OPEN_SETTINGS, true)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                startActivity(launch)
            }
        }

        root.addView(sidebar)
        val buttonParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply {
            topMargin = dp(9)
        }
        root.addView(settingsButton, buttonParams)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.END or Gravity.TOP
            x = positionX
            y = if (positionY == 0) dp(150) else positionY
        }

        bar = sidebar
        overlayRoot = root
        try {
            wm.addView(root, params)
            root.tag = params
        } catch (_: Exception) {
            overlayRoot = null
            bar = null
        }
    }

    private fun metricRow(metric: Metric, compact: Boolean): LinearLayout {
        val color = when (metric.source) {
            "battery" -> batteryColor
            "memory" -> Color.rgb(66, 185, 255)
            "temperature" -> Color.rgb(255, 155, 69)
            else -> metric.color
        }
        val value = when (metric.source) {
            "battery" -> "${batteryLevel}%"
            "temperature" -> {
                val celsius = metric.value
                if (MetricStore.temperatureUnit(this) == "Fahrenheit") {
                    "${(celsius * 9f / 5f + 32f).roundToInt()}°F"
                } else "${celsius}°C"
            }
            else -> "${metric.value}%"
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }
        row.addView(MetricIconView(this, metric.source, color, batteryLevel, isCharging),
            LinearLayout.LayoutParams(dp(if (compact) 20 else 24), dp(if (compact) 20 else 24)))
        val info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (compact) Gravity.CENTER else Gravity.CENTER_VERTICAL
            setPadding(dp(5), 0, 0, 0)
        }
        if (!compact) {
            val label = when (metric.source) {
                "battery" -> "BATTERY"
                "memory" -> "RAM"
                "temperature" -> "TEMP"
                else -> metric.name.uppercase()
            }
            info.addView(TextView(this).apply {
                text = label
                textSize = 8f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(0xFF9CA9BD.toInt())
                includeFontPadding = false
            })
        }
        info.addView(TextView(this).apply {
            text = value
            textSize = if (compact) 10f else 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            includeFontPadding = false
            maxLines = 1
        })
        row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
        return row
    }

    private val dragListener = View.OnTouchListener { view, event ->
        val root = overlayRoot ?: return@OnTouchListener false
        val params = root.tag as? WindowManager.LayoutParams ?: return@OnTouchListener false
        var startX = 0
        var startY = 0
        var downX = 0f
        var downY = 0f
        var moved = false
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                startX = params.x
                startY = params.y
                downX = event.rawX
                downY = event.rawY
                view.setTag(R.idTag(), floatArrayOf(startX.toFloat(), startY.toFloat(), downX, downY, 0f))
                true
            }
            MotionEvent.ACTION_MOVE -> {
                val state = view.getTag(R.idTag()) as? FloatArray ?: return@OnTouchListener true
                val dx = (state[2] - event.rawX).toInt()
                val dy = (event.rawY - state[3]).toInt()
                moved = abs(dx) > dp(3) || abs(dy) > dp(3)
                if (moved) state[4] = 1f
                params.x = (state[0].toInt() + dx).coerceIn(0, maxOverlayX(root))
                params.y = (state[1].toInt() + dy).coerceIn(minOverlayY(), maxOverlayY(root))
                positionX = params.x
                positionY = params.y
                try { wm.updateViewLayout(root, params) } catch (_: Exception) {}
                true
            }
            MotionEvent.ACTION_UP -> {
                val state = view.getTag(R.idTag()) as? FloatArray
                if (state == null || state[4] == 0f) {
                    collapsed = !collapsed
                    drawPanel()
                }
                true
            }
            MotionEvent.ACTION_CANCEL -> true
            else -> false
        }
    }

    private fun maxOverlayX(view: View): Int {
        val metrics = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(metrics)
        return (metrics.widthPixels - view.width - dp(4)).coerceAtLeast(0)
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

    private fun View.R.idTag(): Int = 0x0ED6A

    private inner class EdgeBarLayout(context: Context) : LinearLayout(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        var glowColor: Int = Color.TRANSPARENT
            set(value) { field = value; invalidate() }
        var cornerRadius: Float = dp(24).toFloat()

        init {
            setWillNotDraw(false)
            setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        }

        override fun onDraw(canvas: Canvas) {
            val rect = RectF(1f, 1f, width - 1f, height - 1f)
            paint.style = Paint.Style.FILL
            paint.color = Color.BLACK
            paint.clearShadowLayer()
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, paint)

            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(1).toFloat()
            paint.color = if (glowColor == Color.TRANSPARENT) 0xFF30343D.toInt() else glowColor
            if (glowColor != Color.TRANSPARENT) {
                paint.setShadowLayer(dp(7).toFloat(), 0f, 0f, glowColor)
                canvas.drawRoundRect(rect, cornerRadius, cornerRadius, paint)
                paint.clearShadowLayer()
            }
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, paint)
        }
    }

    private inner class MetricIconView(
        context: Context,
        private val source: String,
        private val iconColor: Int,
        private val level: Int,
        private val charging: Boolean
    ) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val sx = width / 28f
            val sy = height / 28f
            canvas.save()
            canvas.scale(sx, sy)
            paint.color = iconColor
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.2f
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND

            when (source) {
                "battery" -> {
                    val body = RectF(4f, 7f, 23f, 22f)
                    canvas.drawRoundRect(body, 3f, 3f, paint)
                    canvas.drawRoundRect(RectF(23f, 11f, 26f, 18f), 1f, 1f, paint)
                    paint.style = Paint.Style.FILL
                    val fillWidth = 15f * level.coerceIn(0, 100) / 100f
                    canvas.drawRoundRect(RectF(6.5f, 9.5f, 6.5f + fillWidth, 19.5f), 1.5f, 1.5f, paint)
                    if (charging) {
                        paint.color = Color.WHITE
                        val bolt = Path().apply {
                            moveTo(15f, 9f); lineTo(11f, 15f); lineTo(14f, 15f)
                            lineTo(12f, 20f); lineTo(18f, 13f); lineTo(15f, 13f); close()
                        }
                        canvas.drawPath(bolt, paint)
                    }
                }
                "memory" -> {
                    canvas.drawRoundRect(RectF(6f, 6f, 22f, 22f), 3f, 3f, paint)
                    for (i in 0..3) {
                        val x = 8f + i * 4.2f
                        canvas.drawLine(x, 3f, x, 6f, paint)
                        canvas.drawLine(x, 22f, x, 25f, paint)
                    }
                    canvas.drawLine(9f, 11f, 19f, 11f, paint)
                    canvas.drawLine(9f, 15f, 19f, 15f, paint)
                    canvas.drawLine(9f, 19f, 16f, 19f, paint)
                }
                "temperature" -> {
                    canvas.drawRoundRect(RectF(11f, 4f, 17f, 19f), 3f, 3f, paint)
                    canvas.drawCircle(14f, 21f, 5f, paint)
                    paint.style = Paint.Style.FILL
                    canvas.drawRoundRect(RectF(12.5f, 11f, 15.5f, 21f), 1.5f, 1.5f, paint)
                    canvas.drawCircle(14f, 21f, 3f, paint)
                }
            }
            canvas.restore()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        overlayRoot?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        overlayRoot = null
        bar = null
        super.onDestroy()
    }
}
