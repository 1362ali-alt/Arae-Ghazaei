package com.araeghazaei.app

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.araeghazaei.app.databinding.ActivityCategoriesBinding
import com.araeghazaei.app.databinding.ItemCategoryBinding
import kotlinx.coroutines.launch

class CategoriesActivity : AppCompatActivity() {

    private lateinit var b: ActivityCategoriesBinding
    private val repo by lazy { Repo.get(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityCategoriesBinding.inflate(layoutInflater)
        setContentView(b.root)

        setSupportActionBar(b.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        b.toolbar.setNavigationOnClickListener { finish() }

        b.list.layoutManager = LinearLayoutManager(this)
        lifecycleScope.launch {
            val stats = repo.categoryStats()
            b.list.adapter = CategoryAdapter(stats) { stat ->
                startActivity(
                    Intent(this@CategoriesActivity, ResultsActivity::class.java)
                        .putExtra("query", "")
                        .putExtra("category", stat.name)
                        .putExtra("title", stat.name)
                )
            }
        }
    }

    private class CategoryAdapter(
        private val items: List<CategoryStat>,
        private val onClick: (CategoryStat) -> Unit
    ) : RecyclerView.Adapter<CategoryAdapter.VH>() {

        inner class VH(val b: ItemCategoryBinding) : RecyclerView.ViewHolder(b.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(ItemCategoryBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun getItemCount() = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val s = items[position]
            with(holder.b) {
                categoryIcon.text = Categories.iconOf(s.name)
                categoryIcon.background.setTint(s.color)
                name.text = s.name
                count.text = "${Ui.faNumber(s.count)} رای"
                root.setOnClickListener { onClick(s) }
            }
        }
    }
}
