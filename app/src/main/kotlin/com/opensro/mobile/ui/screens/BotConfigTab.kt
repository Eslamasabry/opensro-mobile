package com.opensro.mobile.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.opensro.core.bot.BotConfig
import com.opensro.core.bot.BotRuntimeState
import com.opensro.core.world.WorldState
import com.opensro.mobile.ui.theme.SroColors
import kotlin.math.roundToInt

@Composable
fun BotConfigTab(
    worldState: WorldState,
    botState: BotRuntimeState,
    onUpdateConfig: ((BotConfig) -> BotConfig) -> Unit,
) {
    val cfg = botState.config
    var skillAssignMode by remember { mutableIntStateOf(0) } // 0 = Attack, 1 = Buff, 2 = Imbue
    val learnedActiveSkills = remember(worldState.skills) {
        worldState.skills.filter { !it.passive && !it.basicAttack }
    }
    val pickupPets = remember(worldState.cosPets) {
        worldState.cosPets.values.filter { it.isPickupPet }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Combat & Skills
        ConfigSectionCard(title = "Combat & Skills") {
            Text(
                text = "Hunt Radius: ${cfg.huntRadiusMeters}m",
                style = MaterialTheme.typography.bodySmall,
                color = SroColors.TextPrimary,
            )
            Slider(
                value = cfg.huntRadiusMeters.toFloat(),
                onValueChange = { v -> onUpdateConfig { it.copy(huntRadiusMeters = v.roundToInt().coerceIn(20, 120)) } },
                valueRange = 20f..120f,
            )

            Text(
                text = "Skill Assignment Mode (tap learned skills below):",
                style = MaterialTheme.typography.labelMedium,
                color = SroColors.TextSecondary,
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    0 to "Attack (${cfg.attackSkillIds.size})",
                    1 to "Buff (${cfg.buffSkillIds.size})",
                    2 to if (cfg.imbueSkillId != null) "Imbue (1)" else "Imbue (0)",
                ).forEach { (idx, label) ->
                    FilterChip(
                        selected = skillAssignMode == idx,
                        onClick = { skillAssignMode = idx },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SroColors.Gold.copy(alpha = 0.22f),
                            selectedLabelColor = SroColors.Gold,
                        ),
                    )
                }
            }

            if (learnedActiveSkills.isEmpty()) {
                Text(
                    text = "No learned active skills loaded yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SroColors.TextSecondary,
                )
            } else {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    learnedActiveSkills.forEach { skill ->
                        val isAtk = cfg.attackSkillIds.contains(skill.id)
                        val isBuff = cfg.buffSkillIds.contains(skill.id)
                        val isImbue = cfg.imbueSkillId == skill.id
                        val tag = when {
                            isImbue -> " [Imbue]"
                            isAtk -> " [Atk]"
                            isBuff -> " [Buff]"
                            else -> ""
                        }
                        val selected = when (skillAssignMode) {
                            0 -> isAtk
                            1 -> isBuff
                            else -> isImbue
                        }
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onUpdateConfig { cur ->
                                    when (skillAssignMode) {
                                        0 -> {
                                            val next = if (cur.attackSkillIds.contains(skill.id)) {
                                                cur.attackSkillIds - skill.id
                                            } else {
                                                cur.attackSkillIds + skill.id
                                            }
                                            cur.copy(attackSkillIds = next)
                                        }
                                        1 -> {
                                            val next = if (cur.buffSkillIds.contains(skill.id)) {
                                                cur.buffSkillIds - skill.id
                                            } else {
                                                cur.buffSkillIds + skill.id
                                            }
                                            cur.copy(buffSkillIds = next)
                                        }
                                        else -> cur.copy(
                                            imbueSkillId = if (cur.imbueSkillId == skill.id) null else skill.id,
                                        )
                                    }
                                }
                            },
                            label = { Text("${skill.name}$tag") },
                        )
                    }
                }
            }

            ToggleRow("Normal Attack Fallback", cfg.useNormalAttackFallback) { checked ->
                onUpdateConfig { it.copy(useNormalAttackFallback = checked) }
            }
            ToggleRow("Auto Berserk (5 Beads)", cfg.useBerserk) { checked ->
                onUpdateConfig { it.copy(useBerserk = checked) }
            }

            Text(
                text = "Monster Rarities:",
                style = MaterialTheme.typography.labelMedium,
                color = SroColors.TextSecondary,
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = cfg.allowNormal,
                    onClick = { onUpdateConfig { it.copy(allowNormal = !it.allowNormal) } },
                    label = { Text("Normal") },
                )
                FilterChip(
                    selected = cfg.allowChampion,
                    onClick = { onUpdateConfig { it.copy(allowChampion = !it.allowChampion) } },
                    label = { Text("Champion") },
                )
                FilterChip(
                    selected = cfg.allowGiant,
                    onClick = { onUpdateConfig { it.copy(allowGiant = !it.allowGiant) } },
                    label = { Text("Giant") },
                )
                FilterChip(
                    selected = cfg.allowPartyMobs,
                    onClick = { onUpdateConfig { it.copy(allowPartyMobs = !it.allowPartyMobs) } },
                    label = { Text("Party") },
                )
                FilterChip(
                    selected = cfg.allowUnique,
                    onClick = { onUpdateConfig { it.copy(allowUnique = !it.allowUnique) } },
                    label = { Text("Unique") },
                )
            }
        }

        // 2. Survival & Potions
        ConfigSectionCard(title = "Survival & Potions") {
            ToggleRow("Auto HP / MP / Vigor Potions", cfg.autoPotions) { v ->
                onUpdateConfig { it.copy(autoPotions = v) }
            }
            ToggleRow("Auto Cure Abnormal (Pills)", cfg.autoPillAbnormal) { v ->
                onUpdateConfig { it.copy(autoPillAbnormal = v) }
            }
            ToggleRow("Auto Revive on Death", cfg.autoRevive) { v ->
                onUpdateConfig { it.copy(autoRevive = v) }
            }

            Text("HP Potion Threshold: ${cfg.hpThresholdPct}%", style = MaterialTheme.typography.bodySmall, color = SroColors.TextPrimary)
            Slider(
                value = cfg.hpThresholdPct.toFloat(),
                onValueChange = { v -> onUpdateConfig { it.copy(hpThresholdPct = v.roundToInt().coerceIn(20, 90)) } },
                valueRange = 20f..90f,
            )

            Text("MP Potion Threshold: ${cfg.mpThresholdPct}%", style = MaterialTheme.typography.bodySmall, color = SroColors.TextPrimary)
            Slider(
                value = cfg.mpThresholdPct.toFloat(),
                onValueChange = { v -> onUpdateConfig { it.copy(mpThresholdPct = v.roundToInt().coerceIn(15, 85)) } },
                valueRange = 15f..85f,
            )

            Text("Vigor Potion Threshold: ${cfg.vigorThresholdPct}%", style = MaterialTheme.typography.bodySmall, color = SroColors.TextPrimary)
            Slider(
                value = cfg.vigorThresholdPct.toFloat(),
                onValueChange = { v -> onUpdateConfig { it.copy(vigorThresholdPct = v.roundToInt().coerceIn(15, 75)) } },
                valueRange = 15f..75f,
            )
        }

        // 3. Loot & Pet
        ConfigSectionCard(title = "Loot & Pickup Pet") {
            val petSummary = if (pickupPets.isEmpty()) {
                "No pickup pet currently summoned (character will loot between kills)."
            } else {
                val aliveCount = pickupPets.count { it.alive }
                "Active Pickup Pet: ${pickupPets.first().name} ($aliveCount/${pickupPets.size} alive)"
            }
            Text(petSummary, style = MaterialTheme.typography.bodySmall, color = SroColors.Gold)

            ToggleRow("Auto Loot Drops", cfg.autoLoot) { v ->
                onUpdateConfig { it.copy(autoLoot = v) }
            }
            ToggleRow("Prefer Summoned Pickup Pet", cfg.preferPickupPet) { v ->
                onUpdateConfig { it.copy(preferPickupPet = v) }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = cfg.lootGold,
                    onClick = { onUpdateConfig { it.copy(lootGold = !it.lootGold) } },
                    label = { Text("Gold") },
                )
                FilterChip(
                    selected = cfg.lootEquipment,
                    onClick = { onUpdateConfig { it.copy(lootEquipment = !it.lootEquipment) } },
                    label = { Text("Gear") },
                )
                FilterChip(
                    selected = cfg.lootAlchemy,
                    onClick = { onUpdateConfig { it.copy(lootAlchemy = !it.lootAlchemy) } },
                    label = { Text("Alchemy") },
                )
                FilterChip(
                    selected = cfg.lootPotions,
                    onClick = { onUpdateConfig { it.copy(lootPotions = !it.lootPotions) } },
                    label = { Text("Potions") },
                )
                FilterChip(
                    selected = cfg.lootOther,
                    onClick = { onUpdateConfig { it.copy(lootOther = !it.lootOther) } },
                    label = { Text("Other") },
                )
            }
        }

        // 4. Town Trips & Auto-Reconnect
        ConfigSectionCard(title = "Town Trips & Auto-Reconnect") {
            ToggleRow("Auto Return to Town (Sell/Store/Buy)", cfg.autoTownTrip) { v ->
                onUpdateConfig { it.copy(autoTownTrip = v) }
            }
            ToggleRow("Sell +0 Non-Rare Gear to Smith", cfg.sellOrdinaryGear) { v ->
                onUpdateConfig { it.copy(sellOrdinaryGear = v) }
            }
            ToggleRow("Deposit SoX & Elixirs in Storage", cfg.storeSoxAndElixirs) { v ->
                onUpdateConfig { it.copy(storeSoxAndElixirs = v) }
            }
            ToggleRow("Repair Equipped Gear at Smith", cfg.repairEquipment) { v ->
                onUpdateConfig { it.copy(repairEquipment = v) }
            }
            ToggleRow("Auto-Reconnect & Resume Session", cfg.autoReconnect) { v ->
                onUpdateConfig { it.copy(autoReconnect = v) }
            }

            Text("Home Town for Restock:", style = MaterialTheme.typography.labelMedium, color = SroColors.TextSecondary)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    null to "Auto",
                    "CH" to "Jangan",
                    "WC" to "Donwhang",
                    "KT" to "Hotan",
                    "EU" to "Const.",
                    "CA" to "Samarkand",
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = cfg.homeTownKey == key,
                        onClick = { onUpdateConfig { it.copy(homeTownKey = key) } },
                        label = { Text(label) },
                    )
                }
            }

            Text("Town Trigger Min Free Slots: ${cfg.minFreeBagSlots}", style = MaterialTheme.typography.bodySmall, color = SroColors.TextPrimary)
            Slider(
                value = cfg.minFreeBagSlots.toFloat(),
                onValueChange = { v -> onUpdateConfig { it.copy(minFreeBagSlots = v.roundToInt().coerceIn(1, 12)) } },
                valueRange = 1f..12f,
            )

            Text("Restock Target HP Pots: ${cfg.targetHpPotions}", style = MaterialTheme.typography.bodySmall, color = SroColors.TextPrimary)
            Slider(
                value = cfg.targetHpPotions.toFloat(),
                onValueChange = { v -> onUpdateConfig { it.copy(targetHpPotions = v.roundToInt().coerceIn(20, 300)) } },
                valueRange = 20f..300f,
            )

            Text("Restock Target MP Pots: ${cfg.targetMpPotions}", style = MaterialTheme.typography.bodySmall, color = SroColors.TextPrimary)
            Slider(
                value = cfg.targetMpPotions.toFloat(),
                onValueChange = { v -> onUpdateConfig { it.copy(targetMpPotions = v.roundToInt().coerceIn(20, 300)) } },
                valueRange = 20f..300f,
            )

            Text("Restock Return Scrolls: ${cfg.targetReturnScrolls}", style = MaterialTheme.typography.bodySmall, color = SroColors.TextPrimary)
            Slider(
                value = cfg.targetReturnScrolls.toFloat(),
                onValueChange = { v -> onUpdateConfig { it.copy(targetReturnScrolls = v.roundToInt().coerceIn(1, 20)) } },
                valueRange = 1f..20f,
            )
        }
    }
}

@Composable
private fun ConfigSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SroColors.Surface),
        border = BorderStroke(1.dp, SroColors.Border),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = SroColors.Gold,
            )
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = SroColors.TextPrimary,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}