package com.tobot.x.ui

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import com.tobot.x.R

/**
 * Ana ekran düzeni: kullanıcının verdiği arayüz görselindeki yerleşim, oranlarla. Kask ortada; dört simge köşelerde:
 * sol üst sohbetler, sağ üst ayarlar, sol alt klavye (yazılı iletişim), sağ alt mikrofon (sesli iletişim, şimdilik pasif).
 */
class HomeLayout(context: Context) : ViewGroup(context) {
    val helmet = HelmetView(context)
    val menu = icon(R.drawable.ic_home_menu, "Sohbetler")
    val gear = icon(R.drawable.ic_home_gear, "Ayarlar")
    val keyboard = icon(R.drawable.ic_home_keyboard, "Yazarak konuş")
    val mic = icon(R.drawable.ic_home_mic, "Sesli konuşma (yakında)")
    val hint = TextView(context)

    private class Spot(val view: View, val fx: Float, val fy: Float)

    private val spots: List<Spot>

    init {
        hint.setTextColor(context.getColor(R.color.muted))
        hint.textSize = 14f
        hint.gravity = android.view.Gravity.CENTER
        hint.visibility = View.GONE
        addView(helmet)
        addView(hint)
        spots = listOf(Spot(menu, 0.1052f, 0.0666f), Spot(gear, 0.8942f, 0.0670f), Spot(keyboard, 0.1078f, 0.9401f), Spot(mic, 0.8942f, 0.9405f))
        spots.forEach { addView(it.view) }
    }

    private fun icon(res: Int, description: String): ImageView {
        val view = ImageView(context)
        view.setImageResource(res)
        view.setBackgroundResource(R.drawable.bg_icon)
        view.contentDescription = description
        return view
    }

    private fun exact(size: Int) = View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY)

    private fun contentWidth(w: Int) = w - paddingLeft - paddingRight

    private fun helmetHeight(cw: Int) = (cw * HELMET_ASPECT).toInt()

    private fun iconBox(cw: Int): Int {
        val icon = ICON_SOURCE * cw / SCREEN_SOURCE_WIDTH
        return maxOf(context.dp(56), (icon * 1.7f).toInt())
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = View.MeasureSpec.getSize(widthMeasureSpec)
        val h = View.MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)
        val cw = contentWidth(w)
        helmet.measure(exact(cw), exact(helmetHeight(cw)))
        val box = iconBox(cw)
        val icon = (ICON_SOURCE * cw / SCREEN_SOURCE_WIDTH).toInt()
        val pad = ((box - icon) / 2).coerceAtLeast(0)
        for (spot in spots) {
            spot.view.setPadding(pad, pad, pad, pad)
            spot.view.measure(exact(box), exact(box))
        }
        hint.measure(
            View.MeasureSpec.makeMeasureSpec((cw * 0.84f).toInt(), View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l
        val h = b - t
        val cw = contentWidth(w)
        val ch = h - paddingTop - paddingBottom
        val centerY = paddingTop + HELMET_CENTER_Y * ch
        val hh = helmet.measuredHeight
        val hTop = (centerY - hh / 2f).toInt()
        helmet.layout(paddingLeft, hTop, paddingLeft + cw, hTop + hh)
        for (spot in spots) {
            val v = spot.view
            val x = paddingLeft + spot.fx * cw
            val y = paddingTop + spot.fy * ch
            val left = (x - v.measuredWidth / 2f).toInt()
            val top = (y - v.measuredHeight / 2f).toInt()
            v.layout(left, top, left + v.measuredWidth, top + v.measuredHeight)
        }
        val hl = paddingLeft + (cw - hint.measuredWidth) / 2
        val ht = (paddingTop + 0.72f * ch).toInt()
        hint.layout(hl, ht, hl + hint.measuredWidth, ht + hint.measuredHeight)
    }

    companion object {
        /** Arayüz görselinin genişliği; simge ve kask ölçüleri bu görsele göredir. */
        const val SCREEN_SOURCE_WIDTH = 756f

        /** Simge görsellerinin kenarı (piksel), kaynak görsel ölçeğinde. */
        const val ICON_SOURCE = 80f

        /** Kaskın tuval yüksekliğinin genişliğine oranı (çizili genişlik %91 olacak biçimde). */
        const val HELMET_ASPECT = 1.009f

        /** Kaskın dikey merkezi, içerik yüksekliğinin oranı olarak. */
        const val HELMET_CENTER_Y = 0.4408f
    }
}
