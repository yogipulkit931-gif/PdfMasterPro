package com.pdfmaster.pro.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Navy = Color(0xFF101522)
private val NavySurface = Color(0xFF1A2233)
private val NavyCard = Color(0xFF202B40)
private val Blue = Color(0xFF9DBBFF)
private val LightText = Color(0xFFE8EEFF)

private val PdfDarkColors = darkColorScheme(
    primary = Blue,
    onPrimary = Color(0xFF10264D),
    primaryContainer = Color(0xFF294675),
    onPrimaryContainer = LightText,
    secondary = Color(0xFFB8C7E8),
    background = Navy,
    onBackground = LightText,
    surface = NavySurface,
    onSurface = LightText,
    surfaceVariant = NavyCard,
    onSurfaceVariant = Color(0xFFC2CBE0),
    outline = Color(0xFF53617A)
)

private val PdfLightColors = lightColorScheme(
    primary = Color(0xFF244B8F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8E4FF),
    onPrimaryContainer = Color(0xFF10264D),
    secondary = Color(0xFF536783),
    background = Color(0xFFF5F7FC),
    onBackground = Color(0xFF171D2A),
    surface = Color.White,
    onSurface = Color(0xFF171D2A),
    surfaceVariant = Color(0xFFE8EDF7),
    onSurfaceVariant = Color(0xFF46536A)
)

@Composable
fun PdfMasterTheme(content: @Composable () -> Unit) {
    val colors = if (androidx.compose.foundation.isSystemInDarkTheme()) PdfDarkColors else PdfLightColors
    MaterialTheme(colorScheme = colors, content = content)
}
