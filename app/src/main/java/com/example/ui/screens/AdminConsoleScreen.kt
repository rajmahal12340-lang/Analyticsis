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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.Formatters
import com.example.data.model.AccountStatus
import com.example.data.model.AdminRoleType
import com.example.data.model.PaymentRequest
import com.example.data.model.PaymentStatus
import com.example.data.model.SubscriptionPlan
import com.example.data.model.SubscriptionStatus
import com.example.data.model.SupportRequest
import com.example.data.model.SupportStatus
import com.example.data.model.UserProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.StatusPill
import com.example.ui.components.paymentStatusColors
import com.example.ui.components.subscriptionStatusColors
import com.example.ui.components.supportStatusColors
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedCharcoal
import com.example.ui.theme.EmeraldGrowth
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.SoftSilver
import com.example.ui.theme.VioletPro
import com.example.ui.theme.VioletSurface
import com.example.ui.theme.YouTubeRed
import com.example.ui.theme.YouTubeRedBright
import com.example.ui.viewmodel.AdminPanelViewModel
import com.example.ui.viewmodel.MainDashboardViewModel

private enum class AdminSection(val title: String) {
    PAYMENTS("Payments"),
    SUBSCRIPTIONS("Subscriptions"),
    SUPPORT("Support"),
    GOVERNANCE("Roles & Plans"),
    AUDIT_LOGS("Audit Logs")
}

