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

object DatabaseHelper {
    private const val DB_NAME_REFERENCE = "reference.db"
    private const val DB_NAME_USER = "app_data.db"
    private const val ASSET_DB_GZ = "judgments.db.gz"
    private const val PREFS = "app_prefs"
    private const val KEY_REF_READY = "reference_ready"

    private var referenceDb: SQLiteDatabase? = null
    private var userDbHelper: UserDbOpenHelper? = null
    private var contextRef: Context? = null

    fun init(context: Context) {
        contextRef = context
        val filesDir = context.filesDir
        val referencePath = File(filesDir, DB_NAME_REFERENCE).absolutePath
        val prefs: SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        // One-time decompress of the bundled gzipped reference database
        if (!prefs.getBoolean(KEY_REF_READY, false)) {
            decompressAssetDb(context, referencePath)
            prefs.edit().putBoolean(KEY_REF_READY, true).apply()
        }

        // Open reference database read-only
        try {
            referenceDb = SQLiteDatabase.openDatabase(referencePath, null, SQLiteDatabase.OPEN_READONLY)
        } catch (e: SQLiteException) {
            // Fallback: try again after re-decompress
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
    fun getUserDb(): SQLiteDatabase = userDbHelper!!.writableDatabase

    fun close() {
        referenceDb?.close()
        referenceDb = null
        userDbHelper?.close()
        userDbHelper = null
    }

    // ---------- Search ----------
    fun search(query: String, scope: String): List<Judgment> {
        val q = "%$query%"
        val results = mutableListOf<Judgment>()

        val refDb = referenceDb ?: return results
        val userDb = getUserDb()

        // Reference side
        val refResults = when (scope) {
            "subject" -> searchRef(refDb, q,
                "subject LIKE ? OR title LIKE ?", arrayOf(q, q))
            "article" -> searchRefArticle(refDb, query)
            "law" -> searchRef(refDb, q,
                "laws LIKE ?", arrayOf(q))
            "text" -> searchRef(refDb, q,
                "text LIKE ?", arrayOf(q))
            else -> searchRef(refDb, q,
                "(subject LIKE ? OR title LIKE ? OR text LIKE ? OR laws LIKE ? OR article_nos LIKE ?)",
                arrayOf(q, q, q, q, q))
        }
        results.addAll(refResults)

        // User side
        results.addAll(searchUser(userDb, query, scope))

        return results
    }

    private fun searchRef(
        db: SQLiteDatabase, q: String, where: String, args: Array<String>
    ): List<Judgment> {
        val list = mutableListOf<Judgment>()
        val cursor = db.query(
            "judgments",
            arrayOf("id", "title", "subject", "court", "date", "text", "articles", "laws", "article_nos"),
            where, args, null, null, "id ASC", "200"
        )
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

    private fun searchRefArticle(db: SQLiteDatabase, query: String): List<Judgment> {
        val list = mutableListOf<Judgment>()
        // Exact article number match via junction table
        val sql = """
            SELECT DISTINCT j.id, j.title, j.subject, j.court, j.date, j.text, j.articles, j.laws, j.article_nos
            FROM judgments j
            JOIN judgment_articles ja ON ja.judgment_id = j.id
            WHERE ja.article_no = ?
            ORDER BY j.id ASC
            LIMIT 200
        """.trimIndent()
        val cursor = db.rawQuery(sql, arrayOf(query))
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

    private fun searchUser(
        db: SQLiteDatabase, query: String, scope: String
    ): List<Judgment> {
        val list = mutableListOf<Judgment>()
        val q = "%$query%"
        val (where, args) = when (scope) {
            "subject" -> "title LIKE ? OR subject LIKE ?" to arrayOf(q, q)
            "article" -> "articles LIKE ?" to arrayOf(q)
            "law" -> "laws LIKE ?" to arrayOf(q)
            "text" -> "body LIKE ?" to arrayOf(q)
            else -> "(title LIKE ? OR subject LIKE ? OR body LIKE ? OR laws LIKE ? OR articles LIKE ?)" to
                arrayOf(q, q, q, q, q)
        }
        val cursor = db.query(
            "user_judgments",
            arrayOf("id", "title", "subject", "court", "date", "body", "articles", "laws", "article_nos"),
            where, args, null, null, "id DESC", null
        )
        while (cursor.moveToNext()) {
            list.add(Judgment(
                -cursor.getLong(0), "user",
                cursor.getString(1), cursor.getString(2), cursor.getString(3),
                cursor.getString(4), cursor.getString(5), cursor.getString(6),
                cursor.getString(7), cursor.getString(8)
            ))
        }
        cursor.close()
        return list
    }

    // ---------- Detail ----------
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
                -cursor.getLong(0), "user",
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

    // ---------- Add ----------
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
                -cursor.getLong(0), "user",
                cursor.getString(1), cursor.getString(2), cursor.getString(3),
                cursor.getString(4), cursor.getString(5), cursor.getString(6),
                cursor.getString(7), cursor.getString(8)
            ))
        }
        cursor.close()
        return list
    }

    // ---------- Related by article ----------
    fun getRelatedByArticle(articleNo: String, excludeId: Long): List<Judgment> {
        val list = mutableListOf<Judgment>()
        val refDb = referenceDb ?: return list
        val userDb = getUserDb()

        // Reference: judgments sharing same article number (excluding current)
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

        // User side
        val cu = userDb.query(
            "user_judgments",
            arrayOf("id", "title", "subject", "court", "date", "body", "articles", "laws", "article_nos"),
            "article_nos LIKE ?", arrayOf("%$articleNo%"), null, null, "id DESC", "20"
        )
        while (cu.moveToNext()) {
            list.add(Judgment(
                -cu.getLong(0), "user",
                cu.getString(1), cu.getString(2), cu.getString(3),
                cu.getString(4), cu.getString(5), cu.getString(6),
                cu.getString(7), cu.getString(8)
            ))
        }
        cu.close()
        return list
    }

    private fun extractArticleNumbers(articles: String?): String? {
        if (articles == null) return null
        val nums = mutableListOf<String>()
        val regex = java.util.regex.Regex("""([0-9]{1,5})""")
        for (m in regex.findAll(articles)) {
            val n = m.groupValues[1]
            if (!nums.contains(n)) nums.add(n)
        }
        return if (nums.isEmpty()) null else nums.joinToString(" ")
    }

    // ---------- Stats ----------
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

    // ---------- Inner helper ----------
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
            db.execSQL("DROP TABLE IF EXISTS user_judgments")
            onCreate(db)
        }
    }

}
