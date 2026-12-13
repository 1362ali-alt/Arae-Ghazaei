package com.araeghazaei.app

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SearchView
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.araeghazaei.app.databinding.ActivityMainBinding
import com.google.android.material.chip.Chip
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var b: ActivityMainBinding
    private val repo by lazy { Repo.get(this) }
    private lateinit var adapter: JudgmentAdapter

    private var query = ""
    private var category: String? = null
    private var shown = 0
    private var loading = false
    private var noMore = false
    private var searchJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        setSupportActionBar(b.toolbar)
        supportActionBar?.title = ""

        adapter = JudgmentAdapter(
            onClick = { openDetail(it.id) },
            onFavorite = { toggleFav(it) }
        )
        b.list.layoutManager = LinearLayoutManager(this)
        b.list.adapter = adapter
        b.list.addOnScrollListener(object : androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: androidx.recyclerview.widget.RecyclerView, dx: Int, dy: Int) {
                if (dy <= 0) return
                val lm = rv.layoutManager as LinearLayoutManager
                if (lm.findLastVisibleItemPosition() >= adapter.itemCount - 4) loadMore()
            }
        })

        b.searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(q: String?): Boolean {
                query = q.orEmpty().trim()
                b.searchView.clearFocus()
                runSearch()
                return true
            }

            override fun onQueryTextChange(q: String?): Boolean {
                query = q.orEmpty().trim()
                scheduleSearch()
                return true
            }
        })
        b.searchView.queryHint = "جستجو در متن، موضوع، شماره پرونده، ماده قانونی…"

        b.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_favorites -> {
                    startActivity(Intent(this, FavoritesActivity::class.java)); true
                }
                R.id.action_categories -> {
                    startActivity(Intent(this, CategoriesActivity::class.java)); true
                }
                R.id.action_articles -> {
                    startActivity(Intent(this, ArticlesActivity::class.java)); true
                }
                R.id.action_about -> {
                    startActivity(Intent(this, AboutActivity::class.java)); true
                }
                else -> false
            }
        }

        setupChips()
        lifecycleScope.launch {
            val total = repo.total()
            b.stats.text = "${Ui.faNumber(total)} رای قضایی · جستجو در کل متن"
            runSearch()
        }
    }

    private fun setupChips() {
        val list = listOf(null) + Categories.all
        for (c in list) {
            val chip = Chip(this).apply {
                text = c ?: "همه"
                isCheckable = true
                isChecked = c == null
                chipIcon = null
                setOnClickListener {
                    category = c
                    runSearch()
                }
            }
            b.chipGroup.addView(chip)
        }
    }

    private fun scheduleSearch() {
        searchJob?.cancel()
        searchJob = lifecycleScope.launch {
            delay(220)
            runSearch()
        }
    }

    private fun runSearch() {
        shown = 0
        noMore = false
        adapter.submitList(emptyList())
        b.empty.visibility = View.GONE
        b.progress.visibility = View.VISIBLE
        loadPage()
    }

    private fun loadMore() {
        if (loading || noMore) return
        loadPage()
    }

    private fun loadPage() {
        if (loading || noMore) return
        loading = true
        b.progress.visibility = View.VISIBLE
        lifecycleScope.launch {
            val page = repo.search(
                query = if (query.length < 2) "" else query,
                category = category,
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
            b.empty.visibility = if (adapter.itemCount == 0) View.VISIBLE else View.GONE
            b.resultCount.text = when {
                adapter.itemCount == 0 -> ""
                noMore -> "${Ui.faNumber(adapter.itemCount)} نتیجه"
                else -> "${Ui.faNumber(adapter.itemCount)}+ نتیجه"
            }
        }
    }

    private fun openDetail(id: Int) {
        startActivity(Intent(this, JudgmentDetailActivity::class.java).putExtra("id", id))
    }

    private fun toggleFav(j: Judgment) {
        lifecycleScope.launch {
            repo.toggleFavorite(j.id)
            val list = adapter.currentList.map { if (it.id == j.id) it.copy(isFavorite = !it.isFavorite) else it }
            adapter.submitList(list)
        }
    }

    companion object {
        private const val PAGE = 40
    }
}
