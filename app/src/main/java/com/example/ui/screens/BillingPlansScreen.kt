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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.Formatters
import com.example.core.UiState
import com.example.data.model.PaymentRequest
import com.example.data.model.SubscriptionPlan
import com.example.data.model.UserSubscription
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.StatusPill
import com.example.ui.components.paymentStatusColors
import com.example.ui.components.subscriptionStatusColors
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElevatedCharcoal
import com.example.ui.theme.EmeraldGrowth
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.SoftSilver
import com.example.ui.theme.YouTubeRed
import com.example.ui.theme.YouTubeRedBright
import com.example.ui.viewmodel.BillingSupportViewModel
import com.example.ui.viewmodel.MainDashboardViewModel

@Composable
fun BillingPlansScreen(
    dashboardViewModel: MainDashboardViewModel,
    billingViewModel: BillingSupportViewModel,
    onOpenCheckout: (SubscriptionPlan) -> Unit,
    modifier: Modifier = Modifier
) {
    val subscription by dashboardViewModel.subscription.collectAsStateWithLifecycle()
    val plans by dashboardViewModel.plansCatalog.collectAsStateWithLifecycle()
    val paymentsState by billingViewModel.userPayments.collectAsStateWithLifecycle()
    val feedback by billingViewModel.feedbackMessage.collectAsStateWithLifecycle()
    val error by billingViewModel.errorMessage.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            CurrentSubscriptionCard(subscription = subscription)
        }

        item {
            NoticeBanner(
                message = error ?: feedback,
                isError = error != null,
                onDismiss = { billingViewModel.clearFeedback() }
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Subscription Plans",
                    style = MaterialTheme.typography.titleLarge,
                    color = CrispWhite
                )
                Text(
                    text = "Pay for Pro or Premium via dynamic UPI QR (8817245878@fam). Payments remain PENDING until verified by a Payment Admin.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSlate
                )
            }
        }

        items(plans, key = { it.id.ifBlank { it.planKey } }) { plan ->
            PlanTierCard(
                plan = plan,
                isCurrentPlan = subscription.planId.equals(plan.id.ifBlank { plan.planKey.lowercase() }, ignoreCase = true) &&
                    (subscription.status == "ACTIVE" || subscription.status == "FREE"),
                onRequestUpgrade = { onOpenCheckout(plan) }
            )
        }

        item {
            Text(
                text = "Your Payment Verification History",
                style = MaterialTheme.typography.titleLarge,
                color = CrispWhite,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        when (val state = paymentsState) {
            is UiState.Loading -> Unit
            is UiState.Error -> item {
                NoticeBanner(message = state.message, isError = true, onDismiss = {})
            }
            is UiState.Success -> {
                if (state.data.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.ReceiptLong,
                            title = "No Payment Requests Yet",
                            description = "When you scan the UPI QR and submit a UTR for Pro or Premium, its real verification status appears here."
                        )
                    }
                } else {
                    items(state.data, key = { it.id }) { payment ->
                        UserPaymentHistoryCard(payment = payment)
                    }
                }
            }
        }
    }
}

@Composable
private fun CurrentSubscriptionCard(subscription: UserSubscription) {
    val (bg, fg) = subscriptionStatusColors(subscription.status)
    Card(
        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = YouTubeRedBright)
                    Text("Current Membership", style = MaterialTheme.typography.titleMedium, color = CrispWhite)
                }
                StatusPill(label = subscription.status, containerColor = bg, contentColor = fg)
            }
            Text(
                text = subscription.planName,
                style = MaterialTheme.typography.headlineMedium,
                color = CrispWhite
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "AI Limit: ${subscription.aiMonthlyLimit}/mo • ${subscription.analyticsHistoryDays}D History",
                    style = MaterialTheme.typography.labelMedium,
                    color = SoftSilver
                )
                Text(
                    text = Formatters.daysRemainingLabel(subscription.expiresAt),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (subscription.status == "ACTIVE") EmeraldGrowth else MutedSlate,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = "Subscription Expiry Date: ${Formatters.formatTimestamp(subscription.expiresAt)}",
                style = MaterialTheme.typography.labelMedium,
                color = MutedSlate
            )
        }
    }
}

