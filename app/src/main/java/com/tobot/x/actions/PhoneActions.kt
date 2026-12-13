package com.tobot.x.actions

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import com.tobot.x.AppState
import com.tobot.x.ai.enc
import com.tobot.x.assist.XAssistService
import com.tobot.x.core.AppEntry
import com.tobot.x.core.Tr
import com.tobot.x.data.Settings

/** Telefonda uygulama açma, müzik ve video başlatma. */
class PhoneActions(private val context: Context, private val settings: Settings) {
    enum class LaunchResult { OPENED, NOTIFIED, FAILED }

    @Suppress("DEPRECATION")
    fun apps(): List<AppEntry> {
        val pm = context.packageManager
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(query, 0)
            .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.activityInfo.name) }
            .filter { it.pkg != context.packageName }
            .sortedBy { Tr.fold(it.label) }
    }

    /** Ekranda X açıkken ya da varsayılan asistanken etkinlik başlatmak güvenlidir. */
    private fun canLaunchNow(): Boolean = AppState.visible || XAssistService.isDefault(context)

    fun launch(intent: Intent, title: String, text: String): LaunchResult {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val started = try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
        if (!started) return LaunchResult.FAILED
        if (canLaunchNow()) return LaunchResult.OPENED
        // Arka plandan başlatma sessizce engellenebilir; dokunulabilir bildirim de bırakılır.
        Notify.tapToOpen(context, title, text, intent)
        return LaunchResult.NOTIFIED
    }

    fun openApp(app: AppEntry): LaunchResult {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(app.pkg, app.activity)
        return launch(intent, app.label, "${app.label} uygulamasını açmak için dokun.")
    }

    /** Ayarlardan seçilen müzik uygulaması; seçilmediyse adı "MYT" ile başlayan uygulama, yoksa null. */
    fun musicApp(): AppEntry? {
        val all = apps()
        val chosen = settings.musicPackage
        if (chosen.isNotBlank()) all.firstOrNull { it.pkg == chosen }?.let { return it }
        return all.firstOrNull { Tr.fold(it.label).startsWith("myt") }
    }

    /** Müzik uygulamasına "şunu çal" isteği gönderir; uygulama desteklemezse uygulamayı açar. */
    fun playMusic(app: AppEntry, query: String): LaunchResult {
        val intent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .setPackage(app.pkg)
            .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
            .putExtra(SearchManager.QUERY, query)
        val result = launch(intent, app.label, "\"$query\" için ${app.label} uygulamasını açmak için dokun.")
        return if (result == LaunchResult.FAILED) openApp(app) else result
    }

    fun youtubeSearch(query: String): LaunchResult {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=${enc(query)}"))
        if (apps().any { it.pkg == YOUTUBE }) intent.setPackage(YOUTUBE)
        return launch(intent, "YouTube", "\"$query\" aramasını açmak için dokun.")
    }

    fun youtubeMusicSearch(query: String): LaunchResult {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/search?q=${enc(query)}"))
        return launch(intent, "YouTube Music", "\"$query\" aramasını açmak için dokun.")
    }

    private companion object {
        const val YOUTUBE = "com.google.android.youtube"
    }
}
