package com.araeghazaei.app

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class SplashActivity : AppCompatActivity() {
    private lateinit var progressBar: ProgressBar
    private lateinit var statusText: TextView
    private var initCompleted = false
    private var initError: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        progressBar = findViewById(R.id.splash_progress)
        statusText = findViewById(R.id.splash_status)

        // Initialize database with error handling
        Thread {
            try {
                statusText.post { statusText.text = "در حال بارگذاری دیتابیس..." }
                DatabaseHelper.init(this@SplashActivity)
                initCompleted = true
            } catch (e: Exception) {
                initError = e.message ?: "خطای ناشناخته"
                initCompleted = true
            }

            Handler(Looper.getMainLooper()).post {
                if (initCompleted) {
                    if (initError != null) {
                        statusText.text = "خطا: $initError"
                    }
                    // Go to main immediately — DB is fully initialized
                    val intent = Intent(this@SplashActivity, MainActivity::class.java)
                    startActivity(intent)
                    finish()
                }
            }
        }.start()
    }
}
