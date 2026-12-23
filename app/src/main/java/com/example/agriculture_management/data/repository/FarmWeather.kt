package com.example.agriculture_management.data.repository

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

internal data class WeatherPlace(val name: String, val latitude: Double, val longitude: Double) {
    fun toJson() = JSONObject().put("name", name).put("lat", latitude).put("lon", longitude)

    companion object {
        fun fromJson(obj: JSONObject) = WeatherPlace(obj.getString("name"), obj.getDouble("lat"), obj.getDouble("lon"))
    }
}

internal data class FarmWeather(
    val temperature: Int,
    val humidity: Int,
    val wind: Int,
    val rain: Int?,
    val code: Int,
    val fetchedAt: Long
) {
    fun toJson() = JSONObject().put("temperature", temperature).put("humidity", humidity)
        .put("wind", wind).put("rain", rain ?: JSONObject.NULL).put("code", code).put("fetchedAt", fetchedAt)

    companion object {
        fun fromJson(obj: JSONObject) = FarmWeather(
            obj.getInt("temperature"), obj.getInt("humidity"), obj.getInt("wind"),
            if (obj.isNull("rain")) null else obj.getInt("rain"), obj.getInt("code"), obj.getLong("fetchedAt")
        )
    }
}

internal object OpenMeteoWeather {
    suspend fun search(query: String): List<WeatherPlace> {
        val uri = Uri.parse("https://geocoding-api.open-meteo.com/v1/search").buildUpon()
            .appendQueryParameter("name", query.trim())
            .appendQueryParameter("count", "6")
            .appendQueryParameter("language", "vi")
            .build()
        val places = get(uri).optJSONArray("results") ?: return emptyList()
        return List(places.length()) { index ->
            val place = places.getJSONObject(index)
            val name = listOf(place.getString("name"), place.optString("admin1"), place.optString("country"))
                .filter { it.isNotBlank() }.distinct().joinToString(", ")
            WeatherPlace(name, place.getDouble("latitude"), place.getDouble("longitude"))
        }
    }

    suspend fun forecast(place: WeatherPlace): FarmWeather {
        val uri = Uri.parse("https://api.open-meteo.com/v1/forecast").buildUpon()
            .appendQueryParameter("latitude", place.latitude.toString())
            .appendQueryParameter("longitude", place.longitude.toString())
            .appendQueryParameter("current", "temperature_2m,relative_humidity_2m,wind_speed_10m,weather_code")
            .appendQueryParameter("daily", "precipitation_probability_max")
            .appendQueryParameter("timezone", "auto")
            .appendQueryParameter("forecast_days", "1")
            .build()
        val response = get(uri)
        val current = response.getJSONObject("current")
        val rain = response.optJSONObject("daily")?.optJSONArray("precipitation_probability_max")
        return FarmWeather(
            temperature = kotlin.math.round(current.getDouble("temperature_2m")).toInt(),
            humidity = current.getInt("relative_humidity_2m"),
            wind = kotlin.math.round(current.getDouble("wind_speed_10m")).toInt(),
            rain = if (rain == null || rain.isNull(0)) null else rain.getInt(0),
            code = current.getInt("weather_code"),
            fetchedAt = System.currentTimeMillis()
        )
    }

    private suspend fun get(uri: Uri): JSONObject = withContext(Dispatchers.IO) {
        val connection = URL(uri.toString()).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 7000
            connection.readTimeout = 7000
            connection.setRequestProperty("Accept", "application/json")
            JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }
}
