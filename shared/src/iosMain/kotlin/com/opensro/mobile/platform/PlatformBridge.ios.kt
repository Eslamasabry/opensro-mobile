package com.opensro.mobile.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import com.opensro.mobile.input.SroInputBridge
import com.opensro.mobile.input.SroKeys
import com.opensro.mobile.model.AppSettings
import com.opensro.mobile.model.BotScriptMode
import com.opensro.mobile.model.OrientationMode
import com.opensro.mobile.model.ServerPreset
import com.opensro.mobile.model.UrlSanitizer
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSError
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequest
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIApplication
import platform.UIKit.UIColor
import platform.WebKit.WKNavigation
import platform.WebKit.WKNavigationAction
import platform.WebKit.WKNavigationActionPolicy
import platform.WebKit.WKNavigationDelegateProtocol
import platform.WebKit.WKUIDelegateProtocol
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.WebKit.WKWebsiteDataStore
import platform.WebKit.WKWindowFeatures
import platform.darwin.NSObject

class IosSettingsStore : SettingsStore {
    private val defaults = NSUserDefaults.standardUserDefaults

    override fun load(): AppSettings {
        val presetName = defaults.stringForKey(KEY_SERVER_PRESET)
        val preset = ServerPreset.entries.firstOrNull { it.name == presetName } ?: ServerPreset.PLAY

        val orientationName = defaults.stringForKey(KEY_ORIENTATION)
        val orientation = OrientationMode.entries.firstOrNull { it.name == orientationName }
            ?: OrientationMode.LANDSCAPE_LOCK

        val botModeName = defaults.stringForKey(KEY_BOT_SCRIPT_MODE)
        val botMode = BotScriptMode.entries.firstOrNull { it.name == botModeName }
            ?: BotScriptMode.OFF

        val hasOpacity = defaults.objectForKey(KEY_OVERLAY_OPACITY) != null
        val opacity = if (hasOpacity) defaults.floatForKey(KEY_OVERLAY_OPACITY) else 0.72f

        return AppSettings(
            serverPreset = preset,
            customUrl = defaults.stringForKey(KEY_CUSTOM_URL).orEmpty(),
            orientationMode = orientation,
            immersiveMode = defaults.objectForKey(KEY_IMMERSIVE) == null || defaults.boolForKey(KEY_IMMERSIVE),
            keepScreenOn = defaults.objectForKey(KEY_KEEP_SCREEN_ON) == null || defaults.boolForKey(KEY_KEEP_SCREEN_ON),
            keepAliveInBackground = defaults.objectForKey(KEY_KEEP_ALIVE_BACKGROUND) == null || defaults.boolForKey(KEY_KEEP_ALIVE_BACKGROUND),
            botScriptMode = botMode,
            showQuickHotbar = defaults.boolForKey(KEY_SHOW_HOTBAR),
            showSideShortcuts = defaults.boolForKey(KEY_SHOW_SHORTCUTS),
            overlayOpacity = opacity.coerceIn(0.30f, 1.0f),
            backSendsEscape = defaults.objectForKey(KEY_BACK_SENDS_ESCAPE) == null || defaults.boolForKey(KEY_BACK_SENDS_ESCAPE),
        )
    }

    override fun save(settings: AppSettings) {
        defaults.setObject(settings.serverPreset.name, forKey = KEY_SERVER_PRESET)
        defaults.setObject(settings.customUrl, forKey = KEY_CUSTOM_URL)
        defaults.setObject(settings.orientationMode.name, forKey = KEY_ORIENTATION)
        defaults.setBool(settings.immersiveMode, forKey = KEY_IMMERSIVE)
        defaults.setBool(settings.keepScreenOn, forKey = KEY_KEEP_SCREEN_ON)
        defaults.setBool(settings.keepAliveInBackground, forKey = KEY_KEEP_ALIVE_BACKGROUND)
        defaults.setObject(settings.botScriptMode.name, forKey = KEY_BOT_SCRIPT_MODE)
        defaults.setBool(settings.showQuickHotbar, forKey = KEY_SHOW_HOTBAR)
        defaults.setBool(settings.showSideShortcuts, forKey = KEY_SHOW_SHORTCUTS)
        defaults.setFloat(settings.clampedOpacity(), forKey = KEY_OVERLAY_OPACITY)
        defaults.setBool(settings.backSendsEscape, forKey = KEY_BACK_SENDS_ESCAPE)
    }

