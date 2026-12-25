package com.eratv.shield.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.eratv.shield.model.VirtualChannel
import com.eratv.shield.ui.theme.EraTvColors

/**
 * Renders the real transparent TMDB network logo when available, or a sharp broadcast
 * typographic wordmark fallback (no boxes or rounded badges).
 */
@Composable
fun NetworkLogo(
    channel: VirtualChannel,
    height: Dp = 24.dp,
    maxWidth: Dp = 76.dp,
    forceMonochromeWhite: Boolean = false,
    alpha: Float = 1f,
    modifier: Modifier = Modifier
) {
    val url = channel.logoUrl
    if (url != null) {
        val tint = if (forceMonochromeWhite || channel.tintLogoWhite) {
            ColorFilter.tint(Color.White)
        } else {
            null
        }
        AsyncImage(
            model = url,
            contentDescription = channel.name,
            contentScale = ContentScale.Fit,
            colorFilter = tint,
            modifier = modifier
                .height(height)
                .width(maxWidth)
                .alpha(alpha)
        )
    } else {
        Text(
            text = channel.callSign,
            color = if (forceMonochromeWhite) Color.White else Color(channel.accentHex),
            fontSize = (height.value * 0.65f).coerceIn(12f, 22f).sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.5.sp,
            modifier = modifier.alpha(alpha)
        )
    }
}

/**
 * Sleek borderless typographic navigation tab with a crisp 2dp bottom underline indicator.
 */
@Composable
fun BroadcastTab(
    label: String,
    selected: Boolean,
    accentColor: Color = EraTvColors.Secondary,
    onClick: () -> Unit,
    onFocused: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .background(if (isFocused) EraTvColors.FocusWash else Color.Transparent)
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onFocused?.invoke()
            }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            color = when {
                isFocused -> Color.White
                selected -> EraTvColors.TextPrimary
                else -> EraTvColors.TextSecondary
            },
            fontSize = 13.sp,
            fontWeight = if (selected || isFocused) FontWeight.Bold else FontWeight.Medium,
            letterSpacing = 0.4.sp
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(if (isFocused || selected) 26.dp else 0.dp)
                .height(2.dp)
                .background(
                    when {
                        isFocused -> Color.White
                        selected -> accentColor
                        else -> Color.Transparent
                    }
                )
        )
    }
}

/**
 * Architectural flat action button with crisp edge-highlight focus (no chunky pills).
 */
@Composable
fun BroadcastActionButton(
    label: String,
    selected: Boolean = false,
    accentColor: Color = EraTvColors.Secondary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .background(
                when {
                    isFocused -> Color.White
                    selected -> accentColor.copy(alpha = 0.18f)
                    else -> Color(0x14FFFFFF)
                }
            )
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = when {
                isFocused -> Color(0xFF06070A)
                selected -> accentColor
                else -> EraTvColors.TextPrimary
            },
            fontSize = 13.sp,
            fontWeight = if (isFocused || selected) FontWeight.Bold else FontWeight.Medium,
            letterSpacing = 0.3.sp
        )
    }
}

/**
 * Full-width editorial list row for slide-over drawers (Audio & Subtitles).
 */
@Composable
fun DrawerOptionRow(
    label: String,
    selected: Boolean,
    accentColor: Color = EraTvColors.Secondary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                when {
                    isFocused -> Color.White
                    selected -> accentColor.copy(alpha = 0.14f)
                    else -> Color.Transparent
                }
            )
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp)
    ) {
        Text(
            text = if (selected) "●  $label" else label,
            color = when {
                isFocused -> Color(0xFF06070A)
                selected -> accentColor
                else -> EraTvColors.TextPrimary
            },
            fontSize = 14.sp,
            fontWeight = if (isFocused || selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}
