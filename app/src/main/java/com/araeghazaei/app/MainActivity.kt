package com.araeghazaei.app

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val db = DatabaseHelper
        findViewById<TextView>(R.id.tv_stat_judgments_value).text =
            db.getReferenceCount().toString().replace(Regex("(\\d{3})(?=\\d)"), "$1,")
        findViewById<TextView>(R.id.tv_stat_articles_value).text =
            db.getArticleCount().toString().replace(Regex("(\\d{3})(?=\\d)"), "$1,")

        findViewById<Button>(R.id.btn_search_subject).setOnClickListener {
            openSearch("subject")
        }
        findViewById<Button>(R.id.btn_search_article).setOnClickListener {
            openSearch("article")
        }
        findViewById<Button>(R.id.btn_search_law).setOnClickListener {
            openSearch("law")
        }
        findViewById<Button>(R.id.btn_add_judgment).setOnClickListener {
            startActivity(Intent(this, AddJudgmentActivity::class.java))
        }
        findViewById<Button>(R.id.btn_compare_laws).setOnClickListener {
            openSearch("article", "مطابقت رای با قانون")
        }
        findViewById<Button>(R.id.btn_share).setOnClickListener {
            shareApp()
        }
        findViewById<Button>(R.id.btn_about).setOnClickListener {
            showAbout()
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

    private fun shareApp() {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, getString(R.string.app_name))
            putExtra(
                Intent.EXTRA_TEXT,
                "برنامه آرای قضایی — دسترسی سریع به ۴۶٬۶۱۶ رای قضایی با استخراج مواد قانونی. برای قاضیان و وکلا."
            )
        }
        startActivity(Intent.createChooser(send, getString(R.string.btn_share)))
    }

    private fun showAbout() {
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(getString(R.string.about_title))
            .setMessage(getString(R.string.about_text))
            .setPositiveButton("بستن") { _, _ -> }
            .show()
    }
}
