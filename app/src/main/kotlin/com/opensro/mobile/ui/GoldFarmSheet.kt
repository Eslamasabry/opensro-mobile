package com.opensro.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.opensro.mobile.model.BotActionFeedback
import com.opensro.mobile.model.BotLiveStatus
import com.opensro.mobile.model.FarmSpotInfo
import com.opensro.mobile.model.FarmTownOption
import com.opensro.mobile.model.NearbyMobInfo
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GoldFarmSheet(
    status: BotLiveStatus?,
    nearbyMobs: List<NearbyMobInfo>,
    spots: List<FarmSpotInfo>,
    targetLevel: Int,
    selectedTown: FarmTownOption,
    mobFilterDraft: String,
    sellGear: Boolean,
    limitLevelBand: Boolean,
    feedback: BotActionFeedback?,
    isRefreshing: Boolean,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onTargetLevelChange: (Int) -> Unit,
    onTownSelected: (FarmTownOption) -> Unit,
    onMobFilterDraftChange: (String) -> Unit,
    onSellGearChange: (Boolean) -> Unit,
    onLimitLevelBandChange: (Boolean) -> Unit,
    onWalkAndFarmSpot: (FarmSpotInfo) -> Unit,
    onToggleIncludeMob: (String) -> Unit,
    onToggleExcludeMob: (String) -> Unit,
    onFarmHereForMob: (String) -> Unit,
    onClearMobFilter: () -> Unit,
    onStartBot: () -> Unit,
    onStopBot: () -> Unit,
    onGoToTown: () -> Unit,
    onOpenNixPanel: () -> Unit,
) {
    val scrimInteraction = remember { MutableInteractionSource() }
    val panelInteraction = remember { MutableInteractionSource() }
    var selectedTab by remember { mutableIntStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.58f))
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
                .widthIn(max = 460.dp)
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
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Gold Farm & Monsters",
                            style = MaterialTheme.typography.titleMedium,
                            color = SroColors.GoldPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                        val subtitle = when {
                            status == null -> "Reading live bot state…"
                            !status.inWorld -> "Not in world yet — log into a character first"
                            else -> buildString {
                                append(status.charName.ifBlank { "Character" })
                                if (status.level > 0) append(" · Lv.${status.level}")
                                append(" · Bag ${status.freeBag} free")
                                append(" · ${status.stateText}")
                            }
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = SroColors.TextMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = onRefresh,
                            enabled = !isRefreshing,
                        ) {
                            Text(
                                text = if (isRefreshing) "…" else "↻",
                                color = SroColors.GoldPrimary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        TextButton(onClick = onDismiss) {
                            Text("Close", color = SroColors.IceSecondary)
                        }
                    }
                }

                HorizontalDivider(color = SroColors.SurfaceVariant)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FarmCompactButton("▶ Start (F8)", onClick = onStartBot, highlight = true)
                        FarmCompactButton("⏹ Stop", onClick = onStopBot)
                        FarmCompactButton("🏠 Town Trip", onClick = onGoToTown)
                        FarmCompactButton("⚙ NIX Panel", onClick = onOpenNixPanel)
                    }

                    if (feedback != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (feedback.ok) {
                                SroColors.GoldPrimary.copy(alpha = 0.16f)
                            } else {
                                SroColors.Danger.copy(alpha = 0.18f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (feedback.ok) SroColors.GoldDim else SroColors.Danger,
                            ),
                        ) {
                            Text(
                                text = feedback.message,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (feedback.ok) SroColors.TextPrimary else SroColors.Danger,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            label = { Text("Lower-Level Spots", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SroColors.GoldPrimary.copy(alpha = 0.24f),
                                selectedLabelColor = SroColors.GoldPrimary,
                                labelColor = SroColors.TextMuted,
                            ),
                        )
                        FilterChip(
                            selected = selectedTab == 1,
                            onClick = {
                                selectedTab = 1
                                onRefresh()
                            },
                            label = {
                                val countLabel = if (nearbyMobs.isNotEmpty()) " (${nearbyMobs.size})" else ""
                                Text("Nearby Mobs$countLabel", fontSize = 12.sp)
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SroColors.GoldPrimary.copy(alpha = 0.24f),
                                selectedLabelColor = SroColors.GoldPrimary,
                                labelColor = SroColors.TextMuted,
                            ),
                        )
                    }

                    if (selectedTab == 0) {
                        SpotsFarmTab(
                            status = status,
                            spots = spots,
                            targetLevel = targetLevel,
                            selectedTown = selectedTown,
                            mobFilterDraft = mobFilterDraft,
                            sellGear = sellGear,
                            limitLevelBand = limitLevelBand,
                            onTargetLevelChange = onTargetLevelChange,
                            onTownSelected = onTownSelected,
                            onMobFilterDraftChange = onMobFilterDraftChange,
                            onSellGearChange = onSellGearChange,
                            onLimitLevelBandChange = onLimitLevelBandChange,
                            onWalkAndFarmSpot = onWalkAndFarmSpot,
                        )
                    } else {
                        NearbyMobsTab(
                            status = status,
                            nearbyMobs = nearbyMobs,
                            onToggleIncludeMob = onToggleIncludeMob,
                            onToggleExcludeMob = onToggleExcludeMob,
                            onFarmHereForMob = onFarmHereForMob,
                            onClearMobFilter = onClearMobFilter,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpotsFarmTab(
    status: BotLiveStatus?,
    spots: List<FarmSpotInfo>,
    targetLevel: Int,
    selectedTown: FarmTownOption,
    mobFilterDraft: String,
    sellGear: Boolean,
    limitLevelBand: Boolean,
    onTargetLevelChange: (Int) -> Unit,
    onTownSelected: (FarmTownOption) -> Unit,
    onMobFilterDraftChange: (String) -> Unit,
    onSellGearChange: (Boolean) -> Unit,
    onLimitLevelBandChange: (Boolean) -> Unit,
    onWalkAndFarmSpot: (FarmSpotInfo) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = SroColors.SurfaceVariant.copy(alpha = 0.55f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Saved Spot: ${status?.spotSummary ?: "Unknown"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SroColors.TextPrimary,
                    fontWeight = FontWeight.Medium,
                )
                val includeText = status?.huntInclude
                if (!includeText.isNullOrBlank()) {
                    Text(
                        text = "Only hunting: $includeText",
                        style = MaterialTheme.typography.labelSmall,
                        color = SroColors.GoldPrimary,
                    )
                }
            }
        }

        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Target Monster Level",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SroColors.TextPrimary,
                )
                Text(
                    text = "Lv.$targetLevel",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SroColors.GoldPrimary,
                    fontWeight = FontWeight.Bold,
                )
            }
            Slider(
                value = targetLevel.coerceIn(1, 88).toFloat(),
                onValueChange = { onTargetLevelChange(it.roundToInt().coerceIn(1, 88)) },
                valueRange = 1f..88f,
                colors = SliderDefaults.colors(
                    thumbColor = SroColors.GoldPrimary,
                    activeTrackColor = SroColors.GoldPrimary,
                    inactiveTrackColor = SroColors.SurfaceVariant,
                ),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val charLv = status?.level ?: 0
                if (charLv > 5) {
                    listOf(10, 20, 30).forEach { delta ->
                        val lv = (charLv - delta).coerceIn(1, 88)
                        FarmCompactButton("-$delta (Lv.$lv)") { onTargetLevelChange(lv) }
                    }
                }
                listOf(15, 25, 35, 45, 55, 65).forEach { lv ->
                    FarmCompactButton("Lv $lv", highlight = targetLevel == lv) {
                        onTargetLevelChange(lv)
                    }
                }
            }
        }

        Text(
            text = "TOWN AREA",
            style = MaterialTheme.typography.labelMedium,
            color = SroColors.GoldPrimary,
            fontWeight = FontWeight.Bold,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FarmTownOption.entries.forEach { town ->
                FilterChip(
                    selected = selectedTown == town,
                    onClick = { onTownSelected(town) },
                    label = { Text(town.label, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SroColors.GoldPrimary.copy(alpha = 0.22f),
                        selectedLabelColor = SroColors.GoldPrimary,
                        labelColor = SroColors.TextMuted,
                    ),
                )
            }
        }

        OutlinedTextField(
            value = mobFilterDraft,
            onValueChange = onMobFilterDraftChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Only hunt mob name (optional)") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = SroColors.GoldPrimary,
                unfocusedBorderColor = SroColors.GoldDim,
                focusedTextColor = SroColors.TextPrimary,
                unfocusedTextColor = SroColors.TextPrimary,
            ),
        )

        FarmToggleRow(
            title = "Auto-sell ordinary gear for gold",
            subtitle = "Sells normal/magic drops in town; keeps SoX & stones",
            checked = sellGear,
            onCheckedChange = onSellGearChange,
        )
        FarmToggleRow(
            title = "Stay within ±4 mob levels",
            subtitle = "Avoids accidentally pulling much higher mobs nearby",
            checked = limitLevelBand,
            onCheckedChange = onLimitLevelBandChange,
        )

        Text(
            text = "BEST FARMING SPOTS",
            style = MaterialTheme.typography.labelMedium,
            color = SroColors.GoldPrimary,
            fontWeight = FontWeight.Bold,
        )

        if (spots.isEmpty()) {
            Text(
                text = "No spots loaded yet. Make sure you are logged into a character and tap ↻ to refresh.",
                style = MaterialTheme.typography.bodySmall,
                color = SroColors.TextMuted,
            )
        } else {
            spots.forEach { spot ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SroColors.SurfaceVariant.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, SroColors.GoldDim.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Lv.${spot.level} (${spot.minLevel}–${spot.maxLevel}) · ${spot.townName}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SroColors.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            val distText = if (spot.distM >= 0) " · ${spot.distM}m away" else ""
                            Text(
                                text = "${spot.spawns} spawn points$distText",
                                style = MaterialTheme.typography.bodySmall,
                                color = SroColors.TextMuted,
                            )
                        }
                        Button(
                            onClick = { onWalkAndFarmSpot(spot) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SroColors.GoldPrimary,
                                contentColor = SroColors.Background,
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text("Walk & Farm", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NearbyMobsTab(
    status: BotLiveStatus?,
    nearbyMobs: List<NearbyMobInfo>,
    onToggleIncludeMob: (String) -> Unit,
    onToggleExcludeMob: (String) -> Unit,
    onFarmHereForMob: (String) -> Unit,
    onClearMobFilter: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = SroColors.SurfaceVariant.copy(alpha = 0.55f),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    val onlyText = status?.huntInclude?.takeIf { it.isNotBlank() } ?: "Any mob"
                    val skipText = status?.huntExclude?.takeIf { it.isNotBlank() } ?: "None"
                    Text(
                        text = "Only: $onlyText",
                        style = MaterialTheme.typography.bodySmall,
                        color = SroColors.GoldPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Skip: $skipText",
                        style = MaterialTheme.typography.labelSmall,
                        color = SroColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = onClearMobFilter,
                    border = BorderStroke(1.dp, SroColors.IceSecondary.copy(alpha = 0.6f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text("Clear", color = SroColors.IceSecondary, fontSize = 11.sp)
                }
            }
        }

        if (nearbyMobs.isEmpty()) {
            Text(
                text = "No monsters in range right now. Switch to Lower-Level Spots to walk out of town to a monster spawn.",
                style = MaterialTheme.typography.bodySmall,
                color = SroColors.TextMuted,
            )
        } else {
            nearbyMobs.forEach { mob ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SroColors.SurfaceVariant.copy(alpha = 0.72f),
                    border = BorderStroke(
                        1.dp,
                        when {
                            mob.included -> SroColors.GoldPrimary
                            mob.excluded -> SroColors.Danger
                            else -> SroColors.GoldDim.copy(alpha = 0.45f)
                        },
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${mob.name} · Lv.${mob.level}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SroColors.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${mob.count}x · ${mob.minDistM}m",
                                style = MaterialTheme.typography.bodySmall,
                                color = SroColors.IceSecondary,
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FarmCompactButton(
                                label = if (mob.included) "Only ✓" else "Only",
                                highlight = mob.included,
                                onClick = { onToggleIncludeMob(mob.name) },
                            )
                            FarmCompactButton(
                                label = if (mob.excluded) "Skip ✓" else "Skip",
                                danger = mob.excluded,
                                onClick = { onToggleExcludeMob(mob.name) },
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Button(
                                onClick = { onFarmHereForMob(mob.name) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SroColors.GoldPrimary,
                                    contentColor = SroColors.Background,
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text("Farm Here", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FarmCompactButton(
    label: String,
    highlight: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val borderColor = when {
        danger -> SroColors.Danger
        highlight -> SroColors.GoldPrimary
        else -> SroColors.GoldDim.copy(alpha = 0.7f)
    }
    val textColor = when {
        danger -> SroColors.Danger
        highlight -> SroColors.GoldPrimary
        else -> SroColors.TextPrimary
    }
    OutlinedButton(
        onClick = onClick,
        border = BorderStroke(1.dp, borderColor),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(text = label, color = textColor, fontSize = 11.sp)
    }
}

@Composable
private fun FarmToggleRow(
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
