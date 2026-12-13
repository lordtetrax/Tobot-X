package com.tobot.x.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.View
import com.tobot.x.R
import com.tobot.x.core.Core
import com.tobot.x.core.Hsv

/**
 * Zihin Çekirdeği küresi: kullanıcının çizdiği siyah-beyaz küre (şeffaf, [R.drawable.mind_core]) ve içinde
 * seçilen renkte ışıma. Renk camın içindeki bir parıltı gibi görünür; çizgiler rengi değiştirmez.
 */
class CoreView(context: Context) : View(context) {
    /** Işıma rengi (ARGB). */
    var color: Int = Core.DEFAULT_COLOR
        set(value) {
            field = value
            glowShader = null
            invalidate()
        }

    /** true: çekirdek yavaşça nefes alır gibi parlar. */
    var breathing: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    private val ink: Drawable? = context.getDrawable(R.drawable.mind_core)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shinePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var glowShader: Shader? = null
    private var shineShader: Shader? = null
    private var attached = false

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        invalidate()
    }

    override fun onDetachedFromWindow() {
        attached = false
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        glowShader = null
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val size = minOf(w, h)
        val cx = w / 2f
        val cy = h / 2f
        val r = size * GLOW_RADIUS
        if (glowShader == null) {
            val light = Hsv.lighten(color, 0.55f)
            val dark = Hsv.darken(color, 0.6f)
            glowShader = RadialGradient(
                cx - r * 0.22f, cy - r * 0.28f, r * 1.3f,
                intArrayOf(light, color, dark), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
            )
            shineShader = RadialGradient(
                cx - r * 0.4f, cy - r * 0.44f, r * 0.42f,
                0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP,
            )
            glowPaint.shader = glowShader
            shinePaint.shader = shineShader
        }
        val phase = if (breathing) (0.5 + 0.5 * Math.sin(SystemClock.uptimeMillis() / 1300.0)).toFloat() else 1f
        glowPaint.alpha = (205 + 50 * phase).toInt()
        canvas.drawCircle(cx, cy, r, glowPaint)
        canvas.drawCircle(cx, cy, r, shinePaint)
        val drawable = ink
        if (drawable != null) {
            drawable.setBounds((cx - size / 2f).toInt(), (cy - size / 2f).toInt(), (cx + size / 2f).toInt(), (cy + size / 2f).toInt())
            drawable.draw(canvas)
        }
        if (breathing && attached) postInvalidateDelayed(50)
    }

    companion object {
        /** Işımanın yarıçapı, görselin kenar uzunluğuna oranı (halkanın iç kenarı). */
        const val GLOW_RADIUS = 0.3555f
    }
}
