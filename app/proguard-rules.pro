# Keep MapLibre Native JNI & style classes
-dontwarn org.maplibre.**
-keep class org.maplibre.** { *; }

# Keep Firebase Firestore / Auth / AI Logic models & reflection classes
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations
-keep class com.example.sayarati.model.** { *; }
-keep class com.example.sayarati.data.** { *; }
-keep class com.example.sayarati.service.DashcamConfig { *; }

# OkHttp & Conscrypt optional warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Media3 ExoPlayer & RTSP
-dontwarn androidx.media3.**
-keep class androidx.media3.** { *; }

# ZXing & ML Kit Barcode
-dontwarn com.google.zxing.**
-dontwarn com.google.mlkit.**
