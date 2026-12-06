package com.opensro.mobile

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opensro.core.bot.BotMode
import com.opensro.mobile.session.AppScreen
import com.opensro.mobile.ui.screens.CharacterSelectScreen
import com.opensro.mobile.ui.screens.LoginScreen
import com.opensro.mobile.ui.screens.MainDashboardScreen
import com.opensro.mobile.ui.theme.OpenSroTheme

class MainActivity : ComponentActivity() {
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermissionIfNeeded()

        val controller = (application as OpenSroApplication).sessionController

        setContent {
            OpenSroTheme {
                val uiState by controller.uiState.collectAsStateWithLifecycle()
                val worldState by controller.worldStore.state.collectAsStateWithLifecycle()
                val botState by controller.botEngine.state.collectAsStateWithLifecycle()

                when (uiState.screen) {
                    AppScreen.LOGIN -> LoginScreen(
                        uiState = uiState,
                        onRefreshServers = controller::refreshServers,
                        onSelectServer = controller::selectServer,
                        onSignIn = controller::login,
                        onLaunch3DMode = ::launch3DPlayMode,
                        onDismissCrashLog = controller::dismissCrashLog,
                    )
                    AppScreen.CHARACTER_SELECT -> CharacterSelectScreen(
                        uiState = uiState,
                        onRefreshRoster = controller::refreshRoster,
                        onEnterCharacter = { ch -> controller.enterWorldNative(ch.name) },
                        onLaunch3DMode = ::launch3DPlayMode,
                        onLogout = controller::logout,
                    )
                    AppScreen.WORLD -> MainDashboardScreen(
                        worldState = worldState,
                        worldStore = controller.worldStore,
                        botState = botState,
                        catalog = controller.worldDataCatalog,
                        onSelectEntity = controller::selectEntity,
                        onAttackEntity = controller::attackEntity,
                        onWalkToPoint = controller.botEngine::walkToPoint,
                        onSetHuntCenterHere = { controller.botEngine.setHuntCenterHere() },
                        onToggleIncludeMonster = controller.botEngine::toggleIncludeMonster,
                        onToggleExcludeMonster = controller.botEngine::toggleExcludeMonster,
                        onClearFilter = controller.botEngine::clearMonsterFilter,
                        onSelectSpot = controller.botEngine::selectSpot,
                        onFarmHere = { mobName -> controller.botEngine.farmHereForMonster(mobName) },
                        onStartGoldFarm = { spotMatch, mobName, sellGear, limitBand ->
                            controller.botEngine.startGoldFarm(
                                spotMatch = spotMatch,
                                mobName = mobName,
                                sellGear = sellGear,
                                limitLevelBand = limitBand,
                            )
                        },
                        onStartStopBot = {
                            if (botState.mode == BotMode.IDLE) {
                                controller.botEngine.startHunting()
                            } else {
                                controller.botEngine.stop()
                            }
                        },
                        onStartTownTrip = controller.botEngine::startTownTrip,
                        onUpdateBotConfig = controller.botEngine::updateConfig,
                        onSendChat = controller::sendChat,
                        onReconnect = controller::reconnectNative,
                        onLaunch3DMode = ::launch3DPlayMode,
                        onDisconnectToRoster = controller::disconnectToRoster,
                    )
                }
            }
        }
    }

    private fun launch3DPlayMode() {
        val controller = (application as OpenSroApplication).sessionController
        controller.prepareSwitchTo3D()
        startActivity(Intent(this, Play3DActivity::class.java))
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
}