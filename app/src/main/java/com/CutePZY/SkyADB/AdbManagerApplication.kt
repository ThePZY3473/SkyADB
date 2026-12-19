package com.CutePZY.SkyADB

import android.app.Application
import com.CutePZY.SkyADB.adb.AdbIdentityManager
import timber.log.Timber

class AdbManagerApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        AppServices.initialize(this)
        AdbIdentityManager.initialize(this)

        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }
    }
}
