# Keep MapLibre Native JNI & style reflection classes safely
-dontwarn org.maplibre.**
-keep class org.maplibre.android.** { *; }

# Keep Firebase Firestore / Auth / AI Logic serialized document models only (let R8 shrink utility/service code)
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations
-keep class com.example.sayarati.model.** { *; }
-keep class com.example.sayarati.data.*Doc { *; }
-keep class com.example.sayarati.data.*Record { *; }
-keep class com.example.sayarati.data.*Config { *; }
-keep class com.example.sayarati.data.*State { *; }
-keep class com.example.sayarati.service.DashcamConfig { *; }

# OkHttp & Conscrypt optional warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Media3 ExoPlayer & RTSP (keep only reflection-instantiated factories instead of entire library)
-dontwarn androidx.media3.**
-keep class androidx.media3.exoplayer.rtsp.** { *; }
-keep class androidx.media3.datasource.** { public <init>(...); }

# ZXing Core
-dontwarn com.google.zxing.**
