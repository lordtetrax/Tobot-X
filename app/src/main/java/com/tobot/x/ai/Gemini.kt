package com.tobot.x.ai

import org.json.JSONArray
import org.json.JSONObject

class FunctionCall(val name: String, val args: JSONObject)

/** Bir model turunun sonucu. [parts] araç turunda modelin cevabı olarak aynen geri gönderilir (imzalar dahil). */
class Turn(
    val text: String,
    val calls: List<FunctionCall>,
    val parts: JSONArray,
    val finish: String,
    val blocked: String,
)

object Gemini {
    /** Testlerde yerel sunucuya yönlendirilebilsin diye değiştirilebilir. */
    internal var base = "https://generativelanguage.googleapis.com/v1beta"
    private fun auth(key: String) = mapOf("x-goog-api-key" to key)

    /** generateContent destekleyen model adları ("models/" öneki olmadan). */
    fun listModels(key: String): List<String> {
        val data = Http.json("$base/models?pageSize=1000", auth(key)).getJSONArray("models")
        return (0 until data.length()).map { data.getJSONObject(it) }
            .filter { it.optJSONArray("supportedGenerationMethods")?.toString()?.contains("generateContent") == true }
            .map { it.getString("name").removePrefix("models/") }
            .sorted()
    }

    fun content(role: String, text: String): JSONObject =
        JSONObject().put("role", role).put("parts", JSONArray().put(JSONObject().put("text", text)))

    /**
     * Akan istek. Metin parçaları geldikçe [onText] çağrılır. [inlineSystem]: sistem yönergesini
     * ayrı alan yerine ilk kullanıcı mesajının başına koyar (bazı modeller ayrı alanı kabul etmez).
     */
    fun stream(
        key: String,
        model: String,
        system: String,
        contents: JSONArray,
        tools: JSONArray?,
        inlineSystem: Boolean,
        handle: StreamHandle,
        firstByteMs: Long,
        onText: (String) -> Unit,
    ): Turn {
        val body = JSONObject()
        if (inlineSystem) {
            body.put("contents", withSystemInline(system, contents))
        } else {
            body.put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            body.put("contents", contents)
        }
        if (tools != null && tools.length() > 0) body.put("tools", tools)

        val text = StringBuilder()
        val calls = ArrayList<FunctionCall>()
        val parts = JSONArray()
        var finish = ""
        var blocked = ""
        val url = "$base/models/${enc(model)}:streamGenerateContent?alt=sse"
        Http.stream(url, auth(key), body, handle, firstByteMs = firstByteMs) { event ->
            val json = JSONObject(event)
            val error = json.optJSONObject("error")
            if (error != null) throw HttpError(error.optInt("code", 500), error.str("message"), event)
            val reason = json.optJSONObject("promptFeedback")?.str("blockReason").orEmpty()
            if (reason.isNotEmpty()) blocked = reason
            val candidate = json.optJSONArray("candidates")?.optJSONObject(0)
            if (candidate != null) {
                val ended = candidate.str("finishReason")
                if (ended.isNotEmpty()) finish = ended
                val list = candidate.optJSONObject("content")?.optJSONArray("parts")
                if (list != null) {
                    for (i in 0 until list.length()) {
                        val part = list.getJSONObject(i)
                        val call = part.optJSONObject("functionCall")
                        if (call != null) {
                            calls.add(FunctionCall(call.str("name"), call.optJSONObject("args") ?: JSONObject()))
                            parts.put(part)
                        } else if (part.optBoolean("thought")) {
                            // Düşünce özetleri gösterilmez ve geri gönderilmez.
                        } else if (part.has("text")) {
                            val chunk = part.str("text")
                            if (chunk.isNotEmpty()) {
                                text.append(chunk)
                                onText(chunk)
                            }
                            addText(parts, part, chunk)
                        }
                    }
                }
            }
        }
        return Turn(text.toString(), calls, parts, finish, blocked)
    }


