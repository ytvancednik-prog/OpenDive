package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Bundle
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.core.CoordinateMapper
import com.example.model.GestureSpeed
import com.example.model.PlannedAction
import com.example.model.PlannedActionType
import java.lang.ref.WeakReference

private const val TAG = "SkyDiveAccessibility"

class SkyDiveAccessibilityService : AccessibilityService() {

    @Volatile
    private var lastAgentGestureAtMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
        Log.d(TAG, "SkyDiveAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val now = System.currentTimeMillis()
        // Human Touch Priority: yield when user physically interacts outside agent gesture window.
        val isOwnPackage = event.packageName?.toString() == packageName
        if (!isOwnPackage &&
            (event.eventType == AccessibilityEvent.TYPE_TOUCH_INTERACTION_START ||
                event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED)
        ) {
            val msSinceAgentGesture = now - lastAgentGestureAtMs
            if (msSinceAgentGesture > 750L) {
                onHumanInteraction?.invoke()
            }
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "SkyDiveAccessibilityService interrupted")
    }

    override fun onDestroy() {
        instanceRef = null
        super.onDestroy()
    }

    fun executeAction(
        action: PlannedAction,
        speed: GestureSpeed,
        onComplete: (Boolean, String) -> Unit,
    ) {
        val (widthPx, heightPx) = screenSizePx()
        val start = CoordinateMapper.toPixels(action.x, action.y, widthPx, heightPx)
        val end = CoordinateMapper.toPixels(action.x2, action.y2, widthPx, heightPx)

        lastAgentGestureAtMs = System.currentTimeMillis()

        when (action.type) {
            PlannedActionType.TAP -> dispatchPath(
                path = Path().apply { moveTo(start.x, start.y) },
                durationMs = 60L,
                label = "Tap (${action.x}, ${action.y})",
                onComplete = onComplete
            )

            PlannedActionType.DOUBLE_TAP -> {
                val p1 = Path().apply { moveTo(start.x, start.y) }
                val s1 = GestureDescription.StrokeDescription(p1, 0L, 45L)
                val s2 = GestureDescription.StrokeDescription(p1, 110L, 45L)
                val gesture = GestureDescription.Builder()
                    .addStroke(s1)
                    .addStroke(s2)
                    .build()
                dispatch(gesture, "Double Tap", onComplete)
            }

            PlannedActionType.LONG_PRESS -> dispatchPath(
                path = Path().apply { moveTo(start.x, start.y) },
                durationMs = 650L,
                label = "Long Press",
                onComplete = onComplete
            )

            PlannedActionType.SWIPE -> dispatchPath(
                path = Path().apply {
                    moveTo(start.x, start.y)
                    lineTo(end.x, end.y)
                },
                durationMs = speed.durationMs,
                label = "Swipe",
                onComplete = onComplete
            )

            PlannedActionType.SCROLL_DOWN -> dispatchPath(
                path = Path().apply {
                    moveTo(widthPx * 0.5f, heightPx * 0.72f)
                    lineTo(widthPx * 0.5f, heightPx * 0.28f)
                },
                durationMs = speed.durationMs,
                label = "Scroll Down",
                onComplete = onComplete
            )

            PlannedActionType.SCROLL_UP -> dispatchPath(
                path = Path().apply {
                    moveTo(widthPx * 0.5f, heightPx * 0.28f)
                    lineTo(widthPx * 0.5f, heightPx * 0.72f)
                },
                durationMs = speed.durationMs,
                label = "Scroll Up",
                onComplete = onComplete
            )

            PlannedActionType.TYPE_TEXT -> {
                val root = rootInActiveWindow
                val target = root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                if (target != null && target.isEditable) {
                    val args = Bundle().apply {
                        putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, action.text)
                    }
                    val ok = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                    onComplete(ok, if (ok) "Typed \"${action.text.take(24)}\"" else "Field rejected text input")
                } else {
                    onComplete(false, "No editable input field focused")
                }
            }

            PlannedActionType.BACK -> onComplete(performGlobalAction(GLOBAL_ACTION_BACK), "Back")
            PlannedActionType.HOME -> onComplete(performGlobalAction(GLOBAL_ACTION_HOME), "Home")
            PlannedActionType.RECENTS -> onComplete(performGlobalAction(GLOBAL_ACTION_RECENTS), "Recents")
            PlannedActionType.WAIT, PlannedActionType.NONE -> onComplete(true, "Waiting")
        }
    }

    private fun dispatchPath(
        path: Path,
        durationMs: Long,
        label: String,
        onComplete: (Boolean, String) -> Unit,
    ) {
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs.coerceAtLeast(30L)))
            .build()
        dispatch(gesture, label, onComplete)
    }

    private fun dispatch(
        gesture: GestureDescription,
        label: String,
        onComplete: (Boolean, String) -> Unit,
    ) {
        val dispatched = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                lastAgentGestureAtMs = System.currentTimeMillis()
                onComplete(true, label)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                onComplete(false, "$label cancelled")
            }
        }, null)
        if (!dispatched) {
            onComplete(false, "Could not dispatch $label")
        }
    }

    private fun screenSizePx(): Pair<Int, Int> {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(dm)
        return dm.widthPixels.coerceAtLeast(1) to dm.heightPixels.coerceAtLeast(1)
    }

    companion object {
        private var instanceRef: WeakReference<SkyDiveAccessibilityService>? = null
        var onHumanInteraction: (() -> Unit)? = null

        val instance: SkyDiveAccessibilityService?
            get() = instanceRef?.get()

        val isConnected: Boolean
            get() = instanceRef?.get() != null
    }
}
