package com.araeghazaei.app

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Repo.get(this)
    }
}
