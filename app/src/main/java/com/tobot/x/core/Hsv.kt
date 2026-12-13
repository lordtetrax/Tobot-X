package com.tobot.x.core

/** Renk hesapları: HSV <-> ARGB ve karıştırma. Android'e bağlı değildir (testlenebilir). Renkler ARGB Int'tir. */
object Hsv {
    /** [h] 0..360 derece, [s] ve [v] 0..1. Opak ARGB döner. */
    fun toArgb(h: Float, s: Float, v: Float): Int {
        val hue = ((h % 360f) + 360f) % 360f
        val sat = s.coerceIn(0f, 1f)
        val value = v.coerceIn(0f, 1f)
        val c = value * sat
        val x = c * (1f - Math.abs((hue / 60f) % 2f - 1f))
        val m = value - c
        val (r, g, b) = when {
            hue < 60f -> Triple(c, x, 0f)
            hue < 120f -> Triple(x, c, 0f)
            hue < 180f -> Triple(0f, c, x)
            hue < 240f -> Triple(0f, x, c)
            hue < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return pack(255, to255(r + m), to255(g + m), to255(b + m))
    }

    private fun to255(f: Float): Int = Math.round(f * 255f).coerceIn(0, 255)

    private fun pack(a: Int, r: Int, g: Int, b: Int): Int = (a shl 24) or (r shl 16) or (g shl 8) or b

    fun red(argb: Int): Int = (argb shr 16) and 0xFF
    fun green(argb: Int): Int = (argb shr 8) and 0xFF
    fun blue(argb: Int): Int = argb and 0xFF
    fun alpha(argb: Int): Int = (argb ushr 24) and 0xFF

    /** Rengin tonu: 0..360. Gri tonlarda 0. */
    fun hue(argb: Int): Float {
        val r = red(argb) / 255f
        val g = green(argb) / 255f
        val b = blue(argb) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val d = max - min
        if (d == 0f) return 0f
        val h = when (max) {
            r -> ((g - b) / d) % 6f
            g -> (b - r) / d + 2f
            else -> (r - g) / d + 4f
        } * 60f
        return if (h < 0f) h + 360f else h
    }

    fun saturation(argb: Int): Float {
        val max = maxOf(red(argb), green(argb), blue(argb)) / 255f
        val min = minOf(red(argb), green(argb), blue(argb)) / 255f
        return if (max == 0f) 0f else (max - min) / max
    }

    fun value(argb: Int): Float = maxOf(red(argb), green(argb), blue(argb)) / 255f

    /** [t]=0 -> [a], [t]=1 -> [b]. Alfa da karışır. */
    fun mix(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        fun ch(x: Int, y: Int) = Math.round(x + (y - x) * k).coerceIn(0, 255)
        return pack(
            ch(alpha(a), alpha(b)), ch(red(a), red(b)), ch(green(a), green(b)), ch(blue(a), blue(b)),
        )
    }

    private const val WHITE = -1
    private const val BLACK = 0xFF000000.toInt()

    fun lighten(argb: Int, amount: Float): Int = mix(argb, WHITE, amount).let { withAlpha(it, alpha(argb)) }

    fun darken(argb: Int, amount: Float): Int = mix(argb, BLACK, amount).let { withAlpha(it, alpha(argb)) }

    fun withAlpha(argb: Int, a: Int): Int = (argb and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)

    /** "#RRGGBB" */
    fun hex(argb: Int): String = String.format("#%02X%02X%02X", red(argb), green(argb), blue(argb))

    /** Renk seçilmiş mi? (0: seçilmedi.) */
    fun isSet(argb: Int): Boolean = argb != 0
}
