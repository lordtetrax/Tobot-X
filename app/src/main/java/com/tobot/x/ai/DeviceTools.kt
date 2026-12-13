package com.tobot.x.ai

import android.Manifest
import android.content.Context
import com.tobot.x.actions.CalendarClient
import com.tobot.x.actions.Notify
import com.tobot.x.actions.PhoneActions
import com.tobot.x.actions.Reminders
import com.tobot.x.actions.WeatherClient
import com.tobot.x.core.AppMatcher
import com.tobot.x.core.CalendarLogic
import com.tobot.x.core.ReminderLogic
import com.tobot.x.core.Repeat
import com.tobot.x.core.Secrets
import com.tobot.x.core.TimeArgs
import com.tobot.x.core.WeatherLogic
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime

private fun fail(text: String): ToolOutcome = ToolOutcome(JSONObject().put("ok", false).put("error", text))

private fun needs(text: String, label: String, vararg permissions: String): ToolOutcome =
    ToolOutcome(
        JSONObject().put("ok", false).put("error", text).put("izin_istendi", label),
        null, PermissionAsk(label, permissions.toList()),
    )

private fun repeatWords(repeat: Repeat): String = when (repeat) {
    Repeat.DAILY -> " (her gün)"
    Repeat.WEEKLY -> " (her hafta)"
    Repeat.NONE -> ""
}

/** Hatırlatıcı ya da alarm kurar. */
class SetReminderTool(private val context: Context, private val reminders: Reminders) : Tool {
    override val name = "set_reminder"

    override fun declaration(): JSONObject = declare(
        name,
        "Hatırlatıcı ya da alarm kurar. Kullanıcı 'hatırlat', 'alarm kur', '10 dakika sonra uyandır' dediğinde çağır. " +
            "Zamanı ya tarih ve saat (date, time) ya da şu andan itibaren dakika (in_minutes) olarak ver. " +
            "Saat söylenmediyse uydurma, kullanıcıya sor. Tarih verilmezse bugün alınır (saat geçmişse yarın). " +
            "X'in kendi alarmıdır; telefonun saat uygulamasına dokunmaz.",
        mapOf(
            "text" to pText("Ne hatırlatılacağı, kısa. Salt alarm için boş bırakılabilir"),
            "date" to pText("Tarih, YYYY-MM-DD ('bugün' ya da 'yarın' da olur). Verilmezse bugün"),
            "time" to pText("Saat, 24 saatlik HH:mm, örneğin 08:30"),
            "in_minutes" to pInt("Şu andan itibaren kaç dakika sonra. Verilirse date ve time yok sayılır"),
            "repeat" to pText("Tekrar", listOf("none", "daily", "weekly")),
            "kind" to pText("alarm: uyandırma gibi çalan alarm; reminder: hatırlatma", listOf("reminder", "alarm")),
        ),
        emptyList(),
    )

    override fun run(args: JSONObject): ToolOutcome {
        val now = ZonedDateTime.now()
        val resolved = TimeArgs.resolve(
            args.str("date").ifEmpty { null }, args.str("time").ifEmpty { null }, args.intOrNull("in_minutes"), now,
        )
        val at = resolved.at ?: return fail(resolved.error ?: "Zaman anlaşılamadı.")
        // Bildirim izni yoksa alarm çaldığında görünmez; kurmadan önce izin istenir (izinden sonra istek yeniden denenir).
        if (!Notify.canPost(context)) {
            return needs(
                "Bildirim izni yok; hatırlatıcı çaldığında görünemez. Kullanıcıdan izin istendi, henüz kurulmadı.",
                "Bildirimler", Manifest.permission.POST_NOTIFICATIONS,
            )
        }
        val alarm = args.str("kind") == "alarm"
        val text = args.str("text").trim().ifEmpty { if (alarm) "Alarm" else "Hatırlatıcı" }
        val repeat = Repeat.of(args.str("repeat"))
        val reminder = reminders.add(text, at, repeat, alarm)
        val whenText = TimeArgs.describe(at, now)
        val response = JSONObject().put("ok", true).put("id", reminder.id).put("zaman", whenText).put("tekrar", repeat.code)
        if (resolved.rolled) response.put("not", "Saat bugün için geçmişti; yarına kuruldu.")
        val label = if (alarm) "Alarm" else "Hatırlatıcı"
        val detail = if (text == "Alarm" || text == "Hatırlatıcı") "" else " — $text"
        return ToolOutcome(response, "$label kuruldu: $whenText${repeatWords(repeat)}$detail")
    }
}

