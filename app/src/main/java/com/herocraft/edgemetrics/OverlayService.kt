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
    private lateinit var wm:WindowManager
    private var panel:LinearLayout?=null
    private var collapsed=false
    private val handler=Handler(Looper.getMainLooper())
    private val ticker=object:Runnable { override fun run(){ updateAutomatic(); drawPanel(); handler.postDelayed(this,15000) } }
    override fun onBind(intent:Intent?)=null
    override fun onCreate(){ super.onCreate(); createNotification(); wm=getSystemService(WINDOW_SERVICE) as WindowManager; drawPanel(); handler.post(ticker) }
    private fun createNotification(){
        val id="edge_metrics"
        if(Build.VERSION.SDK_INT>=26) (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(NotificationChannel(id,"Edge Metrics",NotificationManager.IMPORTANCE_LOW))
        val n=if(Build.VERSION.SDK_INT>=26) Notification.Builder(this,id).setContentTitle("Edge Metrics").setContentText("Floating indicators active").setSmallIcon(android.R.drawable.ic_menu_info_details).build()
        else Notification.Builder(this).setContentTitle("Edge Metrics").setContentText("Floating indicators active").setSmallIcon(android.R.drawable.ic_menu_info_details).build()
        startForeground(1,n)
    }
    private fun updateAutomatic(){
        val data=MetricStore.load(this)
        val batteryIntent=registerReceiver(null,IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level=batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL,-1)?:-1
        val scale=batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE,100)?:100
        val battery=if(level>=0 && scale>0) (level*100f/scale).roundToInt() else 0
        val memoryInfo=ActivityManager.MemoryInfo()
        (getSystemService(ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(memoryInfo)
        val available=(memoryInfo.availMem*100f/memoryInfo.totalMem.coerceAtLeast(1L)).roundToInt().coerceIn(0,100)
        data.filter{it.automatic}.forEach{it.value=when(it.source){"battery"->battery;"memory"->available;else->it.value}}
        MetricStore.save(this,data)
    }
    private fun drawPanel(){
        panel?.let{try{wm.removeView(it)}catch(_:Exception){}}
        val data=MetricStore.load(this)
        val params=WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,
            if(Build.VERSION.SDK_INT>=26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT)
            .apply{gravity=Gravity.END or Gravity.CENTER_VERTICAL;x=8}
        val box=LinearLayout(this).apply{
            orientation=1;gravity=Gravity.CENTER;setPadding(9,10,9,10)
            background=android.graphics.drawable.GradientDrawable().apply{setColor(0xE910131B.toInt());cornerRadius=30f;setStroke(1,0xFF303A4A.toInt())}
        }
        box.addView(TextView(this).apply{text=if(collapsed) "‹" else "⋮";textSize=20f;gravity=Gravity.CENTER;setTextColor(Color.WHITE);setOnClickListener{collapsed=!collapsed;drawPanel()}})
        if(!collapsed) data.forEach{m->box.addView(MetricRingView(this,m),LinearLayout.LayoutParams(dp(68),dp(76)))}
        box.setOnTouchListener(object:View.OnTouchListener{
            var startX=0;var startY=0;var downX=0f;var downY=0f
            override fun onTouch(v:View,e:MotionEvent):Boolean{when(e.action){
                MotionEvent.ACTION_DOWN->{startX=params.x;startY=params.y;downX=e.rawX;downY=e.rawY;return true}
                MotionEvent.ACTION_MOVE->{params.x=startX+(downX-e.rawX).toInt();params.y=startY+(e.rawY-downY).toInt();try{wm.updateViewLayout(box,params)}catch(_:Exception){};return true}
            };return false}
        })
        panel=box
        try{wm.addView(box,params)}catch(_:Exception){panel=null}
    }
    private fun dp(value:Int)= (value*resources.displayMetrics.density).roundToInt()
    override fun onDestroy(){handler.removeCallbacks(ticker);panel?.let{try{wm.removeView(it)}catch(_:Exception){}};panel=null;super.onDestroy()}
}

private class MetricRingView(context:Context, private val metric:Metric):View(context) {
    private val density=resources.displayMetrics.density
    private val track=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style=android.graphics.Paint.Style.STROKE
        strokeWidth=4.5f*density
        strokeCap=android.graphics.Paint.Cap.ROUND
        color=0xFF354052.toInt()
    }
    private val progress=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style=android.graphics.Paint.Style.STROKE
        strokeWidth=4.5f*density
        strokeCap=android.graphics.Paint.Cap.ROUND
        color=metric.color
    }
    private val valuePaint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color=Color.WHITE
        textAlign=android.graphics.Paint.Align.CENTER
        textSize=13f*density
        typeface=android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.BOLD)
    }
    private val namePaint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color=0xFFB9C3D2.toInt()
        textAlign=android.graphics.Paint.Align.CENTER
        textSize=9f*density
    }
    override fun onDraw(canvas:android.graphics.Canvas) {
        super.onDraw(canvas)
        val cx=width/2f
        val cy=29f*density
        val radius=19f*density
        val bounds=android.graphics.RectF(cx-radius,cy-radius,cx+radius,cy+radius)
        canvas.drawArc(bounds,-90f,360f,false,track)
        canvas.drawArc(bounds,-90f,metric.value.coerceIn(0,100)*3.6f,false,progress)
        val baseline=cy-(valuePaint.ascent()+valuePaint.descent())/2f
        canvas.drawText("${metric.value.coerceIn(0,100)}%",cx,baseline,valuePaint)
        canvas.drawText(metric.name.take(10),cx,69f*density,namePaint)
    }
}