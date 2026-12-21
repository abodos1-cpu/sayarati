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
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.NearbyCat
import com.example.sayarati.model.Place
import com.example.sayarati.model.kNearbyCats
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayMuted
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.theme.SayTileBg
import com.example.sayarati.ui.viewmodel.SearchMapUiState
import com.example.sayarati.ui.viewmodel.SearchSortMode
import kotlin.math.roundToInt

/**
 * Reusable Place Insights & Popularity/Demand Meter section used both in the
 * live Map Search Overlay and the full Place Detail Bottom Sheet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaceInsightsSection(
    place: Place,
    recommended: Boolean,
    enriching: Boolean = false,
    darkCard: Boolean = true,
    onToggleRecommend: (() -> Unit)? = null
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
    val subTextColor = if (darkCard) SayTextSecondary else Color(0xFF475569)
    val surfaceBg = if (darkCard) Color.White.copy(alpha = 0.06f) else Color(0xFFF1F5F9)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // 1. Live Popularity & Demand Gauge
        if (effectivePop > 0) {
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
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Filled.LocalFireDepartment,
                                contentDescription = null,
                                tint = popTint,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "الإقبال والرغبة: ${place.popularityLabel.ifBlank { "إقبال جيد" }}",
                                color = if (darkCard) Color.White else Color(0xFF0F172A),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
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

                    // Smooth gradient progress bar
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = place.peakStatus.ifBlank { "مؤشر بناءً على بيانات المكان والوقت الحالي" },
                            color = subTextColor,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (onToggleRecommend != null) {
                            Surface(
                                onClick = onToggleRecommend,
                                shape = RoundedCornerShape(999.dp),
                                color = if (recommended) popTint else Color.Transparent,
                                border = BorderStroke(1.dp, popTint.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .heightIn(min = 32.dp)
                                    .testTag("place_recommend_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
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
            }
        }

        // 2. Real Venue Metadata: Hours, Cuisine, Brand, Services, Direct Phone
        val hasMeta = place.cuisine.isNotBlank() ||
            place.openingHours.isNotBlank() ||
            place.features.isNotEmpty() ||
            place.phone.isNotBlank()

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
                if (place.phone.isNotBlank()) {
                    Surface(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${place.phone}")))
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        color = SayGreen.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, SayGreen.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.Call, contentDescription = "اتصال", tint = SayGreen, modifier = Modifier.size(13.dp))
                            Text(place.phone, color = SayGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
 * Nearby/Popularity sort toggle, quick category switcher, and Close button.
 */
@Composable
fun MapSearchTopStrip(
    state: SearchMapUiState,
    onPickCategory: (NearbyCat) -> Unit,
    onOpenSearchInput: () -> Unit,
    onToggleSort: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hc = rememberHudColors()
    val title = when {
        state.category != null -> "${state.category.icon} ${state.category.label}"
        state.query.isNotBlank() -> "🔍 ${state.query}"
        else -> "نتائج البحث"
    }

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
            border = BorderStroke(1.dp, hc.border),
            shadowElevation = 8.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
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
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            state.loading -> "جاري البحث السريع حولك…"
                            state.error != null -> state.error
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
                    color = if (active) SayAccent else hc.surface,
                    border = BorderStroke(1.dp, if (active) SayAccent else hc.border),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .heightIn(min = 40.dp)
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
    }
}

/**
 * Bottom floating interactive Place Card + horizontal mini-carousel of ALL mapped search options.
 * Keeps the upper 65% of the map completely open so the user sees every pin and picks freely.
 */
@Composable
fun MapSearchBottomDeck(
    state: SearchMapUiState,
    recommendedIds: Set<String>,
    onSelectIndex: (Int) -> Unit,
    onStartNav: (Place) -> Unit,
    onOpenDetails: (Place) -> Unit,
    onSavePin: (Place) -> Unit,
    onToggleRecommend: (Place) -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.results.isEmpty()) return
    val context = LocalContext.current
    val hc = rememberHudColors()
    val selIdx = state.selectedIndex.coerceIn(0, state.results.lastIndex)
    val selected = state.results[selIdx]
    val recKey = "${selected.name}|${"%.4f".format(java.util.Locale.US, selected.lat)}|${"%.4f".format(java.util.Locale.US, selected.lng)}"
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
        // 1. Selected Place Rich Details & Popularity Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = if (hc.isDark) Color(0xF5111827) else Color(0xFAFFFFFF),
            border = BorderStroke(1.2.dp, SayAccent.copy(alpha = 0.55f)),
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
                    // Rank pin badge matching map marker
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(SayAccent),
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
                            if (selected.sub.isNotBlank()) add(selected.sub)
                            if (selected.dist != null) {
                                val distTxt = GeoMath.fmtDist(selected.dist)
                                add(if (etaMinutes != null) "$distTxt • ~$etaMinutes د" else distTxt)
                            }
                        }.joinToString(" • ")
                        if (metaLine.isNotBlank()) {
                            Text(
                                text = metaLine,
                                color = if (hc.isDark) SayTextSecondary else Color(0xFF475569),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    // Open Google Maps Reviews directly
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

                // Live Popularity / Demand Meter & Real Venue Details
                PlaceInsightsSection(
                    place = selected,
                    recommended = isRecommended,
                    enriching = state.enrichingSelected,
                    darkCard = hc.isDark,
                    onToggleRecommend = { onToggleRecommend(selected) }
                )

                // Primary Actions Row (48.dp touch targets)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                    Surface(
                        onClick = { onSelectIndex(idx) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSel) SayAccent else hc.surface,
                        border = BorderStroke(1.dp, if (isSel) Color.White.copy(alpha = 0.6f) else hc.border),
                        shadowElevation = if (isSel) 6.dp else 3.dp,
                        modifier = Modifier
                            .widthIn(min = 142.dp, max = 210.dp)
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
                                    .background(if (isSel) Color.White.copy(alpha = 0.24f) else SayAccent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "${idx + 1}",
                                    color = if (isSel) Color.White else SayAccent,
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
                                    place.dist?.let { add(GeoMath.fmtDist(it)) }
                                    if (place.popularityPct > 0) add("🔥 ${place.popularityPct}%")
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
