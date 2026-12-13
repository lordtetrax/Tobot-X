package com.tobot.x.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.view.MotionEvent
import android.view.View
import com.tobot.x.core.Core
import com.tobot.x.core.Hsv

/**
 * Serbest renk seçici: üstte ton ve doygunluk çemberi (hazır renk kutuları yok), altında parlaklık çubuğu.
 * Parmak çemberde nereye gelirse o ton seçilir; renk her harekette [onChange] ile bildirilir.
 */
class ColorPickerView(context: Context) : View(context) {
    var onChange: ((Int) -> Unit)? = null

    private var hue = 200f
    private var sat = 0.6f
    private var value = 1f

    private val wheelPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val barRect = RectF()

    private var cx = 0f
    private var cy = 0f
    private var radius = 0f
    private var barLeft = 0f
    private var barRight = 0f
    private var barTop = 0f
    private var barBottom = 0f
    private var shaders = false

    private enum class Drag { NONE, WHEEL, BAR }

    private var drag = Drag.NONE

    private val density: Float get() = resources.displayMetrics.density

    /** Seçili renk (opak ARGB). */
    val color: Int get() = Hsv.toArgb(hue, sat, value)

    fun setColor(argb: Int) {
        val c = if (Hsv.isSet(argb)) argb else Core.DEFAULT_COLOR
        hue = Hsv.hue(c)
        sat = Hsv.saturation(c)
        value = Hsv.value(c).coerceIn(MIN_VALUE, 1f)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        val pad = 14f * density
        val barH = 30f * density
        val gap = 22f * density
        val diameter = minOf(w - 2f * pad, h - barH - gap - 2f * pad).coerceAtLeast(10f)
        radius = diameter / 2f
        cx = w / 2f
        cy = pad + radius
        barLeft = cx - radius
        barRight = cx + radius
        barTop = cy + radius + gap
        barBottom = barTop + barH
        shaders = false
    }

    private fun buildShaders() {
        val hues = intArrayOf(
            Hsv.toArgb(0f, 1f, 1f), Hsv.toArgb(60f, 1f, 1f), Hsv.toArgb(120f, 1f, 1f),
            Hsv.toArgb(180f, 1f, 1f), Hsv.toArgb(240f, 1f, 1f), Hsv.toArgb(300f, 1f, 1f), Hsv.toArgb(360f, 1f, 1f),
        )
        wheelPaint.shader = SweepGradient(cx, cy, hues, null)
        whitePaint.shader = RadialGradient(cx, cy, radius, 0xFFFFFFFF.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP)
        shaders = true
    }

    override fun onDraw(canvas: Canvas) {
        if (radius <= 0f) return
        if (!shaders) buildShaders()
        canvas.drawCircle(cx, cy, radius, wheelPaint)
        canvas.drawCircle(cx, cy, radius, whitePaint)
        // Parlaklık düştükçe çember kararır.
        shadePaint.color = (((1f - value) * 255f).toInt() shl 24)
        canvas.drawCircle(cx, cy, radius, shadePaint)

        val angle = Math.toRadians(hue.toDouble())
        val mx = cx + (radius * sat * Math.cos(angle)).toFloat()
        val my = cy + (radius * sat * Math.sin(angle)).toFloat()
        drawThumb(canvas, mx, my, 12f * density)

        val full = Hsv.toArgb(hue, sat, 1f)
        val dark = Hsv.toArgb(hue, sat, MIN_VALUE)
        barPaint.shader = LinearGradient(barLeft, 0f, barRight, 0f, dark, full, Shader.TileMode.CLAMP)
        barRect.set(barLeft, barTop, barRight, barBottom)
        val corner = (barBottom - barTop) / 2f
        canvas.drawRoundRect(barRect, corner, corner, barPaint)
        val t = ((value - MIN_VALUE) / (1f - MIN_VALUE)).coerceIn(0f, 1f)
        drawThumb(canvas, barLeft + t * (barRight - barLeft), (barTop + barBottom) / 2f, 14f * density)
    }

    private fun drawThumb(canvas: Canvas, x: Float, y: Float, r: Float) {
        fillPaint.color = color
        canvas.drawCircle(x, y, r, fillPaint)
        ringPaint.style = Paint.Style.STROKE
        ringPaint.strokeWidth = 3f * density
        ringPaint.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(x, y, r, ringPaint)
        ringPaint.strokeWidth = 1f * density
        ringPaint.color = 0x66000000
        canvas.drawCircle(x, y, r + 2f * density, ringPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                val dx = x - cx
                val dy = y - cy
                val dist = Math.sqrt((dx * dx + dy * dy).toDouble()).toFloat()
                drag = when {
                    y >= barTop - 12f * density && y <= barBottom + 12f * density -> Drag.BAR
                    dist <= radius * 1.15f -> Drag.WHEEL
                    else -> Drag.NONE
                }
                if (drag == Drag.NONE) return false
                update(x, y)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (drag == Drag.NONE) return false
                update(x, y)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                drag = Drag.NONE
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun update(x: Float, y: Float) {
        if (drag == Drag.WHEEL) {
            val dx = x - cx
            val dy = y - cy
            val dist = Math.sqrt((dx * dx + dy * dy).toDouble()).toFloat()
            sat = (dist / radius).coerceIn(0f, 1f)
            if (dist > 1f) {
                var degrees = Math.toDegrees(Math.atan2(dy.toDouble(), dx.toDouble())).toFloat()
                if (degrees < 0f) degrees += 360f
                hue = degrees
            }
        } else if (drag == Drag.BAR) {
            val t = ((x - barLeft) / (barRight - barLeft)).coerceIn(0f, 1f)
            value = MIN_VALUE + t * (1f - MIN_VALUE)
        }
        invalidate()
        onChange?.invoke(color)
    }

    companion object {
        /** Parlaklığın alt sınırı: tamamen siyah bir ışıma görünmez olurdu. */
        const val MIN_VALUE = 0.2f
    }
}
