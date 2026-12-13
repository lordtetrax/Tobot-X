package com.tobot.x.core

import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

data class Place(val name: String, val country: String, val lat: Double, val lon: Double)

data class DayForecast(val date: String, val code: Int, val min: Double, val max: Double, val rainChance: Int?)

data class Weather(
    val place: String,
    val temp: Double,
    val feels: Double,
    val code: Int,
    val wind: Double,
    val days: List<DayForecast>,
)

/** Open-Meteo cevaplarını okur ve Türkçe metne çevirir. Ağ işi [com.tobot.x.actions.WeatherClient]'tadır. */
object WeatherLogic {
    const val GEOCODE = "https://geocoding-api.open-meteo.com/v1/search"
    const val FORECAST = "https://api.open-meteo.com/v1/forecast"

    fun geocodeUrl(city: String): String =
        "$GEOCODE?name=${java.net.URLEncoder.encode(city.trim(), "UTF-8")}&count=1&language=tr&format=json"

    fun forecastUrl(place: Place): String =
        "$FORECAST?latitude=${place.lat}&longitude=${place.lon}" +
            "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
            "&timezone=auto&forecast_days=3"

    /** WMO hava durumu kodu -> Türkçe kısa açıklama. */
    fun describe(code: Int): String = when (code) {
        0 -> "açık"
        1 -> "çoğunlukla açık"
        2 -> "parçalı bulutlu"
        3 -> "kapalı"
        45, 48 -> "sisli"
        51 -> "hafif çiseleme"
        53 -> "çiseleme"
        55 -> "yoğun çiseleme"
        56, 57 -> "dondurucu çiseleme"
        61 -> "hafif yağmurlu"
        63 -> "yağmurlu"
        65 -> "şiddetli yağmurlu"
        66, 67 -> "dondurucu yağmur"
        71 -> "hafif karlı"
        73 -> "karlı"
        75 -> "yoğun karlı"
        77 -> "kar taneli"
        80 -> "hafif sağanak"
        81 -> "sağanak"
        82 -> "şiddetli sağanak"
        85, 86 -> "kar sağanağı"
        95 -> "gök gürültülü fırtına"
        96, 99 -> "dolulu fırtına"
        else -> "değişken"
    }

    fun parsePlace(json: JSONObject): Place? {
        val list = json.optJSONArray("results") ?: return null
        val first = list.optJSONObject(0) ?: return null
        val name = first.optString("name")
        if (name.isEmpty() || !first.has("latitude") || !first.has("longitude")) return null
        return Place(name, first.optString("country"), first.optDouble("latitude"), first.optDouble("longitude"))
    }

    fun parseForecast(place: Place, json: JSONObject): Weather? {
        val current = json.optJSONObject("current") ?: return null
        if (!current.has("temperature_2m")) return null
        val daily = json.optJSONObject("daily")
        val days = ArrayList<DayForecast>()
        if (daily != null) {
            val dates = daily.optJSONArray("time")
            val codes = daily.optJSONArray("weather_code")
            val maxes = daily.optJSONArray("temperature_2m_max")
            val mins = daily.optJSONArray("temperature_2m_min")
            val rain = daily.optJSONArray("precipitation_probability_max")
            if (dates != null) {
                for (i in 0 until dates.length()) {
                    val chance = if (rain != null && i < rain.length() && !rain.isNull(i)) rain.optInt(i) else null
                    days.add(
                        DayForecast(
                            dates.optString(i),
                            codes?.optInt(i) ?: 0,
                            mins?.optDouble(i) ?: 0.0,
                            maxes?.optDouble(i) ?: 0.0,
                            chance,
                        ),
                    )
                }
            }
        }
        val label = if (place.country.isNotEmpty() && place.country != place.name) "${place.name}, ${place.country}" else place.name
        return Weather(
            label, current.optDouble("temperature_2m"), current.optDouble("apparent_temperature", current.optDouble("temperature_2m")),
            current.optInt("weather_code"), current.optDouble("wind_speed_10m"), days,
        )
    }

    private fun deg(value: Double): String = "${value.roundToInt()}°"

    private val dayLabel = DateTimeFormatter.ofPattern("EEEE", Tr.locale)

    fun dayName(date: String, today: LocalDate): String {
        val d = try {
            LocalDate.parse(date)
        } catch (e: Exception) {
            return date
        }
        return when (java.time.temporal.ChronoUnit.DAYS.between(today, d)) {
            0L -> "bugün"
            1L -> "yarın"
            else -> d.format(dayLabel)
        }
    }

    /** Tek satır: "Ankara: 8°, parçalı bulutlu. Bugün 3°–11°, yağış ihtimali %20." */
    fun oneLine(w: Weather, today: LocalDate): String {
        val b = StringBuilder()
        b.append(w.place).append(": ").append(deg(w.temp)).append(", ").append(describe(w.code)).append('.')
        val first = w.days.firstOrNull()
        if (first != null) {
            b.append(' ').append(dayName(first.date, today).replaceFirstChar { it.titlecase(Tr.locale) }).append(' ')
                .append(deg(first.min)).append("–").append(deg(first.max))
            if (first.rainChance != null && first.rainChance > 0) b.append(", yağış ihtimali %").append(first.rainChance)
            b.append('.')
        }
        return b.toString()
    }

    /** Modele verilen sonuç. */
    fun toModelJson(w: Weather, today: LocalDate): JSONObject {
        val days = org.json.JSONArray()
        for (d in w.days) {
            val item = JSONObject().put("gün", dayName(d.date, today)).put("tarih", d.date).put("durum", describe(d.code))
                .put("en_düşük", d.min.roundToInt()).put("en_yüksek", d.max.roundToInt())
            if (d.rainChance != null) item.put("yağış_ihtimali_yüzde", d.rainChance)
            days.put(item)
        }
        return JSONObject().put("yer", w.place).put("şu_an_sıcaklık", w.temp.roundToInt())
            .put("hissedilen", w.feels.roundToInt()).put("durum", describe(w.code))
            .put("rüzgar_kmh", w.wind.roundToInt()).put("günler", days)
    }
}
