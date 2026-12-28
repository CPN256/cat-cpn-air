package com.catcpn.air

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import kotlin.math.cos
import kotlin.math.sin

class AirSpaceActivity : Activity() {
    private lateinit var scene: AirSpaceView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
        scene = AirSpaceView(this)
        val root = FrameLayout(this)
        root.addView(scene, FrameLayout.LayoutParams(-1, -1))
        val exit = TextView(this).apply {
            text = "‹  CAT CPN AIR"
            textSize = 15f
            setTextColor(0xFFE8FFF3.toInt())
            setPadding(22, 18, 22, 18)
            setOnClickListener { finish() }
        }
        root.addView(exit, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START))
        setContentView(root)
        active = scene
    }
    override fun onDestroy() { if (active === scene) active = null; super.onDestroy() }

    companion object {
        @Volatile private var active: AirSpaceView? = null
        fun updateHand(x: Float, y: Float, pinching: Boolean) { active?.post { active?.setHand(x, y, pinching) } }
        fun selectAt(x: Float, y: Float) { active?.post { active?.selectAt(x, y) } }
    }
}

private class AirSpaceView(context: android.content.Context) : View(context) {
    private val p = Paint( Paint.ANTI_ALIAS_FLAG )
    private var handX = 0.5f
    private var handY = 0.5f
    private var handVisible = false
    private var handPinching = false
    private var selected = 0
    private var dragX = -1f
    private var dragY = -1f
    private var objectX = 0.72f
    private var objectY = 0.48f
    private var rotation = 0f
    private var panel = "HOME"
    private val density = resources.displayMetrics.density

