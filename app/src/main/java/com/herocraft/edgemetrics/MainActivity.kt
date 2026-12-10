package com.herocraft.edgemetrics
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.graphics.Color
import android.view.Gravity
import android.widget.*
import android.Manifest
import android.content.pm.PackageManager

class MainActivity : Activity() {
    private var items = mutableListOf<Metric>()
    private var ar = true
    private fun t(en:String, arabic:String) = if(ar) arabic else en
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        items=MetricStore.load(this)
        draw()
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),5)
    }
    private fun draw() {
        val root=LinearLayout(this).apply { orientation=1; setPadding(20,28,20,20); setBackgroundColor(0xFF0D1017.toInt()) }
        val scroll=ScrollView(this)
        val body=LinearLayout(this).apply { orientation=1 }
        body.addView(TextView(this).apply { text="EDGE METRICS"; textSize=25f; gravity=Gravity.CENTER; setTextColor(Color.WHITE); setPadding(0,12,0,24) })
        body.addView(TextView(this).apply { text=t("Your indicators","مؤشراتك"); textSize=19f; setTextColor(Color.WHITE) })
        items.forEach { m ->
            val row=LinearLayout(this).apply { orientation=0; gravity=Gravity.CENTER_VERTICAL; setPadding(8,6,0,6); setBackgroundColor(0xFF1C2330.toInt()) }
            row.addView(TextView(this).apply { text=m.name+" • "+(if(m.automatic) "AUTO" else m.value.toString()+"%"); textSize=15f; setTextColor(Color.WHITE) },LinearLayout.LayoutParams(0,-2,1f))
            row.addView(Button(this).apply { text=t("Edit","تعديل"); setOnClickListener { edit(m,false) } })
            row.addView(Button(this).apply { text="×"; setOnClickListener { items.removeAll { it.id==m.id }; save() } })
            body.addView(row)
        }
        body.addView(btn(t("+ Add indicator","+ إضافة مؤشر")) { add() })
        body.addView(btn(t("Show floating sidebar","إظهار الشريط العائم")) { showOverlay() })
        body.addView(btn(t("Hide floating sidebar","إخفاء الشريط العائم")) { stopService(Intent(this,OverlayService::class.java)) })
        body.addView(btn(t("العربية / English","العربية / English")) { ar=!ar; draw() })
        body.addView(TextView(this).apply { text=t("Automatic options: battery and available memory. Manual indicators can be edited.","المؤشرات التلقائية: البطارية والذاكرة المتاحة. ويمكن تعديل المؤشرات اليدوية."); setTextColor(0xFF9DA8BA.toInt()); textSize=13f; setPadding(4,18,4,8) })
        scroll.addView(body)
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        setContentView(root)
    }
    private fun btn(s:String, f:()->Unit)=Button(this).apply { text=s; setOnClickListener { f() } }
    private fun add() {
        AlertDialog.Builder(this).setTitle(t("Add indicator","إضافة مؤشر"))
            .setItems(arrayOf(t("Manual","يدوي"),t("Battery (automatic)","البطارية (تلقائي)"),t("Available memory (automatic)","الذاكرة المتاحة (تلقائي)"))) { _, n ->
                val m=when(n) {
                    1->Metric(System.currentTimeMillis(),"Battery",0,0xFFFFB454.toInt(),true,"battery")
                    2->Metric(System.currentTimeMillis(),"Memory",0,0xFF5B9BFF.toInt(),true,"memory")
                    else->Metric(System.currentTimeMillis(),"New metric",50,0xFF35C9A5.toInt())
                }
                if(n==0) edit(m,true) else { items.add(m); save() }
            }.show()
    }
    private fun edit(m:Metric, fresh:Boolean) {
        val box=LinearLayout(this).apply { orientation=1; setPadding(24,8,24,0) }
        val name=EditText(this).apply { setText(m.name); hint=t("Name","الاسم") }
        val value=EditText(this).apply { setText(m.value.toString()); hint=t("Value 0-100","القيمة 0-100"); inputType=2 }
        box.addView(name); box.addView(value)
        AlertDialog.Builder(this).setTitle(t("Edit indicator","تعديل المؤشر")).setView(box)
            .setNegativeButton(t("Cancel","إلغاء"),null).setPositiveButton(t("Save","حفظ")) { _,_ ->
                m.name=name.text.toString().ifBlank { "Metric" }
                if(!m.automatic) m.value=value.text.toString().toIntOrNull()?.coerceIn(0,100)?:m.value
                if(fresh) items.add(m)
                save()
            }.show()
    }
    private fun save() { MetricStore.save(this,items); draw() }
    private fun showOverlay() {
        if(!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName")))
            Toast.makeText(this,t("Allow display over other apps, then tap Show again","اسمح بالظهور فوق التطبيقات ثم اضغط إظهار مجددًا"),Toast.LENGTH_LONG).show()
            return
        }
        MetricStore.save(this,items)
        val i=Intent(this,OverlayService::class.java)
        if(Build.VERSION.SDK_INT>=26) startForegroundService(i) else startService(i)
    }
}