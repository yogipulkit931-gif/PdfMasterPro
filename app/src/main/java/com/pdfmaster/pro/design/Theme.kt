package com.pdfmaster.pro.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Midnight = Color(0xFF0B1220)
private val MidnightSurface = Color(0xFF121D30)
private val MidnightCard = Color(0xFF1A2940)
private val IceBlue = Color(0xFF9FC2FF)
private val SoftWhite = Color(0xFFEAF1FF)

private val PdfDarkColors = darkColorScheme(
    primary = IceBlue,
    onPrimary = Color(0xFF10264D),
    primaryContainer = Color(0xFF203D68),
    onPrimaryContainer = SoftWhite,
    secondary = Color(0xFFB8CBEA),
    tertiary = Color(0xFF8ED9D0),
    background = Midnight,
    onBackground = SoftWhite,
    surface = MidnightSurface,
    onSurface = SoftWhite,
    surfaceVariant = MidnightCard,
    onSurfaceVariant = Color(0xFFC0CDE2),
    outline = Color(0xFF63748F),
    outlineVariant = Color(0xFF34445D)
)

private val PdfLightColors = lightColorScheme(
    primary = Color(0xFF2456A6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE8FF),
    onPrimaryContainer = Color(0xFF102B55),
    secondary = Color(0xFF526987),
    tertiary = Color(0xFF247A75),
    background = Color(0xFFF3F6FC),
    onBackground = Color(0xFF121B2B),
    surface = Color.White,
    onSurface = Color(0xFF121B2B),
    surfaceVariant = Color(0xFFE9EFF8),
    onSurfaceVariant = Color(0xFF4A5A73),
    outline = Color(0xFF7B8BA3),
    outlineVariant = Color(0xFFD5DEEA)
)

@Composable
fun PdfMasterTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) PdfDarkColors else PdfLightColors
    MaterialTheme(colorScheme = colors, content = content)
}
