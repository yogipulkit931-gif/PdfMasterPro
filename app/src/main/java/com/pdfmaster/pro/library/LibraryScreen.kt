package com.pdfmaster.pro.library

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class LibraryViewModel @Inject constructor(store: RecentStore) : ViewModel() {
    val docs = store.docs
}

@Composable
fun LibraryScreen(limit: Int, emptyText: String, onOpen: (String) -> Unit, model: LibraryViewModel = hiltViewModel()) {
    val docs by model.docs.collectAsState()
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            // Not every provider allows lasting access; the file still opens now.
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            onOpen(uri.toString())
        }
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Button(onClick = { picker.launch(arrayOf("application/pdf")) }, Modifier.padding(16.dp)) { Text("Open PDF") }
        if (docs.isEmpty()) Text(emptyText)
        LazyColumn(Modifier.fillMaxSize()) {
            items(docs.take(limit), key = { it.uri }) { doc ->
                ListItem(
                    headlineContent = { Text(doc.name) },
                    supportingContent = { Text("Page ${doc.page + 1}") },
                    modifier = Modifier.clickable { onOpen(doc.uri) }
                )
            }
        }
    }
}
