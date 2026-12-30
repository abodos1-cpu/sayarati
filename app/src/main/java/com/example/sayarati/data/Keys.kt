package com.example.sayarati.data

import android.content.Context
import android.content.SharedPreferences

/**
 * Optional runtime API keys entered inside the app's settings screen.
 * No external API keys are required out of the box: Firebase Firestore is provisioned natively,
 * cell towers work via free OpenStreetMap Overpass, and satellite/search use free Esri/EOX/NASA/Photon.
 */
object Keys {
    const val SAUDI_MCC = 420
    const val MOVING_UPLOAD_SECONDS = 1L
    const val PARKED_HEARTBEAT_SECONDS = 20L
    const val TRAIL_MIN_METERS = 15.0
    const val BLE_MANUFACTURER_ID = 0xFFFF

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("sayarati_keys", Context.MODE_PRIVATE)
    }

    private fun get(key: String): String {
        val v = if (::prefs.isInitialized) prefs.getString("key_$key", null) else null
        return v?.trim() ?: ""
    }

    val firebaseUrl: String
        get() = get("firebase").trimEnd('/')

    val openCellId: String
        get() = get("opencellid")

    val mapTiler: String
        get() = get("maptiler")

    val sentinel: String
        get() = get("sentinel")

    private val builtInTomTomKey: String
        get() = com.example.sayarati.BuildConfig.TOMTOM_API_KEY.trim()
            .takeIf { isSet(it) }
            .orEmpty()

    fun hasBuiltInTomTomKey(): Boolean = builtInTomTomKey.isNotBlank()

    fun hasCustomTomTomKey(): Boolean = isSet(get("tomtom"))

    val tomTom: String
        get() = get("tomtom").ifBlank { builtInTomTomKey }

    val googleRoutes: String
        get() = get("google_routes")

    val googlePlaces: String
        get() = get("google_places")

    fun hasGooglePlacesKey(): Boolean = isSet(googlePlaces)

    val elevenLabs: String
        get() = get("elevenlabs")

    val elevenLabsVoiceId: String
        get() = get("elevenlabs_voice").ifBlank { "pNInz6obpgDQGcFmaJgB" }

    val lahajati: String
        get() = get("lahajati")

    val lahajatiVoiceId: String
        get() = get("lahajati_voice")

    val gemini: String
        get() = get("gemini").replace(Regex("\\s+"), "")

    fun hasGeminiKey(): Boolean = isSet(gemini)

    fun isSet(v: String): Boolean =
        v.isNotBlank() && !v.startsWith("YOUR") && !v.endsWith("_DEFAULT_VALUE")

    fun raw(key: String): String = get(key)

    fun set(key: String, value: String) {
        if (::prefs.isInitialized) {
            prefs.edit().putString("key_$key", value.trim()).apply()
        }
    }
}
