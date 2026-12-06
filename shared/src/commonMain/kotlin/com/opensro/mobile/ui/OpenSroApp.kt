package com.opensro.mobile.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.opensro.mobile.input.GoldFarmBridge
import com.opensro.mobile.input.SroInputBridge
import com.opensro.mobile.input.SroKey
import com.opensro.mobile.input.SroKeys
import com.opensro.mobile.model.AppSettings
import com.opensro.mobile.model.BotActionFeedback
import com.opensro.mobile.model.BotLiveStatus
import com.opensro.mobile.model.BotScriptMode
import com.opensro.mobile.model.FarmSpotInfo
import com.opensro.mobile.model.FarmTownOption
import com.opensro.mobile.model.NearbyMobInfo
import com.opensro.mobile.model.OrientationMode
import com.opensro.mobile.model.ServerPreset
import com.opensro.mobile.model.UrlSanitizer
import com.opensro.mobile.model.WebDiagnostics
import com.opensro.mobile.platform.BotHotkeyAction
import com.opensro.mobile.platform.BotScriptRepository
import com.opensro.mobile.platform.BotScriptState
import com.opensro.mobile.platform.GameWebViewActions
import com.opensro.mobile.platform.PlatformGameWebView
import com.opensro.mobile.platform.SettingsStore
import com.opensro.mobile.platform.platformEngineSummary
import kotlin.math.roundToInt

