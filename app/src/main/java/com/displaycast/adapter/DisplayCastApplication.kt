package com.displaycast.adapter

import android.app.Application
import com.displaycast.adapter.di.AppContainer

class DisplayCastApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
