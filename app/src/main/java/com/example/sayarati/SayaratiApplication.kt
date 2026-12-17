package com.example.sayarati

import android.app.Application
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.Keys
import com.example.sayarati.service.VoiceEngine
import org.maplibre.android.MapLibre

class SayaratiApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        MapLibre.getInstance(this)
        Keys.init(this)
        AppPrefs.init(this)
        VoiceEngine.init(this)
    }
}
