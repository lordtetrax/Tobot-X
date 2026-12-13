package com.tobot.x.core

import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

enum class QuotaKind { PER_DAY, PER_MINUTE, UNKNOWN }

/** Gemini'nin 429 cevabından okunan kota bilgisi. [limit] 0 ise bu model ücretsiz katmanda yok demektir. */
data class QuotaHit(val kind: QuotaKind, val limit: Int?, val retrySeconds: Long?)

object QuotaParse {
    private val retryText = Regex("retry in ([0-9]+(?:\\.[0-9]+)?)s", RegexOption.IGNORE_CASE)
    private val delayText = Regex("([0-9]+(?:\\.[0-9]+)?)s")

    fun parse(body: String): QuotaHit {
        var kind = QuotaKind.UNKNOWN
        var limit: Int? = null
        var retry: Long? = null
        try {
            val error = JSONObject(body).optJSONObject("error")
            val details = error?.optJSONArray("details")
            if (details != null) {
                for (i in 0 until details.length()) {
                    val item = details.optJSONObject(i) ?: continue
                    val type = item.optString("@type")
                    if (type.endsWith("QuotaFailure")) {
                        val violation = item.optJSONArray("violations")?.optJSONObject(0)
                        if (violation != null) {
                            val id = violation.optString("quotaId") + " " + violation.optString("quotaMetric")
                            if (id.contains("PerDay", ignoreCase = true)) kind = QuotaKind.PER_DAY
                            else if (id.contains("PerMinute", ignoreCase = true)) kind = QuotaKind.PER_MINUTE
                            limit = violation.optString("quotaValue").toIntOrNull()
                        }
                    } else if (type.endsWith("RetryInfo")) {
                        retry = seconds(delayText, item.optString("retryDelay"))
                    }
                }
            }
            val message = error?.optString("message").orEmpty()
            if (retry == null) retry = seconds(retryText, message)
            if (kind == QuotaKind.UNKNOWN && message.contains("per day", ignoreCase = true)) kind = QuotaKind.PER_DAY
        } catch (e: Exception) {
            // Gövde JSON değilse bilinmeyen kota olarak kalır.
        }
        return QuotaHit(kind, limit, retry)
    }

    private fun seconds(pattern: Regex, text: String): Long? =
        pattern.find(text)?.groupValues?.get(1)?.toDoubleOrNull()?.let { Math.ceil(it).toLong() }
}

/**
 * Model başına bugünkü istek sayısı, kota engeli ve öğrenilen günlük sınır.
 * Google günlük kotayı Pasifik saatine göre gece yarısı sıfırlar; "gün" bu yüzden Pasifik gününe göredir.
 */
class QuotaBook {
    private class Entry {
        var day = ""
        var count = 0
        var blockedUntil = 0L
        var limit = 0
        var warnedDay = ""
        var slowUntil = 0L
        val flags = LinkedHashSet<String>()
    }

    private val entries = LinkedHashMap<String, Entry>()

    /** Kapalı web araçları (araç adı -> bitiş zamanı): ücretsiz katmanda yok ya da kotası dolu. Model engelinden ayrıdır. */
    private val toolBlocks = LinkedHashMap<String, Long>()
    private val zone: ZoneId = ZoneId.of("America/Los_Angeles")

    private fun dayOf(now: Long): String = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toString()

    /** Bir sonraki günlük sıfırlanma (Pasifik gece yarısı), milisaniye. */
    fun nextReset(now: Long): Long =
        Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    private fun entry(model: String, now: Long): Entry {
        val e = entries.getOrPut(model) { Entry() }
        val today = dayOf(now)
        if (e.day != today) {
            e.day = today
            e.count = 0
        }
        return e
    }

    @Synchronized
    fun record(model: String, now: Long) {
        entry(model, now).count++
    }

    @Synchronized
    fun hit(model: String, hit: QuotaHit, now: Long) {
        val e = entry(model, now)
        val limit = hit.limit
        if (limit == 0) {
            e.blockedUntil = now + NO_ACCESS_MS
            return
        }
        if (hit.kind == QuotaKind.PER_DAY) {
            e.blockedUntil = nextReset(now)
            if (limit != null && limit > 0) {
                e.limit = limit
                if (e.count < limit) e.count = limit
            }
        } else {
            val seconds = (hit.retrySeconds ?: 60L).coerceIn(5L, 900L)
            e.blockedUntil = now + seconds * 1000L + 500L
        }
    }

    /**
     * Web aracını ([tool]: "google_search" ya da "url_context") [until] zamanına kadar kapatır. Sohbet için hiçbir modeli
     * engellemez: arama kotası yok diye hafif model sohbetten düşmesin.
     */
    @Synchronized
    fun blockTool(tool: String, until: Long) {
        if (until > (toolBlocks[tool] ?: 0L)) toolBlocks[tool] = until
    }

    /** Araç bu ana kadar kapalıysa bitiş zamanı, değilse 0. */
    @Synchronized
    fun toolBlockedUntil(tool: String, now: Long): Long {
        val until = toolBlocks[tool] ?: return 0L
        return if (until > now) until else 0L
    }

    /**
     * Web aracı bir kota hatası alınca ne kadar kapalı kalır (ms): ücretsiz katmanda yoksa (sınır 0) ya da neden okunamadıysa
     * uzun, günlük sınırsa Pasifik gece yarısına kadar, dakika sınırıysa bekleme süresi kadar.
     */
    fun toolWait(hit: QuotaHit, now: Long): Long = when {
        hit.limit == 0 -> TOOL_BLOCK_MS
        hit.kind == QuotaKind.PER_DAY -> maxOf(nextReset(now) - now, 60_000L)
        hit.kind == QuotaKind.PER_MINUTE || hit.retrySeconds != null -> (hit.retrySeconds ?: 60L).coerceIn(5L, 900L) * 1000L
        else -> TOOL_BLOCK_MS
    }

