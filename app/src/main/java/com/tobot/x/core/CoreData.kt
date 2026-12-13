package com.tobot.x.core

import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Random

enum class LengthPref { SHORT, LONG, AUTO }
enum class TonePref { JOKING, SERIOUS, MIXED }

/** Kullanıcı profili katmanı: hitap, cevap uzunluğu ve ton. Sohbette öğrenilir. */
data class UserProfile(
    val address: String = "",
    val length: LengthPref = LengthPref.AUTO,
    val tone: TonePref = TonePref.MIXED,
)

/**
 * Kişilik özelliği: X'in kullanıcıyla yaşayarak edindiği bir alışkanlık ya da gözlem.
 * [count]: kaç ayrı günde gözlendi. [settled]: oturdu (açıkça söylendi ya da en az iki günde gözlendi).
 * [day]: son gözlenen gün ("2026-12-09"); aynı gün tekrar sayılmaz.
 */
data class Trait(val text: String, val count: Int, val first: Long, val last: Long, val settled: Boolean, val day: String = "")

/** Bir günün sohbet özeti; ayrıntısı [Recap]'te. */
data class DaySummary(val key: String, val text: String, val count: Int, val at: Long, val rolled: Boolean)

/** Çekirdekteki her listenin ve metnin üst sınırı. İçe aktarılan dosya da bu sınırlara indirilir. */
object Limits {
    const val FACT_KEY = 60
    const val FACT_VALUE = 240
    const val TRAIT = 140
    const val SUMMARY = 3000
    const val DAY_SUMMARY = 700
    const val ADDRESS = 40
    const val MAX_FACTS = 200
    const val MAX_TRAITS = 24
    const val MAX_DAYS = 400

    /** Denetim karakterlerini siler (satır sonu bırakılır), boşlukları kırpar, sınırlar. */
    fun clip(text: String, max: Int): String {
        val clean = text.filter { it == '\n' || !it.isISOControl() }.trim()
        return if (clean.length > max) clean.take(max).trimEnd() else clean
    }
}

/**
 * Zihin çekirdeği: X'in taşınabilir ruhu. Kimlik, renk, kullanıcı profili, hafıza, kişilik ve özetler tek dosyada durur;
 * hangi yapay zekâ sağlayıcısının kullanıldığından bağımsızdır. API anahtarı hiçbir zaman buraya girmez.
 */
