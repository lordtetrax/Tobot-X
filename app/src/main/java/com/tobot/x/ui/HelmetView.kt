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

/**
 * X'in kask simgesi: beyaz çizgiler siyah zeminde. Rengi hiçbir zaman değişmez. X konuşurken (cevap akarken)
 * hafifçe nefes alır, gözleri ve çevresi yumuşakça parlar; boştayken sabit durur.
 */
class HelmetView(context: Context) : View(context) {
    enum class Mode { IDLE, THINKING, SPEAKING }

    var mode: Mode = Mode.IDLE
        set(value) {
            field = value
            invalidate()
        }

    /** Görselin çizili kısmının görünüm genişliğine oranı. */
    var fill: Float = CONTENT_FRACTION

    private val body: Drawable? = context.getDrawable(R.drawable.helmet)
    private val halo: Drawable? = context.getDrawable(R.drawable.helmet_glow)
    private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var eyeShader: Shader? = null
    private var eyeShaderRadius = 0f
    private var kick = 0f
    private var attached = false

    /** Her yeni cevap parçasında çağrılır: parıltı kısa bir an artar (konuşma ritmi). */
    fun pulse() {
        kick = 1f
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        invalidate()
    }

    override fun onDetachedFromWindow() {
        attached = false
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val scale = fill * w / CONTENT_WIDTH
        val drawW = CANVAS_WIDTH * scale
        val drawH = CANVAS_HEIGHT * scale
        val left = (w - drawW) / 2f
        val top = (h - drawH) / 2f
        val seconds = SystemClock.uptimeMillis() / 1000.0

        val level = when (mode) {
            Mode.IDLE -> 0f
            Mode.THINKING -> (0.30 + 0.22 * Math.sin(seconds * 2.0 * Math.PI / 1.8)).toFloat()
            Mode.SPEAKING -> (0.42 + 0.14 * Math.sin(seconds * 2.0 * Math.PI / 0.75) + 0.30 * kick).toFloat()
        }.coerceIn(0f, 1f)
        kick *= 0.9f
        if (kick < 0.01f) kick = 0f

        val bounds = intArrayOf(left.toInt(), top.toInt(), (left + drawW).toInt(), (top + drawH).toInt())
        canvas.save()
        val breathe = 1f + 0.010f * level
        canvas.scale(breathe, breathe, w / 2f, h / 2f)

        val haloDrawable = halo
        if (haloDrawable != null && level > 0f) {
            haloDrawable.setBounds(bounds[0], bounds[1], bounds[2], bounds[3])
            haloDrawable.alpha = (level * 255f * 0.85f).toInt()
            haloDrawable.draw(canvas)
        }
        val bodyDrawable = body
        if (bodyDrawable != null) {
            bodyDrawable.setBounds(bounds[0], bounds[1], bounds[2], bounds[3])
            bodyDrawable.alpha = 255
            bodyDrawable.draw(canvas)
        }
        if (level > 0f) {
            val radius = EYE_RADIUS * drawW
            if (eyeShader == null || eyeShaderRadius != radius) {
                eyeShader = RadialGradient(0f, 0f, radius, 0xFFFFFFFF.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP)
                eyeShaderRadius = radius
            }
            eyePaint.shader = eyeShader
            eyePaint.alpha = (level * 235f).toInt()
            for (eye in EYES) {
                canvas.save()
                canvas.translate(left + eye[0] * drawW, top + eye[1] * drawH)
                canvas.drawCircle(0f, 0f, radius, eyePaint)
                canvas.restore()
            }
        }
        canvas.restore()
        if (attached && (mode != Mode.IDLE || kick > 0f)) postInvalidateOnAnimation()
    }

    companion object {
        /** helmet.png: tuval ve çizili kısmın piksel ölçüleri. */
        const val CANVAS_WIDTH = 802f
        const val CANVAS_HEIGHT = 764f
        const val CONTENT_WIDTH = 691f

        /** Arayüz görselinde kask, ekran genişliğinin yaklaşık yüzde 91'ini kaplar. */
        const val CONTENT_FRACTION = 0.9127f

        /** Gözlerin tuvale oranla merkezleri ve yarıçapı. */
        val EYES = listOf(floatArrayOf(0.3049f, 0.1721f), floatArrayOf(0.6951f, 0.1708f))
        const val EYE_RADIUS = 0.07f
    }
}
