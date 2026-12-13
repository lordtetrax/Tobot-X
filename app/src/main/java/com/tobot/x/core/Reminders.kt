package com.tobot.x.core

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

enum class Repeat(val code: String) {
    NONE("none"), DAILY("daily"), WEEKLY("weekly");

    companion object {
        fun of(text: String?): Repeat {
            val t = Tr.flat(text.orEmpty())
            return when {
                t.startsWith("daily") || t.startsWith("gunluk") || t.startsWith("her gun") -> DAILY
                t.startsWith("weekly") || t.startsWith("haftalik") || t.startsWith("her hafta") -> WEEKLY
                else -> NONE
            }
        }
    }
}

/** X'in kendi hatırlatıcısı. [at]: bir sonraki çalma zamanı (milisaniye). */
data class Reminder(
    val id: Int,
    val text: String,
    val at: Long,
    val repeat: Repeat,
    val created: Long,
    /** true: kullanıcı "alarm" dedi (bildirim başlığı "Alarm"); false: hatırlatıcı. */
    val alarm: Boolean = false,
)

/** [at] doluysa zaman çözüldü; değilse [error] modele geri verilecek Türkçe açıklamadır. [rolled]: saat geçmişti, yarına alındı. */
class Resolved(val at: Long?, val error: String?, val rolled: Boolean = false)

/** Modelin verdiği tarih ve saat bilgisini kesin bir zamana çevirir. */
object TimeArgs {
    private val isoDateTime = Regex("^(\\d{4}-\\d{2}-\\d{2})[T ](\\d{1,2}[:.]\\d{2}(?:[:.]\\d{2})?).*$")
    private val isoDate = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    /** "8", "08:30", "8.30", "8:30 pm" -> LocalTime. */
    fun parseTime(raw: String): LocalTime? {
        var s = raw.trim().lowercase().replace('.', ':').replace(" ", "")
        var pm: Boolean? = null
        if (s.endsWith("pm") || s.endsWith("ös")) {
            pm = true
            s = s.dropLast(2)
        } else if (s.endsWith("am") || s.endsWith("öö")) {
            pm = false
            s = s.dropLast(2)
        }
        val parts = s.split(':')
        if (parts.isEmpty() || parts.size > 3) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = if (parts.size > 1) (parts[1].toIntOrNull() ?: return null) else 0
        var h = hour
        if (pm != null) {
            if (h !in 1..12) return null
            h = (h % 12) + if (pm) 12 else 0
        }
        if (h !in 0..23 || minute !in 0..59) return null
        return LocalTime.of(h, minute)
    }

    fun parseDate(raw: String, today: LocalDate): LocalDate? {
        val t = Tr.flat(raw)
        return when (t) {
            "today", "bugun" -> today
            "tomorrow", "yarin" -> today.plusDays(1)
            "obur gun", "day after tomorrow", "yarindan sonra" -> today.plusDays(2)
            else -> if (isoDate.matches(raw.trim())) try {
                LocalDate.parse(raw.trim())
            } catch (e: Exception) {
                null
            } else null
        }
    }

    /**
     * [date]: "YYYY-MM-DD" (boşsa bugün; saat geçmişse yarın), [time]: "HH:mm", [inMinutes]: şu andan itibaren dakika.
     * Biri tam tarih-saat ("2026-12-10T08:30") olarak verilirse o kullanılır.
     */
    fun resolve(date: String?, time: String?, inMinutes: Int?, now: ZonedDateTime): Resolved {
        if (inMinutes != null) {
            if (inMinutes <= 0) return Resolved(null, "Süre sıfırdan büyük olmalı.")
            if (inMinutes > 60 * 24 * 366) return Resolved(null, "Bu süre çok uzun; en fazla bir yıl sonrasına kurabilirim.")
            val at = now.plusMinutes(inMinutes.toLong()).withSecond(0).withNano(0)
            return Resolved(at.toInstant().toEpochMilli(), null)
        }
        var dateText = date?.trim().orEmpty()
        var timeText = time?.trim().orEmpty()
        for (candidate in listOf(timeText, dateText)) {
            val m = isoDateTime.matchEntire(candidate)
            if (m != null) {
                dateText = m.groupValues[1]
                timeText = m.groupValues[2]
                break
            }
        }
        if (timeText.isEmpty()) return Resolved(null, "Saat belirtilmemiş. Kullanıcıya saatin kaçta olacağını sor.")
        val localTime = parseTime(timeText) ?: return Resolved(null, "Saat anlaşılamadı: \"$timeText\". 24 saatlik 'HH:mm' biçimi kullan.")
        val today = now.toLocalDate()
        val explicit = dateText.isNotEmpty()
        val day = if (explicit) (parseDate(dateText, today) ?: return Resolved(null, "Tarih anlaşılamadı: \"$dateText\". 'YYYY-MM-DD' biçimi kullan.")) else today
        var at = ZonedDateTime.of(LocalDateTime.of(day, localTime), now.zone)
        var rolled = false
        if (!at.isAfter(now)) {
            if (explicit) return Resolved(null, "Bu zaman geçmişte kalmış (${describe(at.toInstant().toEpochMilli(), now)}). Kullanıcıya doğru tarihi ya da saati sor.")
            at = at.plusDays(1)
            rolled = true
        }
        if (at.isAfter(now.plusYears(2))) return Resolved(null, "Bu tarih çok uzakta; en fazla iki yıl sonrasına kurabilirim.")
        return Resolved(at.toInstant().toEpochMilli(), null, rolled)
    }

