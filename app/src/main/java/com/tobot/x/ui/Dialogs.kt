package com.tobot.x.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import com.tobot.x.R
import com.tobot.x.ai.Brain
import com.tobot.x.core.Core

private fun field(activity: Activity, hint: String, initial: String, plainKey: Boolean): Pair<LinearLayout, EditText> {
    val box = LinearLayout(activity)
    box.setPadding(activity.dp(20), activity.dp(8), activity.dp(20), 0)
    val edit = EditText(activity)
    edit.hint = hint
    edit.setText(initial)
    edit.setSingleLine(true)
    edit.setTextColor(activity.getColor(R.color.text))
    edit.setHintTextColor(activity.getColor(R.color.muted))
    edit.inputType = if (plainKey) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
    else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
    box.addView(edit, LinearLayout.LayoutParams(MATCH, WRAP))
    return box to edit
}

/** API anahtarını sorar ve şifreli olarak kaydeder. */
fun showKeyDialog(activity: Activity, provider: String, title: String, onSaved: () -> Unit) {
    val (box, edit) = field(activity, "Anahtarı buraya yapıştır", "", true)
    AlertDialog.Builder(activity)
        .setTitle(title)
        .setView(box)
        .setPositiveButton("Kaydet") { _, _ ->
            val key = edit.text.toString().trim().trim('"', '\'', ' ')
            if (key.length < 20 || key.contains(' ')) {
                Toast.makeText(activity, "Anahtar geçersiz görünüyor.", Toast.LENGTH_LONG).show()
            } else {
                Brain.vault.save(provider, key)
                if (provider == Core.KEY_GEMINI) Brain.settings.modelsAt = 0L
                onSaved()
            }
        }
        .setNegativeButton("İptal", null)
        .show()
}

/** Kısa bir metin sorar. */
fun askText(activity: Activity, title: String, hint: String, initial: String, onOk: (String) -> Unit) {
    val (box, edit) = field(activity, hint, initial, false)
    AlertDialog.Builder(activity)
        .setTitle(title)
        .setView(box)
        .setPositiveButton("Tamam") { _, _ -> onOk(edit.text.toString().trim()) }
        .setNegativeButton("İptal", null)
        .show()
}

fun confirmDialog(activity: Activity, message: String, positive: String, onYes: () -> Unit) {
    AlertDialog.Builder(activity)
        .setMessage(message)
        .setPositiveButton(positive) { _, _ -> onYes() }
        .setNegativeButton("Vazgeç", null)
        .show()
}

/** Ücretsiz Gemini anahtarının nasıl alınacağını anlatır. */
fun showKeyHelp(activity: Activity) {
    AlertDialog.Builder(activity)
        .setTitle("Gemini anahtarı nasıl alınır?")
        .setMessage(
            "1. Aşağıdaki düğmeyle Google AI Studio'yu aç.\n" +
                "2. Google hesabınla giriş yap.\n" +
                "3. \"Create API key\" düğmesine bas.\n" +
                "4. Çıkan anahtarı kopyala ve bana yapıştır.\n\n" +
                "Anahtar ücretsizdir ve yalnızca bu telefonda şifreli saklanır."
        )
        .setPositiveButton("Siteyi aç") { _, _ ->
            try {
                activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Core.GEMINI_KEY_URL)))
            } catch (e: Exception) {
                Toast.makeText(activity, Core.GEMINI_KEY_URL, Toast.LENGTH_LONG).show()
            }
        }
        .setNegativeButton("Kapat", null)
        .show()
}
