package com.mapscoms.app

import android.app.Application
import com.mapscoms.app.diagnostic.CrashLogManager
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class MapsComsApp : Application() {
    override fun onCreate() {
        CrashLogManager.install(this)
        super.onCreate()
    }
}
