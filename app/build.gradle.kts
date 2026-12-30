plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.example.sayarati"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.aistudio.sayarati.krmvqx"
        minSdk = 24
        targetSdk = 36
        versionCode = 2
        versionName = "1.1.0"

        val rawRepo = (project.findProperty("GITHUB_REPO") as? String ?: "").trim()
        val safeRepo = if (Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$").matches(rawRepo)) rawRepo else ""
        val rawBuildNum = (project.findProperty("APP_BUILD_NUM") as? String ?: "0").trim().toIntOrNull() ?: 0
        buildConfigField("String", "UPDATE_REPO", "\"$safeRepo\"")
        buildConfigField("int", "BUILD_NUMBER", "$rawBuildNum")

        val envFile = rootProject.file(".env")
        val envProps = mutableMapOf<String, String>()
        if (envFile.exists()) {
            envFile.readLines().forEach { rawLine ->
                val line = rawLine.trim()
                if (line.isNotEmpty() && !line.startsWith("#") && '=' in line) {
                    val idx = line.indexOf('=')
                    val k = line.substring(0, idx).trim()
                    val v = line.substring(idx + 1).trim().trim('"', '\'')
                    if (k.isNotEmpty()) envProps[k] = v
                }
            }
        }
        val rawTomTom = envProps["TOMTOM_API_KEY"]
            ?: (project.findProperty("TOMTOM_API_KEY") as? String)
            ?: System.getenv("TOMTOM_API_KEY")
            ?: ""
        val safeTomTom = rawTomTom.trim()
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
        buildConfigField("String", "TOMTOM_API_KEY", "\"$safeTomTom\"")

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debugConfig")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("debugConfig")
            ndk {
                // Exclude emulator-only x86/x86_64 native .so binaries from release APKs (~18-24 MB smaller)
                abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        noCompress += "ogg"
        localeFilters += listOf("ar", "en")
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.auth)
    implementation(libs.firebase.ai)
    implementation(libs.firebase.appcheck.recaptcha)
    debugImplementation(libs.firebase.appcheck.debug)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.maplibre.android.sdk)
    implementation(libs.okhttp)
    implementation(libs.zxing.core)
    implementation(libs.camerax.core)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)
    // Replaced heavy ML Kit Barcode (~10 MB native .so) with lightweight ZXing Core + CameraX:
    // implementation(libs.mlkit.barcode.scanning)
    // Trimmed unused ML Kit Object Detection (Tesla/AR vision removed) to reduce APK size & RAM:
    // implementation(libs.mlkit.obj.detection)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.rtsp)
    implementation(libs.play.app.update)
    implementation(libs.play.app.update.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.test.manifest)
}
