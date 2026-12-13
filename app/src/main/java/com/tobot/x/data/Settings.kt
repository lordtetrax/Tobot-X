package com.tobot.x.data

import android.content.Context
import org.json.JSONArray
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Cihaza özgü ayarlar. Taşınabilir çekirdek (hafıza, kişilik, renk) burada değil, CoreFile'dadır. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private fun text(key: String, default: String = "") = object : ReadWriteProperty<Any?, String> {
        override fun getValue(thisRef: Any?, property: KProperty<*>): String = prefs.getString(key, default) ?: default
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: String) =
            prefs.edit().putString(key, value).apply()
    }

    private fun flag(key: String, default: Boolean) = object : ReadWriteProperty<Any?, Boolean> {
        override fun getValue(thisRef: Any?, property: KProperty<*>): Boolean = prefs.getBoolean(key, default)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) =
            prefs.edit().putBoolean(key, value).apply()
    }

    private fun num(key: String, default: Int) = object : ReadWriteProperty<Any?, Int> {
        override fun getValue(thisRef: Any?, property: KProperty<*>): Int = prefs.getInt(key, default)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) =
            prefs.edit().putInt(key, value).apply()
    }

    private fun big(key: String, default: Long) = object : ReadWriteProperty<Any?, Long> {
        override fun getValue(thisRef: Any?, property: KProperty<*>): Long = prefs.getLong(key, default)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Long) =
            prefs.edit().putLong(key, value).apply()
    }

    /** "auto", "light" ya da "strong". */
    var mode by text("mode", "auto")

    /** Boş: otomatik seçim. */
    var lightModel by text("light_model")
    var strongModel by text("strong_model")

    var groqEnabled by flag("groq_enabled", false)
    var groqModel by text("groq_model")
    var warnQuota by flag("warn_quota", true)

    /** Günlük özet bildirimi (0.3): varsayılan kapalı, ayarlardan açılır. */
    var digestEnabled by flag("digest_enabled", false)
    var digestHour by num("digest_hour", 8)

    /** Günlük özetteki hava durumu için şehir; boşsa hava durumu eklenmez. */
    var digestCity by text("digest_city")

    /** "Müzik aç" için seçilen uygulamanın paket adı; boşsa otomatik. */
    var musicPackage by text("music_package")

    /** Son bakım (günlük öğrenme turu) zamanı ve günlük başarısız deneme sayaçları (gün -> sayı, JSON). */
    var maintainAt by big("maintain_at", 0L)
    var passFailsJson by text("pass_fails", "{}")

    /** Hatırlatıcılar (0.2), JSON. */
    var remindersJson by text("reminders", "[]")

    var quotaJson by text("quota", "{}")
    private var modelsJson by text("models", "[]")
    var modelsAt by big("models_at", 0L)

    fun models(): List<String> = try {
        val array = JSONArray(modelsJson)
        (0 until array.length()).map { array.getString(it) }
    } catch (e: Exception) {
        emptyList()
    }

    fun saveModels(list: List<String>) {
        val array = JSONArray()
        list.forEach { array.put(it) }
        modelsJson = array.toString()
        modelsAt = System.currentTimeMillis()
    }
}
