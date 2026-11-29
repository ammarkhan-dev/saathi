package dev.ammarkhan.saathi

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View

class OrbView(c: Context) : View(c) {
    // 0 = आराम, 1 = सुन रहा, 2 = सोच रहा, 3 = बोल रहा
    var mode = 0
        set(v) { field = v; invalidate() }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var t = 0f
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1600
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        addUpdateListener { t = it.animatedValue as Float; invalidate() }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        anim.start()
    }

    override fun onDetachedFromWindow() {
        anim.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val base = minOf(width, height) * 0.22f
        val amp = when (mode) { 1 -> 0.18f; 2 -> 0.10f; 3 -> 0.22f; else -> 0.05f }
        val r = base * (1f + amp * t)
        val col = when (mode) {
            1 -> 0xFF22D3EE.toInt()
            2 -> 0xFFF59E0B.toInt()
            3 -> 0xFFA78BFA.toInt()
            else -> 0xFF6366F1.toInt()
        }
        val glow = (col and 0x00FFFFFF) or 0x66000000
        p.shader = RadialGradient(cx, cy, r * 1.8f, intArrayOf(glow, 0x00000000), floatArrayOf(0.4f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r * 1.8f, p)
        p.shader = RadialGradient(cx - r * 0.3f, cy - r * 0.3f, r * 1.2f,
            intArrayOf(0xFFFFFFFF.toInt(), col, 0xFF0B1020.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r, p)
    }
}
