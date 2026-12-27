package com.pdfmaster.pro.library

data class RecentDoc(val uri: String, val name: String, val page: Int = 0)

fun addRecent(list: List<RecentDoc>, doc: RecentDoc): List<RecentDoc> =
    (listOf(doc) + list.filterNot { it.uri == doc.uri }).take(50)