data class CoreData(
    val id: String,
    val name: String,
    val species: String,
    val born: Long,
    /** Çekirdeğin ışıma rengi (ARGB). 0: henüz seçilmedi. */
    val color: Int,
    val user: UserProfile,
    val memories: List<Fact>,
    val traits: List<Trait>,
    /** Eski günlerin birleştirilmiş uzun dönem özeti. */
    val summary: String,
    val days: List<DaySummary>,
    /** Öğrenme turu yapılmış son gün ("2026-12-09"); boş: hiç yapılmadı. */
    val learned: String,
) {
    companion object {
        private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

        /** "TBX-7KQ2-M9XA" biçiminde benzersiz kimlik kodu. */
        fun newId(random: Random = SecureRandom()): String {
            fun group() = (1..4).map { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("")
            return "${Core.ID_PREFIX}-${group()}-${group()}"
        }

        fun create(now: Long): CoreData =
            CoreData(newId(), Core.NAME, Core.SPECIES, now, 0, UserProfile(), emptyList(), emptyList(), "", emptyList(), "")
    }
}

object CoreJson {
    private const val VERSION = 2

    fun toJson(c: CoreData): String {
        val memories = JSONArray()
        c.memories.forEach { memories.put(JSONObject().put("k", it.key).put("v", it.value).put("t", it.updated)) }
        val traits = JSONArray()
        c.traits.forEach {
            traits.put(
                JSONObject().put("x", it.text).put("n", it.count).put("f", it.first).put("l", it.last)
                    .put("s", it.settled).put("d", it.day),
            )
        }
        val days = JSONArray()
        c.days.forEach {
            days.put(JSONObject().put("d", it.key).put("s", it.text).put("n", it.count).put("t", it.at).put("r", it.rolled))
        }
        val user = JSONObject()
            .put("address", c.user.address).put("length", c.user.length.name).put("tone", c.user.tone.name)
        return JSONObject()
            .put("v", VERSION).put("id", c.id)
            .put("identity", JSONObject().put("name", c.name).put("species", c.species).put("born", c.born).put("color", c.color))
            .put("user", user).put("memories", memories).put("traits", traits)
            .put("summary", c.summary).put("days", days).put("learned", c.learned)
            .toString()
    }

    /** Okunamayan ya da bozuk metinde null döner. Alanlar sınırlara indirilir; gizli değer içeren hafıza kayıtları atılır. */
    fun fromJson(text: String): CoreData? {
        return try {
            val root = JSONObject(text)
            val id = Limits.clip(root.optString("id"), 24)
            if (id.isEmpty()) return null
            val identity = root.optJSONObject("identity") ?: JSONObject()
            val u = root.optJSONObject("user") ?: JSONObject()

            val memories = ArrayList<Fact>()
            val list = root.optJSONArray("memories")
            if (list != null) {
                for (i in 0 until list.length()) {
                    if (memories.size >= Limits.MAX_FACTS) break
                    val item = list.optJSONObject(i) ?: continue
                    val key = Limits.clip(item.optString("k"), Limits.FACT_KEY)
                    val value = Limits.clip(item.optString("v"), Limits.FACT_VALUE)
                    if (key.isEmpty() || value.isEmpty() || Secrets.unstorable("$key $value")) continue
                    memories.add(Fact(key, value, item.optLong("t")))
                }
            }

            val traits = ArrayList<Trait>()
            val tl = root.optJSONArray("traits")
            if (tl != null) {
                for (i in 0 until tl.length()) {
                    if (traits.size >= Limits.MAX_TRAITS) break
                    val item = tl.optJSONObject(i) ?: continue
                    val trait = Limits.clip(item.optString("x"), Limits.TRAIT)
                    if (trait.isEmpty() || Secrets.unstorable(trait)) continue
                    traits.add(
                        Trait(
                            trait, item.optInt("n", 1).coerceIn(1, 999), item.optLong("f"), item.optLong("l"),
                            item.optBoolean("s"), Limits.clip(item.optString("d"), 10),
                        ),
                    )
                }
            }

            val days = ArrayList<DaySummary>()
            val dl = root.optJSONArray("days")
            if (dl != null) {
                for (i in 0 until dl.length()) {
                    if (days.size >= Limits.MAX_DAYS) break
                    val item = dl.optJSONObject(i) ?: continue
                    val key = item.optString("d")
                    if (!ChatDays.isKey(key)) continue
                    val summary = Limits.clip(item.optString("s"), Limits.DAY_SUMMARY)
                    days.add(DaySummary(key, summary, item.optInt("n"), item.optLong("t"), item.optBoolean("r")))
                }
            }

            val learned = root.optString("learned").let { if (ChatDays.isKey(it)) it else "" }
            val address = Limits.clip(u.optString("address"), Limits.ADDRESS)
            CoreData(
                id = id,
                name = Limits.clip(identity.optString("name", Core.NAME), 24).ifEmpty { Core.NAME },
                species = Limits.clip(identity.optString("species", Core.SPECIES), 24).ifEmpty { Core.SPECIES },
                born = identity.optLong("born"),
                color = identity.optInt("color", 0),
                user = UserProfile(
                    address = if (Secrets.unstorable(address)) "" else address,
                    length = LengthPref.entries.firstOrNull { it.name == u.optString("length") } ?: LengthPref.AUTO,
                    tone = TonePref.entries.firstOrNull { it.name == u.optString("tone") } ?: TonePref.MIXED,
                ),
                memories = memories,
                traits = traits,
                summary = Limits.clip(root.optString("summary"), Limits.SUMMARY),
                days = days,
                learned = learned,
            )
        } catch (e: Exception) {
            null
        }
    }
}
