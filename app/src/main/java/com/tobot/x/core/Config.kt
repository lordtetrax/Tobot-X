package com.tobot.x.core

/**
 * X'e özgü sabitler tek yerde: ad, tür, sürüm, anahtar adları. Ses (0.5) ve ikiz Y (sonra) buradan ayrışacak.
 */
object Core {
    const val NAME = "X"

    /** Tür adı. */
    const val SPECIES = "Tobot"
    const val VERSION = "0.4"
    const val ID_PREFIX = "TBX"

    const val KEY_GEMINI = "gemini"
    const val KEY_GROQ = "groq"
    const val GEMINI_KEY_URL = "https://aistudio.google.com/app/apikey"

    /** Zihin çekirdeği zip dosyasının biçim adı ve sürümü. */
    const val ZIP_FORMAT = "x-mind-core"
    const val ZIP_VERSION = 2

    /** Renk henüz seçilmediğinde çekirdeği çizmek için kullanılan ton (açık mavi). */
    val DEFAULT_COLOR: Int = 0xFF4FC3F7.toInt()

    const val KEY_MISSING =
        "Konuşabilmem için bir Gemini API anahtarı gerekiyor. Ücretsiz alınıyor; nasıl alacağını aşağıdan görebilirsin."
}
