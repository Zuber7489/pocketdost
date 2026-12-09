package com.pocketdost.kiki

import android.app.Application
import app.rive.runtime.kotlin.core.Rive

class PocketDostApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Rive.init(this)
    }
}
