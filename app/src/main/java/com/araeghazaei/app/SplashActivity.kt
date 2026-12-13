package com.araeghazaei.app

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.araeghazaei.app.databinding.ActivitySplashBinding
import kotlinx.coroutines.launch

class SplashActivity : AppCompatActivity() {

    private lateinit var b: ActivitySplashBinding
    private val repo by lazy { Repo.get(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(b.root)

        if (repo.isReady()) {
            go()
            return
        }

        lifecycleScope.launch {
            try {
                repo.prepare { msg ->
                    runOnUiThread { b.status.text = msg }
                }
                b.status.text = "پایگاه داده آماده است"
                go()
            } catch (e: Exception) {
                b.status.text = "خطا در آماده‌سازی: ${e.message}"
                b.retry.visibility = android.view.View.VISIBLE
                b.retry.setOnClickListener { recreate() }
            }
        }
    }

    private fun go() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
