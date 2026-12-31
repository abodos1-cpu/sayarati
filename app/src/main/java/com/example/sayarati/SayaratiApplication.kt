package com.example.sayarati

import android.app.Application
import android.util.Log
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.HttpShared
import com.example.sayarati.data.Keys
import com.example.sayarati.service.VoiceEngine
import okhttp3.Dispatcher
import org.maplibre.android.MapLibre
import org.maplibre.android.module.http.HttpRequestUtil

class SayaratiApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching { Keys.init(this) }.onFailure { Log.e("SayaratiApp", "Keys.init failed", it) }
        runCatching { AppPrefs.init(this) }.onFailure { Log.e("SayaratiApp", "AppPrefs.init failed", it) }
        runCatching { VoiceEngine.init(this) }.onFailure { Log.e("SayaratiApp", "VoiceEngine.init failed", it) }
        runCatching {
            MapLibre.getInstance(this)
            val tileDispatcher = Dispatcher().apply {
                maxRequests = 64
                maxRequestsPerHost = 20
            }
            HttpRequestUtil.setOkHttpClient(
                HttpShared.client.newBuilder()
                    .dispatcher(tileDispatcher)
                    .addInterceptor { chain ->
                        val req = chain.request()
                        val host = req.url.host.lowercase()
                        val ua = if (host.contains("openfreemap") || host.contains("openstreetmap")) {
                            HttpShared.USER_AGENT
                        } else {
                            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                        }
                        chain.proceed(
                            req.newBuilder()
                                .header("User-Agent", ua)
                                .build()
                        )
                    }
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .build()
            )
        }.onFailure { Log.e("SayaratiApp", "MapLibre HTTP init failed", it) }
    }
}
