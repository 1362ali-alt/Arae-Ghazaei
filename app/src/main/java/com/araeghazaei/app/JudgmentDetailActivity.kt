package com.araeghazaei.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class JudgmentDetailActivity : AppCompatActivity() {
    private lateinit var tvTitle: TextView
    private lateinit var tvMeta: TextView
    private lateinit var tvArticles: TextView
    private lateinit var tvText: TextView
    private lateinit var tvRelated: TextView
    private var currentId: Long = 0
    private var currentSource: String = "reference"
    private var currentText: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_judgment_detail)

        currentId = intent.getLongExtra("id", 0)
        currentSource = intent.getStringExtra("source") ?: "reference"
        setTitle("رای")
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        tvTitle = findViewById(R.id.tv_detail_title)
        tvMeta = findViewById(R.id.tv_detail_meta)
        tvArticles = findViewById(R.id.tv_detail_articles)
        tvText = findViewById(R.id.tv_detail_text)
        tvRelated = findViewById(R.id.tv_detail_related)

        findViewById<Button>(R.id.btn_detail_copy).setOnClickListener {
            copyToClipboard(currentText)
        }
        findViewById<Button>(R.id.btn_detail_share).setOnClickListener {
            shareJudgment()
        }

        loadDetail()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun loadDetail() {
        Thread {
            val j = DatabaseHelper.getJudgment(currentId, currentSource)
            runOnUiThread {
                if (j == null) {
                    Toast.makeText(this, getString(R.string.msg_no_data), Toast.LENGTH_SHORT).show()
                    finish()
                    return@runOnUiThread
                }
                tvTitle.text = j.title
                val meta = buildString {
                    append("موضوع: ").append(j.subject?.ifEmpty { "—" } ?: "—").append("   |   ")
                    append("مرجع: ").append(j.court?.ifEmpty { "—" } ?: "—").append("   |   ")
                    append("تاریخ: ").append(j.date?.ifEmpty { "—" } ?: "—")
                }
                tvMeta.text = meta
                tvArticles.text = "مواد: ${j.articles?.ifEmpty { "—" } ?: "—"}"
                currentText = j.text
                tvText.text = j.text
                loadRelated(j.articleNos)
            }
        }.start()
    }

    private fun loadRelated(articleNos: String?) {
        if (articleNos == null || articleNos.isBlank()) {
            tvRelated.text = getString(R.string.detail_no_related)
            return
        }
        // Use the first article number to find related judgments
        val first = articleNos.split(" ").firstOrNull() ?: return
        Thread {
            val related = DatabaseHelper.getRelatedByArticle(first, if (currentSource == "reference") currentId else -1L)
            runOnUiThread {
                if (related.isEmpty()) {
                    tvRelated.text = getString(R.string.detail_no_related)
                } else {
                    val sb = StringBuilder("رای‌های با ماده مشترک ${first}:\n\n")
                    related.take(8).forEach { r ->
                        sb.append("• ").append(r.title).append("\n")
                    }
                    tvRelated.text = sb.toString()
                }
            }
        }.start()
    }

    private fun copyToClipboard(text: String) {
        if (text.isBlank()) return
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.primaryClip = ClipData.newPlainText("رای قضایی", text)
        Toast.makeText(this, getString(R.string.msg_copied), Toast.LENGTH_SHORT).show()
    }

    private fun shareJudgment() {
        val shareText = buildString {
            append(tvTitle.text).append("\n\n")
            append(tvMeta.text).append("\n")
            append(tvArticles.text).append("\n\n")
            append(currentText)
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, tvTitle.text.toString())
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        startActivity(Intent.createChooser(send, getString(R.string.detail_share)))
    }
}
