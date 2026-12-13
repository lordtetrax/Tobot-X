package com.tobot.x.core

/**
 * Geçmiş günlerin özetleri. X tek sürekli bir sohbet gibi davranır: bugünün sohbetine girerken son günlerin özeti
 * ve çok eski konuşmaların uzun dönem özeti sistem istemine eklenir. Özetler zihin çekirdeğinde durur.
 */
object Recap {
    /** Bağlama giren son günlük özet sayısı. */
    const val RECENT_DAYS = 7

    /** Uzun dönem özetine katmak için biriken en az eski özet sayısı (istek harcamamak için toplu yapılır). */
    const val ROLL_BATCH = 3

    const val ROLL_SYSTEM =
        "Sana eski bir uzun dönem özeti ve onun ardından gelen günlük özetler verilecek. Hepsini en fazla 8 cümlelik " +
            "tek bir uzun dönem özetinde birleştir. Kalıcı bilgileri ve süren işleri koru, ayrıntıları ve geçmiş kalan " +
            "küçük işleri at. Yalnızca özeti yaz; başlık, madde işareti ve giriş cümlesi kullanma. Hiçbir şey uydurma."

    /** Özet isteğine giden sohbet dökümü: notlar ve gizli değer içerenler çıkar, en yeni kısım kalır. */
    fun transcript(messages: List<ChatMsg>, maxChars: Int = 14000): String {
        val lines = ArrayList<String>()
        for (m in messages) {
            if (m.role == Role.NOTE || m.text.isBlank() || Secrets.containsSecretValue(m.text)) continue
            lines.add((if (m.role == Role.USER) "Kullanıcı: " else "${Core.NAME}: ") + body(m))
        }
        var total = 0
        val kept = ArrayDeque<String>()
        for (line in lines.asReversed()) {
            if (total + line.length > maxChars && kept.isNotEmpty()) break
            kept.addFirst(line)
            total += line.length + 1
        }
        return kept.joinToString("\n")
    }

    private fun body(m: ChatMsg): String {
        val parsed = ShareFmt.parse(m.text)
        val raw = if (parsed != null) "(paylaşılan metin: ${parsed.shared.take(160)}…) ${parsed.instruction}" else m.text
        return raw.replace('\n', ' ').trim().take(600)
    }

    /** Modelin özetini düzeltir: boşluk, tırnak ve çok uzun metin. */
    fun clean(text: String, max: Int = Limits.DAY_SUMMARY): String {
        val t = text.trim().trim('"', '“', '”').replace(Regex("\\s*\\n\\s*"), " ").trim()
        return if (t.length > max) t.take(max - 1).trimEnd() + "…" else t
    }

    /**
     * Önceki günün son mesajları (özeti henüz çıkarılmadıysa süreklilik için). Gizli değer içerenler ve notlar atılır;
     * en fazla [maxLines] satır, toplam [maxChars] karakter.
     */
    fun tail(messages: List<ChatMsg>, maxLines: Int = 6, maxChars: Int = 900): String {
        val lines = messages.filter { it.role != Role.NOTE && it.text.isNotBlank() && !Secrets.containsSecretValue(it.text) }
            .takeLast(maxLines)
            .map { (if (it.role == Role.USER) "Kullanıcı: " else "${Core.NAME}: ") + body(it).take(220) }
        val kept = ArrayDeque<String>()
        var total = 0
        for (line in lines.asReversed()) {
            if (total + line.length > maxChars && kept.isNotEmpty()) break
            kept.addFirst(line)
            total += line.length + 1
        }
        return kept.joinToString("\n")
    }

    /** [before] gününden önceki, uzun dönem özetine katılmamış son günlerin özeti (eskiden yeniye). */
    fun recap(summaries: Collection<DaySummary>, before: String, maxChars: Int = 2400): String {
        val recent = summaries.filter { !it.rolled && it.key < before && it.text.isNotBlank() }
            .sortedBy { it.key }.takeLast(RECENT_DAYS)
        val lines = recent.map { "- ${ChatDays.label(it.key)}: ${it.text}" }.toMutableList()
        while (lines.size > 1 && lines.sumOf { it.length + 1 } > maxChars) lines.removeAt(0)
        return lines.joinToString("\n").take(maxChars + 200)
    }

    /** Uzun dönem özetine katılacak eski günlük özetler; yeterince birikmediyse boş. */
    fun pendingRoll(summaries: Collection<DaySummary>): List<DaySummary> {
        val open = summaries.filter { !it.rolled && it.text.isNotBlank() }.sortedBy { it.key }
        val extra = open.size - RECENT_DAYS
        return if (extra >= ROLL_BATCH) open.take(extra) else emptyList()
    }

    fun rollInput(old: String, items: List<DaySummary>): String {
        val b = StringBuilder()
        b.append("Eski uzun dönem özeti: ").append(old.ifBlank { "(yok)" }).append("\n\nYeni günlük özetler:\n")
        for (item in items) b.append("- ").append(ChatDays.label(item.key)).append(": ").append(item.text).append('\n')
        return b.toString()
    }

    /** Günün özetini ekler ya da yenisiyle değiştirir; liste en fazla [Limits.MAX_DAYS] öğeyle sınırlanır. */
    fun upsert(days: List<DaySummary>, item: DaySummary): List<DaySummary> {
        val old = days.firstOrNull { it.key == item.key }
        val merged = item.copy(rolled = old?.rolled ?: item.rolled)
        val out = days.filterNot { it.key == item.key } + merged
        return limit(out.sortedBy { it.key })
    }

    /** Verilen günleri "uzun dönem özetine katıldı" diye işaretler; metin yer kaplamasın diye silinir (işaret kalır). */
    fun markRolled(days: List<DaySummary>, keys: Set<String>): List<DaySummary> =
        days.map { if (it.key in keys) it.copy(text = "", rolled = true) else it }

    private fun limit(days: List<DaySummary>): List<DaySummary> {
        if (days.size <= Limits.MAX_DAYS) return days
        return days.drop(days.size - Limits.MAX_DAYS)
    }

    /**
     * Bir gün için öğrenme/özet turu gerekli mi? Bugün hiç, çok kısa günler hiç; özeti olmayan ya da sonradan
     * uzamış günler evet.
     */
    fun needsPass(key: String, count: Int, today: String, existing: DaySummary?): Boolean {
        if (key >= today) return false
        if (count < 2) return false
        return existing == null || existing.count != count
    }
}
