package com.pdfmaster.pro.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.pdfmaster.pro.BuildConfig
import com.pdfmaster.pro.library.RecentStore
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(val store: RecentStore) : ViewModel()

@Composable
fun SettingsScreen(model: SettingsViewModel = hiltViewModel()) {
    val theme by model.store.theme.collectAsState()
    var single by remember { mutableStateOf(model.store.singlePage) }
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Theme", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("System", "Light", "Dark").forEachIndexed { i, label ->
                FilterChip(theme == i, { model.store.setTheme(i) }, { Text(label) })
            }
        }
        Text("Reading", style = MaterialTheme.typography.titleMedium)
        FilterChip(single, { single = !single; model.store.singlePage = single }, { Text("Single page mode by default") })
        OutlinedButton(onClick = { confirm = true }) { Text("Clear recent history") }
        Text("Privacy", style = MaterialTheme.typography.titleMedium)
        Text(
            "PDF processing happens on this device. This app does not upload your documents. " +
                "Scanning uses Google Play services, which processes pictures on the device. " +
                "Files you share or save to cloud folders are handled by those apps."
        )
        Text("PDF Master Pro ${BuildConfig.VERSION_NAME}")
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Clear history?") },
        text = { Text("The recent and starred lists are cleared. Files and annotations are not deleted.") },
        confirmButton = { TextButton(onClick = { model.store.clear(); confirm = false }) { Text("Clear") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } }
    )
}
