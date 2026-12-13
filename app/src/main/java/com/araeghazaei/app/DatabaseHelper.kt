package com.araeghazaei.app

import android.content.Context
import android.content.SharedPreferences
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import android.content.ContentValues
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlin.text.Regex
import kotlin.text.buildString

object DatabaseHelper {
    private const val DB_NAME_REFERENCE = "reference.db"
    private const val DB_NAME_USER = "app_data.db"
    private const val ASSET_DB_GZ = "judgments.db.gz"
    private const val PREFS = "app_prefs"
    private const val KEY_REF_READY = "reference_ready"
    private const val KEY_DATA_VERSION = "data_version"
    private const val KEY_DARK_MODE = "dark_mode"
    private const val KEY_FONT_SIZE = "font_size"
    private const val DATA_VERSION = 1

    private val FA_TO_LATIN_DIGITS = mapOf(
        '۰' to '0', '۱' to '1', '۲' to '2', '۳' to '3', '۴' to '4',
        '۵' to '5', '۶' to '6', '۷' to '7', '۸' to '8', '۹' to '9'
    )
    private val AR_TO_LATIN_DIGITS = mapOf(
        '٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4',
        '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9'
    )
    private val DIACRITICS = setOf(
        '\u064B', '\u064C', '\u064D', '\u064E', '\u064F', '\u0650', '\u0651', '\u0652', '\u0640'
    )

    fun normalizeText(text: String?): String {
        if (text.isNullOrBlank()) return ""
        return buildString {
            for (ch in text) {
                when {
                    ch in DIACRITICS -> { /* strip */ }
                    ch == 'ي' || ch == 'ى' || ch == 'ئ' -> append('ی')
                    ch == 'ك' -> append('ک')
                    ch == 'آ' || ch == 'أ' || ch == 'إ' -> append('ا')
                    ch == 'ؤ' -> append('و')
                    ch == 'ة' || ch == 'ۀ' -> append('ه')
                    ch == '‌' -> append(' ')
                    ch in FA_TO_LATIN_DIGITS -> append(FA_TO_LATIN_DIGITS[ch])
                    ch in AR_TO_LATIN_DIGITS -> append(AR_TO_LATIN_DIGITS[ch])
                    else -> append(ch)
                }
            }
        }.lowercase().replace(Regex("\\s+"), " ").trim()
    }

    private var referenceDb: SQLiteDatabase? = null
    private var userDbHelper: UserDbOpenHelper? = null
    private var contextRef: Context? = null

    @Synchronized
    fun init(context: Context) {
        contextRef = context
        val filesDir = context.filesDir
        val referencePath = File(filesDir, DB_NAME_REFERENCE).absolutePath
        val prefs: SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        val currentVersion = prefs.getInt(KEY_DATA_VERSION, 0)
        if (currentVersion != DATA_VERSION || !prefs.getBoolean(KEY_REF_READY, false)) {
            decompressAssetDb(context, referencePath)
            prefs.edit().putBoolean(KEY_REF_READY, true).putInt(KEY_DATA_VERSION, DATA_VERSION).apply()
        }

        try {
            referenceDb = SQLiteDatabase.openDatabase(referencePath, null, SQLiteDatabase.OPEN_READONLY)
        } catch (e: SQLiteException) {
            decompressAssetDb(context, referencePath)
            referenceDb = SQLiteDatabase.openDatabase(referencePath, null, SQLiteDatabase.OPEN_READONLY)
        }

        userDbHelper = UserDbOpenHelper(context)
    }

    private fun decompressAssetDb(context: Context, destPath: String) {
        val assetName = ASSET_DB_GZ
        val input: InputStream = context.assets.open(assetName)
        val gz = GZIPInputStream(BufferedInputStream(input))
        val out = FileOutputStream(destPath)
        val buffer = ByteArray(8192)
        var len: Int
        while (gz.read(buffer).also { len = it } != -1) {
            out.write(buffer, 0, len)
        }
        gz.close()
        out.close()
        input.close()
    }

    fun getReferenceDb(): SQLiteDatabase? = referenceDb
    fun getUserDb(): SQLiteDatabase {
        if (userDbHelper == null) {
            throw IllegalStateException("DatabaseHelper.init() must be called first")
        }
        return userDbHelper!!.writableDatabase
    }

