package com.example.sayarati

import android.app.Application
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.Keys
import com.example.sayarati.service.VoiceEngine

class SayaratiApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Keys.init(this)
        AppPrefs.init(this)
        VoiceEngine.init(this)
    }
}
