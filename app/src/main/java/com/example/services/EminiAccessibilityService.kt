package com.example.services

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Real cross-app control layer built on AccessibilityService + dispatchGesture
 * (replacing UI Automator, which cannot run inside production user apps).
 */
class EminiAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: EminiAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Events are observed lazily on user command to minimize overhead and preserve privacy.
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        if (instance === this) {
            instance = null
            _isConnected.value = false
        }
        super.onDestroy()
    }

    fun performScroll(direction: String): Boolean {
        val (w, h) = currentWindowBounds()
        val cx = w * 0.5f
        val cy = h * 0.52f
        val path = Path()
        when (direction.uppercase()) {
            "UP" -> {
                path.moveTo(cx, h * 0.28f)
                path.lineTo(cx, h * 0.78f)
            }
            "LEFT" -> {
                path.moveTo(w * 0.82f, cy)
                path.lineTo(w * 0.18f, cy)
            }
            "RIGHT" -> {
                path.moveTo(w * 0.18f, cy)
                path.lineTo(w * 0.82f, cy)
            }
            else -> { // DOWN (next Reel / Short / feed)
                path.moveTo(cx, h * 0.78f)
                path.lineTo(cx, h * 0.28f)
            }
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 280L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun clickNodeByText(targetText: String): Boolean {
        if (targetText.isBlank()) return false
        val root = rootInActiveWindow ?: return false
        val matches = root.findAccessibilityNodeInfosByText(targetText) ?: return false
        for (node in matches) {
            var current: AccessibilityNodeInfo? = node
            while (current != null) {
                if (current.isClickable && current.isEnabled) {
                    if (current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                }
                current = current.parent
            }
            // Fallback: tap verified center bounds
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (!rect.isEmpty) {
                val tap = Path().apply { moveTo(rect.exactCenterX(), rect.exactCenterY()) }
                val stroke = GestureDescription.StrokeDescription(tap, 0L, 60L)
                return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
            }
        }
        return false
    }

    private fun currentWindowBounds(): Pair<Float, Float> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val wm = getSystemService(WindowManager::class.java)
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width().toFloat() to bounds.height().toFloat()
        } else {
            val dm = resources.displayMetrics
            dm.widthPixels.toFloat() to dm.heightPixels.toFloat()
        }
    }
}
