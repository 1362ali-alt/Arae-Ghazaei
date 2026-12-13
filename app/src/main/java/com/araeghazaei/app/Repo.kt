package com.araeghazaei.app

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * لایه دسترسی به داده: پایگاه آرای عمومی + علاقه‌مندی‌های کاربر
 * (علاقه‌مندی‌ها در SharedPreferences نگه داشته می‌شوند تا با به‌روزرسانی
 * پایگاه داده از دست نروند.)
 */
class Repo private constructor(context: Context) {

    private val db = Db.get(context)
    private val prefs = context.applicationContext
        .getSharedPreferences("arae_favorites", Context.MODE_PRIVATE)

    private val favIds: MutableSet<Int>
        get() = prefs.getStringSet(KEY, emptySet())!!.mapNotNull { it.toIntOrNull() }
            .toMutableSet()

    suspend fun prepare(onProgress: (String) -> Unit) = db.prepare(onProgress)

    fun isReady() = db.isReady()

    suspend fun search(
        query: String,
        category: String?,
        articles: List<String> = emptyList(),
        limit: Int = 60,
        offset: Int = 0
    ): List<Judgment> = withContext(Dispatchers.IO) {
        val favs = favIds
        db.search(query, category, articles, limit, offset)
            .map { it.copy(isFavorite = favs.contains(it.id)) }
    }

    suspend fun countFor(category: String?, articles: List<String> = emptyList()): Int =
        withContext(Dispatchers.IO) { db.countFor(category, articles) }

    suspend fun get(id: Int): JudgmentFull? = withContext(Dispatchers.IO) {
        db.get(id)?.copy(isFavorite = favIds.contains(id))
    }

    suspend fun related(j: JudgmentFull): List<Judgment> = withContext(Dispatchers.IO) {
        val favs = favIds
        db.related(j).map { it.copy(isFavorite = favs.contains(it.id)) }
    }

    suspend fun categoryStats(): List<CategoryStat> = withContext(Dispatchers.IO) {
        db.categoryStats()
    }

    suspend fun topArticles(limit: Int = 40): List<Pair<Int, Int>> =
        withContext(Dispatchers.IO) { db.topArticles(limit) }

    suspend fun total(): Int = withContext(Dispatchers.IO) { db.total() }

    suspend fun favorites(): List<Judgment> = withContext(Dispatchers.IO) {
        db.byIds(favIds).map { it.copy(isFavorite = true) }
    }

    suspend fun toggleFavorite(id: Int): Boolean = withContext(Dispatchers.IO) {
        val set = favIds
        val nowFav = if (set.contains(id)) {
            set.remove(id); false
        } else {
            set.add(id); true
        }
        prefs.edit { putStringSet(KEY, set.map { it.toString() }.toSet()) }
        nowFav
    }

    suspend fun favoriteIds(): Set<Int> = withContext(Dispatchers.IO) { favIds }


    companion object {
        private const val KEY = "ids"
        @Volatile private var instance: Repo? = null
        fun get(context: Context): Repo = instance ?: synchronized(this) {
            instance ?: Repo(context.applicationContext).also { instance = it }
        }
    }
}