    fun setHand(x: Float, y: Float, pinching: Boolean) {
        handX = x.coerceIn(0f,1f); handY = y.coerceIn(0f,1f)
        handVisible = true
        if (pinching && !handPinching) selectAt(handX, handY)
        handPinching = pinching
        invalidate()
    }
    fun selectAt(x: Float, y: Float) {
        val px = x * width; val py = y * height
        if (py > height * .23f && py < height * .48f && px < width * .64f) {
            panel = when { py < height * .34f -> "APPS"; else -> "WIDGETS" }
        } else if (px > width * .52f && py > height * .27f && py < height * .76f) {
            selected = (selected + 1) % 3
        } else if (py > height * .78f) {
            panel = when { px < width*.34f -> "HOME"; px < width*.67f -> "OBJECTS"; else -> "TOOLS" }
        }
        invalidate()
    }
    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val w = width.toFloat(); val h = height.toFloat()
        c.drawColor(0xFF06120F.toInt())
        p.style = Paint.Style.STROKE; p.strokeWidth = 1f; p.color = 0x223FE0A0
        val step = 34f*density
        var x = 0f
        while (x < w) { c.drawLine(x,0f,x,h,p); x += step }
        var y = 0f
        while (y < h) { c.drawLine(0f,y,w,y,p); y += step }
        p.style = Paint.Style.FILL
        p.color = 0xFF6BF0B0.toInt(); p.textSize = 24f*density; p.typeface = android.graphics.Typeface.create("sans-serif-medium",0)
        c.drawText("CAT CPN AIR", 22f*density, 82f*density, p)
        p.color = 0xFF9CCDB5.toInt(); p.textSize = 11f*density
        c.drawText("AIR SPACE  /  INTERACTIVE DESKTOP",22f*density,105f*density,p)
        drawPanel(c, 18f*density, 132f*density, w*.62f, h*.24f, "CONTROL CENTRE", "Hand cursor  •  Air select  •  Widgets")
        drawPanel(c, 18f*density, h*.43f, w*.57f, h*.19f, panel, when(panel) {
            "APPS" -> "Phone   Camera   CAT   Settings"
            "WIDGETS" -> "Clock   Battery   Quick controls"
            "OBJECTS" -> "Select the floating object to rotate it"
            "TOOLS" -> "Move your hand and pinch to select"
            else -> "Tap a dock icon or use a hand pinch"
        })
        drawFloatingObject(c, w, h)
        drawDock(c,w,h)
        if (handVisible) {
            p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f*density
            p.color = if(handPinching) 0xFFFFD166.toInt() else 0xFF6BF0B0.toInt()
            c.drawCircle(handX*w,handY*h,15f*density,p)
            p.style = Paint.Style.FILL
        }
        rotation += .018f
        postInvalidateDelayed(33)
    }
    private fun drawPanel(c: Canvas, l: Float, t: Float, r: Float, b: Float, title: String, body: String) {
        p.style = Paint.Style.FILL; p.color = 0xDD102A20.toInt()
        c.drawRoundRect(RectF(l,t,r,b),18f*density,18f*density,p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.2f*density; p.color = 0xFF43C98B.toInt()
        c.drawRoundRect(RectF(l,t,r,b),18f*density,18f*density,p)
        p.style = Paint.Style.FILL; p.color = 0xFF77F2B5.toInt(); p.textSize = 12f*density
        c.drawText(title,l+14f*density,t+25f*density,p)
        p.color = 0xFFE4F8ED.toInt(); p.textSize = 10f*density
        c.drawText(body,l+14f*density,t+49f*density,p)
    }
    private fun drawFloatingObject(c: Canvas,w:Float,h:Float) {
        val cx = objectX*w; val cy = objectY*h
        val size = 48f*density
        val points = arrayOf(
            floatArrayOf(-1f,-1f,-1f),floatArrayOf(1f,-1f,-1f),floatArrayOf(1f,1f,-1f),floatArrayOf(-1f,1f,-1f),
            floatArrayOf(-1f,-1f,1f),floatArrayOf(1f,-1f,1f),floatArrayOf(1f,1f,1f),floatArrayOf(-1f,1f,1f)
        )
        val projected = points.map { v ->
            val rx = v[0]*cos(rotation)-v[2]*sin(rotation)
            val rz = v[0]*sin(rotation)+v[2]*cos(rotation)
            Pair(cx+(rx*size),cy+(v[1]*size+rz*size*.35f))
        }
        val edges = arrayOf(0 to 1,1 to 2,2 to 3,3 to 0,4 to 5,5 to 6,6 to 7,7 to 4,0 to 4,1 to 5,2 to 6,3 to 7)
        p.style = Paint.Style.STROKE; p.strokeWidth = 2.4f*density; p.color = if(selected==0) 0xFF73F5B7.toInt() else 0xFFFFD166.toInt()
        edges.forEach { (a,b) -> c.drawLine(projected[a].first,projected[a].second,projected[b].first,projected[b].second,p) }
        p.style = Paint.Style.FILL; p.color = 0xFFDAFFF0.toInt(); p.textSize = 10f*density
        c.drawText("3D OBJECT",cx-31f*density,cy+size*1.65f,p)
    }
    private fun drawDock(c:Canvas,w:Float,h:Float) {
        val top = h*.82f
        p.style = Paint.Style.FILL; p.color = 0xEE10291F.toInt()
        c.drawRoundRect(RectF(14f*density,top,w-14f*density,h-22f*density),22f*density,22f*density,p)
        val labels = listOf("HOME","OBJECTS","TOOLS")
        val symbols = listOf("⌂","◇","⚙")
        for(i in labels.indices) {
            val cx = w*(.19f+i*.31f)
            p.color = if(panel==labels[i]) 0xFF72F2B5.toInt() else 0xFFE4F8ED.toInt()
            p.textSize = 25f*density; c.drawText(symbols[i],cx-9f*density,top+34f*density,p)
            p.textSize = 9f*density; c.drawText(labels[i],cx-19f*density,top+54f*density,p)
        }
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when(e.action) {
            MotionEvent.ACTION_DOWN -> { dragX=e.x; dragY=e.y; return true }
            MotionEvent.ACTION_MOVE -> {
                if (dragX>=0 && e.x>width*.52f && e.y<height*.78f && e.y>height*.25f) {
                    objectX=(e.x/width).coerceIn(.58f,.9f); objectY=(e.y/height).coerceIn(.3f,.72f); invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> { selectAt(e.x/width,e.y/height); dragX=-1f; dragY=-1f; return true }
        }
        return true
    }
}
