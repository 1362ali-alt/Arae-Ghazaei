package com.araeghazaei.app

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.textfield.TextInputEditText

class AddJudgmentActivity : AppCompatActivity() {
    private lateinit var etTitle: TextInputEditText
    private lateinit var etCourt: TextInputEditText
    private lateinit var etDate: TextInputEditText
    private lateinit var etLaws: TextInputEditText
    private lateinit var etArticles: TextInputEditText
    private lateinit var etText: TextInputEditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_judgment)
        setTitle(getString(R.string.add_title))
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        etTitle = findViewById(R.id.et_add_title)
        etCourt = findViewById(R.id.et_add_court)
        etDate = findViewById(R.id.et_add_date)
        etLaws = findViewById(R.id.et_add_laws)
        etArticles = findViewById(R.id.et_add_articles)
        etText = findViewById(R.id.et_add_text)

        findViewById<Button>(R.id.btn_add_save).setOnClickListener {
            saveJudgment()
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun saveJudgment() {
        val title = etTitle.text.toString().trim()
        val text = etText.text.toString().trim()
        if (title.isEmpty() || text.isEmpty()) {
            Toast.makeText(this, getString(R.string.add_error), Toast.LENGTH_SHORT).show()
            return
        }
        val court = etCourt.text.toString().trim().takeIf { it.isNotEmpty() }
        val date = etDate.text.toString().trim().takeIf { it.isNotEmpty() }
        val laws = etLaws.text.toString().trim().takeIf { it.isNotEmpty() }
        val articles = etArticles.text.toString().trim().takeIf { it.isNotEmpty() }

        Thread {
            val newId = DatabaseHelper.addJudgment(title, court, date, laws, articles, text)
            runOnUiThread {
                Toast.makeText(this, getString(R.string.add_saved), Toast.LENGTH_SHORT).show()
                // Open the newly added judgment detail
                val i = Intent(this, JudgmentDetailActivity::class.java)
                i.putExtra("id", newId)
                i.putExtra("source", "user")
                startActivity(i)
                finish()
            }
        }.start()
    }
}
