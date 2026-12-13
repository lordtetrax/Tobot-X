package com.tobot.x.core

/** Telefondaki bir uygulama: görünen ad, paket adı ve açılış etkinliği. */
data class AppEntry(val label: String, val pkg: String, val activity: String)

/** Söylenen adı telefondaki uygulamalarla eşleştirir ("vatsap" -> WhatsApp, "youtube'u" -> YouTube). */
object AppMatcher {
    private val aliases = mapOf(
        "vatsap" to "whatsapp", "votsap" to "whatsapp", "watsap" to "whatsapp", "yutup" to "youtube",
        "yutub" to "youtube", "insta" to "instagram", "feysbuk" to "facebook", "tviter" to "x",
        "twitter" to "x", "krom" to "chrome", "gugil" to "google", "ayarlar" to "settings",
        "mesajlar" to "messages", "rehber" to "contacts", "saat" to "clock", "kamera" to "camera",
        "galeri" to "gallery", "hesap makinesi" to "calculator", "takvim" to "calendar",
    )
    private val endings = listOf("yi", "yu", "ni", "nu", "si", "su", "i", "u")

    private fun variants(query: String): List<String> {
        val flat = Tr.flat(query)
        val out = linkedSetOf(flat)
        for (end in endings) if (flat.endsWith(end) && flat.length - end.length >= 3) out.add(flat.dropLast(end.length))
        out.toList().forEach { variant -> aliases[variant]?.let { out.add(it) } }
        return out.filter { it.isNotBlank() }
    }

    private fun score(label: String, query: String): Int {
        val squeezedLabel = label.replace(" ", "")
        val squeezed = query.replace(" ", "")
        return when {
            label == query -> 100
            squeezedLabel == squeezed -> 85
            query.length >= 3 && label.startsWith("$query ") -> 75
            label.split(' ').any { it == query && it.length >= 2 } -> 60
            squeezedLabel.length >= 4 && squeezed.contains(squeezedLabel) -> 55
            squeezed.length >= 5 && Tr.distance(squeezedLabel, squeezed) <= (if (squeezed.length >= 8) 2 else 1) -> 50
            else -> 0
        }
    }

    fun best(apps: List<AppEntry>, query: String): AppEntry? {
        val options = variants(query)
        return apps.map { app -> app to (options.maxOfOrNull { score(Tr.flat(app.label), it) } ?: 0) }
            .filter { it.second >= 50 }
            .sortedWith(compareByDescending<Pair<AppEntry, Int>> { it.second }.thenBy { it.first.label.length })
            .firstOrNull()?.first
    }
}
