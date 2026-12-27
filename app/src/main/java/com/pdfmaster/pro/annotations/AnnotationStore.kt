package com.pdfmaster.pro.annotations

import android.content.Context
import android.util.AtomicFile
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import org.json.JSONArray
import org.json.JSONObject

/** One private JSON file per document. The PDF itself is never changed. */
@Singleton
class AnnotationStore @Inject constructor(@ApplicationContext context: Context) {
    private val folder = File(context.filesDir, "annotations").apply { mkdirs() }
    private val disk = Executors.newSingleThreadExecutor()

    private fun file(uri: String) = File(
        folder,
        MessageDigest.getInstance("SHA-256").digest(uri.toByteArray()).joinToString("") { "%02x".format(it) } + ".json"
    )

    /** Call off the main thread. */
    fun load(uri: String): List<Stroke> = disk.submit(Callable {
        runCatching {
            val json = JSONArray(String(AtomicFile(file(uri)).readFully()))
            List(json.length()) { i ->
                val o = json.getJSONObject(i)
                val p = o.getJSONArray("points")
                Stroke(
                    o.getInt("page"), o.getInt("color"), o.getDouble("width").toFloat(),
                    List(p.length() / 2) { Point(p.getDouble(it * 2).toFloat(), p.getDouble(it * 2 + 1).toFloat()) },
                    o.optString("text"), o.optBoolean("note")
                )
            }
        }.getOrDefault(emptyList())
    }).get()

    fun save(uri: String, strokes: List<Stroke>) = disk.execute {
        val json = JSONArray()
        strokes.forEach { s ->
            val points = JSONArray()
            s.points.forEach { points.put(it.x.toDouble()).put(it.y.toDouble()) }
            json.put(JSONObject().put("page", s.page).put("color", s.color).put("width", s.width.toDouble()).put("points", points).put("text", s.text).put("note", s.note))
        }
        val target = AtomicFile(file(uri))
        runCatching {
            val out = target.startWrite()
            try {
                out.write(json.toString().toByteArray())
                target.finishWrite(out)
            } catch (e: Exception) {
                target.failWrite(out)
            }
        }
    }

    fun move(from: String, to: String) = disk.execute { if (from != to) file(from).renameTo(file(to)) }
    fun delete(uri: String) = disk.execute { AtomicFile(file(uri)).delete() }
}