    fun close() {
        referenceDb?.close()
        referenceDb = null
        userDbHelper?.close()
        userDbHelper = null
    }

    fun search(query: String, scope: String, limit: Int = 50, offset: Int = 0): List<Judgment> {
        val normalized = normalizeText(query)
        val results = mutableListOf<Judgment>()

        val refDb = referenceDb ?: return results
        val userDb = getUserDb()

        val refResults = when (scope) {
            "subject" -> searchRef(refDb,
                "subject LIKE ? OR title LIKE ?", arrayOf("%$normalized%", "%$normalized%"), limit, offset)
            "article" -> {
                val no = Regex("[0-9]+").find(normalized)?.value
                if (no == null) emptyList() else searchRefArticle(refDb, no, limit, offset)
            }
            "law" -> searchRef(refDb, "laws LIKE ?", arrayOf("%$normalized%"), limit, offset)
            "text" -> searchRef(refDb, "text LIKE ?", arrayOf("%$normalized%"), limit, offset)
            else -> searchRef(refDb,
                "(subject LIKE ? OR title LIKE ? OR text LIKE ? OR laws LIKE ? OR article_nos LIKE ?)",
                arrayOf("%$normalized%", "%$normalized%", "%$normalized%", "%$normalized%", "%$normalized%"),
                limit, offset)
        }
        results.addAll(refResults)

        val remaining = limit - results.size
        if (remaining > 0) {
            results.addAll(searchUser(userDb, normalized, scope, remaining, 0))
        }

        val normQuery = normalized
        results.sortWith(compareBy(
            { -(if (scope == "subject" || scope == "all") subjectTitleScore(it, normQuery) else 0) },
            { -articleMatchCount(it) },
            { -it.id }
        ))

        return results.take(limit)
    }

    private fun subjectTitleScore(j: Judgment, query: String): Int {
        var score = 0
        val subj = normalizeText(j.subject)
        val tit = normalizeText(j.title)
        if (subj.contains(query)) score += 2
        if (tit.contains(query)) score += 2
        if (subj == query) score += 5
        if (tit == query) score += 5
        return score
    }

    private fun articleMatchCount(j: Judgment): Int {
        if (j.articleNos.isNullOrBlank()) return 0
        return j.articleNos.split(" ").filter { it.isNotBlank() }.size
    }

    private fun searchRef(
        db: SQLiteDatabase, where: String, args: Array<String>,
        limit: Int, offset: Int
    ): List<Judgment> {
        val list = mutableListOf<Judgment>()
        val cursor = db.query(
            "judgments",
            arrayOf("id", "title", "subject", "court", "date", "articles", "laws", "article_nos"),
            where, args, null, null, "id DESC", "$limit OFFSET $offset"
        )
        while (cursor.moveToNext()) {
            list.add(Judgment(
                cursor.getLong(0), "reference",
                cursor.getString(1), cursor.getString(2), cursor.getString(3),
                cursor.getString(4), null,
                cursor.getString(5), cursor.getString(6), cursor.getString(7)
            ))
        }
        cursor.close()
        return list
    }

    fun getFullTextById(id: Long, source: String): String? {
        return if (source == "reference") {
            val db = referenceDb ?: return null
            val cursor = db.query(
                "judgments", arrayOf("text"), "id = ?", arrayOf(id.toString()),
                null, null, null
            )
            val text = if (cursor.moveToNext()) cursor.getString(0) else null
            cursor.close()
            text
        } else {
            val db = getUserDb()
            val cursor = db.query(
                "user_judgments", arrayOf("body"), "id = ?", arrayOf(id.toString()),
                null, null, null
            )
            val text = if (cursor.moveToNext()) cursor.getString(0) else null
            cursor.close()
            text
        }
    }

    private fun searchRefArticle(db: SQLiteDatabase, articleNo: String, limit: Int, offset: Int): List<Judgment> {
        val list = mutableListOf<Judgment>()
        val sql = """
            SELECT DISTINCT j.id, j.title, j.subject, j.court, j.date, j.articles, j.laws, j.article_nos
            FROM judgments j
            JOIN judgment_articles ja ON ja.judgment_id = j.id
            WHERE ja.article_no = ?
            ORDER BY j.id DESC
            LIMIT ? OFFSET ?
        """.trimIndent()
        val cursor = db.rawQuery(sql, arrayOf(articleNo, limit.toString(), offset.toString()))
        while (cursor.moveToNext()) {
            list.add(Judgment(
                cursor.getLong(0), "reference",
                cursor.getString(1), cursor.getString(2), cursor.getString(3),
                cursor.getString(4), null,
                cursor.getString(5), cursor.getString(6), cursor.getString(7)
            ))
        }
        cursor.close()
        return list
    }

