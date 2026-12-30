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
    val icon: String,
    val windGustsKmh: Int = windKmh,
    val windDirDeg: Int = 0,
    val windDirArabic: String = "شمالية",
    val feelsLikeC: Int = tempC
)

data class DailyWeatherSlot(
    val dayLabelArabic: String,
    val dateIso: String,
    val tempMaxC: Int,
    val tempMinC: Int,
    val rainProbPct: Int,
    val windMaxKmh: Int,
    val windDirDeg: Int,
    val windDirArabic: String,
    val icon: String,
    val description: String,
    val campScore: Int
)

data class FireAndCampAdvice(
    val windFromDeg: Int,
    val windFromArabic: String,
    val smokeBlowsToDeg: Int,
    val smokeBlowsToArabic: String,
    val tentBackDeg: Int,
    val tentOpeningDeg: Int,
    val tentOpeningArabic: String,
    val firePitDeg: Int,
    val firePitArabic: String,
    val fireSafetyLabel: String,
    val fireSafetyAdvice: String,
    val isHighWindHazard: Boolean,
    val windShiftWarning: String?,
    val campSuitabilityScore: Int,
    val campVerdict: String,
    val valleyFloodWarning: String?,
    val nightColdWarning: String?
)

data class MoonPhaseInfo(
    val illuminationPct: Int,
    val phaseNameArabic: String,
    val emoji: String,
    val stargazingHint: String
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
    val upcoming: List<HourlyWeatherSlot> = emptyList(),
    val windGustsKmh: Int = windKmh,
    val weekly: List<DailyWeatherSlot> = emptyList()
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
    val daylightHint: String,
    val nextPrayerName: String = "",
    val nextPrayerTime: String = "",
    val nextPrayerCountdown: String = "",
    val lastThirdOfNight: String = "",
    val sunsetPrepWarning: String? = null,
    val moon: MoonPhaseInfo = MoonPhaseInfo(50, "تربيع", "🌓", "رؤية متوسطة للنجوم")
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

    /** 100% offline astronomical Qibla + Sunrise/Sunset + Umm al-Qura Saudi Prayer Times + Moon Phase. */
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

        // Islamic Last Third of the Night = Fajr - (nightLength / 3)
        val nightLenHrs = fixHour(fajrHrs + 24.0 - sunsetHrs)
        val lastThirdHrs = fixHour(sunsetHrs + (nightLenHrs * 2.0 / 3.0))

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

        val minsToSunset = ((sunsetHrs - nowHrs) * 60.0).roundToInt()
        val sunsetPrepWarning = if (minsToSunset in 1..45) {
            "🌅 باقي $minsToSunset دقيقة على الغروب — وقت مثالي لتثبيت الخيمة وتجهيز النار والإضاءة"
        } else null

        val prayerSlots = listOf(
            "الفجر" to fajrHrs,
            "الظهر" to dhuhrHrs,
            "العصر" to asrHrs,
            "المغرب" to sunsetHrs,
            "العشاء" to ishaHrs
        )
        val nextSlot = prayerSlots.firstOrNull { (_, h) -> h > nowHrs }
        val (nextName, nextHrs, minsLeft) = if (nextSlot != null) {
            Triple(nextSlot.first, nextSlot.second, ((nextSlot.second - nowHrs) * 60.0).roundToInt().coerceAtLeast(1))
        } else {
            val minsUntilFajr = (((fajrHrs + 24.0) - nowHrs) * 60.0).roundToInt().coerceAtLeast(1)
            Triple("الفجر", fajrHrs, minsUntilFajr)
        }

        val moon = computeMoonPhase(cal)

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
            daylightHint = daylightHint,
            nextPrayerName = nextName,
            nextPrayerTime = formatClock(nextHrs),
            nextPrayerCountdown = "بعد ${formatDuration(minsLeft)}",
            lastThirdOfNight = formatClock(lastThirdHrs),
            sunsetPrepWarning = sunsetPrepWarning,
            moon = moon
        )
    }

    /** Offline lunar illumination & stargazing advisor using synodic month (29.53058867 days). */
    fun computeMoonPhase(cal: Calendar = Calendar.getInstance()): MoonPhaseInfo {
        val knownNewMoonMs = 947182440000L // 2000-01-06 18:14 UTC
        val synodicDays = 29.53058867
        val diffDays = (cal.timeInMillis - knownNewMoonMs) / 86_400_000.0
        val cycle = ((diffDays % synodicDays) + synodicDays) % synodicDays
        val phaseFrac = cycle / synodicDays // 0..1 (0.5 = full moon)
        val illum = ((1.0 - cos(phaseFrac * 2.0 * PI)) * 50.0).roundToInt().coerceIn(0, 100)
        val (name, emoji, stars) = when {
            phaseFrac < 0.04 || phaseFrac > 0.96 -> Triple("محاق (ليلة مظلمة)", "🌑", "ممتازة جداً لرصد النجوم والمجرة ✨")
            phaseFrac < 0.22 -> Triple("هلال متزايد", "🌒", "ممتازة لرصد النجوم ✨")
            phaseFrac < 0.28 -> Triple("تربيع أول", "🌓", "إضاءة متوازنة للبر والنجوم")
            phaseFrac < 0.46 -> Triple("أحدب متزايد", "🌔", "ليلة مضيئة وجميلة للجلسة")
            phaseFrac < 0.54 -> Triple("بدر مكتمل (ليلة قمرية)", "🌕", "ليلة قمرية ساطعة ومميزة جداً للبر 🌕")
            phaseFrac < 0.72 -> Triple("أحدب متناقص", "🌖", "إضاءة قمرية لطيفة للجلسة")
            phaseFrac < 0.78 -> Triple("تربيع أخير", "🌗", "مناسبة لرصد النجوم أول الليل")
            else -> Triple("هلال متناقص", "🌘", "ممتازة لرصد النجوم ✨")
        }
        return MoonPhaseInfo(illuminationPct = illum, phaseNameArabic = name, emoji = emoji, stargazingHint = stars)
    }

    /**
     * Engineering-grade Fire Pit & Tent placement advisor derived from real-time + 6-hour wind forecast.
     */
    fun computeFireAndCampAdvice(weather: DesertWeather): FireAndCampAdvice {
        val windFrom = ((weather.windDirDeg % 360) + 360) % 360
        val smokeTo = (windFrom + 180) % 360
        val tentBack = windFrom
        val tentOpening = smokeTo
        val firePit = smokeTo // downwind of seating/tent so smoke carries away!

        // Check if wind direction shifts significantly (>= 45°) over the next 6 hours
        var windShiftWarning: String? = null
        for (slot in weather.upcoming) {
            val delta = shortestAngleDiff(windFrom, slot.windDirDeg)
            if (delta >= 45) {
                windShiftWarning = "تنبيه: ستتحول الرياح الساعة ${slot.hourLabel} إلى ${slot.windDirArabic} (${slot.windKmh} كم/س) — اجعل النار في جهة تسمح بمرور الدخان بعيداً عن الخيمة!"
                break
            }
        }

        val maxWind6h = maxOf(weather.windKmh, weather.upcoming.maxOfOrNull { it.windKmh } ?: 0)
        val maxGust6h = maxOf(weather.windGustsKmh, weather.upcoming.maxOfOrNull { it.windGustsKmh } ?: 0)
        val maxRain6h = maxOf(weather.rainProbPct, weather.upcoming.maxOfOrNull { it.rainProb } ?: 0)
        val minTemp6h = minOf(weather.feelsLikeC, weather.upcoming.minOfOrNull { it.feelsLikeC } ?: weather.feelsLikeC)

        val (fireLabel, fireAdvice, highWind) = when {
            maxGust6h >= 38 || maxWind6h >= 30 -> Triple(
                "حذر شديد: رياح وهبّات قوية ($maxGust6h كم/س)",
                "لا تشب النار في مكان مكشوف (تطاير شرار). استخدم حفرة عميقة + ذراية حديدية باتجاه ${windArabicName(windFrom)} مع إبقاء مطفأة/رمل قريب.",
                true
            )
            maxGust6h >= 22 || maxWind6h >= 18 -> Triple(
                "مناسب مع ذراية (رياح متوسطة $maxWind6h كم/س)",
                "اجعل المشب جهة ${GeoMath.dirName(firePit.toDouble())} عن الجلسة بمسافة 3-4 أمتار وضع ذراية خلف النار من جهة ${windArabicName(windFrom)}.",
                false
            )
            else -> Triple(
                "مثالي جداً لشب النار والقهوة 🔥",
                "الرياح هادئة ($maxWind6h كم/س). ضع النار جهة ${GeoMath.dirName(firePit.toDouble())} عن الجلسة والخيمة لينسحب الدخان بعيداً عنكم.",
                false
            )
        }

        val valleyFloodWarning = if (maxRain6h >= 30 || weather.rainMm > 0.0) {
            "⚠️ احتمالية أمطار ($maxRain6h%) — ابتعد تماماً عن بطون الأودية ومجاري السيول والشعبان، واختر أرضاً مرتفعة وجافة للتخييم!"
        } else null

        val nightColdWarning = if (minTemp6h <= 11) {
            "🧥 برودة صحراوية متوقعة (${minTemp6h}°م محسوسة) — جهّز فراش بر ثقيل وحطب كافٍ لآخر الليل."
        } else null

        val score = computeCampScore(
            windMaxKmh = maxWind6h,
            rainProbPct = maxRain6h,
            tempMaxC = maxOf(weather.tempC, weather.upcoming.maxOfOrNull { it.tempC } ?: weather.tempC),
            tempMinC = minTemp6h
        )
        val verdict = when {
            score >= 82 -> "ممتاز جداً للكشتة والتخييم ⛺✨"
            score >= 65 -> "جيد للكشتة مع مراعاة الذراية والملابس"
            score >= 45 -> "متوسط — راقب الرياح أو المطر أولاً"
            else -> "غير مثالي للتخييم — يُنصح بالحذر أو التأجيل ⚠️"
        }

        return FireAndCampAdvice(
            windFromDeg = windFrom,
            windFromArabic = windArabicName(windFrom),
            smokeBlowsToDeg = smokeTo,
            smokeBlowsToArabic = GeoMath.dirName(smokeTo.toDouble()),
            tentBackDeg = tentBack,
            tentOpeningDeg = tentOpening,
            tentOpeningArabic = GeoMath.dirName(tentOpening.toDouble()),
            firePitDeg = firePit,
            firePitArabic = GeoMath.dirName(firePit.toDouble()),
            fireSafetyLabel = fireLabel,
            fireSafetyAdvice = fireAdvice,
            isHighWindHazard = highWind,
            windShiftWarning = windShiftWarning,
            campSuitabilityScore = score,
            campVerdict = verdict,
            valleyFloodWarning = valleyFloodWarning,
            nightColdWarning = nightColdWarning
        )
    }

    fun computeCampScore(windMaxKmh: Int, rainProbPct: Int, tempMaxC: Int, tempMinC: Int): Int {
        var score = 100
        if (windMaxKmh > 35) score -= 40
        else if (windMaxKmh > 25) score -= 24
        else if (windMaxKmh > 16) score -= 10

        if (rainProbPct >= 60) score -= 35
        else if (rainProbPct >= 30) score -= 18
        else if (rainProbPct >= 15) score -= 6

        if (tempMaxC >= 43) score -= 25
        else if (tempMaxC >= 38) score -= 12
        if (tempMinC <= 3) score -= 16
        else if (tempMinC <= 8) score -= 6
        return score.coerceIn(10, 100)
    }

    /** Free Open-Meteo real-time weather, 6-hour wind/gusts/direction radar, and full 7-day forecast (no API key). */
    suspend fun fetchWeather(lat: Double, lng: Double): DesertWeather? = withContext(Dispatchers.IO) {
        val url = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.5f&longitude=%.5f" +
                "&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,weather_code,wind_speed_10m,wind_direction_10m,wind_gusts_10m" +
                "&hourly=temperature_2m,apparent_temperature,precipitation_probability,weather_code,wind_speed_10m,wind_direction_10m,wind_gusts_10m" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,wind_speed_10m_max,wind_direction_10m_dominant" +
                "&timezone=auto&forecast_days=7",
            lat, lng
        )
        val body = runCatching {
            val req = Request.Builder().url(url).header("User-Agent", HttpShared.USER_AGENT).build()
            HttpShared.client.newCall(req).execute().use { r ->
                if (r.isSuccessful) r.body?.string() else null
            }
        }.getOrNull() ?: return@withContext null

        parseWeatherJson(body)
    }

    internal fun parseWeatherJson(body: String): DesertWeather? = runCatching {
        val root = JSONObject(body)
        val elev = root.optDouble("elevation", 0.0).roundToInt()
        val cur = root.getJSONObject("current")
        val temp = cur.optDouble("temperature_2m", 0.0).roundToInt()
        val feels = cur.optDouble("apparent_temperature", temp.toDouble()).roundToInt()
        val hum = cur.optInt("relative_humidity_2m", 0)
        val windSpd = cur.optDouble("wind_speed_10m", 0.0).roundToInt()
        val windGusts = cur.optDouble("wind_gusts_10m", windSpd.toDouble()).roundToInt()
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
            val feelsArr = hourly.optJSONArray("apparent_temperature")
            val probs = hourly.optJSONArray("precipitation_probability")
            val codes = hourly.optJSONArray("weather_code")
            val winds = hourly.optJSONArray("wind_speed_10m")
            val gusts = hourly.optJSONArray("wind_gusts_10m")
            val wDirs = hourly.optJSONArray("wind_direction_10m")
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
                        val wSpd = winds.optDouble(idx, 0.0).roundToInt()
                        val wGst = gusts?.optDouble(idx, wSpd.toDouble())?.roundToInt() ?: wSpd
                        val wDir = wDirs?.optInt(idx, windDir) ?: windDir
                        val tC = temps.optDouble(idx, 0.0).roundToInt()
                        val fC = feelsArr?.optDouble(idx, tC.toDouble())?.roundToInt() ?: tC
                        upcoming.add(
                            HourlyWeatherSlot(
                                hourLabel = hh,
                                tempC = tC,
                                rainProb = probs.optInt(idx, 0),
                                windKmh = wSpd,
                                icon = slotIcon,
                                windGustsKmh = wGst,
                                windDirDeg = wDir,
                                windDirArabic = windArabicName(wDir),
                                feelsLikeC = fC
                            )
                        )
                    }
                }
            }
        }

        val weekly = mutableListOf<DailyWeatherSlot>()
        val daily = root.optJSONObject("daily")
        if (daily != null) {
            val dates = daily.optJSONArray("time")
            val dCodes = daily.optJSONArray("weather_code")
            val tMaxs = daily.optJSONArray("temperature_2m_max")
            val tMins = daily.optJSONArray("temperature_2m_min")
            val rProbs = daily.optJSONArray("precipitation_probability_max")
            val wMaxs = daily.optJSONArray("wind_speed_10m_max")
            val wDirs = daily.optJSONArray("wind_direction_10m_dominant")
            if (dates != null && dCodes != null && tMaxs != null && tMins != null) {
                val count = minOf(dates.length(), 7)
                for (i in 0 until count) {
                    val iso = dates.optString(i, "")
                    val dc = dCodes.optInt(i, 0)
                    val (dDesc, dIcon) = wmoToArabic(dc, true)
                    val tMax = tMaxs.optDouble(i, 0.0).roundToInt()
                    val tMin = tMins.optDouble(i, 0.0).roundToInt()
                    val rProb = rProbs?.optInt(i, 0) ?: 0
                    val wMax = wMaxs?.optDouble(i, 0.0)?.roundToInt() ?: 0
                    val wDir = wDirs?.optInt(i, windDir) ?: windDir
                    weekly.add(
                        DailyWeatherSlot(
                            dayLabelArabic = arabicDayLabel(iso, i),
                            dateIso = iso,
                            tempMaxC = tMax,
                            tempMinC = tMin,
                            rainProbPct = rProb,
                            windMaxKmh = wMax,
                            windDirDeg = wDir,
                            windDirArabic = windArabicName(wDir),
                            icon = dIcon,
                            description = dDesc,
                            campScore = computeCampScore(wMax, rProb, tMax, tMin)
                        )
                    )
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
            upcoming = upcoming,
            windGustsKmh = windGusts,
            weekly = weekly
        )
    }.getOrNull()

    private fun shortestAngleDiff(a: Int, b: Int): Int {
        val diff = abs(((b - a + 540) % 360) - 180)
        return diff
    }

    private fun arabicDayLabel(isoDate: String, index: Int): String {
        if (index == 0) return "اليوم"
        if (index == 1) return "غداً"
        val parts = isoDate.split("-")
        if (parts.size == 3) {
            val y = parts[0].toIntOrNull()
            val m = parts[1].toIntOrNull()
            val d = parts[2].toIntOrNull()
            if (y != null && m != null && d != null) {
                val c = Calendar.getInstance().apply {
                    set(Calendar.YEAR, y)
                    set(Calendar.MONTH, m - 1)
                    set(Calendar.DAY_OF_MONTH, d)
                }
                return when (c.get(Calendar.DAY_OF_WEEK)) {
                    Calendar.SATURDAY -> "السبت"
                    Calendar.SUNDAY -> "الأحد"
                    Calendar.MONDAY -> "الاثنين"
                    Calendar.TUESDAY -> "الثلاثاء"
                    Calendar.WEDNESDAY -> "الأربعاء"
                    Calendar.THURSDAY -> "الخميس"
                    Calendar.FRIDAY -> "الجمعة"
                    else -> isoDate.takeLast(5)
                }
            }
        }
        return isoDate.takeLast(5)
    }

    fun windArabicName(deg: Int): String {
        val dirs = arrayOf("شمالية", "شمالية شرقية", "شرقية", "جنوبية شرقية", "جنوبية", "جنوبية غربية", "غربية", "شمالية غربية")
        val idx = (((deg % 360) + 360) % 360 / 45.0).roundToInt() % 8
        return dirs[idx]
    }

    private fun wmoToArabic(code: Int, isDay: Boolean): Pair<String, String> = when (code) {
        0 -> (if (isDay) "صافي ومشمس" else "سماء صافية") to (if (isDay) "☀️" else "🌙")
        1, 2 -> "غائم جزئياً" to (if (isDay) "⛅" else "☁️")
        3 -> "غائم كلياً" to "☁️"
        45, 48 -> "ضباب أو عوالق غبار" to "🌫️"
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

    /** Imports a GPX / KML / GeoJSON / CSV desert landmark pack, classifies all waypoints, persists offline, and returns category totals. */
    fun importDesertPackText(rawText: String, fileNameHint: String = ""): DesertPackImporter.ImportResult =
        DesertPackImporter.importText(rawText, fileNameHint)

    /** Stream variant for zero-permission Android SAF OpenDocument imports. */
    fun importDesertPackStream(stream: java.io.InputStream, fileNameHint: String = ""): DesertPackImporter.ImportResult =
        DesertPackImporter.importStream(stream, fileNameHint)

    /** Offline closest-first search across all bundled Saudi desert landmarks + user-imported GPX/KML packs. */
    fun searchOfflineDesertLandmarks(
        query: String,
        originLat: Double? = null,
        originLng: Double? = null,
        limit: Int = 25
    ): List<com.example.sayarati.model.NamedPlace> =
        OsmNamesRepo.searchByName(query, originLat = originLat, originLng = originLng, limit = limit)
}
