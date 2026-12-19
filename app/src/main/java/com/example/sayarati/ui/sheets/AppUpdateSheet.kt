package com.example.sayarati.ui.sheets

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.BuildConfig
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private val REPO_SLUG_REGEX = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")
private val BUILD_TAG_REGEX = Regex("-b(\\d+)$")

private data class ReleaseInfo(
    val tag: String,
    val title: String,
    val notes: String,
    val htmlUrl: String,
    val hasNewer: Boolean
)

private sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class Ready(val info: ReleaseInfo) : UpdateCheckState
    data class Error(val message: String) : UpdateCheckState
}

private fun normalizeRepoInput(raw: String): String {
    val trimmed = raw.trim().removeSuffix("/")
    val cleaned = trimmed
        .removePrefix("https://github.com/")
        .removePrefix("http://github.com/")
        .removePrefix("github.com/")
        .substringBefore("/releases")
        .substringBefore("/actions")
        .removeSuffix(".git")
        .trim('/')
    return if (REPO_SLUG_REGEX.matches(cleaned)) cleaned else ""
}

private fun isReleaseNewer(tag: String): Boolean {
    val cleanTag = tag.trim().removePrefix("v").removePrefix("V")
    val remoteBuild = BUILD_TAG_REGEX.find(cleanTag)?.groupValues?.getOrNull(1)?.toIntOrNull()
    val remoteSemver = cleanTag.substringBefore("-").split(".").mapNotNull { it.toIntOrNull() }
    val localSemver = BuildConfig.VERSION_NAME.split(".").mapNotNull { it.toIntOrNull() }

    val maxLen = maxOf(remoteSemver.size, localSemver.size)
    for (i in 0 until maxLen) {
        val r = remoteSemver.getOrElse(i) { 0 }
        val l = localSemver.getOrElse(i) { 0 }
        if (r != l) return r > l
    }
    if (remoteBuild != null && BuildConfig.BUILD_NUMBER > 0) {
        return remoteBuild > BuildConfig.BUILD_NUMBER
    }
    return remoteBuild != null && BuildConfig.BUILD_NUMBER == 0
}

private val updateHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()
}

private suspend fun fetchLatestRelease(repoSlug: String): Result<ReleaseInfo> = withContext(Dispatchers.IO) {
    if (!REPO_SLUG_REGEX.matches(repoSlug)) {
        return@withContext Result.failure(IllegalArgumentException("صيغة المستودع غير صحيحة"))
    }
    try {
        val req = Request.Builder()
            .url("https://api.github.com/repos/$repoSlug/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Sayarati-Android/${BuildConfig.VERSION_NAME}")
            .build()
        updateHttpClient.newCall(req).execute().use { resp ->
            when (resp.code) {
                200 -> {
                    val body = resp.body?.string().orEmpty()
                    val obj = JSONObject(body)
                    val tag = obj.optString("tag_name", "").trim()
                    val title = obj.optString("name", tag).ifBlank { tag }
                    val notes = obj.optString("body", "").trim()
                    val fallbackUrl = "https://github.com/$repoSlug/releases/latest"
                    val htmlUrl = obj.optString("html_url", fallbackUrl)
                        .takeIf { it.startsWith("https://github.com/$repoSlug/") }
                        ?: fallbackUrl
                    Result.success(
                        ReleaseInfo(
                            tag = tag,
                            title = title,
                            notes = notes,
                            htmlUrl = htmlUrl,
                            hasNewer = isReleaseNewer(tag)
                        )
                    )
                }
                404 -> Result.failure(IllegalStateException("لا يوجد إصدار منشور بعد، أو المستودع خاص (استخدم زر فتح صفحة التحميل بالأسفل)."))
                else -> Result.failure(IllegalStateException("تعذّر التحقق الآن (رمز ${resp.code}). يمكنك فتح صفحة التحميل مباشرة."))
            }
        }
    } catch (_: Exception) {
        Result.failure(IllegalStateException("تعذّر الاتصال للتحقق من التحديث. تأكد من الإنترنت أو افتح صفحة التحميل مباشرة."))
    }
}

