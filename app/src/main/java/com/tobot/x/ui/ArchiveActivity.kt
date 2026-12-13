package com.tobot.x.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import com.tobot.x.R
import com.tobot.x.ai.Brain
import com.tobot.x.core.ChatDays

/** Sohbetler: her günün sohbeti ayrı bir kayıttır ve adı o günün tarihidir. Eski günler açılıp sürdürülebilir. */
class ArchiveActivity : Activity() {
    private lateinit var page: Page

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Brain.init(this)
        page = Page(this)
        setContentView(page.root)
    }

    override fun onResume() {
        super.onResume()
        build()
    }

    private fun build() {
        page.clear()
        page.header("Sohbetler")
        val today = Brain.today()
        val days = Brain.chat.days()
        val shown = (if (today in days) days else listOf(today) + days).take(MAX_DAYS)
        val summaries = Brain.coreFile.load().days.associateBy { it.key }
        for (day in shown) {
            val messages = Brain.chat.day(day)
            val count = ChatDays.count(messages)
            val title = ChatDays.label(day) + if (day == today) " · bugün" else ""
            val sub = if (count == 0) "Henüz mesaj yok" else ChatDays.weekdayName(day) + " · $count mesaj"
            val summary = summaries[day]?.text.orEmpty()
            val preview = summary.ifBlank { ChatDays.preview(messages) }
            card(day, title, sub, preview, count > 0)
        }
        if (days.isEmpty()) page.note("Henüz bir sohbet yok. Konuşmaya başladığında her günün sohbeti burada tarihiyle görünür.")
    }

    private fun card(day: String, title: String, sub: String, preview: String, deletable: Boolean) {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setBackgroundResource(R.drawable.bg_card)
        box.setPadding(dp(16), dp(14), dp(16), dp(14))
        val head = TextView(this)
        head.text = title
        head.setTextColor(getColor(R.color.text))
        head.textSize = 17f
        head.setTypeface(head.typeface, Typeface.BOLD)
        box.addView(head, LinearLayout.LayoutParams(MATCH, WRAP))
        val line = TextView(this)
        line.text = sub
        line.setTextColor(getColor(R.color.muted))
        line.textSize = 13f
        box.addView(line, LinearLayout.LayoutParams(MATCH, WRAP))
        if (preview.isNotBlank()) {
            val text = TextView(this)
            text.text = preview
            text.setTextColor(getColor(R.color.soft))
            text.textSize = 14f
            text.maxLines = 2
            val params = LinearLayout.LayoutParams(MATCH, WRAP)
            params.topMargin = dp(6)
            box.addView(text, params)
        }
        box.setOnClickListener {
            startActivity(Intent(this, ChatActivity::class.java).putExtra(ChatActivity.EXTRA_DAY, day))
        }
        if (deletable) {
            box.setOnLongClickListener {
                confirmDialog(this, "${ChatDays.label(day)} sohbeti ve özeti silinsin mi? Hafıza silinmez.", "Sil") {
                    Brain.deleteDay(day)
                    build()
                }
                true
            }
        }
        page.add(box, 10)
    }

    companion object {
        private const val MAX_DAYS = 120
    }
}