@Composable
fun AdminConsoleScreen(
    role: AdminRoleType,
    adminViewModel: AdminPanelViewModel,
    dashboardViewModel: MainDashboardViewModel,
    modifier: Modifier = Modifier
) {
    val availableSections = remember(role) {
        buildList {
            if (adminViewModel.canManagePayments) add(AdminSection.PAYMENTS)
            if (adminViewModel.canManageSubscriptions) add(AdminSection.SUBSCRIPTIONS)
            if (adminViewModel.canManageSupport) add(AdminSection.SUPPORT)
            if (adminViewModel.isSuperAdmin) add(AdminSection.GOVERNANCE)
            add(AdminSection.AUDIT_LOGS)
        }
    }

    var activeSection by rememberSaveable(role) {
        mutableStateOf(availableSections.first())
    }

    val plans by dashboardViewModel.plansCatalog.collectAsStateWithLifecycle()
    val payments by adminViewModel.allPayments.collectAsStateWithLifecycle()
    val subscriptions by adminViewModel.allSubscriptions.collectAsStateWithLifecycle()
    val tickets by adminViewModel.allSupportTickets.collectAsStateWithLifecycle()
    val users by adminViewModel.allUsers.collectAsStateWithLifecycle()
    val adminRoles by adminViewModel.adminRoles.collectAsStateWithLifecycle()
    val auditLogs by adminViewModel.activityLogs.collectAsStateWithLifecycle()
    val isBusy by adminViewModel.isBusy.collectAsStateWithLifecycle()
    val statusMsg by adminViewModel.statusMessage.collectAsStateWithLifecycle()
    val errorMsg by adminViewModel.errorMessage.collectAsStateWithLifecycle()

    var reviewingPayment by remember { mutableStateOf<Pair<PaymentRequest, Boolean>?>(null) }
    var editingTicket by remember { mutableStateOf<SupportRequest?>(null) }
    var editingPlan by remember { mutableStateOf<SubscriptionPlan?>(null) }
    var assigningUser by remember { mutableStateOf<UserProfile?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Role Header Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, VioletPro.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = VioletPro)
                            Text("Admin Operations", style = MaterialTheme.typography.titleLarge, color = CrispWhite)
                        }
                        StatusPill(label = role.label.uppercase(), containerColor = VioletSurface, contentColor = VioletPro)
                    }
                    Text(role.description, style = MaterialTheme.typography.bodyMedium, color = MutedSlate)
                }
            }
        }

        item {
            NoticeBanner(
                message = errorMsg ?: statusMsg,
                isError = errorMsg != null,
                onDismiss = { adminViewModel.clearNotices() }
            )
        }

        // Section Chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(availableSections) { section ->
                    val selected = activeSection == section
                    FilterChip(
                        selected = selected,
                        onClick = { activeSection = section },
                        label = { Text(section.title) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = VioletSurface,
                            selectedLabelColor = VioletPro,
                            containerColor = CharcoalSurface,
                            labelColor = MutedSlate
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = CharcoalBorder,
                            selectedBorderColor = VioletPro
                        ),
                        modifier = Modifier.testTag("admin_tab_${section.name.lowercase()}")
                    )
                }
            }
        }

        when (activeSection) {
            AdminSection.PAYMENTS -> {
                item {
                    val pendingCount = payments.count { it.status == PaymentStatus.PENDING.name }
                    val confirmedCount = payments.count { it.status == PaymentStatus.CONFIRMED.name }
                    val declinedCount = payments.count { it.status == PaymentStatus.DECLINED.name }
                    var paymentFilter by rememberSaveable { mutableStateOf("PENDING") }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val filters = listOf(
                                "PENDING" to "Pending ($pendingCount)",
                                "ALL" to "All (${payments.size})",
                                "CONFIRMED" to "Confirmed ($confirmedCount)",
                                "DECLINED" to "Declined ($declinedCount)"
                            )
                            items(filters) { (key, label) ->
                                val selected = paymentFilter == key
                                FilterChip(
                                    selected = selected,
                                    onClick = { paymentFilter = key },
                                    label = { Text(label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CrimsonContainer,
                                        selectedLabelColor = YouTubeRedBright,
                                        containerColor = CharcoalSurface,
                                        labelColor = MutedSlate
                                    ),
                                    modifier = Modifier.testTag("admin_pay_filter_${key.lowercase()}")
                                )
                            }
                        }

                        val filteredPayments = when (paymentFilter) {
                            "PENDING" -> payments.filter { it.status == PaymentStatus.PENDING.name }
                            "CONFIRMED" -> payments.filter { it.status == PaymentStatus.CONFIRMED.name }
                            "DECLINED" -> payments.filter { it.status == PaymentStatus.DECLINED.name }
                            else -> payments
                        }

                        if (filteredPayments.isEmpty()) {
                            EmptyStateCard(
                                icon = Icons.Filled.Payments,
                                title = if (paymentFilter == "PENDING") "No Pending UPI Payments" else "No Payment Requests",
                                description = "User-submitted UPI UTR and payment verification requests appear here before activation."
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                filteredPayments.forEach { pay ->
                                    val (bg, fg) = paymentStatusColors(pay.status)
                                    val amtText = if (pay.amountInr != null && pay.amountInr > 0) {
                                        "${Formatters.formatCurrencyInr(pay.amountInr)} (${Formatters.formatCurrencyUsd(pay.amountUsd)})"
                                    } else {
                                        Formatters.formatCurrencyUsd(pay.amountUsd)
                                    }
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                                        shape = RoundedCornerShape(16.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (pay.status == PaymentStatus.PENDING.name) YouTubeRed.copy(alpha = 0.45f) else CharcoalBorder
                                        )
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = pay.userEmail,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = CrispWhite
                                                )
                                                StatusPill(label = pay.status, containerColor = bg, contentColor = fg)
                                            }
                                            Text(
                                                text = "${pay.planName} • $amtText",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = SoftSilver,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            if (!pay.merchantUpiId.isNullOrBlank()) {
                                                Text(
                                                    text = "Merchant UPI: ${pay.merchantUpiId} • UTR: ${pay.utrNumber ?: pay.paymentReference}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = ElectricBlue
                                                )
                                            }
                                            Text(
                                                text = "Order Ref: ${pay.paymentReference} (${pay.paymentMethod}) • Submitted ${Formatters.formatDateTime(pay.createdAt)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MutedSlate
                                            )
                                            if (!pay.userNotes.isNullOrBlank()) {
                                                Text("User Note: ${pay.userNotes}", style = MaterialTheme.typography.bodyMedium, color = MutedSlate)
                                            }
                                            if (pay.status == PaymentStatus.PENDING.name) {
                                                Text(
                                                    text = "Verify UTR credit in 8817245878@fam statement before confirming.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = com.example.ui.theme.AmberPending
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Button(
                                                        onClick = { reviewingPayment = pay to true },
                                                        enabled = !isBusy,
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = EmeraldGrowth,
                                                            contentColor = CrispWhite
                                                        ),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(44.dp)
                                                            .testTag("confirm_payment_${pay.id}")
                                                    ) {
                                                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Confirm & Activate")
                                                    }
                                                    OutlinedButton(
                                                        onClick = { reviewingPayment = pay to false },
                                                        enabled = !isBusy,
                                                        border = BorderStroke(1.dp, YouTubeRed),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(44.dp)
                                                            .testTag("decline_payment_${pay.id}")
                                                    ) {
                                                        Icon(Icons.Filled.Close, contentDescription = null, tint = YouTubeRedBright, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Decline", color = YouTubeRedBright)
                                                    }
                                                }
                                            } else if (!pay.reviewedByEmail.isNullOrBlank()) {
                                                Text(
                                                    text = "Decision: ${pay.decision ?: pay.status} • Admin: ${pay.reviewedByEmail} (ID: ${pay.reviewedByUid?.take(10) ?: "—"}) • ${Formatters.formatDateTime(pay.reviewedAt)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ElectricBlue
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

            AdminSection.SUBSCRIPTIONS -> {
                items(subscriptions, key = { it.userId }) { sub ->
                    val userEmail = users.firstOrNull { it.userId == sub.userId }?.email ?: sub.userId
                    val (bg, fg) = subscriptionStatusColors(sub.status)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, CharcoalBorder)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(userEmail, style = MaterialTheme.typography.titleMedium, color = CrispWhite)
                                StatusPill(label = sub.status, containerColor = bg, contentColor = fg)
                            }
                            Text(
                                text = "${sub.planName} • AI ${sub.aiMonthlyLimit}/mo • Expires ${Formatters.formatTimestamp(sub.expiresAt)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SoftSilver
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val proPlan = plans.firstOrNull { it.planKey == "PRO" } ?: plans.first()
                                val premPlan = plans.firstOrNull { it.planKey == "PREMIUM" } ?: plans.last()
                                OutlinedButton(
                                    onClick = {
                                        adminViewModel.manageSubscription(sub.userId, proPlan, SubscriptionStatus.ACTIVE, 30L)
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("+30d Pro", color = ElectricBlue)
                                }
                                OutlinedButton(
                                    onClick = {
                                        adminViewModel.manageSubscription(sub.userId, premPlan, SubscriptionStatus.ACTIVE, 30L)
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("+30d Prem", color = VioletPro)
                                }
                                OutlinedButton(
                                    onClick = {
                                        adminViewModel.manageSubscription(sub.userId, plans.first(), SubscriptionStatus.CANCELLED, 1L)
                                    },
                                    enabled = !isBusy,
                                    border = BorderStroke(1.dp, YouTubeRed),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Cancel", color = YouTubeRedBright)
                                }
                            }
                        }
                    }
                }
            }

            AdminSection.SUPPORT -> {
                if (tickets.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.SupportAgent,
                            title = "No Support Tickets",
                            description = "Customer inquiries and troubleshooting tickets will appear here."
                        )
                    }
                } else {
                    items(tickets, key = { it.id }) { ticket ->
                        val (bg, fg) = supportStatusColors(ticket.status)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, CharcoalBorder)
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
                                    text = "${ticket.userEmail} • ${ticket.category}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedSlate
                                )
                                Text(ticket.message, style = MaterialTheme.typography.bodyMedium, color = SoftSilver)
                                if (!ticket.adminReply.isNullOrBlank()) {
                                    Text("Reply: ${ticket.adminReply}", style = MaterialTheme.typography.bodyMedium, color = EmeraldGrowth)
                                }
                                Button(
                                    onClick = { editingTicket = ticket },
                                    colors = ButtonDefaults.buttonColors(containerColor = ElevatedCharcoal),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Reply / Update Status", color = CrispWhite)
                                }
                            }
                        }
                    }
                }
            }

            AdminSection.GOVERNANCE -> {
                item {
                    Text("Configurable Subscription Plans", style = MaterialTheme.typography.titleMedium, color = CrispWhite)
                }
                items(plans, key = { "gov_plan_${it.planKey}" }) { plan ->
                    Surface(
                        color = CharcoalSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, CharcoalBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${plan.name} (${plan.planKey})", style = MaterialTheme.typography.titleMedium, color = CrispWhite)
                                Text(
                                    text = "${Formatters.formatCurrencyUsd(plan.priceUsd)} / ${plan.durationDays}d • ${plan.aiMonthlyLimit} AI/mo • ${plan.analyticsHistoryDays}D",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MutedSlate
                                )
                            }
                            IconButton(onClick = { editingPlan = plan }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Edit plan", tint = ElectricBlue)
                            }
                        }
                    }
                }

                item {
                    Text("Active Admin Roles", style = MaterialTheme.typography.titleMedium, color = CrispWhite, modifier = Modifier.padding(top = 6.dp))
                }
                items(adminRoles, key = { it.targetUid }) { record ->
                    Surface(
                        color = CharcoalSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, CharcoalBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(record.email, style = MaterialTheme.typography.titleMedium, color = CrispWhite)
                                Text(record.role, style = MaterialTheme.typography.labelSmall, color = VioletPro)
                            }
                            IconButton(onClick = { adminViewModel.removeAdminRole(record) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove role", tint = YouTubeRedBright)
                            }
                        }
                    }
                }

                item {
                    Text("Registered Users & Role Assignment", style = MaterialTheme.typography.titleMedium, color = CrispWhite, modifier = Modifier.padding(top = 6.dp))
                }
                items(users, key = { "gov_user_${it.userId}" }) { user ->
                    Surface(
                        color = CharcoalSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, CharcoalBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(user.displayName, style = MaterialTheme.typography.titleMedium, color = CrispWhite)
                                Text("${user.email} • ${user.accountStatus}", style = MaterialTheme.typography.labelSmall, color = MutedSlate)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = { assigningUser = user }) {
                                    Text("Role", color = VioletPro)
                                }
                                OutlinedButton(onClick = { adminViewModel.toggleUserAccountStatus(user) }) {
                                    Text(
                                        text = if (user.accountStatus == AccountStatus.ACTIVE.name) "Suspend" else "Restore",
                                        color = if (user.accountStatus == AccountStatus.ACTIVE.name) YouTubeRedBright else EmeraldGrowth
                                    )
                                }
                            }
                        }
                    }
                }
            }

            AdminSection.AUDIT_LOGS -> {
                if (auditLogs.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.History,
                            title = "No Admin Audit Entries",
                            description = "Every role assignment, payment confirmation, subscription edit, and ticket reply is logged immutably."
                        )
                    }
                } else {
                    items(auditLogs, key = { it.id }) { log ->
                        Surface(
                            color = CharcoalSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CharcoalBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(log.actionType, style = MaterialTheme.typography.labelMedium, color = ElectricBlue, fontWeight = FontWeight.Bold)
                                    Text(Formatters.formatDateTime(log.createdAt), style = MaterialTheme.typography.labelSmall, color = MutedSlate)
                                }
                                Text(log.summary, style = MaterialTheme.typography.bodyMedium, color = CrispWhite)
                                if (!log.transactionReference.isNullOrBlank() || log.amountInr != null) {
                                    Text(
                                        text = "Ref: ${log.transactionReference ?: "—"} • Decision: ${log.decision ?: log.actionType} • ${Formatters.formatCurrencyInr(log.amountInr ?: 0.0)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SoftSilver
                                    )
                                }
                                Text("Admin: ${log.actorEmail} (ID: ${log.actorUid.take(10)}) • ${log.actorRole}", style = MaterialTheme.typography.labelSmall, color = MutedSlate)
                            }
                        }
                    }
                }
            }
        }
    }

    // Payment Review Dialog
    reviewingPayment?.let { (pay, approve) ->
        val refLabel = pay.utrNumber?.takeIf { it.isNotBlank() } ?: pay.paymentReference
        var notes by remember {
            mutableStateOf(
                if (approve) "Verified UTR $refLabel received on ${pay.merchantUpiId ?: "bank ledger"}" else ""
            )
        }
        val amtText = if (pay.amountInr != null && pay.amountInr > 0) {
            "${Formatters.formatCurrencyInr(pay.amountInr)} (${Formatters.formatCurrencyUsd(pay.amountUsd)})"
        } else {
            Formatters.formatCurrencyUsd(pay.amountUsd)
        }
        AlertDialog(
            onDismissRequest = { reviewingPayment = null },
            containerColor = CharcoalSurface,
            titleContentColor = CrispWhite,
            title = { Text(if (approve) "Verify & Activate Subscription" else "Decline Payment Request") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${pay.userEmail}\nPlan: ${pay.planName} • $amtText",
                        color = CrispWhite
                    )
                    Text(
                        text = "UTR / Ref: $refLabel\nOrder Ref: ${pay.paymentReference}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricBlue
                    )
                    if (approve) {
                        Text(
                            text = "Confirm ONLY after checking that $amtText arrived in ${pay.merchantUpiId ?: "merchant account"}. Duplicate activations are blocked.",
                            style = MaterialTheme.typography.labelSmall,
                            color = com.example.ui.theme.AmberPending
                        )
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Admin Verification Notes") },
                        colors = darkTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        adminViewModel.reviewPayment(pay, approve, notes, plans)
                        reviewingPayment = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = if (approve) EmeraldGrowth else YouTubeRed)
                ) {
                    Text(if (approve) "Confirm Payment" else "Decline Payment")
                }
            },
            dismissButton = {
                TextButton(onClick = { reviewingPayment = null }) { Text("Cancel", color = MutedSlate) }
            }
        )
    }

    // Support Ticket Reply Dialog
    editingTicket?.let { ticket ->
        var reply by remember { mutableStateOf(ticket.adminReply.orEmpty()) }
        var targetStatus by remember { mutableStateOf(SupportStatus.RESOLVED) }
        AlertDialog(
            onDismissRequest = { editingTicket = null },
            containerColor = CharcoalSurface,
            titleContentColor = CrispWhite,
            title = { Text("Respond to Ticket") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(ticket.subject, style = MaterialTheme.typography.titleMedium, color = CrispWhite)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SupportStatus.entries.forEach { st ->
                            FilterChip(
                                selected = targetStatus == st,
                                onClick = { targetStatus = st },
                                label = { Text(st.name) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = reply,
                        onValueChange = { reply = it },
                        label = { Text("Support Response") },
                        colors = darkTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        adminViewModel.replySupportTicket(ticket, targetStatus, reply)
                        editingTicket = null
                    },
                    enabled = reply.trim().isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = YouTubeRed)
                ) {
                    Text("Send Reply")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingTicket = null }) { Text("Cancel", color = MutedSlate) }
            }
        )
    }

    // Edit Plan Dialog (Super Admin)
    editingPlan?.let { plan ->
        var priceText by remember { mutableStateOf(plan.priceUsd.toString()) }
        var daysText by remember { mutableStateOf(plan.durationDays.toString()) }
        var aiLimitText by remember { mutableStateOf(plan.aiMonthlyLimit.toString()) }
        AlertDialog(
            onDismissRequest = { editingPlan = null },
            containerColor = CharcoalSurface,
            titleContentColor = CrispWhite,
            title = { Text("Configure ${plan.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text("Price (USD)") },
                        colors = darkTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = daysText,
                        onValueChange = { daysText = it },
                        label = { Text("Duration (Days)") },
                        colors = darkTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = aiLimitText,
                        onValueChange = { aiLimitText = it },
                        label = { Text("Monthly AI Limit") },
                        colors = darkTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val updated = plan.copy(
                            priceUsd = priceText.toDoubleOrNull() ?: plan.priceUsd,
                            durationDays = daysText.toLongOrNull()?.coerceIn(1L, 3650L) ?: plan.durationDays,
                            aiMonthlyLimit = aiLimitText.toLongOrNull()?.coerceAtLeast(0L) ?: plan.aiMonthlyLimit
                        )
                        adminViewModel.savePlan(updated)
                        editingPlan = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = YouTubeRed)
                ) {
                    Text("Save Plan")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingPlan = null }) { Text("Cancel", color = MutedSlate) }
            }
        )
    }

    // Assign Admin Role Dialog (Super Admin)
    assigningUser?.let { targetUser ->
        var chosenRole by remember { mutableStateOf(AdminRoleType.PAYMENT_ADMIN) }
        AlertDialog(
            onDismissRequest = { assigningUser = null },
            containerColor = CharcoalSurface,
            titleContentColor = CrispWhite,
            title = { Text("Assign Admin Role") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(targetUser.email, color = SoftSilver)
                    AdminRoleType.entries.forEach { r ->
                        FilterChip(
                            selected = chosenRole == r,
                            onClick = { chosenRole = r },
                            label = { Text(r.label) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        adminViewModel.assignAdminRole(targetUser, chosenRole)
                        assigningUser = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = VioletPro, contentColor = CrispWhite)
                ) {
                    Text("Assign Role")
                }
            },
            dismissButton = {
                TextButton(onClick = { assigningUser = null }) { Text("Cancel", color = MutedSlate) }
            }
        )
    }
}
