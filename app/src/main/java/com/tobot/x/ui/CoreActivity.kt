package com.tobot.x.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import com.tobot.x.ai.Brain
import com.tobot.x.core.ChatDays
import com.tobot.x.core.CoreData
import com.tobot.x.core.CoreZip
import com.tobot.x.core.Hsv
import com.tobot.x.core.LengthPref
import com.tobot.x.core.Learn
import com.tobot.x.core.Core
import com.tobot.x.core.TonePref
import com.tobot.x.core.TraitLogic
import com.tobot.x.core.UserProfile
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Zihin Çekirdeği: X'in hafızası ve kişiliği. Üstte seçilen renkte çekirdek küresi, altında kişilik ve hafıza.
 * Çekirdek .zip olarak indirilebilir ve geri yüklenebilir.
 */
class CoreActivity : Activity() {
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
        page.header("Zihin Çekirdeği")
        val core = Brain.coreFile.load()

        val sphere = CoreView(this)
        sphere.color = if (Hsv.isSet(core.color)) core.color else Core.DEFAULT_COLOR
        val size = (resources.displayMetrics.widthPixels * 0.62f).toInt()
        page.addCentered(sphere, size, size, 12)
        page.note(identityLine(core))
        page.button("Rengi değiştir") { startActivity(Intent(this, ColorActivity::class.java)) }

