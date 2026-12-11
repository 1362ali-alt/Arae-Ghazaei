package com.araeghazaei.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.preference.PreferenceManager
import android.view.Menu
import android.view.MenuItem
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar

class JudgmentDetailActivity : AppCompatActivity() {
    private lateinit var tvTitle: TextView
    private lateinit var tvMeta: TextView
    private lateinit var tvArticles: TextView
    private lateinit var tvText: TextView
    private lateinit var tvRelatedLabel: TextView
    private lateinit var tvRelated: TextView
    private var currentId: Long = 0
    private var currentSource: String = "reference"
    private var currentText: String = ""
    private lateinit var prefs: SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = PreferenceManager.getDefaultSharedPreferences(this)
        setContentView(R.layout.activity_judgment_detail)
        setSupportActionBar(findViewById(R.id.toolbar))

        currentId = intent.getLongExtra("id", 0)
        currentSource = intent.getStringExtra("source") ?: "reference"
        setTitle("رای")
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        tvTitle = findViewById(R.id.tv_detail_title)
        tvMeta = findViewById(R.id.tv_detail_meta)
        tvArticles = findViewById(R.id.tv_detail_articles)
        tvText = findViewById(R.id.tv_detail_text)
        tvRelatedLabel = findViewById(R.id.tv_detail_related_label)
        tvRelated = findViewById(R.id.tv_detail_related)

        loadDetail()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.detail_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_copy -> {
                copyToClipboard(currentText)
                true
            }
            R.id.action_share_detail -> {
                shareJudgment()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun loadDetail() {
        val j = DatabaseHelper.getJudgment(currentId, currentSource)
        if (j != null) {
            tvTitle.text = j.title ?: "رای #$currentId"
            val meta = StringBuilder()
            meta.append("موضوع: ").append(j.subject ?: "—").append("   |   ")
            meta.append("مرجع: ").append(j.court ?: "—").append("   |   ")
            meta.append("تاریخ: ").append(j.date ?: "—")
            tvMeta.text = meta.toString()
            tvArticles.text = "مواد: " + (j.articles ?: "—")
            applyTextFormatting()
            loadFullText()
            loadRelated(j)
        } else {
            tvTitle.text = "رای #$currentId"
            tvMeta.text = "موضوع: —   |   مرجع: —   |   تاریخ: —"
            tvArticles.text = "مواد: —"
            tvText.text = currentText
            applyTextFormatting()
            tvRelatedLabel.visibility = android.view.View.GONE
            tvRelated.visibility = android.view.View.GONE
        }
    }

    /** ۵.۳: نمایش رأی‌های مرتبط با همین ماده */
    private fun loadRelated(j: Judgment) {
        // Extract first article number from the articles field
        val articleNo = j.articleNos?.let { nums ->
            nums.split(" ").firstOrNull { it.isNotBlank() }
        } ?: return

        Thread {
            val related = DatabaseHelper.getRelatedByArticle(articleNo, currentId)
            runOnUiThread {
                if (related.isNotEmpty()) {
                    tvRelatedLabel.visibility = android.view.View.VISIBLE
                    tvRelated.visibility = android.view.View.VISIBLE
                    tvRelated.text = related.map { it.title ?: "رای #${it.id}" }
                        .joinToString("، ")
                } else {
                    tvRelatedLabel.visibility = android.view.View.GONE
                    tvRelated.visibility = android.view.View.GONE
                }
            }
        }.start()
    }

    private fun applyTextFormatting() {
        val size = MainActivity.getFontSizeMultiplier(prefs)
        tvText.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, size)
        tvText.setLineSpacing(size * 0.2f, 1f)
        tvTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, size * 1.2f)
        tvMeta.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, size * 0.9f)
        tvArticles.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, size * 0.9f)
    }

    private fun loadFullText() {
        Thread {
            val txt = DatabaseHelper.getFullTextById(currentId, currentSource) ?: ""
            runOnUiThread {
                currentText = txt
                tvText.text = txt
                tvText.setTextIsSelectable(true)
            }
        }.start()
    }

    private fun copyToClipboard(txt: String) {
        if (txt.isBlank()) return
        val clip = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clip.setPrimaryClip(ClipData.newPlainText("رای قضایی", txt))
        Toast.makeText(this, "متن کپی شد", Toast.LENGTH_SHORT).show()
    }

    private fun shareJudgment() {
        val title = tvTitle.text?.toString() ?: "رای قضایی"
        val meta = tvMeta.text?.toString() ?: ""
        val articles = tvArticles.text?.toString() ?: ""
        val shareText = title + "\n\n" + meta + "\n" + articles + "\n\n" + currentText
        val intent = Intent(Intent.ACTION_SEND)
        intent.type = "text/plain"
        intent.putExtra(Intent.EXTRA_SUBJECT, title)
        intent.putExtra(Intent.EXTRA_TEXT, shareText)
        startActivity(Intent.createChooser(intent, getString(R.string.detail_share)))
    }
}
