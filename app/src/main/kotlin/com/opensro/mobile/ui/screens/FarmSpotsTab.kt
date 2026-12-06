package com.opensro.mobile.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.opensro.core.bot.BotRuntimeState
import com.opensro.core.nav.SpotMatch
import com.opensro.core.nav.WorldDataCatalog
import com.opensro.core.world.NearbyMonsterSummary
import com.opensro.core.world.WorldState
import com.opensro.core.world.WorldStateStore
import com.opensro.mobile.ui.theme.SroColors
import kotlin.math.roundToInt

@Composable
fun FarmSpotsTab(
    worldState: WorldState,
    worldStore: WorldStateStore,
    botState: BotRuntimeState,
    catalog: WorldDataCatalog,
    onToggleIncludeMonster: (String) -> Unit,
    onToggleExcludeMonster: (String) -> Unit,
    onClearFilter: () -> Unit,
    onSelectSpot: (SpotMatch) -> Unit,
) {
    var subTab by remember { mutableIntStateOf(0) } // 0 = Nearby Mobs, 1 = Lower-Level Spots
    var targetLevel by remember(worldState.local.level) {
        mutableIntStateOf((worldState.local.level - 15).coerceIn(1, 88))
    }
    var townFilter by remember { mutableStateOf("ALL") }

    val nearbyMobs: List<NearbyMonsterSummary> = remember(worldState.entities) {
        worldStore.nearbyMonstersGrouped()
    }

    val spotMatches: List<SpotMatch> = remember(targetLevel, townFilter, worldState.local.point) {
        catalog.findSpots(
            targetLevel = targetLevel,
            townKey = townFilter,
            playerPoint = worldState.local.point,
            limit = 25,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = subTab == 0,
                onClick = { subTab = 0 },
                label = { Text("Nearby Mobs (${nearbyMobs.size})") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = SroColors.Gold.copy(alpha = 0.2f),
                    selectedLabelColor = SroColors.Gold,
                ),
            )
            FilterChip(
                selected = subTab == 1,
                onClick = { subTab = 1 },
                label = { Text("Lower-Level Spots (1–88)") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = SroColors.Gold.copy(alpha = 0.2f),
                    selectedLabelColor = SroColors.Gold,
                ),
            )
            if (!botState.config.monsterFilter.isEmpty) {
                OutlinedButton(onClick = onClearFilter) {
                    Text("Clear Filter", color = SroColors.Crimson)
                }
            }
        }

        if (subTab == 0) {
            if (nearbyMobs.isEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SroColors.Surface),
                    border = BorderStroke(1.dp, SroColors.Border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No live monsters in nearby sectors right now. Walk outside town to populate monsters.",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = SroColors.TextSecondary,
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(nearbyMobs, key = { it.name }) { mob ->
                        val isOnly = botState.config.monsterFilter.includeNames.any { it.equals(mob.name, ignoreCase = true) }
                        val isSkip = botState.config.monsterFilter.excludeNames.any { it.equals(mob.name, ignoreCase = true) }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = SroColors.Surface),
                            border = BorderStroke(1.dp, if (isOnly) SroColors.Gold else SroColors.Border),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${mob.name} (Lv.${mob.level})",
                                        fontWeight = FontWeight.SemiBold,
                                        color = SroColors.TextPrimary,
                                    )
                                    Text(
                                        text = "${mob.count} nearby • closest ${mob.minDistanceMeters.toInt()}m",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SroColors.TextSecondary,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = { onToggleIncludeMonster(mob.name) }) {
                                        Text(
                                            text = if (isOnly) "Only ✓" else "Only",
                                            color = if (isOnly) SroColors.Gold else SroColors.TextPrimary,
                                        )
                                    }
                                    OutlinedButton(onClick = { onToggleExcludeMonster(mob.name) }) {
                                        Text(
                                            text = if (isSkip) "Skip ✓" else "Skip",
                                            color = if (isSkip) SroColors.Crimson else SroColors.TextPrimary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Card(
                colors = CardDefaults.cardColors(containerColor = SroColors.Surface),
                border = BorderStroke(1.dp, SroColors.Border),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Target Monster Level: Lv.$targetLevel", fontWeight = FontWeight.Bold, color = SroColors.Gold)
                        Text("Your Lv.${worldState.local.level}", style = MaterialTheme.typography.bodySmall, color = SroColors.TextSecondary)
                    }
                    Slider(
                        value = targetLevel.toFloat(),
                        onValueChange = { targetLevel = it.roundToInt().coerceIn(1, 88) },
                        valueRange = 1f..88f,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(10, 20, 30).forEach { delta ->
                            val lvl = (worldState.local.level - delta).coerceIn(1, 88)
                            FilterChip(
                                selected = targetLevel == lvl,
                                onClick = { targetLevel = lvl },
                                label = { Text("-$delta (Lv.$lvl)") },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf("ALL" to "All Towns", "CH" to "Jangan", "WC" to "Donwhang", "KT" to "Hotan", "EU" to "Const.", "CA" to "Samarkand")
                            .forEach { (key, label) ->
                                FilterChip(
                                    selected = townFilter == key,
                                    onClick = { townFilter = key },
                                    label = { Text(label) },
                                )
                            }
                    }
                }
            }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(spotMatches) { match ->
                    val isSelected = botState.selectedSpot == match
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SroColors.Surface),
                        border = BorderStroke(1.dp, if (isSelected) SroColors.Gold else SroColors.Border),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Lv.${match.spot.minLevel}–${match.spot.maxLevel} Spot • ${match.nearestTownName}",
                                    fontWeight = FontWeight.SemiBold,
                                    color = SroColors.TextPrimary,
                                )
                                Text(
                                    text = "${match.spot.spawnCount} spawns • ${match.distanceFromTownMeters.toInt()}m from town" +
                                        (match.distanceFromPlayerMeters?.let { " • ${it.toInt()}m away" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SroColors.TextSecondary,
                                )
                            }
                            Button(onClick = { onSelectSpot(match) }) {
                                Text(if (isSelected) "Selected" else "Pin Spot")
                            }
                        }
                    }
                }
            }
        }
    }
}
