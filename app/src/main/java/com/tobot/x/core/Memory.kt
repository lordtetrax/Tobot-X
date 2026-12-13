package com.tobot.x.core

data class Fact(val key: String, val value: String, val updated: Long)

object MemoryLogic {
    private const val MAX_FACTS = 200
    private val filler = setOf(
        "benim", "bunu", "sunu", "olan", "seyi", "sey", "artik", "her", "ilgili", "hakkinda", "hakkimdaki",
        "hakkimda", "oldugunu", "oldugumu", "ile", "icin", "gibi", "diye", "bir", "ve", "ama", "bana",
    )

    /** Aynı başlık ya da aynı değer varsa yenisi onun yerine geçer; kopya oluşmaz. */
    fun upsert(facts: List<Fact>, key: String, value: String, now: Long): List<Fact> {
        val cleanKey = key.trim().take(60)
        val cleanValue = value.trim().take(240)
        if (cleanKey.isEmpty() || cleanValue.isEmpty()) return facts
        val flatKey = Tr.flat(cleanKey)
        val flatValue = Tr.flat(cleanValue)
        val others = facts.filterNot { Tr.flat(it.key) == flatKey || Tr.flat(it.value) == flatValue }
        return (listOf(Fact(cleanKey, cleanValue, now)) + others).take(MAX_FACTS)
    }

    /** Sorgudaki bütün anlamlı sözcükleri içeren kayıtlar silinir. (kalanlar, silinenler) */
    fun forget(facts: List<Fact>, query: String): Pair<List<Fact>, List<Fact>> {
        val stems = stems(query)
        if (stems.isEmpty()) return facts to emptyList()
        val (removed, kept) = facts.partition { matches("${it.key} ${it.value}", stems) }
        return kept to removed
    }

    fun stems(query: String): List<String> = Tr.words(query).map { it.key }
        .filter { it !in filler && !it.startsWith("bilgi") }
        .map { if (it.length > 5) it.dropLast(2) else it }
        .filter { it.length >= 3 }

    fun matches(text: String, stems: List<String>): Boolean {
        val words = Tr.flat(text).split(' ')
        return stems.all { stem -> words.any { wordMatches(it, stem) } }
    }

    /** "kedimin" kökü "kedim" olsa da kayıttaki "kedi" ile eşleşsin. */
    private fun wordMatches(word: String, stem: String): Boolean {
        if (word.startsWith(stem)) return true
        val shortest = if (stem.length <= 5) 3 else 4
        return word.length >= shortest && stem.startsWith(word)
    }

    fun render(facts: List<Fact>, maxChars: Int): String {
        val out = StringBuilder()
        for (fact in facts) {
            val line = if (Tr.flat(fact.value).startsWith(Tr.flat(fact.key))) "- ${fact.value}\n"
            else "- ${fact.key}: ${fact.value}\n"
            if (out.length + line.length > maxChars) break
            out.append(line)
        }
        return out.toString().trim()
    }
}

/** Şifre, doğrulama kodu, kart, kimlik ve hesap numarası süzgeci. */
object Secrets {
    private val phrases = listOf(
        "sifre", "parola", "pin kodu", "cvv", "cvc", "dogrulama kodu", "onay kodu", "guvenlik kodu",
        "kimlik numara", "tc kimlik", "kart numara", "iban",
    )
    private val apiKey = Regex("(gsk_[A-Za-z0-9]{20,}|AIza[0-9A-Za-z_\\-]{30,}|sk-[A-Za-z0-9_\\-]{20,})")
    private val iban = Regex("TR\\d{24}")
    private val digitRun = Regex("\\d(?:[ \\-]?\\d)+")
    private val codeContext = setOf("dogrulama", "onay", "guvenlik", "sms", "aktivasyon", "giris")

    fun mentionsSecret(text: String): Boolean {
        val flat = " " + Tr.flat(text)
        return phrases.any { phrase -> flat.contains(" $phrase") && !(phrase == "sifre" && flat.contains(" sifrele")) }
    }

    /** Metinde gerçekten bir gizli değer var mı? Varsa metin hiçbir sağlayıcıya gönderilmez. */
    fun containsSecretValue(text: String): Boolean {
        if (apiKey.containsMatchIn(text)) return true
        if (iban.containsMatchIn(text.uppercase(java.util.Locale.ROOT).replace(" ", ""))) return true
        for (match in digitRun.findAll(text)) {
            val digits = match.value.filter { it.isDigit() }
            if (digits.length in 13..19 && luhn(digits)) return true
            if (digits.length == 11 && identityNumber(digits)) return true
        }
        val keys = Tr.words(text).map { it.key }
        for (i in keys.indices) {
            val key = keys[i]
            val trigger = (key.startsWith("sifre") && !key.startsWith("sifrele")) || key.startsWith("parola") ||
                key == "pin" || (i > 0 && keys[i - 1] in codeContext && key.startsWith("kod"))
            if (!trigger) continue
            if ((i + 1..i + 4).any { j -> keys.getOrNull(j)?.let { it.length >= 3 && it.all(Char::isDigit) } == true }) {
                return true
            }
        }
        return false
    }

    fun unstorable(text: String): Boolean = mentionsSecret(text) || containsSecretValue(text)

    private fun luhn(digits: String): Boolean {
        var sum = 0
        for ((i, c) in digits.reversed().withIndex()) {
            var d = c - '0'
            if (i % 2 == 1) {
                d *= 2
                if (d > 9) d -= 9
            }
            sum += d
        }
        return sum % 10 == 0
    }

    private fun identityNumber(digits: String): Boolean {
        if (digits[0] == '0') return false
        val d = digits.map { it - '0' }
        val tenth = ((d[0] + d[2] + d[4] + d[6] + d[8]) * 7 - (d[1] + d[3] + d[5] + d[7])).mod(10)
        return d[9] == tenth && d[10] == d.take(10).sum() % 10
    }
}
