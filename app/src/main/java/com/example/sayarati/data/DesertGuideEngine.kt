package com.example.sayarati.data

import com.example.sayarati.model.GeoMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

data class HourlyWeatherSlot(
    val hourLabel: String,
    val tempC: Int,
    val rainProb: Int,
    val windKmh: Int,
    val icon: String
)

data class DesertWeather(
    val tempC: Int,
    val feelsLikeC: Int,
    val humidityPct: Int,
    val windKmh: Int,
    val windDirDeg: Int,
    val windDirArabic: String,
    val rainProbPct: Int,
    val rainMm: Double,
    val elevationMeters: Int,
    val description: String,
    val icon: String,
    val isDay: Boolean,
    val upcoming: List<HourlyWeatherSlot> = emptyList()
)

data class SolarAndPrayerTimes(
    val fajr: String,
    val sunrise: String,
    val dhuhr: String,
    val asr: String,
    val maghrib: String,
    val isha: String,
    val qiblaBearingDeg: Double,
    val qiblaDirArabic: String,
    val distToMakkahKm: Int,
    val daylightHint: String
)

object DesertGuideEngine {
    private const val KAABA_LAT = 21.422487
    private const val KAABA_LNG = 39.826206

    /** Returns (sunriseHrs, sunsetHrs) in local fractional hours [0, 24) for the given coordinates. */
    private fun sunriseSunsetHours(lat: Double, lng: Double, cal: Calendar): Pair<Double, Double> {
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val tzHours = TimeZone.getDefault().getOffset(cal.timeInMillis) / 3_600_000.0
        val jd = julianDate(year, month, day) - lng / (15.0 * 24.0)
        val (decl, eqTime) = sunPosition(jd + 0.5)
        val dhuhrHrs = fixHour(12.0 + tzHours - lng / 15.0 - eqTime)
        val sunriseDiff = sunAngleTimeDiff(0.833, lat, decl)
        return (dhuhrHrs - sunriseDiff) to (dhuhrHrs + sunriseDiff)
    }

    /** True when local sun is below the horizon (before sunrise or at/after sunset). */
    fun isCurrentlyNight(lat: Double, lng: Double, cal: Calendar = Calendar.getInstance()): Boolean {
        val (sunriseHrs, sunsetHrs) = sunriseSunsetHours(lat, lng, cal)
        val nowHrs = cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60.0
        return nowHrs < sunriseHrs || nowHrs >= sunsetHrs
    }

    /** Compact Arabic status showing current solar phase and next sunrise/sunset clock time. */
    fun solarPhaseLabel(lat: Double, lng: Double, cal: Calendar = Calendar.getInstance()): String {
        val (sunriseHrs, sunsetHrs) = sunriseSunsetHours(lat, lng, cal)
        val nowHrs = cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60.0
        return if (nowHrs < sunriseHrs || nowHrs >= sunsetHrs) {
            "ليلي • الشروق ${formatClock(sunriseHrs)}"
        } else {
            "نهاري • الغروب ${formatClock(sunsetHrs)}"
        }
    }

    /** 100% offline astronomical Qibla + Sunrise/Sunset + Umm al-Qura Saudi Prayer Times. */
    fun computeSolarAndPrayer(lat: Double, lng: Double, cal: Calendar = Calendar.getInstance()): SolarAndPrayerTimes {
        val qibla = GeoMath.bearing(lat, lng, KAABA_LAT, KAABA_LNG)
        val distMakkah = (GeoMath.meters(lat, lng, KAABA_LAT, KAABA_LNG) / 1000.0).roundToInt()

        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val tzHours = TimeZone.getDefault().getOffset(cal.timeInMillis) / 3_600_000.0

        val jd = julianDate(year, month, day) - lng / (15.0 * 24.0)
        val (decl, eqTime) = sunPosition(jd + 0.5)

        val dhuhrHrs = fixHour(12.0 + tzHours - lng / 15.0 - eqTime)
        val sunriseDiff = sunAngleTimeDiff(0.833, lat, decl)
        val sunriseHrs = dhuhrHrs - sunriseDiff
        val sunsetHrs = dhuhrHrs + sunriseDiff

        // Umm al-Qura convention: Fajr = 18.5°, Isha = Maghrib + 90 min
        val fajrHrs = dhuhrHrs - sunAngleTimeDiff(18.5, lat, decl)
        val asrHrs = dhuhrHrs + asrTimeDiff(1.0, lat, decl)
        val ishaHrs = sunsetHrs + 1.5

        val nowHrs = cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60.0
        val daylightHint = when {
            nowHrs < sunriseHrs -> {
                val mins = ((sunriseHrs - nowHrs) * 60).roundToInt().coerceAtLeast(1)
                "باقي على الشروق ${formatDuration(mins)}"
            }
            nowHrs < sunsetHrs -> {
                val mins = ((sunsetHrs - nowHrs) * 60).roundToInt().coerceAtLeast(1)
                "باقي على الغروب ${formatDuration(mins)}"
            }
            else -> "الوقت ليلي — الشروق غداً الساعة ${formatClock(sunriseHrs)}"
        }

        return SolarAndPrayerTimes(
            fajr = formatClock(fajrHrs),
            sunrise = formatClock(sunriseHrs),
            dhuhr = formatClock(dhuhrHrs),
            asr = formatClock(asrHrs),
            maghrib = formatClock(sunsetHrs),
            isha = formatClock(ishaHrs),
            qiblaBearingDeg = qibla,
            qiblaDirArabic = GeoMath.dirName(qibla),
            distToMakkahKm = distMakkah,
            daylightHint = daylightHint
        )
    }

