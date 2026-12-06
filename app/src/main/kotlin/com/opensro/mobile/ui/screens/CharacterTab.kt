package com.opensro.mobile.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import com.opensro.core.world.WorldState
import com.opensro.mobile.ui.theme.SroColors
import java.text.NumberFormat
import java.util.Locale

@Composable
fun CharacterTab(worldState: WorldState) {
    var section by remember { mutableIntStateOf(0) } // 0 = Inventory, 1 = Skills
    val local = worldState.local
    val fmt = remember { NumberFormat.getNumberInstance(Locale.US) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = SroColors.Surface),
            border = BorderStroke(1.dp, SroColors.Border),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "${local.name} • Lv.${local.level}/${local.maxLevel}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = SroColors.Gold,
                )
                Text(
                    text = "HP ${fmt.format(local.hp)}/${fmt.format(local.maxHp)} • MP ${fmt.format(local.mp)}/${fmt.format(local.maxMp)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SroColors.TextPrimary,
                )
                Text(
                    text = "Gold: ${fmt.format(local.gold)} (Session +${fmt.format(worldState.diagnostics.sessionGoldDelta)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = SroColors.Gold,
                )
                Text(
                    text = "SP: ${fmt.format(local.skillPoints)} • Stat Pts: ${local.statPoints} • Kills: ${worldState.diagnostics.kills} • Free Bag: ${worldState.freeBagSlots}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SroColors.TextSecondary,
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = section == 0,
                onClick = { section = 0 },
                label = { Text("Inventory (${worldState.inventory.size})") },
            )
            FilterChip(
                selected = section == 1,
                onClick = { section = 1 },
                label = { Text("Learned Skills (${worldState.skills.size})") },
            )
        }

        if (section == 0) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(worldState.inventory, key = { idx, item -> "${item.slot}_$idx" }) { _, item ->
                    val slotTag = if (item.slot < worldState.equipmentCount) "Worn #${item.slot}" else "Bag #${item.slot - worldState.equipmentCount + 1}"
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SroColors.Surface),
                        border = BorderStroke(1.dp, SroColors.Border),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = buildString {
                                        append(item.name)
                                        if (item.plus > 0) append(" (+${item.plus})")
                                        if (item.summonName != null) append(" [${item.summonName}]")
                                    },
                                    fontWeight = FontWeight.Medium,
                                    color = SroColors.TextPrimary,
                                )
                                Text(
                                    text = slotTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SroColors.TextSecondary,
                                )
                            }
                            if (item.quantity > 1) {
                                Text(
                                    text = "x${item.quantity}",
                                    fontWeight = FontWeight.Bold,
                                    color = SroColors.Gold,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(worldState.skills, key = { idx, skill -> "${skill.id}_$idx" }) { _, skill ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SroColors.Surface),
                        border = BorderStroke(1.dp, SroColors.Border),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${skill.name} (Lv.${skill.level})",
                                    fontWeight = FontWeight.Medium,
                                    color = SroColors.TextPrimary,
                                )
                                Text(
                                    text = buildString {
                                        append(if (skill.passive) "Passive" else if (skill.targetRequired) "Targeted" else "Buff/Self")
                                        if (skill.mpCost > 0) append(" • MP ${skill.mpCost}")
                                        if (skill.cooldownMs > 0) append(" • CD ${skill.cooldownMs / 1000.0}s")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SroColors.TextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