    private companion object {
        const val KEY_SERVER_PRESET = "opensro_server_preset"
        const val KEY_CUSTOM_URL = "opensro_custom_url"
        const val KEY_ORIENTATION = "opensro_orientation_mode"
        const val KEY_IMMERSIVE = "opensro_immersive_mode"
        const val KEY_KEEP_SCREEN_ON = "opensro_keep_screen_on"
        const val KEY_KEEP_ALIVE_BACKGROUND = "opensro_keep_alive_background"
        const val KEY_BOT_SCRIPT_MODE = "opensro_bot_script_mode"
        const val KEY_SHOW_HOTBAR = "opensro_show_quick_hotbar"
        const val KEY_SHOW_SHORTCUTS = "opensro_show_side_shortcuts"
        const val KEY_OVERLAY_OPACITY = "opensro_overlay_opacity"
        const val KEY_BACK_SENDS_ESCAPE = "opensro_back_sends_escape"
    }
}

class IosBotScriptRepository : BotScriptRepository {
    override fun currentState(mode: BotScriptMode): BotScriptState =
        BotScriptState(
            mode = mode,
            errorMessage = if (mode != BotScriptMode.OFF) "Userscripts require Android" else null,
        )

    override fun ensureScriptReady(
        mode: BotScriptMode,
        forceRefresh: Boolean,
        onComplete: (BotScriptState) -> Unit,
    ) {
        onComplete(currentState(mode))
    }
}

private class IosGameWebViewActions(
    private val webView: WKWebView,
) : GameWebViewActions {
    override fun loadUrl(url: String) {
        val sanitized = UrlSanitizer.sanitize(url) ?: return
        val nsUrl = NSURL.URLWithString(sanitized) ?: return
        webView.loadRequest(NSURLRequest.requestWithURL(nsUrl))
    }

    override fun reload() {
        webView.reload()
    }

    override fun canGoBack(): Boolean = webView.canGoBack

    override fun goBack() {
        if (webView.canGoBack) {
            webView.goBack()
        }
    }

    override fun evaluateJs(
        script: String,
        onResult: ((String?) -> Unit)?,
    ) {
        webView.evaluateJavaScript(script) { value, _ ->
            onResult?.invoke(value?.toString())
        }
    }

    override fun clearCache() {
        val dataStore = WKWebsiteDataStore.defaultDataStore()
        val types = setOf<Any>(
            platform.WebKit.WKWebsiteDataTypeDiskCache,
            platform.WebKit.WKWebsiteDataTypeMemoryCache,
        )
        dataStore.removeDataOfTypes(
            types,
            modifiedSince = platform.Foundation.NSDate.dateWithTimeIntervalSince1970(0.0),
        ) {}
    }
    override fun sendBotHotkey(action: BotHotkeyAction) {
        when (action) {
            BotHotkeyAction.TOGGLE_F8 -> sendKeyTap(SroKeys.BOT_TOGGLE)
            BotHotkeyAction.MINIMIZE_F6 -> sendKeyTap(SroKeys.BOT_MINIMIZE)
            BotHotkeyAction.FOLD_F7 -> sendKeyTap(SroKeys.BOT_FOLD)
            BotHotkeyAction.HIDE_SHIFT_F7 -> {
                evaluateJs(SroInputBridge.keyEventJs(SroKeys.BOT_FOLD, down = true, shift = true))
                evaluateJs(SroInputBridge.keyEventJs(SroKeys.BOT_FOLD, down = false, shift = true))
            }
        }
    }
}