    private fun searchUser(
        db: SQLiteDatabase, query: String, scope: String,
        limit: Int = 50, offset: Int = 0
    ): List<Judgment> {
        val list = mutableListOf<Judgment>()
        val normalized = normalizeText(query)
        val q = "%$normalized%"
        val (where, args) = when (scope) {
            "subject" -> "title LIKE ? OR subject LIKE ?" to arrayOf(q, q)
            "article" -> {
                val no = Regex("[0-9]+").find(normalized)?.value
                if (no == null) "1 = 0" to emptyArray() else "article_nos LIKE ?" to arrayOf("%$no%")
            }
            "law" -> "laws LIKE ?" to arrayOf(q)
            "text" -> "body LIKE ?" to arrayOf(q)
            else -> "(title LIKE ? OR subject LIKE ? OR body LIKE ? OR laws LIKE ? OR article_nos LIKE ?)" to
                arrayOf(q, q, q, q, q)
        }
        val cursor = db.query(
            "user_judgments",
            arrayOf("id", "title", "subject", "court", "date", "articles", "laws", "article_nos"),
            where, args, null, null, "id DESC", "$limit OFFSET $offset"
        )
        while (cursor.moveToNext()) {
            list.add(Judgment(
                cursor.getLong(0), "user",
                cursor.getString(1), cursor.getString(2), cursor.getString(3),
                cursor.getString(4), null,
                cursor.getString(5), cursor.getString(6), cursor.getString(7)
            ))
        }
        cursor.close()
        return list
    }

    fun searchCount(query: String, scope: String): Long {
        val normalized = normalizeText(query)
        val q = "%$normalized%"
        val refDb = referenceDb ?: return 0L
        val userDb = getUserDb()

        val refCount = when (scope) {
            "subject" -> {
                val c = refDb.rawQuery("SELECT COUNT(*) FROM judgments WHERE subject LIKE ? OR title LIKE ?", arrayOf(q, q))
                val n = if (c.moveToNext()) c.getLong(0) else 0
                c.close()
                n
            }
            "article" -> {
                val no = Regex("[0-9]+").find(normalized)?.value
                if (no == null) 0L else {
                    val c = refDb.rawQuery("SELECT COUNT(DISTINCT j.id) FROM judgments j JOIN judgment_articles ja ON ja.judgment_id = j.id WHERE ja.article_no = ?", arrayOf(no))
                    val n = if (c.moveToNext()) c.getLong(0) else 0
                    c.close()
                    n
                }
            }
            "law" -> {
                val c = refDb.rawQuery("SELECT COUNT(*) FROM judgments WHERE laws LIKE ?", arrayOf(q))
                val n = if (c.moveToNext()) c.getLong(0) else 0
                c.close()
                n
            }
            "text" -> {
                val c = refDb.rawQuery("SELECT COUNT(*) FROM judgments WHERE text LIKE ?", arrayOf(q))
                val n = if (c.moveToNext()) c.getLong(0) else 0
                c.close()
                n
            }
            else -> {
                val c = refDb.rawQuery(
                    "SELECT COUNT(*) FROM judgments WHERE subject LIKE ? OR title LIKE ? OR text LIKE ? OR laws LIKE ? OR article_nos LIKE ?",
                    arrayOf(q, q, q, q, q)
                )
                val n = if (c.moveToNext()) c.getLong(0) else 0
                c.close()
                n
            }
        }

        val userCount = when (scope) {
            "subject" -> {
                val c = userDb.rawQuery("SELECT COUNT(*) FROM user_judgments WHERE title LIKE ? OR subject LIKE ?", arrayOf(q, q))
                val n = if (c.moveToNext()) c.getLong(0) else 0
                c.close()
                n
            }
            "article" -> {
                val no = Regex("[0-9]+").find(normalized)?.value
                if (no == null) 0L else {
                    val c = userDb.rawQuery("SELECT COUNT(*) FROM user_judgments WHERE article_nos LIKE ?", arrayOf("%$no%"))
                    val n = if (c.moveToNext()) c.getLong(0) else 0
                    c.close()
                    n
                }
            }
            "law" -> {
                val c = userDb.rawQuery("SELECT COUNT(*) FROM user_judgments WHERE laws LIKE ?", arrayOf(q))
                val n = if (c.moveToNext()) c.getLong(0) else 0
                c.close()
                n
            }
            "text" -> {
                val c = userDb.rawQuery("SELECT COUNT(*) FROM user_judgments WHERE body LIKE ?", arrayOf(q))
                val n = if (c.moveToNext()) c.getLong(0) else 0
                c.close()
                n
            }
            else -> {
                val c = userDb.rawQuery(
                    "SELECT COUNT(*) FROM user_judgments WHERE title LIKE ? OR subject LIKE ? OR body LIKE ? OR laws LIKE ? OR article_nos LIKE ?",
                    arrayOf(q, q, q, q, q)
                )
                val n = if (c.moveToNext()) c.getLong(0) else 0
                c.close()
                n
            }
        }

        return refCount + userCount
    }

