package com.catcpn.air

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.view.WindowManager

class AirCursorOverlay(context: Context) : View(context) {
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        color = 0xFF69F0AE.toInt()
    }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFF69F0AE.toInt()
    }
    private val pulsePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = 0xFFFFD166.toInt()
    }

    private var cursorX = 160f
    private var cursorY = 240f
    private var pinch = false

    fun moveTo(normalizedX: Float, normalizedY: Float, isPinching: Boolean) {
        cursorX = normalizedized(normalizedX) * width.coerceAtLeast(1)
        cursorY = normalizedized(normalizedY) * height.coerceAtLeast(1)
        pinch = isPinching
        postInvalidateOnAnimation()
    }

    private fun normalizedized(value: Float) = value.coerceIn(0f, 1f)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val radius = if (pinch) 34f else 25f
        canvas.drawCircle(cursorX, cursorY, radius, ringPaint)
        canvas.drawCircle(cursorX, cursorY, 5f, corePaint)
        if (pinch) canvas.drawCircle(cursorX, cursorY, 46f, pulsePaint)
    }

    companion object {
        fun layoutParams(): WindowManager.LayoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            android.graphics.PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
    }
}
