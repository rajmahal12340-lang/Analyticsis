package com.example.core

import com.google.firebase.Timestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    fun compactNumber(value: Long): String {
        return when {
            value >= 1_000_000_000L -> String.format(Locale.US, "%.2fB", value / 1_000_000_000.0)
            value >= 1_000_000L -> String.format(Locale.US, "%.2fM", value / 1_000_000.0)
            value >= 1_000L -> String.format(Locale.US, "%.1fK", value / 1_000.0)
            else -> NumberFormat.getIntegerInstance(Locale.US).format(value)
        }
    }

    fun formatWatchHours(minutes: Long): String {
        val hours = minutes / 60.0
        return when {
            hours >= 1000.0 -> "${compactNumber(hours.toLong())} hrs"
            hours >= 10.0 -> String.format(Locale.US, "%.0f hrs", hours)
            else -> String.format(Locale.US, "%.1f hrs", hours)
        }
    }

    fun formatDurationSeconds(seconds: Long): String {
        val mins = seconds / 60
        val secs = seconds % 60
        return String.format(Locale.US, "%d:%02d", mins, secs)
    }

    fun formatTimestamp(timestamp: Timestamp?, pattern: String = "MMM d, yyyy"): String {
        val date = timestamp?.toDate() ?: return "Pending"
        return SimpleDateFormat(pattern, Locale.US).format(date)
    }

    fun formatDateTime(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: return "Just now"
        return SimpleDateFormat("MMM d, HH:mm", Locale.US).format(date)
    }

    fun currentMonthKey(): String {
        return SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
    }

    fun formatCurrencyUsd(amount: Double): String {
        return if (amount == 0.0) "$0" else String.format(Locale.US, "$%.2f", amount)
    }

    fun usdToInr(usd: Double): Double {
        if (usd <= 0.0) return 0.0
        return kotlin.math.round(usd * 84.0)
    }

    fun formatCurrencyInr(amountInr: Double): String {
        if (amountInr <= 0.0) return "₹0"
        val formatter = NumberFormat.getNumberInstance(Locale("en", "IN"))
        formatter.maximumFractionDigits = 2
        formatter.minimumFractionDigits = if (amountInr % 1.0 == 0.0) 0 else 2
        return "₹${formatter.format(amountInr)}"
    }

    fun generateCheckoutReference(planKey: String): String {
        val randomSuffix = (100000..999999).random()
        val timeTag = (System.currentTimeMillis() / 1000L) % 10000L
        return "ATB-${planKey.uppercase().take(4)}-$timeTag$randomSuffix"
    }

    fun normalizeUtrKey(rawUtr: String): String {
        val cleaned = rawUtr.trim().uppercase(Locale.US).replace(Regex("[^A-Z0-9_-]"), "")
        return "UTR_${cleaned.take(64)}"
    }

    fun daysRemainingLabel(expiresAt: Timestamp?): String {
        val expMillis = expiresAt?.toDate()?.time ?: return "No expiry"
        val diffMillis = expMillis - System.currentTimeMillis()
        if (diffMillis <= 0L) return "Expired"
        val days = (diffMillis / 86_400_000L).coerceAtLeast(0L)
        return if (days == 0L) "Expires today" else "$days days left"
    }
}
