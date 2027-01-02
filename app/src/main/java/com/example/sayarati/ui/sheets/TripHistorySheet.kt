package com.example.sayarati.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.TripRecord
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayMuted
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.theme.SayTileBg
import com.example.sayarati.ui.viewmodel.SayaratiViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun TripHistorySheetContent(
    vm: SayaratiViewModel,
    onPreviewTrip: (TripRecord) -> Unit,
    onOpenSummary: (TripRecord) -> Unit = {},
    onStartNewTrip: () -> Unit
) {
    val context = LocalContext.current
    val allTrips by vm.trips.collectAsState()
    val pins by AppPrefs.pins.collectAsState()
    var filterMode by remember { mutableIntStateOf(0) } // 0 = All, 1 = Today, 2 = Last 7 days
    var renamingTrip by remember { mutableStateOf<TripRecord?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var deletingTrip by remember { mutableStateOf<TripRecord?>(null) }

    val filteredTrips = remember(allTrips, filterMode) {
        val now = System.currentTimeMillis()
        when (filterMode) {
            1 -> {
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                allTrips.filter { it.endMs >= cal.timeInMillis }
            }
            2 -> allTrips.filter { it.endMs >= now - 7L * 24L * 3600L * 1000L }
            else -> allTrips
        }
    }

    val totalKm = remember(filteredTrips) {
        filteredTrips.sumOf { it.distanceMeters } / 1000.0
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("trip_history_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Sync Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "سجل الرحلات والمسارات",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    "وين راحت السيارة ووين جت — متزامن بين أجهزتك",
                    color = SayTextSecondary,
                    fontSize = 12.sp
                )
            }
            OutlinedButton(
                onClick = { vm.syncNow(showSuccess = true) },
                border = BorderStroke(1.dp, SayBlue.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("history_sync_now_btn")
            ) {
                Icon(Icons.Filled.Sync, contentDescription = "مزامنة الآن", tint = SayBlue, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("مزامنة", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }

        // Summary Stats Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HistoryStatCard(
                label = "الرحلات",
                value = "${filteredTrips.size}",
                accent = SayAccent,
                modifier = Modifier.weight(1f)
            )
            HistoryStatCard(
                label = "المسافة",
                value = String.format(Locale.US, "%.1f كم", totalKm),
                accent = SayGreen,
                modifier = Modifier.weight(1f)
            )
            HistoryStatCard(
                label = "كشتاتي",
                value = "${pins.size}",
                accent = SayBlue,
                modifier = Modifier.weight(1f)
            )
        }

        // Filter Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val labels = listOf("الكل", "اليوم", "آخر 7 أيام")
            labels.forEachIndexed { idx, label ->
                FilterChip(
                    selected = filterMode == idx,
                    onClick = { filterMode = idx },
                    label = { Text(label, fontWeight = FontWeight.Bold, fontSize = 13.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SayAccent.copy(alpha = 0.25f),
                        selectedLabelColor = SayAccent,
                        containerColor = SayTileBg,
                        labelColor = SayTextSecondary
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        // Trips List or Empty State
        if (filteredTrips.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SayTileBg,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(56.dp)
                            .background(SayAccent.copy(alpha = 0.16f), CircleShape)
                    ) {
                        Icon(
                            Icons.Filled.History,
                            contentDescription = null,
                            tint = SayAccent,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Text(
                        "لا توجد رحلات مسجّلة في هذه الفترة",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        "بمجرد تحرك السيارة أو بدء تسجيل طلعة جديدة، ينحفظ المسار هنا تلقائياً ويتزامن بين الجوال والشاشة.",
                        color = SayTextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 19.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = onStartNewTrip,
                        colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("ابدأ تسجيل طلعة جديدة", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredTrips, key = { it.id }) { trip ->
                    TripRecordCard(
                        trip = trip,
                        onClick = { onPreviewTrip(trip) },
                        onSummary = { onOpenSummary(trip) },
                        onRename = {
                            renamingTrip = trip
                            renameInput = trip.customName
                        },
                        onExportGpx = { vm.exportTripGpx(context, trip) },
                        onDelete = { deletingTrip = trip }
                    )
                }
            }
        }
    }

    renamingTrip?.let { trip ->
        AlertDialog(
            onDismissRequest = { renamingTrip = null },
            containerColor = Color(0xFF162130),
            title = { Text("إعادة تسمية المسار", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it.take(60) },
                    label = { Text("اسم المسار (مثال: كشتة الدهناء)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = SayAccent,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("rename_trip_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.renameTrip(trip.id, renameInput)
                        renamingTrip = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("حفظ", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingTrip = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("إلغاء", color = SayTextSecondary)
                }
            }
        )
    }

    deletingTrip?.let { trip ->
        AlertDialog(
            onDismissRequest = { deletingTrip = null },
            containerColor = Color(0xFF162130),
            title = { Text("تأكيد حذف المسار", color = Color.White, fontWeight = FontWeight.Bold) },
            text = { Text("هل تريد حذف هذا المسار نهائياً؟", color = SayTextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        vm.deleteTrip(trip)
                        deletingTrip = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SayRed),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("حذف نهائي", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingTrip = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("إلغاء", color = SayTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun HistoryStatCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = SayTileBg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                value,
                color = accent,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                softWrap = false,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(label, color = SayTextSecondary, fontSize = 11.sp, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun TripRecordCard(
    trip: TripRecord,
    onClick: () -> Unit,
    onSummary: () -> Unit,
    onRename: () -> Unit,
    onExportGpx: () -> Unit,
    onDelete: () -> Unit
) {
    val dateLabel = remember(trip.startMs, trip.endMs) { formatTripHeader(trip.startMs, trip.endMs) }
    val durLabel = remember(trip.durationMinutes) {
        val m = trip.durationMinutes
        if (m < 60) "$m دقيقة" else "${m / 60} س ${m % 60} د"
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SayTileBg,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("trip_card_${trip.id}")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .background(SayGreen.copy(alpha = 0.18f), RoundedCornerShape(12.dp))
            ) {
                Icon(Icons.Filled.Route, contentDescription = null, tint = SayGreen, modifier = Modifier.size(24.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        trip.customName.ifBlank { dateLabel },
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (trip.syncedToCloud) SayBlue.copy(alpha = 0.2f) else SayAccent.copy(alpha = 0.2f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                if (trip.syncedToCloud) Icons.Filled.CloudDone else Icons.Filled.Save,
                                contentDescription = null,
                                tint = if (trip.syncedToCloud) SayBlue else SayAccent,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                if (trip.syncedToCloud) "متزامن" else "محلي",
                                color = if (trip.syncedToCloud) SayBlue else SayAccent,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                if (trip.customName.isNotBlank()) {
                    Text(
                        dateLabel,
                        color = SayTextSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        GeoMath.fmtDist(trip.distanceMeters),
                        color = SayGreen,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text("• $durLabel", color = SayTextSecondary, fontSize = 12.sp, maxLines = 1, softWrap = false)
                    if (trip.maxSpeedKmh > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Icon(Icons.Filled.Speed, contentDescription = null, tint = SayMuted, modifier = Modifier.size(13.dp))
                            Text("${trip.maxSpeedKmh} كم/س", color = SayMuted, fontSize = 12.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onRename,
                            modifier = Modifier.testTag("trip_rename_btn_${trip.id}")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = "إعادة تسمية المسار", tint = SayTextSecondary, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = onExportGpx,
                            modifier = Modifier.testTag("trip_export_gpx_btn_${trip.id}")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = "تصدير GPX", tint = SayBlue, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("trip_delete_btn_${trip.id}")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "حذف المسار", tint = SayRed, modifier = Modifier.size(18.dp))
                        }
                    }
                    Surface(
                        onClick = onSummary,
                        shape = RoundedCornerShape(999.dp),
                        color = SayAccent.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.55f)),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("trip_summary_btn_${trip.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = "ملخص الرحلة الذكي", tint = SayAccent, modifier = Modifier.size(13.dp))
                            Text("ملخص ومشاركة", color = SayAccent, fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

private fun formatTripHeader(startMs: Long, endMs: Long): String {
    val timeFmt = SimpleDateFormat("hh:mm a", Locale("ar"))
    val dayFmt = SimpleDateFormat("d MMM", Locale("ar"))
    val startCal = Calendar.getInstance().apply { timeInMillis = startMs }
    val todayCal = Calendar.getInstance()
    val dayStr = when {
        startCal.get(Calendar.YEAR) == todayCal.get(Calendar.YEAR) &&
            startCal.get(Calendar.DAY_OF_YEAR) == todayCal.get(Calendar.DAY_OF_YEAR) -> "اليوم"
        startCal.get(Calendar.YEAR) == todayCal.get(Calendar.YEAR) &&
            startCal.get(Calendar.DAY_OF_YEAR) == todayCal.get(Calendar.DAY_OF_YEAR) - 1 -> "أمس"
        else -> dayFmt.format(Date(startMs))
    }
    return "$dayStr • ${timeFmt.format(Date(startMs))} ← ${timeFmt.format(Date(endMs))}"
}