@Composable
private fun PlanTierCard(
    plan: SubscriptionPlan,
    isCurrentPlan: Boolean,
    onRequestUpgrade: () -> Unit
) {
    val isHighlighted = plan.planKey == "PRO"
    val inrPrice = Formatters.usdToInr(plan.priceUsd)
    Card(
        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, if (isHighlighted) YouTubeRed else CharcoalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(plan.name, style = MaterialTheme.typography.titleLarge, color = CrispWhite)
                    Text(plan.tagline, style = MaterialTheme.typography.bodyMedium, color = MutedSlate)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (plan.priceUsd > 0) Formatters.formatCurrencyInr(inrPrice) else "$0",
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (plan.priceUsd > 0) YouTubeRedBright else EmeraldGrowth
                    )
                    Text(
                        text = if (plan.priceUsd > 0) {
                            "${Formatters.formatCurrencyUsd(plan.priceUsd)} / ${plan.durationDays}d"
                        } else {
                            "/ ${plan.durationDays} days"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSlate
                    )
                }
            }

            plan.features.forEach { feature ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = EmeraldGrowth,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(feature, style = MaterialTheme.typography.bodyMedium, color = SoftSilver)
                }
            }

            if (plan.priceUsd > 0.0) {
                Button(
                    onClick = onRequestUpgrade,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isCurrentPlan) ElevatedCharcoal else YouTubeRed,
                        contentColor = CrispWhite
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("upgrade_plan_${plan.planKey.lowercase()}")
                ) {
                    Icon(Icons.Filled.CreditCard, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isCurrentPlan) {
                            "Renew / Extend via UPI QR"
                        } else {
                            "Pay via UPI QR (${Formatters.formatCurrencyInr(inrPrice)})"
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else if (isCurrentPlan) {
                OutlinedButton(
                    onClick = {},
                    enabled = false,
                    border = BorderStroke(1.dp, CharcoalBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Text("Active Starter Tier", color = MutedSlate)
                }
            }
        }
    }
}

@Composable
private fun UserPaymentHistoryCard(payment: PaymentRequest) {
    val (bg, fg) = paymentStatusColors(payment.status)
    val amountDisplay = buildString {
        if (payment.amountInr != null && payment.amountInr > 0) {
            append(Formatters.formatCurrencyInr(payment.amountInr))
            append(" (")
            append(Formatters.formatCurrencyUsd(payment.amountUsd))
            append(")")
        } else {
            append(Formatters.formatCurrencyUsd(payment.amountUsd))
        }
    }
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
                Text(
                    text = "${payment.planName} • $amountDisplay",
                    style = MaterialTheme.typography.titleMedium,
                    color = CrispWhite
                )
                StatusPill(label = payment.status, containerColor = bg, contentColor = fg)
            }
            if (!payment.merchantUpiId.isNullOrBlank()) {
                Text(
                    text = "UPI ID: ${payment.merchantUpiId} • UTR: ${payment.utrNumber ?: payment.paymentReference}",
                    style = MaterialTheme.typography.labelMedium,
                    color = SoftSilver
                )
            }
            Text(
                text = "Order Ref: ${payment.paymentReference} (${payment.paymentMethod}) • ${Formatters.formatDateTime(payment.createdAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MutedSlate
            )
            if (payment.status == "PENDING") {
                Text(
                    text = "Awaiting Payment Admin verification before plan activation.",
                    style = MaterialTheme.typography.labelSmall,
                    color = com.example.ui.theme.AmberPending
                )
            } else if (!payment.reviewedByEmail.isNullOrBlank()) {
                Text(
                    text = "Decision: ${payment.decision ?: payment.status} by ${payment.reviewedByEmail} (${Formatters.formatDateTime(payment.reviewedAt)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = com.example.ui.theme.ElectricBlue
                )
            }
            if (!payment.adminNotes.isNullOrBlank()) {
                Text(
                    text = "Admin Note: ${payment.adminNotes}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SoftSilver
                )
            }
        }
    }
}
