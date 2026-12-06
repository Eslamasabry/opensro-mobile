package com.opensro.mobile.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.opensro.core.world.WorldState
import com.opensro.mobile.ui.theme.SroColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogsTab(
    worldState: WorldState,
    onSendChat: (Int, String) -> Unit,
) {
    var mode by remember { mutableIntStateOf(0) } // 0 = Chat, 1 = Protocol & Logs
    var chatChannel by remember { mutableIntStateOf(1) } // 1 = All, 4 = Party, 5 = Guild
    var chatDraft by remember { mutableStateOf("") }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = mode == 0,
                onClick = { mode = 0 },
                label = { Text("In-Game Chat (${worldState.chat.size})") },
            )
            FilterChip(
                selected = mode == 1,
                onClick = { mode = 1 },
                label = { Text("Protocol & Logs (${worldState.logs.size})") },
            )
        }

        if (mode == 0) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(worldState.chat.asReversed()) { msg ->
                    val channelColor = when (msg.channel) {
                        2 -> SroColors.Violet
                        4 -> SroColors.Azure
                        5 -> SroColors.Emerald
                        6, 7 -> SroColors.Gold
                        else -> SroColors.TextPrimary
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SroColors.Surface),
                        border = BorderStroke(1.dp, SroColors.Border),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "[${timeFmt.format(Date(msg.timestampMs))}] [${msg.channelLabel}] ${msg.sender}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = channelColor,
                            )
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = SroColors.TextPrimary,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val chanLabel = when (chatChannel) {
                    4 -> "Party"
                    5 -> "Guild"
                    else -> "All"
                }
                OutlinedButton(
                    onClick = {
                        chatChannel = when (chatChannel) {
                            1 -> 4
                            4 -> 5
                            else -> 1
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    Text(chanLabel)
                }
                OutlinedTextField(
                    value = chatDraft,
                    onValueChange = { chatDraft = it },
                    placeholder = { Text("Send in-game chat...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        val clean = chatDraft.trim()
                        if (clean.isNotEmpty()) {
                            onSendChat(chatChannel, clean)
                            chatDraft = ""
                        }
                    },
                    enabled = worldState.inWorld && chatDraft.isNotBlank(),
                ) {
                    Text("Send")
                }
            }
        } else {
            val diag = worldState.diagnostics
            Card(
                colors = CardDefaults.cardColors(containerColor = SroColors.Surface),
                border = BorderStroke(1.dp, SroColors.Border),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Native Wire Diagnostics", fontWeight = FontWeight.Bold, color = SroColors.Gold)
                    Text(
                        text = "Phase: ${worldState.phase.name} • Frames: ${diag.framesReceived} • Stream Pos: ${diag.streamPosition}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SroColors.TextPrimary,
                    )
                    Text(
                        text = "Ping RTT: ${diag.lastPingMs?.let { "${it}ms" } ?: "—"} • Decode Warnings: ${diag.decodeWarnings}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SroColors.TextSecondary,
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(worldState.logs.asReversed()) { log ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SroColors.Surface),
                        border = BorderStroke(1.dp, SroColors.Border),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "[${timeFmt.format(Date(log.timestampMs))}] ${log.level}: ${log.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (log.level == "WARN") SroColors.Crimson else SroColors.TextPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}