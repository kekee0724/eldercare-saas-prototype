package com.eldercare.robot.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 与产品官网 deploy/www/site/site.css 完全一致的视觉令牌。 */
object ElderCareTokens {
    val Brand = Color(0xFF0F766E)
    val Brand2 = Color(0xFF14B8A6)
    val BrandDark = Color(0xFF0B5A54)
    val Ink = Color(0xFF0F172A)
    val Muted = Color(0xFF64748B)
    val Bg = Color(0xFFF4F7F6)
    val Card = Color(0xFFFFFFFF)
    val Line = Color(0xFFDCE7E4)
    val Soft = Color(0xFFE7F5F2)
    val Warn = Color(0xFFB45309)
    val WarnSoft = Color(0xFFFFF3E6)
    val Footer = Color(0xFF143A36)

    val CardRadius = 16.dp
    val ButtonRadius = 12.dp
    val ChipRadius = 999.dp
    val ScreenPadding = 20.dp
    val CardPadding = 20.dp
    val SectionGap = 16.dp
}

private fun typography(largeText: Boolean): Typography {
    val scale = if (largeText) 1.12f else 1.0f
    fun sp(size: Int) = (size * scale).sp
    return Typography(
        headlineLarge = TextStyle(fontSize = sp(30), fontWeight = FontWeight.ExtraBold, lineHeight = sp(38)),
        headlineMedium = TextStyle(fontSize = sp(26), fontWeight = FontWeight.Bold, lineHeight = sp(34)),
        titleLarge = TextStyle(fontSize = sp(24), fontWeight = FontWeight.Bold, lineHeight = sp(32)),
        titleMedium = TextStyle(fontSize = sp(20), fontWeight = FontWeight.Bold, lineHeight = sp(28)),
        bodyLarge = TextStyle(fontSize = sp(20), lineHeight = sp(29)),
        bodyMedium = TextStyle(fontSize = sp(18), lineHeight = sp(26)),
        labelLarge = TextStyle(fontSize = sp(20), fontWeight = FontWeight.Bold, lineHeight = sp(27)),
        labelMedium = TextStyle(fontSize = sp(16), fontWeight = FontWeight.Medium, lineHeight = sp(23)),
    )
}

@Composable
fun ElderCareTheme(largeText: Boolean = true, content: @Composable () -> Unit) {
    val colors = lightColorScheme(
        primary = ElderCareTokens.Brand,
        onPrimary = Color.White,
        primaryContainer = ElderCareTokens.Soft,
        onPrimaryContainer = ElderCareTokens.BrandDark,
        secondary = ElderCareTokens.Brand2,
        onSecondary = Color.White,
        tertiary = ElderCareTokens.Warn,
        onTertiary = Color.White,
        background = ElderCareTokens.Bg,
        onBackground = ElderCareTokens.Ink,
        surface = ElderCareTokens.Card,
        onSurface = ElderCareTokens.Ink,
        surfaceVariant = ElderCareTokens.Soft,
        onSurfaceVariant = ElderCareTokens.Muted,
        outline = ElderCareTokens.Line,
        error = ElderCareTokens.Warn,
    )
    MaterialTheme(
        colorScheme = colors,
        typography = typography(largeText),
        shapes = androidx.compose.material3.Shapes(
            small = RoundedCornerShape(10.dp),
            medium = RoundedCornerShape(ElderCareTokens.ButtonRadius),
            large = RoundedCornerShape(ElderCareTokens.CardRadius),
        ),
        content = content,
    )
}
