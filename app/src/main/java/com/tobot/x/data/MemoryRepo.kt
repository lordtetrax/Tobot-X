package com.tobot.x.data

import com.tobot.x.core.Fact
import com.tobot.x.core.MemoryLogic
import com.tobot.x.core.Secrets

/** Hafıza: çekirdek dosyasının içinde, yalnızca telefonda. Şifre, kod, kimlik ve kart bilgisi kaydedilmez. */
class MemoryRepo(private val core: CoreFile) {
    fun facts(): List<Fact> = core.load().memories

    /** false: kaydedilmedi (gizli bilgi içeriyor ya da boş). */
    fun add(key: String, value: String): Boolean {
        if (Secrets.unstorable("$key $value")) return false
        var saved = false
        core.update { c ->
            val after = MemoryLogic.upsert(c.memories, key, value, System.currentTimeMillis())
            saved = after !== c.memories
            c.copy(memories = after)
        }
        return saved
    }

    fun forget(query: String): List<Fact> {
        var removed: List<Fact> = emptyList()
        core.update { c ->
            val (kept, gone) = MemoryLogic.forget(c.memories, query)
            removed = gone
            c.copy(memories = kept)
        }
        return removed
    }

    fun delete(fact: Fact) {
        core.update { c -> c.copy(memories = c.memories.filterNot { it.key == fact.key && it.value == fact.value }) }
    }

    fun clear() {
        core.update { it.copy(memories = emptyList()) }
    }
}
