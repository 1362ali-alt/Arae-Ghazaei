package com.araeghazaei.app

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.araeghazaei.app.databinding.ActivityResultsBinding
import com.google.android.material.chip.Chip
import kotlinx.coroutines.launch

/** جستجو بر اساس ماده قانونی: ماده‌های پرتکرار و انتخاب چند ماده */
class ArticlesActivity : AppCompatActivity() {

    private lateinit var b: ActivityResultsBinding
    private val repo by lazy { Repo.get(this) }
    private val selected = mutableListOf<String>()
    private var resultCount = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityResultsBinding.inflate(layoutInflater)
        setContentView(b.root)

        setSupportActionBar(b.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        b.toolbar.title = "جستجو بر اساس ماده قانونی"
        b.toolbar.setNavigationOnClickListener { finish() }

        b.count.visibility = android.view.View.GONE
        b.emptyText.text = "یک یا چند ماده را انتخاب کنید"
        b.empty.visibility = android.view.View.VISIBLE
        b.list.visibility = android.view.View.GONE

        lifecycleScope.launch {
            val arts = repo.topArticles(60)
            b.chipGroup.removeAllViews()
            b.chipGroup.visibility = android.view.View.VISIBLE
            for ((art, cnt) in arts) {
                b.chipGroup.addView(Chip(this@ArticlesActivity).apply {
                    text = "ماده $art (${Ui.faNumber(cnt)})"
                    isCheckable = true
                    setOnCheckedChangeListener { _, checked ->
                        if (checked) selected.add(art.toString())
                        else selected.remove(art.toString())
                        update()
                    }
                })
            }
        }
    }

    private fun update() {
        if (selected.isEmpty()) {
            resultCount = 0
            b.emptyText.text = "یک یا چند ماده را انتخاب کنید"
            b.empty.visibility = android.view.View.VISIBLE
            return
        }
        lifecycleScope.launch {
            resultCount = repo.countFor(null, selected)
            b.emptyText.text = "${Ui.faNumber(resultCount)} رای مرتبط"
            b.empty.visibility = android.view.View.VISIBLE
            b.empty.setOnClickListener {
                if (resultCount > 0) {
                    startActivity(
                        Intent(this@ArticlesActivity, ResultsActivity::class.java)
                            .putExtra("query", "")
                            .putExtra("articles", selected.joinToString(","))
                            .putExtra("title", "مواد: " + selected.joinToString("، "))
                    )
                }
            }
        }
    }
}