@Composable
fun OpenSroApp(
    settingsStore: SettingsStore,
    botScriptRepository: BotScriptRepository,
    onApplyWindowSettings: (AppSettings) -> Unit,
    onControllerChanged: (GameWebViewActions?) -> Unit = {},
    registerBackHandler: ((() -> Boolean) -> Unit)? = null,
    onOpenBatterySettings: () -> Unit = {},
) {
    var settings by remember { mutableStateOf(settingsStore.load()) }
    var controller by remember { mutableStateOf<GameWebViewActions?>(null) }
    var currentUrl by remember { mutableStateOf(settings.activeUrl()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var hasFinishedInitialLoad by remember { mutableStateOf(false) }
    var pageError by remember { mutableStateOf<String?>(null) }
    var rendererCrashed by remember { mutableStateOf(false) }
    var sheetOpen by remember { mutableStateOf(false) }
    var goldFarmOpen by remember { mutableStateOf(false) }
    var botLiveStatus by remember { mutableStateOf<BotLiveStatus?>(null) }
    var nearbyMobs by remember { mutableStateOf<List<NearbyMobInfo>>(emptyList()) }
    var farmSpots by remember { mutableStateOf<List<FarmSpotInfo>>(emptyList()) }
    var farmTargetLevel by remember { mutableIntStateOf(20) }
    var farmDefaultLevelInitialized by remember { mutableStateOf(false) }
    var farmTown by remember { mutableStateOf(FarmTownOption.ANY) }
    var farmMobDraft by remember { mutableStateOf("") }
    var farmSellGear by remember { mutableStateOf(true) }
    var farmLimitBand by remember { mutableStateOf(true) }
    var farmFeedback by remember { mutableStateOf<BotActionFeedback?>(null) }
    var farmRefreshing by remember { mutableStateOf(false) }
    var diagnostics by remember {
        mutableStateOf(WebDiagnostics(engineInfo = platformEngineSummary()))
    }
    var customUrlDraft by remember { mutableStateOf(settings.customUrl) }
    var customUrlError by remember { mutableStateOf<String?>(null) }
    var handleOffsetY by remember { mutableFloatStateOf(28f) }

    var botState by remember {
        mutableStateOf(botScriptRepository.currentState(settings.botScriptMode))
    }
    var webViewReadyToMount by remember {
        mutableStateOf(
            settings.botScriptMode == BotScriptMode.OFF ||
                botScriptRepository.currentState(settings.botScriptMode).cachedVersion != null,
        )
    }

    val initialUrl = remember { settings.activeUrl() }

    val updateSettings: (AppSettings) -> Unit = { candidate ->
        val normalized = candidate.copy(overlayOpacity = candidate.clampedOpacity())
        settings = normalized
        settingsStore.save(normalized)
        onApplyWindowSettings(normalized)
    }

    val refreshFarmSpots: (Int, FarmTownOption) -> Unit = { level, town ->
        controller?.evaluateJs(GoldFarmBridge.findSpotsJs(level, town.townKey, 12)) { raw ->
            farmSpots = GoldFarmBridge.parseFarmSpots(raw)
        }
    }

    val refreshGoldFarmData: () -> Unit = {
        val activeController = controller
        if (activeController != null) {
            farmRefreshing = true
            activeController.evaluateJs(GoldFarmBridge.statusJs()) { statusRaw ->
                val parsed = GoldFarmBridge.parseStatus(statusRaw)
                botLiveStatus = parsed
                val levelForSpots = if (!farmDefaultLevelInitialized && parsed != null && parsed.level > 0) {
                    farmDefaultLevelInitialized = true
                    val suggested = (parsed.level - 15).coerceIn(1, 88)
                    farmTargetLevel = suggested
                    suggested
                } else {
                    farmTargetLevel
                }
                refreshFarmSpots(levelForSpots, farmTown)
            }
            activeController.evaluateJs(GoldFarmBridge.nearbyMobsJs()) { mobsRaw ->
                nearbyMobs = GoldFarmBridge.parseNearbyMobs(mobsRaw)
                farmRefreshing = false
            }
        }
    }

    val runDiagnosticsProbe: () -> Unit = {
        botState = botScriptRepository.currentState(settings.botScriptMode)
        val activeController = controller
        if (activeController != null) {
            activeController.evaluateJs(SroInputBridge.diagnosticsProbeJs()) { raw ->
                diagnostics = SroInputBridge.parseDiagnosticsJson(raw, platformEngineSummary())
            }
        }
    }

    LaunchedEffect(Unit) {
        onApplyWindowSettings(settings)
        if (!webViewReadyToMount) {
            botState = botState.copy(isDownloading = true, errorMessage = null)
            botScriptRepository.ensureScriptReady(
                mode = settings.botScriptMode,
                forceRefresh = false,
            ) { updated ->
                botState = updated
                webViewReadyToMount = true
            }
        }
    }

    DisposableEffect(controller) {
        onControllerChanged(controller)
        onDispose {
            onControllerChanged(null)
        }
    }

    LaunchedEffect(controller, sheetOpen, goldFarmOpen, settings.backSendsEscape, currentUrl) {
        registerBackHandler?.invoke {
            when {
                goldFarmOpen -> {
                    goldFarmOpen = false
                    true
                }
                sheetOpen -> {
                    sheetOpen = false
                    true
                }
                !currentUrl.contains("/play") && controller?.canGoBack() == true -> {
                    controller?.goBack()
                    true
                }
                else -> {
                    if (settings.backSendsEscape) {
                        controller?.sendKeyTap(SroKeys.ESCAPE)
                    }
                    false
                }
            }
        }
    }

    OpenSroTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(SroColors.Background),
        ) {
            if (webViewReadyToMount) {
                PlatformGameWebView(
                    initialUrl = initialUrl,
                    configuredUrl = settings.activeUrl(),
                    keepAliveInBackground = settings.keepAliveInBackground,
                    botScriptMode = settings.botScriptMode,
                    onControllerReady = { actions ->
                        controller = actions
                    },
                    onUrlChanged = { url ->
                        currentUrl = url
                    },
                    onLoadingChanged = { loading, progress ->
                        isLoading = loading
                        loadProgress = progress
                        if (!loading && progress >= 90) {
                            hasFinishedInitialLoad = true
                        }
                    },
                    onPageError = { err ->
                        pageError = err
                        if (err != null) {
                            isLoading = false
                        }
                    },
                    onRenderProcessCrashed = {
                        rendererCrashed = true
                        isLoading = false
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (hasFinishedInitialLoad && isLoading && pageError == null && !rendererCrashed) {
                LinearProgressIndicator(
                    progress = { (loadProgress.coerceIn(0, 100)) / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .align(Alignment.TopCenter),
                    color = SroColors.GoldPrimary,
                    trackColor = SroColors.Surface.copy(alpha = 0.4f),
                )
            }

            AnimatedVisibility(
                visible = !hasFinishedInitialLoad && pageError == null && !rendererCrashed,
                exit = fadeOut(),
            ) {
                val bootMessage = if (!webViewReadyToMount && botState.isDownloading) {
                    "Downloading ${settings.botScriptMode.displayName}…"
                } else {
                    "Preparing Silkroad Online WebGPU client…"
                }
                InitialBootVeil(
                    url = currentUrl,
                    statusMessage = bootMessage,
                    progress = loadProgress,
                    onOpenSettings = { sheetOpen = true },
                )
            }

            if (rendererCrashed || pageError != null) {
                RecoveryOverlay(
                    rendererCrashed = rendererCrashed,
                    errorDetail = pageError,
                    onReload = {
                        rendererCrashed = false
                        pageError = null
                        isLoading = true
                        controller?.loadUrl(settings.activeUrl())
                    },
                    onOpenSettings = { sheetOpen = true },
                )
            }

            if (settings.showQuickHotbar && !sheetOpen && !goldFarmOpen && pageError == null && !rendererCrashed) {
                QuickHotbarOverlay(
                    opacity = settings.clampedOpacity(),
                    onTapKey = { key -> controller?.sendKeyTap(key) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }

            if (settings.showSideShortcuts && !sheetOpen && !goldFarmOpen && pageError == null && !rendererCrashed) {
                SideShortcutsOverlay(
                    opacity = settings.clampedOpacity(),
                    onTapKey = { key -> controller?.sendKeyTap(key) },
                    onHoldKey = { key, down -> controller?.sendKeyState(key, down) },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(end = 8.dp),
                )
            }

            if (!sheetOpen && !goldFarmOpen) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                ) {
                    val density = LocalDensity.current
                    val maxHandleYPx = with(density) { (maxHeight - 44.dp).toPx().coerceAtLeast(24f) }

                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 8.dp)
                            .offset { IntOffset(0, handleOffsetY.roundToInt()) },
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FloatingHandleChip(
                            label = "SRO",
                            onTap = {
                                runDiagnosticsProbe()
                                sheetOpen = true
                            },
                            onDragDeltaY = { deltaY ->
                                handleOffsetY = (handleOffsetY + deltaY).coerceIn(8f, maxHandleYPx)
                            },
                        )
                        if (settings.botScriptMode == BotScriptMode.NIX) {
                            FloatingHandleChip(
                                label = "Farm",
                                onTap = {
                                    farmFeedback = null
                                    goldFarmOpen = true
                                    refreshGoldFarmData()
                                },
                                onDragDeltaY = { deltaY ->
                                    handleOffsetY = (handleOffsetY + deltaY).coerceIn(8f, maxHandleYPx)
                                },
                            )
                        }
                    }
                }
            }

            if (goldFarmOpen) {
                GoldFarmSheet(
                    status = botLiveStatus,
                    nearbyMobs = nearbyMobs,
                    spots = farmSpots,
                    targetLevel = farmTargetLevel,
                    selectedTown = farmTown,
                    mobFilterDraft = farmMobDraft,
                    sellGear = farmSellGear,
                    limitLevelBand = farmLimitBand,
                    feedback = farmFeedback,
                    isRefreshing = farmRefreshing,
                    onDismiss = { goldFarmOpen = false },
                    onRefresh = refreshGoldFarmData,
                    onTargetLevelChange = { lv ->
                        farmTargetLevel = lv
                        refreshFarmSpots(lv, farmTown)
                    },
                    onTownSelected = { town ->
                        farmTown = town
                        refreshFarmSpots(farmTargetLevel, town)
                    },
                    onMobFilterDraftChange = { farmMobDraft = it },
                    onSellGearChange = { farmSellGear = it },
                    onLimitLevelBandChange = { farmLimitBand = it },
                    onWalkAndFarmSpot = { spot ->
                        controller?.evaluateJs(
                            GoldFarmBridge.startGoldFarmJs(
                                spot = spot,
                                mobName = farmMobDraft,
                                sellGear = farmSellGear,
                                limitLevelBand = farmLimitBand,
                            ),
                        ) { raw ->
                            farmFeedback = GoldFarmBridge.parseActionFeedback(raw)
                            refreshGoldFarmData()
                        }
                    },
                    onToggleIncludeMob = { mobName ->
                        controller?.evaluateJs(GoldFarmBridge.toggleMobIncludeJs(mobName)) { raw ->
                            GoldFarmBridge.parseStatus(raw)?.let { botLiveStatus = it }
                            refreshGoldFarmData()
                        }
                    },
                    onToggleExcludeMob = { mobName ->
                        controller?.evaluateJs(GoldFarmBridge.toggleMobExcludeJs(mobName)) { raw ->
                            GoldFarmBridge.parseStatus(raw)?.let { botLiveStatus = it }
                            refreshGoldFarmData()
                        }
                    },
                    onFarmHereForMob = { mobName ->
                        controller?.evaluateJs(
                            GoldFarmBridge.farmHereForMobJs(mobName, farmSellGear),
                        ) { raw ->
                            farmFeedback = GoldFarmBridge.parseActionFeedback(raw)
                            refreshGoldFarmData()
                        }
                    },
                    onClearMobFilter = {
                        farmMobDraft = ""
                        controller?.evaluateJs(GoldFarmBridge.clearMobFilterJs()) { raw ->
                            GoldFarmBridge.parseStatus(raw)?.let { botLiveStatus = it }
                            refreshGoldFarmData()
                        }
                    },
                    onStartBot = {
                        controller?.sendBotHotkey(BotHotkeyAction.TOGGLE_F8)
                        farmFeedback = BotActionFeedback(true, "Sent Start / Stop (F8).")
                    },
                    onStopBot = {
                        controller?.evaluateJs(GoldFarmBridge.stopBotJs()) { raw ->
                            farmFeedback = GoldFarmBridge.parseActionFeedback(raw)
                            refreshGoldFarmData()
                        }
                    },
                    onGoToTown = {
                        controller?.evaluateJs(GoldFarmBridge.goToTownJs()) { raw ->
                            farmFeedback = GoldFarmBridge.parseActionFeedback(raw)
                            refreshGoldFarmData()
                        }
                    },
                    onOpenNixPanel = {
                        goldFarmOpen = false
                        controller?.sendBotHotkey(BotHotkeyAction.MINIMIZE_F6)
                    },
                )
            }

            if (sheetOpen) {
                SettingsDrawerOverlay(
                    settings = settings,
                    currentUrl = currentUrl,
                    diagnostics = diagnostics,
                    botState = botState,
                    customUrlDraft = customUrlDraft,
                    customUrlError = customUrlError,
                    onDismiss = { sheetOpen = false },
                    onReload = {
                        rendererCrashed = false
                        pageError = null
                        controller?.reload()
                        sheetOpen = false
                    },
                    onOpenMacroWindow = {
                        controller?.sendKeyTap(SroKeys.MACRO)
                        sheetOpen = false
                    },
                    onOpenGoldFarm = {
                        sheetOpen = false
                        farmFeedback = null
                        goldFarmOpen = true
                        refreshGoldFarmData()
                    },
                    onSelectBotMode = { mode ->
                        val next = settings.copy(botScriptMode = mode)
                        updateSettings(next)
                        if (mode == BotScriptMode.OFF) {
                            botState = BotScriptState(BotScriptMode.OFF)
                            rendererCrashed = false
                            pageError = null
                            if (webViewReadyToMount) {
                                controller?.reload()
                            } else {
                                webViewReadyToMount = true
                            }
                            sheetOpen = false
                        } else {
                            botState = botScriptRepository.currentState(mode).copy(
                                isDownloading = true,
                                errorMessage = null,
                            )
                            botScriptRepository.ensureScriptReady(mode, forceRefresh = false) { updated ->
                                botState = updated
                                rendererCrashed = false
                                pageError = null
                                if (webViewReadyToMount) {
                                    controller?.reload()
                                } else {
                                    webViewReadyToMount = true
                                }
                                sheetOpen = false
                            }
                        }
                    },
                    onBotHotkey = { action ->
                        controller?.sendBotHotkey(action)
                        sheetOpen = false
                    },
                    onUpdateBotScript = {
                        val mode = settings.botScriptMode
                        if (mode != BotScriptMode.OFF) {
                            botState = botState.copy(isDownloading = true, errorMessage = null)
                            botScriptRepository.ensureScriptReady(mode, forceRefresh = true) { updated ->
                                botState = updated
                                if (updated.errorMessage == null && webViewReadyToMount) {
                                    rendererCrashed = false
                                    pageError = null
                                    controller?.reload()
                                }
                            }
                        }
                    },
                    onLoadPreset = { preset ->
                        val next = settings.copy(serverPreset = preset)
                        updateSettings(next)
                        if (preset != ServerPreset.CUSTOM) {
                            customUrlError = null
                            rendererCrashed = false
                            pageError = null
                            controller?.loadUrl(preset.url)
                            sheetOpen = false
                        }
                    },
                    onCustomUrlDraftChange = {
                        customUrlDraft = it
                        customUrlError = null
                    },
                    onConnectCustomUrl = {
                        val sanitized = UrlSanitizer.sanitize(customUrlDraft)
                        if (sanitized == null) {
                            customUrlError = "Enter a valid http:// or https:// host"
                        } else {
                            customUrlDraft = sanitized
                            customUrlError = null
                            updateSettings(
                                settings.copy(
                                    serverPreset = ServerPreset.CUSTOM,
                                    customUrl = sanitized,
                                ),
                            )
                            rendererCrashed = false
                            pageError = null
                            controller?.loadUrl(sanitized)
                            sheetOpen = false
                        }
                    },
                    onUpdateSettings = updateSettings,
                    onZoom = { deltaY -> controller?.sendZoom(deltaY) },
                    onClearCache = { controller?.clearCache() },
                    onRunDiagnostics = runDiagnosticsProbe,
                    onOpenBatterySettings = onOpenBatterySettings,
                )
            }
        }
    }
}

@Composable
private fun InitialBootVeil(
    url: String,
    statusMessage: String,
    progress: Int,
    onOpenSettings: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SroColors.Background)
            .padding(24.dp),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "OpenSRO",
                style = MaterialTheme.typography.headlineMedium,
                color = SroColors.GoldPrimary,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = statusMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = SroColors.TextMuted,
            )
            LinearProgressIndicator(
                progress = { (progress.coerceIn(0, 100)) / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp),
                color = SroColors.GoldPrimary,
                trackColor = SroColors.SurfaceVariant,
            )
            Text(
                text = url,
                style = MaterialTheme.typography.labelSmall,
                color = SroColors.TextMuted.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        TextButton(
            onClick = onOpenSettings,
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Text(
                text = "Server & Display Settings",
                color = SroColors.IceSecondary,
            )
        }
    }
}

