package com.opensro.mobile.platform

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.opensro.mobile.input.SroInputBridge
import com.opensro.mobile.model.AppSettings
import com.opensro.mobile.model.BotScriptMode
import com.opensro.mobile.model.OrientationMode
import com.opensro.mobile.model.ServerPreset
import com.opensro.mobile.model.UrlSanitizer
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object AndroidPlatformContext {
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun getOrNull(): Context? = appContext
}

class AndroidSettingsStore(context: Context) : SettingsStore {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    override fun load(): AppSettings {
        val presetName = prefs.getString(KEY_SERVER_PRESET, ServerPreset.PLAY.name)
        val preset = ServerPreset.entries.firstOrNull { it.name == presetName } ?: ServerPreset.PLAY

        val orientationName = prefs.getString(KEY_ORIENTATION, OrientationMode.LANDSCAPE_LOCK.name)
        val orientation = OrientationMode.entries.firstOrNull { it.name == orientationName }
            ?: OrientationMode.LANDSCAPE_LOCK

        val botModeName = prefs.getString(KEY_BOT_SCRIPT_MODE, BotScriptMode.NIX.name)
        val botMode = BotScriptMode.entries.firstOrNull { it.name == botModeName }
            ?: BotScriptMode.NIX

        return AppSettings(
            serverPreset = preset,
            customUrl = prefs.getString(KEY_CUSTOM_URL, "").orEmpty(),
            orientationMode = orientation,
            immersiveMode = prefs.getBoolean(KEY_IMMERSIVE, true),
            keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true),
            keepAliveInBackground = prefs.getBoolean(KEY_KEEP_ALIVE_BACKGROUND, true),
            botScriptMode = botMode,
            showQuickHotbar = prefs.getBoolean(KEY_SHOW_HOTBAR, false),
            showSideShortcuts = prefs.getBoolean(KEY_SHOW_SHORTCUTS, false),
            overlayOpacity = prefs.getFloat(KEY_OVERLAY_OPACITY, 0.72f).coerceIn(0.30f, 1.0f),
            backSendsEscape = prefs.getBoolean(KEY_BACK_SENDS_ESCAPE, true),
        )
    }

    override fun save(settings: AppSettings) {
        prefs.edit()
            .putString(KEY_SERVER_PRESET, settings.serverPreset.name)
            .putString(KEY_CUSTOM_URL, settings.customUrl)
            .putString(KEY_ORIENTATION, settings.orientationMode.name)
            .putBoolean(KEY_IMMERSIVE, settings.immersiveMode)
            .putBoolean(KEY_KEEP_SCREEN_ON, settings.keepScreenOn)
            .putBoolean(KEY_KEEP_ALIVE_BACKGROUND, settings.keepAliveInBackground)
            .putString(KEY_BOT_SCRIPT_MODE, settings.botScriptMode.name)
            .putBoolean(KEY_SHOW_HOTBAR, settings.showQuickHotbar)
            .putBoolean(KEY_SHOW_SHORTCUTS, settings.showSideShortcuts)
            .putFloat(KEY_OVERLAY_OPACITY, settings.clampedOpacity())
            .putBoolean(KEY_BACK_SENDS_ESCAPE, settings.backSendsEscape)
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "opensro_prefs"
        const val KEY_SERVER_PRESET = "server_preset"
        const val KEY_CUSTOM_URL = "custom_url"
        const val KEY_ORIENTATION = "orientation_mode"
        const val KEY_IMMERSIVE = "immersive_mode"
        const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        const val KEY_KEEP_ALIVE_BACKGROUND = "keep_alive_background"
        const val KEY_BOT_SCRIPT_MODE = "bot_script_mode"
        const val KEY_SHOW_HOTBAR = "show_quick_hotbar"
        const val KEY_SHOW_SHORTCUTS = "show_side_shortcuts"
        const val KEY_OVERLAY_OPACITY = "overlay_opacity"
        const val KEY_BACK_SENDS_ESCAPE = "back_sends_escape"
    }
}