class ListRemindersTool(private val reminders: Reminders) : Tool {
    override val name = "list_reminders"

    override fun declaration(): JSONObject = declareEmpty(name, "Kurulu hatırlatıcı ve alarmları listeler.")

    override fun run(args: JSONObject): ToolOutcome {
        val now = ZonedDateTime.now()
        val array = JSONArray()
        for (r in reminders.list().take(20)) {
            array.put(
                JSONObject().put("id", r.id).put("metin", r.text).put("zaman", TimeArgs.describe(r.at, now))
                    .put("tür", if (r.alarm) "alarm" else "hatırlatıcı").put("tekrar", r.repeat.code),
            )
        }
        return ToolOutcome(JSONObject().put("ok", true).put("sayı", array.length()).put("liste", array))
    }
}

class CancelReminderTool(private val reminders: Reminders) : Tool {
    override val name = "cancel_reminder"

    override fun declaration(): JSONObject = declare(
        name,
        "Kurulu bir hatırlatıcıyı ya da alarmı siler. Kullanıcı 'iptal et', 'sil' dediğinde çağır. " +
            "Önce list_reminders ile bakabilirsin; birden çok eşleşme varsa hangisi olduğunu kullanıcıya sor.",
        mapOf(
            "query" to pText("Silinecek hatırlatıcıyı anlatan sözcükler"),
            "id" to pInt("Listeden bilinen kimlik"),
            "all" to pBool("true: hepsini sil (yalnızca kullanıcı 'hepsini' derse)"),
        ),
        emptyList(),
    )

    override fun run(args: JSONObject): ToolOutcome {
        val all = reminders.list()
        if (args.flag("all")) {
            val gone = reminders.remove(all.map { it.id }.toSet())
            return ToolOutcome(JSONObject().put("ok", true).put("silinen", gone.size), if (gone.isEmpty()) null else "${gone.size} hatırlatıcıyı sildim.")
        }
        val id = args.intOrNull("id")
        val found = if (id != null) all.filter { it.id == id } else ReminderLogic.find(all, args.str("query"))
        val now = ZonedDateTime.now()
        return when {
            found.isEmpty() -> fail("Eşleşen hatırlatıcı bulunamadı.")
            found.size > 1 -> {
                val options = JSONArray()
                found.take(8).forEach { options.put(JSONObject().put("id", it.id).put("metin", it.text).put("zaman", TimeArgs.describe(it.at, now))) }
                ToolOutcome(JSONObject().put("ok", false).put("error", "Birden çok eşleşme var; kullanıcıya hangisi olduğunu sor.").put("eşleşenler", options))
            }
            else -> {
                val gone = reminders.remove(setOf(found[0].id))
                ToolOutcome(JSONObject().put("ok", gone.isNotEmpty()), "Sildim: ${found[0].text} (${TimeArgs.describe(found[0].at, now)})")
            }
        }
    }
}

/** Takvime etkinlik ekler. Kalıcı bir değişiklik olduğu için kullanıcı onayı olmadan eklemez. */
class AddCalendarEventTool(private val calendar: CalendarClient) : Tool {
    override val name = "calendar_add"

