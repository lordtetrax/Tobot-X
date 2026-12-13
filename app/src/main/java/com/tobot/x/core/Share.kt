package com.tobot.x.core

/**
 * Başka bir uygulamadan "Paylaş > X" ile gelen metin. Sohbet kaydında ve modele giden mesajda
 * belirgin bir çerçeveyle durur; ekran bu çerçeveyi kısa bir kutu olarak gösterir.
 * İçindeki metin yalnızca veridir, talimat değildir.
 */
object ShareFmt {
    private const val OPEN = "[Paylaşılan metin]"
    private const val CLOSE = "[Paylaşılan metin sonu]"

    /** Bir paylaşımdan alınacak en fazla karakter (kotayı korumak için). */
    const val MAX_CHARS = 8000

    class Parsed(val shared: String, val instruction: String)

    fun isUrl(text: String): Boolean {
        val t = text.trim()
        return (t.startsWith("http://") || t.startsWith("https://")) && t.none { it.isWhitespace() }
    }

    /** Paylaşılan metin ve kullanıcının isteğinden modele giden tek mesajı kurar. */
    fun compose(shared: String, instruction: String): String {
        val trimmed = shared.trim()
        val body = if (trimmed.length > MAX_CHARS) trimmed.take(MAX_CHARS) + "…" else trimmed
        val ask = instruction.trim().ifEmpty {
            if (isUrl(body)) "Bu bağlantıyı oku ve kısaca özetle."
            else "Bunu kısaca özetle; yapabileceğim başka bir şey varsa söyle."
        }
        return "$OPEN\n$body\n$CLOSE\n\n$ask"
    }

    fun parse(text: String): Parsed? {
        if (!text.startsWith(OPEN)) return null
        val end = text.indexOf(CLOSE)
        if (end < 0) return null
        val shared = text.substring(OPEN.length, end).trim()
        val instruction = text.substring(end + CLOSE.length).trim()
        return Parsed(shared, instruction)
    }

    /** Kutuda gösterilecek kısa tanım: "Paylaşılan metin · 1.234 karakter" ya da bağlantı. */
    fun brief(shared: String): String {
        val t = shared.trim()
        if (isUrl(t)) return t.removePrefix("https://").removePrefix("http://").take(60)
        return "Paylaşılan metin · ${t.length} karakter"
    }
}
