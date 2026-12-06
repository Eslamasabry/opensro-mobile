package com.opensro.mobile

import android.app.Application
import com.opensro.mobile.platform.AndroidPlatformContext

class OpenSroApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        AndroidPlatformContext.init(this)
    }
}
