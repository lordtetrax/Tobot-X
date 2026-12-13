package com.tobot.x.actions

import com.tobot.x.ai.Http
import com.tobot.x.ai.UserFacingError
import com.tobot.x.core.Weather
import com.tobot.x.core.WeatherLogic

/** Open-Meteo'dan hava durumu: önce şehir adı koordinata çevrilir, sonra tahmin alınır. Çalışma iş parçacığında çağrılmalıdır. */
object WeatherClient {
    fun fetch(city: String): Weather {
        val name = city.trim()
        if (name.isEmpty()) throw UserFacingError("Şehir belirtilmedi.")
        val place = WeatherLogic.parsePlace(Http.json(WeatherLogic.geocodeUrl(name), emptyMap(), readTimeout = 15_000))
            ?: throw UserFacingError("\"$name\" diye bir yer bulamadım.")
        return WeatherLogic.parseForecast(place, Http.json(WeatherLogic.forecastUrl(place), emptyMap(), readTimeout = 15_000))
            ?: throw UserFacingError("Hava durumu alınamadı.")
    }
}
