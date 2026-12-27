package com.pdfmaster.pro.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Fixed palette matching the red and gold launcher icon.
private val Light = lightColorScheme(
    primary = Color(0xFFB3161D), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD6), onPrimaryContainer = Color(0xFF410004),
    secondary = Color(0xFF8A6500), secondaryContainer = Color(0xFFFFE7A8), onSecondaryContainer = Color(0xFF2B1F00),
    background = Color(0xFFFFF8F7), surface = Color(0xFFFFF8F7), surfaceVariant = Color(0xFFF6E3E1),
    surfaceContainerLow = Color.White, surfaceContainer = Color(0xFFFCEDEB), surfaceContainerHighest = Color.White,
    onSurfaceVariant = Color(0xFF5B403E)
)
private val Dark = darkColorScheme(
    primary = Color(0xFFFFB4AB), onPrimary = Color(0xFF690008),
    primaryContainer = Color(0xFF8C0E15), onPrimaryContainer = Color(0xFFFFDAD6),
    secondary = Color(0xFFF2C14E), secondaryContainer = Color(0xFF5C4300), onSecondaryContainer = Color(0xFFFFE7A8),
    background = Color(0xFF171111), surface = Color(0xFF171111), surfaceVariant = Color(0xFF3A2C2B),
    surfaceContainerLow = Color(0xFF221A19), surfaceContainer = Color(0xFF261D1C), surfaceContainerHighest = Color(0xFF302625),
    onSurfaceVariant = Color(0xFFDDC0BD)
)
private val AppShapes = Shapes(medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp))

@Composable
fun PdfMasterTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, shapes = AppShapes, content = content)
}