class AndroidBotScriptRepository(context: Context) : BotScriptRepository {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    override fun currentState(mode: BotScriptMode): BotScriptState {
        if (mode == BotScriptMode.OFF) {
            return BotScriptState(mode = BotScriptMode.OFF)
        }
        if (mode == BotScriptMode.NIX) {
            val bundledVersion = readBundledAssetVersion()
            if (bundledVersion != null) {
                return BotScriptState(
                    mode = mode,
                    cachedVersion = bundledVersion,
                )
            }
        }
        val file = scriptFile(appContext, mode)
        val version = file?.let(::readUserscriptVersion)
        return BotScriptState(
            mode = mode,
            cachedVersion = version,
        )
    }

    override fun ensureScriptReady(
        mode: BotScriptMode,
        forceRefresh: Boolean,
        onComplete: (BotScriptState) -> Unit,
    ) {
        if (mode == BotScriptMode.OFF) {
            mainHandler.post { onComplete(BotScriptState(mode = BotScriptMode.OFF)) }
            return
        }

        val existing = currentState(mode)
        if (mode == BotScriptMode.NIX && existing.cachedVersion != null) {
            mainHandler.post { onComplete(existing) }
            return
        }
        if (!forceRefresh && existing.cachedVersion != null) {
            mainHandler.post { onComplete(existing) }
            return
        }

        executor.execute {
            val result = downloadScript(mode)
            mainHandler.post { onComplete(result) }
        }
    }

    private fun downloadScript(mode: BotScriptMode): BotScriptState {
        val dest = scriptFile(appContext, mode)
            ?: return BotScriptState(mode = mode, errorMessage = "Invalid cache path")

        return runCatching {
            val conn = (URL(mode.scriptUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "OpenSRO-Mobile/1.1")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    return@runCatching BotScriptState(
                        mode = mode,
                        cachedVersion = readUserscriptVersion(dest),
                        errorMessage = "HTTP $code",
                    )
                }

                val bytes = conn.inputStream.use { it.readBytes() }
                if (bytes.size <= MIN_VALID_SCRIPT_BYTES || bytes.size > MAX_SCRIPT_BYTES) {
                    return@runCatching BotScriptState(
                        mode = mode,
                        cachedVersion = readUserscriptVersion(dest),
                        errorMessage = "Unexpected script size (${bytes.size} B)",
                    )
                }

                val headerSample = String(bytes, 0, minOf(bytes.size, 4096), Charsets.UTF_8)
                if (!headerSample.contains("// ==UserScript==")) {
                    return@runCatching BotScriptState(
                        mode = mode,
                        cachedVersion = readUserscriptVersion(dest),
                        errorMessage = "Invalid userscript header",
                    )
                }

                dest.parentFile?.mkdirs()
                val tmp = File(dest.parentFile, "${dest.name}.tmp")
                tmp.writeBytes(bytes)
                if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true)
                    tmp.delete()
                }

