package com.example.sayarati

import android.app.Application
import android.util.Log
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.Keys
import com.example.sayarati.service.VoiceEngine

class SayaratiApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching { Keys.init(this) }.onFailure { Log.e("SayaratiApp", "Keys.init failed", it) }
        runCatching { AppPrefs.init(this) }.onFailure { Log.e("SayaratiApp", "AppPrefs.init failed", it) }
        runCatching { VoiceEngine.init(this) }.onFailure { Log.e("SayaratiApp", "VoiceEngine.init failed", it) }
    }
}