    /** Free Open-Meteo real-time weather, wind speed/direction, elevation & 6-hour rain forecast (no API key). */
    suspend fun fetchWeather(lat: Double, lng: Double): DesertWeather? = withContext(Dispatchers.IO) {
        val url = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.5f&longitude=%.5f" +
                "&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,weather_code,wind_speed_10m,wind_direction_10m" +
                "&hourly=temperature_2m,precipitation_probability,weather_code,wind_speed_10m" +
                "&timezone=auto&forecast_days=2",
            lat, lng
        )
        val body = runCatching {
            val req = Request.Builder().url(url).header("User-Agent", HttpShared.USER_AGENT).build()
            HttpShared.client.newCall(req).execute().use { r ->
                if (r.isSuccessful) r.body?.string() else null
            }
        }.getOrNull() ?: return@withContext null

        runCatching {
            val root = JSONObject(body)
            val elev = root.optDouble("elevation", 0.0).roundToInt()
            val cur = root.getJSONObject("current")
            val temp = cur.optDouble("temperature_2m", 0.0).roundToInt()
            val feels = cur.optDouble("apparent_temperature", temp.toDouble()).roundToInt()
            val hum = cur.optInt("relative_humidity_2m", 0)
            val windSpd = cur.optDouble("wind_speed_10m", 0.0).roundToInt()
            val windDir = cur.optInt("wind_direction_10m", 0)
            val rainMm = cur.optDouble("precipitation", 0.0)
            val code = cur.optInt("weather_code", 0)
            val isDay = cur.optInt("is_day", 1) == 1
            val currentTime = cur.optString("time", "")

            val (desc, icon) = wmoToArabic(code, isDay)

            val upcoming = mutableListOf<HourlyWeatherSlot>()
            var currentRainProb = 0
            val hourly = root.optJSONObject("hourly")
            if (hourly != null) {
                val times = hourly.optJSONArray("time")
                val temps = hourly.optJSONArray("temperature_2m")
                val probs = hourly.optJSONArray("precipitation_probability")
                val codes = hourly.optJSONArray("weather_code")
                val winds = hourly.optJSONArray("wind_speed_10m")
                if (times != null && temps != null && probs != null && codes != null && winds != null) {
                    val curPrefix = currentTime.take(13) // YYYY-MM-DDTHH
                    var startIdx = 0
                    for (i in 0 until times.length()) {
                        if (times.optString(i).startsWith(curPrefix)) {
                            startIdx = i
                            currentRainProb = probs.optInt(i, 0)
                            break
                        }
                    }
                    for (step in 1..6) {
                        val idx = startIdx + step
                        if (idx < times.length()) {
                            val rawT = times.optString(idx)
                            val hh = rawT.substringAfter("T", "").take(5)
                            val c = codes.optInt(idx, 0)
                            val hNum = hh.take(2).toIntOrNull() ?: 12
                            val (_, slotIcon) = wmoToArabic(c, hNum in 6..18)
                            upcoming.add(
                                HourlyWeatherSlot(
                                    hourLabel = hh,
                                    tempC = temps.optDouble(idx, 0.0).roundToInt(),
                                    rainProb = probs.optInt(idx, 0),
                                    windKmh = winds.optDouble(idx, 0.0).roundToInt(),
                                    icon = slotIcon
                                )
                            )
                        }
                    }
                }
            }

            DesertWeather(
                tempC = temp,
                feelsLikeC = feels,
                humidityPct = hum,
                windKmh = windSpd,
                windDirDeg = windDir,
                windDirArabic = windArabicName(windDir),
                rainProbPct = currentRainProb,
                rainMm = rainMm,
                elevationMeters = elev,
                description = desc,
                icon = icon,
                isDay = isDay,
                upcoming = upcoming
            )
        }.getOrNull()
    }

    private fun windArabicName(deg: Int): String {
        val dirs = arrayOf("شمالية", "شمالية شرقية", "شرقية", "جنوبية شرقية", "جنوبية", "جنوبية غربية", "غربية", "شمالية غربية")
        val idx = (((deg % 360) + 360) % 360 / 45.0).roundToInt() % 8
        return dirs[idx]
    }

    private fun wmoToArabic(code: Int, isDay: Boolean): Pair<String, String> = when (code) {
        0 -> (if (isDay) "صافي ومشمس" else "سماء صافية") to (if (isDay) "☀️" else "🌙")
        1, 2 -> "غائم جزئياً" to (if (isDay) "⛅" else "☁️")
        3 -> "غائم كلياً" to "☁️"
        45, 48 -> "ضباب أو عوالق" to "🌫️"
        51, 53, 55 -> "رذاذ خفيف" to "🌦️"
        61, 63 -> "أمطار خفيفة إلى متوسطة" to "🌧️"
        65 -> "أمطار غزيرة (احذر الأودية)" to "⛈️"
        80, 81, 82 -> "زخات مطر" to "🌧️"
        95, 96, 99 -> "عاصفة رعدية — احذر السيول" to "⛈️"
        else -> "طقس معتدل" to (if (isDay) "🌤️" else "🌙")
    }

    private fun julianDate(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2.0 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private fun sunPosition(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sinDeg(g) + 0.020 * sinDeg(2.0 * g))
        val e = 23.439 - 0.00000036 * d
        val ra = atan2Deg(cosDeg(e) * sinDeg(l), cosDeg(l)) / 15.0
        val eqTime = q / 15.0 - fixHour(ra)
        val decl = asinDeg(sinDeg(e) * sinDeg(l))
        return decl to eqTime
    }

    private fun sunAngleTimeDiff(angle: Double, lat: Double, decl: Double): Double {
        val num = -sinDeg(angle) - sinDeg(lat) * sinDeg(decl)
        val den = cosDeg(lat) * cosDeg(decl)
        val v = (num / den).coerceIn(-1.0, 1.0)
        return acosDeg(v) / 15.0
    }

    private fun asrTimeDiff(factor: Double, lat: Double, decl: Double): Double {
        val angle = -acotDeg(factor + tanDeg(abs(lat - decl)))
        val num = -sinDeg(angle) - sinDeg(lat) * sinDeg(decl)
        val den = cosDeg(lat) * cosDeg(decl)
        val v = (num / den).coerceIn(-1.0, 1.0)
        return acosDeg(v) / 15.0
    }

    private fun formatClock(hours: Double): String {
        val fixed = fixHour(hours + 0.5 / 60.0)
        val h24 = floor(fixed).toInt()
        val m = floor((fixed - h24) * 60.0).toInt().coerceIn(0, 59)
        val suffix = if (h24 < 12) "ص" else "م"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        return String.format(Locale.US, "%d:%02d %s", h12, m, suffix)
    }

    private fun formatDuration(totalMins: Int): String {
        val h = totalMins / 60
        val m = totalMins % 60
        return when {
            h == 0 -> "$m دقيقة"
            m == 0 -> "$h ساعة"
            else -> "$h ساعة و $m دقيقة"
        }
    }

    private fun fixAngle(a: Double): Double = ((a % 360.0) + 360.0) % 360.0
    private fun fixHour(h: Double): Double = ((h % 24.0) + 24.0) % 24.0
    private fun sinDeg(d: Double): Double = sin(d * PI / 180.0)
    private fun cosDeg(d: Double): Double = cos(d * PI / 180.0)
    private fun tanDeg(d: Double): Double = tan(d * PI / 180.0)
    private fun asinDeg(x: Double): Double = asin(x) * 180.0 / PI
    private fun acosDeg(x: Double): Double = acos(x) * 180.0 / PI
    private fun atan2Deg(y: Double, x: Double): Double = atan2(y, x) * 180.0 / PI
    private fun acotDeg(x: Double): Double = atan(1.0 / x) * 180.0 / PI
}