    private val clock = DateTimeFormatter.ofPattern("HH:mm", Tr.locale)
    private val dayName = DateTimeFormatter.ofPattern("d MMMM EEEE", Tr.locale)
    private val dayNameYear = DateTimeFormatter.ofPattern("d MMMM yyyy EEEE", Tr.locale)

    /** "bugün 18:30", "yarın 08:00", "11 Aralık Cuma 09:00". */
    fun describe(millis: Long, now: ZonedDateTime): String {
        val at = java.time.Instant.ofEpochMilli(millis).atZone(now.zone)
        val time = at.format(clock)
        val days = java.time.temporal.ChronoUnit.DAYS.between(now.toLocalDate(), at.toLocalDate())
        return when {
            days == 0L -> "bugün $time"
            days == 1L -> "yarın $time"
            at.year != now.year -> "${at.format(dayNameYear)} $time"
            else -> "${at.format(dayName)} $time"
        }
    }
}

/** Çalan hatırlatıcıdan sonra ne olacağı ve yeniden başlatmada kaçırılanlar. */
object ReminderLogic {
    /** Tekrarlı hatırlatıcının [now]'dan sonraki ilk zamanı; tekrarsızsa null. Saat kayması için gün yerel saatle eklenir. */
    fun next(r: Reminder, now: Long, zone: ZoneId): Long? {
        if (r.repeat == Repeat.NONE) return null
        var at = java.time.Instant.ofEpochMilli(r.at).atZone(zone)
        val step = if (r.repeat == Repeat.DAILY) 1L else 7L
        var guard = 0
        while (at.toInstant().toEpochMilli() <= now && guard < 4000) {
            at = at.plusDays(step)
            guard++
        }
        return at.toInstant().toEpochMilli()
    }

    class Recovery(val missed: List<Reminder>, val keep: List<Reminder>)

    /**
     * Telefon kapalıyken ya da uygulama güncellenirken zamanı geçen hatırlatıcılar: [missed] hemen bildirilir,
     * [keep] (tekrarlılar bir sonraki zamanla, gelecektekiler olduğu gibi) yeniden kurulur; tekrarsız kaçırılanlar silinir.
     */
    fun recover(list: List<Reminder>, now: Long, zone: ZoneId): Recovery {
        val missed = ArrayList<Reminder>()
        val keep = ArrayList<Reminder>()
        for (r in list) {
            if (r.at > now) {
                keep.add(r)
                continue
            }
            missed.add(r)
            val next = next(r, now, zone)
            if (next != null) keep.add(r.copy(at = next))
        }
        return Recovery(missed, keep)
    }

    fun nextId(list: List<Reminder>): Int = (list.maxOfOrNull { it.id } ?: 0) + 1

    /** Sözcük benzerliğiyle hatırlatıcı bulur: sorgudaki her sözcük metinde geçmeli; boş sorgu hiçbirini bulmaz. */
    fun find(list: List<Reminder>, query: String): List<Reminder> {
        val words = Tr.words(query).map { it.key }.filter { it.length >= 2 }
        if (words.isEmpty()) return emptyList()
        return list.filter { r ->
            val folded = Tr.flat(r.text)
            words.all { w -> folded.contains(w.take(maxOf(3, w.length - 2))) }
        }
    }
}

object ReminderJson {
    fun toJson(list: List<Reminder>): String {
        val array = JSONArray()
        for (r in list) {
            array.put(JSONObject().put("i", r.id).put("x", r.text).put("t", r.at).put("r", r.repeat.code).put("c", r.created).put("a", r.alarm))
        }
        return array.toString()
    }

    fun fromJson(text: String): List<Reminder> {
        val out = ArrayList<Reminder>()
        try {
            val array = JSONArray(text)
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                val id = o.optInt("i")
                val at = o.optLong("t")
                val body = o.optString("x")
                if (id <= 0 || at <= 0L || body.isBlank()) continue
                out.add(Reminder(id, body, at, Repeat.of(o.optString("r")), o.optLong("c"), o.optBoolean("a")))
            }
        } catch (e: Exception) {
            return emptyList()
        }
        return out
    }
}
