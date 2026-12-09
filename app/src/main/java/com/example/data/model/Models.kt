package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AccountStatus {
    ACTIVE, SUSPENDED;
    companion object {
        fun safeParse(raw: String?): AccountStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class AdminRoleType(val label: String, val description: String) {
    SUPER_ADMIN("Super Admin", "Full platform control, admin role assignments, plans & audit logs"),
    PAYMENT_ADMIN("Payment Admin", "Review payment proofs, confirm/decline payments & view billing ledger"),
    SUBSCRIPTION_ADMIN("Subscription Admin", "Activate, extend & cancel user subscriptions"),
    SUPPORT_ADMIN("Support Admin", "Respond to & resolve user support tickets");

    companion object {
        fun safeParse(raw: String?): AdminRoleType? =
            entries.firstOrNull { it.name == raw }
    }
}

enum class PlanKey {
    FREE, PRO, PREMIUM;
    companion object {
        fun safeParse(raw: String?): PlanKey =
            entries.firstOrNull { it.name == raw } ?: FREE
    }
}

enum class SubscriptionStatus {
    FREE, ACTIVE, EXPIRED, CANCELLED;
    companion object {
        fun safeParse(raw: String?): SubscriptionStatus =
            entries.firstOrNull { it.name == raw } ?: FREE
    }
}

enum class PaymentMethod(val label: String) {
    UPI("UPI Transfer"),
    CARD_REF("Card Reference"),
    BANK_TRANSFER("Bank Wire / ACH"),
    CRYPTO("USDC / Crypto");

    companion object {
        fun safeParse(raw: String?): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: UPI
    }
}

enum class PaymentStatus {
    PENDING, CONFIRMED, DECLINED;
    companion object {
        fun safeParse(raw: String?): PaymentStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class DataSourceType {
    YOUTUBE_API, DEMO;
    companion object {
        fun safeParse(raw: String?): DataSourceType =
            entries.firstOrNull { it.name == raw } ?: DEMO
    }
}

enum class AiFeatureType(val title: String) {
    CHANNEL_AUDIT("Channel Audit"),
    VIDEO_IDEAS("Video Ideas"),
    SEO_METADATA("SEO & Hashtags"),
    THUMBNAIL_CONCEPT("Thumbnail Lab"),
    GROWTH_CHAT("Growth Coach");

    companion object {
        fun safeParse(raw: String?): AiFeatureType =
            entries.firstOrNull { it.name == raw } ?: CHANNEL_AUDIT
    }
}

enum class SupportCategory(val label: String) {
    BILLING("Billing & Payments"),
    YOUTUBE_OAUTH("YouTube OAuth"),
    AI_ASSISTANT("Gemini AI Studio"),
    GENERAL("General Inquiry");

    companion object {
        fun safeParse(raw: String?): SupportCategory =
            entries.firstOrNull { it.name == raw } ?: GENERAL
    }
}

enum class SupportStatus {
    OPEN, IN_PROGRESS, RESOLVED;
    companion object {
        fun safeParse(raw: String?): SupportStatus =
            entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val emailVerified: Boolean = false,
    val accountStatus: String = AccountStatus.ACTIVE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminRoleRecord(
    @DocumentId val id: String = "",
    val targetUid: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: String = AdminRoleType.SUPPORT_ADMIN.name,
    val active: Boolean = true,
    val assignedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SubscriptionPlan(
    @DocumentId val id: String = "",
    val planKey: String = PlanKey.FREE.name,
    val name: String = "",
    val tagline: String = "",
    val priceUsd: Double = 0.0,
    val durationDays: Long = 30L,
    val aiMonthlyLimit: Long = 5L,
    val analyticsHistoryDays: Long = 7L,
    val features: List<String> = emptyList(),
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

fun defaultPlansCatalog(): List<SubscriptionPlan> = listOf(
    SubscriptionPlan(
        id = "free",
        planKey = PlanKey.FREE.name,
        name = "Free Starter",
        tagline = "Connect your channel and test core AI insights",
        priceUsd = 0.0,
        durationDays = 30L,
        aiMonthlyLimit = 5L,
        analyticsHistoryDays = 7L,
        features = listOf(
            "7-day YouTube analytics window",
            "5 Gemini AI assistant runs / month",
            "Live YouTube OAuth channel sync",
            "Top 5 video performance breakdown"
        ),
        active = true
    ),
    SubscriptionPlan(
        id = "pro",
        planKey = PlanKey.PRO.name,
        name = "Pro Creator",
        tagline = "Deep 90-day analytics & daily AI production toolkit",
        priceUsd = 19.0,
        durationDays = 30L,
        aiMonthlyLimit = 100L,
        analyticsHistoryDays = 90L,
        features = listOf(
            "7D, 28D & 90D analytics history",
            "100 Gemini AI runs / month",
            "Structured SEO titles, tags & thumbnails",
            "Multi-turn AI Growth Coach chat"
        ),
        active = true
    ),
    SubscriptionPlan(
        id = "premium",
        planKey = PlanKey.PREMIUM.name,
        name = "Premium Studio",
        tagline = "Unlimited scale for MCNs, teams & high-growth channels",
        priceUsd = 49.0,
        durationDays = 30L,
        aiMonthlyLimit = 5000L,
        analyticsHistoryDays = 365L,
        features = listOf(
            "Full 365-day retention & deep audits",
            "5,000 Gemini AI runs / month",
            "Priority support & billing concierge",
            "Complete video & revenue growth playbook"
        ),
        active = true
    )
)

@Keep
@IgnoreExtraProperties
data class UserSubscription(
    @DocumentId val id: String = "",
    val userId: String = "",
    val planId: String = "free",
    val planName: String = "Free Starter",
    val status: String = SubscriptionStatus.FREE.name,
    val aiMonthlyLimit: Long = 5L,
    val analyticsHistoryDays: Long = 7L,
    val startsAt: Timestamp? = null,
    val expiresAt: Timestamp? = null,
    val lastPaymentId: String? = null,
    val updatedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object PaymentConstants {
    const val MERCHANT_UPI_ID = "8817245878@fam"
    const val MERCHANT_NAME = "ANALYTYUBE"
}

@Keep
@IgnoreExtraProperties
data class PaymentRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val planId: String = "",
    val planName: String = "",
    val amountUsd: Double = 0.0,
    val amountInr: Double? = null,
    val currency: String = "INR",
    val merchantUpiId: String? = null,
    val paymentMethod: String = PaymentMethod.UPI.name,
    val paymentReference: String = "",
    val utrNumber: String? = null,
    val qrPayload: String? = null,
    val status: String = PaymentStatus.PENDING.name,
    val decision: String? = null,
    val userNotes: String? = null,
    val adminNotes: String? = null,
    val reviewedByUid: String? = null,
    val reviewedByEmail: String? = null,
    val reviewedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class YouTubeChannel(
    @DocumentId val id: String = "",
    val userId: String = "",
    val channelId: String = "",
    val channelTitle: String = "",
    val customUrl: String = "",
    val description: String = "",
    val thumbnailUrl: String = "",
    val subscriberCount: Long = 0L,
    val viewCount: Long = 0L,
    val videoCount: Long = 0L,
    val dataSource: String = DataSourceType.YOUTUBE_API.name,
    val connectedEmail: String? = null,
    val lastSyncedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DailyMetricPoint(
    val date: String = "",
    val views: Long = 0L,
    val watchMinutes: Long = 0L,
    val subscribersGained: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class VideoPerformance(
    val videoId: String = "",
    val title: String = "",
    val thumbnailUrl: String = "",
    val publishedAt: String = "",
    val views: Long = 0L,
    val likes: Long = 0L,
    val comments: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class YouTubeAnalyticsSnapshot(
    @DocumentId val id: String = "",
    val userId: String = "",
    val channelId: String = "",
    val rangeDays: Long = 28L,
    val totalViews: Long = 0L,
    val watchTimeMinutes: Long = 0L,
    val avgViewDurationSec: Long = 0L,
    val subscribersGained: Long = 0L,
    val subscribersLost: Long = 0L,
    val dataSource: String = DataSourceType.YOUTUBE_API.name,
    val dailySeries: List<Map<String, Any>> = emptyList(),
    val topVideos: List<Map<String, Any>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedDailySeries(): List<DailyMetricPoint> = dailySeries.map { raw ->
        DailyMetricPoint(
            date = raw["date"] as? String ?: "",
            views = (raw["views"] as? Number)?.toLong() ?: 0L,
            watchMinutes = (raw["watchMinutes"] as? Number)?.toLong() ?: 0L,
            subscribersGained = (raw["subscribersGained"] as? Number)?.toLong() ?: 0L
        )
    }

    fun parsedTopVideos(): List<VideoPerformance> = topVideos.map { raw ->
        VideoPerformance(
            videoId = raw["videoId"] as? String ?: "",
            title = raw["title"] as? String ?: "Untitled Video",
            thumbnailUrl = raw["thumbnailUrl"] as? String ?: "",
            publishedAt = raw["publishedAt"] as? String ?: "",
            views = (raw["views"] as? Number)?.toLong() ?: 0L,
            likes = (raw["likes"] as? Number)?.toLong() ?: 0L,
            comments = (raw["comments"] as? Number)?.toLong() ?: 0L
        )
    }
}

@Keep
@IgnoreExtraProperties
data class AiUsageRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val featureType: String = AiFeatureType.CHANNEL_AUDIT.name,
    val promptSummary: String = "",
    val responsePreview: String = "",
    val modelName: String = "",
    val monthKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SupportRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val subject: String = "",
    val category: String = SupportCategory.GENERAL.name,
    val message: String = "",
    val status: String = SupportStatus.OPEN.name,
    val adminReply: String? = null,
    val handledByUid: String? = null,
    val handledByEmail: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminActivityLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorEmail: String = "",
    val actorRole: String = "",
    val actionType: String = "",
    val targetCollection: String = "",
    val targetId: String = "",
    val summary: String = "",
    val decision: String? = null,
    val amountUsd: Double? = null,
    val amountInr: Double? = null,
    val transactionReference: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)
