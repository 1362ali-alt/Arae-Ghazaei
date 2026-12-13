package com.araeghazaei.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.content.edit
import java.io.File
import java.io.FileOutputStream
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * پایگاه داده فقط‌خواندنی آرای قضایی.
 *
 * پایگاه آماده (SQLite فشرده‌شده) از assets در اولین اجرا در حافظه داخلی باز می‌شود؛
 * نیازی به پردازش ۴۶ هزار رای در گوشی نیست و جستجو در کل متن فوراً ممکن است.
 */
class Db private constructor(private val helper: Helper) {

    class Helper(val appContext: Context) :
        SQLiteOpenHelper(appContext, DB_NAME, null, DB_VERSION) {
        override fun onCreate(db: SQLiteDatabase) = Unit
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }

    private val db: SQLiteDatabase get() = helper.readableDatabase
    private val app: Context = helper.appContext
    private val prefs = app.getSharedPreferences("arae_prefs", Context.MODE_PRIVATE)

    // ---------------------------------------------------------------- آماده‌سازی

    @Volatile private var ready = false

    fun isReady(): Boolean = ready

    /** اگر پایگاه در حافظه نیست، از assets استخراج و فشرده‌گشایی می‌کند. */
    suspend fun prepare(onProgress: (String) -> Unit = {}) = withContext(Dispatchers.IO) {
        if (ready) return@withContext
        val dbFile = app.getDatabasePath(DB_NAME)
        dbFile.parentFile?.mkdirs()
        val assetVersion = prefs.getInt(KEY_ASSET_VERSION, 0)
        val needsCopy = !dbFile.exists() ||
            dbFile.length() < MIN_DB_SIZE ||
            assetVersion != DB_VERSION

        if (needsCopy) {
            onProgress("در حال آماده‌سازی پایگاه داده آرای قضایی…")
            val tmp = File(dbFile.path + ".tmp")
            if (tmp.exists()) tmp.delete()
            app.assets.open(ASSET_DB).use { raw ->
                GZIPInputStream(raw, 1 shl 16).use { gz ->
                    FileOutputStream(tmp).use { out ->
                        val buf = ByteArray(1 shl 20)
                        var total = 0L
                        while (true) {
                            val n = gz.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            total += n
                            if (total % (12L shl 20) < (1L shl 20)) {
                                onProgress("استخراج پایگاه داده: ${total / (1 shl 20)} مگابایت…")
                            }
                        }
                        out.flush()
                        out.fd.sync()
                    }
                }
            }
            if (dbFile.exists()) dbFile.delete()
            if (!tmp.renameTo(dbFile)) {
                tmp.copyTo(dbFile, overwrite = true)
                tmp.delete()
            }
            prefs.edit { putInt(KEY_ASSET_VERSION, DB_VERSION) }
        }
        // سلامت پایگاه
        db.rawQuery("SELECT COUNT(*) FROM judgments", null).use { c ->
            if (!c.moveToFirst() || c.getInt(0) < 1000) error("پایگاه داده معتبر نیست")
            totalCount = c.getInt(0)
        }
        ready = true
        onProgress("آماده است")
    }

    // ---------------------------------------------------------------- جستجو

    private fun esc(q: String) = q.replace("'", "''").trim()

