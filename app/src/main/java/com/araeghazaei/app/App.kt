package com.araeghazaei.app

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        // Initialize database on background thread to avoid blocking main thread
        // (decompresses the bundled gzipped database from assets)
        Thread {
            try {
                DatabaseHelper.init(this)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }.start()
    }

    override fun onTerminate() {
        super.onTerminate()
        DatabaseHelper.close()
    }
}
