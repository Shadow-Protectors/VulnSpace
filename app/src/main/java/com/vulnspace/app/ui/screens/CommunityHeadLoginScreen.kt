package com.vulnspace.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vulnspace.app.presentation.viewmodel.CommunityHeadLoginViewModel
import com.vulnspace.app.ui.components.*
import com.vulnspace.app.ui.theme.*

@Composable
fun CommunityHeadLoginScreen(
    onForceCreatePassword: () -> Unit,
    onSuccess: () -> Unit,
    onBack: () -> Unit,
    vm: CommunityHeadLoginViewModel = viewModel()
) {
    val state by vm.uiState.collectAsStateWithLifecycle()

    Box(modifier = Modifier.fillMaxSize().background(AppBackground)) {
        Column {
            CyberTopBar(
                title = "Community Head Login",
                subtitle = "Use your application email to sign in",
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") }
                }
            )
            HorizontalDivider(color = BlueBorder)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center
            ) {
                CyberCard {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(
                            text = "Coordinator Console Access",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        // Sign in with email and password or email code
                        OutlinedCyberTextField(
                            value = state.email,
                            onValueChange = vm::onEmailChange,
                            label = "Email Address",
                            leadingIcon = Icons.Filled.Email,
                            keyboardType = KeyboardType.Email
                        )

                        Text("Approved? Enter the code emailed to you, or request a new code below.", style = MaterialTheme.typography.bodySmall)
                        OutlinedCyberTextField(
                            value = state.code,
                            onValueChange = vm::onCodeChange,
                            label = "Email code",
                            keyboardType = KeyboardType.Number
                        )
                        SecondaryCyberButton(
                            text = if (state.resendSeconds > 0) "Resend in ${state.resendSeconds}s" else "Send email code",
                            onClick = vm::sendEmailCode,
                            modifier = Modifier.fillMaxWidth(),
                            enabled = state.email.isNotBlank() && !state.isLoading && state.resendSeconds == 0
                        )
                        PrimaryCyberButton(
                            text = "Verify code & continue",
                            onClick = { vm.verifyEmailCode(onForceCreatePassword, onSuccess) },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = state.email.isNotBlank() && state.code.length in 6..10 && !state.isLoading
                        )
                        state.infoMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = PrimaryBlue) }
                        HorizontalDivider(color = BlueBorder)

                        OutlinedCyberTextField(
                            value = state.password,
                            onValueChange = vm::onPasswordChange,
                            label = "Password",
                            leadingIcon = Icons.Filled.Lock,
                            keyboardType = KeyboardType.Password,
                            isPassword = true
                        )

                        val error = state.errorMessage
                        if (error != null) {
                            ErrorState(error)
                        }

                        PrimaryCyberButton(
                            text = "Login with Password",
                            onClick = {
                                vm.signInWithPassword(
                                    onForceCreatePassword = onForceCreatePassword,
                                    onSuccess = onSuccess
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = state.email.isNotBlank() && state.password.isNotBlank() && !state.isLoading,
                            isLoading = state.isLoading,
                            leadingIcon = Icons.Filled.Login
                        )
                    }
                }
            }
        }
    }
}
