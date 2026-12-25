package com.example.sayarati.ui.sheets

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AvailableUpdateNotice(
    val versionLabel: String,
    val title: String,
    val directDownloadUrl: String = "",
    val isPlayUpdate: Boolean = false
)

/**
 * Lightweight background update monitor so the Home Screen can display a sleek
 * 1-tap notification pill whenever a newer app version is available to download.
 */
object AppUpdateMonitor {
    private val _notice = MutableStateFlow<AvailableUpdateNotice?>(null)
    val notice: StateFlow<AvailableUpdateNotice?> = _notice.asStateFlow()

    @Volatile private var dismissedForTag: String? = null
    @Volatile private var lastCheckMs: Long = 0L

    fun dismissCurrent() {
        dismissedForTag = _notice.value?.versionLabel
        _notice.value = null
    }

    internal fun publish(notice: AvailableUpdateNotice?) {
        if (notice == null) {
            _notice.value = null
            return
        }
        if (dismissedForTag != null && dismissedForTag == notice.versionLabel) return
        _notice.value = notice
    }

    suspend fun checkInBackground(context: android.content.Context, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastCheckMs < 180_000L) return
        lastCheckMs = now

        // 1. Check Google Play In-App Update availability (non-blocking)
        runCatching {
            val mgr = AppUpdateManagerFactory.create(context.applicationContext)
            mgr.appUpdateInfo.addOnSuccessListener { info ->
                val available = info.installStatus() == InstallStatus.DOWNLOADED ||
                    (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                        (info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) || info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)))
                if (available) {
                    val code = info.availableVersionCode()
                    publish(
                        AvailableUpdateNotice(
                            versionLabel = "v$code",
                            title = if (info.installStatus() == InstallStatus.DOWNLOADED) "التحديث جاهز للتثبيت" else "يتوفر تحديث جديد للتطبيق",
                            isPlayUpdate = true
                        )
                    )
                }
            }
        }

        // 2. Check configured GitHub release (fast 4s timeout, cached)
        val slug = normalizeRepoInput(AppPrefs.updateRepo)
        if (slug.isBlank()) return
        fetchLatestRelease(slug, forceRefresh = force).onSuccess { rel ->
            if (rel.hasNewer) {
                publish(
                    AvailableUpdateNotice(
                        versionLabel = rel.tag.ifBlank { rel.title },
                        title = rel.title.ifBlank { "إصدار جديد ${rel.tag}" },
                        directDownloadUrl = rel.directDownloadUrl,
                        isPlayUpdate = false
                    )
                )
            } else if (_notice.value?.isPlayUpdate != true) {
                publish(null)
            }
        }
    }
}

private val REPO_SLUG_REGEX = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")
private val BUILD_TAG_REGEX = Regex("-b(\\d+)$")

private data class ReleaseInfo(
    val tag: String,
    val title: String,
    val notes: String,
    val htmlUrl: String,
    val directDownloadUrl: String,
    val hasNewer: Boolean
)

private sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class Ready(val info: ReleaseInfo) : UpdateCheckState
    data class Error(val message: String) : UpdateCheckState
}

private sealed interface PlayUpdateState {
    data object Checking : PlayUpdateState
    data object Unavailable : PlayUpdateState
    data class Available(val info: AppUpdateInfo) : PlayUpdateState
    data class Downloading(val progress: Float) : PlayUpdateState
    data object Downloaded : PlayUpdateState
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
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()
}

@Volatile private var cachedReleaseSlug: String = ""
@Volatile private var cachedReleaseAt: Long = 0L
@Volatile private var cachedReleaseInfo: ReleaseInfo? = null

private suspend fun fetchLatestRelease(repoSlug: String, forceRefresh: Boolean = false): Result<ReleaseInfo> = withContext(Dispatchers.IO) {
    if (!REPO_SLUG_REGEX.matches(repoSlug)) {
        return@withContext Result.failure(IllegalArgumentException("صيغة المستودع غير صحيحة"))
    }
    if (!forceRefresh && repoSlug == cachedReleaseSlug && System.currentTimeMillis() - cachedReleaseAt < 120_000L) {
        cachedReleaseInfo?.let { return@withContext Result.success(it) }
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
                    val fallbackPage = "https://github.com/$repoSlug/releases/latest"
                    val htmlUrl = obj.optString("html_url", fallbackPage)
                        .takeIf { it.startsWith("https://github.com/$repoSlug/") }
                        ?: fallbackPage

                    // Extract direct asset download URL so 1 tap starts download immediately without browsing the page
                    var directUrl = ""
                    val assets = obj.optJSONArray("assets")
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.optJSONObject(i) ?: continue
                            val name = asset.optString("name", "")
                            val dl = asset.optString("browser_download_url", "")
                            if (name.endsWith(".apk", ignoreCase = true) &&
                                dl.startsWith("https://github.com/$repoSlug/releases/download/")
                            ) {
                                directUrl = dl
                                break
                            }
                        }
                    }
                    if (directUrl.isBlank()) {
                        directUrl = "https://github.com/$repoSlug/releases/latest/download/sayarati-latest.apk"
                    }

                    val info = ReleaseInfo(
                        tag = tag,
                        title = title,
                        notes = notes,
                        htmlUrl = htmlUrl,
                        directDownloadUrl = directUrl,
                        hasNewer = isReleaseNewer(tag)
                    )
                    cachedReleaseSlug = repoSlug
                    cachedReleaseAt = System.currentTimeMillis()
                    cachedReleaseInfo = info
                    Result.success(info)
                }
                404 -> Result.failure(IllegalStateException("لا يوجد إصدار منشور بعد، أو المستودع خاص (استخدم زر التحميل بالأسفل)."))
                else -> Result.failure(IllegalStateException("تعذّر التحقق الآن (رمز ${resp.code}). يمكنك التحميل مباشرة."))
            }
        }
    } catch (_: Exception) {
        Result.failure(IllegalStateException("تعذّر الاتصال للتحقق من التحديث. تأكد من الإنترنت أو أعد المحاولة."))
    }
}

