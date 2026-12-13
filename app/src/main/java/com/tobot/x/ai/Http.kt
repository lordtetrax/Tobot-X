package com.tobot.x.ai

import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Kullanıcıya olduğu gibi söylenebilecek Türkçe hata mesajı taşıyan hatalar. */
open class UserFacingError(message: String) : IOException(message)

/** Model, ilk cevap parçasını süresi içinde göndermedi (bekleme bekçisi bağlantıyı kesti). */
class SlowError(message: String) : IOException(message)

/** [body]: sunucunun ham hata gövdesi (kota ayrıntıları burada gelir). */
class HttpError(val code: Int, message: String, val body: String = "") : IOException(message)

internal fun enc(text: String): String = URLEncoder.encode(text, "UTF-8")

/** JSON null değerini "null" yazısına çevirmeyen okuma. */
internal fun JSONObject.str(name: String): String = if (!has(name) || isNull(name)) "" else optString(name)

// Ana iş parçacığında soket kapatmak yasak olabilir; ayrı iş parçacığında kapatılır.
internal fun closeAsync(value: HttpURLConnection?) {
    if (value == null) return
    Thread {
        try {
            value.disconnect()
        } catch (e: Exception) {
            // Zaten kapalı.
        }
    }.start()
}

/** Akan bir isteği dışarıdan durdurmak için tutamaç. */
class StreamHandle {
    @Volatile
    var cancelled = false
        private set

    @Volatile
    private var connection: HttpURLConnection? = null

    internal fun attach(value: HttpURLConnection?) {
        connection = value
        if (cancelled) closeAsync(value)
    }

    fun cancel() {
        cancelled = true
        closeAsync(connection)
    }
}

object Http {
    private const val AGENT = "X-Android/0.4 (personal assistant)"
    private const val LIMIT = 2_000_000

    /** Yönlendirmeleri izlemez; 2xx dışındakiler [HttpError] olur. Çalışma iş parçacığında çağrılmalıdır. */
    fun send(
        url: String,
        method: String = "GET",
        headers: Map<String, String> = emptyMap(),
        body: ByteArray? = null,
        contentType: String? = null,
        readTimeout: Int = 45_000,
    ): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = readTimeout
            connection.instanceFollowRedirects = false
            connection.requestMethod = method
            connection.setRequestProperty("User-Agent", AGENT)
            for ((name, value) in headers) connection.setRequestProperty(name, value)
            if (body != null) {
                connection.doOutput = true
                if (contentType != null) connection.setRequestProperty("Content-Type", contentType)
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                val text = connection.errorStream?.let { read(it) }.orEmpty()
                throw HttpError(code, errorText(text), text)
            }
            return read(connection.inputStream)
        } finally {
            connection.disconnect()
        }
    }

    fun json(
        url: String,
        headers: Map<String, String>,
        body: JSONObject? = null,
        readTimeout: Int = 45_000,
    ): JSONObject {
        val text = send(
            url, if (body == null) "GET" else "POST", headers,
            body?.toString()?.toByteArray(Charsets.UTF_8),
            if (body != null) "application/json; charset=utf-8" else null, readTimeout,
        )
        return JSONObject(text)
    }

    /**
     * Sunucu olaylı (SSE) akış gönderir; her tam olay için [onEvent] çağrılır.
     * [handle] iptal edilirse sessizce döner. [firstByteMs] > 0 ise ilk olay bu sürede gelmezse bağlantı kesilir
     * ve [SlowError] fırlatılır (yavaş modelde beklemek yerine diğerine geçilsin).
     */
    fun stream(
        url: String,
        headers: Map<String, String>,
        body: JSONObject,
        handle: StreamHandle,
        readTimeout: Int = 60_000,
        firstByteMs: Long = 0L,
        onEvent: (String) -> Unit,
    ) {
        val connection = URL(url).openConnection() as HttpURLConnection
        handle.attach(connection)
        val fired = AtomicBoolean(false)
        val latch = CountDownLatch(1)
        if (firstByteMs > 0L) {
            val watchdog = Thread {
                try {
                    if (!latch.await(firstByteMs, TimeUnit.MILLISECONDS)) {
                        fired.set(true)
                        closeAsync(connection)
                    }
                } catch (e: InterruptedException) {
                    // Akış zaten bitti.
                }
            }
            watchdog.isDaemon = true
            watchdog.start()
        }
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = readTimeout
            connection.instanceFollowRedirects = false
            connection.requestMethod = "POST"
            connection.setRequestProperty("User-Agent", AGENT)
            connection.setRequestProperty("Accept", "text/event-stream")
            // Sıkıştırma akışı tamponlayabilir; olaylar gelir gelmez görünsün.
            connection.setRequestProperty("Accept-Encoding", "identity")
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            for ((name, value) in headers) connection.setRequestProperty(name, value)
            val bytes = body.toString().toByteArray(Charsets.UTF_8)
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { it.write(bytes) }
            val code = connection.responseCode
            if (code !in 200..299) {
                val text = connection.errorStream?.let { read(it) }.orEmpty()
                throw HttpError(code, errorText(text), text)
            }
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val data = StringBuilder()
                while (true) {
                    val line = reader.readLine() ?: break
                    // Bağlantı hemen kapanmasa bile iptalden sonra gelen olaylar işlenmez.
                    if (handle.cancelled) return
                    if (line.isEmpty()) {
                        if (data.isNotEmpty()) {
                            latch.countDown()
                            onEvent(data.toString())
                            data.setLength(0)
                        }
                    } else if (line.startsWith("data:")) {
                        if (data.isNotEmpty()) data.append('\n')
                        data.append(line.removePrefix("data:").trimStart())
                    }
                }
                if (data.isNotEmpty()) {
                    latch.countDown()
                    onEvent(data.toString())
                }
            }
        } catch (e: IOException) {
            if (handle.cancelled) return
            if (fired.get() && e !is HttpError) throw SlowError("Model zamanında cevap vermedi.")
            throw e
        } finally {
            latch.countDown()
            handle.attach(null)
            connection.disconnect()
        }
    }

    private fun read(stream: InputStream): String = stream.bufferedReader(Charsets.UTF_8).use { reader ->
        val text = StringBuilder()
        val buffer = CharArray(8192)
        while (text.length < LIMIT) {
            val count = reader.read(buffer)
            if (count < 0) break
            text.append(buffer, 0, count)
        }
        text.toString()
    }

    private fun errorText(text: String): String {
        val message = try {
            JSONObject(text).optJSONObject("error")?.str("message").orEmpty()
        } catch (e: Exception) {
            ""
        }
        return message.ifEmpty { text }.take(200)
    }
}
