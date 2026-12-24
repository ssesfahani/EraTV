package com.eratv.shield.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

object EraTvColors {
    val Background = Color(0xFF090B10)
    val Surface = Color(0xFF121722)
    val SurfaceElevated = Color(0xFF1B2333)
    val Border = Color(0xFF2B354B)
    val Primary = Color(0xFF6366F1)
    val Secondary = Color(0xFF22D3EE)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val LiveRed = Color(0xFFEF4444)
    val SuccessGreen = Color(0xFF22C55E)
    val WarningAmber = Color(0xFFF59E0B)
}

@OptIn(ExperimentalTvMaterial3Api::class)
private val EraTvDarkScheme = darkColorScheme(
    primary = EraTvColors.Primary,
    onPrimary = Color.White,
    secondary = EraTvColors.Secondary,
    onSecondary = Color(0xFF06131C),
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
