package com.tobot.x.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import com.tobot.x.R
import com.tobot.x.ai.Brain
import com.tobot.x.core.ChatMsg

/**
 * Ana ekran: ortada X'in kaskı, köşelerde dört simge (sohbetler, ayarlar, klavye, mikrofon).
 * X konuşurken kaskta hafif bir animasyon olur; mikrofon şimdilik pasiftir.
 */
class HomeActivity : Activity(), Brain.Listener {
    private lateinit var layout: HomeLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Brain.init(this)
        if (Gate.needsColor(this)) {
            finish()
            return
        }
        layout = HomeLayout(this)
        layout.setBackgroundColor(getColor(R.color.bg))
        layout.applySystemInsets()
        layout.menu.setOnClickListener { startActivity(Intent(this, ArchiveActivity::class.java)) }
        layout.gear.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
        layout.keyboard.setOnClickListener {
            startActivity(Intent(this, ChatActivity::class.java).putExtra(ChatActivity.EXTRA_KEYBOARD, true))
        }
        layout.mic.alpha = 0.35f
        layout.mic.setOnClickListener {
            Toast.makeText(this, "Sesli iletişim sonraki sürümlerde gelecek.", Toast.LENGTH_SHORT).show()
        }
        layout.hint.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
        setContentView(layout)
    }

    override fun onStart() {
        super.onStart()
        if (!::layout.isInitialized) return
        Brain.addListener(this)
        layout.helmet.mode = if (Brain.busy) HelmetView.Mode.THINKING else HelmetView.Mode.IDLE
        refreshHint()
        Brain.maintain()
    }

    override fun onStop() {
        Brain.removeListener(this)
        super.onStop()
    }

    private fun refreshHint() {
        if (Brain.hasKey()) {
            layout.hint.visibility = View.GONE
        } else {
            layout.hint.text = "Konuşabilmem için bir Gemini anahtarı gerekiyor.\nAyarlardan eklemek için dokun."
            layout.hint.visibility = View.VISIBLE
        }
    }

    override fun onBusy(busy: Boolean) {
        layout.helmet.mode = if (busy) HelmetView.Mode.THINKING else HelmetView.Mode.IDLE
    }

    override fun onStream(text: String) {
        if (text.isEmpty()) return
        layout.helmet.mode = HelmetView.Mode.SPEAKING
        layout.helmet.pulse()
    }

    override fun onStreamEnd(msg: ChatMsg?) {
        layout.helmet.mode = HelmetView.Mode.IDLE
    }
}
