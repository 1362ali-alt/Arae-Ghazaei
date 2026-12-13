package com.araeghazaei.app

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.araeghazaei.app.databinding.ActivityResultsBinding
import com.google.android.material.chip.Chip
import kotlinx.coroutines.launch

/**
 * صفحه نتایج جستجو. ورودی‌ها: query (متن)، category، articles (فهرست مواد)، title.
 */
class ResultsActivity : AppCompatActivity() {

    private lateinit var b: ActivityResultsBinding
    private val repo by lazy { Repo.get(this) }
    private lateinit var adapter: JudgmentAdapter

    private var query = ""
    private var category: String? = null
    private var articles: List<String> = emptyList()
    private var shown = 0
    private var loading = false
    private var noMore = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityResultsBinding.inflate(layoutInflater)
        setContentView(b.root)

        setSupportActionBar(b.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        b.toolbar.setNavigationOnClickListener { finish() }

        query = intent.getStringExtra("query").orEmpty()
        category = intent.getStringExtra("category")
        val arts = intent.getStringExtra("articles").orEmpty()
        articles = arts.split(',', '،').map { it.trim() }.filter { it.isNotEmpty() }
        b.toolbar.title = intent.getStringExtra("title") ?: "نتایج"

        adapter = JudgmentAdapter(
            onClick = {
                startActivity(
                    Intent(this, JudgmentDetailActivity::class.java).putExtra("id", it.id)
                )
            },
            onFavorite = { j ->
                lifecycleScope.launch {
                    repo.toggleFavorite(j.id)
                    adapter.submitList(
                        adapter.currentList.map {
                            if (it.id == j.id) it.copy(isFavorite = !it.isFavorite) else it
                        }
                    )
                }
            }
        )
        b.list.layoutManager = LinearLayoutManager(this)
        b.list.adapter = adapter
        b.list.addOnScrollListener(object : androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: androidx.recyclerview.widget.RecyclerView, dx: Int, dy: Int) {
                if (dy <= 0) return
                val lm = rv.layoutManager as LinearLayoutManager
                if (lm.findLastVisibleItemPosition() >= adapter.itemCount - 4) loadPage()
            }
        })

        // چیپ‌های مواد قانونی
        if (articles.isNotEmpty()) {
            b.chipGroup.visibility = View.VISIBLE
            for (a in articles) {
                b.chipGroup.addView(Chip(this).apply {
                    text = "ماده $a"
                    isCheckable = false
                    isCloseIconVisible = true
                    setOnCloseIconClickListener {
                        articles = articles - a
                        b.chipGroup.removeView(this)
                        runSearch()
                    }
                })
            }
        }

        runSearch()
    }

    private fun runSearch() {
        shown = 0
        noMore = false
        loading = false
        b.progress.visibility = View.VISIBLE
        loadPage()
    }

    private fun loadPage() {
        if (loading || noMore) return
        loading = true
        lifecycleScope.launch {
            val page = repo.search(
                query = if (query.length < 2) "" else query,
                category = category,
                articles = if (query.length < 2) articles else emptyList(),
                limit = PAGE,
                offset = shown
            )
            val merged = adapter.currentList.toMutableList()
            merged.addAll(page.filter { p -> merged.none { it.id == p.id } })
            adapter.submitList(merged)
            shown += page.size
            if (page.size < PAGE) noMore = true
            loading = false
            b.progress.visibility = View.GONE
            b.empty.visibility = if (merged.isEmpty()) View.VISIBLE else View.GONE
            b.count.text = "${Ui.faNumber(merged.size)} نتیجه"
        }
    }

    companion object {
        private const val PAGE = 40
    }
}
