package com.opensro.mobile.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.opensro.core.bot.BotConfig
import com.opensro.core.bot.BotMode
import com.opensro.core.bot.BotRuntimeState
import com.opensro.core.bot.TownStage
import com.opensro.core.nav.SpotMatch
import com.opensro.core.nav.WorldDataCatalog
import com.opensro.core.protocol.TransportPhase
import com.opensro.core.protocol.WorldPoint
import com.opensro.core.world.WorldState
import com.opensro.core.world.WorldStateStore
import com.opensro.mobile.ui.theme.SroColors
import java.text.NumberFormat
import java.util.Locale

@Composable
fun MainDashboardScreen(
    worldState: WorldState,
    worldStore: WorldStateStore,
    botState: BotRuntimeState,
    catalog: WorldDataCatalog,
    onSelectEntity: (Long?) -> Unit,
    onAttackEntity: (Long) -> Unit,
    onWalkToPoint: (WorldPoint) -> Unit,
    onSetHuntCenterHere: () -> Unit,
    onToggleIncludeMonster: (String) -> Unit,
    onToggleExcludeMonster: (String) -> Unit,
    onClearFilter: () -> Unit,
    onSelectSpot: (SpotMatch) -> Unit,
    onFarmHere: (String) -> Unit,
    onStartGoldFarm: (SpotMatch, String?, Boolean, Boolean) -> Unit,
    onStartStopBot: () -> Unit,
    onStartTownTrip: () -> Unit,
    onUpdateBotConfig: ((BotConfig) -> BotConfig) -> Unit,
    onSendChat: (Int, String) -> Unit,
    onReconnect: () -> Unit,
    onLaunch3DMode: () -> Unit,
    onDisconnectToRoster: () -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val fmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val local = worldState.local
    val isBotRunning = botState.mode != BotMode.IDLE

    Scaffold(
        containerColor = SroColors.Background,
        topBar = {
            Surface(color = SroColors.Surface, tonalElevation = 2.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            val dotColor = when (worldState.phase) {
                                TransportPhase.IN_WORLD -> SroColors.Emerald
                                TransportPhase.DISCONNECTED -> SroColors.Crimson
                                else -> SroColors.Gold
                            }
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(dotColor),
                            )
                            Column {
                                Text(
                                    text = "${local.name.ifBlank { "Loading..." }} • Lv.${local.level}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SroColors.TextPrimary,
                                )
                                Text(
                                    text = "${fmt.format(local.gold)} Gold (+${fmt.format(worldState.diagnostics.sessionGoldDelta)})" +
                                        (worldState.diagnostics.lastPingMs?.let { " • ${it}ms" } ?: ""),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SroColors.Gold,
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedButton(
                                onClick = onLaunch3DMode,
                                border = BorderStroke(1.dp, SroColors.Border),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text("3D", color = SroColors.Azure, fontWeight = FontWeight.Bold)
                            }
                            IconButton(onClick = onDisconnectToRoster) {
                                Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = "Back to roster", tint = SroColors.Crimson)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            LinearProgressIndicator(
                                progress = { local.hpFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp),
                                color = SroColors.Crimson,
                                trackColor = SroColors.SurfaceElevated,
                            )
                            Text(
                                text = "HP ${fmt.format(local.hp)}/${fmt.format(local.maxHp)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SroColors.TextSecondary,
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            LinearProgressIndicator(
                                progress = { local.mpFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp),
                                color = SroColors.Azure,
                                trackColor = SroColors.SurfaceElevated,
                            )
                            Text(
                                text = "MP ${fmt.format(local.mp)}/${fmt.format(local.maxMp)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SroColors.TextSecondary,
                            )
                        }
                    }

                    // Live Bot Status & One-Tap Controls
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SroColors.SurfaceElevated, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            val stageSuffix = if (botState.townStage != TownStage.NONE) " (${botState.townStage.label})" else ""
                            Text(
                                text = "${botState.mode.label}$stageSuffix",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isBotRunning) SroColors.Emerald else SroColors.Gold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = botState.statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = SroColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = onStartTownTrip,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                border = BorderStroke(1.dp, SroColors.Border),
                            ) {
                                Text("Town", style = MaterialTheme.typography.labelMedium, color = SroColors.TextPrimary)
                            }
                            Button(
                                onClick = onStartStopBot,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isBotRunning) SroColors.Crimson else SroColors.Emerald,
                                ),
                            ) {
                                Icon(
                                    imageVector = if (isBotRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (isBotRunning) " Stop Bot" else " Start Bot",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    if (worldState.phase == TransportPhase.DISCONNECTED) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SroColors.Crimson.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = worldState.phaseDetail,
                                style = MaterialTheme.typography.bodySmall,
                                color = SroColors.Crimson,
                                modifier = Modifier.weight(1f),
                            )
                            Button(onClick = onReconnect) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(" Reconnect")
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = SroColors.Surface) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Rounded.MyLocation, contentDescription = "Radar") },
                    label = { Text("Radar") },
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Rounded.Explore, contentDescription = "Farm Spots") },
                    label = { Text("Farm") },
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Rounded.Tune, contentDescription = "Bot Config") },
                    label = { Text("Bot") },
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Rounded.Person, contentDescription = "Character") },
                    label = { Text("Char") },
                )
                NavigationBarItem(
                    selected = selectedTab == 4,
                    onClick = { selectedTab = 4 },
                    icon = { Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = "Logs") },
                    label = { Text("Logs") },
                )
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when (selectedTab) {
                0 -> RadarTab(
                    worldState = worldState,
                    botState = botState,
                    catalog = catalog,
                    onSelectEntity = onSelectEntity,
                    onAttackEntity = onAttackEntity,
                    onWalkToPoint = onWalkToPoint,
                    onSetHuntCenterHere = onSetHuntCenterHere,
                    onFarmHere = onFarmHere,
                    onToggleIncludeMonster = onToggleIncludeMonster,
                    onToggleExcludeMonster = onToggleExcludeMonster,
                )
                1 -> FarmSpotsTab(
                    worldState = worldState,
                    worldStore = worldStore,
                    botState = botState,
                    catalog = catalog,
                    onToggleIncludeMonster = onToggleIncludeMonster,
                    onToggleExcludeMonster = onToggleExcludeMonster,
                    onClearFilter = onClearFilter,
                    onSelectSpot = onSelectSpot,
                    onFarmHere = onFarmHere,
                    onStartGoldFarm = onStartGoldFarm,
                )
                2 -> BotConfigTab(
                    worldState = worldState,
                    botState = botState,
                    onUpdateConfig = onUpdateBotConfig,
                )
                3 -> CharacterTab(worldState = worldState)
                else -> LogsTab(
                    worldState = worldState,
                    onSendChat = onSendChat,
                )
            }
        }
    }
}