    /** Elle yenilemede (bağlantıyı dene) araç engelleri kalkar. */
    @Synchronized
    fun clearToolBlocks() {
        toolBlocks.clear()
    }

    /** Modeli [until] zamanına kadar engeller (kota dışı nedenler: model yok, yetki yok). */
    @Synchronized
    fun block(model: String, until: Long, now: Long) {
        val e = entry(model, now)
        if (until > e.blockedUntil) e.blockedUntil = until
    }

    /** Yavaş ya da aşırı yüklü modeli [until] zamanına kadar listenin sonuna iter (engellemez). */
    @Synchronized
    fun demote(model: String, until: Long, now: Long) {
        val e = entry(model, now)
        if (until > e.slowUntil) e.slowUntil = until
    }

    @Synchronized
    fun isDemoted(model: String, now: Long): Boolean = (entries[model]?.slowUntil ?: 0L) > now

    /** Model araç çağırmayı kabul etmiyorsa true. */
    fun noTools(model: String): Boolean = hasFlag(model, NO_TOOLS)

    fun setNoTools(model: String, now: Long) = setFlag(model, NO_TOOLS)

    /** Model ayrı sistem yönergesi alanını kabul etmiyorsa true (yönerge ilk mesaja katılır). */
    fun noSystem(model: String): Boolean = hasFlag(model, NO_SYSTEM)

    fun setNoSystem(model: String, now: Long) = setFlag(model, NO_SYSTEM)

    /** Model Google Arama dayanağını kabul etmiyorsa true. */
    fun noSearch(model: String): Boolean = hasFlag(model, NO_SEARCH)

    fun setNoSearch(model: String) = setFlag(model, NO_SEARCH)

    /** Model bu ana kadar engelliyse bitiş zamanı, değilse 0. */
    @Synchronized
    fun blockedUntil(model: String, now: Long): Long {
        val e = entries[model] ?: return 0L
        return if (e.blockedUntil > now) e.blockedUntil else 0L
    }

    fun isBlocked(model: String, now: Long): Boolean = blockedUntil(model, now) > 0L

    /** (bugünkü istek sayısı, öğrenilmiş günlük sınır ya da 0) */
    @Synchronized
    fun usage(model: String, now: Long): Pair<Int, Int> {
        val e = entry(model, now)
        return e.count to e.limit
    }

    /** Sınır biliniyorsa ve %80'e gelindiyse, günde bir kez true döner. */
    @Synchronized
    fun shouldWarn(model: String, now: Long): Boolean {
        val e = entry(model, now)
        return e.limit > 0 && e.count * 100 >= e.limit * 80 && e.warnedDay != e.day
    }

    @Synchronized
    fun markWarned(model: String, now: Long) {
        val e = entry(model, now)
        e.warnedDay = e.day
    }

    @Synchronized
    fun hasFlag(model: String, flag: String): Boolean = entries[model]?.flags?.contains(flag) == true

    @Synchronized
    fun setFlag(model: String, flag: String) {
        entries.getOrPut(model) { Entry() }.flags.add(flag)
    }

    @Synchronized
    fun models(): List<String> = entries.keys.toList()

    @Synchronized
    fun toJson(): String {
        val root = JSONObject()
        for ((model, e) in entries) {
            val flags = org.json.JSONArray()
            e.flags.forEach { flags.put(it) }
            root.put(
                model,
                JSONObject().put("d", e.day).put("c", e.count).put("b", e.blockedUntil)
                    .put("l", e.limit).put("w", e.warnedDay).put("x", e.slowUntil).put("f", flags),
            )
        }
        if (toolBlocks.isNotEmpty()) {
            val tools = JSONObject()
            for ((tool, until) in toolBlocks) tools.put(tool, until)
            root.put(TOOLS_KEY, tools)
        }
        return root.toString()
    }

    companion object {
        /** Ücretsiz katmanda olmayan ya da erişilemeyen modelin engel süresi. */
        const val NO_ACCESS_MS = 7L * 24 * 3600 * 1000
        const val NO_TOOLS = "notools"
        const val NO_SYSTEM = "nosystem"
        const val NO_SEARCH = "nosearch"

        /** Araç engellerinin JSON anahtarı; model adları alt çizgiyle başlamaz. */
        private const val TOOLS_KEY = "_tools"

        /** Araç kapanma nedeni belirsizse (kota türü okunamadı) kapalı kalma süresi. */
        const val TOOL_BLOCK_MS = 3L * 3600 * 1000

        /** Yavaş cevap veren ya da 5xx dönen modelin listenin sonuna itildiği süre. */
        const val SLOW_MS = 15L * 60 * 1000

        fun fromJson(text: String): QuotaBook {
            val book = QuotaBook()
            try {
                val root = JSONObject(text)
                for (model in root.keys()) {
                    if (model == TOOLS_KEY) {
                        val tools = root.getJSONObject(model)
                        for (tool in tools.keys()) book.toolBlocks[tool] = tools.optLong(tool)
                        continue
                    }
                    val item = root.getJSONObject(model)
                    val e = Entry()
                    e.day = item.optString("d")
                    e.count = item.optInt("c")
                    e.blockedUntil = item.optLong("b")
                    e.limit = item.optInt("l")
                    e.warnedDay = item.optString("w")
                    e.slowUntil = item.optLong("x")
                    val flags = item.optJSONArray("f")
                    if (flags != null) for (i in 0 until flags.length()) e.flags.add(flags.getString(i))
                    book.entries[model] = e
                }
            } catch (e: Exception) {
                return QuotaBook()
            }
            return book
        }
    }
}
