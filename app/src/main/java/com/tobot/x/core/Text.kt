package com.tobot.x.core

import java.util.Locale

/** Bir sözcüğün yazıldığı hali ve eşleştirmede kullanılan sade hali. */
data class Word(val raw: String, val key: String)

object Tr {
    val locale: Locale = Locale.forLanguageTag("tr-TR")

    fun lower(text: String): String = text.lowercase(locale)

    /** Küçük harfe çevirir ve Türkçe harfleri sadeleştirir: "Günaydın" -> "gunaydin". */
    fun fold(text: String): String {
        val out = StringBuilder(text.length)
        for (c in lower(text)) {
            out.append(
                when (c) {
                    'ç' -> 'c'
                    'ğ' -> 'g'
                    'ı', 'î' -> 'i'
                    'ö' -> 'o'
                    'ş' -> 's'
                    'ü', 'û' -> 'u'
                    'â' -> 'a'
                    else -> c
                }
            )
        }
        return out.toString()
    }

    /** Kesme işaretinden sonraki eki atar, noktalamayı siler. Sayı içindeki ':' ve '.' kalır. */
    fun key(word: String): String {
        val base = word.trim('\'', '"', '’', '‘', '“', '”').split('\'', '’', '‘', '`', '´').first()
        val folded = fold(base)
        val out = StringBuilder()
        for ((i, c) in folded.withIndex()) {
            val insideNumber = (c == ':' || c == '.') && i > 0 && i < folded.lastIndex &&
                folded[i - 1].isDigit() && folded[i + 1].isDigit()
            if (c.isLetterOrDigit() || insideNumber) out.append(c)
        }
        return out.toString()
    }

    fun words(text: String): List<Word> =
        text.split(Regex("\\s+")).filter { it.isNotBlank() }
            .map { Word(it, key(it)) }.filter { it.key.isNotEmpty() }

    /** "Saat kaç?" -> "saat kac" */
    fun flat(text: String): String = words(text).joinToString(" ") { it.key }

    /** Sözcükleri özgün yazımlarıyla birleştirir, kenardaki noktalamayı temizler. */
    fun join(words: List<Word>): String =
        words.joinToString(" ") { it.raw }.trim(',', '.', '!', '?', ':', ';', '"', ' ', '-')

    fun distance(a: String, b: String): Int {
        if (a == b) return 0
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(current[j - 1] + 1, previous[j] + 1, previous[j - 1] + cost)
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[b.length]
    }
}
