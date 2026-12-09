package com.araeghazaei.app

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        DatabaseHelper.init(this)
    }

    override fun onTerminate() {
        super.onTerminate()
        DatabaseHelper.close()
    }
}
