package com.example.sayarati.data

import android.content.Context
import android.content.SharedPreferences
import com.example.sayarati.BuildConfig

/**
 * Runtime API keys entered inside the app (take precedence over BuildConfig secrets from .env).
 */
object Keys {
    const val SAUDI_MCC = 420
    const val MOVING_UPLOAD_SECONDS = 5L
    const val PARKED_HEARTBEAT_SECONDS = 60L
    const val TRAIL_MIN_METERS = 20.0
    const val BLE_MANUFACTURER_ID = 0xFFFF

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("sayarati_keys", Context.MODE_PRIVATE)
    }

    private fun get(key: String, defaultVal: String): String {
        val v = if (::prefs.isInitialized) prefs.getString("key_$key", null) else null
        return if (v.isNullOrBlank()) defaultVal.trim() else v.trim()
    }

    val firebaseUrl: String
        get() = get("firebase", BuildConfig.FIREBASE_URL).trimEnd('/')

    val openCellId: String
        get() = get("opencellid", BuildConfig.OPENCELLID_TOKEN)

    val mapTiler: String
        get() = get("maptiler", BuildConfig.MAPTILER_KEY)

    val sentinel: String
        get() = get("sentinel", BuildConfig.SENTINEL_ID)

    fun isSet(v: String): Boolean = v.isNotBlank() && !v.startsWith("YOUR")

    fun raw(key: String): String = if (::prefs.isInitialized) prefs.getString("key_$key", "") ?: "" else ""

    fun set(key: String, value: String) {
        if (::prefs.isInitialized) {
            prefs.edit().putString("key_$key", value.trim()).apply()
        }
    }
}
