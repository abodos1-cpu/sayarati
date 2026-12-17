package com.example.sayarati.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.Keys
import com.example.sayarati.data.MapStyleEngine
import com.example.sayarati.model.AppMode
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBg
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayMuted
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.theme.SayTileBg

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onSwitchMode: () -> Unit
) {
    BackHandler { onBack() }

    var firebase by remember { mutableStateOf(Keys.raw("firebase").ifEmpty { Keys.firebaseUrl.takeIf { Keys.isSet(it) } ?: "" }) }
    var openCellId by remember { mutableStateOf(Keys.raw("opencellid").ifEmpty { Keys.openCellId.takeIf { Keys.isSet(it) } ?: "" }) }
    var mapTiler by remember { mutableStateOf(Keys.raw("maptiler").ifEmpty { Keys.mapTiler.takeIf { Keys.isSet(it) } ?: "" }) }
    var sentinel by remember { mutableStateOf(Keys.raw("sentinel").ifEmpty { Keys.sentinel.takeIf { Keys.isSet(it) } ?: "" }) }

    Scaffold(
        containerColor = SayBg,
        topBar = {
            TopAppBar(
                title = { Text("المفاتيح والإعدادات", fontWeight = FontWeight.Bold) },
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
                    color = SayTileBg,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                ) {
                    Text(
                        "كل المفاتيح اختيارية — التطبيق يشتغل بالخرائط المجانية (الصحراء، الستلايت، الملاحة، الكشتات) بدون أي مفاتيح. أضف المفاتيح هنا لتفعيل المزامنة السحابية أو أبراج OpenCelliD أو MapTiler.",
                        color = SayTextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }

                KeyField(
                    label = "رابط Firebase Realtime Database",
                    hint = "https://your-project-default-rtdb.firebaseio.com",
                    helper = "لمتابعة السيارة عن بُعد ومزامنة الكشتات والمظهر بين السيارة والجوال",
                    value = firebase,
                    onValueChange = { firebase = it },
                    tag = "key_firebase_input"
                )
                KeyField(
                    label = "مفتاح OpenCelliD",
                    hint = "pk.xxxxxxxx...",
                    helper = "لتنزيل قاعدة أبراج الاتصالات (STC، موبايلي، زين) للعمل بدون نت",
                    value = openCellId,
                    onValueChange = { openCellId = it },
                    tag = "key_opencellid_input"
                )
                KeyField(
                    label = "مفتاح MapTiler",
                    hint = "xxxxxxxx...",
                    helper = "لخرائط الستلايت الدقيق (Satellite / Hybrid) والبحث المتقدم",
                    value = mapTiler,
                    onValueChange = { mapTiler = it },
                    tag = "key_maptiler_input"
                )
                KeyField(
                    label = "معرّف Sentinel Hub (Copernicus)",
                    hint = "xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx",
                    helper = "لصور أقمار Sentinel-2 خلال آخر 30 يوم (تتبع الربيع والسيول)",
                    value = sentinel,
                    onValueChange = { sentinel = it },
                    tag = "key_sentinel_input"
                )

                Button(
                    onClick = {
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
                    Text("حفظ المفاتيح", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }

                if (AppPrefs.mode.value != AppMode.PICKER) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.12f), modifier = Modifier.padding(vertical = 8.dp))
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