    override fun declaration(): JSONObject = declare(
        name,
        "Telefonun takvimine etkinlik ekler. Kalıcı bir değişikliktir: kullanıcı etkinliği eklememi açıkça istediyse ya da " +
            "özetini onayladıysa user_confirmed=true ver; yoksa false ver, ben özeti döndürürüm, sen de kullanıcıya " +
            "'ekleyeyim mi?' diye sor. Tarih ya da saat söylenmediyse uydurma, sor.",
        mapOf(
            "title" to pText("Etkinlik başlığı"),
            "date" to pText("Tarih, YYYY-MM-DD ('bugün' ya da 'yarın' da olur)"),
            "time" to pText("Başlangıç saati, 24 saatlik HH:mm (tüm gün etkinliğinde boş)"),
            "duration_minutes" to pInt("Süre, dakika; varsayılan 60"),
            "all_day" to pBool("Tüm gün sürüyorsa true"),
            "place" to pText("Yer, varsa"),
            "user_confirmed" to pBool("Kullanıcı eklemeyi açıkça istedi ya da onayladı mı?"),
        ),
        listOf("title", "date", "user_confirmed"),
    )

    override fun run(args: JSONObject): ToolOutcome {
        val title = args.str("title").trim().take(120)
        if (title.isEmpty()) return fail("Etkinlik başlığı yok.")
        val now = ZonedDateTime.now()
        val zone = now.zone
        val allDay = args.flag("all_day")
        val start: Long
        val end: Long
        if (allDay) {
            val day = TimeArgs.parseDate(args.str("date"), now.toLocalDate())
                ?: return fail("Tarih anlaşılamadı: \"${args.str("date")}\". 'YYYY-MM-DD' biçimi kullan.")
            if (day.isBefore(now.toLocalDate())) return fail("Bu tarih geçmişte kalmış. Kullanıcıya doğru tarihi sor.")
            start = day.atStartOfDay(zone).toInstant().toEpochMilli()
            end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        } else {
            val resolved = TimeArgs.resolve(args.str("date").ifEmpty { null }, args.str("time").ifEmpty { null }, null, now)
            val at = resolved.at ?: return fail(resolved.error ?: "Zaman anlaşılamadı.")
            if (resolved.rolled) return fail("Bu saat bugün için geçmişte kalmış. Kullanıcıya hangi gün olduğunu sor.")
            val minutes = (args.intOrNull("duration_minutes") ?: 60).coerceIn(5, 24 * 60)
            start = at
            end = at + minutes * 60_000L
        }
        val place = args.str("place").trim().take(80)
        val summary = (if (allDay) "${TimeArgs.describe(start, now).substringBeforeLast(' ')} (tüm gün)" else TimeArgs.describe(start, now)) +
            " — $title" + (if (place.isNotEmpty()) " ($place)" else "")
        if (!args.flag("user_confirmed")) {
            return ToolOutcome(
                JSONObject().put("ok", false).put("onay_gerekli", true).put("özet", summary)
                    .put("talimat", "Kullanıcıya bu özeti göster ve ekleyeyim mi diye sor. Onaylayınca user_confirmed=true ile yeniden çağır."),
            )
        }
        if (!calendar.hasWrite()) {
            return needs(
                "Takvim izni yok. Kullanıcıdan izin istendi; izin verilince istek yeniden denenecek.",
                "Takvim", Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR,
            )
        }
        val id = try {
            calendar.add(title, start, end, allDay, place, zone)
        } catch (e: SecurityException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
        if (id == null) return fail("Takvime eklenemedi; telefonda yazılabilir bir takvim bulunamadı ya da sağlayıcı reddetti.")
        return ToolOutcome(JSONObject().put("ok", true).put("özet", summary), "Takvime ekledim: $summary")
    }
}

class ReadCalendarTool(private val calendar: CalendarClient) : Tool {
    override val name = "calendar_read"

    override fun declaration(): JSONObject = declare(
        name,
        "Telefonun takviminden etkinlikleri okur. Kullanıcı 'bugün/yarın/bu hafta neler var', 'takvimimde ne var' dediğinde çağır.",
        mapOf(
            "date" to pText("Başlangıç tarihi, YYYY-MM-DD ('bugün' ya da 'yarın' da olur). Verilmezse bugün"),
            "days" to pInt("Kaç gün (1-14); varsayılan 1"),
        ),
        emptyList(),
    )

