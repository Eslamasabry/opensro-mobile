package com.opensro.mobile.session

import android.content.Context
import android.content.Intent
import android.os.Build
import com.opensro.core.bot.BotEngine
import com.opensro.core.nav.WorldDataCatalog
import com.opensro.core.protocol.CharacterSummary
import com.opensro.core.protocol.LoginSession
import com.opensro.core.protocol.OpenSroAuthClient
import com.opensro.core.protocol.OpenSroTransport
import com.opensro.core.protocol.ProtocolConstants
import com.opensro.core.protocol.ProtocolOutdatedException
import com.opensro.core.protocol.ServerRecord
import com.opensro.core.world.WorldStateStore
import com.opensro.mobile.service.BotSessionService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class AppScreen {
    LOGIN,
    CHARACTER_SELECT,
    WORLD,
}

data class AppUiState(
    val screen: AppScreen = AppScreen.LOGIN,
    val apiBase: String = ProtocolConstants.DEFAULT_API_BASE,
    val servers: List<ServerRecord> = emptyList(),
    val selectedServerId: String = "global-official",
    val loadingServers: Boolean = false,
    val savedUsername: String = "",
    val rememberUsername: Boolean = true,
    val authBusy: Boolean = false,
    val authError: String? = null,
    val outdatedServerProtocol: Int? = null,
    val session: LoginSession? = null,
    val roster: List<CharacterSummary> = emptyList(),
    val loadingRoster: Boolean = false,
    val activeCharacter: String? = null,
)

