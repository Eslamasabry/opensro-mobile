package com.opensro.mobile

import android.app.Application
import com.opensro.mobile.session.SessionController

class OpenSroApplication : Application() {
    lateinit var sessionController: SessionController
        private set

    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        sessionController = SessionController(this)
    }
}
