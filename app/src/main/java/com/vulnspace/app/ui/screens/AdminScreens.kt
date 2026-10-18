package com.vulnspace.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vulnspace.app.presentation.viewmodel.ApprovalConflict
import com.vulnspace.app.domain.model.AuditLog
import com.vulnspace.app.domain.model.Community
import com.vulnspace.app.domain.model.HeadApplication
import com.vulnspace.app.ui.components.*
import com.vulnspace.app.ui.theme.*

// ─────────────────────────────────────────────────────────────────────────────
// Admin Dashboard
// ─────────────────────────────────────────────────────────────────────────────

data class AdminStats(
    val pendingApplications: Int = 0,
    val activeCommunities: Int = 0,
    val activeHeads: Int = 0,
    val totalMembers: Int = 0
)

/**
 * A durable summary of a successful head-application approval. Keeping this in
 * UI state means the admin gets a clear next step even after the approved row
 * disappears from the pending queue.
 */
data class ApprovalResult(
    val communityName: String,
    val applicantName: String,
    val emailStatus: String = "UNKNOWN"
)

sealed interface DashboardState {
    data object Loading : DashboardState
    data class Loaded(val stats: AdminStats) : DashboardState
    data object Empty : DashboardState
    data class Error(val message: String) : DashboardState
}

@Composable
fun AdminDashboardScreen(
    state: DashboardState,
    onRefresh: () -> Unit = {},
    onApplicationsClick: () -> Unit,
    onCommunitiesClick: () -> Unit,
    onAuditLogsClick: () -> Unit,
    onSignOut: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize().background(AppBackground)) {
        Column {
            CyberTopBar(
                title = "Admin Dashboard",
                subtitle = "Platform Administration",
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = TextPrimary)
                    }
                    IconButton(onClick = onSignOut) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign Out", tint = DangerRed)
                    }
                }
            )
            HorizontalDivider(color = BlueBorder)

            when (state) {
                is DashboardState.Loading -> {
                    LoadingState(modifier = Modifier.fillMaxSize())
                }
                is DashboardState.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = DangerRed.copy(alpha = 0.08f)),
                            border = androidx.compose.foundation.BorderStroke(1.dp, DangerRed.copy(alpha = 0.5f))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = DangerRed, modifier = Modifier.size(36.dp))
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "Unable to load dashboard statistics.",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = DangerRed
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = state.message.ifBlank { "Please check your network and privileges, then try again." },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                                Spacer(Modifier.height(16.dp))
                                PrimaryCyberButton(
                                    text = "Retry",
                                    onClick = onRefresh,
                                    leadingIcon = Icons.Filled.Refresh
                                )
                            }
                        }
                    }
                }
                is DashboardState.Empty -> {
                    val emptyStats = AdminStats()
                    DashboardContent(
                        stats = emptyStats,
                        onApplicationsClick = onApplicationsClick,
                        onCommunitiesClick = onCommunitiesClick,
                        onAuditLogsClick = onAuditLogsClick,
                        onSignOut = onSignOut
                    )
                }
                is DashboardState.Loaded -> {
                    DashboardContent(
                        stats = state.stats,
                        onApplicationsClick = onApplicationsClick,
                        onCommunitiesClick = onCommunitiesClick,
                        onAuditLogsClick = onAuditLogsClick,
                        onSignOut = onSignOut
                    )
                }
            }
        }
    }
}

@Composable
fun AdminDashboardScreen(
    stats: AdminStats,
    isLoading: Boolean,
    errorMessage: String? = null,
    onRefresh: () -> Unit = {},
    onApplicationsClick: () -> Unit,
    onCommunitiesClick: () -> Unit,
    onAuditLogsClick: () -> Unit,
    onSignOut: () -> Unit
) {
    val state = when {
        isLoading -> DashboardState.Loading
        errorMessage != null -> DashboardState.Error(errorMessage)
        stats.pendingApplications == 0 && stats.activeCommunities == 0 && stats.activeHeads == 0 && stats.totalMembers == 0 -> DashboardState.Empty
        else -> DashboardState.Loaded(stats)
    }
    AdminDashboardScreen(
        state = state,
        onRefresh = onRefresh,
        onApplicationsClick = onApplicationsClick,
        onCommunitiesClick = onCommunitiesClick,
        onAuditLogsClick = onAuditLogsClick,
        onSignOut = onSignOut
    )
}

