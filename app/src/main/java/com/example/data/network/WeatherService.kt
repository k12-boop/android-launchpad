package com.example.data.network

import com.example.data.model.LocalWeather
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class WeatherService(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .build(),
) {
    private data class GeoPoint(val lat: Double, val lon: Double, val city: String)

    suspend fun fetchByCoords(lat: Double, lon: Double, knownCity: String? = null): LocalWeather =
        withContext(Dispatchers.IO) {
            val weatherUrl =
                "https://api.open-meteo.com/v1/forecast?latitude=${"%.4f".format(lat)}&longitude=${"%.4f".format(lon)}&current=temperature_2m,weather_code,is_day&temperature_unit=fahrenheit"
            val weatherBody = getJson(weatherUrl)
                ?: throw IllegalStateException("Weather service unavailable.")
            val current = weatherBody.optJSONObject("current")
            val tempF = if (current != null && current.has("temperature_2m") && !current.isNull("temperature_2m")) {
                current.optDouble("temperature_2m")
            } else {
                null
            }
            val code = current?.optInt("weather_code", 0) ?: 0
            val isDay = (current?.optInt("is_day", 1) ?: 1) != 0

            val city = knownCity?.takeIf { it.isNotBlank() } ?: reverseGeocode(lat, lon) ?: "Local Area"
            val tempC = tempF?.let { ((it - 32.0) * 5.0 / 9.0) }
            LocalWeather(
                tempF = tempF,
                tempC = tempC,
                condition = mapWeatherCode(code),
                weatherCode = code,
                isDay = isDay,
                city = city,
            )
        }

    suspend fun fetchByQuery(rawQuery: String): LocalWeather = withContext(Dispatchers.IO) {
        val point = geocodeText(rawQuery.trim())
            ?: throw IllegalArgumentException("Could not find location \"$rawQuery\".")
        fetchByCoords(point.lat, point.lon, point.city)
    }

    suspend fun fetchAuto(): LocalWeather = withContext(Dispatchers.IO) {
        val tzId = TimeZone.getDefault().id
        val tzCity = cityFromTimezone(tzId)
        val point = tzCity?.let { geocodeText(it) } ?: GeoPoint(33.4484, -112.074, "Phoenix")
        fetchByCoords(point.lat, point.lon, point.city)
    }

    private fun geocodeText(text: String): GeoPoint? {
        if (text.isBlank()) return null

        // 5-digit US ZIP code
        if (Regex("^\\d{5}$").matches(text)) {
            val zipJson = getJson("https://api.zippopotam.us/us/${encode(text)}")
            val place = zipJson?.optJSONArray("places")?.optJSONObject(0)
            if (place != null) {
                val zLat = place.optString("latitude").toDoubleOrNull()
                val zLon = place.optString("longitude").toDoubleOrNull()
                if (zLat != null && zLon != null) {
                    val placeName = place.optString("place name").trim()
                    val stateAbbr = place.optString("state abbreviation").trim()
                    val label = when {
                        placeName.isNotEmpty() && stateAbbr.isNotEmpty() -> "$placeName, $stateAbbr"
                        placeName.isNotEmpty() -> placeName
                        else -> text
                    }
                    return GeoPoint(zLat, zLon, label)
                }
            }
        }

        val candidates = buildList {
            add(text)
            if (text.contains(",")) add(text.substringBefore(",").trim())
        }
        val qualifier = if (text.contains(",")) text.substringAfter(",").trim().lowercase() else ""

        for (candidate in candidates) {
            if (candidate.isBlank()) continue
            val gJson = getJson(
                "https://geocoding-api.open-meteo.com/v1/search?name=${encode(candidate)}&count=5&language=en&format=json"
            ) ?: continue
            val results = gJson.optJSONArray("results") ?: continue
            if (results.length() == 0) continue

            var best = results.getJSONObject(0)
            if (qualifier.isNotEmpty()) {
                for (i in 0 until results.length()) {
                    val row = results.getJSONObject(i)
                    val admin1 = row.optString("admin1").lowercase()
                    val country = row.optString("country_code").lowercase()
                    if (admin1.contains(qualifier) || country == qualifier) {
                        best = row
                        break
                    }
                }
            }
            val lat = best.optDouble("latitude", Double.NaN)
            val lon = best.optDouble("longitude", Double.NaN)
            if (!lat.isNaN() && !lon.isNaN()) {
                val city = best.optString("name").takeIf { it.isNotBlank() } ?: candidate
                return GeoPoint(lat, lon, city)
            }
        }
        return null
    }

    private fun reverseGeocode(lat: Double, lon: Double): String? {
        val url =
            "https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=${"%.4f".format(lat)}&longitude=${"%.4f".format(lon)}&localityLanguage=en"
        val json = getJson(url) ?: return null
        return listOf(
            json.optString("city"),
            json.optString("locality"),
            json.optString("principalSubdivision"),
        ).firstOrNull { it.isNotBlank() }
    }

    private fun cityFromTimezone(tz: String): String? {
        val legacy = mapOf(
            "US/Eastern" to "New York",
            "US/Central" to "Chicago",
            "US/Mountain" to "Denver",
            "US/Pacific" to "Los Angeles",
            "US/Arizona" to "Phoenix",
            "US/Alaska" to "Anchorage",
            "US/Hawaii" to "Honolulu",
        )
        legacy[tz]?.let { return it }
        if (!tz.contains("/")) return null
        val last = tz.substringAfterLast("/").replace("_", " ").trim()
        if (last.isEmpty() || Regex("^(UTC|GMT|Etc)$", RegexOption.IGNORE_CASE).matches(last)) {
            return null
        }
        return last
    }

    private fun getJson(url: String): JSONObject? {
        return try {
            val req = Request.Builder().url(url).header("Accept", "application/json").build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                JSONObject(body)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun encode(v: String): String = URLEncoder.encode(v, "UTF-8")

    private fun mapWeatherCode(code: Int): String = when (code) {
        0 -> "Clear Sky"
        1 -> "Mainly Clear"
        2 -> "Partly Cloudy"
        3 -> "Overcast"
        45, 48 -> "Foggy"
        51, 53, 55 -> "Drizzle"
        56, 57 -> "Freezing Drizzle"
        61, 63, 65 -> "Rain"
        66, 67 -> "Freezing Rain"
        71, 73, 75, 77 -> "Snow"
        80, 81, 82 -> "Rain Showers"
        85, 86 -> "Snow Showers"
        95 -> "Thunderstorm"
        96, 99 -> "Severe Storm"
        else -> "Clear"
    }
}