    class Source(val title: String, val url: String)

    /** Akışsız tek seferlik üretimin sonucu. [sources]: arama dayanağı olarak dönen siteler. */
    class Generated(val text: String, val sources: List<Source>, val finish: String, val blocked: String)

    /**
     * Akışsız tek istek: özet/öğrenme turu (JSON modu), web araması (google_search) ve sayfa okuma (url_context) için.
     * [schema] verilirse cevap JSON olarak istenir. [tools]: örneğin [{"google_search":{}}].
     */
    fun generate(
        key: String,
        model: String,
        system: String,
        user: String,
        tools: JSONArray? = null,
        schema: JSONObject? = null,
        inlineSystem: Boolean = false,
        timeoutMs: Int = 40_000,
    ): Generated {
        val contents = JSONArray().put(content("user", user))
        val body = JSONObject()
        if (inlineSystem) {
            body.put("contents", withSystemInline(system, contents))
        } else {
            body.put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            body.put("contents", contents)
        }
        if (tools != null && tools.length() > 0) body.put("tools", tools)
        // Sıcaklık gönderilmez: Gemini 3 serisinde Google varsayılan değeri önerir; düşük sıcaklık döngüye ve kötü sonuca yol açabilir.
        if (schema != null) {
            body.put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("responseSchema", schema))
        }
        val json = Http.json("$base/models/${enc(model)}:generateContent", auth(key), body, timeoutMs)
        val blocked = json.optJSONObject("promptFeedback")?.str("blockReason").orEmpty()
        val candidate = json.optJSONArray("candidates")?.optJSONObject(0)
        val text = StringBuilder()
        val list = candidate?.optJSONObject("content")?.optJSONArray("parts")
        if (list != null) {
            for (i in 0 until list.length()) {
                val part = list.optJSONObject(i) ?: continue
                if (part.optBoolean("thought")) continue
                if (part.has("text")) text.append(part.str("text"))
            }
        }
        val sources = ArrayList<Source>()
        val chunks = candidate?.optJSONObject("groundingMetadata")?.optJSONArray("groundingChunks")
        if (chunks != null) {
            for (i in 0 until chunks.length()) {
                val web = chunks.optJSONObject(i)?.optJSONObject("web") ?: continue
                val title = web.str("title")
                val url = web.str("uri")
                if (title.isNotEmpty() && sources.none { it.title == title }) sources.add(Source(title, url))
            }
        }
        return Generated(text.toString().trim(), sources, candidate?.str("finishReason").orEmpty(), blocked)
    }

    /** Yalnızca metin taşıyan art arda parçaları birleştirir; imza gibi ek alanlı parçaları olduğu gibi korur. */
    private fun addText(parts: JSONArray, part: JSONObject, chunk: String) {
        val plain = part.length() == 1
        val last = if (parts.length() > 0) parts.optJSONObject(parts.length() - 1) else null
        if (plain && last != null && last.length() == 1 && last.has("text")) {
            last.put("text", last.str("text") + chunk)
        } else {
            parts.put(if (plain) JSONObject().put("text", chunk) else part)
        }
    }

    private fun withSystemInline(system: String, contents: JSONArray): JSONArray {
        val copy = JSONArray(contents.toString())
        val note = "[Sistem yönergesi]\n$system\n[Yönerge sonu]\n\n"
        for (i in 0 until copy.length()) {
            val item = copy.getJSONObject(i)
            if (item.optString("role") != "user") continue
            val parts = item.optJSONArray("parts") ?: continue
            for (j in 0 until parts.length()) {
                val part = parts.getJSONObject(j)
                if (part.has("text")) {
                    part.put("text", note + part.str("text"))
                    return copy
                }
            }
        }
        val first = JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", note)))
        val out = JSONArray().put(first)
        for (i in 0 until copy.length()) out.put(copy.getJSONObject(i))
        return out
    }
}