    fun getReferenceJudgment(id: Long): Judgment? {
        val db = referenceDb ?: return null
        val cursor = db.query(
            "judgments",
            arrayOf("id", "title", "subject", "court", "date", "text", "articles", "laws", "article_nos"),
            "id = ?", arrayOf(id.toString()), null, null, null
        )
        var result: Judgment? = null
        if (cursor.moveToNext()) {
            result = Judgment(
                cursor.getLong(0), "reference",
                cursor.getString(1), cursor.getString(2), cursor.getString(3),
                cursor.getString(4), cursor.getString(5), cursor.getString(6),
                cursor.getString(7), cursor.getString(8)
            )
        }
        cursor.close()
        return result
    }

    fun getUserJudgment(localId: Long): Judgment? {
        val db = getUserDb()
        val cursor = db.query(
            "user_judgments",
            arrayOf("id", "title", "subject", "court", "date", "body", "articles", "laws", "article_nos"),
            "id = ?", arrayOf(localId.toString()), null, null, null
        )
        var result: Judgment? = null
        if (cursor.moveToNext()) {
            result = Judgment(
                cursor.getLong(0), "user",
                cursor.getString(1), cursor.getString(2), cursor.getString(3),
                cursor.getString(4), cursor.getString(5), cursor.getString(6),
                cursor.getString(7), cursor.getString(8)
            )
        }
        cursor.close()
        return result
    }

    fun getJudgment(id: Long, source: String): Judgment? = if (source == "reference") {
        getReferenceJudgment(id)
    } else {
        getUserJudgment(id)
    }

    fun addJudgment(
        title: String, court: String?, date: String?,
        laws: String?, articles: String?, body: String
    ): Long {
        val db = getUserDb()
        val articleNos = extractArticleNumbers(articles)
        val values = ContentValues().apply {
            put("title", title)
            put("subject", title)
            put("court", court)
            put("date", date)
            put("body", body)
            put("articles", articles)
            put("laws", laws)
            put("article_nos", articleNos)
            put("created_at", System.currentTimeMillis())
        }
        return db.insert("user_judgments", null, values)
    }

    fun getUserJudgments(): List<Judgment> {
        val list = mutableListOf<Judgment>()
        val db = getUserDb()
        val cursor = db.query(
            "user_judgments",
            arrayOf("id", "title", "subject", "court", "date", "body", "articles", "laws", "article_nos"),
            null, null, null, null, "id DESC"
        )
        while (cursor.moveToNext()) {
            list.add(Judgment(
                cursor.getLong(0), "user",
                cursor.getString(1), cursor.getString(2), cursor.getString(3),
                cursor.getString(4), cursor.getString(5), cursor.getString(6),
                cursor.getString(7), cursor.getString(8)
            ))
        }
        cursor.close()
        return list
    }

