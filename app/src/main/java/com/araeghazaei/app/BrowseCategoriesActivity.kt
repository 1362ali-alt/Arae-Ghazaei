package com.araeghazaei.app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class BrowseCategoriesActivity : AppCompatActivity() {
    private lateinit var rvCategories: RecyclerView
    private lateinit var tvEmpty: TextView
    private lateinit var btnBack: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_browse_categories)
        setSupportActionBar(findViewById(R.id.toolbar))
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        setTitle("دش Browse — شاخه‌های حقوقی")

        rvCategories = findViewById(R.id.rv_categories)
        tvEmpty = findViewById(R.id.tv_empty)
        btnBack = findViewById(R.id.btn_back)

        rvCategories.layoutManager = LinearLayoutManager(this)

        btnBack.setOnClickListener { finish() }

        loadCategories()
    }

    private fun loadCategories() {
        val categories = DatabaseHelper.getTopLevelCategories()
        if (categories.isEmpty()) {
            rvCategories.visibility = View.GONE
            tvEmpty.visibility = View.VISIBLE
            return
        }
        rvCategories.adapter = CategoryAdapter(categories) { category ->
            openCategory(category)
        }
    }

    private fun openCategory(category: DatabaseHelper.CategoryInfo) {
        val intent = Intent(this, BrowseCategoryJudgmentsActivity::class.java)
        intent.putExtra("category_id", category.id)
        intent.putExtra("category_name", category.name)
        intent.putExtra("category_level", category.level)
        startActivity(intent)
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    // ---------- Adapter ----------
    inner class CategoryAdapter(
        private val items: List<DatabaseHelper.CategoryInfo>,
        private val onClick: (DatabaseHelper.CategoryInfo) -> Unit
    ) : RecyclerView.Adapter<CategoryAdapter.ViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = android.view.LayoutInflater.from(parent.context)
                .inflate(R.layout.item_category, parent, false)
            return ViewHolder(v)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.bind(items[position])
        }

        override fun getItemCount() = items.size

        inner class ViewHolder(itemView: android.view.View) : RecyclerView.ViewHolder(itemView) {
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
}
