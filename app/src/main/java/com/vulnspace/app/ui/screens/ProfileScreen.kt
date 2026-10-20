package com.vulnspace.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vulnspace.app.presentation.viewmodel.ProfileUiState
import com.vulnspace.app.ui.components.*
import com.vulnspace.app.ui.theme.*

@Composable
fun ProfileScreen(
    username: String, communityName: String, role: String,
    state: ProfileUiState,
    onSecure: (String, String) -> Unit,
    onLeave: () -> Unit,
    onManageCommunity: () -> Unit,
    onAlerts: () -> Unit,
    onMyContent: () -> Unit,
    onApplyAsHead: () -> Unit,
    onSignOut: () -> Unit
) {
    var confirmation by remember { mutableStateOf<String?>(null) }
    var loginUsername by remember { mutableStateOf(username) }
    var password by remember { mutableStateOf("") }
    val isHead = role in listOf("COMMUNITY_HEAD", "HEAD")
    Column(Modifier.fillMaxSize().background(AppBackground)) {
        CyberTopBar(title = "Profile")
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            CyberCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(Modifier.size(64.dp).clip(CircleShape).background(LightBlue), contentAlignment = Alignment.Center) {
                        Text(username.take(2).uppercase(), style = MaterialTheme.typography.headlineSmall, color = PrimaryBlue, fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("@$username", style = MaterialTheme.typography.titleLarge)
                        Text(if (isHead) "Community head" else "Member", color = PrimaryBlue, style = MaterialTheme.typography.labelLarge)
                        Text(communityName, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (!state.secured) {
                CyberCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Secure your account", style = MaterialTheme.typography.titleMedium)
                        OutlinedCyberTextField(value = loginUsername, onValueChange = { loginUsername = it }, label = "Login username", enabled = !state.busy)
                        OutlinedCyberTextField(value = password, onValueChange = { password = it }, label = "Password", isPassword = true, enabled = !state.busy)
                        Text("Use at least 12 characters to keep access after signing out.", style = MaterialTheme.typography.bodySmall)
                        PrimaryCyberButton(text = "Create password", onClick = { onSecure(loginUsername, password) }, isLoading = state.busy, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            if (state.busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (state.error != null) Text(state.error, color = MaterialTheme.colorScheme.error)
            CyberCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (isHead) "Community management" else "Community", style = MaterialTheme.typography.titleMedium)
                    if (isHead) SecondaryCyberButton(text = "Manage community", onClick = onManageCommunity, leadingIcon = Icons.Default.AdminPanelSettings, modifier = Modifier.fillMaxWidth())
                    SecondaryCyberButton(text = "My content", onClick = onMyContent, leadingIcon = Icons.Default.Article, modifier = Modifier.fillMaxWidth())
                    SecondaryCyberButton(text = "Alerts", onClick = onAlerts, leadingIcon = Icons.Default.Notifications, modifier = Modifier.fillMaxWidth())
                    if (!isHead) {
                        TextButton(onClick = onApplyAsHead) { Text("Start a community") }
                        TextButton(onClick = { confirmation = "Leave community" }, enabled = state.secured && !state.busy) { Text("Leave community", color = DangerRed) }
                    }
                }
            }
            OutlinedButton(onClick = { confirmation = "Sign out" }, enabled = state.secured && !state.busy, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Logout, null); Spacer(Modifier.width(8.dp)); Text("Sign out")
            }
        }
    }
    confirmation?.let { action ->
        ConfirmationDialog(title = action, message = if (action == "Leave community") "Leave $communityName and sign out? Your account and content stay. Rejoin with the same account and a valid invite." else "Sign out? Your membership and data stay.", confirmText = action, isDangerous = action == "Leave community",
            onConfirm = { confirmation = null; if (action == "Leave community") onLeave() else onSignOut() }, onDismiss = { confirmation = null })
    }
}
