package com.pdfmaster.pro.library

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

@Singleton
class RecentStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("recents", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(load())
    val docs = state.asStateFlow()

    fun find(uri: String) = state.value.firstOrNull { it.uri == uri }
    fun opened(doc: RecentDoc) = save(addRecent(state.value, doc))
    fun setPage(uri: String, page: Int) =
        save(state.value.map { if (it.uri == uri) it.copy(page = page) else it })

    fun toggleStar(uri: String) =
        save(state.value.map { if (it.uri == uri) it.copy(starred = !it.starred) else it })

    fun remove(uri: String) {
        save(state.value.filterNot { it.uri == uri })
        saveBookmarks(uri, emptySet())
    }

    fun renamed(oldUri: String, newUri: String, name: String) {
        val marks = bookmarks(oldUri)
        save(state.value.map { if (it.uri == oldUri) it.copy(uri = newUri, name = name) else it })
        if (oldUri != newUri) {
            saveBookmarks(newUri, marks)
            saveBookmarks(oldUri, emptySet())
        }
    }

    var signature: String
        get() = prefs.getString("signature", "").orEmpty()
        set(value) = prefs.edit().putString("signature", value).apply()

    private val themeState = MutableStateFlow(prefs.getInt("theme", 0))
    /** 0 system, 1 light, 2 dark. */
    val theme = themeState.asStateFlow()

    fun setTheme(value: Int) {
        themeState.value = value
        prefs.edit().putInt("theme", value).apply()
    }

    fun clear() = save(emptyList())

    var singlePage: Boolean
        get() = prefs.getBoolean("singlePage", false)
        set(value) = prefs.edit().putBoolean("singlePage", value).apply()

    fun bookmarks(uri: String): Set<Int> =
        prefs.getStringSet("bm:$uri", emptySet()).orEmpty().mapNotNull { it.toIntOrNull() }.toSet()

    fun saveBookmarks(uri: String, pages: Set<Int>) =
        prefs.edit().putStringSet("bm:$uri", pages.map { it.toString() }.toSet()).apply()

    private fun save(list: List<RecentDoc>) {
        state.value = list
        val json = JSONArray()
        list.forEach { json.put(JSONObject().put("uri", it.uri).put("name", it.name).put("page", it.page).put("starred", it.starred)) }
        prefs.edit().putString("docs", json.toString()).apply()
    }

    private fun load(): List<RecentDoc> = runCatching {
        val json = JSONArray(prefs.getString("docs", "[]"))
        List(json.length()) {
            val o = json.getJSONObject(it)
            RecentDoc(o.getString("uri"), o.getString("name"), o.getInt("page"), o.optBoolean("starred"))
        }
    }.getOrDefault(emptyList())
}