    /**
     * یکسان‌سازی واژه جستجو با متن ایندکس‌شده:
     *  - ی/ک عربی → فارسی
     *  - ارقام فارسی/عربی → لاتین
     *  - حذف نیم‌فاصله و تبدیل به فاصله
     *  - حذف اعراب
     */
    private fun normQuery(q: String): String {
        val sb = StringBuilder(q.length)
        for (ch in q) {
            val mapped = when (ch) {
                'ي' -> 'ی'; 'ك' -> 'ک'; 'ة' -> 'ه'; 'ۀ' -> 'ه'
                'أ', 'إ', 'ٱ' -> 'ا'
                '\u200c', '\u200f', '\u200e' -> ' '
                in '۰'..'۹' -> '0' + (ch - '۰')
                in '٠'..'٩' -> '0' + (ch - '٠')
                in '\u064B'..'\u0652', '\u0670' -> ' '
                else -> ch
            }
            sb.append(mapped)
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    /** جستجوی ساده: همه واژه‌ها باید در سرآیند یا متن رای باشند. */
    fun search(
        query: String,
        category: String? = null,
        articles: List<String> = emptyList(),
        limit: Int = 60,
        offset: Int = 0
    ): List<Judgment> {
        val where = StringBuilder("1=1")

        val terms = normQuery(query)
            .split(' ', '،', ',').map { it.trim() }.filter { it.isNotEmpty() }
        for (t in terms) {
            val safe = esc(t)
            val articleClause =
                " OR (',' || REPLACE(j.articles,' ','') || ',') LIKE '%,$safe,%'"
            where.append(
                " AND (h.head LIKE '%$safe%' OR j.case_number LIKE '%$safe%' " +
                    "OR j.parties LIKE '%$safe%' OR j.subject LIKE '%$safe%' " +
                    "OR j.court LIKE '%$safe%' OR j.judges LIKE '%$safe%' " +
                    "OR j.articles LIKE '%$safe%' OR j.laws LIKE '%$safe%' " +
                    "OR j.full_content LIKE '%$safe%'$articleClause)"
            )
        }
        if (!category.isNullOrBlank() && category != "همه") {
            where.append(" AND j.category = '${esc(category)}'")
        }
        for (a in articles) {
            val n = a.replace(Regex("[^0-9]"), "").trim()
            if (n.isEmpty()) continue
            where.append(" AND (',' || REPLACE(j.articles,' ','') || ',') LIKE '%,$n,%'")
        }

        val kw = terms.firstOrNull()?.let { esc(it) }
        val order = if (!kw.isNullOrBlank() && kw.length >= 2)
            "CASE WHEN h.head LIKE '%$kw%' THEN 0 WHEN j.subject LIKE '%$kw%' THEN 1 " +
                "WHEN j.summary LIKE '%$kw%' THEN 2 ELSE 3 END, j.id DESC"
        else "j.id DESC"

        val sql = """
            SELECT j.id, j.case_number, j.parties, j.subject, j.court, j.judges,
                   j.articles, j.laws, j.category, j.summary, j.length, j.is_favorite
            FROM judgments j JOIN heads h ON h.id = j.id
            WHERE $where
            ORDER BY $order
            LIMIT $limit OFFSET $offset
        """
        val out = ArrayList<Judgment>(limit)
        db.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                out.add(readLight(c))
            }
        }
        return out
    }

    fun countFor(category: String? = null, articles: List<String> = emptyList()): Int {
        val where = StringBuilder("1=1")
        if (!category.isNullOrBlank() && category != "همه") {
            where.append(" AND category = '${esc(category)}'")
        }
        for (a in articles) {
            val n = a.replace(Regex("[^0-9]"), "").trim()
            if (n.isEmpty()) continue
            where.append(" AND ',' || REPLACE(articles,' ','') || ',' LIKE '%,$n,%'")
        }
        db.rawQuery("SELECT COUNT(*) FROM judgments WHERE $where", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun get(id: Int): JudgmentFull? {
        db.rawQuery(
            """SELECT id, case_number, parties, subject, court, judges, articles, laws,
                      category, summary, full_content, length, is_favorite
               FROM judgments WHERE id = $id""", null
        ).use { c ->
            if (!c.moveToNext()) return null
            return JudgmentFull(
                id = c.getInt(0),
                caseNumber = c.getString(1),
                parties = c.getString(2),
                subject = c.getString(3),
                court = c.getString(4),
                judges = c.getString(5),
                articles = c.getString(6),
                laws = c.getString(7),
                category = c.getString(8),
                summary = c.getString(9),
                fullContent = c.getString(10),
                length = c.getInt(11),
                isFavorite = c.getInt(12) == 1
            )
        }
    }

    /** رای‌های مرتبط: اشتراک در مواد قانونی */
    fun related(full: JudgmentFull, limit: Int = 8): List<Judgment> {
        val arts = full.articles.split('،', ',').map { it.trim() }
            .mapNotNull { Regex("[0-9]+").find(it.replace('۰', '0'))?.value?.toIntOrNull() }
            .distinct().take(3)
        if (arts.isEmpty()) return emptyList()
        val ors = arts.joinToString(" OR ") {
            "',' || REPLACE(j.articles,' ','') || ',' LIKE '%,$it,%'"
        }
        db.rawQuery(
            """SELECT j.id, j.case_number, j.parties, j.subject, j.court, j.judges,
                      j.articles, j.laws, j.category, j.summary, j.length, j.is_favorite
               FROM judgments j WHERE j.id != ${full.id} AND ($ors)
               ORDER BY RANDOM() LIMIT $limit""", null
        ).use { c ->
            val out = ArrayList<Judgment>()
            while (c.moveToNext()) out.add(readLight(c))
            return out
        }
    }

    fun categoryStats(): List<CategoryStat> {
        val out = ArrayList<CategoryStat>()
        db.rawQuery(
            "SELECT category, COUNT(*) FROM judgments GROUP BY category ORDER BY COUNT(*) DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0)
                out.add(CategoryStat(name, c.getInt(1), Categories.colorOf(name)))
            }
        }
        return out
    }

    fun topArticles(limit: Int = 40): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>()
        db.rawQuery("SELECT article, cnt FROM articles ORDER BY cnt DESC LIMIT $limit", null)
            .use { c ->
                while (c.moveToNext()) out.add(c.getInt(0) to c.getInt(1))
            }
        return out
    }

