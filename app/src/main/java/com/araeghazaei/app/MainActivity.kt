package com.araeghazaei.app

import android.app.AlertDialog
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.preference.PreferenceManager
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.Toolbar
import com.google.android.material.chip.Chip
import kotlin.text.Regex
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Apply saved theme before setContentView
        prefs = PreferenceManager.getDefaultSharedPreferences(this)
        val isDark = prefs.getBoolean("dark_mode", false)
        AppCompatDelegate.setDefaultNightMode(
            if (isDark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )

        setContentView(R.layout.activity_main)
        setSupportActionBar(findViewById(R.id.toolbar))

        // Main search box at top
        val etMainQuery = findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.et_main_query)
        val btnMainFind = findViewById<Button>(R.id.btn_main_find)

        etMainQuery.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_SEARCH) {
                btnMainFind.performClick()
                true
            } else false
        }

        btnMainFind.setOnClickListener {
            val q = etMainQuery.text.toString().trim()
            if (q.isEmpty()) {
                etMainQuery.error = getString(R.string.add_error)
                return@setOnClickListener
            }
            openSearch("all", q)
        }

        // Icon cards
        findViewById<TextView>(R.id.btn_icon_search_subject).setOnClickListener {
            openSearch("subject")
        }
        findViewById<TextView>(R.id.btn_icon_search_article).setOnClickListener {
            openSearch("article")
        }
        findViewById<TextView>(R.id.btn_icon_search_law).setOnClickListener {
            openSearch("law")
        }
        findViewById<TextView>(R.id.btn_icon_add).setOnClickListener {
            startActivity(Intent(this, AddJudgmentActivity::class.java))
        }
        findViewById<TextView>(R.id.btn_icon_compare).setOnClickListener {
            openCompareLaws()
        }

        // Dynamic stats from database (load on background thread to avoid blocking UI)
        Thread {
            val judgments = DatabaseHelper.getReferenceCount()
            val articles = DatabaseHelper.getArticleCount()
            val nf = java.text.NumberFormat.getInstance(Locale("fa", "IR"))
            runOnUiThread {
                findViewById<TextView>(R.id.tv_stat_judgments_value).text = nf.format(judgments)
                findViewById<TextView>(R.id.tv_stat_articles_value).text = nf.format(articles)
            }
        }.start()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_browse -> {
                startActivity(Intent(this, BrowseCategoriesActivity::class.java))
                true
            }
            R.id.action_add -> {
                startActivity(Intent(this, AddJudgmentActivity::class.java))
                true
            }
            R.id.action_compare -> {
                openCompareLaws()
                true
            }
            R.id.action_share_app -> {
                shareApp()
                true
            }
            R.id.action_settings -> {
                showSettings()
                true
            }
            R.id.action_about -> {
                showAbout()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun openSearch(scope: String) {
        openSearch(scope, null)
    }

    private fun openSearch(scope: String, titleOverride: String?) {
        val i = Intent(this, SearchResultsActivity::class.java)
        i.putExtra("scope", scope)
        titleOverride?.let { i.putExtra("title", it) }
        startActivity(i)
    }

    /** ۵.۴: مطابقت رأی با قانون — باز کردن جستجوی بر اساس ماده با عنوان مناسب */
    private fun openCompareLaws() {
        val i = Intent(this, SearchResultsActivity::class.java)
        i.putExtra("scope", "article")
        i.putExtra("title", getString(R.string.compare_title))
        startActivity(i)
    }

    private fun shareApp() {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, getString(R.string.app_name))
            putExtra(
                Intent.EXTRA_TEXT,
                "برنامه آرای قضایی — دسترسی سریع به رای‌های قضایی با استخراج مواد قانونی. برای قاضیان و وکلا."
            )
        }
        startActivity(Intent.createChooser(send, getString(R.string.btn_share)))
    }

    private fun showAbout() {
        val nf = java.text.NumberFormat.getInstance(Locale("fa", "IR"))
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.about_title))
            .setMessage(getString(R.string.about_text) + "\n\n" +
                getString(R.string.about_data_source) + "\n" +
                getString(R.string.about_stats_prefix) + nf.format(DatabaseHelper.getReferenceCount()) + "\n" +
                getString(R.string.about_articles_prefix) + nf.format(DatabaseHelper.getArticleCount()) + "\n\n" +
                getString(R.string.disclaimer_title) + "\n" +
                getString(R.string.disclaimer_text))
            .setPositiveButton("بستن") { _, _ -> }
            .show()
    }

    private fun showSettings() {
        val fontSizes = arrayOf(
            getString(R.string.font_size_small),
            getString(R.string.font_size_normal),
            getString(R.string.font_size_large),
            getString(R.string.font_size_extra_large)
        )

        val currentDark = prefs.getBoolean("dark_mode", false)
        val currentFontIdx = prefs.getInt("font_size_index", 1) // default = normal

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.settings_title))
            .setSingleChoiceItems(
                arrayOf(
                    if (currentDark) getString(R.string.settings_dark_mode) + " ✓" else getString(R.string.settings_dark_mode),
                    getString(R.string.settings_font_size) + ": " + fontSizes[currentFontIdx]
                ),
                -1
            ) { _, which ->
                when (which) {
                    0 -> {
                        // Toggle dark mode
                        val newDark = !currentDark
                        prefs.edit().putBoolean("dark_mode", newDark).apply()
                        AppCompatDelegate.setDefaultNightMode(
                            if (newDark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
                        )
                        recreate()
                    }
                    1 -> {
                        // Font size picker
                        AlertDialog.Builder(this)
                            .setTitle(getString(R.string.settings_font_size))
                            .setSingleChoiceItems(fontSizes, currentFontIdx) { _, idx ->
                                prefs.edit().putInt("font_size_index", idx).apply()
                            }
                            .setPositiveButton("بستن") { _, _ -> }
                            .show()
                    }
                }
            }
            .setPositiveButton("بستن") { _, _ -> }
            .show()
    }

    companion object {
        fun getFontSizeMultiplier(prefs: SharedPreferences): Float {
            val idx = prefs.getInt("font_size_index", 1)
            return floatArrayOf(14f, 16f, 18f, 22f)[idx]
        }
    }
}