    fun getRelatedByArticle(articleNo: String, excludeId: Long): List<Judgment> {
        val list = mutableListOf<Judgment>()
        val refDb = referenceDb ?: return list
        val userDb = getUserDb()

        val sql = """
            SELECT DISTINCT j.id, j.title, j.subject, j.court, j.date, j.text, j.articles, j.laws, j.article_nos
            FROM judgments j
            JOIN judgment_articles ja ON ja.judgment_id = j.id
            WHERE ja.article_no = ? AND j.id != ?
            ORDER BY j.id ASC
            LIMIT 20
        """.trimIndent()
        var cursor = refDb.rawQuery(sql, arrayOf(articleNo, excludeId.toString()))
        while (cursor.moveToNext()) {
            list.add(Judgment(
                cursor.getLong(0), "reference",
                cursor.getString(1), cursor.getString(2), cursor.getString(3),
                cursor.getString(4), cursor.getString(5), cursor.getString(6),
                cursor.getString(7), cursor.getString(8)
            ))
        }
        cursor.close()

        val cu = userDb.query(
            "user_judgments",
            arrayOf("id", "title", "subject", "court", "date", "body", "articles", "laws", "article_nos"),
            "article_nos LIKE ?", arrayOf("%$articleNo%"), null, null, "id DESC", "20"
        )
        while (cu.moveToNext()) {
            list.add(Judgment(
                cu.getLong(0), "user",
                cu.getString(1), cu.getString(2), cu.getString(3),
                cu.getString(4), cu.getString(5), cu.getString(6),
                cu.getString(7), cu.getString(8)
            ))
        }
        cu.close()
        return list
    }

    internal fun extractArticleNumbers(articles: String?): String? {
        if (articles == null) return null
        val nums = mutableListOf<String>()
        // Remove "تبصره" (tabnote/note) patterns so note numbers aren't treated as articles
        val textWithoutNotes = articles.replace(Regex("(?i)تبصره\\s*[0-9۰-۹]+"), "")
        val normalized = normalizeText(textWithoutNotes)
        val regex = Regex("""([0-9]{1,5})""")
        for (m in regex.findAll(normalized)) {
            val n = m.groupValues[1]
            // Convert Latin digits back to Persian for display
            val persianN = n.replace('0', '۰').replace('1', '۱').replace('2', '۲').replace('3', '۳').replace('4', '۴').replace('5', '۵').replace('6', '۶').replace('7', '۷').replace('8', '۸').replace('9', '۹')
            if (!nums.contains(persianN)) nums.add(persianN)
        }
        return if (nums.isEmpty()) null else nums.joinToString(" ")
    }

    fun getReferenceCount(): Long {
        val db = referenceDb ?: return 0
        val c = db.rawQuery("SELECT COUNT(*) FROM judgments", null)
        val n = if (c.moveToNext()) c.getLong(0) else 0
        c.close()
        return n
    }

    fun getArticleCount(): Long {
        val db = referenceDb ?: return 0
        val c = db.rawQuery("SELECT COUNT(*) FROM judgment_articles", null)
        val n = if (c.moveToNext()) c.getLong(0) else 0
        c.close()
        return n
    }

    fun getUserCount(): Long {
        val db = getUserDb()
        val c = db.rawQuery("SELECT COUNT(*) FROM user_judgments", null)
        val n = if (c.moveToNext()) c.getLong(0) else 0
        c.close()
        return n
    }

    // ---------- Category browsing (دش Browse شاخه‌ای) ----------
    data class CategoryInfo(
        val id: Int,
        val parentId: Int?,
        val name: String,
        val description: String?,
        val level: Int,
        val judgmentCount: Int
    )

    /** Get top-level categories (parent_id IS NULL) with recursive judgment counts. */
    fun getTopLevelCategories(): List<CategoryInfo> {
        val db = referenceDb ?: return emptyList()
        val list = mutableListOf<CategoryInfo>()
        val cursor = db.query(
            "categories",
            arrayOf("id", "parent_id", "name", "description", "level"),
            "parent_id IS NULL", null, null, null, "id ASC"
        )
        while (cursor.moveToNext()) {
            val id = cursor.getInt(0)
            list.add(CategoryInfo(
                id, null,
                cursor.getString(2) ?: "",
                cursor.getString(3),
                cursor.getInt(4),
                getJudgmentCountByCategoryRecursive(id)
            ))
        }
        cursor.close()
        return list
    }

