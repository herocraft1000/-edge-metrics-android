package com.herocraft.edgemetrics

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.*
import android.Manifest
import android.content.pm.PackageManager
import kotlin.math.roundToInt

class MainActivity : Activity() {
    companion object {
        const val EXTRA_OPEN_SETTINGS = "open_settings"
    }
    private var items = mutableListOf<Metric>()
    private var ar = true
    private var settingsPage = false
    private val bg = Color.rgb(8, 12, 25)
    private val panel = Color.rgb(19, 27, 49)
    private val muted = Color.rgb(157, 172, 199)
    private val cyan = Color.rgb(48, 194, 255)
    private val purple = Color.rgb(174, 73, 255)
    private fun t(en: String, arabic: String) = if (ar) arabic else en

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        ar = MetricStore.isArabic(this)
        items = MetricStore.load(this)
        settingsPage = intent.getBooleanExtra(EXTRA_OPEN_SETTINGS, false)
        if (settingsPage) drawSettings() else drawHome()
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 5)
        }
    }

    override fun onResume() {
        super.onResume()
        items = MetricStore.load(this)
        if (settingsPage) drawSettings() else drawHome()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        settingsPage = intent.getBooleanExtra(EXTRA_OPEN_SETTINGS, false)
        if (settingsPage) drawSettings() else drawHome()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun rounded(color: Int, radius: Int = 22, stroke: Int = 0) =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke != 0) setStroke(dp(1), stroke)
        }

    private fun text(value: String, size: Float, color: Int = Color.WHITE, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
        }

    private fun basePage(title: String, subtitle: String): Pair<LinearLayout, LinearLayout> {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            // Keep app content clear of Android's status and navigation bars.
            // This applies to both the dashboard and settings because they share basePage().
            setOnApplyWindowInsetsListener { view, insets ->
                val topInset: Int
                val bottomInset: Int
                if (Build.VERSION.SDK_INT >= 30) {
                    val systemBars = insets.getInsets(WindowInsets.Type.systemBars())
                    topInset = systemBars.top
                    bottomInset = systemBars.bottom
                } else {
                    @Suppress("DEPRECATION")
                    run {
                        topInset = insets.systemWindowInsetTop
                        bottomInset = insets.systemWindowInsetBottom
                    }
                }
                view.setPadding(view.paddingLeft, topInset, view.paddingRight, bottomInset)
                insets
            }
        }
        val scroll = ScrollView(this).apply { clipToPadding = false }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(22))
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val logo = TextView(this).apply {
            text = "↗"; textSize = 29f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(purple, cyan)).apply { cornerRadius = dp(16).toFloat() }
            layoutParams = LinearLayout.LayoutParams(dp(52), dp(52))
        }
        header.addView(logo)
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        brand.addView(text("EDGE METRICS", 19f, Color.WHITE, true))
        brand.addView(text(t("Device performance", "مراقبة أداء الجهاز"), 11f, muted))
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(actionChip("⚙", t("Settings", "الإعدادات")) { settingsPage = true; drawSettings() })
        body.addView(header)
        body.addView(space(24))
        body.addView(text(title, 23f, Color.WHITE, true))
        body.addView(text(subtitle, 13f, muted))
        body.addView(space(18))
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        return Pair(root, body)
    }

    private fun drawHome() {
        settingsPage = false
        items = MetricStore.load(this)
        val (root, body) = basePage(t("Dashboard", "لوحة التحكم"), t("Your three essential device indicators", "المؤشرات الثلاثة الأساسية لجهازك"))
        val overlayEnabled = MetricStore.isOverlayEnabled(this)
        body.addView(toggleCard(
            t("Floating sidebar", "الشريط العائم"),
            t("Show metrics above other apps", "إظهار المؤشرات فوق التطبيقات"),
            overlayEnabled
        ) { setOverlay(it) })
        body.addView(space(22))
        body.addView(text(t("DEVICE MONITORING", "مراقبة الجهاز"), 12f, cyan, true))
        body.addView(space(10))
        items.forEach { metric ->
            val value = readMetric(metric.source)
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = rounded(panel, 20, 0xFF293653.toInt())
            }
            val ring = RingView(value, metric.color, metric.source)
            card.addView(ring, LinearLayout.LayoutParams(dp(76), dp(76)))
            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(6), 0) }
            info.addView(text(metricTitle(metric.source), 16f, Color.WHITE, true))
            info.addView(text(metricSubtitle(metric.source), 11f, muted))
            info.addView(space(5))
            info.addView(text(metricValueText(metric.source, value), 14f, metric.color, true))
            card.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
            val switch = Switch(this).apply {
                isChecked = metric.enabled
                text = ""
                contentDescription = t("Show indicator", "إظهار المؤشر")
                applySwitchColors(this)
                setOnCheckedChangeListener { _, checked ->
                    metric.enabled = checked
                    MetricStore.save(this@MainActivity, items)
                    refreshOverlay()
                    drawHome()
                }
            }
            card.addView(switch)
            body.addView(card)
            body.addView(space(10))
        }
        body.addView(space(8))
        body.addView(text(t("Each switch controls whether its indicator appears in the floating sidebar.", "كل زر يتحكم بظهور المؤشر داخل الشريط العائم."), 12f, muted))
        addBottomNav(root, false)
        setContentView(root)
    }

    private fun drawSettings() {
        settingsPage = true
        val (root, body) = basePage(t("Settings", "الإعدادات"), t("Customize your Edge Metrics experience", "خصص تجربة Edge Metrics"))
        body.addView(text(t("GENERAL", "عام"), 12f, cyan, true))
        body.addView(space(10))
        val languageCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(15))
            background = rounded(panel, 20, 0xFF293653.toInt())
        }
        languageCard.addView(text(t("App language", "لغة التطبيق"), 16f, Color.WHITE, true))
        languageCard.addView(text(t("Choose the language used throughout the app", "اختر اللغة المستخدمة في جميع صفحات التطبيق"), 11f, muted))
        languageCard.addView(space(12))
        val languageRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val arButton = languageButton("العربية", ar) { ar = true; MetricStore.setArabic(this, true); drawSettings() }
        val enButton = languageButton("English", !ar) { ar = false; MetricStore.setArabic(this, false); drawSettings() }
        languageRow.addView(arButton, LinearLayout.LayoutParams(0, dp(46), 1f))
        val gap = View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(10), 1) }
        languageRow.addView(gap)
        languageRow.addView(enButton, LinearLayout.LayoutParams(0, dp(46), 1f))
        languageCard.addView(languageRow)
        body.addView(languageCard)
        body.addView(space(14))
        body.addView(text(t("TEMPERATURE", "الحرارة"), 12f, cyan, true))
        body.addView(space(10))
        val temperatureCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(15))
            background = rounded(panel, 20, 0xFF293653.toInt())
        }
        temperatureCard.addView(text(t("Temperature unit", "وحدة قياس الحرارة"), 16f, Color.WHITE, true))
        temperatureCard.addView(text(t("Choose Celsius or Fahrenheit for the floating indicator", "اختر وحدة الحرارة التي تظهر في الشريط العائم"), 11f, muted))
        temperatureCard.addView(space(12))
        val temperatureRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val currentUnit = MetricStore.temperatureUnit(this)
        temperatureRow.addView(languageButton("Celsius  °C", currentUnit == "Celsius") {
            MetricStore.setTemperatureUnit(this, "Celsius")
            refreshOverlay()
            drawSettings()
        }, LinearLayout.LayoutParams(0, dp(46), 1f))
        temperatureRow.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(10), 1) })
        temperatureRow.addView(languageButton("Fahrenheit  °F", currentUnit == "Fahrenheit") {
            MetricStore.setTemperatureUnit(this, "Fahrenheit")
            refreshOverlay()
            drawSettings()
        }, LinearLayout.LayoutParams(0, dp(46), 1f))
        temperatureCard.addView(temperatureRow)
        body.addView(temperatureCard)
        body.addView(space(14))
        body.addView(text(t("FLOATING SIDEBAR", "الشريط العائم"), 12f, cyan, true))
        body.addView(space(10))
        body.addView(toggleCard(
            t("Floating sidebar", "الشريط العائم"),
            t("Green: visible  •  Red: hidden", "الأخضر: ظاهر  •  الأحمر: مخفي"),
            MetricStore.isOverlayEnabled(this)
        ) { setOverlay(it); drawSettings() })
        body.addView(space(10))
        body.addView(text(t("Android may ask for permission to display over other apps the first time you enable the sidebar.", "قد يطلب Android إذن الظهور فوق التطبيقات عند تفعيل الشريط لأول مرة."), 11f, muted))
        addBottomNav(root, true)
        setContentView(root)
    }

    private fun addBottomNav(root: LinearLayout, settings: Boolean) {
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(12))
            background = rounded(0xFF0F172A.toInt(), 0)
        }
        nav.addView(navItem("⌂", t("Home", "الرئيسية"), !settings) { drawHome() }, LinearLayout.LayoutParams(0, dp(56), 1f))
        nav.addView(navItem("⚙", t("Settings", "الإعدادات"), settings) { drawSettings() }, LinearLayout.LayoutParams(0, dp(56), 1f))
        root.addView(nav)
    }

    private fun navItem(icon: String, label: String, selected: Boolean, click: () -> Unit) =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = if (selected) rounded(0xFF1B3A75.toInt(), 16, 0xFF287BE2.toInt()) else null
            addView(text(icon, 22f, if (selected) Color.WHITE else muted, true).apply { gravity = Gravity.CENTER })
            addView(text(label, 11f, if (selected) Color.WHITE else muted, selected).apply { gravity = Gravity.CENTER })
            setOnClickListener { click() }
        }

    private fun toggleCard(title: String, subtitle: String, checked: Boolean, changed: (Boolean) -> Unit): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(14), dp(14))
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xFF20234B.toInt(), 0xFF102B48.toInt())).apply {
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), 0xFF365D9B.toInt())
            }
        }
        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        info.addView(text(title, 16f, Color.WHITE, true))
        info.addView(text(subtitle, 11f, muted))
        card.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
        val toggle = Switch(this).apply {
            isChecked = checked
            text = ""
            applySwitchColors(this)
            setOnCheckedChangeListener { _, value -> changed(value) }
        }
        card.addView(toggle)
        card.setOnClickListener { toggle.isChecked = !toggle.isChecked }
        return card
    }

    private fun applySwitchColors(toggle: Switch) {
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        toggle.thumbTintList = ColorStateList(states, intArrayOf(0xFF20D89A.toInt(), 0xFFE34C5B.toInt()))
        toggle.trackTintList = ColorStateList(states, intArrayOf(0x6620D89A, 0x66E34C5B))
    }

    private fun languageButton(label: String, selected: Boolean, click: () -> Unit) =
        TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            textSize = 14f
            setTextColor(Color.WHITE)
            background = rounded(if (selected) 0xFF245A91.toInt() else 0xFF26324B.toInt(), 13, if (selected) cyan else 0)
            setOnClickListener { click() }
        }

    private fun actionChip(label: String, description: String, click: () -> Unit): View =
        TextView(this).apply {
            text = label
            contentDescription = description
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xFF6637C8.toInt(), 0xFF1478C8.toInt())).apply { cornerRadius = dp(14).toFloat() }
            setOnClickListener { click() }
        }

    private fun metricTitle(source: String) = when (source) {
        "battery" -> t("Battery", "البطارية")
        "memory" -> t("RAM", "الرام")
        else -> t("Device temperature", "حرارة الجهاز")
    }

    private fun metricSubtitle(source: String) = when (source) {
        "battery" -> t("Current battery level", "مستوى شحن البطارية")
        "memory" -> t("Used system memory", "الذاكرة المستخدمة من النظام")
        else -> t("Battery temperature reading", "قراءة حرارة البطارية")
    }

    private fun displayTemperature(value: Int): String {
        return if (MetricStore.temperatureUnit(this) == "Fahrenheit") {
            "${(value * 9f / 5f + 32f).roundToInt()}°F"
        } else "${value}°C"
    }

    private fun metricValueText(source: String, value: Int) =
        if (source == "temperature") displayTemperature(value) else "$value%"

    private fun readMetric(source: String): Int = try {
        when (source) {
            "battery" -> {
                val intent = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val level = intent?.getIntExtra("level", 0) ?: 0
                val scale = intent?.getIntExtra("scale", 100) ?: 100
                level * 100 / scale.coerceAtLeast(1)
            }
            "memory" -> {
                val am = getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager
                val mi = android.app.ActivityManager.MemoryInfo()
                am.getMemoryInfo(mi)
                (((mi.totalMem - mi.availMem).toDouble() / mi.totalMem.coerceAtLeast(1)) * 100).toInt().coerceIn(0, 100)
            }
            else -> {
                val intent = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                ((intent?.getIntExtra("temperature", 0) ?: 0) / 10f).toInt()
            }
        }
    } catch (_: Exception) { 0 }

    private fun setOverlay(enabled: Boolean) {
        if (enabled && !Settings.canDrawOverlays(this)) {
            MetricStore.setOverlayEnabled(this, false)
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            Toast.makeText(this, t("Allow display over other apps, then turn the switch on again.", "اسمح بالظهور فوق التطبيقات، ثم فعّل الزر مجدداً."), Toast.LENGTH_LONG).show()
            return
        }
        MetricStore.setOverlayEnabled(this, enabled)
        if (enabled) {
            val service = Intent(this, OverlayService::class.java)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(service) else startService(service)
        } else {
            stopService(Intent(this, OverlayService::class.java))
        }
    }

    private fun refreshOverlay() {
        if (MetricStore.isOverlayEnabled(this)) {
            stopService(Intent(this, OverlayService::class.java))
            val service = Intent(this, OverlayService::class.java)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(service) else startService(service)
        }
    }

    private fun space(height: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(height)) }

    private inner class RingView(private val value: Int, private val ringColor: Int, private val source: String) : View(this@MainActivity) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val radius = minOf(width, height) * 0.37f
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(7).toFloat()
            paint.strokeCap = Paint.Cap.ROUND
            paint.color = 0xFF34415D.toInt()
            canvas.drawCircle(cx, cy, radius, paint)
            if (source != "temperature") {
                paint.color = ringColor
                canvas.drawArc(cx - radius, cy - radius, cx + radius, cy + radius, -90f, 360f * value.coerceIn(0, 100) / 100, false, paint)
            } else {
                paint.color = ringColor
                canvas.drawArc(cx - radius, cy - radius, cx + radius, cy + radius, -90f, 210f, false, paint)
            }
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = dp(16).toFloat()
            val label = if (source == "temperature") displayTemperature(value) else "$value%"
            canvas.drawText(label, cx, cy + dp(6), paint)
        }
    }
}
