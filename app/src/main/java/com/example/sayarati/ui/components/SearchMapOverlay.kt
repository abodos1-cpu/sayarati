package com.example.sayarati.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.ThumbUp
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.data.PlaceReviewDoc
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.NearbyCat
import com.example.sayarati.model.Place
import com.example.sayarati.model.kNearbyCats
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.viewmodel.SearchMapUiState
import com.example.sayarati.ui.viewmodel.SearchQuickFilter
import com.example.sayarati.ui.viewmodel.SearchSortMode
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Strictly sanitizes OSM phone numbers before handing them to Intent.ACTION_DIAL.
 * Rejects USSD / DTMF control characters (*, #, ;, ,) and non-phone payloads.
 */
internal fun sanitizeDialPhone(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() || trimmed.contains('*') || trimmed.contains('#') || trimmed.contains(';')) {
        return null
    }
    val hasPlus = trimmed.startsWith("+")
    val digits = trimmed.filter { it.isDigit() }
    if (digits.length !in 6..18) return null
    return if (hasPlus) "+$digits" else digits
}

/**
 * Reusable Place Insights, Popularity/Demand Meter, and Cloud Community Ratings section
 * used both in the live Map Search Overlay and the full Place Detail Bottom Sheet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaceInsightsSection(
    place: Place,
    recommended: Boolean,
    enriching: Boolean = false,
    darkCard: Boolean = true,
    reviews: List<PlaceReviewDoc> = emptyList(),
    reviewsLoading: Boolean = false,
    onToggleRecommend: (() -> Unit)? = null,
    onSubmitReview: ((rating: Int, recommended: Boolean, comment: String) -> Unit)? = null
) {
    val context = LocalContext.current
    val effectivePop = (place.popularityPct + if (recommended) 4 else 0).coerceIn(0, 99)
    val animProgress by animateFloatAsState(
        targetValue = (effectivePop / 100f).coerceIn(0f, 1f),
        animationSpec = tween(420),
        label = "pop_bar"
    )
    val popTint = when {
        effectivePop >= 82 -> Color(0xFF10B981)
        effectivePop >= 68 -> Color(0xFFF59E0B)
        else -> Color(0xFF38BDF8)
    }
    val textPrimary = if (darkCard) Color.White else Color(0xFF0F172A)
    val subTextColor = if (darkCard) SayTextSecondary else Color(0xFF475569)
    val surfaceBg = if (darkCard) Color.White.copy(alpha = 0.06f) else Color(0xFFF1F5F9)

    var showReviewEditor by remember(place.name, place.lat, place.lng) { mutableStateOf(false) }
    var draftRating by remember(place.name, place.lat, place.lng) { mutableIntStateOf(5) }
    var draftComment by remember(place.name, place.lat, place.lng) { mutableStateOf("") }

    val avgRating = place.communityRating ?: if (reviews.isNotEmpty()) {
        reviews.map { it.rating.toDouble() }.average()
    } else null
    val reviewCount = maxOf(place.communityCount, reviews.size)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // 1. Live Popularity & Demand Gauge + Community Rating Badge
        if (effectivePop > 0 || avgRating != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = surfaceBg,
                border = BorderStroke(1.dp, popTint.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Filled.LocalFireDepartment,
                                contentDescription = null,
                                tint = popTint,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "الإقبال والرغبة: ${place.popularityLabel.ifBlank { "إقبال جيد" }}",
                                color = textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (avgRating != null && reviewCount > 0) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color(0xFFF59E0B).copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        text = "⭐ ${"%.1f".format(Locale.US, avgRating)} ($reviewCount)",
                                        color = Color(0xFFF59E0B),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            if (effectivePop > 0) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = popTint.copy(alpha = 0.18f)
                                ) {
                                    Text(
                                        text = "$effectivePop%",
                                        color = popTint,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (effectivePop > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (darkCard) Color.White.copy(alpha = 0.12f) else Color(0xFFE2E8F0))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(animProgress)
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(popTint.copy(alpha = 0.72f), popTint)
                                        )
                                    )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = place.peakStatus.ifBlank { "مؤشر بناءً على بيانات المكان وتقييمات المجتمع" },
                            color = subTextColor,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (onSubmitReview != null) {
                                Surface(
                                    onClick = { showReviewEditor = !showReviewEditor },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (showReviewEditor) Color(0xFFF59E0B) else Color.Transparent,
                                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.65f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("place_rate_toggle_btn")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.RateReview,
                                            contentDescription = "قيّم المكان",
                                            tint = if (showReviewEditor) Color.White else Color(0xFFF59E0B),
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "قيّم",
                                            color = if (showReviewEditor) Color.White else Color(0xFFF59E0B),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            if (onToggleRecommend != null) {
                                Surface(
                                    onClick = onToggleRecommend,
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (recommended) popTint else Color.Transparent,
                                    border = BorderStroke(1.dp, popTint.copy(alpha = 0.6f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("place_recommend_btn")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.ThumbUp,
                                            contentDescription = "أرشّح هذا المكان",
                                            tint = if (recommended) Color.White else popTint,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = if (recommended) "مرشّح ✓" else "أرشّحه",
                                            color = if (recommended) Color.White else popTint,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Inline Cloud Community Review Composer (1-tap expandable)
                    if (showReviewEditor && onSubmitReview != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "تقييمك لمجتمع سيارتي:",
                                    color = textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    (1..5).forEach { star ->
                                        IconButton(
                                            onClick = { draftRating = star },
                                            modifier = Modifier.testTag("place_star_$star")
                                        ) {
                                            Icon(
                                                imageVector = if (star <= draftRating) Icons.Filled.Star else Icons.Filled.StarBorder,
                                                contentDescription = "تقييم $star نجوم",
                                                tint = Color(0xFFF59E0B),
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = draftComment,
                                onValueChange = { if (it.length <= 140) draftComment = it },
                                singleLine = true,
                                placeholder = {
                                    Text("ملاحظة مختصرة (مثلاً: القهوة ممتازة ومواقف سهلة)", fontSize = 12.sp)
                                },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = textPrimary,
                                    unfocusedTextColor = textPrimary,
                                    focusedBorderColor = SayAccent,
                                    unfocusedBorderColor = subTextColor.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("place_review_input")
                            )
                            Button(
                                onClick = {
                                    onSubmitReview(draftRating, draftRating >= 4, draftComment.trim())
                                    showReviewEditor = false
                                    draftComment = ""
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("place_review_submit_btn")
                            ) {
                                Text("نشر التقييم لمجتمع سيارتي ⭐", color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp)
                            }
                        }
                    }

                    // Top 2 recent community notes (compact)
                    val notes = reviews.filter { it.comment.isNotBlank() }.take(2)
                    if (notes.isNotEmpty()) {
                        Column(
                            modifier = Modifier.padding(top = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            notes.forEach { rev ->
                                Text(
                                    text = "⭐${rev.rating} ${rev.authorName}: «${rev.comment}»",
                                    color = subTextColor,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else if (reviewsLoading) {
                        Text("جاري جلب تقييمات مجتمع سيارتي…", color = subTextColor, fontSize = 11.sp)
                    }
                }
            }
        }

        // 2. Real Venue Metadata: Hours, Cuisine, Brand, Services, Direct Phone (sanitized)
        val safePhone = remember(place.phone) { sanitizeDialPhone(place.phone) }
        val hasMeta = place.cuisine.isNotBlank() ||
            place.openingHours.isNotBlank() ||
            place.features.isNotEmpty() ||
            safePhone != null

        if (enriching && !hasMeta) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 2.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = SayAccent
                )
                Text("جاري جلب تفاصيل المكان…", color = subTextColor, fontSize = 12.sp)
            }
        } else if (hasMeta) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (place.cuisine.isNotBlank()) {
                    InfoBadgePill("🍽️ ${place.cuisine}", SayAccent, darkCard)
                }
                if (place.openingHours.isNotBlank()) {
                    val hrLabel = if (place.openingHours.equals("24/7", true)) {
                        "مفتوح 24 ساعة"
                    } else {
                        place.openingHours.take(26)
                    }
                    InfoBadgePill("🕒 $hrLabel", SayGreen, darkCard)
                }
                place.features.forEach { feat ->
                    InfoBadgePill(feat, SayBlue, darkCard)
                }
                if (safePhone != null) {
                    Surface(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$safePhone")))
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        color = SayGreen.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, SayGreen.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("place_phone_call_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.Call, contentDescription = "اتصال بالمكان", tint = SayGreen, modifier = Modifier.size(13.dp))
                            Text(safePhone, color = SayGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoBadgePill(text: String, accent: Color, darkCard: Boolean) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = accent.copy(alpha = if (darkCard) 0.16f else 0.12f),
        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.35f))
    ) {
        Text(
            text = text,
            color = if (darkCard) Color.White.copy(alpha = 0.94f) else Color(0xFF0F172A),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

/**
 * Top floating Map Search Header Bar — shows active category/query count,
 * On-Route badge, Voice Mic button, Nearby/Popularity sort toggle,
 * quick category switcher, and instant client-side Quick Filter pills.
 */
