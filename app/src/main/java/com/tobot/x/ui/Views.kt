package com.tobot.x.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import com.tobot.x.core.Core
import com.tobot.x.core.Mark
import com.tobot.x.core.Markdown

val MATCH: Int = ViewGroup.LayoutParams.MATCH_PARENT
val WRAP: Int = ViewGroup.LayoutParams.WRAP_CONTENT

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

/** Metni panoya kopyalar ve kısa bir bildirim gösterir. */
fun Context.copyToClipboard(text: String) {
    val clipboard = getSystemService(ClipboardManager::class.java)
    clipboard.setPrimaryClip(ClipData.newPlainText(Core.NAME, text))
    Toast.makeText(this, "Kopyalandı", Toast.LENGTH_SHORT).show()
}

/** Yapay zekânın Markdown cevabını TextView'a kalın, eğik, kod ve başlık biçimleriyle yazar. */
fun TextView.setMarkdown(source: String) {
    val rendered = Markdown.render(source)
    val out = SpannableStringBuilder(rendered.text)
    val flags = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
    for (span in rendered.spans) {
        if (span.start >= span.end || span.end > out.length) continue
        when (span.mark) {
            Mark.BOLD -> out.setSpan(StyleSpan(Typeface.BOLD), span.start, span.end, flags)
            Mark.ITALIC -> out.setSpan(StyleSpan(Typeface.ITALIC), span.start, span.end, flags)
            Mark.CODE, Mark.CODE_BLOCK -> {
                out.setSpan(TypefaceSpan("monospace"), span.start, span.end, flags)
                out.setSpan(BackgroundColorSpan(0x33FFFFFF), span.start, span.end, flags)
            }
            Mark.HEADING -> {
                out.setSpan(StyleSpan(Typeface.BOLD), span.start, span.end, flags)
                out.setSpan(RelativeSizeSpan(1.15f), span.start, span.end, flags)
            }
        }
    }
    text = out
}
