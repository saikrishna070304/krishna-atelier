package com.example.context

import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.provider.CalendarContract
import android.util.Log
import com.example.ai.SimulatedCalendarEvent
import com.example.ai.SimulatedWeather
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt

private const val TAG = "ContextSyncService"

class ContextSyncService(private val appContext: Context, private val weatherRequest: ((String) -> String)? = null) {

    @SuppressLint("MissingPermission")
    suspend fun fetchLiveWeather(): Result<SimulatedWeather> =
        withContext(Dispatchers.IO) {
            try {
                val gpsLocation = resolveCoarseLocation()
                val (lat, lon, resolvedCity) = if (gpsLocation != null) {
                    Triple(
                        gpsLocation.latitude,
                        gpsLocation.longitude,
                        resolveCityName(gpsLocation.latitude, gpsLocation.longitude),
                    )
                } else {
                    return@withContext Result.failure(
                        IllegalStateException(
                            "Device location unavailable. Enable location services or search by city."
                        )
                    )
                }

                fetchOpenMeteoWeather(lat, lon, resolvedCity)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to fetch live weather", e)
                Result.failure(e)
            }
        }

    suspend fun fetchWeatherForCity(cityQuery: String): Result<SimulatedWeather> =
        withContext(Dispatchers.IO) {
            val cleaned = cityQuery.trim()
            if (cleaned.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Enter a city name first."))
            }
            try {
                val encoded = URLEncoder.encode(cleaned, "UTF-8")
                val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=en&format=json"
                val geoBody = httpGet(geoUrl)
                val results = JSONObject(geoBody).optJSONArray("results")
                val first = results?.optJSONObject(0)
                    ?: return@withContext Result.failure(
                        IllegalStateException("Could not find a city matching \"$cleaned\".")
                    )

                val lat = first.getDouble("latitude")
                val lon = first.getDouble("longitude")
                val name = first.optString("name", cleaned)
                val admin1 = first.optString("admin1", "")
                val country = first.optString("country_code", "")
                val displayCity = listOf(name, admin1.ifBlank { country })
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(", ")

                fetchOpenMeteoWeather(lat, lon, displayCity)
            } catch (e: Exception) {
                Log.e(TAG, "City forecast unavailable")
                Result.failure(e)
            }
        }

    private fun fetchOpenMeteoWeather(
        lat: Double,
        lon: Double,
        locationName: String,
    ): Result<SimulatedWeather> {
        val urlStr = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m" +
                "&hourly=precipitation_probability&forecast_hours=6&timezone=auto",
            lat,
            lon,
        )
        val body = httpGet(urlStr)
        val json = JSONObject(body)
        val current = json.getJSONObject("current")
        val tempC = current.optDouble("temperature_2m", 18.0).roundToInt()
        val feelsLikeC = current.optDouble("apparent_temperature", tempC.toDouble()).roundToInt()
        val humidity = current.optInt("relative_humidity_2m", 55)
        val windKph = current.optDouble("wind_speed_10m", 10.0).roundToInt()
        val weatherCode = current.optInt("weather_code", 0)

        val hourlyPrecip = json.optJSONObject("hourly")?.optJSONArray("precipitation_probability")
        val precipChance = if (hourlyPrecip != null && hourlyPrecip.length() > 0) {
            var maxChance = 0
            val limit = minOf(6, hourlyPrecip.length())
            for (i in 0 until limit) {
                maxChance = maxOf(maxChance, hourlyPrecip.optInt(i, 0))
            }
            maxChance
        } else {
            if (weatherCode in 51..99) 70 else 10
        }

        val (label, condition) = mapWmoWeatherCode(weatherCode)
        val climateZone = deriveClimateZone(tempC, humidity, precipChance, weatherCode)