actual fun platformEngineSummary(): String = "iOS WKWebView"

@OptIn(ExperimentalForeignApi::class)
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
    val latestConfiguredUrl by rememberUpdatedState(configuredUrl)
    val latestOnControllerReady by rememberUpdatedState(onControllerReady)
    val latestOnUrlChanged by rememberUpdatedState(onUrlChanged)
    val latestOnLoadingChanged by rememberUpdatedState(onLoadingChanged)
    val latestOnPageError by rememberUpdatedState(onPageError)
    val latestOnRenderProcessCrashed by rememberUpdatedState(onRenderProcessCrashed)

    val delegate = remember {
        object : NSObject(), WKNavigationDelegateProtocol, WKUIDelegateProtocol {
            override fun webView(
                webView: WKWebView,
                decidePolicyForNavigationAction: WKNavigationAction,
                decisionHandler: (WKNavigationActionPolicy) -> Unit,
            ) {
                val nsUrl = decidePolicyForNavigationAction.request.URL
                val target = nsUrl?.absoluteString.orEmpty()
                if (target.isEmpty() || UrlSanitizer.isInAppHost(target, latestConfiguredUrl)) {
                    decisionHandler(WKNavigationActionPolicy.WKNavigationActionPolicyAllow)
                } else {
                    if (nsUrl != null) {
                        UIApplication.sharedApplication.openURL(nsUrl)
                    }
                    decisionHandler(WKNavigationActionPolicy.WKNavigationActionPolicyCancel)
                }
            }

            override fun webView(
                webView: WKWebView,
                didStartProvisionalNavigation: WKNavigation?,
            ) {
                latestOnPageError(null)
                webView.URL?.absoluteString?.let(latestOnUrlChanged)
                latestOnLoadingChanged(true, 15)
            }

            override fun webView(
                webView: WKWebView,
                didFinishNavigation: WKNavigation?,
            ) {
                webView.URL?.absoluteString?.let(latestOnUrlChanged)
                latestOnLoadingChanged(false, 100)
            }

            override fun webView(
                webView: WKWebView,
                didFailProvisionalNavigation: WKNavigation?,
                withError: NSError,
            ) {
                latestOnPageError(withError.localizedDescription)
            }

            override fun webViewWebContentProcessDidTerminate(webView: WKWebView) {
                latestOnRenderProcessCrashed()
            }

            override fun webView(
                webView: WKWebView,
                createWebViewWithConfiguration: WKWebViewConfiguration,
                forNavigationAction: WKNavigationAction,
                windowFeatures: WKWindowFeatures,
            ): WKWebView? {
                val nsUrl = forNavigationAction.request.URL
                val target = nsUrl?.absoluteString.orEmpty()
                if (target.isNotEmpty()) {
                    if (UrlSanitizer.isInAppHost(target, latestConfiguredUrl)) {
                        webView.loadRequest(forNavigationAction.request)
                    } else if (nsUrl != null) {
                        UIApplication.sharedApplication.openURL(nsUrl)
                    }
                }
                return null
            }
        }
    }

    UIKitView(
        modifier = modifier,
        factory = {
            val config = WKWebViewConfiguration().apply {
                allowsInlineMediaPlayback = true
                websiteDataStore = WKWebsiteDataStore.defaultDataStore()
            }
            WKWebView(frame = kotlinx.cinterop.cValue { }, configuration = config).apply {
                opaque = true
                backgroundColor = UIColor(red = 0.063, green = 0.094, blue = 0.125, alpha = 1.0)
                navigationDelegate = delegate
                UIDelegate = delegate
                latestOnControllerReady(IosGameWebViewActions(this))
                val startUrl = UrlSanitizer.sanitize(initialUrl) ?: UrlSanitizer.DEFAULT_PLAY_URL
                NSURL.URLWithString(startUrl)?.let { nsUrl ->
                    loadRequest(NSURLRequest.requestWithURL(nsUrl))
                }
            }
        },
    )
}
