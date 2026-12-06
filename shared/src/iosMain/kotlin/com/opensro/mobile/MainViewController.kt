package com.opensro.mobile

import androidx.compose.ui.window.ComposeUIViewController
import com.opensro.mobile.platform.IosBotScriptRepository
import com.opensro.mobile.platform.IosSettingsStore
import com.opensro.mobile.ui.OpenSroApp
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController =
    ComposeUIViewController {
        val store = IosSettingsStore()
        val botRepository = IosBotScriptRepository()
        OpenSroApp(
            settingsStore = store,
            botScriptRepository = botRepository,
            onApplyWindowSettings = { settings ->
                UIApplication.sharedApplication.idleTimerDisabled = settings.keepScreenOn
            },
        )
    }
