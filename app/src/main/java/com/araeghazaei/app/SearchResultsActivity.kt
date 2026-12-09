package com.araeghazaei.app

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.textfield.TextInputEditText

class SearchResultsActivity : AppCompatActivity() {
    private lateinit var etQuery: TextInputEditText
    private lateinit var rgScope: RadioGroup
    private lateinit var rvResults: RecyclerView
    private lateinit var tvEmpty: TextView
    private var adapter: JudgmentAdapter? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_search_results)

        val title = intent.getStringExtra("title") ?: getString(R.string.results_found)
        setTitle(title)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        etQuery = findViewById(R.id.et_query)
        rgScope = findViewById(R.id.rg_scope)
        rvResults = findViewById(R.id.rv_results)
        tvEmpty = findViewById(R.id.tv_empty)

        // Prefill query if passed
        val prefill = intent.getStringExtra("query")
        if (prefill != null) etQuery.setText(prefill)

        rvResults.layoutManager = LinearLayoutManager(this)
        adapter = JudgmentAdapter(this) { id, source ->
            openDetail(id, source)
        }
        rvResults.adapter = adapter

        findViewById<Button>(R.id.btn_find).setOnClickListener {
            val q = etQuery.text.toString().trim()
            if (q.isEmpty()) {
                etQuery.error = getString(R.string.add_error)
                return@setOnClickListener
            }
            val scope = when (rgScope.checkedRadioButtonId) {
                R.id.rb_subject -> "subject"
                R.id.rb_article -> "article"
                R.id.rb_law -> "law"
                R.id.rb_text -> "text"
                else -> "all"
            }
            performSearch(q, scope)
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun performSearch(query: String, scope: String) {
        findViewById<View>(R.id.btn_find).isEnabled = false
        tvEmpty.visibility = View.GONE
        rvResults.visibility = View.GONE

        Thread {
            val results = DatabaseHelper.search(query, scope)
            runOnUiThread {
                findViewById<View>(R.id.btn_find).isEnabled = true
                adapter?.submit(results)
                rvResults.visibility = if (results.isEmpty()) View.GONE else View.VISIBLE
                tvEmpty.visibility = if (results.isEmpty()) View.VISIBLE else View.GONE
            }
        }.start()
    }

    private fun openDetail(id: Long, source: String) {
        val i = Intent(this, JudgmentDetailActivity::class.java)
        i.putExtra("id", id)
        i.putExtra("source", source)
        startActivity(i)
    }

    // ---------- Adapter ----------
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
                tvTitle.text = j.title
                tvSubject.text = j.subject?.ifEmpty { "—" } ?: "—"
                tvCourt.text = j.court?.ifEmpty { "—" } ?: "—"
                tvDate.text = j.date?.ifEmpty { "—" } ?: "—"
                tvArticles.text = "مواد: ${j.articles?.ifEmpty { "—" } ?: "—"}"
                itemView.setOnClickListener { onClick(j.id, j.source) }
            }
        }
    }
}
