package com.opensro.mobile.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.opensro.mobile.input.SroInputBridge
import com.opensro.mobile.input.SroKey
import com.opensro.mobile.model.AppSettings
import com.opensro.mobile.model.BotScriptMode

enum class BotHotkeyAction {
    TOGGLE_F8,
    MINIMIZE_F6,
    FOLD_F7,
    HIDE_SHIFT_F7,
}

data class BotScriptState(
    val mode: BotScriptMode,
    val cachedVersion: String? = null,
    val isDownloading: Boolean = false,
    val errorMessage: String? = null,
)

interface BotScriptRepository {
    fun currentState(mode: BotScriptMode): BotScriptState

    fun ensureScriptReady(
        mode: BotScriptMode,
        forceRefresh: Boolean = false,
        onComplete: (BotScriptState) -> Unit,
    )
}

interface GameWebViewActions {
    fun loadUrl(url: String)

    fun reload()

    fun canGoBack(): Boolean

    fun goBack()

    fun evaluateJs(
        script: String,
        onResult: ((String?) -> Unit)? = null,
    )

    fun clearCache()

    fun sendKeyTap(key: SroKey) {
        evaluateJs(SroInputBridge.tapKeyJs(key))
    }

    fun sendKeyState(
        key: SroKey,
        down: Boolean,
    ) {
        evaluateJs(SroInputBridge.keyEventJs(key, down))
    }

    fun sendZoom(deltaY: Int) {
        evaluateJs(SroInputBridge.zoomWheelJs(deltaY))
    }

    fun sendBotHotkey(action: BotHotkeyAction) = Unit
}

interface SettingsStore {
    fun load(): AppSettings

    fun save(settings: AppSettings)
}

expect fun platformEngineSummary(): String

@Composable
expect fun PlatformGameWebView(
    initialUrl: String,
    configuredUrl: String,
    keepAliveInBackground: Boolean,
    botScriptMode: BotScriptMode,
    onControllerReady: (GameWebViewActions) -> Unit,
    onUrlChanged: (String) -> Unit,
    onLoadingChanged: (Boolean, Int) -> Unit,
    onPageError: (String?) -> Unit,
    onRenderProcessCrashed: () -> Unit,
    modifier: Modifier = Modifier,
)
