package com.tobot.x.data

import android.content.Context
import com.tobot.x.core.Tr
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * Telefonda hata ayıklamak için: çökmeler ve beklenmeyen hatalar tek bir metin dosyasına yazılır.
 * Ayarlar > Hata kaydı'ndan kopyalanabilir. Yalnızca hata izi tutulur; sohbet metni tutulmaz.
 */
object CrashLog {
    private const val MAX_CHARS = 6000

    private fun file(context: Context) = File(context.filesDir, "hata-kaydi.txt")

    /** Yakalanmayan her hatayı kaydeder, sonra Android'in normal işleyişine bırakır. */
    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            record(app, "çökme (${thread.name})", error)
            previous?.uncaughtException(thread, error)
        }
    }

    @Synchronized
    fun record(context: Context, where: String, error: Throwable) {
        try {
            val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
            val time = ZonedDateTime.now().format(DateTimeFormatter.ofPattern("d MMM yyyy HH:mm:ss", Tr.locale))
            val target = file(context)
            val old = if (target.exists()) target.readText() else ""
            target.writeText(("[$time] $where\n$trace\n$old").take(MAX_CHARS))
        } catch (e: Throwable) {
            // Kayıt tutulamazsa sessiz kal; hata kaydı asıl işi bozmamalı.
        }
    }

    /** Kayıtlı hata metni, yoksa null. */
    @Synchronized
    fun read(context: Context): String? {
        val target = file(context)
        if (!target.exists()) return null
        return try {
            target.readText().ifBlank { null }
        } catch (e: Exception) {
            null
        }
    }

    @Synchronized
    fun clear(context: Context) {
        file(context).delete()
    }
}
