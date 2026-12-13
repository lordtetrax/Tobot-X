package com.tobot.x.core

/**
 * Kişilik olgunlaşması: gözlemler önce "oluşuyor" olarak başlar; açıkça söylenirse ya da en az iki ayrı günde
 * görülürse "oturmuş" olur. Oturmuş özellikler X'in tutumunu belirler, oluşanlar yalnızca hafif bir ipucudur.
 */
object TraitLogic {
    /** Oturması için gereken ayrı gün sayısı. */
    const val SETTLE_DAYS = 2

    /** Oturmamış bir gözlem bu kadar gün hiç görülmezse unutulur. */
    const val FORMING_DAYS = 30
    const val MAX_SETTLED = 16
    const val MAX_FORMING = 8
    private const val DAY_MS = 24L * 3600 * 1000

    private val filler = setOf("ve", "ile", "bir", "da", "de", "ki", "icin", "gibi", "cok", "daha", "en", "bu", "su", "o")

    /** İki cümle aynı özelliği mi anlatıyor? Sözcük köklerinin (ilk 5 harf) örtüşmesine bakılır. */
    fun same(a: String, b: String): Boolean {
        val fa = Tr.flat(a)
        val fb = Tr.flat(b)
        if (fa.isEmpty() || fb.isEmpty()) return false
        if (fa == fb) return true
        val sa = stems(fa)
        val sb = stems(fb)
        if (sa.isEmpty() || sb.isEmpty()) return false
        val shared = sa.intersect(sb).size
        val union = sa.union(sb).size
        if (shared < 2 && minOf(sa.size, sb.size) >= 2) return false
        return shared * 100 >= union * 60
    }

    private fun stems(flat: String): Set<String> =
        flat.split(' ').filter { it.isNotEmpty() && it !in filler }.map { it.take(5) }.toSet()

    /**
     * Bir gözlemi işler. [day] gözlemin yapıldığı gün: aynı gün ikinci kez sayılmaz.
     * [explicit]: kullanıcı açıkça söylediyse özellik hemen oturur.
     */
    fun observe(traits: List<Trait>, text: String, explicit: Boolean, day: String, now: Long): List<Trait> {
        val clean = Limits.clip(text, Limits.TRAIT)
        if (clean.isEmpty() || Secrets.unstorable(clean)) return traits
        val index = traits.indexOfFirst { same(it.text, clean) }
        val out = traits.toMutableList()
        if (index < 0) {
            out.add(Trait(clean, 1, now, now, explicit, day))
        } else {
            val old = out[index]
            val fresh = day.isEmpty() || old.day != day
            val count = if (fresh) old.count + 1 else old.count
            out[index] = old.copy(
                count = count, last = now, day = if (day.isEmpty()) old.day else day,
                settled = old.settled || explicit || count >= SETTLE_DAYS,
            )
        }
        return cap(out)
    }

    /** Kullanıcının çürüttüğü özellikleri siler. */
    fun drop(traits: List<Trait>, outdated: List<String>): List<Trait> =
        traits.filterNot { t -> outdated.any { same(t.text, it) } }

    /** Oturmamış ve uzun süredir görülmeyenler unutulur. */
    fun expire(traits: List<Trait>, now: Long): List<Trait> =
        traits.filter { it.settled || now - it.last < FORMING_DAYS * DAY_MS }

    /** Aynı özelliği anlatanları birleştirir (sayıları toplanmaz; büyüğü kalır) ve sınırlar. */
    fun tidy(traits: List<Trait>, now: Long): List<Trait> {
        val merged = ArrayList<Trait>()
        for (t in expire(traits, now)) {
            val i = merged.indexOfFirst { same(it.text, t.text) }
            if (i < 0) {
                merged.add(t)
            } else {
                val a = merged[i]
                merged[i] = (if (t.count > a.count) t else a).copy(
                    first = minOf(a.first, t.first), last = maxOf(a.last, t.last), settled = a.settled || t.settled,
                )
            }
        }
        return cap(merged)
    }

    fun cap(traits: List<Trait>): List<Trait> {
        val settled = traits.filter { it.settled }.sortedByDescending { it.last }.take(MAX_SETTLED)
        val forming = traits.filter { !it.settled }.sortedByDescending { it.last }.take(MAX_FORMING)
        // Özgün sırayı koru.
        return traits.filter { t -> settled.any { it === t } || forming.any { it === t } }
    }

    fun settled(traits: List<Trait>): List<Trait> = traits.filter { it.settled }
    fun forming(traits: List<Trait>): List<Trait> = traits.filter { !it.settled }
}
