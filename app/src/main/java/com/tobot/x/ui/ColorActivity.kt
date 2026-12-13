package com.tobot.x.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.tobot.x.R
import com.tobot.x.ai.Brain
import com.tobot.x.core.Core
import com.tobot.x.core.Hsv

/**
 * Çekirdeğin rengi: üstte zihin çekirdeği küresi, altında serbest renk çemberi. İlk açılışta tek ekran budur
 * (soru yok); sonradan Zihin Çekirdeği ekranından da açılır. Renk çekirdek dosyasında saklanır.
 */
class ColorActivity : Activity() {
    private var first = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Brain.init(this)
        first = intent.getBooleanExtra(EXTRA_FIRST, false)
        val saved = Brain.coreFile.load().color
        val start = if (Hsv.isSet(saved)) saved else Core.DEFAULT_COLOR

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(getColor(R.color.bg))
        root.applySystemInsets()

        val metrics = resources.displayMetrics
        val size = minOf(metrics.widthPixels * 0.74f, metrics.heightPixels * 0.34f).toInt()
        val sphere = CoreView(this)
        sphere.color = start
        val sphereBox = LinearLayout(this)
        sphereBox.gravity = Gravity.CENTER_HORIZONTAL
        sphereBox.addView(sphere, LinearLayout.LayoutParams(size, size))
        val boxParams = LinearLayout.LayoutParams(MATCH, WRAP)
        boxParams.topMargin = dp(20)
        root.addView(sphereBox, boxParams)

        val picker = ColorPickerView(this)
        picker.setColor(start)
        picker.onChange = { sphere.color = it }
        root.addView(picker, LinearLayout.LayoutParams(MATCH, 0, 1f))

        val button = TextView(this)
        button.text = if (first) "Bu rengi seç" else "Kaydet"
        button.gravity = Gravity.CENTER
        button.textSize = 17f
        button.setTypeface(button.typeface, Typeface.BOLD)
        button.setTextColor(getColor(R.color.on_primary))
        button.setBackgroundResource(R.drawable.bg_primary)
        button.setOnClickListener { confirm(picker.color) }
        val buttonParams = LinearLayout.LayoutParams(MATCH, dp(56))
        buttonParams.setMargins(dp(28), dp(4), dp(28), if (first) dp(24) else dp(8))
        root.addView(button, buttonParams)

        if (!first) {
            val cancel = TextView(this)
            cancel.text = "Vazgeç"
            cancel.gravity = Gravity.CENTER
            cancel.textSize = 15f
            cancel.setTextColor(getColor(R.color.soft))
            cancel.setOnClickListener { finish() }
            val cancelParams = LinearLayout.LayoutParams(MATCH, dp(48))
            cancelParams.setMargins(dp(28), 0, dp(28), dp(16))
            root.addView(cancel, cancelParams)
        }
        setContentView(root)
    }

    private fun confirm(color: Int) {
        Brain.coreFile.update { it.copy(color = color) }
        if (first) startActivity(Intent(this, HomeActivity::class.java))
        finish()
    }

    companion object {
        const val EXTRA_FIRST = "first"
    }
}
