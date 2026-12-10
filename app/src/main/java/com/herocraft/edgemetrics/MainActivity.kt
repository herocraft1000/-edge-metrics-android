package com.herocraft.edgemetrics

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*
import android.Manifest
import android.content.pm.PackageManager

class MainActivity : Activity() {
    private var items = mutableListOf<Metric>()
    private var ar = true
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
        window.decorView.systemUiVisibility = 0
        items = MetricStore.load(this)
        draw()
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 5)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun rounded(color: Int, radius: Int = 22, stroke: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke != 0) setStroke(dp(1), stroke)
        }

    private fun text(value: String, size: Float, color: Int = Color.WHITE, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
        }

    private fun draw() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        }
        val scroll = ScrollView(this).apply { clipToPadding = false }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(18))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val logo = TextView(this).apply {
            text = "↗"
            textSize = 30f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(purple, cyan)).apply { cornerRadius = dp(17).toFloat() }
            layoutParams = LinearLayout.LayoutParams(dp(54), dp(54))
        }
        header.addView(logo)
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        brand.addView(text("EDGE METRICS", 21f, Color.WHITE, true))
        brand.addView(text(t("Performance dashboard", "لوحة مراقبة الأداء"), 12f, muted))
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(actionChip("⚙", t("Settings", "الإعدادات")) { showSettings() })
        body.addView(header)
        body.addView(space(22))

        body.addView(text(t("Your device at a glance", "نظرة سريعة على جهازك"), 22f, Color.WHITE, true))
        body.addView(text(t("Live indicators and quick controls", "المؤشرات والتحكم السريع"), 13f, muted))
        body.addView(space(16))

        val overlayCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(14), dp(14))
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xFF20234B.toInt(), 0xFF102B48.toInt())).apply {
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), 0xFF365D9B.toInt())
            }
        }
        val overlayInfo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        overlayInfo.addView(text(t("Floating sidebar", "الشريط العائم"), 16f, Color.WHITE, true))
        overlayInfo.addView(text(t("Show your metrics over other apps", "اعرض مؤشراتك فوق التطبيقات"), 11f, muted))
        overlayCard.addView(overlayInfo, LinearLayout.LayoutParams(0, -2, 1f))
        overlayCard.addView(actionChip(t("SHOW", "إظهار"), t("Open overlay", "فتح الشريط")) { showOverlay() })
        body.addView(overlayCard)
        body.addView(space(20))

        body.addView(text(t("Live overview", "ملخص المؤشرات"), 17f, Color.WHITE, true))
        body.addView(space(10))
        val automatic = items.filter { it.automatic }
        if (automatic.isNotEmpty()) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            automatic.take(2).forEachIndexed { index, metric ->
                val value = when (metric.source) {
                    "battery" -> batteryPercent()
                    "memory" -> memoryPercent()
                    else -> metric.value
                }
                val color = if (index == 0) 0xFF20D89A.toInt() else cyan
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(dp(8), dp(14), dp(8), dp(12))
                    background = rounded(panel, 24, if (index == 0) 0xFF1C765F.toInt() else 0xFF235C91.toInt())
                }
                card.addView(RingView(value, color, 100).apply { layoutParams = LinearLayout.LayoutParams(dp(112), dp(112)) })
                card.addView(text(metric.name, 14f, Color.WHITE, true).apply { gravity = Gravity.CENTER })
                card.addView(text(t("AUTOMATIC", "تلقائي"), 10f, color, true).apply { gravity = Gravity.CENTER })
                val lp = LinearLayout.LayoutParams(0, -2, 1f)
                if (index == 0) lp.marginEnd = dp(8) else lp.marginStart = dp(8)
                row.addView(card, lp)
            }
            body.addView(row)
        } else {
            val empty = TextView(this).apply {
                text = t("Add automatic indicators to see live device data here.", "أضف مؤشرات تلقائية لعرض بيانات الجهاز هنا.")
                setTextColor(muted); textSize = 13f; setPadding(dp(14), dp(18), dp(14), dp(18)); background = rounded(panel)
            }
            body.addView(empty)
        }
        body.addView(space(22))

        val section = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        section.addView(text(t("My indicators", "مؤشراتي"), 18f, Color.WHITE, true), LinearLayout.LayoutParams(0, -2, 1f))
        section.addView(actionChip("+", t("Add indicator", "إضافة مؤشر")) { add() })
        body.addView(section)
        body.addView(space(10))

        if (items.isEmpty()) {
            body.addView(text(t("No indicators yet. Add your first one.", "لا توجد مؤشرات بعد. أضف أول مؤشر."), 13f, muted))
        }
        items.forEach { metric ->
            val value = when (metric.source) {
                "battery" -> batteryPercent()
                "memory" -> memoryPercent()
                else -> metric.value
            }
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(8), dp(10))
                background = rounded(panel, 18, 0xFF293653.toInt())
            }
            val swatch = TextView(this).apply {
                text = if (metric.automatic) "◉" else "●"
                textSize = 23f
                gravity = Gravity.CENTER
                setTextColor(metric.color)
                background = rounded(0xFF26324B.toInt(), 13)
                layoutParams = LinearLayout.LayoutParams(dp(46), dp(46))
            }
            card.addView(swatch)
            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(4), 0) }
            info.addView(text(metric.name, 15f, Color.WHITE, true))
            info.addView(text(if (metric.automatic) t("Automatic device value", "قيمة تلقائية من الجهاز") else t("Manual indicator", "مؤشر يدوي"), 11f, muted))
            card.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
            card.addView(text("$value%", 17f, metric.color, true))
            card.setOnClickListener { edit(metric, false) }
            card.setOnLongClickListener {
                AlertDialog.Builder(this).setItems(arrayOf(t("Edit", "تعديل"), t("Delete", "حذف"))) { _, which ->
                    if (which == 0) edit(metric, false) else {
                        items.removeAll { it.id == metric.id }; save()
                    }
                }.show()
                true
            }
            body.addView(card)
            body.addView(space(8))
        }

        val hint = TextView(this).apply {
            text = t("TIP  •  Tap an indicator to edit it. Long-press to delete.", "ملاحظة  •  اضغط على المؤشر لتعديله، واضغط مطولاً لحذفه.")
            textSize = 11f
            setTextColor(muted)
            setPadding(dp(4), dp(10), dp(4), dp(10))
        }
        body.addView(hint)
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(8), dp(10), dp(12))
            background = 0xFF0F172A.toInt().let { rounded(it, 0) }
        }
        nav.addView(navItem("⌂", t("Home", "الرئيسية"), true), LinearLayout.LayoutParams(0, dp(58), 1f))
        nav.addView(navItem("☷", t("Metrics", "المؤشرات"), false) { add() }, LinearLayout.LayoutParams(0, dp(58), 1f))
        nav.addView(navItem("⚙", t("Settings", "الإعدادات"), false) { showSettings() }, LinearLayout.LayoutParams(0, dp(58), 1f))
        root.addView(nav)
        setContentView(root)
    }

    private fun space(height: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(height)) }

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

    private fun navItem(icon: String, label: String, selected: Boolean, click: (() -> Unit)? = null): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = if (selected) rounded(0xFF1B3A75.toInt(), 16, 0xFF287BE2.toInt()) else null
            addView(text(icon, 22f, if (selected) Color.WHITE else muted, true).apply { gravity = Gravity.CENTER })
            addView(text(label, 11f, if (selected) Color.WHITE else muted, selected).apply { gravity = Gravity.CENTER })
            setOnClickListener { click?.invoke() }
        }

    private fun batteryPercent(): Int = try {
        val battery = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra("level", 0) ?: 0
        val scale = battery?.getIntExtra("scale", 100) ?: 100
        (level * 100 / scale.coerceAtLeast(1)).coerceIn(0, 100)
    } catch (_: Exception) { 0 }

    private fun memoryPercent(): Int = try {
        val am = getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager
        val mi = android.app.ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        (((mi.totalMem - mi.availMem).toDouble() / mi.totalMem.coerceAtLeast(1)) * 100).toInt().coerceIn(0, 100)
    } catch (_: Exception) { 0 }

    private fun add() {
        AlertDialog.Builder(this).setTitle(t("Add indicator", "إضافة مؤشر"))
            .setItems(arrayOf(t("Manual", "يدوي"), t("Battery (automatic)", "البطارية (تلقائي)"), t("Available memory (automatic)", "الذاكرة المتاحة (تلقائي)"))) { _, n ->
                val m = when (n) {
                    1 -> Metric(System.currentTimeMillis(), "Battery", 0, 0xFF20D89A.toInt(), true, "battery")
                    2 -> Metric(System.currentTimeMillis(), "Memory", 0, 0xFF30C2FF.toInt(), true, "memory")
                    else -> Metric(System.currentTimeMillis(), "New metric", 50, 0xFFAE49FF.toInt())
                }
                if (n == 0) edit(m, true) else { items.add(m); save() }
            }.show()
    }

    private fun edit(m: Metric, fresh: Boolean) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(8), dp(22), 0) }
        val name = EditText(this).apply { setText(m.name); hint = t("Name", "الاسم") }
        val value = EditText(this).apply { setText(m.value.toString()); hint = t("Value 0-100", "القيمة 0-100"); inputType = 2; isEnabled = !m.automatic }
        box.addView(name); box.addView(value)
        AlertDialog.Builder(this).setTitle(t("Edit indicator", "تعديل المؤشر")).setView(box)
            .setNegativeButton(t("Cancel", "إلغاء"), null).setPositiveButton(t("Save", "حفظ")) { _, _ ->
                m.name = name.text.toString().ifBlank { "Metric" }
                if (!m.automatic) m.value = value.text.toString().toIntOrNull()?.coerceIn(0, 100) ?: m.value
                if (fresh) items.add(m)
                save()
            }.show()
    }

    private fun showSettings() {
        AlertDialog.Builder(this).setTitle(t("Settings", "الإعدادات"))
            .setItems(arrayOf(t("Switch language", "تغيير اللغة"), t("Show floating sidebar", "إظهار الشريط العائم"), t("Hide floating sidebar", "إخفاء الشريط العائم"))) { _, which ->
                when (which) {
                    0 -> { ar = !ar; draw() }
                    1 -> showOverlay()
                    2 -> stopService(Intent(this, OverlayService::class.java))
                }
            }.show()
    }

    private fun save() { MetricStore.save(this, items); draw() }

    private fun showOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            Toast.makeText(this, t("Allow display over other apps, then tap Show again", "اسمح بالظهور فوق التطبيقات ثم اضغط إظهار مجدداً"), Toast.LENGTH_LONG).show()
            return
        }
        MetricStore.save(this, items)
        val i = Intent(this, OverlayService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }

    private inner class RingView(private val value: Int, private val ringColor: Int, private val max: Int) : View(this@MainActivity) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val radius = minOf(width, height) * 0.39f
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(9).toFloat()
            paint.strokeCap = Paint.Cap.ROUND
            paint.color = 0xFF34415D.toInt()
            canvas.drawCircle(cx, cy, radius, paint)
            paint.color = ringColor
            canvas.drawArc(cx - radius, cy - radius, cx + radius, cy + radius, -90f, 360f * value.coerceIn(0, max) / max, false, paint)
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = dp(25).toFloat()
            canvas.drawText("$value%", cx, cy + dp(9), paint)
        }
    }
}
