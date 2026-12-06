package com.opensro.mobile.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.opensro.core.protocol.CharacterSummary
import com.opensro.mobile.session.AppUiState
import com.opensro.mobile.ui.theme.SroColors
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CharacterSelectScreen(
    uiState: AppUiState,
    onRefreshRoster: () -> Unit,
    onEnterCharacter: (CharacterSummary) -> Unit,
    onLaunch3DMode: () -> Unit,
    onLogout: () -> Unit,
) {
    Scaffold(
        containerColor = SroColors.Background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SroColors.Surface),
                title = {
                    Column {
                        Text(
                            text = "Select Character",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = uiState.session?.nativeServerName ?: uiState.selectedServerId,
                            style = MaterialTheme.typography.bodySmall,
                            color = SroColors.TextSecondary,
                        )
                    }
                },
                actions = {
                    OutlinedButton(
                        onClick = onLaunch3DMode,
                        border = BorderStroke(1.dp, SroColors.Border),
                        modifier = Modifier.padding(end = 4.dp),
                    ) {
                        Text("3D", color = SroColors.Azure, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onRefreshRoster, enabled = !uiState.loadingRoster) {
                        if (uiState.loadingRoster) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = SroColors.Gold)
                        }
                    }
                    IconButton(onClick = onLogout) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Sign out", tint = SroColors.Crimson)
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (uiState.authError != null) {
                Text(
                    text = uiState.authError,
                    color = SroColors.Crimson,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            if (uiState.roster.isEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SroColors.Surface),
                    border = BorderStroke(1.dp, SroColors.Border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("No characters found on this account.", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Create a character in 3D Play Mode first, then refresh here to launch the native bot & radar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SroColors.TextSecondary,
                        )
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(uiState.roster, key = { idx, ch -> "${ch.id}_${ch.name}_$idx" }) { _, ch ->
                        CharacterCard(character = ch, onEnter = { onEnterCharacter(ch) })
                    }
                }
            }
        }
    }
}

@Composable
private fun CharacterCard(
    character: CharacterSummary,
    onEnter: () -> Unit,
) {
    val spFmt = NumberFormat.getNumberInstance(Locale.US).format(character.skillPoints)
    Card(
        colors = CardDefaults.cardColors(containerColor = SroColors.Surface),
        border = BorderStroke(1.dp, SroColors.Border),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = character.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = SroColors.Gold,
                    )
                    Text(
                        text = "Lv.${character.level}",
                        style = MaterialTheme.typography.labelLarge,
                        color = SroColors.Emerald,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = "HP ${character.currentHp?.toLong() ?: character.maxHp}/${character.maxHp} • MP ${character.currentMp?.toLong() ?: character.maxMp}/${character.maxMp}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SroColors.TextSecondary,
                )
                Text(
                    text = "SP $spFmt • EXP ${"%.1f".format(Locale.US, character.experiencePercent)}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = SroColors.TextSecondary,
                )
            }
            Button(
                onClick = onEnter,
                enabled = !character.deletePending,
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(if (character.deletePending) "Deleting" else "Enter", fontWeight = FontWeight.Bold)
            }
        }
    }
}
