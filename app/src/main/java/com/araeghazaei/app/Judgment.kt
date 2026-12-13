package com.araeghazaei.app

/** مدل سبک برای نمایش در لیست‌ها (بدون متن کامل رای) */
data class Judgment(
    val id: Int,
    val caseNumber: String,
    val parties: String,
    val subject: String,
    val court: String,
    val judges: String,
    val articles: String,
    val laws: String,
    val category: String,
    val summary: String,
    val length: Int,
    val isFavorite: Boolean
)

/** مدل کامل رای */
data class JudgmentFull(
    val id: Int,
    val caseNumber: String,
    val parties: String,
    val subject: String,
    val court: String,
    val judges: String,
    val articles: String,
    val laws: String,
    val category: String,
    val summary: String,
    val fullContent: String,
    val length: Int,
    val isFavorite: Boolean
)

/** نتیجه شمارش برای صفحه دسته‌بندی‌ها */
data class CategoryStat(val name: String, val count: Int, val color: Int)
