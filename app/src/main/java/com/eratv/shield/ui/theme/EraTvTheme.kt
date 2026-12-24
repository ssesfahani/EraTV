package com.eratv.shield.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

object EraTvColors {
    val Background = Color(0xFF06070A)
    val Surface = Color(0xFF0C0E14)
    val SurfaceElevated = Color(0xFF141822)
    val FocusWash = Color(0x1FFFFFFF)
    val Hairline = Color(0x1AFFFFFF)
    val Border = Color(0x29FFFFFF)
    val Primary = Color(0xFFE2E8F0)
    val Secondary = Color(0xFF38BDF8)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
    val LiveRed = Color(0xFFEF4444)
    val SuccessGreen = Color(0xFF22C55E)
    val WarningAmber = Color(0xFFF59E0B)
}

@OptIn(ExperimentalTvMaterial3Api::class)
private val EraTvDarkScheme = darkColorScheme(
    primary = EraTvColors.Secondary,
    onPrimary = Color(0xFF06070A),
    secondary = EraTvColors.Primary,
    onSecondary = Color(0xFF06070A),
    background = EraTvColors.Background,
    onBackground = EraTvColors.TextPrimary,
    surface = EraTvColors.Surface,
    onSurface = EraTvColors.TextPrimary,
    surfaceVariant = EraTvColors.SurfaceElevated,
    onSurfaceVariant = EraTvColors.TextSecondary,
    error = EraTvColors.LiveRed
)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun EraTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = EraTvDarkScheme,
        content = content
    )
}
