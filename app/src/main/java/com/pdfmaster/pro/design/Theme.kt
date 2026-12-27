package com.pdfmaster.pro.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Ink = Color(0xFF101112)
private val Panel = Color(0xFF1A1C1F)
private val Raised = Color(0xFF24272B)
private val Crimson = Color(0xFFFF4655)
private val PaleRed = Color(0xFFFFD9DD)
private val TextMain = Color(0xFFF4F4F5)
private val TextMuted = Color(0xFFA6A8AD)

private val PdfDarkColors = darkColorScheme(
    primary = Crimson,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF4B171E),
    onPrimaryContainer = PaleRed,
    secondary = Color(0xFFFFA6AE),
    tertiary = Color(0xFFFFC36A),
    background = Ink,
    onBackground = TextMain,
    surface = Panel,
    onSurface = TextMain,
    surfaceVariant = Raised,
    onSurfaceVariant = TextMuted,
    outline = Color(0xFF55585E),
    outlineVariant = Color(0xFF34373C),
    error = Color(0xFFFF6B6B)
)

private val PdfLightColors = lightColorScheme(
    primary = Color(0xFFD9273A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE1E4),
    onPrimaryContainer = Color(0xFF570D19),
    secondary = Color(0xFF8A2935),
    tertiary = Color(0xFF80561A),
    background = Color(0xFFF6F5F5),
    onBackground = Color(0xFF191719),
    surface = Color.White,
    onSurface = Color(0xFF191719),
    surfaceVariant = Color(0xFFECE9EA),
    onSurfaceVariant = Color(0xFF686267),
    outline = Color(0xFF898187),
    outlineVariant = Color(0xFFE0DADD),
    error = Color(0xFFBA1A1A)
)

@Composable
fun PdfMasterTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) PdfDarkColors else PdfLightColors
    MaterialTheme(colorScheme = colors, content = content)
}
