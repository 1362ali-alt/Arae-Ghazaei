package com.araeghazaei.app

data class Judgment(
    val id: Long,
    val source: String, // "reference" | "user"
    val title: String?,
    val subject: String?,
    val court: String?,
    val date: String?,
    val text: String?,
    val articles: String?,
    val laws: String?,
    val articleNos: String?
)
