package dev.ammarkhan.saathi

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlin.math.abs

class SaathiService : AccessibilityService() {
    companion object {
        @JvmStatic
        var inst: SaathiService? = null
    }

    private val nodes = ArrayList<AccessibilityNodeInfo>()
    private var orb: OrbView? = null
    private var wm: WindowManager? = null
    private val hook: (Int, String, String) -> Unit = { m, _, _ -> orb?.mode = m }

    override fun onServiceConnected() {
        super.onServiceConnected()
        inst = this
        Brain.init(this)
        addOverlay()
        Brain.hooks.add(hook)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        inst = null
        Brain.hooks.remove(hook)
        try { wm?.removeView(orb) } catch (e: Exception) {}
        super.onDestroy()
    }

    private fun addOverlay() {
        val w = getSystemService(WINDOW_SERVICE) as WindowManager
        wm = w
        val v = OrbView(this)
        orb = v
        val size = (90 * resources.displayMetrics.density).toInt()
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = 20
        lp.y = 400
        var sx = 0f
        var sy = 0f
        var ox = 0
        var oy = 0
        var moved = false
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    sx = e.rawX; sy = e.rawY; ox = lp.x; oy = lp.y; moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - sx
                    val dy = e.rawY - sy
                    if (abs(dx) > 12 || abs(dy) > 12) moved = true
                    if (moved) {
                        lp.x = ox + dx.toInt()
                        lp.y = oy + dy.toInt()
                        w.updateViewLayout(v, lp)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) Brain.toggle()
                }
            }
            true
        }
        w.addView(v, lp)
    }

    fun shot(done: (String?) -> Unit) {
        if (Build.VERSION.SDK_INT < 30) { done(null); return }
        try {
            takeScreenshot(android.view.Display.DEFAULT_DISPLAY, mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(r: AccessibilityService.ScreenshotResult) {
                        Thread {
                            var res: String? = null
                            try {
                                val hw = android.graphics.Bitmap.wrapHardwareBuffer(r.hardwareBuffer, r.colorSpace)
                                val sw = hw?.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                                r.hardwareBuffer.close()
                                if (sw != null) {
                                    val sc = 1280f / maxOf(sw.width, sw.height)
                                    val bmp = if (sc < 1f) android.graphics.Bitmap.createScaledBitmap(sw, (sw.width * sc).toInt(), (sw.height * sc).toInt(), true) else sw
                                    val bo = java.io.ByteArrayOutputStream()
                                    bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, bo)
                                    res = android.util.Base64.encodeToString(bo.toByteArray(), android.util.Base64.NO_WRAP)
                                }
                            } catch (e: Exception) {
                            }
                            done(res)
                        }.start()
                    }

                    override fun onFailure(code: Int) { done(null) }
                })
        } catch (e: Exception) {
            done(null)
        }
    }

    fun readScreen(): String {
        val root = rootInActiveWindow ?: return "स्क्रीन पढ़ नहीं पाया"
        nodes.clear()
        val sb = StringBuilder("ऐप: " + root.packageName + "\nनंबर | प्रकार | लिखा हुआ | विवरण | स्थिति\n")
        walk(root, sb)
        return sb.toString().take(7000)
    }

    private fun walk(n: AccessibilityNodeInfo?, sb: StringBuilder) {
        if (n == null || nodes.size >= 120) return
        if (n.isVisibleToUser) {
            val t = n.text?.toString()?.take(80) ?: ""
            val d = n.contentDescription?.toString()?.take(80) ?: ""
            val flags = (if (n.isClickable) "टैप-योग्य " else "") +
                (if (n.isEditable) "लिखने-योग्य " else "") +
                (if (n.isScrollable) "स्क्रॉल " else "")
            if (t.isNotBlank() || d.isNotBlank() || flags.isNotEmpty()) {
                val cls = (n.className?.toString() ?: "").substringAfterLast('.')
                sb.append(nodes.size).append(" | ").append(cls).append(" | ").append(t)
                    .append(" | ").append(d).append(" | ").append(flags).append("\n")
                nodes.add(n)
            }
        }
        for (i in 0 until n.childCount) walk(n.getChild(i), sb)
    }

    fun tap(i: Int): String {
        val n = nodes.getOrNull(i) ?: return "ऐसा नंबर नहीं है, पहले read_screen करो"
        var c: AccessibilityNodeInfo? = n
        while (c != null && !c.isClickable) c = c.parent
        if (c != null && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return "टैप हो गया"
        val r = Rect()
        n.getBoundsInScreen(r)
        return gestureTap(r.centerX().toFloat(), r.centerY().toFloat())
    }

    private fun gestureTap(x: Float, y: Float): String {
        val p = Path()
        p.moveTo(x, y)
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p, 0, 60)).build()
        return if (dispatchGesture(g, null, null)) "टैप किया" else "टैप नहीं हुआ"
    }

    fun tapText(txt: String): String {
        val root = rootInActiveWindow ?: return "स्क्रीन नहीं मिली"
        val q = txt.trim().lowercase()
        var best: AccessibilityNodeInfo? = null
        fun find(n: AccessibilityNodeInfo?) {
            if (n == null || best != null) return
            val a = n.text?.toString()?.lowercase() ?: ""
            val d = n.contentDescription?.toString()?.lowercase() ?: ""
            if (n.isVisibleToUser && (a == q || d == q || (q.length > 2 && (a.contains(q) || d.contains(q))))) {
                best = n
                return
            }
            for (i in 0 until n.childCount) find(n.getChild(i))
        }
        find(root)
        val n = best ?: return "इस नाम की चीज़ नहीं मिली: " + txt + ", read_screen करके देखो"
        var c: AccessibilityNodeInfo? = n
        while (c != null && !c.isClickable) c = c.parent
        if (c != null && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return "टैप हो गया"
        val r = Rect()
        n.getBoundsInScreen(r)
        return gestureTap(r.centerX().toFloat(), r.centerY().toFloat())
    }

    fun typeText(text: String): String {
        val root = rootInActiveWindow ?: return "स्क्रीन नहीं मिली"
        var f = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (f == null || !f.isEditable) f = firstEditable(root)
        if (f == null) return "लिखने की जगह नहीं मिली, पहले उस पर tap करो"
        val b = Bundle()
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        return if (f.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)) "लिख दिया" else "लिख नहीं पाया"
    }

    private fun firstEditable(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (n == null) return null
        if (n.isEditable && n.isVisibleToUser) return n
        for (i in 0 until n.childCount) {
            val r = firstEditable(n.getChild(i))
            if (r != null) return r
        }
        return null
    }

    private fun firstScrollable(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (n == null) return null
        if (n.isScrollable && n.isVisibleToUser) return n
        for (i in 0 until n.childCount) {
            val r = firstScrollable(n.getChild(i))
            if (r != null) return r
        }
        return null
    }

    fun scroll(down: Boolean): String {
        val root = rootInActiveWindow ?: return "स्क्रीन नहीं मिली"
        val s = firstScrollable(root) ?: return "स्क्रॉल होने वाली चीज़ नहीं मिली"
        val act = if (down) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        return if (s.performAction(act)) "स्क्रॉल हो गया" else "स्क्रॉल नहीं हुआ"
    }

    fun press(b: String): String {
        return when (b) {
            "back" -> { performGlobalAction(GLOBAL_ACTION_BACK); "पीछे गया" }
            "home" -> { performGlobalAction(GLOBAL_ACTION_HOME); "होम पर आया" }
            "recents" -> { performGlobalAction(GLOBAL_ACTION_RECENTS); "रीसेंट खुला" }
            "enter" -> enter()
            else -> "ये बटन नहीं आता"
        }
    }

    private fun enter(): String {
        val root = rootInActiveWindow ?: return "स्क्रीन नहीं मिली"
        val f = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return "फोकस वाली जगह नहीं मिली"
        if (Build.VERSION.SDK_INT >= 30) {
            val ok = f.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
            return if (ok) "एंटर हो गया" else "एंटर नहीं हुआ, Send बटन ढूँढकर tap करो"
        }
        return "इस फ़ोन पर एंटर नहीं हो सकता, Send बटन ढूँढकर tap करो"
    }
}
