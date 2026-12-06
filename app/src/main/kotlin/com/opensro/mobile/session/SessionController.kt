package com.opensro.mobile.session

import android.content.Context
import android.content.Intent
import android.os.Build
import com.opensro.core.bot.BotConfig
import com.opensro.core.bot.BotEngine
import com.opensro.core.nav.NavBytesLoader
import com.opensro.core.nav.NavRepository
import com.opensro.core.nav.TravelPlanner
import com.opensro.core.nav.WorldDataCatalog
import com.opensro.core.protocol.CharacterSummary
import com.opensro.core.protocol.LoginSession
import com.opensro.core.protocol.OpenSroAuthClient
import com.opensro.core.protocol.OpenSroTransport
import com.opensro.core.protocol.ProtocolConstants
import com.opensro.core.protocol.ProtocolEvent
import com.opensro.core.protocol.ProtocolOutdatedException
import com.opensro.core.protocol.ServerRecord
import com.opensro.core.protocol.TransportPhase
import com.opensro.core.world.WorldStateStore
import com.opensro.mobile.CrashReporter
import com.opensro.mobile.service.BotSessionService
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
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
    val lastCrashLog: String? = null,
)

class SessionController(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("opensro_mobile_v2", Context.MODE_PRIVATE)
    private val uiExceptionHandler = CoroutineExceptionHandler { _, t ->
        worldStore.appendLog("WARN", "Session error: ${t.message ?: t::class.simpleName}")
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + uiExceptionHandler)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val httpClient = OpenSroAuthClient.createDefaultHttpClient()
    val authClient = OpenSroAuthClient(httpClient, ProtocolConstants.PROTOCOL_VERSION)
    val transport = OpenSroTransport(httpClient, authClient)
    val worldStore = WorldStateStore()
    val commandDispatcher = TransportCommandDispatcher(transport)

    val worldDataCatalog: WorldDataCatalog = run {
        val assets = appContext.assets
        WorldDataCatalog(
            navIndexJson = assets.open("worlddata/nav_index.json").bufferedReader().use { it.readText() },
            townsJson = assets.open("worlddata/towns.json").bufferedReader().use { it.readText() },
            travelJson = assets.open("worlddata/travel.json").bufferedReader().use { it.readText() },
            spotsJson = assets.open("worlddata/spots.json").bufferedReader().use { it.readText() },
        )
    }

    val navRepository = NavRepository(
        catalog = worldDataCatalog,
        loader = NavBytesLoader { fileName ->
            runCatching { appContext.assets.open("worlddata/nav/$fileName").use { it.readBytes() } }.getOrNull()
        },
    )

    val travelPlanner = TravelPlanner(worldDataCatalog, navRepository)
    val botEngine = BotEngine(worldStore, worldDataCatalog, travelPlanner, commandDispatcher)

    private var loadedConfigKey: String? = null
    private var userRequestedDisconnect = false
    private var needsResumeAfterReconnect = false
    private var reconnectJob: Job? = null

    private val _uiState = MutableStateFlow(
        AppUiState(
            apiBase = prefs.getString("api_base", ProtocolConstants.DEFAULT_API_BASE)
                ?: ProtocolConstants.DEFAULT_API_BASE,
            selectedServerId = prefs.getString("server_id", "global-official") ?: "global-official",
            savedUsername = prefs.getString("username", "") ?: "",
            rememberUsername = prefs.getBoolean("remember_username", true),
            lastCrashLog = CrashReporter.readLastCrash(appContext),
        ),
    )
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    init {
        scope.launch {
            worldStore.collectFrom(transport.events)
        }
        scope.launch {
            botEngine.state
                .map { it.config }
                .distinctUntilChanged()
                .collect { cfg ->
                    val key = loadedConfigKey ?: return@collect
                    val encoded = runCatching {
                        json.encodeToString(BotConfig.serializer(), cfg)
                    }.getOrNull() ?: return@collect
                    prefs.edit().putString(key, encoded).apply()
                }
        }
        scope.launch {
            transport.events.collect { event ->
                when (event) {
                    is ProtocolEvent.Disconnected -> {
                        val inWorldScreen = _uiState.value.screen == AppScreen.WORLD
                        if (!userRequestedDisconnect && inWorldScreen && botEngine.state.value.config.autoReconnect) {
                            needsResumeAfterReconnect = true
                            scheduleAutoReconnect()
                        }
                    }
                    is ProtocolEvent.PhaseChanged -> {
                        if (event.phase == TransportPhase.IN_WORLD) {
                            reconnectJob?.cancel()
                            reconnectJob = null
                            if (needsResumeAfterReconnect) {
                                needsResumeAfterReconnect = false
                                botEngine.onReconnectedToWorld()
                            }
                        }
                    }
                    else -> Unit
                }
            }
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

    fun dismissCrashLog() {
        CrashReporter.clearLastCrash(appContext)
        _uiState.update { it.copy(lastCrashLog = null) }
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
        userRequestedDisconnect = false
        needsResumeAfterReconnect = false
        reconnectJob?.cancel()
        reconnectJob = null

        val key = configKey(_uiState.value.selectedServerId, characterName)
        loadedConfigKey = null
        botEngine.stop()
        val persisted = loadCharacterConfig(key)
        botEngine.loadPersistedConfig(persisted)
        loadedConfigKey = key
        botEngine.startLoop()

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
        userRequestedDisconnect = false
        if (!transport.reconnect()) {
            val charName = _uiState.value.activeCharacter ?: return
            enterWorldNative(charName)
        } else {
            startForegroundService()
            worldStore.appendLog("NET", "Attempting stream resume reconnect...")
        }
    }

    fun selectEntity(gid: Long?) {
        worldStore.selectTarget(gid)
        if (gid != null) {
            commandDispatcher.sendSelect(gid)
        }
    }

    fun attackEntity(gid: Long) {
        worldStore.selectTarget(gid)
        commandDispatcher.sendSelect(gid)
        commandDispatcher.sendAttack(gid)
    }

    fun sendChat(channel: Int, text: String, target: String = "") {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (commandDispatcher.sendChat(channel, clean, target)) {
            worldStore.appendLog("CHAT", "Sent (${channel}): $clean")
        }
    }

    fun disconnectToRoster() {
        val session = _uiState.value.session
        stopSessionInternals()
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
        stopSessionInternals()
        val cur = _uiState.value
        val nextScreen = if (cur.session != null) AppScreen.CHARACTER_SELECT else AppScreen.LOGIN
        worldStore.reset("Switched to 3D Play Mode")
        _uiState.update { it.copy(screen = nextScreen, activeCharacter = null) }
    }

    fun logout() {
        val session = _uiState.value.session
        stopSessionInternals()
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

    private fun stopSessionInternals() {
        userRequestedDisconnect = true
        needsResumeAfterReconnect = false
        reconnectJob?.cancel()
        reconnectJob = null
        loadedConfigKey = null
        botEngine.stop()
        botEngine.stopLoop()
        transport.disconnectCleanly()
        stopForegroundService()
    }

    private fun scheduleAutoReconnect() {
        if (reconnectJob?.isActive == true) return
        val backoffs = listOf(3_000L, 6_000L, 12_000L, 20_000L, 60_000L)
        reconnectJob = scope.launch {
            var attempt = 0
            while (isActive && !userRequestedDisconnect && _uiState.value.screen == AppScreen.WORLD) {
                val waitMs = backoffs[attempt.coerceAtMost(backoffs.lastIndex)]
                worldStore.appendLog("NET", "Auto-reconnect in ${waitMs / 1000}s...")
                delay(waitMs)
                if (userRequestedDisconnect || _uiState.value.screen != AppScreen.WORLD) break
                if (worldStore.state.value.phase == TransportPhase.IN_WORLD) break

                val resumed = transport.reconnect()
                if (!resumed) {
                    val session = _uiState.value.session
                    val charName = _uiState.value.activeCharacter
                    if (session != null && charName != null) {
                        worldStore.reset(phaseDetail = "Reconnecting as $charName...")
                        transport.connect(session, charName, File(appContext.cacheDir, "opensro-refs"))
                    }
                }
                attempt++
                // Allow connection handshake time before scheduling another attempt if still disconnected
                delay(12_000L)
                if (worldStore.state.value.phase == TransportPhase.IN_WORLD) break
            }
        }
    }

    private fun configKey(serverId: String, characterName: String): String =
        "bot_cfg_${serverId}_$characterName"

    private fun loadCharacterConfig(key: String): BotConfig {
        val raw = prefs.getString(key, null) ?: return BotConfig()
        return runCatching { json.decodeFromString(BotConfig.serializer(), raw) }.getOrElse { BotConfig() }
    }

    private fun startForegroundService() {
        runCatching {
            val intent = Intent(appContext, BotSessionService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appContext.startForegroundService(intent)
            } else {
                appContext.startService(intent)
            }
        }.onFailure { err ->
            worldStore.appendLog("WARN", "Background service start skipped: ${err.message}")
        }
    }

    private fun stopForegroundService() {
        runCatching {
            appContext.stopService(Intent(appContext, BotSessionService::class.java))
        }
    }
}