class SessionController(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("opensro_mobile_v2", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val httpClient = OpenSroAuthClient.createDefaultHttpClient()
    val authClient = OpenSroAuthClient(httpClient, ProtocolConstants.PROTOCOL_VERSION)
    val transport = OpenSroTransport(httpClient, authClient)
    val worldStore = WorldStateStore()
    val botEngine = BotEngine(worldStore)

    val worldDataCatalog: WorldDataCatalog by lazy {
        val assets = appContext.assets
        WorldDataCatalog(
            navIndexJson = assets.open("worlddata/nav_index.json").bufferedReader().use { it.readText() },
            townsJson = assets.open("worlddata/towns.json").bufferedReader().use { it.readText() },
            travelJson = assets.open("worlddata/travel.json").bufferedReader().use { it.readText() },
            spotsJson = assets.open("worlddata/spots.json").bufferedReader().use { it.readText() },
        )
    }

    private val _uiState = MutableStateFlow(
        AppUiState(
            apiBase = prefs.getString("api_base", ProtocolConstants.DEFAULT_API_BASE)
                ?: ProtocolConstants.DEFAULT_API_BASE,
            selectedServerId = prefs.getString("server_id", "global-official") ?: "global-official",
            savedUsername = prefs.getString("username", "") ?: "",
            rememberUsername = prefs.getBoolean("remember_username", true),
        ),
    )
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    init {
        scope.launch {
            worldStore.collectFrom(transport.events)
        }
        refreshServers()
    }

    fun refreshServers() {
        val base = _uiState.value.apiBase
        _uiState.update { it.copy(loadingServers = true, authError = null, outdatedServerProtocol = null) }
        scope.launch {
            try {
                val list = authClient.fetchServers(base)
                val firstValid = list.firstOrNull { !it.comingSoon }?.id ?: _uiState.value.selectedServerId
                val currentSelected = _uiState.value.selectedServerId
                val chosen = if (list.any { it.id == currentSelected }) currentSelected else firstValid
                _uiState.update {
                    it.copy(
                        servers = list,
                        selectedServerId = chosen,
                        loadingServers = false,
                    )
                }
            } catch (e: ProtocolOutdatedException) {
                _uiState.update {
                    it.copy(
                        loadingServers = false,
                        outdatedServerProtocol = e.serverProtocol,
                        authError = e.message,
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        loadingServers = false,
                        authError = "Server list unavailable: ${t.message}",
                    )
                }
            }
        }
    }

    fun selectServer(serverId: String) {
        prefs.edit().putString("server_id", serverId).apply()
        _uiState.update { it.copy(selectedServerId = serverId) }
    }

    fun login(username: String, password: String, serverId: String, rememberUsername: Boolean) {
        val cleanId = username.trim()
        if (cleanId.isEmpty() || password.isEmpty()) {
            _uiState.update { it.copy(authError = "Enter both account ID and password.") }
            return
        }
        prefs.edit()
            .putBoolean("remember_username", rememberUsername)
            .putString("username", if (rememberUsername) cleanId else "")
            .putString("server_id", serverId)
            .apply()

        val base = _uiState.value.apiBase
        _uiState.update {
            it.copy(
                authBusy = true,
                authError = null,
                outdatedServerProtocol = null,
                savedUsername = if (rememberUsername) cleanId else "",
                rememberUsername = rememberUsername,
            )
        }

        scope.launch {
            try {
                val session = authClient.login(base, cleanId, password, serverId)
                val roster = authClient.fetchRoster(session)
                _uiState.update {
                    it.copy(
                        authBusy = false,
                        session = session,
                        roster = roster,
                        screen = AppScreen.CHARACTER_SELECT,
                    )
                }
            } catch (e: ProtocolOutdatedException) {
                _uiState.update {
                    it.copy(
                        authBusy = false,
                        outdatedServerProtocol = e.serverProtocol,
                        authError = e.message,
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        authBusy = false,
                        authError = t.message ?: "Sign in failed.",
                    )
                }
            }
        }
    }

    fun refreshRoster() {
        val session = _uiState.value.session ?: return
        _uiState.update { it.copy(loadingRoster = true, authError = null) }
        scope.launch {
            try {
                val roster = authClient.fetchRoster(session)
                _uiState.update { it.copy(roster = roster, loadingRoster = false) }
            } catch (t: Throwable) {
                _uiState.update { it.copy(loadingRoster = false, authError = "Roster refresh failed: ${t.message}") }
            }
        }
    }

    fun enterWorldNative(characterName: String) {
        val session = _uiState.value.session ?: return
        worldStore.reset(phaseDetail = "Connecting as $characterName...")
        worldStore.appendLog("NET", "Starting native WebSocket session for $characterName")
        _uiState.update {
            it.copy(
                activeCharacter = characterName,
                screen = AppScreen.WORLD,
                authError = null,
            )
        }
        startForegroundService()
        val refCacheDir = File(appContext.cacheDir, "opensro-refs")
        transport.connect(session, characterName, refCacheDir)
    }

    fun reconnectNative() {
        if (!transport.reconnect()) {
            val charName = _uiState.value.activeCharacter ?: return
            enterWorldNative(charName)
        } else {
            startForegroundService()
            worldStore.appendLog("NET", "Attempting stream resume reconnect...")
        }
    }

    fun disconnectToRoster() {
        val session = _uiState.value.session
        transport.disconnectCleanly()
        stopForegroundService()
        worldStore.reset("Returned to character select")
        if (session == null) {
            _uiState.update { it.copy(screen = AppScreen.LOGIN, activeCharacter = null) }
            return
        }
        _uiState.update { it.copy(screen = AppScreen.CHARACTER_SELECT, activeCharacter = null) }
        scope.launch {
            authClient.returnToCharacterSelect(session)
            refreshRoster()
        }
    }

    fun prepareSwitchTo3D() {
        transport.disconnectCleanly()
        stopForegroundService()
        val cur = _uiState.value
        val nextScreen = if (cur.session != null) AppScreen.CHARACTER_SELECT else AppScreen.LOGIN
        worldStore.reset("Switched to 3D Play Mode")
        _uiState.update { it.copy(screen = nextScreen, activeCharacter = null) }
    }

    fun logout() {
        val session = _uiState.value.session
        transport.disconnectCleanly()
        stopForegroundService()
        worldStore.reset("Signed out")
        _uiState.update {
            it.copy(
                screen = AppScreen.LOGIN,
                session = null,
                roster = emptyList(),
                activeCharacter = null,
                authError = null,
            )
        }
        if (session != null) {
            scope.launch { authClient.logout(session) }
        }
    }

    private fun startForegroundService() {
        val intent = Intent(appContext, BotSessionService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            appContext.startForegroundService(intent)
        } else {
            appContext.startService(intent)
        }
    }

    private fun stopForegroundService() {
        appContext.stopService(Intent(appContext, BotSessionService::class.java))
    }
}