        personality(core)
        memory(core)
        backup()
        reset()
    }

    private fun identityLine(core: CoreData): String {
        val zone = ZoneId.systemDefault()
        val bornDay = Instant.ofEpochMilli(core.born).atZone(zone).toLocalDate()
        val days = ChronoUnit.DAYS.between(bornDay, Instant.now().atZone(zone).toLocalDate()).coerceAtLeast(0)
        val together = if (days == 0L) "bugün tanıştık" else "$days gündür birlikteyiz"
        return "${core.id}\nDoğum: ${ChatDays.label(ChatDays.key(core.born, zone))} · $together"
    }

    // ---- Kişilik ----

    private fun lengthLabel(value: LengthPref) = when (value) {
        LengthPref.SHORT -> "Kısa"
        LengthPref.LONG -> "Uzun"
        LengthPref.AUTO -> "Duruma göre"
    }

    private fun toneLabel(value: TonePref) = when (value) {
        TonePref.JOKING -> "Şakacı"
        TonePref.SERIOUS -> "Ciddi"
        TonePref.MIXED -> "Karışık"
    }

    private fun personality(core: CoreData) {
        page.section("Kişilik")
        page.note("X seni tanıdıkça kişiliği oturur. Bir şeyi birkaç ayrı günde görürse ya da sen açıkça söylersen özellik kalıcı olur.")
        val user = core.user
        page.button("Hitap: " + user.address.ifBlank { "henüz bilmiyor" }) {
            askText(this, "Sana nasıl hitap edeyim?", "Hitap", user.address) { text ->
                Brain.coreFile.update { c -> c.copy(user = c.user.copy(address = Learn.cleanAddress(text))) }
                build()
            }
        }
        page.choice("Cevap uzunluğu", LengthPref.entries.map { it.name to lengthLabel(it) }, user.length.name) { value ->
            Brain.coreFile.update { c ->
                c.copy(user = c.user.copy(length = LengthPref.entries.firstOrNull { it.name == value } ?: LengthPref.AUTO))
            }
        }
        page.choice("Ton", TonePref.entries.map { it.name to toneLabel(it) }, user.tone.name) { value ->
            Brain.coreFile.update { c ->
                c.copy(user = c.user.copy(tone = TonePref.entries.firstOrNull { it.name == value } ?: TonePref.MIXED))
            }
        }
        val settled = TraitLogic.settled(core.traits)
        val forming = TraitLogic.forming(core.traits)
        if (settled.isEmpty() && forming.isEmpty()) {
            page.note("Henüz oturmuş bir özellik yok. Konuştukça burada belirir.")
            return
        }
        if (settled.isNotEmpty()) {
            page.note("Oturmuş özellikler")
            for (t in settled) page.row(t.text, "Sil") { removeTrait(t.text) }
        }
        if (forming.isNotEmpty()) {
            page.note("Oluşmakta olanlar (henüz emin değil)")
            for (t in forming) page.row(t.text, "Sil") { removeTrait(t.text) }
        }
    }

    private fun removeTrait(text: String) {
        Brain.coreFile.update { c -> c.copy(traits = c.traits.filterNot { it.text == text }) }
        build()
    }

    // ---- Hafıza ----

    private fun memory(core: CoreData) {
        page.section("Hafıza")
        page.note("${core.memories.size} kayıt")
        if (core.summary.isNotBlank()) page.note("Eski konuşmaların özeti: " + core.summary)
        page.button("Hafızayı göster ve düzenle") { startActivity(Intent(this, MemoryActivity::class.java)) }
    }

    // ---- Yedek (zip) ----

    private fun backup() {
        page.section("Yedek")
        page.note("Hafıza, kişilik, özetler ve çekirdeğin rengi tek bir .zip dosyasına yazılır. API anahtarı ve ham sohbetler dosyaya girmez.")
        page.button("Zihin Çekirdeğini indir (.zip)") {
            val now = System.currentTimeMillis()
            val name = CoreZip.fileName(Brain.coreFile.load(), ChatDays.key(now, ZoneId.systemDefault()))
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/zip")
                .putExtra(Intent.EXTRA_TITLE, name)
            launchPicker(intent, REQ_EXPORT)
        }
        page.button("Zihin Çekirdeğini yükle (.zip)") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
            launchPicker(intent, REQ_IMPORT)
        }
    }

    @Suppress("DEPRECATION")
    private fun launchPicker(intent: Intent, code: Int) {
        try {
            startActivityForResult(intent, code)
        } catch (e: Exception) {
            Toast.makeText(this, "Dosya seçici açılamadı.", Toast.LENGTH_LONG).show()
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        when (requestCode) {
            REQ_EXPORT -> export(uri)
            REQ_IMPORT -> import(uri)
        }
    }

    private fun export(uri: Uri) {
        try {
            val bytes = CoreZip.pack(Brain.coreFile.load(), System.currentTimeMillis())
            val out = contentResolver.openOutputStream(uri)
            if (out == null) {
                Toast.makeText(this, "Dosya yazılamadı.", Toast.LENGTH_LONG).show()
                return
            }
            out.use { it.write(bytes) }
            Toast.makeText(this, "Zihin Çekirdeği kaydedildi.", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Dosya yazılamadı.", Toast.LENGTH_LONG).show()
        }
    }

    private fun import(uri: Uri) {
        val bytes = try {
            readCapped(uri)
        } catch (e: Exception) {
            null
        }
        val imported = bytes?.let { CoreZip.unpack(it) }
        if (imported == null) {
            Toast.makeText(this, "Bu dosya geçerli bir Zihin Çekirdeği değil.", Toast.LENGTH_LONG).show()
            return
        }
        val message = "Dosyadaki çekirdek (${imported.id}; ${imported.memories.size} hafıza kaydı, " +
            "${imported.traits.size} kişilik özelliği) şu anki çekirdeğin yerine geçecek. Devam edilsin mi?"
        confirmDialog(this, message, "Yükle") {
            val current = Brain.coreFile.load()
            val color = if (Hsv.isSet(imported.color)) imported.color else current.color
            Brain.coreFile.replace(imported.copy(color = color))
            Toast.makeText(this, "Zihin Çekirdeği yüklendi.", Toast.LENGTH_LONG).show()
            build()
        }
    }

    private fun readCapped(uri: Uri): ByteArray? {
        val input = contentResolver.openInputStream(uri) ?: return null
        input.use { stream ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                out.write(buffer, 0, count)
                if (out.size() > MAX_IMPORT) return null
            }
            return out.toByteArray()
        }
    }

    // ---- Sıfırla ----

    private fun reset() {
        page.section("Sıfırla")
        page.button("Hafızayı ve kişiliği sıfırla") {
            confirmDialog(
                this,
                "Hafıza, kişilik özellikleri, özetler ve hitap silinsin mi? Kimlik ve renk kalır. Sohbetler silinmez.",
                "Sıfırla",
            ) {
                Brain.coreFile.update { c ->
                    c.copy(
                        user = UserProfile(), memories = emptyList(), traits = emptyList(),
                        summary = "", days = emptyList(), learned = "",
                    )
                }
                build()
            }
        }
    }

    companion object {
        private const val REQ_EXPORT = 61
        private const val REQ_IMPORT = 62
        private const val MAX_IMPORT = 5_000_000
    }
}