@Composable
private fun DashboardContent(
    stats: AdminStats,
    onApplicationsClick: () -> Unit,
    onCommunitiesClick: () -> Unit,
    onAuditLogsClick: () -> Unit,
    onSignOut: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Stats grid
        item {
            Text("Platform Overview", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard(
                    label = "Pending",
                    value = stats.pendingApplications.toString(),
                    icon = Icons.Filled.HourglassEmpty,
                    highlight = stats.pendingApplications > 0,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = "Communities",
                    value = stats.activeCommunities.toString(),
                    icon = Icons.Filled.Shield,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard(
                    label = "Heads",
                    value = stats.activeHeads.toString(),
                    icon = Icons.Filled.AdminPanelSettings,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = "Members",
                    value = stats.totalMembers.toString(),
                    icon = Icons.Filled.Group,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Quick actions
        item {
            Spacer(Modifier.height(4.dp))
            Text("Actions", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
        }
        item {
            AdminMenuCard(
                icon = Icons.Filled.Assignment,
                title = "Head Applications",
                badge = if (stats.pendingApplications > 0) stats.pendingApplications.toString() else null,
                onClick = onApplicationsClick
            )
        }
        item {
            AdminMenuCard(
                icon = Icons.Filled.Shield,
                title = "Communities",
                onClick = onCommunitiesClick
            )
        }
        item {
            AdminMenuCard(
                icon = Icons.Filled.History,
                title = "Audit Logs",
                onClick = onAuditLogsClick
            )
        }
        item {
            AdminMenuCard(
                icon = Icons.AutoMirrored.Filled.Logout,
                title = "Sign Out",
                onClick = onSignOut
            )
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, highlight: Boolean = false, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = if (highlight) LightBlue else WhiteSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (highlight) PrimaryBlue else BlueBorder),
        elevation = CardDefaults.cardElevation(1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = label, tint = if (highlight) PrimaryBlue else TextSecondary, modifier = Modifier.size(20.dp))
            Text(value, style = MaterialTheme.typography.headlineMedium, color = if (highlight) PrimaryBlue else TextPrimary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
    }
}

@Composable
private fun AdminMenuCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    badge: String? = null,
    onClick: () -> Unit
) {
    CyberCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(modifier = Modifier.size(44.dp).background(LightBlue, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = title, tint = PrimaryBlue, modifier = Modifier.size(22.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (badge != null) {
                Box(modifier = Modifier.background(DangerRed, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 3.dp)) {
                    Text(badge, style = MaterialTheme.typography.labelSmall, color = WhiteSurface)
                }
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = TextSecondary)
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Head Applications Screen
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun HeadApplicationsScreen(
    applications: List<HeadApplication>,
    isLoading: Boolean,
    reviewingId: String? = null,
    approvalConflict: ApprovalConflict? = null,
    onRetryAction: () -> Unit = {},
    onReplaceApproval: (String) -> Unit = {},
    errorMessage: String? = null,
    actionMessage: String? = null,
    approvalResult: ApprovalResult? = null,
    onRefresh: () -> Unit = {},
    onDismissError: () -> Unit = {},
    onApprove: (String) -> Unit,
    onReject: (String, String) -> Unit,
    onViewApprovedCommunity: () -> Unit = {},
    onDismissApprovalResult: () -> Unit = {},
    onBack: () -> Unit
) {
    var approveTarget by remember { mutableStateOf<HeadApplication?>(null) }
    var rejectTarget by remember { mutableStateOf<HeadApplication?>(null) }
    var replaceTarget by remember { mutableStateOf<ApprovalConflict?>(null) }
    var rejectReason by remember { mutableStateOf("") }
    val busy = reviewingId != null

    Column(Modifier.fillMaxSize().background(AppBackground)) {
        CyberTopBar(
            title = "Head Applications",
            subtitle = "${applications.count { it.status == "PENDING" }} awaiting review",
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") } },
            actions = {
                IconButton(onClick = onRefresh, enabled = !busy && !isLoading) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh applications")
                }
            }
        )
        HorizontalDivider(color = BlueBorder)
        if (isLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (errorMessage != null) item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = if (approvalConflict != null) WarningBackground else DangerBackground),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Info, null, tint = if (approvalConflict != null) WarningAmber else DangerRed)
                            Spacer(Modifier.width(8.dp))
                            Text(if (approvalConflict != null) "Existing approval found" else "Action could not complete", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            IconButton(onClick = onDismissError) { Icon(Icons.Filled.Close, "Dismiss message") }
                        }
                        Text(errorMessage, style = MaterialTheme.typography.bodyMedium)
                        if (approvalConflict != null) {
                            Text("The earlier community has no members or content. You can replace that unused approval with this application, or keep it and dismiss this message.", style = MaterialTheme.typography.bodySmall)
                            Button(onClick = { replaceTarget = approvalConflict }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                Text("Replace unused approval")
                            }
                        } else {
                            OutlinedButton(onClick = onRetryAction, enabled = !busy) { Text("Try again") }
                        }
                    }
                }
            }
            approvalResult?.let { result -> item {
                ApprovalCompletedCard(result, onViewApprovedCommunity, onDismissApprovalResult)
            } }
            actionMessage?.let { message -> item {
                Text(message, color = SuccessGreen, style = MaterialTheme.typography.bodyMedium)
            } }
            if (applications.isEmpty() && !isLoading) item {
                EmptyState(icon = Icons.Filled.CheckCircle, title = "All caught up", message = "New head applications will appear here.", modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp))
            }
            items(applications, key = { it.id }) { app ->
                ApplicationCard(
                    application = app,
                    isSaving = reviewingId == app.id,
                    enabled = !busy && !isLoading,
                    onApprove = { approveTarget = app },
                    onReject = { rejectTarget = app }
                )
            }
        }
    }
    approveTarget?.let { app ->
        ConfirmationDialog(
            title = "Approve ${app.proposed_community_name}?",
            message = "Create this community for ${app.full_name} and email sign-in instructions to ${app.email}?",
            confirmText = "Approve & email",
            onConfirm = { approveTarget = null; onApprove(app.id) },
            onDismiss = { approveTarget = null }
        )
    }
    replaceTarget?.let { conflict ->
        ConfirmationDialog(
            title = "Replace unused approval?",
            message = "The unused ${conflict.communityName} community will be suspended and its approval replaced. The new community will be created and sign-in instructions emailed. Existing communities with members or content cannot be replaced.",
            confirmText = "Replace & approve",
            onConfirm = { replaceTarget = null; onReplaceApproval(conflict.applicationId) },
            onDismiss = { replaceTarget = null }
        )
    }
    rejectTarget?.let { app ->
        AlertDialog(
            onDismissRequest = { rejectTarget = null; rejectReason = "" },
            title = { Text("Reject application?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Provide an optional reason for ${app.full_name}.")
                    OutlinedTextField(value = rejectReason, onValueChange = { rejectReason = it }, label = { Text("Reason (optional)") }, modifier = Modifier.fillMaxWidth(), maxLines = 3)
                }
            },
            confirmButton = {
                Button(onClick = { onReject(app.id, rejectReason); rejectTarget = null; rejectReason = "" }, colors = ButtonDefaults.buttonColors(containerColor = DangerRed, contentColor = WhiteSurface)) { Text("Reject") }
            },
            dismissButton = { TextButton(onClick = { rejectTarget = null; rejectReason = "" }) { Text("Cancel") } },
            containerColor = WhiteSurface
        )
    }
}