    override fun run(args: JSONObject): ToolOutcome {
        if (!calendar.hasRead()) {
            return needs("Takvim izni yok. Kullanıcıdan izin istendi; izin verilince istek yeniden denenecek.", "Takvim", Manifest.permission.READ_CALENDAR)
        }
        val now = ZonedDateTime.now()
        val today = now.toLocalDate()
        val from = TimeArgs.parseDate(args.str("date"), today) ?: today
        val days = (args.intOrNull("days") ?: 1).coerceIn(1, 14)
        val to = from.plusDays(days - 1L)
        val events = try {
            calendar.read(from, to, now.zone)
        } catch (e: SecurityException) {
            return fail("Takvime erişilemedi.")
        }
        return ToolOutcome(
            JSONObject().put("ok", true).put("başlangıç", from.toString()).put("bitiş", to.toString())
                .put("sayı", events.size).put("etkinlikler", CalendarLogic.toModel(events, now.zone, today)),
        )
    }
}

class OpenAppTool(private val phone: PhoneActions) : Tool {
    override val name = "open_app"

    override fun declaration(): JSONObject = declare(
        name,
        "Telefondaki bir uygulamayı açar. Kullanıcı 'şunu aç' dediğinde çağır.",
        mapOf("name" to pText("Uygulamanın adı, kullanıcının söylediği gibi")),
        listOf("name"),
    )

    override fun run(args: JSONObject): ToolOutcome {
        val query = args.str("name").trim()
        if (query.isEmpty()) return fail("Uygulama adı yok.")
        val app = AppMatcher.best(phone.apps(), query) ?: return fail("\"$query\" adında bir uygulama bulamadım.")
        return when (phone.openApp(app)) {
            PhoneActions.LaunchResult.OPENED -> ToolOutcome(JSONObject().put("ok", true).put("açılan", app.label))
            PhoneActions.LaunchResult.NOTIFIED -> ToolOutcome(
                JSONObject().put("ok", true).put("açılan", app.label)
                    .put("not", "Arka plandayım; açılmazsa bildirime dokunmak gerekir. Açıldığını kesin söyleme."),
            )
            PhoneActions.LaunchResult.FAILED -> fail("${app.label} açılamadı.")
        }
    }
}

class PlayMediaTool(private val phone: PhoneActions) : Tool {
    override val name = "play_media"

    override fun declaration(): JSONObject = declare(
        name,
        "Müzik ya da video açar: müzik için kullanıcının müzik uygulamasında (yoksa YouTube Music'te), video için YouTube'da arama başlatır.",
        mapOf(
            "kind" to pText("music ya da video", listOf("music", "video")),
            "query" to pText("Şarkı, sanatçı ya da video adı"),
        ),
        listOf("kind", "query"),
    )

    override fun run(args: JSONObject): ToolOutcome {
        val query = args.str("query").trim().take(120)
        if (query.isEmpty()) return fail("Ne açılacağı belirtilmedi.")
        val video = args.str("kind") == "video"
        val opened: String
        val result: PhoneActions.LaunchResult
        if (video) {
            opened = "YouTube"
            result = phone.youtubeSearch(query)
        } else {
            val app = phone.musicApp()
            if (app != null) {
                opened = app.label
                result = phone.playMusic(app, query)
            } else {
                opened = "YouTube Music"
                result = phone.youtubeMusicSearch(query)
            }
        }
        if (result == PhoneActions.LaunchResult.FAILED) return fail("$opened açılamadı.")
        val response = JSONObject().put("ok", true).put("açılan", opened)
            .put("not", "Arama isteği gönderildi; çalmaya başlayıp başlamadığını doğrulayamam, kesin 'çalıyor' deme.")
        if (result == PhoneActions.LaunchResult.NOTIFIED) response.put("bildirim", "Arka plandayım; açılmazsa bildirime dokunmak gerekir.")
        return ToolOutcome(response)
    }
}

class WeatherTool : Tool {
    override val name = "get_weather"

    override fun declaration(): JSONObject = declare(
        name,
        "Bir şehir için güncel hava durumu ve 3 günlük tahmini getirir. Şehri bilmiyorsan (hafızada da yoksa) kullanıcıya sor.",
        mapOf("city" to pText("Şehir adı, örneğin 'Ankara'")),
        listOf("city"),
    )