@Composable
private fun RecoveryOverlay(
    rendererCrashed: Boolean,
    errorDetail: String?,
    onReload: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SroColors.Background.copy(alpha = 0.92f))
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 420.dp),
            shape = RoundedCornerShape(16.dp),
            color = SroColors.Surface,
            border = BorderStroke(1.dp, SroColors.GoldDim),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (rendererCrashed) "Graphics Context Lost" else "Unable to Load OpenSRO",
                    style = MaterialTheme.typography.titleMedium,
                    color = SroColors.Danger,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = errorDetail
                        ?: "The WebView GPU renderer stopped. Reloading will reconnect cleanly.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SroColors.TextPrimary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                ) {
                    OutlinedButton(
                        onClick = onOpenSettings,
                        border = BorderStroke(1.dp, SroColors.GoldDim),
                    ) {
                        Text("Settings", color = SroColors.TextPrimary)
                    }
                    Button(
                        onClick = onReload,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SroColors.GoldPrimary,
                            contentColor = SroColors.Background,
                        ),
                    ) {
                        Text("Reload Game", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingHandleChip(
    label: String,
    onTap: () -> Unit,
    onDragDeltaY: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clickable(onClick = onTap)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDragDeltaY(dragAmount.y)
                }
            },
        shape = RoundedCornerShape(12.dp),
        color = SroColors.Background.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, SroColors.GoldDim.copy(alpha = 0.65f)),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            color = SroColors.GoldPrimary.copy(alpha = 0.90f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
        )
    }
}