@Composable
private fun ApprovalCompletedCard(
    result: ApprovalResult,
    onViewCommunity: () -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = SuccessGreen.copy(alpha = 0.12f)),
        border = androidx.compose.foundation.BorderStroke(1.dp, SuccessGreen)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SuccessGreen)
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Community approved", style = MaterialTheme.typography.titleSmall, color = SuccessGreen)
                    Text(result.communityName, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Dismiss approval result", tint = TextSecondary)
                }
            }

            Text(
                when (result.emailStatus) {
                    "SENT" -> "Sign-in code submitted to the email provider. Ask the applicant to check their inbox and spam folder and enter it in Community Head Login."
                    "FAILED" -> "Approved, but the sign-in email could not be sent. Check email delivery settings. The applicant can request a new code from Community Head Login."
                    else -> "Approved. Email delivery was not confirmed. The applicant can request a code from Community Head Login."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onDismiss) { Text("Done") }
                Button(onClick = onViewCommunity) {
                    Icon(Icons.Filled.Group, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("View Community")
                }
            }
        }
    }
}

@Composable
private fun ApplicationCard(application: HeadApplication, isSaving: Boolean = false, enabled: Boolean = true, onApprove: () -> Unit, onReject: () -> Unit) {
    val statusColor = when (application.status) {
        "PENDING" -> WarningAmber
        "APPROVED" -> SuccessGreen
        "REJECTED" -> DangerRed
        else -> TextSecondary
    }
    CyberCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(application.full_name, modifier = Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(application.status, style = MaterialTheme.typography.labelSmall, color = statusColor)
            }
            Text(application.organization, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Text(application.email, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Text("Community: ${application.proposed_community_name}", style = MaterialTheme.typography.bodyMedium, color = PrimaryBlue)
            Text(application.reason, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
            if (isSaving) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("Saving decision?", style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (application.status == "PENDING") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onApprove,
                        enabled = enabled,
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = WhiteSurface),
                        modifier = Modifier.weight(1f)
                    ) { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Approve") }
                    OutlinedButton(
                        onClick = onReject,
                        enabled = enabled,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                        border = androidx.compose.foundation.BorderStroke(1.dp, DangerRed),
                        modifier = Modifier.weight(1f)
                    ) { Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Reject") }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Communities Screen
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun CommunitiesScreen(
    communities: List<Community>,
    isLoading: Boolean,
    onSuspend: (String) -> Unit,
    onReactivate: (String) -> Unit,
    onBack: () -> Unit
) {
    var actionTarget by remember { mutableStateOf<Pair<Community, Boolean>?>(null) }

    Box(modifier = Modifier.fillMaxSize().background(AppBackground)) {
        Column {
            CyberTopBar(title = "Communities", subtitle = "${communities.size} total", navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") } })
            HorizontalDivider(color = BlueBorder)

            if (isLoading) { LoadingState(modifier = Modifier.fillMaxSize()); return@Column }
            if (communities.isEmpty()) { EmptyState(icon = Icons.Filled.Security, title = "No communities", message = "No communities have been created yet.", modifier = Modifier.fillMaxSize()); return@Column }

            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(communities, key = { it.id }) { community ->
                    CyberCard {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(community.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                StatusChip(if (community.status == "ACTIVE") ContentStatus.PUBLISHED else ContentStatus.ARCHIVED)
                            }
                            if (community.description != null) Text(community.description, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                            Text("${community.memberCount} members", style = MaterialTheme.typography.labelSmall)
                            if (community.status == "ACTIVE") {
                                SecondaryCyberButton(text = "Suspend", onClick = { actionTarget = community to true }, leadingIcon = Icons.Filled.PauseCircle)
                            } else {
                                PrimaryCyberButton(text = "Reactivate", onClick = { actionTarget = community to false }, leadingIcon = Icons.Filled.PlayCircle)
                            }
                        }
                    }
                }
            }
        }
    }

    actionTarget?.let { (community, isSuspend) ->
        ConfirmationDialog(
            title = if (isSuspend) "Suspend Community" else "Reactivate Community",
            message = if (isSuspend) "Members of ${community.name} will lose access immediately." else "Members of ${community.name} will regain access.",
            confirmText = if (isSuspend) "Suspend" else "Reactivate",
            isDangerous = isSuspend,
            onConfirm = { if (isSuspend) onSuspend(community.id) else onReactivate(community.id); actionTarget = null },
            onDismiss = { actionTarget = null }
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Audit Logs Screen
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun AuditLogsScreen(
    logs: List<AuditLog>,
    isLoading: Boolean,
    onBack: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize().background(AppBackground)) {
        Column {
            CyberTopBar(title = "Audit Logs", navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") } })
            HorizontalDivider(color = BlueBorder)

            if (isLoading) { LoadingState(modifier = Modifier.fillMaxSize()); return@Column }
            if (logs.isEmpty()) { EmptyState(icon = Icons.Filled.AccessTime, title = "No audit events", message = "Administrative actions will be recorded here.", modifier = Modifier.fillMaxSize()); return@Column }

            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(logs, key = { it.id }) { log ->
                    CyberCard {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(log.action, style = MaterialTheme.typography.titleMedium)
                                Text(log.createdAt.take(16).replace("T", " "), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                            Text("Actor: @${log.actorUsername ?: log.actorUserId}", style = MaterialTheme.typography.bodyMedium)
                            if (log.target != null) Text("Target: ${log.target}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            if (log.metadata != null) Text(log.metadata.toString(), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Suspended User Screen
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun SuspendedUserScreen(reason: String?, onSignOut: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().background(AppBackground), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(Icons.Filled.Block, contentDescription = null, tint = DangerRed, modifier = Modifier.size(64.dp))
            Text("Access Restricted", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            Text(
                reason ?: "Your access to this community has been restricted. Contact your community head for more information.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Spacer(Modifier.height(8.dp))
            SecondaryCyberButton(text = "Sign Out", onClick = onSignOut, leadingIcon = Icons.Filled.Logout)
        }
    }
}
