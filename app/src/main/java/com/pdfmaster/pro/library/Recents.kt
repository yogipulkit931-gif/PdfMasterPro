package com.pdfmaster.pro.library

fun toggle(pages: Set<Int>, page: Int): Set<Int> = if (page in pages) pages - page else pages + page

data class RecentDoc(val uri: String, val name: String, val page: Int = 0, val starred: Boolean = false)

/** Newest first. Keeps the star, and never drops starred documents to make room. */
fun addRecent(list: List<RecentDoc>, doc: RecentDoc): List<RecentDoc> {
    val starred = doc.starred || list.any { it.uri == doc.uri && it.starred }
    var plain = 0
    return (listOf(doc.copy(starred = starred)) + list.filterNot { it.uri == doc.uri })
        .filter { it.starred || plain++ < 50 }
}

fun arrange(list: List<RecentDoc>, query: String, byName: Boolean): List<RecentDoc> {
    val found = list.filter { it.name.contains(query.trim(), ignoreCase = true) }
    return if (byName) found.sortedBy { it.name.lowercase() } else found
}
