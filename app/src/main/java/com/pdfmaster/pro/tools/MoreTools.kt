package com.pdfmaster.pro.tools

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.pdfmaster.pro.pdf.*
import com.pdfmaster.pro.reader.formatSize
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.InputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

enum class Extra(val title: String) {
    COMPRESS("Compress"), WATERMARK("Watermark"), NUMBERS("Page numbers"),
    PROTECT("Add password"), UNLOCK("Remove password"), TEXT("Extract text"), BLANK("Blank PDF")
}

@HiltViewModel
class MoreViewModel @Inject constructor(@ApplicationContext private val context: Context) : ViewModel() {
    val message = MutableStateFlow<String?>(null)
    val busy = MutableStateFlow(false)

    private fun open(uri: Uri): InputStream = checkNotNull(context.contentResolver.openInputStream(uri))

    fun run(tool: Extra, source: Uri?, target: Uri, value: String, strong: Boolean) = save(target, source) { temp ->
        if (tool == Extra.BLANK) {
            blankPdf(temp)
            return@save "Blank PDF saved."
        }
        val uri = checkNotNull(source)
        open(uri).use {
            when (tool) {
                Extra.COMPRESS -> compressPdf(it, if (strong) 1000 else 1800, if (strong) 0.5f else 0.75f, temp)
                Extra.WATERMARK -> watermarkPdf(it, value, temp)
                Extra.NUMBERS -> numberPages(it, temp)
                Extra.PROTECT -> protectPdf(it, value, temp)
                Extra.UNLOCK -> unlockPdf(it, value, temp)
                Extra.TEXT -> extractText(it, temp)
                Extra.BLANK -> Unit
            }
        }
        if (tool != Extra.COMPRESS) return@save "Saved."
        val before = open(uri).use { input ->
            val buffer = ByteArray(65536)
            var total = 0L
            while (true) { val n = input.read(buffer); if (n < 0) break; total += n }
            total
        }
        check(temp.length() < before) { "This PDF could not be made smaller." }
        "Saved: ${formatSize(before)} → ${formatSize(temp.length())}"
    }

    fun saveScan(scan: Uri, target: Uri) = save(target, scan) { temp ->
        open(scan).use { input -> temp.outputStream().use { input.copyTo(it) } }
        "Scan saved."
    }

    private fun save(target: Uri, source: Uri?, build: (File) -> String) {
        if (target == source) { message.value = "Choose a new file name."; return }
        busy.value = true
        message.value = null
        viewModelScope.launch(Dispatchers.IO) {
            val temp = File.createTempFile("extra", ".tmp", context.cacheDir)
            message.value = try {
                PDFBoxResourceLoader.init(context)
                val done = build(temp)
                checkNotNull(context.contentResolver.openOutputStream(target, "wt")).use { out ->
                    temp.inputStream().use { it.copyTo(out) }
                }
                done
            } catch (e: Throwable) {
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, target) }
                when {
                    e is RestrictedPdfException -> "This PDF is restricted. Use the owner password to unlock it."
                    e is IllegalStateException && e.message?.startsWith("This PDF") == true -> e.message
                    else -> "That did not work. Check the file, the password and free storage."
                }
            } finally {
                temp.delete()
            }
            busy.value = false
        }
    }
}

@Composable
fun MoreTools(model: MoreViewModel = hiltViewModel()) {
    var tool by remember { mutableStateOf(Extra.COMPRESS) }
    var source by remember { mutableStateOf<Uri?>(null) }
    var value by remember { mutableStateOf("") }
    var strong by remember { mutableStateOf(false) }
    val message by model.message.collectAsState()
    val busy by model.busy.collectAsState()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { source = it }
    val savePdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) {
        if (it != null) model.run(tool, source, it, value, strong)
    }
    val saveText = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) {
        if (it != null) model.run(tool, source, it, value, strong)
    }
    val needsValue = tool == Extra.WATERMARK || tool == Extra.PROTECT || tool == Extra.UNLOCK

    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Extra.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { item -> FilterChip(tool == item, { tool = item; value = "" }, { Text(item.title) }) }
            }
        }
        if (tool != Extra.BLANK) {
            Button(onClick = { pick.launch(arrayOf("application/pdf")) }) {
                Text(if (source == null) "Choose PDF" else "PDF chosen. Change")
            }
        }
        if (needsValue) OutlinedTextField(
            value, { value = it }, singleLine = true,
            label = { Text(if (tool == Extra.WATERMARK) "Watermark text" else "Password") },
            visualTransformation = if (tool == Extra.WATERMARK) androidx.compose.ui.text.input.VisualTransformation.None
            else PasswordVisualTransformation()
        )
        if (tool == Extra.COMPRESS) FilterChip(strong, { strong = !strong }, { Text("Smaller file, lower picture quality") })
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        message?.let { Text(it) }
        Button(
            enabled = !busy && (tool == Extra.BLANK || source != null) && (!needsValue || value.isNotEmpty()),
            onClick = { if (tool == Extra.TEXT) saveText.launch("text.txt") else savePdf.launch("output.pdf") }
        ) { Text("Save result") }
    }
}

@Composable
fun ScanButton(model: MoreViewModel = hiltViewModel()) {
    val context = LocalContext.current
    var scan by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Uri?>(null) }
    var failed by remember { mutableStateOf(false) }
    val message by model.message.collectAsState()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { target ->
        val from = scan
        if (target != null && from != null) model.saveScan(from, target)
    }
    val scanner = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        scan = GmsDocumentScanningResult.fromActivityResultIntent(result.data)?.pdf?.uri
        if (result.resultCode == Activity.RESULT_OK && scan != null) save.launch("scan.pdf")
    }
    Button(onClick = {
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        val activity = context as? Activity ?: return@Button
        GmsDocumentScanning.getClient(options).getStartScanIntent(activity)
            .addOnSuccessListener { scanner.launch(IntentSenderRequest.Builder(it).build()) }
            .addOnFailureListener { failed = true }
    }) { Text("Scan document") }
    if (failed) Text("The scanner needs up to date Google Play services.")
    message?.let { Text(it) }
}