@Composable
fun AppUpdateSheetContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var repoInput by remember { mutableStateOf(AppPrefs.updateRepo) }
    var checkState by remember { mutableStateOf<UpdateCheckState>(UpdateCheckState.Idle) }
    var showRepoField by remember { mutableStateOf(AppPrefs.updateRepo.isBlank()) }

    val normalizedRepo = remember(repoInput) { normalizeRepoInput(repoInput) }

    fun runCheck(slug: String) {
        if (slug.isBlank()) {
            checkState = UpdateCheckState.Error("أدخل رابط أو اسم المستودع أولاً للتحقق من التحديثات.")
            return
        }
        AppPrefs.updateRepo = slug
        repoInput = slug
        checkState = UpdateCheckState.Checking
        scope.launch {
            val res = fetchLatestRelease(slug)
            checkState = res.fold(
                onSuccess = { UpdateCheckState.Ready(it) },
                onFailure = { UpdateCheckState.Error(it.message ?: "تعذّر التحقق من التحديث.") }
            )
        }
    }

    fun openExternalUrl(url: String) {
        if (!url.startsWith("https://github.com/")) return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }
    }

    LaunchedEffect(Unit) {
        val initial = normalizeRepoInput(AppPrefs.updateRepo)
        if (initial.isNotBlank()) {
            runCheck(initial)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                Icons.Filled.SystemUpdate,
                contentDescription = null,
                tint = SayGreen,
                modifier = Modifier.size(28.dp)
            )
            Column {
                Text(
                    "تحديث التطبيق",
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Black
                )
                val buildSuffix = if (BuildConfig.BUILD_NUMBER > 0) " • بناء #${BuildConfig.BUILD_NUMBER}" else ""
                Text(
                    "الإصدار المثبّت حالياً: ${BuildConfig.VERSION_NAME}$buildSuffix",
                    color = SayTextSecondary,
                    fontSize = 12.sp
                )
            }
        }

        // Status Card
        Surface(
            color = Color(0xFF111927),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(
                1.dp,
                when (val s = checkState) {
                    is UpdateCheckState.Ready -> if (s.info.hasNewer) SayGreen.copy(alpha = 0.7f) else SayBlue.copy(alpha = 0.5f)
                    is UpdateCheckState.Error -> SayAccent.copy(alpha = 0.5f)
                    else -> Color.White.copy(alpha = 0.12f)
                }
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (val s = checkState) {
                    UpdateCheckState.Idle -> {
                        Text(
                            "اضغط «التحقق من وجود تحديث» لمعرفة أحدث نسخة منشورة.",
                            color = SayTextSecondary,
                            fontSize = 13.sp
                        )
                    }
                    UpdateCheckState.Checking -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = SayGreen,
                                strokeWidth = 2.5.dp
                            )
                            Text("جاري التحقق من وجود إصدار أحدث…", color = Color.White, fontSize = 13.sp)
                        }
                    }
                    is UpdateCheckState.Ready -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                if (s.info.hasNewer) Icons.Filled.SystemUpdate else Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = if (s.info.hasNewer) SayGreen else SayBlue,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                if (s.info.hasNewer) "يتوفر تحديث جديد: ${s.info.title}" else "التطبيق محدّث لآخر إصدار (${s.info.tag})",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (s.info.notes.isNotBlank()) {
                            Text(
                                s.info.notes.take(260),
                                color = SayTextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                    is UpdateCheckState.Error -> {
                        Text(
                            s.message,
                            color = SayAccent,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        // Primary Action Buttons
        val targetDownloadUrl = when (val s = checkState) {
            is UpdateCheckState.Ready -> s.info.htmlUrl
            else -> if (normalizedRepo.isNotBlank()) "https://github.com/$normalizedRepo/releases/latest" else ""
        }

        if (targetDownloadUrl.isNotBlank()) {
            Button(
                onClick = { openExternalUrl(targetDownloadUrl) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = SayGreen,
                    contentColor = Color(0xFF07130C)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("update_open_download_btn")
            ) {
                Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("فتح صفحة تحميل التحديث في المتصفح", fontSize = 14.sp, fontWeight = FontWeight.Black)
            }
        }

        OutlinedButton(
            onClick = { runCheck(normalizedRepo) },
            enabled = checkState !is UpdateCheckState.Checking && normalizedRepo.isNotBlank(),
            border = BorderStroke(1.dp, SayBlue.copy(alpha = 0.7f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("update_check_now_btn")
        ) {
            Icon(Icons.Filled.Refresh, contentDescription = null, tint = SayBlue, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("التحقق من وجود تحديث الآن", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }

        // Optional / manual repository config
        if (showRepoField) {
            OutlinedTextField(
                value = repoInput,
                onValueChange = { repoInput = it },
                label = { Text("مصدر التحديث (المستخدم/المستودع)", fontSize = 12.sp) },
                placeholder = { Text("مثال: username/sayarati", fontSize = 12.sp) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SayAccent,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedLabelColor = SayAccent,
                    unfocusedLabelColor = SayTextSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("update_repo_input")
            )
            if (repoInput.isNotBlank() && normalizedRepo.isBlank()) {
                Text(
                    "اكتب اسم المستودع بصيغة: اسم_الحساب/اسم_المستودع أو الصق رابطه.",
                    color = SayRed,
                    fontSize = 11.sp
                )
            }
        } else {
            OutlinedButton(
                onClick = { showRepoField = true },
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("update_edit_repo_btn")
            ) {
                Text("تغيير مصدر التحديث ($normalizedRepo)", color = SayTextSecondary, fontSize = 12.sp)
            }
        }

        Text(
            "بعد تنزيل ملف التحديث من المتصفح، اضغط عليه مرة واحدة ليتم التحديث فوق التطبيق الحالي مع الاحتفاظ بجميع أماكنك وإعداداتك.",
            color = SayTextSecondary,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(4.dp))
    }
}