    /** Get sub-categories of a given parent category with recursive judgment counts. */
    fun getSubCategories(parentId: Int): List<CategoryInfo> {
        val db = referenceDb ?: return emptyList()
        val list = mutableListOf<CategoryInfo>()
        val cursor = db.query(
            "categories",
            arrayOf("id", "parent_id", "name", "description", "level"),
            "parent_id = ?", arrayOf(parentId.toString()), null, null, "id ASC"
        )
        while (cursor.moveToNext()) {
            val id = cursor.getInt(0)
            list.add(CategoryInfo(
                id, parentId,
                cursor.getString(2) ?: "",
                cursor.getString(3),
                cursor.getInt(4),
                getJudgmentCountByCategoryRecursive(id)
            ))
        }
        cursor.close()
        return list
    }

    /** Get judgments under a category (including judgments from sub-categories). */
    fun getJudgmentsByCategory(categoryId: Int, limit: Int = 50, offset: Int = 0): List<Judgment> {
        val db = referenceDb ?: return emptyList()
        val list = mutableListOf<Judgment>()
        // Use recursive CTE to include judgments from all sub-categories
        val cursor = db.rawQuery("""
            WITH RECURSIVE sub(id) AS (
                SELECT ? UNION ALL SELECT c.id FROM categories c JOIN sub ON c.parent_id = sub.id
            )
            SELECT DISTINCT j.id, j.title, j.subject, j.court, j.date, j.text, j.articles, j.laws, j.article_nos
            FROM judgments j
            JOIN judgment_categories jc ON jc.judgment_id = j.id
            WHERE jc.category_id IN (SELECT id FROM sub)
            ORDER BY j.id DESC
            LIMIT ? OFFSET ?
        """, arrayOf(categoryId.toString(), limit.toString(), offset.toString()))
        while (cursor.moveToNext()) {
            list.add(Judgment(
                cursor.getLong(0), "reference",
                cursor.getString(1), cursor.getString(2), cursor.getString(3),
                cursor.getString(4), cursor.getString(5), cursor.getString(6),
                cursor.getString(7), cursor.getString(8)
            ))
        }
        cursor.close()
        return list
    }

    /** Get total count of judgments under a category (recursive, includes sub-categories). */
    fun getJudgmentCountByCategoryRecursive(categoryId: Int): Int {
        val db = referenceDb ?: return 0
        val c = db.rawQuery("""
            WITH RECURSIVE sub(id) AS (
                SELECT ? UNION ALL SELECT c.id FROM categories c JOIN sub ON c.parent_id = sub.id
            )
            SELECT COUNT(DISTINCT judgment_id)
            FROM judgment_categories
            WHERE category_id IN (SELECT id FROM sub)
        """, arrayOf(categoryId.toString()))
        val n = if (c.moveToNext()) c.getInt(0) else 0
        c.close()
        return n
    }

    /** Get total count of judgments directly under a category (non-recursive). */
    fun getJudgmentCountByCategory(categoryId: Int): Int {
        val db = referenceDb ?: return 0
        val c = db.rawQuery("SELECT COUNT(DISTINCT judgment_id) FROM judgment_categories WHERE category_id = ?",
            arrayOf(categoryId.toString()))
        val n = if (c.moveToNext()) c.getInt(0) else 0
        c.close()
        return n
    }

    /** Get category name by ID. */
    fun getCategoryName(categoryId: Int): String {
        val db = referenceDb ?: return ""
        val c = db.rawQuery("SELECT name FROM categories WHERE id = ?", arrayOf(categoryId.toString()))
        val name = if (c.moveToNext()) c.getString(0) else ""
        c.close()
        return name
    }

    private class UserDbOpenHelper(context: Context) : SQLiteOpenHelper(context, DB_NAME_USER, null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("""
                CREATE TABLE user_judgments (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    title TEXT,
                    subject TEXT,
                    court TEXT,
                    date TEXT,
                    body TEXT,
                    articles TEXT,
                    laws TEXT,
                    article_nos TEXT,
                    created_at INTEGER
                )
            """)
            db.execSQL("CREATE INDEX idx_user_judgments_article ON user_judgments(article_nos)")
            db.execSQL("CREATE INDEX idx_user_judgments_law ON user_judgments(laws)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldV: Int, newV: Int) {
            if (oldV < 2) {
            }
        }
    }
}
