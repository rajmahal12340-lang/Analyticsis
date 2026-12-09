package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.Formatters
import com.example.core.UiState
import com.example.data.model.AdminRoleType
import com.example.data.model.SupportCategory
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.StatusPill
import com.example.ui.components.supportStatusColors
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElevatedCharcoal
import com.example.ui.theme.EmeraldGrowth
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.SoftSilver
import com.example.ui.theme.YouTubeRed
import com.example.ui.theme.YouTubeRedBright
import com.example.ui.viewmodel.BillingSupportViewModel
import com.example.ui.viewmodel.MainDashboardViewModel

@Composable
fun AccountSupportScreen(
    dashboardViewModel: MainDashboardViewModel,
    billingViewModel: BillingSupportViewModel,
    adminRole: AdminRoleType?,
    onSignedOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val profileState by dashboardViewModel.userProfile.collectAsStateWithLifecycle()
    val ticketsState by billingViewModel.userSupportTickets.collectAsStateWithLifecycle()
    val isSubmitting by billingViewModel.isSubmitting.collectAsStateWithLifecycle()
    val feedback by billingViewModel.feedbackMessage.collectAsStateWithLifecycle()
    val error by billingViewModel.errorMessage.collectAsStateWithLifecycle()

    var subject by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf(SupportCategory.GENERAL) }

    val profile = (profileState as? UiState.Success)?.data

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Account Identity Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, CharcoalBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!profile?.photoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = profile?.photoUrl,
                                contentDescription = "User avatar",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Surface(
                                color = CrimsonContainer,
                                shape = CircleShape,
                                modifier = Modifier.size(52.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Email,
                                    contentDescription = "Account",
                                    tint = YouTubeRedBright,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile?.displayName ?: "AnalyTube Creator",
                                style = MaterialTheme.typography.titleLarge,
                                color = CrispWhite
                            )
                            Text(
                                text = profile?.email ?: "",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedSlate
                            )
                        }
                        if (profile?.emailVerified == true) {
                            StatusPill(
                                label = "VERIFIED",
                                containerColor = EmeraldSurface,
                                contentColor = EmeraldGrowth
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill(
                            label = "Status: ${profile?.accountStatus ?: "ACTIVE"}",
                            containerColor = ElevatedCharcoal,
                            contentColor = SoftSilver
                        )
                        if (adminRole != null) {
                            StatusPill(
                                label = adminRole.label,
                                containerColor = CrimsonContainer,
                                contentColor = YouTubeRedBright
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            signOutUser(credentialManager, scope, onSignedOut)
                        },
                        border = BorderStroke(1.dp, YouTubeRed.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Sign out",
                            tint = YouTubeRedBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Sign Out", color = YouTubeRedBright)
                    }
                }
            }
        }

        // Security & Architecture Guarantees
        item {
            Surface(
                color = CharcoalSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, CharcoalBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Filled.Security, contentDescription = null, tint = EmeraldGrowth, modifier = Modifier.size(20.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Zero-Trust Cloud Safeguards", style = MaterialTheme.typography.titleMedium, color = CrispWhite)
                        Text(
                            "Firestore security rules isolate your channel data by UID, block client-side subscription tampering, and require Payment/Super Admin verification before activating paid tiers.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedSlate
                        )
                    }
                }
            }
        }

        item {
            NoticeBanner(
                message = error ?: feedback,
                isError = error != null,
                onDismiss = { billingViewModel.clearFeedback() }
            )
        }

        // Support Ticket Form
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, CharcoalBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Contact Support Admin", style = MaterialTheme.typography.titleMedium, color = CrispWhite)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(SupportCategory.entries) { cat ->
                            val selected = selectedCategory == cat
                            FilterChip(
                                selected = selected,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CrimsonContainer,
                                    selectedLabelColor = YouTubeRedBright,
                                    containerColor = ElevatedCharcoal,
                                    labelColor = MutedSlate
                                )
                            )
                        }
                    }
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text("Subject") },
                        singleLine = true,
                        colors = darkTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("support_subject_input")
                    )
                    OutlinedTextField(
                        value = message,
                        onValueChange = { message = it },
                        label = { Text("How can we help?") },
                        colors = darkTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("support_message_input")
                    )
                    Button(
                        onClick = {
                            val sub = subject
                            val msg = message
                            subject = ""
                            message = ""
                            billingViewModel.submitSupportRequest(sub, selectedCategory, msg)
                        },
                        enabled = !isSubmitting && subject.trim().length >= 3 && message.trim().length >= 5,
                        colors = ButtonDefaults.buttonColors(containerColor = YouTubeRed),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("submit_support_button")
                    ) {
                        Icon(Icons.Filled.SupportAgent, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (isSubmitting) "Sending..." else "Submit Support Request")
                    }
                }
            }
        }

        item {
            Text("Your Support Tickets", style = MaterialTheme.typography.titleMedium, color = CrispWhite)
        }

        when (val state = ticketsState) {
            is UiState.Loading -> Unit
            is UiState.Error -> item {
                NoticeBanner(message = state.message, isError = true, onDismiss = {})
            }
            is UiState.Success -> {
                if (state.data.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.Verified,
                            title = "No Open Tickets",
                            description = "Need help with YouTube OAuth, billing, or AI Studio? Submit a request above."
                        )
                    }
                } else {
                    items(state.data, key = { it.id }) { ticket ->
                        val (bg, fg) = supportStatusColors(ticket.status)
                        Surface(
                            color = CharcoalSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, CharcoalBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(ticket.subject, style = MaterialTheme.typography.titleMedium, color = CrispWhite)
                                    StatusPill(label = ticket.status, containerColor = bg, contentColor = fg)
                                }
                                Text(
                                    "${ticket.category} • ${Formatters.formatDateTime(ticket.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedSlate
                                )
                                Text(ticket.message, style = MaterialTheme.typography.bodyMedium, color = SoftSilver)
                                if (!ticket.adminReply.isNullOrBlank()) {
                                    Text(
                                        text = "Support Reply: ${ticket.adminReply}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = EmeraldGrowth
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
