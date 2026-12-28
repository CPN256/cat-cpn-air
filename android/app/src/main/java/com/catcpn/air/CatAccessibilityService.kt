package com.catcpn.air

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.util.DisplayMetrics
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.os.Bundle

/**
 * Optional, user-enabled screen control.
 * Does not collect or log screen text. Only performs explicit commands on request.
 */
class CatAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally do not inspect or store window content or event text.
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun runCommand(command: String, text: String = ""): Boolean {
        return when (command) {
            "home" -> performGlobalAction(GLOBAL_ACTION_HOME)
            "back" -> performGlobalAction(GLOBAL_ACTION_BACK)
            "recents" -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            "notifications" -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            "quick_settings" -> performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
            "type" -> typeIntoFocusedField(text)
            "click_focused" -> clickFocusedNode()
            "scroll_down" -> scrollFocusedNode(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
            "scroll_up" -> scrollFocusedNode(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
            else -> false
        }
    }

    private fun tapAtNormalized(normalizedX: Float, normalizedY: Float): Boolean {
        val manager = getSystemService(WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        manager.defaultDisplay.getRealMetrics(metrics)
        if (metrics.widthPixels <= 0 || metrics.heightPixels <= 0) return false

        val x = normalizedX.coerceIn(0f, 1f) * (metrics.widthPixels - 1)
        val y = normalizedY.coerceIn(0f, 1f) * (metrics.heightPixels - 1)
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 65)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    private fun swipeAtNormalized(startX: Float, startY: Float, endX: Float, endY: Float): Boolean {
        val manager = getSystemService(WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        manager.defaultDisplay.getRealMetrics(metrics)
        if (metrics.widthPixels <= 0 || metrics.heightPixels <= 0) return false

        fun screenX(value: Float) = value.coerceIn(0f, 1f) * (metrics.widthPixels - 1)
        fun screenY(value: Float) = value.coerceIn(0f, 1f) * (metrics.heightPixels - 1)
        val path = Path().apply {
            moveTo(screenX(startX), screenY(startY))
            lineTo(screenX(endX), screenY(endY))
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, 260)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    private fun typeIntoFocusedField(value: String): Boolean {
        if (value.isBlank()) return false
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        if (!focused.isEditable) return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        }
        return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun clickFocusedNode(): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
            ?: root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: return false
        return focused.isClickable && focused.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    private fun scrollFocusedNode(action: Int): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
            ?: root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: root
        return focused.performAction(action)
    }

    companion object {
        @Volatile private var instance: CatAccessibilityService? = null

        fun execute(command: String, text: String = ""): Boolean =
            instance?.runCommand(command, text) ?: false

        fun tapAtNormalized(x: Float, y: Float): Boolean =
            instance?.tapAtNormalized(x, y) ?: false

        fun swipeAtNormalized(startX: Float, startY: Float, endX: Float, endY: Float): Boolean =
            instance?.swipeAtNormalized(startX, startY, endX, endY) ?: false

        fun isEnabled(): Boolean = instance != null
    }
}
