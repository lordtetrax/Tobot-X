package com.tobot.x.data

import android.content.Context
import com.tobot.x.core.ChatDays
import com.tobot.x.core.ChatMsg
import com.tobot.x.core.Role
import org.json.JSONObject
import java.io.File

/**
 * Sohbet kaydı: her gün ayrı bir dosya ("chats/2026-12-09.jsonl"), her satır bir JSON nesnesi. Yalnızca telefonda durur.
 * Sohbetin adı o günün tarihidir; gün gece 00:00'da değişir.
 */
class ChatLog(context: Context) {
    private val dir = File(context.filesDir, "chats")

    init {
        dir.mkdirs()
    }

    /** Gün anahtarı doğrulanır; dosya adına başka bir şey giremez. */
    private fun file(day: String): File {
        require(ChatDays.isKey(day)) { "geçersiz gün" }
        return File(dir, "$day.jsonl")
    }

    @Synchronized
    fun append(day: String, msg: ChatMsg) {
        val line = JSONObject().put("r", code(msg.role)).put("x", msg.text).put("t", msg.time).put("m", msg.model)
        file(day).appendText(line.toString() + "\n")
    }

    @Synchronized
    fun day(day: String): List<ChatMsg> = read(file(day))

    @Synchronized
    fun recent(day: String, limit: Int): List<ChatMsg> = read(file(day)).takeLast(limit)

    /** Mesajı olan günler, en yeniden eskiye. */
    @Synchronized
    fun days(): List<String> =
        (dir.listFiles() ?: emptyArray()).map { it.name.removeSuffix(".jsonl") }
            .filter { ChatDays.isKey(it) && File(dir, "$it.jsonl").length() > 0L }
            .sortedDescending()

    /** Her günün (not olmayan) mesaj sayısı. */
    @Synchronized
    fun counts(): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        for (key in days()) out[key] = ChatDays.count(read(file(key)))
        return out
    }

    /** Günün son kullanıcı mesajından sonrasını siler; o mesajın metnini döndürür. */
    @Synchronized
    fun truncateToLastUser(day: String): String? {
        val target = file(day)
        if (!target.exists()) return null
        val parsed = target.readLines().map { it to parse(it) }
        val index = parsed.indexOfLast { it.second?.role == Role.USER }
        if (index < 0) return null
        target.writeText(parsed.take(index + 1).joinToString("") { it.first + "\n" })
        return parsed[index].second?.text
    }

    @Synchronized
    fun delete(day: String) {
        file(day).delete()
    }

    @Synchronized
    fun clearAll() {
        (dir.listFiles() ?: emptyArray()).forEach { it.delete() }
    }

    @Synchronized
    fun isEmpty(day: String): Boolean = !file(day).exists() || file(day).length() == 0L

    private fun read(target: File): List<ChatMsg> {
        if (!target.exists()) return emptyList()
        return target.readLines().mapNotNull { parse(it) }
    }

    private fun code(role: Role): String = when (role) {
        Role.USER -> "u"
        Role.X -> "t"
        Role.NOTE -> "n"
    }

    private fun parse(line: String): ChatMsg? {
        if (line.isBlank()) return null
        return try {
            val o = JSONObject(line)
            val role = when (o.optString("r")) {
                "u" -> Role.USER
                "t" -> Role.X
                "n" -> Role.NOTE
                else -> return null
            }
            ChatMsg(role, o.optString("x"), o.optLong("t"), o.optString("m"))
        } catch (e: Exception) {
            null
        }
    }
}
