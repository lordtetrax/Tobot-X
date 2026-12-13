package com.tobot.x.ui

import android.app.Activity
import android.os.Bundle
import com.tobot.x.ai.Brain
import com.tobot.x.core.MemoryLogic

/** X'in hafızası: kaydettiği bilgileri görme ve silme. Zihin Çekirdeği'nin bir parçasıdır. */
class MemoryActivity : Activity() {
    private lateinit var page: Page

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Brain.init(this)
        page = Page(this)
        setContentView(page.root)
        build()
    }

    private fun build() {
        page.clear()
        page.header("Hafıza")
        val facts = Brain.memory.facts()
        if (facts.isEmpty()) {
            page.note("Henüz bir şey kaydetmedim. Bana \"şunu hatırla\" demen yeterli.")
            return
        }
        page.note("${facts.size} kayıt. X seni tanıdıkça burası dolar; istediğini silebilirsin.")
        for (fact in facts) {
            val text = MemoryLogic.render(listOf(fact), 400).removePrefix("- ")
            page.row(text, "Sil") {
                Brain.memory.delete(fact)
                build()
            }
        }
        page.button("Hepsini sil") {
            confirmDialog(this, "Hafızadaki tüm kayıtlar silinsin mi?", "Sil") {
                Brain.memory.clear()
                build()
            }
        }
    }
}