@Composable
fun MapSearchTopStrip(
    state: SearchMapUiState,
    onPickCategory: (NearbyCat) -> Unit,
    onSelectFilter: (SearchQuickFilter) -> Unit,
    onOpenSearchInput: () -> Unit,
    onVoiceSearch: (() -> Unit)? = null,
    onToggleSort: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hc = rememberHudColors()
    val baseTitle = when {
        state.category != null -> "${state.category.icon} ${state.category.label}"
        state.query.isNotBlank() -> "🔍 ${state.query}"
        else -> "نتائج البحث"
    }
    val title = if (state.alongRoute) "$baseTitle • على طريقي 🛣️" else baseTitle

    Column(
        modifier = modifier
            .widthIn(max = 580.dp)
            .fillMaxWidth()
            .padding(horizontal = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = hc.surface,
            border = BorderStroke(1.dp, if (state.alongRoute) SayGreen.copy(alpha = 0.65f) else hc.border),
            shadowElevation = 8.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("map_search_close_btn")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "إغلاق نتائج البحث", tint = hc.textPrimary)
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenSearchInput)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = title,
                        color = hc.textPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            state.loading -> if (state.alongRoute) "جاري البحث على مسارك…" else "جاري البحث السريع حولك…"
                            state.error != null -> state.error
                            state.alongRoute -> "${state.results.size} خيار مباشر على طريقك • اضغط لإضافته كمحطة"
                            else -> "${state.results.size} خيار معروض على الخريطة • اضغط أي دبوس"
                        },
                        color = if (state.error != null) SayRed else hc.textSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (state.loading) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(horizontal = 10.dp)
                            .size(20.dp),
                        strokeWidth = 2.4.dp,
                        color = SayAccent
                    )
                } else if (state.results.size > 1) {
                    Surface(
                        onClick = onToggleSort,
                        shape = RoundedCornerShape(12.dp),
                        color = if (state.sortMode == SearchSortMode.POPULAR) SayAccent.copy(alpha = 0.18f) else hc.chipBg,
                        border = BorderStroke(
                            1.dp,
                            if (state.sortMode == SearchSortMode.POPULAR) SayAccent else hc.border
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("map_search_sort_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                if (state.sortMode == SearchSortMode.POPULAR) Icons.Filled.LocalFireDepartment else Icons.Filled.NearMe,
                                contentDescription = "ترتيب النتائج",
                                tint = if (state.sortMode == SearchSortMode.POPULAR) SayAccent else hc.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (state.sortMode == SearchSortMode.POPULAR) "الأكثر إقبالاً" else "الأقرب",
                                color = if (state.sortMode == SearchSortMode.POPULAR) SayAccent else hc.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (onVoiceSearch != null) {
                    IconButton(
                        onClick = onVoiceSearch,
                        modifier = Modifier.testTag("map_search_voice_btn")
                    ) {
                        Icon(Icons.Filled.Mic, contentDescription = "بحث صوتي", tint = SayGreen)
                    }
                }

                IconButton(
                    onClick = onOpenSearchInput,
                    modifier = Modifier.testTag("map_search_edit_btn")
                ) {
                    Icon(Icons.Filled.Search, contentDescription = "بحث جديد", tint = SayAccent)
                }
            }
        }

        // Quick 1-tap category switcher directly on the map
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            kNearbyCats.forEach { cat ->
                val active = state.category?.id == cat.id
                Surface(
                    onClick = { onPickCategory(cat) },
                    shape = RoundedCornerShape(999.dp),
                    color = if (active) (if (state.alongRoute) SayGreen else SayAccent) else hc.surface,
                    border = BorderStroke(
                        1.dp,
                        if (active) (if (state.alongRoute) SayGreen else SayAccent) else hc.border
                    ),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("map_cat_${cat.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(cat.icon, fontSize = 14.sp)
                        Text(
                            cat.label,
                            color = if (active) Color.White else hc.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Instant 0ms Quick Filters row (only shown when results are loaded)
        if (!state.loading && state.rawResults.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SearchQuickFilter.entries.forEach { f ->
                    val selected = state.filter == f
                    Surface(
                        onClick = { onSelectFilter(f) },
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) SayBlue else hc.surface.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, if (selected) SayBlue else hc.border),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("map_filter_${f.name.lowercase()}")
                    ) {
                        Text(
                            text = f.label,
                            color = if (selected) Color.White else hc.textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = if (selected) FontWeight.Black else FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Bottom floating interactive Place Card + horizontal mini-carousel of ALL mapped search options.
 * Supports On-Route detour badges & 1-tap "Add as Route Stop" during active navigation,
 * plus live Cloud Community ratings & reviews.
 */
@Composable
fun MapSearchBottomDeck(
    state: SearchMapUiState,
    recommendedIds: Set<String>,
    reviews: List<PlaceReviewDoc> = emptyList(),
    reviewsLoading: Boolean = false,
    onSelectIndex: (Int) -> Unit,
    onStartNav: (Place) -> Unit,
    onAddRouteStop: ((Place) -> Unit)? = null,
    onOpenDetails: (Place) -> Unit,
    onSavePin: (Place) -> Unit,
    onToggleRecommend: (Place) -> Unit,
    onSubmitReview: ((Place, Int, Boolean, String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (state.results.isEmpty()) return
    val context = LocalContext.current
    val hc = rememberHudColors()
    val selIdx = state.selectedIndex.coerceIn(0, state.results.lastIndex)
    val selected = state.results[selIdx]
    val recKey = "${selected.name}|${"%.4f".format(Locale.US, selected.lat)}|${"%.4f".format(Locale.US, selected.lng)}"
    val isRecommended = recKey in recommendedIds
    val listState = rememberLazyListState()

    LaunchedEffect(selIdx) {
        if (selIdx in state.results.indices) {
            listState.animateScrollToItem(selIdx)
        }
    }

    val etaMinutes = selected.dist?.let { d -> ((d / 1000.0) / 42.0 * 60.0).roundToInt().coerceAtLeast(1) }

    Column(
        modifier = modifier
            .widthIn(max = 580.dp)
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        // 1. Selected Place Rich Details, Popularity & Community Reviews Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = if (hc.isDark) Color(0xF5111827) else Color(0xFAFFFFFF),
            border = BorderStroke(1.2.dp, (if (state.alongRoute) SayGreen else SayAccent).copy(alpha = 0.55f)),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("map_search_selected_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (state.alongRoute) SayGreen else SayAccent),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "#${selIdx + 1}",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${selected.icon} ${selected.name}",
                            color = if (hc.isDark) Color.White else Color(0xFF0F172A),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val metaLine = buildList {
                            if (state.alongRoute && selected.detourMinutes != null) {
                                add("🛣️ +${selected.detourMinutes} د على طريقك")
                            }
                            if (selected.sub.isNotBlank()) add(selected.sub)
                            if (selected.dist != null) {
                                val distTxt = GeoMath.fmtDist(selected.dist)
                                add(if (!state.alongRoute && etaMinutes != null) "$distTxt • ~$etaMinutes د" else distTxt)
                            }
                        }.joinToString(" • ")
                        if (metaLine.isNotBlank()) {
                            Text(
                                text = metaLine,
                                color = if (state.alongRoute) SayGreen else (if (hc.isDark) SayTextSecondary else Color(0xFF475569)),
                                fontSize = 12.sp,
                                fontWeight = if (state.alongRoute) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val uri = Uri.parse(
                                "geo:${selected.lat},${selected.lng}?q=${Uri.encode("${selected.name} ${selected.address}")}"
                            )
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        border = BorderStroke(1.dp, if (hc.isDark) Color.White.copy(alpha = 0.22f) else Color(0xFFCBD5E1)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("map_search_google_reviews_btn")
                    ) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = "تقييمات قوقل",
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "قوقل",
                            color = if (hc.isDark) Color.White else Color(0xFF0F172A),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Live Popularity / Demand Meter, Venue Metadata & Community Ratings
                PlaceInsightsSection(
                    place = selected,
                    recommended = isRecommended,
                    enriching = state.enrichingSelected,
                    darkCard = hc.isDark,
                    reviews = reviews,
                    reviewsLoading = reviewsLoading,
                    onToggleRecommend = { onToggleRecommend(selected) },
                    onSubmitReview = if (onSubmitReview != null) {
                        { rating, rec, note -> onSubmitReview(selected, rating, rec, note) }
                    } else null
                )

                // Primary Actions Row (all 48.dp touch targets)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.alongRoute && onAddRouteStop != null) {
                        Button(
                            onClick = { onAddRouteStop(selected) },
                            colors = ButtonDefaults.buttonColors(containerColor = SayGreen),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.45f)
                                .height(48.dp)
                                .testTag("map_search_add_stop_btn")
                        ) {
                            Icon(Icons.Filled.AddLocationAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(6.dp))
                            val detourTxt = selected.detourMinutes?.let { " (+$it د)" } ?: ""
                            Text("إضافة كمحطة$detourTxt", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Black)
                        }
                        OutlinedButton(
                            onClick = { onStartNav(selected) },
                            border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.65f)),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("map_search_nav_btn")
                        ) {
                            Icon(Icons.Filled.Directions, contentDescription = "انطلق مباشرة", tint = SayAccent, modifier = Modifier.size(18.dp))
                        }
                    } else {
                        Button(
                            onClick = { onStartNav(selected) },
                            colors = ButtonDefaults.buttonColors(containerColor = SayGreen),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.35f)
                                .height(48.dp)
                                .testTag("map_search_nav_btn")
                        ) {
                            Icon(Icons.Filled.Directions, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("انطلق للمكان", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
                        }
                    }
                    OutlinedButton(
                        onClick = { onSavePin(selected) },
                        border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.65f)),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("map_search_save_btn")
                    ) {
                        Icon(Icons.Filled.BookmarkAdd, contentDescription = "حفظ", tint = SayAccent, modifier = Modifier.size(18.dp))
                    }
                    OutlinedButton(
                        onClick = { onOpenDetails(selected) },
                        border = BorderStroke(1.dp, if (hc.isDark) Color.White.copy(alpha = 0.25f) else Color(0xFFCBD5E1)),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("map_search_more_btn")
                    ) {
                        Text(
                            "المزيد",
                            color = if (hc.isDark) Color.White else Color(0xFF0F172A),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 2. Horizontal Quick Picker Strip for ALL options on the map
        if (state.results.size > 1) {
            LazyRow(
                state = listState,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                contentPadding = PaddingValues(horizontal = 2.dp)
            ) {
                itemsIndexed(state.results) { idx, place ->
                    val isSel = idx == selIdx
                    val selBg = if (state.alongRoute) SayGreen else SayAccent
                    Surface(
                        onClick = { onSelectIndex(idx) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSel) selBg else hc.surface,
                        border = BorderStroke(1.dp, if (isSel) Color.White.copy(alpha = 0.6f) else hc.border),
                        shadowElevation = if (isSel) 6.dp else 3.dp,
                        modifier = Modifier
                            .widthIn(min = 142.dp, max = 215.dp)
                            .heightIn(min = 52.dp)
                            .testTag("map_search_chip_$idx")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(if (isSel) Color.White.copy(alpha = 0.24f) else selBg.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "${idx + 1}",
                                    color = if (isSel) Color.White else selBg,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = place.name,
                                    color = if (isSel) Color.White else hc.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subParts = buildList {
                                    if (state.alongRoute && place.detourMinutes != null) {
                                        add("+${place.detourMinutes} د")
                                    } else {
                                        place.dist?.let { add(GeoMath.fmtDist(it)) }
                                    }
                                    if (place.communityRating != null) {
                                        add("⭐ ${"%.1f".format(Locale.US, place.communityRating)}")
                                    } else if (place.popularityPct > 0) {
                                        add("🔥 ${place.popularityPct}%")
                                    }
                                }.joinToString(" • ")
                                if (subParts.isNotBlank()) {
                                    Text(
                                        text = subParts,
                                        color = if (isSel) Color.White.copy(alpha = 0.88f) else hc.textSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
