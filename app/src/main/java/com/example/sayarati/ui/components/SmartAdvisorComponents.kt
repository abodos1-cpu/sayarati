package com.example.sayarati.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Sos
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import android.net.Uri
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.example.sayarati.data.AdvisorActionType
import com.example.sayarati.data.AdvisorDrivingReply
import com.example.sayarati.data.DirectGeminiRestClient
import com.example.sayarati.data.Keys
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.Place
import com.example.sayarati.service.HumanArabicVoiceService
import com.example.sayarati.service.VoiceEngine
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayMuted
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.theme.SayTileBg
import com.example.sayarati.ui.viewmodel.AdvisorUiState
import com.example.sayarati.ui.viewmodel.SayaratiViewModel
import kotlinx.coroutines.delay

/**
 * Floating draggable Smart AI Advisor button for the home map screen.
 * Tap -> instant hands-free Arabic voice command; small badge -> full Smart Advisor hub.
 */
@Composable
fun SmartAdvisorFloatingButton(
    loading: Boolean,
    listening: Boolean,
    compact: Boolean,
    editMode: Boolean,
    onVoiceTap: () -> Unit,
    onOpenFullAdvisor: () -> Unit
) {
    val size = if (compact) 52.dp else 58.dp
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.testTag("smart_advisor_fab")
    ) {
        Surface(
            onClick = { if (!editMode) onVoiceTap() },
            shape = CircleShape,
            color = Color.Transparent,
            shadowElevation = 3.dp,
            border = BorderStroke(
                1.6.dp,
                if (listening) SayRed else SayAccent.copy(alpha = 0.85f)
            ),
            modifier = Modifier.size(size)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.background(
                    Brush.linearGradient(
                        if (listening) listOf(Color(0xCCDC2626), Color(0xCC991B1B))
                        else listOf(Color(0xBA0F2942), Color(0xBA1E3A5F))
                    )
                )
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        color = SayAccent,
                        strokeWidth = 2.6.dp,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (listening) Icons.Filled.Mic else Icons.Filled.AutoAwesome,
                        contentDescription = "مستشار سيارتي الذكي بالصوت",
                        tint = if (listening) Color.White else SayAccent,
                        modifier = Modifier.size(if (compact) 24.dp else 27.dp)
                    )
                }
            }
        }
        Surface(
            onClick = { if (!editMode) onOpenFullAdvisor() },
            shape = RoundedCornerShape(999.dp),
            color = Color(0xB80F172A),
            border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.65f)),
            shadowElevation = 2.dp,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("smart_advisor_open_hub_chip")
        ) {
            Text(
                text = if (listening) "استمع…" else "المستشار",
                color = Color.White,
                fontSize = if (compact) 10.sp else 11.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}

/**
 * Compact, auto-dismissing driving-safe reply card on top of the map.
 */
@Composable
fun SmartAdvisorCarCard(
    reply: AdvisorDrivingReply,
    onExecuteAction: (AdvisorActionType, String) -> Unit,
    onReplayVoice: () -> Unit,
    onOpenFullAdvisor: () -> Unit,
    onDismiss: () -> Unit,
    onNavigatePlace: (Place) -> Unit = {},
    onShowPlaceOnMap: (Place) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isSpeaking by HumanArabicVoiceService.isSpeaking.collectAsState()
    LaunchedEffect(reply, isSpeaking) {
        if (!isSpeaking) {
            delay(if (reply.suggestedPlaces.isNotEmpty() || reply.searchingPlaces) 30_000L else 18_000L)
            onDismiss()
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xF5101B2B),
        border = BorderStroke(1.4.dp, SayAccent.copy(alpha = 0.72f)),
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("smart_advisor_car_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = SayAccent, modifier = Modifier.size(19.dp))
                Text(
                    text = reply.title,
                    color = SayAccent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onReplayVoice,
                    modifier = Modifier.testTag("advisor_card_replay_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "إعادة قراءة الرد", tint = SayGreen, modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("advisor_card_dismiss_btn")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "إغلاق رد المستشار", tint = SayTextSecondary, modifier = Modifier.size(20.dp))
                }
            }

            Text(
                text = reply.spokenSummary.ifBlank { reply.detailText },
                color = Color.White,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )

            if (reply.searchingPlaces || reply.suggestedPlaces.isNotEmpty()) {
                AdvisorPlaceResultCards(
                    places = reply.suggestedPlaces,
                    searching = reply.searchingPlaces,
                    onNavigatePlace = onNavigatePlace,
                    onShowPlaceOnMap = onShowPlaceOnMap,
                    compact = true
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (reply.actionType != AdvisorActionType.NONE) {
                    Button(
                        onClick = { onExecuteAction(reply.actionType, reply.actionQuery) },
                        colors = ButtonDefaults.buttonColors(containerColor = SayGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("advisor_card_action_btn")
                    ) {
                        Icon(Icons.Filled.Directions, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = reply.actionLabel.ifBlank { defaultActionLabel(reply.actionType) },
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                OutlinedButton(
                    onClick = onOpenFullAdvisor,
                    border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("advisor_card_open_sheet_btn")
                ) {
                    Text("التفاصيل", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
internal fun AdvisorPlaceResultCards(
    places: List<Place>,
    searching: Boolean,
    onNavigatePlace: (Place) -> Unit,
    onShowPlaceOnMap: (Place) -> Unit,
    compact: Boolean = false
) {
    if (searching && places.isEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 9.dp)
                .testTag("advisor_places_loading"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CircularProgressIndicator(color = SayGreen, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            Text(
                text = "جاري البحث عن أقرب 5 نتائج حقيقية حولك…",
                color = SayTextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
        return
    }
    if (places.isEmpty()) return

    val listModifier = if (compact) {
        Modifier
            .fillMaxWidth()
            .heightIn(max = 205.dp)
            .verticalScroll(rememberScrollState())
    } else {
        Modifier.fillMaxWidth()
    }

    Column(
        modifier = listModifier.testTag("advisor_places_list"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "📍 أقرب ${places.size} نتائج حقيقية (اضغط للعرض أو التوجيه المباشر):",
            color = SayGreen,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Black
        )
        places.take(5).forEachIndexed { idx, place ->
            Surface(
                onClick = { onShowPlaceOnMap(place) },
                shape = RoundedCornerShape(12.dp),
                color = Color.White.copy(alpha = 0.07f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("advisor_place_card_$idx")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = place.icon.ifBlank { "📍" },
                        fontSize = 18.sp
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = place.name,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val detailLine = buildString {
                            place.dist?.let { append(GeoMath.fmtDist(it)) }
                            val subText = place.sub.ifBlank { place.address }
                            if (subText.isNotBlank()) {
                                if (isNotEmpty()) append(" • ")
                                append(subText)
                            }
                        }
                        if (detailLine.isNotBlank()) {
                            Text(
                                text = detailLine,
                                color = SayTextSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Button(
                        onClick = { onNavigatePlace(place) },
                        colors = ButtonDefaults.buttonColors(containerColor = SayGreen),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("advisor_place_nav_$idx")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Directions,
                            contentDescription = "توجيه إلى ${place.name}",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "ودّني",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

/**
 * Visible, dismissible main-screen error card when a hands-free Smart Advisor request fails,
 * with 1-tap access to open the full text/voice Advisor sheet so the user is never stuck.
 */
@Composable
fun SmartAdvisorErrorCard(
    errorMessage: String,
    onRetryVoice: () -> Unit,
    onOpenFullAdvisor: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xF52A1215),
        border = BorderStroke(1.4.dp, SayRed.copy(alpha = 0.78f)),
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("smart_advisor_error_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(19.dp))
                Text(
                    text = "تنبيه مستشار سيارتي",
                    color = Color(0xFFFCA5A5),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("advisor_error_dismiss_btn")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "إغلاق تنبيه المستشار", tint = Color(0xFFFCA5A5), modifier = Modifier.size(20.dp))
                }
            }
            Text(
                text = errorMessage,
                color = Color.White,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val needsKeyHint = ("403" in errorMessage || "app check" in errorMessage.lowercase()) && !Keys.hasGeminiKey()
                Button(
                    onClick = onOpenFullAdvisor,
                    colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("advisor_error_open_sheet_btn")
                ) {
                    Text(
                        if (needsKeyHint) "إضافة مفتاح Gemini" else "فتح المستشار والكتابة",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                OutlinedButton(
                    onClick = onRetryVoice,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("advisor_error_retry_btn")
                ) {
                    Icon(Icons.Filled.Mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("حاول صوتياً", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/**
 * Proactive gentle long-drive rest reminder banner (after 2 hours of continuous driving).
 */
@Composable
fun LongDriveRestBanner(
    drivingMinutes: Int,
    onFindRestStop: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xF517253B),
        border = BorderStroke(1.2.dp, SayBlue.copy(alpha = 0.7f)),
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("long_drive_rest_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Filled.LocalCafe, contentDescription = null, tint = SayAccent, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "تسوق منذ ${drivingMinutes / 60} ساعة متواصلة",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    "توقف 10 دقائق للراحة والقهوة — سلامتك أهم",
                    color = SayTextSecondary,
                    fontSize = 11.5.sp
                )
            }
            Button(
                onClick = onFindRestStop,
                colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.height(48.dp).testTag("long_drive_find_coffee_btn")
            ) {
                Text("أقرب كوفي", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
            }
            IconButton(onClick = onDismiss, modifier = Modifier.testTag("long_drive_dismiss_btn")) {
                Icon(Icons.Filled.Close, contentDescription = "إخفاء تنبيه الاستراحة", tint = SayTextSecondary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/**
 * Full 4-tab «مستشار سيارتي الذكي» hub:
 * 0: Voice & Chat Driving Assistant
 * 1: Smart Kashta & Desert Advisor
 * 2: Car Breakdown & Dashboard Warning Lights (Photo Picker + text)
 * 3: Smart Convoy Coordinator
 */
@Composable
fun SmartAdvisorSheetContent(
    vm: SayaratiViewModel,
    initialTab: Int = 0,
    onExecuteAction: (AdvisorActionType, String) -> Unit,
    onOpenOfflineMaps: () -> Unit,
    onOpenDesertSos: () -> Unit,
    onOpenConvoy: () -> Unit,
    onNavigatePlace: (Place) -> Unit = {},
    onShowPlaceOnMap: (Place) -> Unit = {}
) {
    val context = LocalContext.current
    val sheetScope = rememberCoroutineScope()
    val advisor by vm.advisor.collectAsState()
    val convoy by vm.convoy.collectAsState()
    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    var chatInput by remember { mutableStateOf("") }
    var issueInput by remember { mutableStateOf("") }
    var pickedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var hasPersonalKey by remember { mutableStateOf(Keys.hasGeminiKey()) }
    var showKeyPanel by remember { mutableStateOf(false) }
    var geminiKeyDraft by remember { mutableStateOf(Keys.raw("gemini")) }
    var geminiKeyTesting by remember { mutableStateOf(false) }
    var geminiKeyNote by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    LaunchedEffect(advisor.error, hasPersonalKey) {
        val err = advisor.error.orEmpty()
        if (!hasPersonalKey && ("403" in err || "app check" in err.lowercase())) {
            showKeyPanel = true
        }
    }

    val voiceCtrl = rememberVoiceSearchController(
        onResult = { spoken ->
            if (activeTab == 2) {
                issueInput = spoken
                vm.analyzeCarIssue(spoken, pickedBitmap)
            } else {
                activeTab = 0
                vm.askSmartAdvisor(spoken, speakReply = true, showFloatingCard = false)
            }
        },
        onError = { msg ->
            vm.reportAdvisorError(msg)
            vm.emitToast(msg)
        },
        onAudioResult = { bytes, mime ->
            activeTab = 0
            vm.askSmartAdvisorAudio(bytes, mime, speakReply = true, showFloatingCard = false)
        },
        preferDirectAudio = true
    )

    val uiScope = rememberCoroutineScope()
    // Zero-permission Android Photo Picker (Google Play Policy compliant!) with safe off-thread downsampling
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            uiScope.launch {
                val bmp = withContext(Dispatchers.IO) {
                    runCatching {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            BitmapFactory.decodeStream(stream, null, bounds)
                        }
                        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
                        var sample = 1
                        while (maxDim > 0 && maxDim / sample > 1280) {
                            sample *= 2
                        }
                        val decodeOpts = BitmapFactory.Options().apply {
                            inSampleSize = sample
                            inPreferredConfig = Bitmap.Config.RGB_565
                        }
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            BitmapFactory.decodeStream(stream, null, decodeOpts)
                        }
                    }.getOrNull()
                }
                if (bmp != null) {
                    pickedBitmap = bmp
                    vm.analyzeCarIssue(issueInput, bmp)
                } else {
                    vm.emitToast("تعذّر قراءة الصورة — جرّب صورة أخرى")
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("smart_advisor_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(SayAccent.copy(alpha = 0.18f))
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = SayAccent, modifier = Modifier.size(23.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "مستشار سيارتي الذكي",
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    "مساعد قيادة وكشتات بالصوت البشري العربي وتحليل الطبلون",
                    color = SayTextSecondary,
                    fontSize = 12.sp
                )
            }
            IconButton(
                onClick = { showKeyPanel = !showKeyPanel },
                modifier = Modifier.testTag("advisor_api_key_toggle_btn")
            ) {
                Icon(
                    Icons.Filled.Key,
                    contentDescription = "إعداد مفتاح Gemini API",
                    tint = if (hasPersonalKey) SayGreen else SayAccent
                )
            }
            IconButton(
                onClick = { VoiceEngine.stopAll() },
                modifier = Modifier.testTag("advisor_stop_voice_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "إيقاف الصوت", tint = SayGreen)
            }
        }

        if (showKeyPanel) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF152235),
                border = BorderStroke(1.2.dp, SayAccent.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("advisor_inline_key_panel")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.Key, contentDescription = null, tint = SayAccent, modifier = Modifier.size(18.dp))
                        Text(
                            text = if (hasPersonalKey) "✅ المستشار يعمل بمفتاحك الشخصي" else "تفعيل المستشار بمفتاح Gemini المجاني",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { showKeyPanel = false }) {
                            Icon(Icons.Filled.Close, contentDescription = "إغلاق لوحة المفتاح", tint = SayTextSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                    Text(
                        text = "للنسخ المثبّتة يدوياً على الجوال أو شاشة السيارة: الصق مفتاح Gemini المجاني من Google AI Studio واضغط اختبار وحفظ.",
                        color = SayTextSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = geminiKeyDraft,
                            onValueChange = {
                                geminiKeyDraft = it
                                geminiKeyNote = null
                            },
                            singleLine = true,
                            placeholder = { Text("AIzaSy...", color = SayMuted, fontSize = 13.sp) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = SayAccent,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.25f)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("advisor_inline_gemini_input")
                        )
                    }
                    geminiKeyNote?.let { (ok, msg) ->
                        Text(
                            text = msg,
                            color = if (ok) SayGreen else Color(0xFFFCA5A5),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (geminiKeyTesting) return@Button
                                val trimmed = geminiKeyDraft.trim()
                                if (trimmed.isBlank()) {
                                    Keys.set("gemini", "")
                                    hasPersonalKey = false
                                    geminiKeyNote = Pair(true, "تم مسح المفتاح")
                                    return@Button
                                }
                                geminiKeyTesting = true
                                geminiKeyNote = null
                                sheetScope.launch {
                                    val res = DirectGeminiRestClient.verifyApiKey(trimmed)
                                    geminiKeyTesting = false
                                    res.onSuccess { model ->
                                        Keys.set("gemini", trimmed)
                                        hasPersonalKey = true
                                        vm.clearAdvisorError()
                                        geminiKeyNote = Pair(true, "✅ تم التفعيل بنجاح ($model) — جرّب سؤالك الآن!")
                                        vm.emitToast("✅ تم تفعيل مفتاح مستشار سيارتي بنجاح")
                                    }.onFailure { err ->
                                        geminiKeyNote = Pair(false, "⚠️ المفتاح غير صالح: ${err.message?.take(70) ?: "تأكد من نسخه بالكامل"}")
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("advisor_inline_save_key_btn")
                        ) {
                            if (geminiKeyTesting) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            } else {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("اختبار وحفظ", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Black, maxLines = 1)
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
                            border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.65f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("advisor_inline_get_key_btn")
                        ) {
                            Icon(Icons.Filled.OpenInNew, contentDescription = null, tint = SayAccent, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("احصل عليه", color = SayAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }

        // 4 Tabs
        val tabs = listOf(
            Triple(0, "المساعد", Icons.Filled.AutoAwesome),
            Triple(1, "الكشتات", Icons.Filled.Terrain),
            Triple(2, "الأعطال", Icons.Filled.Build),
            Triple(3, "القافلة", Icons.Filled.Groups)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tabs.forEach { (idx, label, icon) ->
                val sel = activeTab == idx
                Surface(
                    onClick = { activeTab = idx },
                    shape = RoundedCornerShape(12.dp),
                    color = if (sel) SayAccent else SayTileBg,
                    border = BorderStroke(1.dp, if (sel) SayAccent else Color.White.copy(alpha = 0.12f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("advisor_tab_$idx")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        if (voiceCtrl.isListening()) {
            val sec = voiceCtrl.recordingSeconds()
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xE87F1D1D),
                border = BorderStroke(1.2.dp, Color(0xFFFCA5A5)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("advisor_sheet_recording_bar")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Text(
                        text = when {
                            voiceCtrl.isDirectAudio() && voiceCtrl.hasHeardSpeech() ->
                                "🎤 أسمعك (${sec} ث)… سيُرسل تلقائياً عند السكوت"
                            voiceCtrl.isDirectAudio() ->
                                "🎤 تكلّم الآن (${sec} ث)… يُرسل تلقائياً بعد انتهاء كلامك"
                            else -> "جاري الاستماع…"
                        },
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { voiceCtrl.stop() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF991B1B)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("إرسال الآن", fontSize = 12.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }

        if (advisor.error != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SayRed.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, SayRed.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("advisor_sheet_error_banner")
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = advisor.error!!,
                        color = Color(0xFFFCA5A5),
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { vm.clearAdvisorError() }) {
                        Icon(Icons.Filled.Close, contentDescription = "إخفاء الخطأ", tint = Color(0xFFFCA5A5), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        when (activeTab) {
            0 -> AdvisorChatTab(
                advisor = advisor,
                input = chatInput,
                onInputChange = { chatInput = it },
                onSend = { q ->
                    if (q.isNotBlank()) {
                        chatInput = ""
                        vm.askSmartAdvisor(q, speakReply = true, showFloatingCard = false)
                    }
                },
                onMic = { voiceCtrl.start() },
                onExecuteAction = onExecuteAction,
                onNavigatePlace = onNavigatePlace,
                onShowPlaceOnMap = onShowPlaceOnMap
            )
            1 -> AdvisorKashtaTab(
                advisor = advisor,
                onAnalyze = { vm.runKashtaAdvisorBriefing() },
                onOpenOfflineMaps = onOpenOfflineMaps,
                onOpenDesertSos = onOpenDesertSos
            )
            2 -> AdvisorCarIssueTab(
                advisor = advisor,
                issueText = issueInput,
                pickedBitmap = pickedBitmap,
                onIssueChange = { issueInput = it },
                onPickPhoto = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onClearPhoto = { pickedBitmap = null },
                onAnalyze = { desc -> vm.analyzeCarIssue(desc, pickedBitmap) },
                onMic = { voiceCtrl.start() }
            )
            3 -> AdvisorConvoyTab(
                convoyActive = convoy.active,
                memberCount = convoy.members.size,
                roomName = convoy.roomName,
                advisor = advisor,
                onAnalyze = { vm.analyzeLiveConvoy() },
                onOpenConvoy = onOpenConvoy
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun AdvisorChatTab(
    advisor: AdvisorUiState,
    input: String,
    onInputChange: (String) -> Unit,
    onSend: (String) -> Unit,
    onMic: () -> Unit,
    onExecuteAction: (AdvisorActionType, String) -> Unit,
    onNavigatePlace: (Place) -> Unit,
    onShowPlaceOnMap: (Place) -> Unit
) {
    val quickPrompts = listOf(
        "أقرب بنشر",
        "أقرب صيدلية",
        "مطعم قريب",
        "ورشة سيارات",
        "وين روضة خريم",
        "هل الجو مناسب للكشتة اليوم؟"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        quickPrompts.forEach { q ->
            Surface(
                onClick = { onSend(q) },
                shape = RoundedCornerShape(999.dp),
                color = SayTileBg,
                border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.4f)),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(q, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
    }

    if (advisor.chatMessages.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SayTileBg,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("اسألني بالصوت أو الكتابة أثناء القيادة", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Black)
                Text(
                    "مثال: «ودّني أقرب كوفي هادئ»، «أبغى محطة بنزين قريبة»، «هل فيه برج تغطية حولي؟»، أو «غرزت السيارة في النفود وش أسوي؟».",
                    color = SayTextSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp
                )
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            advisor.chatMessages.takeLast(8).forEach { msg ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (msg.isUser) SayBlue.copy(alpha = 0.24f) else SayTileBg,
                    border = BorderStroke(1.dp, if (msg.isUser) SayBlue.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.09f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            if (msg.isUser) "أنت" else "مستشار سيارتي",
                            color = if (msg.isUser) SayBlue else SayAccent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(msg.text, color = Color.White, fontSize = 13.5.sp, lineHeight = 20.sp)
                        if (!msg.isUser && (msg.searchingPlaces || msg.suggestedPlaces.isNotEmpty())) {
                            AdvisorPlaceResultCards(
                                places = msg.suggestedPlaces,
                                searching = msg.searchingPlaces,
                                onNavigatePlace = onNavigatePlace,
                                onShowPlaceOnMap = onShowPlaceOnMap,
                                compact = false
                            )
                        }
                        if (!msg.isUser && msg.actionType != AdvisorActionType.NONE) {
                            Button(
                                onClick = { onExecuteAction(msg.actionType, msg.actionQuery) },
                                colors = ButtonDefaults.buttonColors(containerColor = SayGreen),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text(
                                    msg.actionLabel.ifBlank { defaultActionLabel(msg.actionType) },
                                    color = Color.White,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (advisor.loading) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(color = SayAccent, strokeWidth = 2.4.dp, modifier = Modifier.size(18.dp))
            Text("المستشار يجهّز لك الرد…", color = SayAccent, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        IconButton(
            onClick = onMic,
            modifier = Modifier
                .background(SayGreen.copy(alpha = 0.2f), CircleShape)
                .testTag("advisor_chat_mic_btn")
        ) {
            Icon(Icons.Filled.Mic, contentDescription = "تحدث للمستشار", tint = SayGreen)
        }
        OutlinedTextField(
            value = input,
            onValueChange = { if (it.length <= 240) onInputChange(it) },
            placeholder = { Text("اكتب سؤالك للمستشار…", fontSize = 13.sp) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(
                onSend = {
                    if (input.isNotBlank() && !advisor.loading) {
                        onSend(input)
                    }
                }
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = SayAccent,
                unfocusedBorderColor = Color.White.copy(alpha = 0.22f)
            ),
            modifier = Modifier.weight(1f).testTag("advisor_chat_input")
        )
        IconButton(
            onClick = { onSend(input) },
            enabled = input.isNotBlank() && !advisor.loading,
            modifier = Modifier
                .background(SayAccent.copy(alpha = if (input.isNotBlank()) 0.9f else 0.25f), CircleShape)
                .testTag("advisor_chat_send_btn")
        ) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال", tint = Color.White)
        }
    }
}

@Composable
private fun AdvisorKashtaTab(
    advisor: AdvisorUiState,
    onAnalyze: () -> Unit,
    onOpenOfflineMaps: () -> Unit,
    onOpenDesertSos: () -> Unit
) {
    Button(
        onClick = onAnalyze,
        enabled = !advisor.kashtaLoading,
        colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("advisor_kashta_analyze_btn")
    ) {
        if (advisor.kashtaLoading) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.4.dp, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("جاري تحليل الطقس والأبراج والغروب…", color = Color.White, fontWeight = FontWeight.Black)
        } else {
            Icon(Icons.Filled.Terrain, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("حلّل جاهزية البر والكشتة الآن", color = Color.White, fontWeight = FontWeight.Black)
        }
    }

    val b = advisor.kashtaBriefing
    if (b != null) {
        val badgeColor = when (b.readinessLevel) {
            "ممتاز" -> SayGreen
            "حذر شديد" -> SayRed
            else -> SayAccent
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SayTileBg,
            border = BorderStroke(1.5.dp, badgeColor.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(b.headline, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                    Surface(shape = RoundedCornerShape(999.dp), color = badgeColor.copy(alpha = 0.22f)) {
                        Text(
                            b.readinessLevel,
                            color = badgeColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                if (b.timingAdvice.isNotBlank()) {
                    Text("☀️ الطقس والتوقيت: ${b.timingAdvice}", color = Color.White, fontSize = 13.sp, lineHeight = 19.sp)
                }
                if (b.coverageAdvice.isNotBlank()) {
                    Text("📡 التغطية والخرائط: ${b.coverageAdvice}", color = SayTextSecondary, fontSize = 12.5.sp, lineHeight = 19.sp)
                }
                if (b.checklist.isNotEmpty()) {
                    Text("توصيات سريعة قبل التحرك:", color = SayAccent, fontSize = 12.5.sp, fontWeight = FontWeight.Black)
                    b.checklist.forEach { item ->
                        Text("• $item", color = Color.White, fontSize = 12.5.sp, lineHeight = 18.sp)
                    }
                }
            }
        }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
            onClick = onOpenOfflineMaps,
            border = BorderStroke(1.dp, SayGreen.copy(alpha = 0.65f)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).height(48.dp)
        ) {
            Icon(Icons.Filled.CloudDownload, contentDescription = null, tint = SayGreen, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(5.dp))
            Text("خرائط بدون نت", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
        OutlinedButton(
            onClick = onOpenDesertSos,
            border = BorderStroke(1.dp, SayRed.copy(alpha = 0.7f)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).height(48.dp)
        ) {
            Icon(Icons.Filled.Sos, contentDescription = null, tint = SayRed, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(5.dp))
            Text("طوارئ البر SOS", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun AdvisorCarIssueTab(
    advisor: AdvisorUiState,
    issueText: String,
    pickedBitmap: Bitmap?,
    onIssueChange: (String) -> Unit,
    onPickPhoto: () -> Unit,
    onClearPhoto: () -> Unit,
    onAnalyze: (String) -> Unit,
    onMic: () -> Unit
) {
    Text(
        "اختر صورة للمبة الطبلون أو اكتب/تحدث بالمشكلة ليعطيك المستشار مستوى الخطورة وخطوات التصرف الآمن فوراً:",
        color = SayTextSecondary,
        fontSize = 12.5.sp,
        lineHeight = 18.sp
    )

    val presets = listOf(
        "غرزت السيارة في النفود",
        "لمبة المكينة صفراء شغالة",
        "حرارة المحرك ارتفعت فجأة",
        "لمبة ضغط الزيت حمراء",
        "بنشر في طريق مقطوع"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        presets.forEach { preset ->
            Surface(
                onClick = {
                    onIssueChange(preset)
                    onAnalyze(preset)
                },
                shape = RoundedCornerShape(999.dp),
                color = SayTileBg,
                border = BorderStroke(1.dp, SayRed.copy(alpha = 0.45f)),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(preset, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
    }

    // Zero-permission Photo Picker button + preview
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = onPickPhoto,
            border = BorderStroke(1.2.dp, SayAccent.copy(alpha = 0.7f)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).height(48.dp).testTag("advisor_pick_photo_btn")
        ) {
            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = SayAccent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("اختر صورة لمبة الطبلون", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(
            onClick = onMic,
            modifier = Modifier
                .background(SayGreen.copy(alpha = 0.2f), CircleShape)
                .testTag("advisor_issue_mic_btn")
        ) {
            Icon(Icons.Filled.Mic, contentDescription = "صف المشكلة بالصوت", tint = SayGreen)
        }
    }

    if (pickedBitmap != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                bitmap = pickedBitmap.asImageBitmap(),
                contentDescription = "صورة لمبة الطبلون المختارة",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
            Text("تم إرفاق الصورة لتحليلها بالذكاء الاصطناعي", color = SayGreen, fontSize = 12.sp, modifier = Modifier.weight(1f))
            IconButton(onClick = onClearPhoto) {
                Icon(Icons.Filled.Close, contentDescription = "إزالة الصورة", tint = SayMuted)
            }
        }
    }

    OutlinedTextField(
        value = issueText,
        onValueChange = { if (it.length <= 240) onIssueChange(it) },
        placeholder = { Text("صف اللمبة أو العطل (اختياري مع الصورة)…", fontSize = 13.sp) },
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = SayAccent,
            unfocusedBorderColor = Color.White.copy(alpha = 0.22f)
        ),
        modifier = Modifier.fillMaxWidth().testTag("advisor_issue_input")
    )

    Button(
        onClick = { onAnalyze(issueText) },
        enabled = !advisor.issueLoading && (issueText.isNotBlank() || pickedBitmap != null),
        colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("advisor_issue_analyze_btn")
    ) {
        if (advisor.issueLoading) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.4.dp, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("جاري تشخيص المشكلة…", color = Color.White, fontWeight = FontWeight.Black)
        } else {
            Text("حلّل المشكلة وأعطني الخطوات الآمنة", color = Color.White, fontWeight = FontWeight.Black)
        }
    }

    val adv = advisor.carIssueAdvice
    if (adv != null) {
        val sevColor = when {
            adv.severity.contains("فوراً") -> SayRed
            adv.severity.contains("آمن") -> SayGreen
            else -> SayAccent
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SayTileBg,
            border = BorderStroke(1.6.dp, sevColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(adv.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                    Surface(shape = RoundedCornerShape(999.dp), color = sevColor.copy(alpha = 0.22f)) {
                        Text(
                            adv.severity,
                            color = sevColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(adv.explanation, color = SayTextSecondary, fontSize = 13.sp, lineHeight = 19.sp)
                adv.steps.forEachIndexed { idx, step ->
                    Text("${idx + 1}. $step", color = Color.White, fontSize = 13.sp, lineHeight = 19.sp)
                }
            }
        }
    }
}

@Composable
private fun AdvisorConvoyTab(
    convoyActive: Boolean,
    memberCount: Int,
    roomName: String,
    advisor: AdvisorUiState,
    onAnalyze: () -> Unit,
    onOpenConvoy: () -> Unit
) {
    if (!convoyActive) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SayTileBg,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("لست منضماً لقافلة حالياً", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
                Text(
                    "أنشئ قافلة كشتة أو انضم لسيارات ربعك ليقوم المستشار بمتابعة المسافات واقتراح نقاط التجمع صوتياً.",
                    color = SayTextSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp
                )
                Button(
                    onClick = onOpenConvoy,
                    colors = ButtonDefaults.buttonColors(containerColor = SayGreen),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("فتح القافلة الجماعية", color = Color.White, fontWeight = FontWeight.Black)
                }
            }
        }
        return
    }

    Button(
        onClick = onAnalyze,
        enabled = !advisor.convoyLoading,
        colors = ButtonDefaults.buttonColors(containerColor = SayGreen),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("advisor_convoy_analyze_btn")
    ) {
        if (advisor.convoyLoading) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.4.dp, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("جاري قراءة مواقع القافلة…", color = Color.White, fontWeight = FontWeight.Black)
        } else {
            Text("تحليل حالة «$roomName» ($memberCount سيارات)", color = Color.White, fontWeight = FontWeight.Black)
        }
    }

    val ca = advisor.convoyAdvice
    if (ca != null) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SayTileBg,
            border = BorderStroke(1.3.dp, SayGreen.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(ca.statusHeadline, color = SayGreen, fontSize = 15.sp, fontWeight = FontWeight.Black)
                Text(ca.regroupAdvice, color = Color.White, fontSize = 13.sp, lineHeight = 19.sp)
                ca.alerts.forEach { al ->
                    Text("⚠️ $al", color = SayAccent, fontSize = 12.5.sp)
                }
            }
        }
    }
}

private fun defaultActionLabel(type: AdvisorActionType): String = when (type) {
    AdvisorActionType.SEARCH_PLACE, AdvisorActionType.SEARCH_NEARBY_CATEGORY -> "عرض على الخريطة"
    AdvisorActionType.OPEN_KASHTA -> "افتح دليل الكشتات"
    AdvisorActionType.OPEN_SOS -> "وضع طوارئ البر"
    AdvisorActionType.OPEN_PLANNER -> "مخطط الرحلة"
    AdvisorActionType.OPEN_OFFLINE_MAPS -> "خرائط بدون نت"
    AdvisorActionType.OPEN_CONVOY -> "افتح القافلة"
    AdvisorActionType.NONE -> "تنفيذ"
}
