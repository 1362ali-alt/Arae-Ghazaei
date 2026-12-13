package com.araeghazaei.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.araeghazaei.app.databinding.ActivityJudgmentDetailBinding
import kotlinx.coroutines.launch

class JudgmentDetailActivity : AppCompatActivity() {

    private lateinit var b: ActivityJudgmentDetailBinding
    private val repo by lazy { Repo.get(this) }
    private var judgment: JudgmentFull? = null
    private var showFull = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityJudgmentDetailBinding.inflate(layoutInflater)
        setContentView(b.root)

        setSupportActionBar(b.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        b.toolbar.setNavigationOnClickListener { finish() }

        val id = intent.getIntExtra("id", -1)
        if (id <= 0) {
            finish(); return
        }

        lifecycleScope.launch {
            val j = repo.get(id) ?: run { finish(); return@launch }
            judgment = j
            render(j)
        }

        b.btnFavorite.setOnClickListener {
            val j = judgment ?: return@setOnClickListener
            lifecycleScope.launch {
                val fav = repo.toggleFavorite(j.id)
                judgment = j.copy(isFavorite = fav)
                renderFav(fav)
            }
        }

        b.btnShare.setOnClickListener { share() }
        b.btnCopy.setOnClickListener {
            val j = judgment ?: return@setOnClickListener
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("رای قضایی", buildShareText(j)))
            toast("متن رای کپی شد")
        }
        b.btnRelated.setOnClickListener {
            val j = judgment ?: return@setOnClickListener
            val i = Intent(this, ResultsActivity::class.java)
            i.putExtra("query", "")
            i.putExtra(
                "articles",
                j.articles.split('،', ',').mapNotNull {
                    Regex("[0-9]+").find(it)?.value
                }.distinct().take(3).joinToString(",")
            )
            i.putExtra("title", "آرای مرتبط")
            startActivity(i)
        }
        b.toggleFull.setOnClickListener {
            showFull = !showFull
            b.content.text = if (showFull) judgment?.fullContent.orEmpty() else judgment?.summary.orEmpty()
            b.toggleFull.text = if (showFull) "نمایش خلاصه" else "نمایش متن کامل"
        }
    }

    private fun render(j: JudgmentFull) {
        b.categoryChip.text = "${Categories.iconOf(j.category)}  ${j.category}"
        b.categoryChip.backgroundTintList =
            android.content.res.ColorStateList.valueOf(Categories.colorOf(j.category))
        b.categoryChip.setTextColor(0xFFFFFFFF.toInt())

        b.caseNumber.text = if (j.caseNumber.isBlank() || j.caseNumber == "—") "بدون شماره" else "پرونده / دادنامه ${j.caseNumber}"
        b.subject.text = j.subject
        b.court.text = j.court
        b.parties.text = j.parties
        b.judges.visibility = if (j.judges.isBlank() || j.judges == "—") View.GONE else View.VISIBLE
        b.judges.text = "قاضی / هیئت: ${j.judges}"
        b.laws.visibility = if (j.laws.isBlank()) View.GONE else View.VISIBLE
        b.laws.text = "قوانین: ${j.laws}"
        b.articles.visibility = if (j.articles.isBlank()) View.GONE else View.VISIBLE
        b.articles.text = "مواد قانونی: ${j.articles}"
        b.length.text = "${Ui.faNumber(j.length)} نویسه"

        showFull = false
        b.content.text = j.summary
        b.toggleFull.text = "نمایش متن کامل"
        renderFav(j.isFavorite)
    }

    private fun renderFav(fav: Boolean) {
        b.btnFavorite.setImageResource(if (fav) R.drawable.ic_star_on else R.drawable.ic_star_off)
    }

    private fun buildShareText(j: JudgmentFull): String = buildString {
        appendLine("⚖️ رای قضایی")
        appendLine("موضوع: ${j.subject}")
        if (j.caseNumber.isNotBlank()) appendLine("شماره: ${j.caseNumber}")
        if (j.court.isNotBlank()) appendLine("مرجع: ${j.court}")
        if (j.articles.isNotBlank()) appendLine("مواد: ${j.articles}")
        appendLine()
        appendLine(j.fullContent.take(3000))
        appendLine()
        append("— برنامه آرای قضایی")
    }

    private fun share() {
        val j = judgment ?: return
        Ui.shareText(this, buildShareText(j))
    }

    private fun toast(msg: String) =
        android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_SHORT).show()
}
