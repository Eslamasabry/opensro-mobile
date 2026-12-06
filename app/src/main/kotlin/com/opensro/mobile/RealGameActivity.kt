package com.opensro.mobile

import android.Manifest
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.InputDevice
import android.view.KeyEvent
import android.view.WindowManager
import android.webkit.CookieManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.opensro.mobile.input.SroKey
import com.opensro.mobile.input.SroKeys
import com.opensro.mobile.model.AppSettings
import com.opensro.mobile.model.OrientationMode
import com.opensro.mobile.platform.AndroidBotScriptRepository
import com.opensro.mobile.platform.AndroidGameWebViewActions
import com.opensro.mobile.platform.AndroidPlatformContext
import com.opensro.mobile.platform.AndroidSettingsStore
import com.opensro.mobile.platform.GameWebViewActions
import com.opensro.mobile.ui.OpenSroApp

class RealGameActivity : ComponentActivity() {
    private var latestSettings: AppSettings = AppSettings()
    private var webViewController: GameWebViewActions? = null
    private var backHandler: (() -> Boolean)? = null
    private var lastBackPressElapsedMs: Long = 0L

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AndroidPlatformContext.init(applicationContext)

        val settingsStore = AndroidSettingsStore(applicationContext)
        val botScriptRepository = AndroidBotScriptRepository(applicationContext)
        latestSettings = settingsStore.load()
        applyWindowSettings(latestSettings, syncKeepAliveService = true)
        requestNotificationPermissionIfNeeded()

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (backHandler?.invoke() == true) {
                        return
                    }
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastBackPressElapsedMs < EXIT_CONFIRM_WINDOW_MS) {
                        finish()
                    } else {
                        lastBackPressElapsedMs = now
                        Toast.makeText(
                            this@RealGameActivity,
                            "Press back again to exit OpenSRO",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            },
        )

        setContent {
            OpenSroApp(
                settingsStore = settingsStore,
                botScriptRepository = botScriptRepository,
                onApplyWindowSettings = { updated ->
                    latestSettings = updated
                    applyWindowSettings(updated, syncKeepAliveService = true)
                },
                onControllerChanged = { controller ->
                    webViewController = controller
                },
                registerBackHandler = { handler ->
                    backHandler = handler
                },
                onOpenBatterySettings = ::openBatteryOptimizationSettings,
            )
        }
    }

    override fun onResume() {
        super.onResume()
        applyWindowSettings(latestSettings, syncKeepAliveService = true)
    }

    override fun onPause() {
        CookieManager.getInstance().flush()
        (webViewController as? AndroidGameWebViewActions)?.flushCookies()
        super.onPause()
    }

    override fun onDestroy() {
        if (isFinishing) {
            KeepAliveService.stop(this)
        }
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && latestSettings.immersiveMode) {
            applyWindowSettings(latestSettings, syncKeepAliveService = false)
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val mapped = mapGamepadKey(event)
        val controller = webViewController
        if (mapped != null && controller != null) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (event.repeatCount == 0) {
                    controller.sendKeyState(mapped, down = true)
                }
                return true
            }
            if (event.action == KeyEvent.ACTION_UP) {
                controller.sendKeyState(mapped, down = false)
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun applyWindowSettings(
        settings: AppSettings,
        syncKeepAliveService: Boolean,
    ) {
        if (syncKeepAliveService) {
            if (settings.keepAliveInBackground) {
                KeepAliveService.start(this)
            } else {
                KeepAliveService.stop(this)
            }
        }

        val targetOrientation = when (settings.orientationMode) {
            OrientationMode.LANDSCAPE_LOCK -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            OrientationMode.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        if (requestedOrientation != targetOrientation) {
            requestedOrientation = targetOrientation
        }

        if (settings.keepScreenOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val targetCutoutMode =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && settings.immersiveMode) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            if (window.attributes.layoutInDisplayCutoutMode != targetCutoutMode) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode = targetCutoutMode
                }
            }
        }

        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (settings.immersiveMode) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun openBatteryOptimizationSettings() {
        val packageUri = Uri.parse("package:$packageName")
        val batteryListIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        val appDetailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
        runCatching {
            startActivity(batteryListIntent)
        }.onFailure {
            runCatching { startActivity(appDetailsIntent) }
        }
    }

    private fun mapGamepadKey(event: KeyEvent): SroKey? {
        val source = event.source
        val isGamepad = (source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
        val isDpad = (source and InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD
        if (!isGamepad && !isDpad) return null

        return when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> SroKeys.PICKUP
            KeyEvent.KEYCODE_BUTTON_B -> SroKeys.ESCAPE
            KeyEvent.KEYCODE_BUTTON_X -> SroKeys.HOTBAR_SLOTS[0]
            KeyEvent.KEYCODE_BUTTON_Y -> SroKeys.HOTBAR_SLOTS[1]
            KeyEvent.KEYCODE_BUTTON_L1 -> SroKeys.HOTBAR_SLOTS[2]
            KeyEvent.KEYCODE_BUTTON_R1 -> SroKeys.HOTBAR_SLOTS[3]
            KeyEvent.KEYCODE_BUTTON_START -> SroKeys.BERSERK
            KeyEvent.KEYCODE_BUTTON_SELECT -> SroKeys.INVENTORY
            KeyEvent.KEYCODE_DPAD_UP -> SroKeys.ARROW_UP
            KeyEvent.KEYCODE_DPAD_DOWN -> SroKeys.ARROW_DOWN
            KeyEvent.KEYCODE_DPAD_LEFT -> SroKeys.ARROW_LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> SroKeys.ARROW_RIGHT
            else -> null
        }
    }

    private companion object {
        const val EXIT_CONFIRM_WINDOW_MS = 2000L
    }
}