                val parsedVersion = SroInputBridge.parseUserscriptVersion(headerSample) ?: "cached"
                BotScriptState(
                    mode = mode,
                    cachedVersion = parsedVersion,
                )
            } finally {
                conn.disconnect()
            }
        }.getOrElse { err ->
            BotScriptState(
                mode = mode,
                cachedVersion = readUserscriptVersion(dest),
                errorMessage = err.message ?: "Download failed",
            )
        }
    }

    private fun readUserscriptVersion(file: File): String? {
        if (!file.isFile || file.length() <= MIN_VALID_SCRIPT_BYTES) return null
        return runCatching {
            val buffer = ByteArray(4096)
            val read = FileInputStream(file).use { input -> input.read(buffer) }
            if (read <= 0) return null
            val header = String(buffer, 0, read, Charsets.UTF_8)
            SroInputBridge.parseUserscriptVersion(header)
                ?: if (header.contains("// ==UserScript==")) "cached" else null
        }.getOrNull()
    }

    private fun readBundledAssetVersion(): String? =
        runCatching {
            appContext.assets.open(BUNDLED_NIX_ASSET_PATH).use { input ->
                val buffer = ByteArray(4096)
                val read = input.read(buffer)
                if (read <= 0) return null
                val header = String(buffer, 0, read, Charsets.UTF_8)
                val parsed = SroInputBridge.parseUserscriptVersion(header)
                    ?: if (header.contains("// ==UserScript==")) "local" else return null
                "$parsed (local)"
            }
        }.getOrNull()

    companion object {
        const val MIN_VALID_SCRIPT_BYTES = 1024L
        private const val MAX_SCRIPT_BYTES = 8 * 1024 * 1024
        private const val BUNDLED_NIX_ASSET_PATH = "userscripts/nix.user.js"

        fun openScriptStream(
            context: Context,
            mode: BotScriptMode,
        ): InputStream? {
            if (mode == BotScriptMode.OFF) return null
            if (mode == BotScriptMode.NIX) {
                val assetStream = runCatching {
                    context.applicationContext.assets.open(BUNDLED_NIX_ASSET_PATH)
                }.getOrNull()
                if (assetStream != null) return assetStream
            }
            val file = scriptFile(context, mode) ?: return null
            return if (file.isFile && file.length() > MIN_VALID_SCRIPT_BYTES) {
                FileInputStream(file)
            } else {
                null
            }
        }

        fun scriptFile(
            context: Context,
            mode: BotScriptMode,
        ): File? {
            if (mode == BotScriptMode.OFF || mode.cacheFileName.isEmpty()) return null
            val dir = File(context.applicationContext.filesDir, "userscripts")
            return File(dir, mode.cacheFileName)
        }
    }
}

private class GameWebView(context: Context) : WebView(context) {
    @Volatile
    var keepAliveInBackground: Boolean = true

    override fun onWindowVisibilityChanged(visibility: Int) {
        if (keepAliveInBackground && visibility != View.VISIBLE) {
            super.onWindowVisibilityChanged(View.VISIBLE)
        } else {
            super.onWindowVisibilityChanged(visibility)
        }
    }
}

class AndroidGameWebViewActions(
    private val webView: WebView,
) : GameWebViewActions {
    private inline fun runOnWebViewThread(crossinline block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            webView.post { block() }
        }
    }

    override fun loadUrl(url: String) {
        val sanitized = UrlSanitizer.sanitize(url) ?: return
        runOnWebViewThread { webView.loadUrl(sanitized) }
    }

    override fun reload() {
        runOnWebViewThread { webView.reload() }
    }

    override fun canGoBack(): Boolean = webView.canGoBack()

    override fun goBack() {
        runOnWebViewThread {
            if (webView.canGoBack()) {
                webView.goBack()
            }
        }
    }

    override fun evaluateJs(
        script: String,
        onResult: ((String?) -> Unit)?,
    ) {
        runOnWebViewThread {
            webView.evaluateJavascript(script) { value ->
                onResult?.invoke(value)
            }
        }
    }

    override fun clearCache() {
        runOnWebViewThread { webView.clearCache(true) }
    }

    override fun sendBotHotkey(action: BotHotkeyAction) {
        val (keyCode, meta) = when (action) {
            BotHotkeyAction.TOGGLE_F8 -> KeyEvent.KEYCODE_F8 to 0
            BotHotkeyAction.MINIMIZE_F6 -> KeyEvent.KEYCODE_F6 to 0
            BotHotkeyAction.FOLD_F7 -> KeyEvent.KEYCODE_F7 to 0
            BotHotkeyAction.HIDE_SHIFT_F7 -> KeyEvent.KEYCODE_F7 to KeyEvent.META_SHIFT_ON
        }
        runOnWebViewThread {
            webView.requestFocus()
            val now = SystemClock.uptimeMillis()
            webView.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, meta))
            webView.dispatchKeyEvent(KeyEvent(now, now + 20, KeyEvent.ACTION_UP, keyCode, 0, meta))
        }
    }

    fun flushCookies() {
        runOnWebViewThread {
            CookieManager.getInstance().flush()
        }
    }
}

