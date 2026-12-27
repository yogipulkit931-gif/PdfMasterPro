package com.pdfmaster.pro.navigation

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.*
import com.pdfmaster.pro.BuildConfig
import com.pdfmaster.pro.library.LibraryScreen
import com.pdfmaster.pro.reader.ReaderScreen
import com.pdfmaster.pro.tools.ToolsScreen
import com.pdfmaster.pro.settings.SettingsScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNavigation() {
    val nav = rememberNavController()
    var requestedTool by rememberSaveable { mutableStateOf<String?>(null) }
    val entry by nav.currentBackStackEntryAsState()
    val current = Destination.entries.firstOrNull { it.route == entry?.destination?.route } ?: Destination.HOME
    val reading = entry?.destination?.route?.startsWith("reader") == true
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = if (reading) WindowInsets(0) else ScaffoldDefaults.contentWindowInsets,
        topBar = {
            if (!reading) {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            Surface(
                                shape = RoundedCornerShape(11.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    "PDF",
                                    Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Black
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                                Text("PDF MASTER PRO", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                                Text(current.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            }
        },
        bottomBar = {
            if (!reading) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    tonalElevation = 0.dp
                ) {
                    Destination.entries.forEach { item ->
                        NavigationBarItem(
                            selected = item == current,
                            onClick = {
                                nav.navigate(item.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label, fontWeight = if (item == current) FontWeight.Bold else FontWeight.Medium) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(nav, startDestination = Destination.HOME.route, modifier = Modifier.padding(padding)) {
            composable("reader?uri={uri}") { ReaderScreen(onBack = { nav.popBackStack() }) }
            Destination.entries.forEach { item ->
                composable(item.route) {
                    val open: (String) -> Unit = { nav.navigate("reader?uri=" + Uri.encode(it)) }
                    when (item) {
                        Destination.HOME -> LibraryScreen(true, item.emptyText, open, onTool = { key ->
                            requestedTool = key
                            nav.navigate(Destination.TOOLS.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        })
                        Destination.FILES -> LibraryScreen(false, item.emptyText, open)
                        Destination.TOOLS -> ToolsScreen(requestedTool, onRequestHandled = { requestedTool = null })
                        Destination.SETTINGS -> SettingsScreen()
                        else -> Column(
                            Modifier.fillMaxSize().padding(32.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(item.emptyText, textAlign = TextAlign.Center)
                            if (item == Destination.SETTINGS) Text("Version ${BuildConfig.VERSION_NAME}")
                        }
                    }
                }
            }
        }
    }
}
