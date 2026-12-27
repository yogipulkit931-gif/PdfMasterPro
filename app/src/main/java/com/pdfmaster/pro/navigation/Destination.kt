package com.pdfmaster.pro.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector

enum class Destination(val route: String, val label: String, val icon: ImageVector, val emptyText: String) {
    HOME("home", "Home", Icons.Filled.Home, "No recent documents"),
    FILES("files", "Files", Icons.AutoMirrored.Filled.List, "No imported documents"),
    TOOLS("tools", "Tools", Icons.Filled.Build, "PDF tools are not available in this version"),
    SETTINGS("settings", "Settings", Icons.Filled.Settings, "Theme follows your system setting")
}
