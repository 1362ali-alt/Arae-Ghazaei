package com.araeghazaei.app

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.araeghazaei.app.databinding.ActivityResultsBinding
import kotlinx.coroutines.launch

class FavoritesActivity : AppCompatActivity() {

    private lateinit var b: ActivityResultsBinding
    private val repo by lazy { Repo.get(this) }
    private lateinit var adapter: JudgmentAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityResultsBinding.inflate(layoutInflater)
        setContentView(b.root)

        setSupportActionBar(b.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        b.toolbar.title = "علاقه‌مندی‌ها"
        b.toolbar.setNavigationOnClickListener { finish() }
        b.chipGroup.visibility = View.GONE

        adapter = JudgmentAdapter(
            onClick = {
                startActivity(
                    Intent(this, JudgmentDetailActivity::class.java).putExtra("id", it.id)
                )
            },
            onFavorite = { j ->
                lifecycleScope.launch {
                    repo.toggleFavorite(j.id)
                    load()
                }
            }
        )
        b.list.layoutManager = LinearLayoutManager(this)
        b.list.adapter = adapter
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    private fun load() {
        lifecycleScope.launch {
            val list = repo.favorites()
            adapter.submitList(list)
            b.emptyText.text = "هنوز رای‌ای را ستاره نکرده‌اید.\nدر صفحه هر رای، ستاره را بزنید."
            b.empty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
            b.count.text = "${Ui.faNumber(list.size)} رای"
        }
    }
}
