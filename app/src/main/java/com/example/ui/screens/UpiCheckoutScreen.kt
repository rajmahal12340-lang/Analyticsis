package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.Formatters
import com.example.core.QrCodeGenerator
import com.example.data.model.PaymentConstants
import com.example.data.model.PaymentMethod
import com.example.data.model.SubscriptionPlan
import com.example.ui.components.NoticeBanner
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberPending
import com.example.ui.theme.AmberSurface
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
import com.example.ui.theme.YouTubeRed
import com.example.ui.theme.YouTubeRedBright
import com.example.ui.viewmodel.BillingSupportViewModel

@Composable
fun UpiCheckoutScreen(
    plan: SubscriptionPlan,
    billingViewModel: BillingSupportViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val isSubmitting by billingViewModel.isSubmitting.collectAsStateWithLifecycle()
    val errorMsg by billingViewModel.errorMessage.collectAsStateWithLifecycle()

    var selectedMethod by remember { mutableStateOf(PaymentMethod.UPI) }
    val checkoutReference = remember(plan.planKey) {
        Formatters.generateCheckoutReference(plan.planKey)
    }
    val amountInr = remember(plan.priceUsd) {
        Formatters.usdToInr(plan.priceUsd)
    }
    val upiQrPayload = remember(plan.planKey, amountInr, checkoutReference) {
        QrCodeGenerator.buildUpiPaymentUri(
            merchantUpiId = PaymentConstants.MERCHANT_UPI_ID,
            merchantName = PaymentConstants.MERCHANT_NAME,
            amountInr = amountInr,
            paymentReference = checkoutReference,
            transactionNote = "AnalyTube ${plan.name} (${plan.durationDays}d)"
        )
    }
    val qrBitmap = remember(upiQrPayload) {
        QrCodeGenerator.generateQrBitmap(upiQrPayload, pixelSize = 680)
    }

    var utrOrRefInput by remember { mutableStateOf("") }
    var userNotes by remember { mutableStateOf("") }

    val cleanedUtr = utrOrRefInput.trim()
    val isUpiValid = if (selectedMethod == PaymentMethod.UPI) {
        cleanedUtr.matches(Regex("^[A-Za-z0-9_\\-]{6,60}$"))
    } else {
        cleanedUtr.length in 4..80
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Checkout Navigation Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("checkout_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Plans",
                            tint = CrispWhite
                        )
                    }
                    Column {
                        Text(
                            text = "Checkout • ${plan.name}",
                            style = MaterialTheme.typography.titleLarge,
                            color = CrispWhite
                        )
                        Text(
                            text = "Dynamic UPI QR & Admin Verification",
                            style = MaterialTheme.typography.labelMedium,
                            color = MutedSlate
                        )
                    }
                }
                StatusPill(
                    label = "MANUAL VERIFY",
                    containerColor = AmberSurface,
                    contentColor = AmberPending
                )
            }
        }

        item {
            NoticeBanner(
                message = errorMsg,
                isError = true,
                onDismiss = { billingViewModel.clearFeedback() }
            )
        }

        // Order Summary Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, YouTubeRed.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = plan.name,
                                style = MaterialTheme.typography.titleLarge,
                                color = CrispWhite
                            )
                            Text(
                                text = "${plan.durationDays} days • ${plan.aiMonthlyLimit} AI runs/mo • ${plan.analyticsHistoryDays}D history",
                                style = MaterialTheme.typography.labelMedium,
                                color = SoftSilver
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = Formatters.formatCurrencyInr(amountInr),
                                style = MaterialTheme.typography.headlineMedium,
                                color = EmeraldGrowth,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${Formatters.formatCurrencyUsd(plan.priceUsd)} USD eq.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedSlate
                            )
                        }
                    }
                }
            }
        }

        // Payment Method Selector
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PaymentMethod.entries) { method ->
                    val selected = selectedMethod == method
                    FilterChip(
                        selected = selected,
                        onClick = { selectedMethod = method },
                        label = {
                            Text(
                                text = if (method == PaymentMethod.UPI) "UPI QR (${PaymentConstants.MERCHANT_UPI_ID})" else method.label
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CrimsonContainer,
                            selectedLabelColor = YouTubeRedBright,
                            containerColor = CharcoalSurface,
                            labelColor = MutedSlate
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = CharcoalBorder,
                            selectedBorderColor = YouTubeRed
                        ),
                        modifier = Modifier.testTag("checkout_method_${method.name.lowercase()}")
                    )
                }
            }
        }

        // Dynamic UPI QR Code & Details Card
        if (selectedMethod == PaymentMethod.UPI) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, CharcoalBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.QrCode2, contentDescription = null, tint = YouTubeRedBright)
                            Text(
                                text = "Scan & Pay via Any UPI App",
                                style = MaterialTheme.typography.titleMedium,
                                color = CrispWhite
                            )
                        }

                        // High-Contrast Scannable QR Container
                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(2.dp, CrispWhite),
                            modifier = Modifier.size(228.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(10.dp)
                            ) {
                                Image(
                                    bitmap = qrBitmap,
                                    contentDescription = "Dynamic UPI QR code for ${Formatters.formatCurrencyInr(amountInr)} to ${PaymentConstants.MERCHANT_UPI_ID}",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("upi_qr_image")
                                )
                            }
                        }

                        StatusPill(
                            label = "GPAY • PHONEPE • PAYTM • FAMPAY • BHIM",
                            containerColor = EmeraldSurface,
                            contentColor = EmeraldGrowth
                        )

                        HorizontalDivider(color = CharcoalBorder)

                        // Merchant UPI Details Table
                        CheckoutDetailRow(
                            label = "Merchant UPI ID",
                            value = PaymentConstants.MERCHANT_UPI_ID,
                            onCopy = {
                                clipboard.setText(AnnotatedString(PaymentConstants.MERCHANT_UPI_ID))
                                Toast.makeText(context, "Copied UPI ID: ${PaymentConstants.MERCHANT_UPI_ID}", Toast.LENGTH_SHORT).show()
                            }
                        )
                        CheckoutDetailRow(
                            label = "Dynamic Amount",
                            value = "${Formatters.formatCurrencyInr(amountInr)} (${Formatters.formatCurrencyUsd(plan.priceUsd)})"
                        )
                        CheckoutDetailRow(
                            label = "Order Reference",
                            value = checkoutReference,
                            onCopy = {
                                clipboard.setText(AnnotatedString(checkoutReference))
                                Toast.makeText(context, "Copied Reference: $checkoutReference", Toast.LENGTH_SHORT).show()
                            }
                        )

                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(upiQrPayload))
                                try {
                                    context.startActivity(intent)
                                } catch (_: ActivityNotFoundException) {
                                    Toast.makeText(
                                        context,
                                        "No UPI app found on this device. Scan the QR code using your phone's UPI app.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("open_upi_app_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                tint = ElectricBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Open Installed UPI App", color = ElectricBlue)
                        }
                    }
                }
            }
        }

        // Strict Verification Warning Card
        item {
            Surface(
                color = AmberSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, AmberPending.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Filled.Security, contentDescription = null, tint = AmberPending)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Verification Required Before Activation",
                            style = MaterialTheme.typography.titleMedium,
                            color = AmberPending
                        )
                        Text(
                            text = "Scanning the QR code or submitting a UTR is NOT proof of payment. Your request is saved with PENDING status and your ${plan.name} subscription unlocks only after a Payment Admin verifies the transaction on ${PaymentConstants.MERCHANT_UPI_ID}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SoftSilver
                        )
                    }
                }
            }
        }

        // UTR Submission Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, CharcoalBorder)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = YouTubeRedBright)
                        Text(
                            text = if (selectedMethod == PaymentMethod.UPI) {
                                "Step 2: Submit UPI Transaction Reference (UTR)"
                            } else {
                                "Submit Payment Reference"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = CrispWhite
                        )
                    }

                    OutlinedTextField(
                        value = utrOrRefInput,
                        onValueChange = { utrOrRefInput = it },
                        label = {
                            Text(
                                if (selectedMethod == PaymentMethod.UPI) {
                                    "UPI UTR / Ref Number (e.g. 434412345678)"
                                } else {
                                    "Transaction / Reference ID"
                                }
                            )
                        },
                        supportingText = {
                            Text(
                                text = if (selectedMethod == PaymentMethod.UPI) {
                                    "6–60 letters/digits, no spaces. Duplicate UTRs are automatically blocked."
                                } else {
                                    "Minimum 4 characters."
                                },
                                color = MutedSlate
                            )
                        },
                        singleLine = true,
                        colors = darkTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("checkout_utr_input")
                    )

                    OutlinedTextField(
                        value = userNotes,
                        onValueChange = { userNotes = it },
                        label = { Text("Payer Name / Notes for Admin (Optional)") },
                        colors = darkTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("checkout_notes_input")
                    )

                    Button(
                        onClick = {
                            billingViewModel.submitPaymentRequest(
                                plan = plan,
                                method = selectedMethod,
                                reference = if (selectedMethod == PaymentMethod.UPI) checkoutReference else cleanedUtr,
                                utrNumber = if (selectedMethod == PaymentMethod.UPI) cleanedUtr else null,
                                amountInr = amountInr,
                                qrPayload = if (selectedMethod == PaymentMethod.UPI) upiQrPayload else null,
                                notes = userNotes,
                                onSubmitted = onNavigateBack
                            )
                        },
                        enabled = !isSubmitting && isUpiValid,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = YouTubeRed,
                            contentColor = CrispWhite
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("checkout_submit_utr_button")
                    ) {
                        Text(
                            text = if (isSubmitting) "Submitting..." else "Submit Payment Request (PENDING)",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckoutDetailRow(
    label: String,
    value: String,
    onCopy: (() -> Unit)? = null
) {
    Surface(
        color = ElevatedCharcoal,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MutedSlate)
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CrispWhite,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (onCopy != null) {
                IconButton(onClick = onCopy) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = "Copy $label",
                        tint = ElectricBlue,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