actual fun platformEngineSummary(): String {
    val context = AndroidPlatformContext.getOrNull() ?: return "Android WebView"
    val pkg = runCatching { WebViewCompat.getCurrentWebViewPackage(context) }.getOrNull()
    return if (pkg != null) {
        val version = pkg.versionName?.takeIf { it.isNotBlank() }
        if (version != null) {
            "Android WebView (${pkg.packageName} $version)"
        } else {
            "Android WebView (${pkg.packageName})"
        }
    } else {
        "Android WebView"
    }
}

@SuppressLint("SetJavaScriptEnabled")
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
    val latestBotMode by rememberUpdatedState(botScriptMode)
    val latestOnControllerReady by rememberUpdatedState(onControllerReady)
    val latestOnUrlChanged by rememberUpdatedState(onUrlChanged)
    val latestOnLoadingChanged by rememberUpdatedState(onLoadingChanged)
    val latestOnPageError by rememberUpdatedState(onPageError)
    val latestOnRenderProcessCrashed by rememberUpdatedState(onRenderProcessCrashed)

    AndroidView(
        modifier = modifier,
        factory = { context ->
            GameWebView(context).apply {
                this.keepAliveInBackground = keepAliveInBackground
                setRendererPriorityPolicy(
                    WebView.RENDERER_PRIORITY_IMPORTANT,
                    !keepAliveInBackground,
                )
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                setBackgroundColor(Color.parseColor("#101820"))
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                isFocusable = true
                isFocusableInTouchMode = true
                isHorizontalScrollBarEnabled = false
                isVerticalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER

                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    setSupportZoom(false)
                    builtInZoomControls = false
                    displayZoomControls = false
                    cacheMode = WebSettings.LOAD_DEFAULT
                    javaScriptCanOpenWindowsAutomatically = false
                    setSupportMultipleWindows(true)
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    userAgentString = userAgentString.replace("; wv", "")
                }

                val gameWebView = this
                CookieManager.getInstance().apply {
                    setAcceptCookie(true)
                    setAcceptThirdPartyCookies(gameWebView, true)
                }

                if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                    WebViewCompat.addDocumentStartJavaScript(
                        this,
                        SroInputBridge.documentStartBotLoaderJs(),
                        setOf("*"),
                    )
                }

                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest,
                    ): WebResourceResponse? {
                        val path = request.url?.path.orEmpty()
                        if (path == SroInputBridge.VIRTUAL_BOT_SCRIPT_PATH) {
                            val mode = latestBotMode
                            val stream = AndroidBotScriptRepository.openScriptStream(view.context, mode)
                            return if (stream != null) {
                                WebResourceResponse(
                                    "application/javascript",
                                    "utf-8",
                                    200,
                                    "OK",
                                    mapOf("Cache-Control" to "no-store"),
                                    stream,
                                )
                            } else {
                                WebResourceResponse(
                                    "application/javascript",
                                    "utf-8",
                                    204,
                                    "No Content",
                                    mapOf("Cache-Control" to "no-store"),
                                    ByteArrayInputStream(ByteArray(0)),
                                )
                            }
                        }
                        if (path.startsWith(SroInputBridge.VIRTUAL_NAVDATA_PREFIX)) {
                            val fileName = SroInputBridge.sanitizeNavdataFilename(path)
                            val assetStream = if (fileName != null) {
                                runCatching {
                                    view.context.applicationContext.assets.open("navdata-lean/$fileName")
                                }.getOrNull()
                            } else {
                                null
                            }
                            return if (assetStream != null) {
                                WebResourceResponse(
                                    "application/octet-stream",
                                    null,
                                    200,
                                    "OK",
                                    mapOf("Cache-Control" to "max-age=86400"),
                                    assetStream,
                                )
                            } else {
                                WebResourceResponse(
                                    "application/octet-stream",
                                    null,
                                    404,
                                    "Not Found",
                                    mapOf("Cache-Control" to "no-store"),
                                    ByteArrayInputStream(ByteArray(0)),
                                )
                            }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest,
                    ): Boolean {
                        val target = request.url?.toString().orEmpty()
                        if (target.isEmpty()) return false
                        if (UrlSanitizer.isInAppHost(target, latestConfiguredUrl)) {
                            return false
                        }
                        openExternalUri(view.context, request.url)
                        return true
                    }

                    override fun onPageStarted(
                        view: WebView,
                        url: String?,
                        favicon: android.graphics.Bitmap?,
                    ) {
                        latestOnPageError(null)
                        if (!url.isNullOrBlank()) {
                            latestOnUrlChanged(url)
                        }
                        latestOnLoadingChanged(true, 10)
                    }

                    override fun onPageFinished(
                        view: WebView,
                        url: String?,
                    ) {
                        if (!url.isNullOrBlank()) {
                            latestOnUrlChanged(url)
                        }
                        latestOnLoadingChanged(false, 100)
                        CookieManager.getInstance().flush()
                    }

                    override fun onReceivedError(
                        view: WebView,
                        request: WebResourceRequest,
                        error: WebResourceError,
                    ) {
                        if (request.isForMainFrame) {
                            val detail = error.description?.toString()?.takeIf { it.isNotBlank() }
                                ?: "Network error (${error.errorCode})"
                            latestOnPageError(detail)
                        }
                    }

                    override fun onRenderProcessGone(
                        view: WebView,
                        detail: RenderProcessGoneDetail,
                    ): Boolean {
                        latestOnRenderProcessCrashed()
                        return true
                    }
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(
                        view: WebView,
                        newProgress: Int,
                    ) {
                        latestOnLoadingChanged(newProgress < 100, newProgress)
                    }

                    override fun onCreateWindow(
                        view: WebView,
                        isDialog: Boolean,
                        isUserGesture: Boolean,
                        resultMsg: Message?,
                    ): Boolean {
                        val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                        val child = WebView(view.context)
                        child.webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                childView: WebView,
                                request: WebResourceRequest,
                            ): Boolean {
                                val target = request.url?.toString().orEmpty()
                                if (target.isNotEmpty()) {
                                    if (UrlSanitizer.isInAppHost(target, latestConfiguredUrl)) {
                                        view.loadUrl(target)
                                    } else {
                                        openExternalUri(view.context, request.url)
                                    }
                                }
                                childView.destroy()
                                return true
                            }
                        }
                        transport.webView = child
                        resultMsg.sendToTarget()
                        return true
                    }

                    override fun onPermissionRequest(request: PermissionRequest?) {
                        if (request == null) return
                        val requested = request.resources ?: emptyArray()
                        val safeResources = requested
                            .filter { it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID }
                            .toTypedArray()
                        if (safeResources.isNotEmpty() && safeResources.size == requested.size) {
                            request.grant(safeResources)
                        } else {
                            request.deny()
                        }
                    }
                }

                latestOnControllerReady(AndroidGameWebViewActions(this))
                val startUrl = UrlSanitizer.sanitize(initialUrl) ?: UrlSanitizer.DEFAULT_PLAY_URL
                loadUrl(startUrl)
            }
        },
        update = { webView ->
            webView.keepAliveInBackground = keepAliveInBackground
            webView.setRendererPriorityPolicy(
                WebView.RENDERER_PRIORITY_IMPORTANT,
                !keepAliveInBackground,
            )
        },
        onRelease = { webView ->
            webView.keepAliveInBackground = false
            CookieManager.getInstance().flush()
            webView.stopLoading()
            webView.destroy()
        },
    )
}

private fun openExternalUri(
    context: Context,
    uri: Uri?,
) {
    if (uri == null) return
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
