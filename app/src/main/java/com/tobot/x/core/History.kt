package com.tobot.x.core

enum class Role { USER, X, NOTE }

/** [time] her mesajda benzersizdir (Brain yükselen bir sayaç üretir); ekran aynı mesajı iki kez çizmesin diye kimlik görevi görür. */
data class ChatMsg(val role: Role, val text: String, val time: Long, val model: String = "")

/** Sağlayıcıya giden sade konuşma satırı. */
data class Line(val fromUser: Boolean, val text: String)

object History {
    /**
     * Sohbet kaydından modele giden geçmişi kurar: notlar çıkar, ardışık aynı kişinin mesajları birleşir,
     * ilk mesaj kullanıcıdan olur, toplam uzunluk sınırlanır.
     */
    fun build(messages: List<ChatMsg>, maxMessages: Int = 30, maxChars: Int = 12000): List<Line> {
        val recent = messages
            .filter { it.role != Role.NOTE && it.text.isNotBlank() && !Secrets.containsSecretValue(it.text) }
            .takeLast(maxMessages)
        val merged = ArrayList<Line>()
        for (m in recent) {
            val fromUser = m.role == Role.USER
            val last = merged.lastOrNull()
            if (last != null && last.fromUser == fromUser) {
                merged[merged.size - 1] = Line(fromUser, last.text + "\n\n" + m.text)
            } else {
                merged.add(Line(fromUser, m.text))
            }
        }
        while (merged.isNotEmpty() && !merged.first().fromUser) merged.removeAt(0)
        var total = merged.fold(0) { sum, line -> sum + line.text.length }
        while (merged.size > 1 && total > maxChars) {
            total -= merged.removeAt(0).text.length
            while (merged.isNotEmpty() && !merged.first().fromUser) total -= merged.removeAt(0).text.length
        }
        return merged
    }
}
