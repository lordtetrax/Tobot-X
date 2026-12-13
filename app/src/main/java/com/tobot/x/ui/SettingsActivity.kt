package com.tobot.x.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import com.tobot.x.actions.DigestScheduler
import com.tobot.x.actions.Notify
import com.tobot.x.actions.PhoneActions
import com.tobot.x.ai.Brain
import com.tobot.x.assist.XAssistService
import com.tobot.x.core.AppEntry
import com.tobot.x.core.Core
import com.tobot.x.core.ModelPick
import com.tobot.x.core.Tier
import com.tobot.x.core.TraitLogic
import com.tobot.x.core.Tr
import com.tobot.x.data.CrashLog
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Ayarlar: bağlantı, modeller, kota, yedek sağlayıcı, Zihin Çekirdeği, sohbet. Logo en altta. */
class SettingsActivity : Activity() {
    private lateinit var page: Page
    private var testing = false
    private var testResult = ""

    /** Telefondaki açılabilir uygulamalar (müzik uygulaması seçimi için); ilk kullanımda yüklenir. */
    private var installed: List<AppEntry>? = null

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

    private fun mask(key: String): String = if (key.length <= 10) "••••" else key.take(4) + "…" + key.takeLast(3)

    private fun clock(time: Long, pattern: String): String =
        Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(pattern, Tr.locale))

    private fun build() {
        page.clear()
        page.header("Ayarlar")
        connection()
        models()
        quota()
        backup()
        core()
        assistant()
        digest()
        tools()
        chat()
        diagnostics()
        footer()
    }

    // ---- Bağlantı ----

    private fun connection() {
        val settings = Brain.settings
        val key = Brain.vault.load(Core.KEY_GEMINI)
        page.section("Bağlantı (Gemini)")
        page.note(if (key == null) "Anahtar yok. X konuşabilmek için bir Gemini anahtarına ihtiyaç duyar." else "Anahtar kayıtlı: ${mask(key)}")
        page.button(if (key == null) "Gemini anahtarını gir" else "Gemini anahtarını değiştir") {
            showKeyDialog(this, Core.KEY_GEMINI, "Gemini API anahtarı") { test() }
        }
        if (key == null) page.button("Anahtar nasıl alınır?") { showKeyHelp(this) }
        if (key != null) {
            page.button(if (testing) "Deneniyor…" else "Bağlantıyı dene ve modelleri yenile") { if (!testing) test() }
            page.button("Anahtarı sil") {
                confirmDialog(this, "Gemini anahtarı bu telefondan silinsin mi?", "Sil") {
                    Brain.vault.delete(Core.KEY_GEMINI)
                    settings.modelsAt = 0L
                    testResult = ""
                    build()
                }
            }
        }
        if (testResult.isNotEmpty()) page.note(testResult)
    }

    private fun test() {
        if (testing) return
        testing = true
        testResult = "Deneniyor…"
        build()
        Thread {
            val error = Brain.validateKey()
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                testing = false
                val count = ModelPick.usable(Brain.settings.models()).size
                testResult = error ?: "Bağlandı. $count sohbet modeli bulundu."
                build()
            }
        }.start()
    }

    // ---- Modeller ----

    private fun models() {
        val settings = Brain.settings
        val list = ModelPick.usable(settings.models())
        page.section("Modeller")
        page.note("Otomatik modda günlük sohbet hafif modelle, zor işler güçlü modelle yapılır. Her cevabın altından güçlü modelle yeniden sorabilirsin.")
        page.choice("Mod", listOf("auto" to "Otomatik", "light" to "Hafif", "strong" to "Güçlü"), settings.mode) {
            settings.mode = it
        }
        if (list.isEmpty()) {
            page.note("Model listesi henüz yok. Önce bağlantıyı dene.")
            return
        }
        val options = listOf("" to "Otomatik (önerilen)") + list.map { it to it }
        page.choice("Hafif model", options, settings.lightModel) {
            settings.lightModel = it
            build()
        }
        page.choice("Güçlü model", options, settings.strongModel) {
            settings.strongModel = it
            build()
        }
        val light = ModelPick.pick(Tier.LIGHT, list, settings.lightModel) ?: "-"
        val strong = ModelPick.pick(Tier.STRONG, list, settings.strongModel) ?: "-"
        page.note("Şu an: hafif → $light, güçlü → $strong")
    }

    // ---- Kota ----

    private fun quota() {
        val settings = Brain.settings
        val now = System.currentTimeMillis()
        page.section("Kota")
        page.toggle("Kota uyarıları", settings.warnQuota) { settings.warnQuota = it }
        val lines = ArrayList<String>()
        for (model in Brain.book.models()) {
            val (count, limit) = Brain.book.usage(model, now)
            val until = Brain.book.blockedUntil(model, now)
            if (count == 0 && until == 0L) continue
            var line = "$model: bugün $count istek"
            if (limit > 0) line += " / $limit"
            if (until > 0L) line += " · dolu, ${clock(until, "d MMM HH:mm")} civarına kadar"
            lines.add(line)
        }
        page.note(if (lines.isEmpty()) "Bugün henüz istek yok." else lines.joinToString("\n"))
        page.note("Google ücretsiz sınırları açıklamıyor. X sınırı, model \"doldu\" dediğinde öğrenir ve dolan modelden otomatik olarak diğerine geçer. Sayaç Pasifik saatine göre gece yarısı sıfırlanır.")
    }

    // ---- Yedek sağlayıcı ----

    private fun backup() {
        val settings = Brain.settings
        page.section("Yedek sağlayıcı (Groq)")
        page.toggle("Gemini kullanılamazsa Groq'a geç", settings.groqEnabled) {
            settings.groqEnabled = it
            build()
        }
        if (!settings.groqEnabled) return
        val key = Brain.vault.load(Core.KEY_GROQ)
        page.note(if (key == null) "Groq anahtarı yok." else "Groq anahtarı kayıtlı: ${mask(key)}")
        page.button(if (key == null) "Groq anahtarını gir" else "Groq anahtarını değiştir") {
            showKeyDialog(this, Core.KEY_GROQ, "Groq API anahtarı") {
                settings.groqModel = ""
                build()
            }
        }
        page.note("Yedek cevapta araçlar (hafıza vb.) kapalıdır.")
    }

    // ---- Zihin Çekirdeği ----

    private fun core() {
        val core = Brain.coreFile.load()
        val settled = TraitLogic.settled(core.traits).size
        page.section("Zihin Çekirdeği")
        page.note("${core.memories.size} hafıza kaydı · $settled oturmuş kişilik özelliği. Hafıza, kişilik, renk ve .zip yedek burada.")
        page.button("Zihin Çekirdeğini aç") { startActivity(Intent(this, CoreActivity::class.java)) }
    }

    // ---- Asistan ve kısayollar ----

    private fun assistant() {
        val isDefault = XAssistService.isDefault(this)
        page.section("Asistan ve kısayollar")
        page.note(
            if (isDefault) "X şu an varsayılan dijital asistan: asistan hareketini yapınca yazılı sohbet klavye açık olarak başlar."
            else "X varsayılan dijital asistan değil. Seçersen asistan hareketi X'in yazılı sohbetini açar.",
        )
        page.button(if (isDefault) "Asistan ayarlarını aç" else "X'i varsayılan asistan yap") { openAssistantSettings() }
        page.note(
            "Telefon ayarlarında \"Varsayılan dijital asistan uygulaması\" olarak X'i seç. Samsung'da güç (yan) tuşuna basılı tutmanın " +
                "asistanı açması için Yan tuş ayarlarında \"Dijital asistanı uyandır\" seçili olmalı.",
        )
        page.note(
            "Hızlı ayarlar: bildirim panelini aç, düzenle simgesine dokun ve \"X\" kutucuğunu panele sürükle. " +
                "Ana ekranda X simgesine basılı tutarsan \"X'e yaz\" kısayolu çıkar. Başka bir uygulamadan metin göndermek için Paylaş > X'i kullan.",
        )
    }

    private fun openAssistantSettings() {
        val attempts = listOf(
            android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS,
            android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,
            android.provider.Settings.ACTION_SETTINGS,
        )
        for (action in attempts) {
            try {
                startActivity(Intent(action))
                return
            } catch (e: Exception) {
                // Bu telefonda yok; sıradakini dene.
            }
        }
        Toast.makeText(this, "Ayarlar açılamadı.", Toast.LENGTH_SHORT).show()
    }

    // ---- Günlük özet ----

    private fun digest() {
        val settings = Brain.settings
        page.section("Günlük özet")
        page.note(
            "Açarsan her gün seçtiğin saatte bir bildirim gelir: bugünün takvimi, hatırlatıcıların ve şehir seçtiysen hava durumu. " +
                "Özet telefonundaki verilerden ve hava servisinden kurulur; sohbetin hiçbir yere gönderilmez.",
        )
        page.toggle("Günlük özet bildirimi", settings.digestEnabled) { on ->
            if (on && !Notify.canPost(this)) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFY)
            } else {
                settings.digestEnabled = on
                DigestScheduler.schedule(this)
                build()
            }
        }
        val hours = (5..12).map { it.toString() to "%02d:00".format(it) }
        page.choice("Saat", hours, settings.digestHour.toString()) {
            settings.digestHour = it.toInt()
            DigestScheduler.schedule(this)
        }
        val city = settings.digestCity
        page.button(if (city.isBlank()) "Hava durumu için şehir seç" else "Şehir: $city (değiştir)") {
            askText(this, "Şehir", "Örneğin Ankara", city) { value ->
                settings.digestCity = value.take(60)
                build()
            }
        }
        page.button("Şimdi dene") {
            if (!Notify.canPost(this)) {
                Toast.makeText(this, "Önce bildirim izni ver.", Toast.LENGTH_LONG).show()
            } else {
                val app = applicationContext
                Thread {
                    try {
                        DigestScheduler.post(app)
                    } catch (e: Exception) {
                        CrashLog.record(app, "günlük özet (deneme)", e)
                    }
                }.start()
                Toast.makeText(this, "Özet hazırlanıyor…", Toast.LENGTH_SHORT).show()
            }
        }
        if (!Notify.canPost(this)) {
            page.note("Bildirim izni verilmedi; özet gösterilemez.")
            page.button("Uygulama izinlerini aç") { openAppSettings() }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_NOTIFY) return
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            Brain.settings.digestEnabled = true
            DigestScheduler.schedule(this)
        } else {
            Toast.makeText(this, "Bildirim izni verilmedi; günlük özet kapalı kaldı.", Toast.LENGTH_LONG).show()
        }
        build()
    }

    // ---- Araçlar ve izinler ----

    private fun granted(permission: String): Boolean = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun tools() {
        val settings = Brain.settings
        page.section("Araçlar ve izinler")
        page.note(
            "X hatırlatıcı ve alarm kurabilir, takvimini okuyabilir, senin onayınla takvime etkinlik ekleyebilir, hava durumuna ve internete bakabilir, " +
                "uygulama ve müzik açabilir. İzinler ilk kullanımda istenir.",
        )
        page.note("Web araması: Google ücretsiz anahtarlarda arama dayanağı sunmuyor olabilir; çalışmazsa X bunu söyler ve birkaç saat sonra yeniden dener.")
        // Uygulama adlarını yüklemek yavaş telefonda sürer; liste ekran açıkken bir kez alınır.
        val apps = installed ?: PhoneActions(this, settings).apps().also { installed = it }
        val options = listOf("" to "Otomatik") + apps.map { it.pkg to it.label }
        page.choice("Müzik uygulaması", options, settings.musicPackage) { settings.musicPackage = it }
        page.note("Otomatik seçimde adı \"MYT\" ile başlayan uygulama kullanılır; yoksa YouTube Music açılır.")
        val calendar = granted(Manifest.permission.READ_CALENDAR) && granted(Manifest.permission.WRITE_CALENDAR)
        page.note("Takvim izni: ${if (calendar) "verildi" else "verilmedi"} · Bildirim izni: ${if (Notify.canPost(this)) "verildi" else "verilmedi"}")
        page.button("Uygulama izinlerini aç") { openAppSettings() }
    }

    private fun openAppSettings() {
        try {
            startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            Toast.makeText(this, "Ayarlar açılamadı.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun chat() {
        page.section("Sohbet")
        page.button("Sohbet geçmişini sil") {
            confirmDialog(this, "Tüm sohbetler ve günlük özetler silinsin mi? Hafıza ve kişilik Zihin Çekirdeğinde kalır.", "Sil") {
                Brain.clearChat()
                Toast.makeText(this, "Sohbet silindi.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ---- Hata kaydı ----

    /** Yalnızca bir hata ya da çökme kaydedildiyse görünür. Sohbet metni içermez; kopyalayıp paylaşılabilir. */
    private fun diagnostics() {
        val log = CrashLog.read(this) ?: return
        page.section("Hata kaydı")
        page.note("X bir hata ya da çökme kaydetti. Düzeltilebilmesi için bu metni kopyalayıp paylaşabilirsin; sohbet metnin içinde yok.")
        page.note(if (log.length > 600) log.take(600) + "…" else log)
        page.button("Kaydı kopyala") { copyToClipboard(log) }
        page.button("Kaydı sil") {
            CrashLog.clear(this)
            build()
        }
    }

    // ---- Logo ----

    private fun buildLabel(): String {
        return try {
            @Suppress("DEPRECATION")
            val info = packageManager.getPackageInfo(packageName, 0)
            "build " + info.longVersionCode
        } catch (e: Exception) {
            ""
        }
    }

    private fun footer() {
        val id = Brain.coreFile.load().id
        page.footer(listOf("${Core.NAME} ${Core.VERSION}", buildLabel(), "Zihin Çekirdeği: $id").filter { it.isNotEmpty() })
    }

    private companion object {
        const val REQ_NOTIFY = 52
    }
}
