package com.opensro.mobile.platform

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.opensro.mobile.model.BotScriptMode
import com.opensro.mobile.ui.SroColors

class JvmBotScriptRepository : BotScriptRepository {
    override fun currentState(mode: BotScriptMode): BotScriptState = BotScriptState(mode = mode)

    override fun ensureScriptReady(
        mode: BotScriptMode,
        forceRefresh: Boolean,
        onComplete: (BotScriptState) -> Unit,
    ) {
        onComplete(BotScriptState(mode = mode))
    }
}

actual fun platformEngineSummary(): String = "JVM Desktop Stub"

@Composable
actual fun PlatformGameWebView(
    initialUrl: String,
    configuredUrl: String,
    keepAliveInBackground: Boolean,
    botScriptMode: BotScriptMode,
    onControllerReady: (GameWebViewActions) -> Unit,
    onUrlChanged: (String) -> Unit,
    onLoadingChanged: (Boolean, Int) -> Unit,
    onPageError: (String?) -> Unit,
    onRenderProcessCrashed: () -> Unit,
    modifier: Modifier,
) {
    LaunchedEffect(initialUrl) {
        onControllerReady(
            object : GameWebViewActions {
                override fun loadUrl(url: String) {
                    onUrlChanged(url)
                }

                override fun reload() = Unit

                override fun canGoBack(): Boolean = false

                override fun goBack() = Unit

                override fun evaluateJs(
                    script: String,
                    onResult: ((String?) -> Unit)?,
                ) {
                    onResult?.invoke(null)
                }

                override fun clearCache() = Unit
            },
        )
        onUrlChanged(initialUrl)
        onLoadingChanged(false, 100)
    }

    Box(
        modifier = modifier.background(SroColors.Background),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "OpenSRO WebView Preview ($configuredUrl)",
            color = SroColors.TextMuted,
        )
    }
}
