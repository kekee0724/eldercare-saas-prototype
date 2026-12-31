package com.eldercare.bpsimulator.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object AnbanColors {
    val Primary = Color(0xFF0F766E)
    val PrimaryDark = Color(0xFF0B5D56)
    val Background = Color(0xFFF4F7F6)
    val Card = Color(0xFFFFFFFF)
    val Lcd = Color(0xFF083344)
    val LcdText = Color(0xFFE6FFFA)
    val Text = Color(0xFF1E293B)
    val Muted = Color(0xFF64748B)
    val Normal = Color(0xFF0F8A5F)
    val High = Color(0xFFD97706)
    val Critical = Color(0xFFDC2626)
    val Low = Color(0xFF2563EB)
}

@Composable
fun AnbanBpTheme(dark: Boolean = false, content: @Composable () -> Unit) {
    val scheme = if (dark) darkColorScheme(
        primary = Color(0xFF2DD4BF),
        onPrimary = Color(0xFF0B2E2C),
        background = Color(0xFF0E1A19),
        surface = Color(0xFF172A28),
        onSurface = Color(0xFFE6F4F1),
        onBackground = Color(0xFFE6F4F1),
        surfaceVariant = Color(0xFF1C3532),
        onSurfaceVariant = Color(0xFFA9C6C1),
        secondary = Color(0xFF5EEAD4),
        onSecondary = Color(0xFF0B2E2C),
        error = Color(0xFFFCA5A5),
    ) else lightColorScheme(
        primary = AnbanColors.Primary,
        onPrimary = Color.White,
        background = AnbanColors.Background,
        surface = AnbanColors.Card,
        onSurface = AnbanColors.Text,
    )
    MaterialTheme(colorScheme = scheme, content = content)
}
