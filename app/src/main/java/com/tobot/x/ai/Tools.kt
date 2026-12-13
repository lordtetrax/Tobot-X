package com.tobot.x.ai

import com.tobot.x.core.LengthPref
import com.tobot.x.core.Learn
import com.tobot.x.core.TonePref
import com.tobot.x.data.CoreFile
import com.tobot.x.data.MemoryRepo
import org.json.JSONArray
import org.json.JSONObject

/** Aracın kullanıcıdan istediği çalışma zamanı izni: [label] ekranda gösterilir, [permissions] Android izin adlarıdır. */
class PermissionAsk(val label: String, val permissions: List<String>)

/**
 * [response]: modele geri verilen sonuç. [note]: kullanıcıya gösterilen kısa bilgi satırı.
 * [ask]: araç bir izin eksikliği yüzünden çalışmadıysa, kullanıcıya sorulacak izin.
 */
class ToolOutcome(val response: JSONObject, val note: String? = null, val ask: PermissionAsk? = null)

interface Tool {
    val name: String
    fun declaration(): JSONObject
    fun run(args: JSONObject): ToolOutcome
}

/** Modelin çağırabildiği araçların listesi ve çalıştırıcısı. */
class ToolBox(private val tools: List<Tool>) {
    fun declarations(): JSONArray? {
        if (tools.isEmpty()) return null
        val list = JSONArray()
        tools.forEach { list.put(it.declaration()) }
        return JSONArray().put(JSONObject().put("functionDeclarations", list))
    }

    fun run(call: FunctionCall): ToolOutcome {
        val tool = tools.firstOrNull { it.name == call.name }
            ?: return ToolOutcome(JSONObject().put("error", "Bilinmeyen araç: ${call.name}"))
        return try {
            tool.run(call.args)
        } catch (e: Exception) {
            ToolOutcome(JSONObject().put("error", "Araç çalışmadı."))
        }
    }
}

/** Araç parametresi: [type] Gemini şema türü (STRING, INTEGER, BOOLEAN, NUMBER). */
class P(val type: String, val about: String, val options: List<String> = emptyList())

fun pText(about: String, options: List<String> = emptyList()) = P("STRING", about, options)
fun pInt(about: String) = P("INTEGER", about)
fun pNum(about: String) = P("NUMBER", about)
fun pBool(about: String) = P("BOOLEAN", about)

internal fun declare(name: String, description: String, properties: Map<String, P>, required: List<String>): JSONObject {
    val props = JSONObject()
    for ((key, p) in properties) {
        val item = JSONObject().put("type", p.type).put("description", p.about)
        if (p.options.isNotEmpty()) item.put("enum", JSONArray(p.options))
        props.put(key, item)
    }
    val parameters = JSONObject().put("type", "OBJECT").put("properties", props)
    if (required.isNotEmpty()) parameters.put("required", JSONArray(required))
    return JSONObject().put("name", name).put("description", description).put("parameters", parameters)
}

/** Parametresiz araçlar için boş şema. */
internal fun declareEmpty(name: String, description: String): JSONObject =
    JSONObject().put("name", name).put("description", description)

internal fun JSONObject.intOrNull(name: String): Int? =
    if (!has(name) || isNull(name)) null else if (opt(name) is Number) optInt(name) else optString(name).trim().toIntOrNull()

internal fun JSONObject.flag(name: String): Boolean =
    optBoolean(name) || optString(name).trim().equals("true", ignoreCase = true)

class RememberTool(private val memory: MemoryRepo) : Tool {
    override val name = "remember"

    override fun declaration(): JSONObject = declare(
        name,
        "Kullanıcı hakkında kalıcı ve işe yarar bir bilgiyi hafızaya kaydeder. Kullanıcı 'hatırla' dediğinde ya da " +
            "kalıcı bir kişisel bilgi verdiğinde çağır. Şifre, kart, kimlik numarası kaydedilmez.",
        mapOf("key" to pText("Kısa başlık, örneğin 'sevdiği müzik'"), "value" to pText("Bilginin kendisi, tek cümle")),
        listOf("key", "value"),
    )

    override fun run(args: JSONObject): ToolOutcome {
        val key = args.str("key")
        val value = args.str("value")
        return if (memory.add(key, value)) {
            ToolOutcome(JSONObject().put("ok", true), "Hafızaya kaydettim: $key: $value")
        } else {
            ToolOutcome(
                JSONObject().put("ok", false).put("reason", "Gizli bilgi içerdiği ya da boş olduğu için kaydedilmedi."),
                "Bunu hafızaya kaydetmedim (gizli bilgi olabilir).",
            )
        }
    }
}

class ForgetTool(private val memory: MemoryRepo) : Tool {
    override val name = "forget"

    override fun declaration(): JSONObject = declare(
        name,
        "Hafızadan bir bilgiyi siler. Kullanıcı 'unut' ya da 'sil' dediğinde çağır.",
        mapOf("query" to pText("Silinecek bilgiyi anlatan sözcükler, örneğin 'kedi'")),
        listOf("query"),
    )

    override fun run(args: JSONObject): ToolOutcome {
        val removed = memory.forget(args.str("query"))
        val note = if (removed.isEmpty()) null
        else "Hafızadan sildim: " + removed.joinToString("; ") { "${it.key}: ${it.value}" }
        return ToolOutcome(JSONObject().put("removed", removed.size), note)
    }
}

/** Kullanıcının adı/hitabı, cevap uzunluğu ve ton tercihi: sohbette öğrenilir, burada kaydedilir. */
class ProfileTool(private val core: CoreFile) : Tool {
    override val name = "set_profile"

    override fun declaration(): JSONObject = declare(
        name,
        "Kullanıcının kendini tanıttığı ad ya da hitap şeklini, cevap uzunluğu veya ton tercihini kaydeder. " +
            "Kullanıcı 'ben Ali', 'bana abi de', 'daha kısa yaz', 'şakacı ol' gibi bir şey söylediğinde çağır. " +
            "Yalnızca kullanıcının açıkça söylediğini kaydet; tahmin etme.",
        mapOf(
            "address" to pText("Kullanıcıya nasıl hitap edileceği (ad ya da hitap), yoksa boş bırak"),
            "length" to pText("Cevap uzunluğu tercihi", listOf("short", "long", "auto")),
            "tone" to pText("Ton tercihi", listOf("joking", "serious", "mixed")),
        ),
        emptyList(),
    )

    override fun run(args: JSONObject): ToolOutcome {
        val address = Learn.cleanAddress(args.str("address"))
        val length = when (args.str("length").lowercase()) {
            "short" -> LengthPref.SHORT
            "long" -> LengthPref.LONG
            "auto" -> LengthPref.AUTO
            else -> null
        }
        val tone = when (args.str("tone").lowercase()) {
            "joking" -> TonePref.JOKING
            "serious" -> TonePref.SERIOUS
            "mixed" -> TonePref.MIXED
            else -> null
        }
        if (address.isEmpty() && length == null && tone == null) {
            return ToolOutcome(JSONObject().put("ok", false).put("reason", "Kaydedilecek bir şey yok ya da geçersiz."))
        }
        core.update { c ->
            var user = c.user
            if (address.isNotEmpty()) user = user.copy(address = address)
            if (length != null) user = user.copy(length = length)
            if (tone != null) user = user.copy(tone = tone)
            c.copy(user = user)
        }
        val note = if (address.isNotEmpty()) "Sana “$address” diye hitap edeceğim." else "Tercihini kaydettim."
        return ToolOutcome(JSONObject().put("ok", true), note)
    }
}
