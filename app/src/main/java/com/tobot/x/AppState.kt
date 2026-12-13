package com.tobot.x

/** Uygulamanın bir ekranı şu an görünür mü? Arka plandan etkinlik başlatma kararında kullanılır. */
object AppState {
    @Volatile
    var visible = false
}
