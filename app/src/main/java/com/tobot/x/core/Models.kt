package com.tobot.x.core

enum class Tier { LIGHT, STRONG }

/**
 * Model adları koda sabitlenmez: Google'dan gelen listeden ada ve sürüm numarasına bakılarak seçilir.
 * Sıra yalnızca bir başlangıçtır; kullanıcı ayarlardan istediği modeli sabitleyebilir.
 */
object ModelPick {
    private val skip = listOf(
        "embed", "tts", "image", "audio", "live", "aqa", "imagen", "veo", "robotics", "computer-use", "dialog", "transcribe",
        "omni",
    )
    private val proName = Regex("(^|[-_])pro($|[-_])", RegexOption.IGNORE_CASE)
    private val number = Regex("(\\d+(?:\\.\\d+)?)")
    private val sizeName = Regex("(\\d+)b")

    fun usable(ids: List<String>): List<String> =
        ids.filter { id -> skip.none { id.contains(it, ignoreCase = true) } }.distinct()

    /** "gemini-3.5-flash-lite" -> 3.5; "...-latest" takma adları en yeni sayılır; tarih gibi büyük sayılar sürüm değildir. */
    fun version(id: String): Double {
        if (id.contains("latest", ignoreCase = true)) return 50.0
        val found = number.find(id)?.value?.toDoubleOrNull() ?: return 0.0
        return if (found > 20.0) 0.0 else found
    }

    fun isLite(id: String) = id.contains("lite", ignoreCase = true)
    fun isGemma(id: String) = id.startsWith("gemma", ignoreCase = true)
    fun isPro(id: String) = proName.containsMatchIn(id)

    private fun isPreview(id: String) = id.contains("preview", ignoreCase = true) || id.contains("-exp", ignoreCase = true)

    private fun score(id: String): Double = version(id) * 100.0 - (if (isPreview(id)) 8.0 else 0.0)

    private fun size(id: String): Int = sizeName.find(id.lowercase())?.groupValues?.get(1)?.toIntOrNull() ?: 0

    /**
     * Denenecek modellerin sırası. Hafif tur: Flash-Lite, Gemma, sonra güçlüler. Güçlü tur: en yeni güçlü model,
     * sonra hafifler. "Pro" modeller ücretsiz katmanda genelde yoktur; en sona konur.
     */
    fun chain(tier: Tier, all: List<String>, preferred: String): List<String> {
        val ids = usable(all)
        val lite = ids.filter { isLite(it) && !isGemma(it) }.sortedByDescending { score(it) }
        val gemma = ids.filter { isGemma(it) }
            .sortedWith(compareByDescending<String> { version(it) }.thenByDescending { size(it) })
        val pro = ids.filter { isPro(it) && !isGemma(it) && !isLite(it) }.sortedByDescending { score(it) }
        val strong = ids.filter { it !in lite && it !in gemma && it !in pro }.sortedByDescending { score(it) }
        val order = when (tier) {
            Tier.LIGHT -> lite + gemma + strong + pro
            Tier.STRONG -> strong + lite + gemma + pro
        }
        val first = ids.firstOrNull { it == preferred }
        return (listOfNotNull(first) + order).distinct()
    }

    fun pick(tier: Tier, all: List<String>, preferred: String): String? = chain(tier, all, preferred).firstOrNull()

    /**
     * Web araçları (Google Arama dayanağı, URL bağlamı) için sıra: Gemini Flash ailesi, önce hafifler, sonra yeni sürüm önce.
     * Gemma, Pro ve adında "flash" geçmeyen modeller dışarıda kalır. Önizleme sürümler yalnızca başka seçenek yoksa kullanılır.
     * Ücretsiz katmanda arama dayanağı olmayabilir; bunu cevaplardan öğrenip aracı kapatan Brain'dir, burada eleme yapılmaz.
     */
    fun webChain(all: List<String>): List<String> {
        val flash = usable(all).filter {
            it.startsWith("gemini", ignoreCase = true) && it.contains("flash", ignoreCase = true) && !isPro(it)
        }
        val stable = flash.filter { !isPreview(it) }
        val pool = stable.ifEmpty { flash }
        return pool.sortedWith(compareByDescending<String> { isLite(it) }.thenByDescending { score(it) }.thenBy { it })
    }

    /** Hafif modeller arasında JSON modunu kabul edenler (Gemma kabul etmez): öğrenme turu için. */
    fun jsonChain(all: List<String>, preferred: String): List<String> = chain(Tier.LIGHT, all, preferred).filter { !isGemma(it) }
}

/** Cevabın yoğunluğuna göre hafif ya da güçlü modeli seçen basit kural. Ek istek harcamaz. */
object Router {
    private val heavy = listOf(
        "kod", "analiz", "karsilastir", "planla", "ozetle", "cevir", "hesapla", "acikla", "detay", "strateji",
        "proje", "odev", "rapor", "makale", "algoritma", "fonksiyon", "tasarla", "cozum", "ispat", "senaryo",
        "hikaye", "siir", "mantik", "optimiz", "arastir", "incele", "yorumla",
    )

    fun wantsStrong(text: String): Boolean {
        if (text.length > 300) return true
        if (text.contains("```") || text.count { it == '\n' } >= 4) return true
        val words = Tr.words(text).map { it.key }
        val hits = heavy.count { stem -> words.any { it.startsWith(stem) } }
        return hits >= 2 || (hits >= 1 && text.length > 60)
    }
}
