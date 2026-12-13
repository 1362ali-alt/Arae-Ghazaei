package com.araeghazaei.app

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.preference.PreferenceManager
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.textfield.TextInputEditText

class SearchResultsActivity : AppCompatActivity() {
    private lateinit var etQuery: TextInputEditText
    private lateinit var chipGroup: ChipGroup
    private lateinit var rvResults: RecyclerView
    private lateinit var tvEmpty: TextView
    private lateinit var tvCount: TextView
    private lateinit var pbLoading: ProgressBar
    private lateinit var btnLoadMore: Button
    private lateinit var prefs: SharedPreferences
    private var adapter: JudgmentAdapter? = null
    private var currentQuery = ""
    private var currentScope = "all"
    private var currentOffset = 0
    private val PAGE_SIZE = 50
    private var hasMoreResults = true
    private var isLoading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_search_results)

        val title = intent.getStringExtra("title") ?: getString(R.string.results_found)
        setTitle(title)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        etQuery = findViewById(R.id.et_query)
        chipGroup = findViewById(R.id.chip_scope)
        rvResults = findViewById(R.id.rv_results)
        tvEmpty = findViewById(R.id.tv_empty)
        tvCount = findViewById(R.id.tv_count)
        pbLoading = findViewById(R.id.pb_loading)
        btnLoadMore = findViewById(R.id.btn_load_more)

        val prefill = intent.getStringExtra("query")
        if (prefill != null) etQuery.setText(prefill)

        // 4.4: Set chip based on intent scope
        currentScope = intent.getStringExtra("scope") ?: "all"
        setChipChecked(currentScope)

        prefs = PreferenceManager.getDefaultSharedPreferences(this)

        rvResults.layoutManager = LinearLayoutManager(this)
        adapter = JudgmentAdapter(this) { id, source ->
            openDetail(id, source)
        }
        rvResults.adapter = adapter

        // 4.2: Keyboard search button
        etQuery.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_SEARCH) {
                findViewById<Button>(R.id.btn_find).performClick()
                true
            } else false
        }

        chipGroup.setOnCheckedChangeListener { _, checkedId ->
            currentScope = when (checkedId) {
                R.id.chip_subject -> "subject"
                R.id.chip_article -> "article"
                R.id.chip_law -> "law"
                R.id.chip_text -> "text"
                else -> "all"
            }
        }

        // Auto-run search if query was prefilled from main screen
        val prefillQuery = intent.getStringExtra("query")
        if (prefillQuery != null && prefillQuery.isNotEmpty()) {
            currentQuery = prefillQuery
            currentOffset = 0
            hasMoreResults = true
            performSearch(prefillQuery, currentScope, reset = true)
        }

        btnLoadMore.setOnClickListener {
            loadMoreResults()
        }

        rvResults.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                super.onScrolled(recyclerView, dx, dy)
                if (isLoading || !hasMoreResults) return
                val layoutManager = recyclerView.layoutManager as? LinearLayoutManager ?: return
                val visibleItemCount = layoutManager.childCount
                val totalItemCount = layoutManager.itemCount
                val pastVisibleItems = layoutManager.findFirstVisibleItemPosition()
                if (pastVisibleItems != RecyclerView.NO_POSITION &&
                    pastVisibleItems + visibleItemCount >= totalItemCount - 5
                ) {
                    loadMoreResults()
                }
            }
        })

        findViewById<Button>(R.id.btn_find).setOnClickListener {
            val q = etQuery.text.toString().trim()
            if (q.isEmpty()) {
                etQuery.error = getString(R.string.add_error)
                return@setOnClickListener
            }
            currentQuery = q
            currentOffset = 0
            hasMoreResults = true
            performSearch(q, currentScope, reset = true)
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.search_options_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_all -> { currentScope = "all"; setChipChecked("all"); true }
            R.id.action_subject -> { currentScope = "subject"; setChipChecked("subject"); true }
            R.id.action_article -> { currentScope = "article"; setChipChecked("article"); true }
            R.id.action_law -> { currentScope = "law"; setChipChecked("law"); true }
            R.id.action_text -> { currentScope = "text"; setChipChecked("text"); true }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun setChipChecked(scope: String) {
        val chipId = when (scope) {
            "subject" -> R.id.chip_subject
            "article" -> R.id.chip_article
            "law" -> R.id.chip_law
            "text" -> R.id.chip_text
            else -> R.id.chip_all
        }
        chipGroup.check(chipId)
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun performSearch(query: String, scope: String, reset: Boolean) {
        if (isLoading) return
        if (reset) {
            adapter?.submit(emptyList())
            tvEmpty.visibility = View.GONE
            rvResults.visibility = View.GONE
            btnLoadMore.visibility = View.GONE
            tvCount.text = ""
        }
        isLoading = true
        pbLoading.visibility = View.VISIBLE
        findViewById<View>(R.id.btn_find).isEnabled = false

        Thread {
            try {
                val results = DatabaseHelper.search(query, scope, PAGE_SIZE, currentOffset)
                val totalCount = DatabaseHelper.searchCount(query, scope)
                runOnUiThread {
                    isLoading = false
                    pbLoading.visibility = View.GONE
                    findViewById<View>(R.id.btn_find).isEnabled = true
                    if (reset) {
                        adapter?.submit(results)
                    } else {
                        adapter?.addAll(results)
                    }
                    currentOffset += results.size
                    hasMoreResults = results.size >= PAGE_SIZE
                    btnLoadMore.visibility = if (hasMoreResults) View.VISIBLE else View.GONE
                    rvResults.visibility = if (results.isEmpty()) View.GONE else View.VISIBLE
                    tvEmpty.visibility = if (results.isEmpty() && reset) View.VISIBLE else View.GONE
                    tvCount.text = if (results.isEmpty()) "" else getString(R.string.results_found_count, totalCount)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    isLoading = false
                    pbLoading.visibility = View.GONE
                    findViewById<View>(R.id.btn_find).isEnabled = true
                    tvCount.text = "خطا در جستجو: ${e.message}"
                }
            }
        }.start()
    }

    private fun loadMoreResults() {
        if (isLoading || !hasMoreResults) return
        btnLoadMore.isEnabled = false

        Thread {
            try {
                val results = DatabaseHelper.search(currentQuery, currentScope, PAGE_SIZE, currentOffset)
                runOnUiThread {
                    if (results.isNotEmpty()) {
                        adapter?.addAll(results)
                        currentOffset += results.size
                        hasMoreResults = results.size >= PAGE_SIZE
                        btnLoadMore.visibility = if (hasMoreResults) View.VISIBLE else View.GONE
                        val totalCount = DatabaseHelper.searchCount(currentQuery, currentScope)
                        tvCount.text = getString(R.string.results_found_count, totalCount)
                    } else {
                        btnLoadMore.visibility = View.GONE
                        hasMoreResults = false
                    }
                    btnLoadMore.isEnabled = true
                }
            } catch (e: Exception) {
                runOnUiThread {
                    btnLoadMore.isEnabled = true
                    tvCount.text = "خطا در بارگذاری بیشتر: ${e.message}"
                }
            }
        }.start()
    }

    private fun openDetail(id: Long, source: String) {
        val i = Intent(this, JudgmentDetailActivity::class.java)
        i.putExtra("id", id)
        i.putExtra("source", source)
        startActivity(i)
    }

    inner class JudgmentAdapter(
        private val ctx: SearchResultsActivity,
        private val onClick: (Long, String) -> Unit
    ) : RecyclerView.Adapter<JudgmentAdapter.ViewHolder>() {

        private val items = mutableListOf<Judgment>()

        fun submit(list: List<Judgment>) {
            items.clear()
            items.addAll(list)
            notifyDataSetChanged()
        }

        fun addAll(list: List<Judgment>) {
            val start = items.size
            items.addAll(list)
            notifyItemRangeInserted(start, list.size)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = LayoutInflater.from(ctx).inflate(R.layout.item_judgment, parent, false)
            return ViewHolder(v)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val j = items[position]
            holder.bind(j)
        }

        override fun getItemCount() = items.size

        inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val tvTitle: TextView = itemView.findViewById(R.id.tv_item_title)
            private val tvSubject: TextView = itemView.findViewById(R.id.tv_item_subject)
            private val tvCourt: TextView = itemView.findViewById(R.id.tv_item_court)
            private val tvDate: TextView = itemView.findViewById(R.id.tv_item_date)
            private val tvArticles: TextView = itemView.findViewById(R.id.tv_item_articles)

            fun bind(j: Judgment) {
                val size = MainActivity.getFontSizeMultiplier(prefs)
                tvTitle.text = j.title
                tvTitle.textSize = size * 1.1f
                // 4.7: Hide empty fields instead of showing "—"
                tvSubject.text = j.subject?.takeIf { it.isNotBlank() } ?: ""
                tvSubject.visibility = if (j.subject?.isNotBlank() == true) View.VISIBLE else View.GONE
                tvCourt.text = j.court?.takeIf { it.isNotBlank() } ?: ""
                tvCourt.visibility = if (j.court?.isNotBlank() == true) View.VISIBLE else View.GONE
                tvDate.text = j.date?.takeIf { it.isNotBlank() } ?: ""
                tvDate.visibility = if (j.date?.isNotBlank() == true) View.VISIBLE else View.GONE
                val articles = j.articles?.takeIf { it.isNotBlank() } ?: j.articleNos?.takeIf { it.isNotBlank() }
                tvArticles.text = if (articles != null) "مواد: $articles" else ""
                tvArticles.textSize = size * 0.9f
                tvArticles.visibility = if (articles != null) View.VISIBLE else View.GONE
                itemView.setOnClickListener { onClick(j.id, j.source) }
            }
        }
    }
}
