package com.example.sayarati.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.model.UiLayoutStyle
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen

/**
 * Floating top comparison studio bar shown while the user is live-previewing & comparing
 * all professional UI layouts directly over the interactive map before choosing one.
 */
@Composable
fun LiveLayoutComparisonBar(
    previewStyle: UiLayoutStyle,
    simulateDriving: Boolean,
    onSelectPreviewStyle: (UiLayoutStyle) -> Unit,
    onToggleSimulateDriving: () -> Unit,
    onOpenCardsComparison: () -> Unit,
    onApplyAndSave: () -> Unit,
    onCancelPreview: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xF50A1220),
        border = BorderStroke(1.4.dp, SayAccent.copy(alpha = 0.75f)),
        shadowElevation = 14.dp,
        modifier = modifier
            .statusBarsPadding()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .fillMaxWidth()
            .testTag("live_layout_comparison_bar")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Row 1: Title + Simulate Driving Toggle + Save/Cancel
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
                    Icon(Icons.Filled.Style, contentDescription = null, tint = SayAccent, modifier = Modifier.size(16.dp))
                    Text(
                        text = "معاينة افتراضية للمقارنة",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        onClick = onToggleSimulateDriving,
                        shape = RoundedCornerShape(999.dp),
                        color = if (simulateDriving) SayBlue.copy(alpha = 0.28f) else Color(0xFF1E293B),
                        border = BorderStroke(1.dp, if (simulateDriving) Color(0xFF38BDF8) else Color(0xFF475569)),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .testTag("preview_sim_drive_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color(0xFF7DD3FC), modifier = Modifier.size(14.dp))
                            Text(
                                text = if (simulateDriving) "محاكاة 92" else "فعلي",
                                color = Color.White,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Surface(
                        onClick = onApplyAndSave,
                        shape = RoundedCornerShape(999.dp),
                        color = SayGreen,
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .testTag("preview_apply_layout_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = "اعتماد الواجهة", tint = Color.White, modifier = Modifier.size(15.dp))
                            Text("اعتماد", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Black)
                        }
                    }

                    Surface(
                        onClick = onCancelPreview,
                        shape = CircleShape,
                        color = Color(0xFF1E293B),
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("preview_cancel_layout_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Close, contentDescription = "إغلاق المعاينة", tint = Color.White, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }

            // Row 2: Instant 1-Tap Switcher Pills for ALL Layouts
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UiLayoutStyle.entries.forEach { style ->
                    val selected = previewStyle == style
                    Surface(
                        onClick = { onSelectPreviewStyle(style) },
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) SayAccent else Color(0xFF162033),
                        border = BorderStroke(1.dp, if (selected) Color.White else Color(0xFF334155)),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("preview_chip_${style.id}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = style.shortLabel,
                                color = if (selected) Color(0xFF0F172A) else Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
                Surface(
                    onClick = onOpenCardsComparison,
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFF1E293B),
                    border = BorderStroke(1.dp, Color(0xFF475569)),
                    modifier = Modifier.heightIn(min = 40.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Filled.Compare, contentDescription = "مقارنة", tint = Color(0xFF93C5FD), modifier = Modifier.size(14.dp))
                        Text("مقارنة", color = Color(0xFF93C5FD), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * Interactive Bottom Sheet displaying visual mini-wireframe previews & pros of every layout
 * so the user can compare them side-by-side and launch 1-tap Live Virtual Preview on the map.
 */
@Composable
fun LayoutComparisonSheetContent(
    currentStyle: UiLayoutStyle,
    onStartLivePreview: (UiLayoutStyle) -> Unit,
    onApplyDirect: (UiLayoutStyle) -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("layout_comparison_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Style, contentDescription = null, tint = SayAccent)
                Column {
                    Text("استوديو معاينة ومقارنة الواجهات", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                    Text("جرّب كل واجهة بشكل حي على الخريطة قبل اعتمادها", color = Color(0xFF94A3B8), fontSize = 11.5.sp)
                }
            }
        }

        UiLayoutStyle.entries.forEach { style ->
            val isCurrent = currentStyle == style
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (isCurrent) Color(0xFF0E233A) else Color(0xFF111A2B),
                border = BorderStroke(
                    width = if (isCurrent) 1.8.dp else 1.dp,
                    color = if (isCurrent) SayBlue else Color(0xFF283A56)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("layout_card_${style.id}")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Visual Schematic Mini-Preview drawn cleanly with Compose Canvas
                        LayoutMiniWireframe(
                            style = style,
                            modifier = Modifier.size(width = 96.dp, height = 62.dp)
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = style.titleAr,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isCurrent) SayGreen.copy(alpha = 0.22f) else SayAccent.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = if (isCurrent) "الواجهة الحالية • ${style.badgeAr}" else style.badgeAr,
                                    color = if (isCurrent) SayGreen else SayAccent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = style.summaryAr,
                                color = Color(0xFFCBD5E1),
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onStartLivePreview(style) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("layout_preview_btn_${style.id}")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("معاينة حية", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { onApplyDirect(style) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isCurrent) SayGreen else SayBlue
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("layout_apply_btn_${style.id}")
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isCurrent) "معتمدة" else "اعتماد", fontSize = 12.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onClose,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
                .heightIn(min = 48.dp)
        ) {
            Text("إغلاق", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun LayoutMiniWireframe(style: UiLayoutStyle, modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .background(Color(0xFF0A1424), RoundedCornerShape(10.dp))
    ) {
        val w = size.width
        val h = size.height
        // Map base
        drawRoundRect(
            color = Color(0xFF1B2C46),
            topLeft = Offset(2f, 2f),
            size = Size(w - 4f, h - 4f),
            cornerRadius = CornerRadius(10f, 10f)
        )
        // Route blue line
        drawLine(
            color = Color(0xFF38BDF8),
            start = Offset(w * 0.48f, h * 0.85f),
            end = Offset(w * 0.52f, h * 0.18f),
            strokeWidth = 3f
        )

        when (style) {
            UiLayoutStyle.CARPLAY_PRO -> {
                // Right Obsidian Dock
                drawRoundRect(
                    color = Color(0xFF060B14),
                    topLeft = Offset(w * 0.76f, 2f),
                    size = Size(w * 0.22f, h - 4f),
                    cornerRadius = CornerRadius(8f, 8f)
                )
                for (i in 0..3) {
                    drawRoundRect(
                        color = if (i == 1) Color(0xFFF97316) else Color(0xFF2563EB),
                        topLeft = Offset(w * 0.80f, h * (0.12f + i * 0.21f)),
                        size = Size(w * 0.14f, h * 0.14f),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }
                // Left Zoom Pill
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.85f),
                    topLeft = Offset(w * 0.06f, h * 0.26f),
                    size = Size(w * 0.10f, h * 0.48f),
                    cornerRadius = CornerRadius(8f, 8f)
                )
                // Top Status Pill
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.85f),
                    topLeft = Offset(w * 0.24f, h * 0.09f),
                    size = Size(w * 0.40f, h * 0.16f),
                    cornerRadius = CornerRadius(8f, 8f)
                )
            }
            UiLayoutStyle.MBUX_SPLIT -> {
                // Left 38% Carbon Cockpit Panel
                drawRoundRect(
                    color = Color(0xFF060B14),
                    topLeft = Offset(3f, 3f),
                    size = Size(w * 0.38f, h - 6f),
                    cornerRadius = CornerRadius(8f, 8f)
                )
                drawRoundRect(
                    color = Color(0xFF38BDF8).copy(alpha = 0.45f),
                    topLeft = Offset(7f, h * 0.44f),
                    size = Size(w * 0.30f, h * 0.20f),
                    cornerRadius = CornerRadius(5f, 5f)
                )
                drawRoundRect(
                    color = Color(0xFFF59E0B),
                    topLeft = Offset(7f, h * 0.72f),
                    size = Size(w * 0.14f, h * 0.16f),
                    cornerRadius = CornerRadius(5f, 5f)
                )
                drawRoundRect(
                    color = Color(0xFF38BDF8),
                    topLeft = Offset(7f + w * 0.16f, h * 0.72f),
                    size = Size(w * 0.14f, h * 0.16f),
                    cornerRadius = CornerRadius(5f, 5f)
                )
                // Right Slim Control Rail
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.8f),
                    topLeft = Offset(w * 0.86f, h * 0.24f),
                    size = Size(w * 0.09f, h * 0.56f),
                    cornerRadius = CornerRadius(8f, 8f)
                )
            }
            UiLayoutStyle.MINIMAL_CLEAN -> {
                // Top Unified Search Pill
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.90f),
                    topLeft = Offset(w * 0.08f, h * 0.09f),
                    size = Size(w * 0.84f, h * 0.17f),
                    cornerRadius = CornerRadius(10f, 10f)
                )
                // Side Slim Rail
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.85f),
                    topLeft = Offset(w * 0.07f, h * 0.34f),
                    size = Size(w * 0.09f, h * 0.36f),
                    cornerRadius = CornerRadius(8f, 8f)
                )
                // Bottom Floating 4-Icon Pill
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.90f),
                    topLeft = Offset(w * 0.10f, h * 0.76f),
                    size = Size(w * 0.80f, h * 0.17f),
                    cornerRadius = CornerRadius(10f, 10f)
                )
            }
            UiLayoutStyle.AUTO_SMART -> {
                // Split preview representing Car + Phone adaptive
                drawRoundRect(
                    color = Color(0xFF060B14),
                    topLeft = Offset(3f, 3f),
                    size = Size(w * 0.34f, h - 6f),
                    cornerRadius = CornerRadius(7f, 7f)
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.88f),
                    topLeft = Offset(w * 0.42f, h * 0.74f),
                    size = Size(w * 0.52f, h * 0.18f),
                    cornerRadius = CornerRadius(8f, 8f)
                )
                drawCircle(color = SayGreen, radius = 6f, center = Offset(w * 0.86f, h * 0.18f))
            }
            UiLayoutStyle.CLASSIC -> {
                // Top pill + side circles + bottom bar
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.85f),
                    topLeft = Offset(w * 0.25f, h * 0.08f),
                    size = Size(w * 0.50f, h * 0.14f),
                    cornerRadius = CornerRadius(8f, 8f)
                )
                for (i in 0..2) {
                    drawCircle(color = Color.White.copy(alpha = 0.85f), radius = 4.5f, center = Offset(w * 0.12f, h * (0.34f + i * 0.16f)))
                    drawCircle(color = Color.White.copy(alpha = 0.85f), radius = 4.5f, center = Offset(w * 0.88f, h * (0.34f + i * 0.16f)))
                }
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.85f),
                    topLeft = Offset(w * 0.08f, h * 0.74f),
                    size = Size(w * 0.84f, h * 0.20f),
                    cornerRadius = CornerRadius(8f, 8f)
                )
            }
        }
    }
}