    /** واکشی چند رای با شناسه (برای فهرست علاقه‌مندی‌ها) */
    fun byIds(ids: Collection<Int>): List<Judgment> {
        if (ids.isEmpty()) return emptyList()
        val out = ArrayList<Judgment>(ids.size)
        val list = ids.joinToString(",")
        db.rawQuery(
            """SELECT j.id, j.case_number, j.parties, j.subject, j.court, j.judges,
                      j.articles, j.laws, j.category, j.summary, j.length, j.is_favorite
               FROM judgments j WHERE j.id IN ($list)""", null
        ).use { c ->
            while (c.moveToNext()) {
                val j = readLight(c)
                out.add(j)
            }
        }
        // ترتیب: جدیدترین شناسه‌ها اول
        return out.sortedByDescending { it.id }
    }

    fun total(): Int {
        if (totalCount > 0) return totalCount
        db.rawQuery("SELECT COUNT(*) FROM judgments", null).use { c ->
            if (c.moveToFirst()) totalCount = c.getInt(0)
        }
        return totalCount
    }

    private fun readLight(c: android.database.Cursor) = Judgment(
        id = c.getInt(0),
        caseNumber = c.getString(1),
        parties = c.getString(2),
        subject = c.getString(3),
        court = c.getString(4),
        judges = c.getString(5),
        articles = c.getString(6),
        laws = c.getString(7),
        category = c.getString(8),
        summary = c.getString(9),
        length = c.getInt(10),
        isFavorite = c.getInt(11) == 1
    )

    companion object {
        private const val DB_NAME = "judgments.db"
        private const val DB_VERSION = 3
        private const val ASSET_DB = "judgments.db.gz"
        private const val MIN_DB_SIZE = 150L * 1024 * 1024  // ~۱۵۰ مگابایت
        private const val KEY_ASSET_VERSION = "db_asset_version"

        @Volatile private var totalCount = 0

        @Volatile private var instance: Db? = null

        fun get(context: Context): Db = instance ?: synchronized(this) {
            instance ?: Db(Helper(context.applicationContext)).also { instance = it }
        }
    }
}

object Categories {
    const val CRIMINAL = "امور کیفری"
    const val CIVIL = "امور مدنی"
    const val FAMILY = "امور خانواده"
    const val REGISTRY = "امور ثبتی"
    const val ADMIN = "امور اداری"
    const val LABOR = "امور کار"
    const val OTHER = "متفرقه"

    val all = listOf(CRIMINAL, CIVIL, FAMILY, REGISTRY, ADMIN, LABOR, OTHER)

    fun colorOf(name: String): Int = when (name) {
        CRIMINAL -> 0xFFC62828.toInt()
        CIVIL -> 0xFF1565C0.toInt()
        FAMILY -> 0xFFEF6C00.toInt()
        REGISTRY -> 0xFF6A1B9A.toInt()
        ADMIN -> 0xFF00695C.toInt()
        LABOR -> 0xFF8E24AA.toInt()
        else -> 0xFF546E7A.toInt()
    }

    fun iconOf(name: String): String = when (name) {
        CRIMINAL -> "⚖"
        CIVIL -> "📜"
        FAMILY -> "🏠"
        REGISTRY -> "📑"
        ADMIN -> "🏛"
        LABOR -> "👷"
        else -> "🗂"
    }
}
