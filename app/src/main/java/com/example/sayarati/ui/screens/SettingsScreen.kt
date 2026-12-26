package com.example.sayarati.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.DirectGeminiRestClient
import com.example.sayarati.data.Keys
import com.example.sayarati.data.MapStyleEngine
import com.example.sayarati.model.AppMode
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBg
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayMuted
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.theme.SayTileBg
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onSwitchMode: () -> Unit,
    onSignOut: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentMode by AppPrefs.mode.collectAsState()
    val userEmail = remember { runCatching { FirebaseAuth.getInstance().currentUser?.email }.getOrNull() }
    var gemini by remember { mutableStateOf(Keys.raw("gemini")) }
    var geminiTesting by remember { mutableStateOf(false) }
    var geminiTestStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var firebase by remember { mutableStateOf(Keys.raw("firebase")) }
    var openCellId by remember { mutableStateOf(Keys.raw("opencellid")) }
    var mapTiler by remember { mutableStateOf(Keys.raw("maptiler")) }
    var sentinel by remember { mutableStateOf(Keys.raw("sentinel")) }
    var googleRoutes by remember { mutableStateOf(Keys.raw("google_routes")) }
    var tomTom by remember { mutableStateOf(Keys.raw("tomtom")) }

    Scaffold(
        containerColor = SayBg,
        topBar = {
            TopAppBar(
                title = { Text("الإعدادات والمفاتيح الإضافية", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF141E2B),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SayGreen.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, SayGreen.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "✅ المزامنة السحابية وأبراج الاتصالات والستلايت مفعّلة تلقائياً",
                            color = SayGreen,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (!userEmail.isNullOrBlank()) {
                            Text("الحساب المتصل: $userEmail", color = Color.White, fontSize = 13.sp)
                        }
                        Text(
                            "المفاتيح أدناه اختيارية تماماً لو أردت استخدام مصادر إضافية (MapTiler / Sentinel / OpenCelliD / RTDB مخصص).",
                            color = SayTextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                    }
                }

                if (currentMode != AppMode.PICKER) {
                    OutlinedButton(
                        onClick = onSwitchMode,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("switch_device_mode_btn"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Filled.SwapHoriz, contentDescription = null, tint = SayAccent)
                        Spacer(Modifier.width(8.dp))
                        Text("تبديل وضع الجهاز (سيارة / جوال)", color = SayAccent, fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("sign_out_btn"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, SayRed.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = Color(0xFFF87171))
                    Spacer(Modifier.width(8.dp))
                    Text("تسجيل الخروج من حساب Google", color = Color(0xFFF87171), fontWeight = FontWeight.Bold)
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.12f), modifier = Modifier.padding(vertical = 4.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SayAccent.copy(alpha = 0.12f),
                    border = BorderStroke(1.2.dp, SayAccent.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = SayAccent, modifier = Modifier.size(20.dp))
                            Text(
                                "مستشار سيارتي الذكي (مفتاح Gemini API)",
                                color = Color.White,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        Text(
                            "للنسخ المثبّتة يدوياً (APK من GitHub) على الجوال وشاشة السيارة: أدخل مفتاح Gemini المجاني الخاص بك من Google AI Studio ليعمل المستشار فوراً بدون قيود App Check.",
                            color = SayTextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                        KeyField(
                            label = "مفتاح Gemini API الخاص بك",
                            hint = "AIzaSy...",
                            helper = "يُحفظ محلياً على جهازك فقط — اتركه فارغاً لاستخدام التحقق الافتراضي",
                            value = gemini,
                            onValueChange = {
                                gemini = it
                                geminiTestStatus = null
                            },
                            tag = "key_gemini_input"
                        )
                        geminiTestStatus?.let { (ok, msg) ->
                            Text(
                                text = msg,
                                color = if (ok) SayGreen else Color(0xFFFCA5A5),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (geminiTesting) return@Button
                                    val trimmed = gemini.trim()
                                    if (trimmed.isBlank()) {
                                        Keys.set("gemini", "")
                                        geminiTestStatus = Pair(true, "تم مسح المفتاح والعودة للوضع الافتراضي")
                                        return@Button
                                    }
                                    geminiTesting = true
                                    geminiTestStatus = null
                                    scope.launch {
                                        val res = DirectGeminiRestClient.verifyApiKey(trimmed)
                                        geminiTesting = false
                                        res.onSuccess { model ->
                                            Keys.set("gemini", trimmed)
                                            geminiTestStatus = Pair(true, "✅ المفتاح شغّال وتم الحفظ ($model)")
                                        }.onFailure { err ->
                                            geminiTestStatus = Pair(false, "⚠️ تعذّر التحقق من المفتاح: ${err.message?.take(70) ?: "تأكد من نسخه بالكامل"}")
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("test_gemini_key_btn")
                            ) {
                                if (geminiTesting) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                } else {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("اختبار وحفظ", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1)
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))
                                        )
                                    }
                                },
                                border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("open_gemini_apikey_page_btn")
                            ) {
                                Icon(Icons.Filled.OpenInNew, contentDescription = null, tint = SayAccent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("مفتاح مجاني", color = SayAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.12f), modifier = Modifier.padding(vertical = 4.dp))
                Text("🚦 كشف الزحام الحي وحساب المسار الأسرع", color = SayAccent, fontSize = 14.sp, fontWeight = FontWeight.Black)
                Text(
                    "التطبيق يحسب الزحام تلقائياً بدون أي مفتاح عبر محرك الذروة وبلاغات المجتمع + معايرة سرعتك الحية. يمكنك إضافة مفتاح Google Routes أو TomTom أدناه للوصول لدقة زحام شوارع حية ثانية بثانية.",
                    color = SayTextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
                KeyField(
                    label = "مفتاح Google Routes API (زحام قوقل — اختياري)",
                    hint = "AIzaSy...",
                    helper = "يطابق أوقات الزحام الحي لخرائط قوقل تماماً مع تلوين المسار بالأخضر والأصفر والأحمر",
                    value = googleRoutes,
                    onValueChange = { googleRoutes = it },
                    tag = "key_google_routes_input"
                )
                KeyField(
                    label = "مفتاح TomTom Traffic API (مجاني 2500 طلب/يوم — اختياري)",
                    hint = "xxxxxxxx...",
                    helper = "مصدر بديل فائق الدقة للزحام الحي والحوادث وتلوين المسار المباشر",
                    value = tomTom,
                    onValueChange = { tomTom = it },
                    tag = "key_tomtom_input"
                )

                HorizontalDivider(color = Color.White.copy(alpha = 0.12f), modifier = Modifier.padding(vertical = 4.dp))
                Text("مفاتيح خرائط وأبراج إضافية (اختيارية)", color = SayTextSecondary, fontSize = 14.sp, fontWeight = FontWeight.Bold)

                KeyField(
                    label = "مفتاح OpenCelliD (إضافي)",
                    hint = "pk.xxxxxxxx...",
                    helper = "أبراج OpenStreetMap تعمل مجاناً؛ أضف OpenCelliD فقط لتحميل قاعدة إضافية",
                    value = openCellId,
                    onValueChange = { openCellId = it },
                    tag = "key_opencellid_input"
                )
                KeyField(
                    label = "مفتاح MapTiler (إضافي)",
                    hint = "xxxxxxxx...",
                    helper = "لخرائط MapTiler الإضافية بجانب خرائط Esri Max المجانية",
                    value = mapTiler,
                    onValueChange = { mapTiler = it },
                    tag = "key_maptiler_input"
                )
                KeyField(
                    label = "معرّف Sentinel Hub (إضافي)",
                    hint = "xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx",
                    helper = "لصور Sentinel-2 المخصصة بجانب EOX و NASA المجانية",
                    value = sentinel,
                    onValueChange = { sentinel = it },
                    tag = "key_sentinel_input"
                )
                KeyField(
                    label = "رابط Firebase RTDB مخصص (اختياري)",
                    hint = "https://your-project-default-rtdb.firebaseio.com",
                    helper = "للتوافق مع أجهزة قديمة تعمل برابط RTDB خارجي",
                    value = firebase,
                    onValueChange = { firebase = it },
                    tag = "key_firebase_input"
                )

                Button(
                    onClick = {
                        Keys.set("gemini", gemini)
                        Keys.set("google_routes", googleRoutes)
                        Keys.set("tomtom", tomTom)
                        Keys.set("firebase", firebase)
                        Keys.set("opencellid", openCellId)
                        Keys.set("maptiler", mapTiler)
                        Keys.set("sentinel", sentinel)
                        MapStyleEngine.reload()
                        onSaved()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("settings_save_btn"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SayGreen)
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("حفظ الإعدادات والمفاتيح", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun KeyField(
    label: String,
    hint: String,
    helper: String,
    value: String,
    onValueChange: (String) -> Unit,
    tag: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                placeholder = { Text(hint, color = SayMuted, fontSize = 13.sp) },
                trailingIcon = if (value.isNotEmpty()) {
                    {
                        IconButton(onClick = { onValueChange("") }) {
                            Icon(Icons.Filled.Clear, contentDescription = "مسح", tint = SayMuted)
                        }
                    }
                } else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(tag)
            )
        }
        Text(helper, color = SayMuted, fontSize = 12.sp)
    }
}
