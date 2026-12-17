package com.example.sayarati.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

val SayBg = Color(0xFF0F1720)
val SayCard = Color(0xF0162130)
val SayTileBg = Color(0xFF1B2836)
val SayAccent = Color(0xFFF97316) // برتقالي رملي
val SayGreen = Color(0xFF22C55E)
val SayBlue = Color(0xFF2563EB)
val SayRed = Color(0xFFDC2626)
val SayAmber = Color(0xFFFBBF24)
val SayMuted = Color(0xFF94A3B8)
val SayTextSecondary = Color(0xFFCBD5E1)

private val SayaratiColorScheme = darkColorScheme(
    primary = SayAccent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF7C2D12),
    onPrimaryContainer = Color(0xFFFFEDD5),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF082F49),
    secondaryContainer = Color(0xFF1E293B),
    onSecondaryContainer = Color(0xFFE2E8F0),
    background = SayBg,
    onBackground = Color.White,
    surface = SayBg,
    onSurface = Color.White,
    surfaceVariant = SayTileBg,
    onSurfaceVariant = SayTextSecondary,
    outline = Color(0xFF334155)
)

@Composable
fun SayaratiTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = SayaratiColorScheme,
            content = content
        )
    }
}