@Composable
fun AppUpdateSheetContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var repoInput by remember { mutableStateOf(AppPrefs.updateRepo) }
    var checkState by remember { mutableStateOf<UpdateCheckState>(UpdateCheckState.Idle) }
    var showRepoField by remember { mutableStateOf(AppPrefs.updateRepo.isBlank()) }

    // Official Google Play In-App Updates (true 1-tap update directly inside the app when distributed on Play)
    val playUpdateManager = remember(context) { runCatching { AppUpdateManagerFactory.create(context) }.getOrNull() }
    var playState by remember { mutableStateOf<PlayUpdateState>(PlayUpdateState.Checking) }
    var playDownloadProgress by remember { mutableFloatStateOf(0f) }

    val playUpdateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { /* Google Play handles result & state updates via InstallStateUpdatedListener */ }

    DisposableEffect(playUpdateManager) {
        val listener = InstallStateUpdatedListener { state ->
            when (state.installStatus()) {
                InstallStatus.DOWNLOADING -> {
                    val total = state.totalBytesToDownload().coerceAtLeast(1L)
                    val p = (state.bytesDownloaded().toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    playDownloadProgress = p
                    playState = PlayUpdateState.Downloading(p)
                }
                InstallStatus.DOWNLOADED -> {
                    playDownloadProgress = 1f
                    playState = PlayUpdateState.Downloaded
                }
                InstallStatus.INSTALLED -> {
                    playState = PlayUpdateState.Unavailable
                }
                else -> Unit
            }
        }
        runCatching { playUpdateManager?.registerListener(listener) }
        onDispose {
            runCatching { playUpdateManager?.unregisterListener(listener) }
        }
    }

    fun checkPlayStoreUpdate() {
        val mgr = playUpdateManager
        if (mgr == null) {
            playState = PlayUpdateState.Unavailable
            return
        }
        playState = PlayUpdateState.Checking
        runCatching {
            mgr.appUpdateInfo
                .addOnSuccessListener { info ->
                    playState = when {
                        info.installStatus() == InstallStatus.DOWNLOADED -> PlayUpdateState.Downloaded
                        info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                            (info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) || info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)) ->
                            PlayUpdateState.Available(info)
                        else -> PlayUpdateState.Unavailable
                    }
                }
                .addOnFailureListener {
                    playState = PlayUpdateState.Unavailable
                }
        }.onFailure {
            playState = PlayUpdateState.Unavailable
        }
    }

    fun startPlayInAppUpdate(info: AppUpdateInfo) {
        val mgr = playUpdateManager ?: return
        val type = if (info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) {
            AppUpdateType.IMMEDIATE
        } else {
            AppUpdateType.FLEXIBLE
        }
        runCatching {
            mgr.startUpdateFlowForResult(
                info,
                playUpdateLauncher,
                AppUpdateOptions.newBuilder(type).build()
            )
        }
    }

    fun openGooglePlayListing() {
        val pkg = context.packageName
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
        runCatching {
            context.startActivity(marketIntent)
        }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
                )
            }
        }
    }

    val normalizedRepo = remember(repoInput) { normalizeRepoInput(repoInput) }

    fun runCheck(slug: String, forceRefresh: Boolean = false) {
        checkPlayStoreUpdate()
        if (slug.isBlank()) {
            checkState = UpdateCheckState.Idle
            return
        }
        AppPrefs.updateRepo = slug
        repoInput = slug
        checkState = UpdateCheckState.Checking
        scope.launch {
            val res = fetchLatestRelease(slug, forceRefresh = forceRefresh)
            checkState = res.fold(
                onSuccess = { rel ->
                    if (rel.hasNewer) {
                        AppUpdateMonitor.publish(
                            AvailableUpdateNotice(
                                versionLabel = rel.tag.ifBlank { rel.title },
                                title = rel.title.ifBlank { "إصدار جديد ${rel.tag}" },
                                directDownloadUrl = rel.directDownloadUrl,
                                isPlayUpdate = false
                            )
                        )
                    } else {
                        AppUpdateMonitor.publish(null)
                    }
                    UpdateCheckState.Ready(rel)
                },
                onFailure = { UpdateCheckState.Error(it.message ?: "تعذّر التحقق من التحديث.") }
            )
        }
    }

    fun openExternalUrl(url: String) {
        val parsed = url.trim().toHttpUrlOrNull() ?: return
        if (!parsed.isHttps || parsed.host != "github.com" || parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) {
            return
        }
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(parsed.toString())).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    LaunchedEffect(Unit) {
        checkPlayStoreUpdate()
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

        // 1. Official 1-Tap Google Play In-App Update Card (when update is available via Google Play)
        when (val ps = playState) {
            is PlayUpdateState.Available -> {
                Surface(
                    color = Color(0xFF0E2219),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, SayGreen),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "يتوفر تحديث رسمي جاهز للتثبيت المباشر ✨",
                            color = SayGreen,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            "اضغط الزر بالأسفل للتحديث الفوري من داخل التطبيق دون فتح أي صفحة خارجية.",
                            color = SayTextSecondary,
                            fontSize = 12.sp
                        )
                        Button(
                            onClick = { startPlayInAppUpdate(ps.info) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SayGreen,
                                contentColor = Color(0xFF07130C)
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("play_in_app_update_btn")
                        ) {
                            Icon(Icons.Filled.SystemUpdate, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("تحديث مباشر الآن بضغطة زر", fontSize = 14.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
            is PlayUpdateState.Downloading -> {
                Surface(
                    color = Color(0xFF111927),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, SayGreen.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "جاري تحميل التحديث داخل التطبيق… ${(playDownloadProgress * 100).toInt()}%",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        LinearProgressIndicator(
                            progress = { playDownloadProgress },
                            color = SayGreen,
                            trackColor = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            PlayUpdateState.Downloaded -> {
                Button(
                    onClick = { runCatching { playUpdateManager?.completeUpdate() } },
                    colors = ButtonDefaults.buttonColors(containerColor = SayGreen, contentColor = Color(0xFF07130C)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("play_complete_update_btn")
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("اكتمل التحميل — اضغط لإعادة التشغيل والتثبيت الآن", fontSize = 13.sp, fontWeight = FontWeight.Black)
                }
            }
            PlayUpdateState.Unavailable -> {
                Surface(
                    color = Color(0xFF101B29),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, SayBlue.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "التحديث المباشر من داخل التطبيق (Google Play)",
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "التنزيل والتثبيت المباشر داخل التطبيق بدون فتح المتصفح يعمل تلقائياً عند تثبيت التطبيق عبر Google Play (على الجوال أو شاشة السيارة)، لأن سياسة أندرويد ومتجر Play تمنع تثبيت ملفات APK مباشرة من خارج المتجر.",
                            color = SayTextSecondary,
                            fontSize = 11.5.sp
                        )
                        OutlinedButton(
                            onClick = { openGooglePlayListing() },
                            border = BorderStroke(1.dp, SayGreen.copy(alpha = 0.7f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("open_google_play_update_btn")
                        ) {
                            Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = SayGreen, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("فتح صفحة التطبيق في Google Play", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            else -> Unit
        }

        // 2. Direct Release Status Card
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

        // Primary 1-Tap Direct Download Button (skips browsing the Releases webpage!)
        val directDownloadUrl = when (val s = checkState) {
            is UpdateCheckState.Ready -> s.info.directDownloadUrl
            else -> if (normalizedRepo.isNotBlank()) {
                "https://github.com/$normalizedRepo/releases/latest/download/sayarati-latest.apk"
            } else ""
        }
        val releasePageUrl = when (val s = checkState) {
            is UpdateCheckState.Ready -> s.info.htmlUrl
            else -> if (normalizedRepo.isNotBlank()) "https://github.com/$normalizedRepo/releases/latest" else ""
        }

        if (directDownloadUrl.isNotBlank()) {
            Button(
                onClick = { openExternalUrl(directDownloadUrl) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = SayGreen,
                    contentColor = Color(0xFF07130C)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("update_direct_download_btn")
            ) {
                Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("تنزيل التحديث مباشرة بضغطة زر", fontSize = 14.sp, fontWeight = FontWeight.Black)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { runCheck(normalizedRepo, forceRefresh = true) },
                enabled = checkState !is UpdateCheckState.Checking,
                border = BorderStroke(1.dp, SayBlue.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("update_check_now_btn")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, tint = SayBlue, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("فحص الآن", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            if (releasePageUrl.isNotBlank()) {
                OutlinedButton(
                    onClick = { openExternalUrl(releasePageUrl) },
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("update_open_download_btn")
                ) {
                    Icon(Icons.Filled.OpenInBrowser, contentDescription = null, tint = SayTextSecondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("تفاصيل الإصدار", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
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
            "يدعم التحديث المباشر من داخل التطبيق تلقائياً عند التثبيت عبر متجر Google Play، ويبدأ تنزيل أحدث نسخة مباشرة بضغطة واحدة دون تصفح أي صفحة عند التثبيت المباشر — مع الاحتفاظ بجميع أماكنك وإعداداتك.",
            color = SayTextSecondary,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(4.dp))
    }
}