@Composable
private fun QuickHotbarOverlay(
    opacity: Float,
    onTapKey: (SroKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    var activeBarIndex by remember { mutableIntStateOf(0) }
    var secondHalfPage by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier) {
        val showAllTen = maxWidth >= 600.dp
        val visibleSlots = if (showAllTen) {
            SroKeys.HOTBAR_SLOTS
        } else if (secondHalfPage) {
            SroKeys.HOTBAR_SLOTS.subList(5, 10)
        } else {
            SroKeys.HOTBAR_SLOTS.subList(0, 5)
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = SroColors.Surface.copy(alpha = opacity),
            border = BorderStroke(1.dp, SroColors.GoldDim.copy(alpha = 0.7f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SroKeys.HOTBAR_PAGES.forEachIndexed { index, pageKey ->
                    val selected = index == activeBarIndex
                    OverlayKeyChip(
                        label = pageKey.shortLabel,
                        selected = selected,
                        onTap = {
                            activeBarIndex = index
                            onTapKey(pageKey)
                        },
                    )
                }

                if (!showAllTen) {
                    OverlayKeyChip(
                        label = if (secondHalfPage) "6–0" else "1–5",
                        selected = true,
                        onTap = { secondHalfPage = !secondHalfPage },
                    )
                }

                Spacer(modifier = Modifier.width(2.dp))

                visibleSlots.forEach { slotKey ->
                    OverlayKeyChip(
                        label = slotKey.shortLabel,
                        selected = false,
                        onTap = { onTapKey(slotKey) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SideShortcutsOverlay(
    opacity: Float,
    onTapKey: (SroKey) -> Unit,
    onHoldKey: (SroKey, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tapRows: List<Pair<SroKey, SroKey>> = remember {
        listOf(
            SroKeys.PICKUP to SroKeys.BERSERK,
            SroKeys.SIT to SroKeys.INVENTORY,
            SroKeys.SKILLS to SroKeys.WORLD_MAP,
            SroKeys.CHAT to SroKeys.ESCAPE,
        )
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = SroColors.Surface.copy(alpha = opacity),
        border = BorderStroke(1.dp, SroColors.GoldDim.copy(alpha = 0.7f)),
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            tapRows.forEach { (left, right) ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    OverlayActionPill(
                        title = left.label,
                        onTap = { onTapKey(left) },
                    )
                    OverlayActionPill(
                        title = right.label,
                        onTap = { onTapKey(right) },
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                HoldableActionPill(
                    key = SroKeys.DROP_NAMES,
                    onHoldChange = { down -> onHoldKey(SroKeys.DROP_NAMES, down) },
                )
                HoldableActionPill(
                    key = SroKeys.HIDE_PLAYERS,
                    onHoldChange = { down -> onHoldKey(SroKeys.HIDE_PLAYERS, down) },
                )
            }
        }
    }
}

@Composable
private fun OverlayKeyChip(
    label: String,
    selected: Boolean,
    onTap: () -> Unit,
) {
    Surface(
        modifier = Modifier.clickable(onClick = onTap),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) SroColors.GoldPrimary.copy(alpha = 0.25f) else SroColors.SurfaceVariant.copy(alpha = 0.85f),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) SroColors.GoldPrimary else SroColors.GoldDim.copy(alpha = 0.55f),
        ),
    ) {
        Box(
            modifier = Modifier
                .widthIn(min = 34.dp)
                .padding(horizontal = 8.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = if (selected) SroColors.GoldPrimary else SroColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun OverlayActionPill(
    title: String,
    onTap: () -> Unit,
) {
    Surface(
        modifier = Modifier.clickable(onClick = onTap),
        shape = RoundedCornerShape(8.dp),
        color = SroColors.SurfaceVariant.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, SroColors.GoldDim.copy(alpha = 0.5f)),
    ) {
        Box(
            modifier = Modifier
                .width(50.dp)
                .padding(vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = title,
                color = SroColors.TextPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun HoldableActionPill(
    key: SroKey,
    onHoldChange: (Boolean) -> Unit,
) {
    var held by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.pointerInput(key) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                held = true
                onHoldChange(true)
                waitForUpOrCancellation()
                held = false
                onHoldChange(false)
            }
        },
        shape = RoundedCornerShape(8.dp),
        color = if (held) SroColors.GoldPrimary.copy(alpha = 0.30f) else SroColors.SurfaceVariant.copy(alpha = 0.85f),
        border = BorderStroke(
            width = 1.dp,
            color = if (held) SroColors.GoldPrimary else SroColors.IceSecondary.copy(alpha = 0.5f),
        ),
    ) {
        Box(
            modifier = Modifier
                .width(50.dp)
                .padding(vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = key.label,
                color = if (held) SroColors.GoldPrimary else SroColors.IceSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsDrawerOverlay(
    settings: AppSettings,
    currentUrl: String,
    diagnostics: WebDiagnostics,
    botState: BotScriptState,
    customUrlDraft: String,
    customUrlError: String?,
    onDismiss: () -> Unit,
    onReload: () -> Unit,
    onOpenMacroWindow: () -> Unit,
    onOpenGoldFarm: () -> Unit,
    onSelectBotMode: (BotScriptMode) -> Unit,
    onBotHotkey: (BotHotkeyAction) -> Unit,
    onUpdateBotScript: () -> Unit,
    onLoadPreset: (ServerPreset) -> Unit,
    onCustomUrlDraftChange: (String) -> Unit,
    onConnectCustomUrl: () -> Unit,
    onUpdateSettings: (AppSettings) -> Unit,
    onZoom: (Int) -> Unit,
    onClearCache: () -> Unit,
    onRunDiagnostics: () -> Unit,
    onOpenBatterySettings: () -> Unit,
) {
    val scrimInteraction = remember { MutableInteractionSource() }
    val panelInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(
                interactionSource = scrimInteraction,
                indication = null,
                onClick = onDismiss,
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(12.dp),
    ) {
        Surface(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clickable(
                    interactionSource = panelInteraction,
                    indication = null,
                    onClick = {},
                ),
            shape = RoundedCornerShape(16.dp),
            color = SroColors.Surface,
            border = BorderStroke(1.dp, SroColors.GoldDim),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "OpenSRO Mobile",
                            style = MaterialTheme.typography.titleMedium,
                            color = SroColors.GoldPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = currentUrl,
                            style = MaterialTheme.typography.labelSmall,
                            color = SroColors.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = SroColors.IceSecondary)
                    }
                }

                HorizontalDivider(color = SroColors.SurfaceVariant)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    SectionLabel("Bot (NIX / OSB)")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BotScriptMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.botScriptMode == mode,
                                onClick = { onSelectBotMode(mode) },
                                label = { Text(mode.displayName, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SroColors.GoldPrimary.copy(alpha = 0.22f),
                                    selectedLabelColor = SroColors.GoldPrimary,
                                    labelColor = SroColors.TextMuted,
                                ),
                            )
                        }
                    }

                    if (settings.botScriptMode != BotScriptMode.OFF) {
                        if (settings.botScriptMode == BotScriptMode.NIX) {
                            Button(
                                onClick = onOpenGoldFarm,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SroColors.GoldPrimary,
                                    contentColor = SroColors.Background,
                                ),
                            ) {
                                Text("Gold Farm & Monster Picker", fontWeight = FontWeight.Bold)
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CompactActionButton(
                                label = "Start / Stop (F8)",
                                onClick = { onBotHotkey(BotHotkeyAction.TOGGLE_F8) },
                            )
                            CompactActionButton(
                                label = "Min / Open (F6)",
                                onClick = { onBotHotkey(BotHotkeyAction.MINIMIZE_F6) },
                            )
                            CompactActionButton(
                                label = "Fold (F7)",
                                onClick = { onBotHotkey(BotHotkeyAction.FOLD_F7) },
                            )
                            CompactActionButton(
                                label = "Show / Hide",
                                onClick = { onBotHotkey(BotHotkeyAction.HIDE_SHIFT_F7) },
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val botStatusLine = when {
                                botState.isDownloading -> "Downloading ${settings.botScriptMode.displayName}…"
                                botState.errorMessage != null -> "Error: ${botState.errorMessage}"
                                botState.cachedVersion != null -> "Cached v${botState.cachedVersion}"
                                else -> "Not downloaded yet"
                            }
                            Text(
                                text = botStatusLine,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (botState.errorMessage != null) SroColors.Danger else SroColors.TextMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            OutlinedButton(
                                onClick = onUpdateBotScript,
                                enabled = !botState.isDownloading,
                                border = BorderStroke(1.dp, SroColors.IceSecondary.copy(alpha = 0.6f)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text("Update Script", color = SroColors.IceSecondary, fontSize = 12.sp)
                            }
                        }
                    }

                    HorizontalDivider(color = SroColors.SurfaceVariant)

                    SectionLabel("Quick Actions")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CompactActionButton("Reload", onClick = onReload)
                        CompactActionButton("Macro (T)", onClick = onOpenMacroWindow)
                        CompactActionButton("Play", onClick = { onLoadPreset(ServerPreset.PLAY) })
                        CompactActionButton("Account", onClick = { onLoadPreset(ServerPreset.PORTAL) })
                        CompactActionButton("Zoom −", onClick = { onZoom(200) })
                        CompactActionButton("Zoom +", onClick = { onZoom(-200) })
                    }

                    HorizontalDivider(color = SroColors.SurfaceVariant)

                    SectionLabel("Controls & Overlays")
                    SettingSwitchRow(
                        title = "Quick Skill Bar (1–0 / F1–F4)",
                        subtitle = "Bottom hotbar mapped to OpenSRO skill slots",
                        checked = settings.showQuickHotbar,
                        onCheckedChange = {
                            onUpdateSettings(settings.copy(showQuickHotbar = it))
                        },
                    )
                    SettingSwitchRow(
                        title = "Side Action Shortcuts",
                        subtitle = "Pick, Berserk, Drops, Hide, Inv, Skill, Map, Chat",
                        checked = settings.showSideShortcuts,
                        onCheckedChange = {
                            onUpdateSettings(settings.copy(showSideShortcuts = it))
                        },
                    )
                    SettingSwitchRow(
                        title = "Back Button Sends Esc",
                        subtitle = "First back closes in-game panels; press twice to exit",
                        checked = settings.backSendsEscape,
                        onCheckedChange = {
                            onUpdateSettings(settings.copy(backSendsEscape = it))
                        },
                    )
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Overlay Opacity",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SroColors.TextPrimary,
                            )
                            Text(
                                text = "${(settings.clampedOpacity() * 100).roundToInt()}%",
                                style = MaterialTheme.typography.bodySmall,
                                color = SroColors.GoldPrimary,
                            )
                        }
                        Slider(
                            value = settings.clampedOpacity(),
                            onValueChange = {
                                onUpdateSettings(settings.copy(overlayOpacity = it))
                            },
                            valueRange = 0.30f..1.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = SroColors.GoldPrimary,
                                activeTrackColor = SroColors.GoldPrimary,
                                inactiveTrackColor = SroColors.SurfaceVariant,
                            ),
                        )
                    }

                    HorizontalDivider(color = SroColors.SurfaceVariant)

                    SectionLabel("Display & Background")
                    SettingSwitchRow(
                        title = "Keep Alive in Background",
                        subtitle = "Foreground service + keep WebView awake when switching apps",
                        checked = settings.keepAliveInBackground,
                        onCheckedChange = {
                            onUpdateSettings(settings.copy(keepAliveInBackground = it))
                        },
                    )
                    OutlinedButton(
                        onClick = onOpenBatterySettings,
                        border = BorderStroke(1.dp, SroColors.IceSecondary.copy(alpha = 0.55f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text("Battery Optimization Settings", color = SroColors.IceSecondary, fontSize = 12.sp)
                    }
                    SettingSwitchRow(
                        title = "Landscape Lock",
                        subtitle = "Keep Silkroad in widescreen sensor landscape",
                        checked = settings.orientationMode == OrientationMode.LANDSCAPE_LOCK,
                        onCheckedChange = { locked ->
                            onUpdateSettings(
                                settings.copy(
                                    orientationMode = if (locked) {
                                        OrientationMode.LANDSCAPE_LOCK
                                    } else {
                                        OrientationMode.AUTO
                                    },
                                ),
                            )
                        },
                    )
                    SettingSwitchRow(
                        title = "Immersive Fullscreen",
                        subtitle = "Hide Android status and navigation bars",
                        checked = settings.immersiveMode,
                        onCheckedChange = {
                            onUpdateSettings(settings.copy(immersiveMode = it))
                        },
                    )
                    SettingSwitchRow(
                        title = "Keep Screen Awake",
                        subtitle = "Prevent sleep during gameplay",
                        checked = settings.keepScreenOn,
                        onCheckedChange = {
                            onUpdateSettings(settings.copy(keepScreenOn = it))
                        },
                    )

                    HorizontalDivider(color = SroColors.SurfaceVariant)

                    SectionLabel("Server")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ServerPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = settings.serverPreset == preset,
                                onClick = { onLoadPreset(preset) },
                                label = { Text(preset.displayName, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SroColors.GoldPrimary.copy(alpha = 0.22f),
                                    selectedLabelColor = SroColors.GoldPrimary,
                                    labelColor = SroColors.TextMuted,
                                ),
                            )
                        }
                    }

                    if (settings.serverPreset == ServerPreset.CUSTOM) {
                        OutlinedTextField(
                            value = customUrlDraft,
                            onValueChange = onCustomUrlDraftChange,
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Server URL (https://... or local IP)") },
                            singleLine = true,
                            isError = customUrlError != null,
                            supportingText = customUrlError?.let { err -> { Text(err) } },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go,
                            ),
                            keyboardActions = KeyboardActions(onGo = { onConnectCustomUrl() }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = SroColors.GoldPrimary,
                                unfocusedBorderColor = SroColors.GoldDim,
                                focusedTextColor = SroColors.TextPrimary,
                                unfocusedTextColor = SroColors.TextPrimary,
                            ),
                        )
                        Button(
                            onClick = onConnectCustomUrl,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SroColors.GoldPrimary,
                                contentColor = SroColors.Background,
                            ),
                        ) {
                            Text("Connect", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    OutlinedButton(
                        onClick = onClearCache,
                        border = BorderStroke(1.dp, SroColors.GoldDim),
                    ) {
                        Text("Clear Web Cache (Keep Login)", color = SroColors.TextPrimary)
                    }

                    HorizontalDivider(color = SroColors.SurfaceVariant)

                    SectionLabel("WebGPU & Transport Diagnostics")
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SroColors.SurfaceVariant.copy(alpha = 0.55f),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            DiagnosticRow("Engine", diagnostics.engineInfo)
                            DiagnosticRow("WebGPU", diagnostics.webGpuStatus)
                            DiagnosticRow("WebTransport", diagnostics.webTransportStatus)
                            DiagnosticRow(
                                "Game Canvas",
                                if (diagnostics.canvasDetected) "Detected" else "Not on current page",
                            )
                            DiagnosticRow("Bot", diagnostics.botStatus)
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = onRunDiagnostics,
                                border = BorderStroke(1.dp, SroColors.IceSecondary.copy(alpha = 0.6f)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text("Run Check", color = SroColors.IceSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = SroColors.GoldPrimary,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
    )
}

@Composable
private fun CompactActionButton(
    label: String,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        border = BorderStroke(1.dp, SroColors.GoldDim),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(text = label, color = SroColors.TextPrimary, fontSize = 12.sp)
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = SroColors.TextPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = SroColors.TextMuted,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = SroColors.Background,
                checkedTrackColor = SroColors.GoldPrimary,
                uncheckedThumbColor = SroColors.TextMuted,
                uncheckedTrackColor = SroColors.SurfaceVariant,
            ),
        )
    }
}

@Composable
private fun DiagnosticRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = SroColors.TextMuted,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = SroColors.TextPrimary,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
