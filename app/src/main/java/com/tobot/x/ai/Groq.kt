package com.tobot.x.ai

import com.tobot.x.core.Line
import org.json.JSONArray
import org.json.JSONObject

/** Yedek sağlayıcı: yalnızca düz metin sohbet, araç yok, akış yok. */
object Groq {
    private const val BASE = "https://api.groq.com/openai/v1"
    private fun auth(key: String) = mapOf("Authorization" to "Bearer $key")
    private val notChat = listOf("whisper", "tts", "guard", "embed", "orpheus", "image", "audio", "live")

    fun listModels(key: String): List<String> {
        val data = Http.json("$BASE/models", auth(key)).getJSONArray("data")
        return (0 until data.length()).map { data.getJSONObject(it).getString("id") }
            .filter { id -> notChat.none { id.contains(it, ignoreCase = true) } }.sorted()
    }

    /** Varsa GPT-OSS, yoksa listedeki ilk model. */
    fun preferred(models: List<String>): String? =
        listOf("openai/gpt-oss-120b", "openai/gpt-oss-20b").firstOrNull { it in models } ?: models.firstOrNull()

    fun chat(key: String, model: String, system: String, lines: List<Line>): String {
        val messages = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        for (line in lines) {
            messages.put(JSONObject().put("role", if (line.fromUser) "user" else "assistant").put("content", line.text))
        }
        fun body(strict: Boolean): JSONObject {
            val o = JSONObject().put("model", model).put("messages", messages)
                .put("temperature", 0.7).put("max_completion_tokens", 1200)
            if (strict && model.startsWith("openai/gpt-oss")) o.put("reasoning_effort", "low")
            return o
        }
        val response = try {
            Http.json("$BASE/chat/completions", auth(key), body(true))
        } catch (e: HttpError) {
            if (e.code != 400) throw e
            Http.json("$BASE/chat/completions", auth(key), body(false))
        }
        return response.getJSONArray("choices").getJSONObject(0).getJSONObject("message").str("content")
    }
}
