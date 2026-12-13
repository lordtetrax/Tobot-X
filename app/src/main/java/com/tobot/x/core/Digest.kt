package com.tobot.x.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** Takvimden gelen bir etkinlik. [start]/[end] milisaniye; [allDay] ise saat gösterilmez. */
data class CalEvent(val title: String, val start: Long, val end: Long, val allDay: Boolean, val place: String)

class Digest(val title: String, val text: String)

object CalendarLogic {
    /**
     * Takvim sağlayıcısı tüm gün etkinliklerini UTC gece yarısına göre verir; bunları yerel günle karıştırmamak için
     * tüm gün etkinliğinin tarihi UTC'den okunur ve [from]..[to] (dahil) aralığındakiler tutulur.
     * Saatli etkinlikler yerel güne göre süzülür. Sonuç başlangıca göre sıralıdır, aynı etkinlik bir kez gelir.
     */
    fun normalize(raw: List<CalEvent>, zone: ZoneId, from: LocalDate, to: LocalDate): List<CalEvent> {
        val seen = HashSet<String>()
        val out = ArrayList<CalEvent>()
        for (e in raw) {
            val firstDay: LocalDate
            val lastDay: LocalDate
            if (e.allDay) {
                firstDay = Instant.ofEpochMilli(e.start).atZone(ZoneId.of("UTC")).toLocalDate()
                lastDay = maxOf(firstDay, Instant.ofEpochMilli(e.end - 1).atZone(ZoneId.of("UTC")).toLocalDate())
            } else {
                firstDay = Instant.ofEpochMilli(e.start).atZone(zone).toLocalDate()
                lastDay = maxOf(firstDay, Instant.ofEpochMilli(e.end - 1).atZone(zone).toLocalDate())
            }
            if (lastDay < from || firstDay > to) continue
            if (!seen.add("${e.title}|${e.start}|${e.allDay}")) continue
            out.add(e)
        }
        return out.sortedWith(compareBy<CalEvent> { dayKey(it, zone) }.thenBy { !it.allDay }.thenBy { it.start })
    }

    /** Etkinliğin başladığı yerel gün (tüm gün etkinliğinde UTC günü). */
    fun dayOf(e: CalEvent, zone: ZoneId): LocalDate = Instant.ofEpochMilli(e.start)
        .atZone(if (e.allDay) ZoneId.of("UTC") else zone).toLocalDate()

    private fun dayKey(e: CalEvent, zone: ZoneId): String = dayOf(e, zone).toString()

    private val clock = DateTimeFormatter.ofPattern("HH:mm", Tr.locale)

    /** "09:30 Toplantı (Ofis)" ya da "Tüm gün: Doğum günü". */
    fun line(e: CalEvent, zone: ZoneId): String {
        val where = if (e.place.isNotBlank()) " (${e.place.trim().take(40)})" else ""
        return if (e.allDay) "Tüm gün: ${e.title}$where"
        else "${Instant.ofEpochMilli(e.start).atZone(zone).format(clock)} ${e.title}$where"
    }

    fun toModel(events: List<CalEvent>, zone: ZoneId, today: LocalDate): org.json.JSONArray {
        val array = org.json.JSONArray()
        for (e in events) {
            val day = dayOf(e, zone)
            val o = org.json.JSONObject().put("başlık", e.title).put("tarih", day.toString())
                .put("gün", WeatherLogic.dayName(day.toString(), today))
            if (e.allDay) o.put("tüm_gün", true)
            else {
                o.put("başlangıç", Instant.ofEpochMilli(e.start).atZone(zone).format(clock))
                o.put("bitiş", Instant.ofEpochMilli(e.end).atZone(zone).format(clock))
            }
            if (e.place.isNotBlank()) o.put("yer", e.place.take(80))
            array.put(o)
        }
        return array
    }
}

object DigestBuilder {
    private val dateTitle = DateTimeFormatter.ofPattern("d MMMM EEEE", Tr.locale)
    private val clock = DateTimeFormatter.ofPattern("HH:mm", Tr.locale)
    private const val MAX_EVENTS = 6
    private const val MAX_REMINDERS = 5

    /**
     * Günlük özet bildirimi. [events] bugüne ait olanlardır, [reminders] bugün çalacak olanlar, [weatherLine] boş olabilir.
     * Yapay zekâya istek harcamaz; yalnızca telefondaki verilerden kurulur.
     */
    fun build(
        now: ZonedDateTime,
        address: String,
        events: List<CalEvent>,
        reminders: List<Reminder>,
        weatherLine: String?,
        calendarNote: String? = null,
    ): Digest {
        val title = "Günaydın" + (if (address.isBlank()) "" else ", $address") + " · " + now.format(dateTitle)
        val lines = ArrayList<String>()
        if (!weatherLine.isNullOrBlank()) lines.add(weatherLine)
        val zone = now.zone
        if (events.isNotEmpty()) {
            lines.add("Takvim:")
            events.take(MAX_EVENTS).forEach { lines.add("• " + CalendarLogic.line(it, zone)) }
            if (events.size > MAX_EVENTS) lines.add("• ve ${events.size - MAX_EVENTS} etkinlik daha")
        } else if (!calendarNote.isNullOrBlank()) {
            lines.add(calendarNote)
        }
        if (reminders.isNotEmpty()) {
            lines.add("Hatırlatıcılar:")
            reminders.sortedBy { it.at }.take(MAX_REMINDERS).forEach {
                lines.add("• " + Instant.ofEpochMilli(it.at).atZone(zone).format(clock) + " " + it.text)
            }
            if (reminders.size > MAX_REMINDERS) lines.add("• ve ${reminders.size - MAX_REMINDERS} hatırlatıcı daha")
        }
        if (events.isEmpty() && reminders.isEmpty() && calendarNote.isNullOrBlank()) lines.add("Bugün için kayıtlı bir etkinlik ya da hatırlatıcı yok.")
        return Digest(title, lines.joinToString("\n"))
    }

    /** Bugünün hatırlatıcıları: [from, to) aralığındakiler. */
    fun today(reminders: List<Reminder>, now: ZonedDateTime): List<Reminder> {
        val start = now.toLocalDate().atStartOfDay(now.zone).toInstant().toEpochMilli()
        val end = now.toLocalDate().plusDays(1).atStartOfDay(now.zone).toInstant().toEpochMilli()
        return reminders.filter { it.at in start until end }
    }

    /** Bir sonraki gün-özeti zamanı: bugünkü saat geçtiyse yarın. */
    fun nextTrigger(now: ZonedDateTime, hour: Int, minute: Int): Long {
        var at = now.toLocalDate().atTime(hour.coerceIn(0, 23), minute.coerceIn(0, 59)).atZone(now.zone)
        if (!at.isAfter(now)) at = at.plusDays(1)
        return at.toInstant().toEpochMilli()
    }
}
