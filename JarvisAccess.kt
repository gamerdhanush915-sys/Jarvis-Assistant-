package com.jarvis.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class JarvisAccess : AccessibilityService() {
    companion object { @Volatile var inst: JarvisAccess? = null }

    private val nodes = HashMap<Int, AccessibilityNodeInfo>()

    override fun onServiceConnected() { inst = this }
    override fun onUnbind(i: Intent?): Boolean { inst = null; return super.onUnbind(i) }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    @Synchronized
    fun dump(): String {
        nodes.clear()
        val root = rootInActiveWindow ?: return "(no window readable)"
        val sb = StringBuilder("App: ${root.packageName}\n")
        var n = 0
        fun walk(x: AccessibilityNodeInfo?, d: Int) {
            if (x == null || n >= 250 || d > 30) return
            if (x.isVisibleToUser) {
                val t = x.text?.toString()?.take(80)
                val c = x.contentDescription?.toString()?.take(80)
                if (x.isClickable || x.isEditable || x.isScrollable || x.isCheckable || !t.isNullOrBlank() || !c.isNullOrBlank()) {
                    n++; nodes[n] = x
                    sb.append("[$n] ${x.className?.toString()?.substringAfterLast('.')}")
                    if (!t.isNullOrBlank()) sb.append(" \"$t\"")
                    if (!c.isNullOrBlank()) sb.append(" desc=\"$c\"")
                    if (x.isClickable) sb.append(" click")
                    if (x.isEditable) sb.append(" input")
                    if (x.isScrollable) sb.append(" scroll")
                    if (x.isChecked) sb.append(" checked")
                    sb.append('\n')
                }
            }
            for (i in 0 until x.childCount) walk(x.getChild(i), d + 1)
        }
        walk(root, 0)
        return sb.toString()
    }

    fun click(id: Int, long: Boolean = false): Boolean {
        val start = nodes[id] ?: return false
        var x: AccessibilityNodeInfo? = start
        var depth = 0
        while (x != null && depth < 6) {
            if (x.isClickable) return x.performAction(if (long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK)
            x = x.parent; depth++
        }
        val r = Rect(); start.getBoundsInScreen(r)
        return tap(r.centerX().toFloat(), r.centerY().toFloat(), if (long) 700 else 60)
    }

    fun setText(id: Int, text: String): Boolean {
        val node = nodes[id] ?: findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val b = Bundle()
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)
    }

    fun enter(): Boolean {
        val node = findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        return if (Build.VERSION.SDK_INT >= 30)
            node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id) else false
    }

    fun tap(x: Float, y: Float, dur: Long = 60): Boolean {
        val p = Path().apply { moveTo(x, y) }
        return dispatchGesture(GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p, 0, dur)).build(), null, null)
    }

    fun scroll(dir: String): Boolean {
        val m = resources.displayMetrics
        val w = m.widthPixels.toFloat(); val h = m.heightPixels.toFloat()
        val p = Path()
        when (dir) {   // "down" = reveal content further down = finger moves up
            "down" -> { p.moveTo(w / 2, h * 0.7f); p.lineTo(w / 2, h * 0.3f) }
            "up" -> { p.moveTo(w / 2, h * 0.3f); p.lineTo(w / 2, h * 0.7f) }
            "right" -> { p.moveTo(w * 0.8f, h / 2); p.lineTo(w * 0.2f, h / 2) }
            else -> { p.moveTo(w * 0.2f, h / 2); p.lineTo(w * 0.8f, h / 2) }
        }
        return dispatchGesture(GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p, 0, 350)).build(), null, null)
    }

    fun global(name: String): Boolean = performGlobalAction(when (name) {
        "back" -> GLOBAL_ACTION_BACK
        "home" -> GLOBAL_ACTION_HOME
        "recents" -> GLOBAL_ACTION_RECENTS
        "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
        "quick_settings" -> GLOBAL_ACTION_QUICK_SETTINGS
        "screenshot" -> GLOBAL_ACTION_TAKE_SCREENSHOT
        "lock" -> GLOBAL_ACTION_LOCK_SCREEN
        else -> return false
    })
}
