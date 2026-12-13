package com.araeghazaei.app

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class BrowseCategoryJudgmentsActivity : AppCompatActivity() {
    private lateinit var rvSubcats: RecyclerView
    private lateinit var rvJudgments: RecyclerView
    private lateinit var tvEmpty: TextView
    private lateinit var btnBack: Button
    private var categoryId = 0
    private var categoryName = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_browse_category_judgments)
        setSupportActionBar(findViewById(R.id.toolbar))
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        categoryId = intent.getIntExtra("category_id", 0)
        categoryName = intent.getStringExtra("category_name") ?: "دسته‌بندی"
        setTitle(categoryName)

        rvSubcats = findViewById(R.id.rv_subcats)
        rvJudgments = findViewById(R.id.rv_judgments)
        tvEmpty = findViewById(R.id.tv_empty)
        btnBack = findViewById(R.id.btn_back)

        rvSubcats.layoutManager = LinearLayoutManager(this)
        rvJudgments.layoutManager = LinearLayoutManager(this)

        btnBack.setOnClickListener { finish() }

        loadData()
    }

    private fun loadData() {
        // Load sub-categories
        val subcats = DatabaseHelper.getSubCategories(categoryId)
        if (subcats.isNotEmpty()) {
            rvSubcats.visibility = View.VISIBLE
            rvSubcats.adapter = SubcatAdapter(subcats) { subcat ->
                openSubcategory(subcat)
            }
        } else {
            rvSubcats.visibility = View.GONE
        }

        // Load judgments under this category
        val judgments = DatabaseHelper.getJudgmentsByCategory(categoryId, 50, 0)
        if (judgments.isEmpty() && subcats.isEmpty()) {
            tvEmpty.visibility = View.VISIBLE
            rvJudgments.visibility = View.GONE
        } else {
            tvEmpty.visibility = View.GONE
            rvJudgments.visibility = View.VISIBLE
            rvJudgments.adapter = JudgmentAdapter(judgments) { id, source ->
                openDetail(id, source)
            }
        }
    }

    private fun openSubcategory(subcat: DatabaseHelper.CategoryInfo) {
        val intent = Intent(this, BrowseCategoryJudgmentsActivity::class.java)
        intent.putExtra("category_id", subcat.id)
        intent.putExtra("category_name", subcat.name)
        intent.putExtra("category_level", subcat.level)
        startActivity(intent)
    }

    private fun openDetail(id: Long, source: String) {
        val intent = Intent(this, JudgmentDetailActivity::class.java)
        intent.putExtra("id", id)
        intent.putExtra("source", source)
        startActivity(intent)
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    // ---------- Subcat Adapter ----------
    inner class SubcatAdapter(
        private val items: List<DatabaseHelper.CategoryInfo>,
        private val onClick: (DatabaseHelper.CategoryInfo) -> Unit
    ) : RecyclerView.Adapter<SubcatAdapter.ViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_category, parent, false)
            return ViewHolder(v)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.bind(items[position])
        }

        override fun getItemCount() = items.size

        inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val tvName: TextView = itemView.findViewById(R.id.tv_category_name)
            private val tvCount: TextView = itemView.findViewById(R.id.tv_category_count)
            private val tvDesc: TextView = itemView.findViewById(R.id.tv_category_desc)

            fun bind(category: DatabaseHelper.CategoryInfo) {
                tvName.text = category.name
                tvCount.text = if (category.judgmentCount > 0) "${category.judgmentCount} رای" else "بدون رای"
                tvDesc.text = category.description ?: ""
                tvDesc.visibility = if (category.description?.isNotEmpty() == true) View.VISIBLE else View.GONE
                itemView.setOnClickListener { onClick(category) }
            }
        }
    }

    // ---------- Judgment Adapter ----------
    inner class JudgmentAdapter(
        private val items: List<Judgment>,
        private val onClick: (Long, String) -> Unit
    ) : RecyclerView.Adapter<JudgmentAdapter.ViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_judgment, parent, false)
            return ViewHolder(v)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.bind(items[position])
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
                tvSubject.text = j.subject?.takeIf { it.isNotBlank() } ?: ""
                tvSubject.visibility = if (j.subject?.isNotBlank() == true) View.VISIBLE else View.GONE
                tvCourt.text = j.court?.takeIf { it.isNotBlank() } ?: ""
                tvCourt.visibility = if (j.court?.isNotBlank() == true) View.VISIBLE else View.GONE
                tvDate.text = j.date?.takeIf { it.isNotBlank() } ?: ""
                tvDate.visibility = if (j.date?.isNotBlank() == true) View.VISIBLE else View.GONE
                val articles = j.articles?.takeIf { it.isNotBlank() } ?: j.articleNos?.takeIf { it.isNotBlank() }
                tvArticles.text = if (articles != null) "مواد: $articles" else ""
                tvArticles.visibility = if (articles != null) View.VISIBLE else View.GONE
                itemView.setOnClickListener { onClick(j.id, j.source) }
            }
        }
    }
}
