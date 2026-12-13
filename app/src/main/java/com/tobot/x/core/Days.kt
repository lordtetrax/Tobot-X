package com.tobot.x.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Arşivde görünen gün özeti: [count] yalnızca kullanıcı ve X mesajlarını sayar. */
data class DayInfo(val key: String, val count: Int, val preview: String, val summary: String)

/**
 * Sohbet günlere bölünür ve her sohbetin adı o günün tarihidir ("8 Aralık 2026").
 * Gün, telefonun saat diliminde gece 00:00'da değişir.
 */
object ChatDays {
    private val longDate = DateTimeFormatter.ofPattern("d MMMM yyyy", Tr.locale)
    private val weekday = DateTimeFormatter.ofPattern("EEEE", Tr.locale)

    /** "2026-12-08" */
    fun key(millis: Long, zone: ZoneId): String = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().toString()

    fun isKey(text: String): Boolean {
        if (text.length != 10) return false
        return try {
            LocalDate.parse(text)
            true
        } catch (e: Exception) {
            false
        }
    }

    /** "8 Aralık 2026" */
    fun label(key: String): String = if (isKey(key)) LocalDate.parse(key).format(longDate) else key

    /** "Salı" */
    fun weekdayName(key: String): String = if (isKey(key)) LocalDate.parse(key).format(weekday) else ""

    /** Seçilmiş eski bir gün varsa o, yoksa bugün. */
    fun pick(pinned: String?, today: String): String = if (pinned != null && isKey(pinned)) pinned else today

    /** Mesajları günlere böler (eski kayıt dosyasını taşımak için); günler eskiden yeniye sıralıdır. */
    fun group(messages: List<ChatMsg>, zone: ZoneId): Map<String, List<ChatMsg>> =
        messages.groupBy { key(it.time, zone) }.toSortedMap()

    /** Kullanıcı ve X mesajı sayısı. */
    fun count(messages: List<ChatMsg>): Int = messages.count { it.role != Role.NOTE }

    /** Arşiv listesinde günün altında görünen kısa satır: ilk kullanıcı mesajı. */
    fun preview(messages: List<ChatMsg>): String {
        val first = messages.firstOrNull { it.role == Role.USER && it.text.isNotBlank() } ?: return ""
        val shown = ShareFmt.parse(first.text)?.let { it.instruction.ifBlank { "Paylaşılan metin" } } ?: first.text
        val line = shown.trim().lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        return if (line.length > 70) line.take(69).trimEnd() + "…" else line
    }
}
