package com.opensro.mobile.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.opensro.core.protocol.ProtocolConstants
import com.opensro.mobile.session.AppUiState
import com.opensro.mobile.ui.theme.SroColors

@Composable
fun LoginScreen(
    uiState: AppUiState,
    onRefreshServers: () -> Unit,
    onSelectServer: (String) -> Unit,
    onSignIn: (username: String, password: String, serverId: String, rememberUsername: Boolean) -> Unit,
    onLaunch3DMode: () -> Unit,
    onDismissCrashLog: () -> Unit = {},
) {
    val context = LocalContext.current
    var username by remember(uiState.savedUsername) { mutableStateOf(uiState.savedUsername) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var rememberUsername by remember(uiState.rememberUsername) { mutableStateOf(uiState.rememberUsername) }

    Scaffold(
        containerColor = SroColors.Background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "OpenSRO Mobile",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = SroColors.Gold,
                )
                Text(
                    text = "v2.0.1 Pure Native Engine • Protocol ${ProtocolConstants.PROTOCOL_VERSION}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SroColors.TextSecondary,
                )
            }

            if (uiState.lastCrashLog != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SroColors.Crimson.copy(alpha = 0.14f)),
                    border = BorderStroke(1.dp, SroColors.Crimson),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Previous Crash Report",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = SroColors.Crimson,
                        )
                        Text(
                            text = uiState.lastCrashLog,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 10,
                            color = SroColors.TextPrimary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val cm = context.getSystemService(ClipboardManager::class.java)
                                    cm?.setPrimaryClip(ClipData.newPlainText("OpenSRO Crash", uiState.lastCrashLog))
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            ) {
                                Text("Copy Log")
                            }
                            OutlinedButton(
                                onClick = onDismissCrashLog,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            ) {
                                Text("Dismiss")
                            }
                        }
                    }
                }
            }

            // Live Shard Status Card
            Card(
                colors = CardDefaults.cardColors(containerColor = SroColors.Surface),
                border = BorderStroke(1.dp, SroColors.Border),
                shape = RoundedCornerShape(14.dp),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Shard Directory",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = SroColors.TextPrimary,
                        )
                        IconButton(onClick = onRefreshServers, enabled = !uiState.loadingServers) {
                            if (uiState.loadingServers) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh servers", tint = SroColors.Gold)
                            }
                        }
                    }

                    if (uiState.servers.isEmpty()) {
                        Text(
                            text = if (uiState.loadingServers) "Querying opensro.online..." else "Using ${uiState.selectedServerId} (tap refresh to check online count)",
                            style = MaterialTheme.typography.bodySmall,
                            color = SroColors.TextSecondary,
                        )
                    } else {
                        uiState.servers.forEach { srv ->
                            val selected = srv.id == uiState.selectedServerId
                            Surface(
                                onClick = { if (!srv.comingSoon) onSelectServer(srv.id) },
                                color = if (selected) SroColors.SurfaceElevated else SroColors.Background,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (selected) SroColors.Gold else SroColors.Border),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column {
                                        Text(
                                            text = srv.name,
                                            fontWeight = FontWeight.SemiBold,
                                            color = SroColors.TextPrimary,
                                        )
                                        Text(
                                            text = if (srv.operating) "Online • ${srv.onlinePlayers}/${srv.capacity} players" else "Offline",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (srv.operating) SroColors.Emerald else SroColors.Crimson,
                                        )
                                    }
                                    if (selected) {
                                        Text(
                                            text = "SELECTED",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = SroColors.Gold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.authError != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SroColors.Crimson.copy(alpha = 0.14f)),
                    border = BorderStroke(1.dp, SroColors.Crimson),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (uiState.outdatedServerProtocol != null) "Protocol Mismatch" else "Sign-In Notice",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = SroColors.Crimson,
                        )
                        Text(
                            text = uiState.authError,
                            style = MaterialTheme.typography.bodySmall,
                            color = SroColors.TextPrimary,
                        )
                    }
                }
            }

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Account ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Toggle password",
                        )
                    }
                },
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Checkbox(
                    checked = rememberUsername,
                    onCheckedChange = { rememberUsername = it },
                )
                Text(
                    text = "Remember Account ID on this device",
                    style = MaterialTheme.typography.bodySmall,
                    color = SroColors.TextSecondary,
                )
            }

            Button(
                onClick = { onSignIn(username, password, uiState.selectedServerId, rememberUsername) },
                enabled = !uiState.authBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                if (uiState.authBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text("Sign In (Native Engine)", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(4.dp))

            OutlinedButton(
                onClick = onLaunch3DMode,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = SroColors.Azure),
                border = BorderStroke(1.dp, SroColors.Border),
            ) {
                Text("Open 3D Play Mode (WebGPU)", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