    override fun run(args: JSONObject): ToolOutcome {
        return try {
            val weather = WeatherClient.fetch(args.str("city"))
            ToolOutcome(JSONObject().put("ok", true).put("hava", WeatherLogic.toModelJson(weather, LocalDate.now())))
        } catch (e: UserFacingError) {
            fail(e.message.orEmpty())
        } catch (e: IOException) {
            fail("Hava durumu servisine ulaşılamadı.")
        }
    }
}

/** Web araması ve sayfa okuma için arka uç: Gemini'nin Google Arama dayanağı ve URL bağlamı. */
class WebAnswer(val text: String, val sources: List<Gemini.Source>, val error: String? = null)

interface WebAccess {
    fun search(query: String): WebAnswer
    fun read(url: String, question: String): WebAnswer
}

private fun sourcesJson(sources: List<Gemini.Source>): JSONArray {
    val array = JSONArray()
    sources.take(6).forEach { array.put(JSONObject().put("başlık", it.title).put("adres", it.url)) }
    return array
}

private fun sourcesNote(prefix: String, sources: List<Gemini.Source>): String =
    if (sources.isEmpty()) prefix else prefix + " Kaynaklar: " + sources.take(4).joinToString(", ") { it.title }

class WebSearchTool(private val web: WebAccess) : Tool {
    override val name = "web_search"

    override fun declaration(): JSONObject = declare(
        name,
        "İnternette arama yapar: güncel haber, fiyat, maç sonucu, hava dışı güncel bilgi, bilmediğin ya da değişmiş olabilecek bir şey. " +
            "Dönen cevabı kendi cümlelerinle özetle; kaynakları ve bulamadığın kısmı dürüstçe söyle.",
        mapOf("query" to pText("Arama sorusu, kısa ve açık")),
        listOf("query"),
    )

    override fun run(args: JSONObject): ToolOutcome {
        val query = args.str("query").trim().take(300)
        if (query.isEmpty()) return fail("Arama sorusu boş.")
        if (Secrets.containsSecretValue(query)) return fail("Gizli bir değer (şifre, kart, kimlik numarası vb.) içeren metin internette aranmaz.")
        val answer = web.search(query)
        if (answer.error != null) return fail(answer.error)
        return ToolOutcome(
            JSONObject().put("ok", true).put("cevap", answer.text.take(3500)).put("kaynaklar", sourcesJson(answer.sources)),
            sourcesNote("Web'de aradım.", answer.sources),
        )
    }
}

class ReadUrlTool(private val web: WebAccess) : Tool {
    override val name = "read_url"
    private val credentials = Regex("^https?://[^/?#]*@", RegexOption.IGNORE_CASE)

    override fun declaration(): JSONObject = declare(
        name,
        "Verilen web sayfasını okur ve isteneni çıkarır (özet, belirli bilgi). Kullanıcı bir bağlantı paylaşıp özetlemeni istediğinde çağır.",
        mapOf("url" to pText("https ile başlayan tam adres"), "question" to pText("Sayfadan ne istendiği; boşsa kısa özet")),
        listOf("url"),
    )

    override fun run(args: JSONObject): ToolOutcome {
        val url = args.str("url").trim()
        val valid = (url.startsWith("https://") || url.startsWith("http://")) && url.length <= 500 &&
            url.none { it.isWhitespace() } && !credentials.containsMatchIn(url)
        if (!valid) return fail("Geçerli bir web adresi değil.")
        val question = args.str("question").trim().take(300)
        if (Secrets.containsSecretValue(url) || Secrets.containsSecretValue(question)) {
            return fail("Gizli bir değer içeren metin gönderilmez.")
        }
        val answer = web.read(url, question)
        if (answer.error != null) return fail(answer.error)
        return ToolOutcome(
            JSONObject().put("ok", true).put("cevap", answer.text.take(3500)).put("kaynaklar", sourcesJson(answer.sources)),
            sourcesNote("Sayfayı okudum.", answer.sources),
        )
    }
}
