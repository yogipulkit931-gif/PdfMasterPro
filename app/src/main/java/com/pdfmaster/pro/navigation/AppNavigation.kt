package com.pdfmaster.pro.navigation

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.*
import android.net.Uri
import com.pdfmaster.pro.BuildConfig
import com.pdfmaster.pro.library.LibraryScreen
import com.pdfmaster.pro.reader.ReaderScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNavigation() {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = Destination.entries.firstOrNull { it.route == entry?.destination?.route } ?: Destination.HOME
    val reading = entry?.destination?.route?.startsWith("reader") == true
    Scaffold(
        contentWindowInsets = if (reading) WindowInsets(0) else ScaffoldDefaults.contentWindowInsets,
        topBar = { if (!reading) TopAppBar(title = { Text(current.label) }) },
        bottomBar = {
            if (!reading) NavigationBar {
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
                        icon = { Icon(item.icon, contentDescription = null) },
                        label = { Text(item.label) }
                    )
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
                        Destination.HOME -> LibraryScreen(true, item.emptyText, open)
                        Destination.FILES -> LibraryScreen(false, item.emptyText, open)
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