        return Result.success(
            SimulatedWeather(
                id = "live_weather",
                label = label,
                locationName = locationName,
                temperatureCelsius = tempC,
                feelsLikeCelsius = feelsLikeC,
                condition = condition,
                humidityPercent = humidity,
                windKph = windKph,
                precipitationChance = precipChance,
                climateZone = climateZone,
                isLive = true,
            )
        )
    }

    private fun httpGet(urlStr: String): String {
        weatherRequest?.let { return it(urlStr) }
        val connection = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Weather service returned HTTP $code.")
            }
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchUpcomingCalendarEvents(): Result<List<SimulatedCalendarEvent>> = withContext(Dispatchers.IO) {
        try {
            val now = System.currentTimeMillis()
            val endWindow = now + 48L * 60L * 60L * 1000L
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(builder, now)
            ContentUris.appendId(builder, endWindow)

            val projection = arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.EVENT_LOCATION,
                CalendarContract.Instances.ALL_DAY,
            )

            val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
            val results = mutableListOf<SimulatedCalendarEvent>()

            appContext.contentResolver.query(
                builder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                val titleIdx = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                val beginIdx = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                val endIdx = cursor.getColumnIndex(CalendarContract.Instances.END)
                val locationIdx = cursor.getColumnIndex(CalendarContract.Instances.EVENT_LOCATION)
                val allDayIdx = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)

                while (cursor.moveToNext() && results.size < 8) {
                    val eventId = if (idIdx >= 0) cursor.getLong(idIdx) else results.size.toLong()
                    val title = if (titleIdx >= 0) cursor.getString(titleIdx).orEmpty().trim() else ""
                    if (title.isBlank()) continue
                    val begin = if (beginIdx >= 0) cursor.getLong(beginIdx) else now
                    val end = if (endIdx >= 0) cursor.getLong(endIdx) else begin + 3_600_000L
                    val venue = if (locationIdx >= 0) cursor.getString(locationIdx).orEmpty().trim() else ""
                    val allDay = if (allDayIdx >= 0) cursor.getInt(allDayIdx) == 1 else false

                    val timeWindow = if (allDay) {
                        "All Day"
                    } else {
                        "${timeFormat.format(Date(begin))} – ${timeFormat.format(Date(end))}"
                    }
                    val (occasion, dressCode) = inferOccasionAndDressCode(title, venue)
                    results += SimulatedCalendarEvent(
                        id = "live_cal_${eventId}_$begin",
                        title = title,
                        timeWindow = timeWindow,
                        occasionType = occasion,
                        dressCode = dressCode,
                        venueNotes = venue.ifBlank { "Synced from device calendar" },
                        isLive = true,
                    )
                }
            }

            Result.success(results)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to query device calendar", e)
            Result.failure(e)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun resolveCoarseLocation(): Location? {
        val manager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null

        val providers = listOf(
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        )
        val cachedBest = providers.mapNotNull { provider ->
            runCatching {
                if (manager.isProviderEnabled(provider)) manager.getLastKnownLocation(provider) else null
            }.getOrNull()
        }.maxByOrNull { it.time }

        if (cachedBest != null) return cachedBest

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val activeProvider = providers.firstOrNull { provider ->
                runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
            } ?: return null

            return withTimeoutOrNull(6_000L) {
                suspendCancellableCoroutine { cont ->
                    runCatching {
                        manager.getCurrentLocation(
                            activeProvider,
                            null,
                            appContext.mainExecutor,
                        ) { loc ->
                            if (cont.isActive) cont.resume(loc)
                        }
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun resolveCityName(lat: Double, lon: Double): String {
        return try {
            val geocoder = Geocoder(appContext, Locale.getDefault())
            val addresses = geocoder.getFromLocation(lat, lon, 1)
            val addr = addresses?.firstOrNull()
            val city = addr?.locality ?: addr?.subAdminArea ?: addr?.adminArea
            val region = addr?.adminArea
            when {
                !city.isNullOrBlank() && !region.isNullOrBlank() && city != region -> "$city, $region"
                !city.isNullOrBlank() -> city
                else -> "Current Location"
            }
        } catch (e: Exception) {
            "Current Location"
        }
    }

    private fun mapWmoWeatherCode(code: Int): Pair<String, String> = when (code) {
        0 -> "Clear Sky" to "Bright & sunny"
        1, 2 -> "Partly Cloudy" to "Light clouds & mild sun"
        3 -> "Overcast" to "Cloudy skies"
        45, 48 -> "Foggy" to "Mist & low visibility"
        51, 53, 55 -> "Drizzle" to "Light passing drizzle"
        61, 63, 65 -> "Rainy" to "Steady rainfall"
        66, 67 -> "Freezing Rain" to "Cold sleet & wet streets"
        71, 73, 75, 77 -> "Snow" to "Snowfall & freezing air"
        80, 81, 82 -> "Monsoon Showers" to "Heavy intermittent rain"
        95, 96, 99 -> "Thunderstorm" to "Stormy & gusty rain"
        else -> "Local Weather" to "Variable local conditions"
    }

    private fun deriveClimateZone(
        tempC: Int,
        humidity: Int,
        precipChance: Int,
        weatherCode: Int,
    ): String = when {
        weatherCode in 51..99 || precipChance >= 55 -> if (tempC >= 22 && humidity >= 70) "Monsoon / Humid Rain" else "Rainy / Wet"
        tempC >= 27 -> if (humidity >= 65) "Tropical Humid" else "Warm Arid"
        tempC >= 17 -> "Temperate Mild"
        tempC >= 9 -> "Cool Crisp"
        else -> "Cold Winter"
    }

    private fun inferOccasionAndDressCode(title: String, venue: String): Pair<String, String> {
        val text = "$title $venue".lowercase(Locale.US)
        return when {
            listOf("interview", "board", "executive", "pitch", "client", "meeting", "standup", "review", "office", "conference")
                .any { it in text } -> "Work Meeting" to "Smart Business"
            listOf("wedding", "gala", "black tie", "cocktail", "party", "celebration", "opening", "reception")
                .any { it in text } -> "Party / Formal" to "Cocktail / Formal"
            listOf("date", "anniversary", "dinner", "bistro", "wine", "concert", "theater")
                .any { it in text } -> "Date Night" to "Elevated Chic"
            listOf("gym", "workout", "yoga", "pilates", "run", "hike", "tennis", "pickleball")
                .any { it in text } -> "Athletic" to "Activewear"
            listOf("flight", "airport", "train", "travel")
                .any { it in text } -> "Travel" to "Elevated Comfort"
            else -> "Calendar Event" to "Smart Casual"
        }
    }
}
