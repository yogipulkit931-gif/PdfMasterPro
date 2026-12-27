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
        list.forEach { json.put(JSONObject().put("uri", it.uri).put("name", it.name).put("page", it.page)) }
        prefs.edit().putString("docs", json.toString()).apply()
    }

    private fun load(): List<RecentDoc> = runCatching {
        val json = JSONArray(prefs.getString("docs", "[]"))
        List(json.length()) {
            val o = json.getJSONObject(it)
            RecentDoc(o.getString("uri"), o.getString("name"), o.getInt("page"))
        }
    }.getOrDefault(emptyList())
}
