package com.pdfmaster.pro.reader

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.OpenableColumns
import java.util.Locale
import kotlin.concurrent.thread

fun formatSize(bytes: Long): String = when {
    bytes < 0 -> "Unknown"
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

fun fileSize(context: Context, uri: String): Long = runCatching {
    context.contentResolver.query(Uri.parse(uri), arrayOf(OpenableColumns.SIZE), null, null, null)
        ?.use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else -1L }
}.getOrNull() ?: -1L

fun sharePdf(context: Context, uri: String, name: String) {
    val parsed = Uri.parse(uri)
    val send = Intent(Intent.ACTION_SEND).setType("application/pdf")
        .putExtra(Intent.EXTRA_STREAM, parsed)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(name, parsed)
    context.startActivity(Intent.createChooser(send, "Share PDF"))
}

/** Needs an Activity context. */
fun printPdf(context: Context, uri: String, name: String, pageCount: Int) {
    val adapter = object : PrintDocumentAdapter() {
        override fun onLayout(
            old: PrintAttributes?, new: PrintAttributes, signal: CancellationSignal,
            callback: LayoutResultCallback, extras: Bundle?
        ) {
            if (signal.isCanceled) return callback.onLayoutCancelled()
            val info = PrintDocumentInfo.Builder(name)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(pageCount)
                .build()
            callback.onLayoutFinished(info, old != new)
        }

        override fun onWrite(
            pages: Array<out PageRange>, destination: ParcelFileDescriptor,
            signal: CancellationSignal, callback: WriteResultCallback
        ) {
            thread {
                try {
                    checkNotNull(context.contentResolver.openInputStream(Uri.parse(uri))).use { input ->
                        ParcelFileDescriptor.AutoCloseOutputStream(destination.dup()).use { input.copyTo(it) }
                    }
                    if (signal.isCanceled) callback.onWriteCancelled()
                    else callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed("Could not read the PDF")
                }
            }
        }
    }
    context.getSystemService(PrintManager::class.java).print(name, adapter, null)
}
