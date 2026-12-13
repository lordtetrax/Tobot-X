package com.tobot.x.ui

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import com.tobot.x.R

/** Ayar ekranlarını kodla kuran yardımcı: tek, kaydırılabilir, koyu ve yuvarlak köşeli dikey liste. */
class Page(private val activity: Activity) {
    val root = ScrollView(activity)
    private val column = LinearLayout(activity)

    init {
        root.setBackgroundColor(activity.getColor(R.color.bg))
        column.orientation = LinearLayout.VERTICAL
        column.setPadding(activity.dp(20), activity.dp(12), activity.dp(20), activity.dp(40))
        root.addView(column, ViewGroup.LayoutParams(MATCH, WRAP))
        root.applySystemInsets()
    }

    private fun params(top: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(MATCH, WRAP).also { it.topMargin = activity.dp(top) }

    fun add(view: View, top: Int = 8) {
        column.addView(view, params(top))
    }

    fun clear() = column.removeAllViews()

    /** Ortalanmış, sabit boyutlu görünüm (zihin çekirdeği küresi gibi). */
    fun addCentered(view: View, width: Int, height: Int, top: Int = 8) {
        val box = LinearLayout(activity)
        box.gravity = Gravity.CENTER_HORIZONTAL
        box.addView(view, LinearLayout.LayoutParams(width, height))
        add(box, top)
    }

    fun title(text: String): TextView = TextView(activity).apply {
        this.text = text
        setTextColor(activity.getColor(R.color.text))
        textSize = 26f
        setTypeface(typeface, Typeface.BOLD)
        add(this, 8)
    }

    /** Geri okuyla başlayan sayfa başlığı: ok ekranı kapatır. */
    fun header(text: String): TextView {
        val row = LinearLayout(activity)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        val back = ImageView(activity)
        back.setImageResource(R.drawable.ic_back)
        back.setBackgroundResource(R.drawable.bg_icon)
        back.setPadding(activity.dp(10), activity.dp(10), activity.dp(10), activity.dp(10))
        back.contentDescription = "Geri"
        back.setOnClickListener { activity.finish() }
        val backParams = LinearLayout.LayoutParams(activity.dp(44), activity.dp(44))
        backParams.marginStart = -activity.dp(10)
        row.addView(back, backParams)
        val label = TextView(activity)
        label.text = text
        label.setTextColor(activity.getColor(R.color.text))
        label.textSize = 24f
        label.setTypeface(label.typeface, Typeface.BOLD)
        val labelParams = LinearLayout.LayoutParams(0, WRAP, 1f)
        labelParams.marginStart = activity.dp(6)
        row.addView(label, labelParams)
        add(row, 4)
        return label
    }

    fun section(text: String): TextView = TextView(activity).apply {
        this.text = text
        setTextColor(activity.getColor(R.color.text))
        textSize = 18f
        setTypeface(typeface, Typeface.BOLD)
        add(this, 30)
    }

    /** Soluk renkli açıklama ya da durum satırı. */
    fun note(text: String): TextView = TextView(activity).apply {
        this.text = text
        setTextColor(activity.getColor(R.color.muted))
        textSize = 14f
        add(this, 10)
    }

    fun button(text: String, onClick: (Button) -> Unit): Button = Button(activity).apply {
        this.text = text
        isAllCaps = false
        setTextColor(activity.getColor(R.color.text))
        setBackgroundResource(R.drawable.bg_button)
        minimumHeight = activity.dp(48)
        setPadding(activity.dp(16), 0, activity.dp(16), 0)
        setOnClickListener { onClick(this) }
        add(this, 10)
    }

    /** Solda metin, sağda küçük bir düğme olan satır (liste öğeleri için). */
    fun row(text: String, action: String, onClick: () -> Unit) {
        val line = LinearLayout(activity)
        line.orientation = LinearLayout.HORIZONTAL
        line.gravity = Gravity.CENTER_VERTICAL
        val label = TextView(activity)
        label.text = text
        label.setTextColor(activity.getColor(R.color.text))
        line.addView(label, LinearLayout.LayoutParams(0, WRAP, 1f))
        val small = Button(activity)
        small.text = action
        small.isAllCaps = false
        small.setTextColor(activity.getColor(R.color.text))
        small.setBackgroundResource(R.drawable.bg_button)
        small.minimumHeight = activity.dp(44)
        small.setPadding(activity.dp(16), 0, activity.dp(16), 0)
        small.setOnClickListener { onClick() }
        val params = LinearLayout.LayoutParams(WRAP, WRAP)
        params.marginStart = activity.dp(12)
        line.addView(small, params)
        add(line, 12)
    }

    fun toggle(text: String, checked: Boolean, onChange: (Boolean) -> Unit): Switch = Switch(activity).apply {
        this.text = text
        setTextColor(activity.getColor(R.color.text))
        minimumHeight = activity.dp(48)
        isChecked = checked
        setOnCheckedChangeListener { _, value -> onChange(value) }
        add(this, 10)
    }

    /** Seçenekler: (kayıtlı değer, görünen ad). Düğmeye basınca liste açılır. */
    fun choice(label: String, options: List<Pair<String, String>>, current: String, onPick: (String) -> Unit): Button {
        val button = button(label) {}
        fun show(value: String) {
            button.text = label + ": " + (options.firstOrNull { it.first == value }?.second ?: value)
        }
        show(current)
        button.setOnClickListener {
            AlertDialog.Builder(activity)
                .setTitle(label)
                .setItems(options.map { it.second }.toTypedArray()) { _, index ->
                    onPick(options[index].first)
                    show(options[index].first)
                }
                .show()
        }
        return button
    }

    /** Ayarlar menüsünün en altındaki logo ve sürüm bilgisi. */
    fun footer(lines: List<String>) {
        val box = LinearLayout(activity)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER_HORIZONTAL
        val image = ImageView(activity)
        image.setImageResource(R.drawable.helmet)
        box.addView(image, LinearLayout.LayoutParams(activity.dp(96), activity.dp(92)))
        for (line in lines) {
            val text = TextView(activity)
            text.text = line
            text.gravity = Gravity.CENTER
            text.textSize = 13f
            text.setTextColor(activity.getColor(R.color.muted))
            val params = LinearLayout.LayoutParams(WRAP, WRAP)
            params.topMargin = activity.dp(6)
            box.addView(text, params)
        }
        add(box, 40)
    }
}
