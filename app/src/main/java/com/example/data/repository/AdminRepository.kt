package com.example.data.repository

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.core.unwrapFirestoreError
import com.example.data.model.AccountStatus
import com.example.data.model.AdminActivityLog
import com.example.data.model.AdminRoleRecord
import com.example.data.model.AdminRoleType
import com.example.data.model.PaymentRequest
import com.example.data.model.PaymentStatus
import com.example.data.model.SubscriptionPlan
import com.example.data.model.SubscriptionStatus
import com.example.data.model.SupportRequest
import com.example.data.model.SupportStatus
import com.example.data.model.UserProfile
import com.example.data.model.UserSubscription
import com.example.data.model.defaultPlansCatalog
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date

class AdminRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireAdminActor(): Pair<String, String> {
        val user = auth.currentUser ?: throw IllegalStateException("Admin session required.")
        return user.uid to (user.email ?: "admin@analytube.app")
    }

    fun observeAllUsers(): Flow<List<UserProfile>> = flow {
        val path = "users"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    handleFirestoreError(root, OperationType.LIST, path)
                    throw root
                }
        )
    }

    fun observeAdminRoles(): Flow<List<AdminRoleRecord>> = flow {
        val path = "admin_roles"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AdminRoleRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    handleFirestoreError(root, OperationType.LIST, path)
                    throw root
                }
        )
    }

    fun observeAllPayments(): Flow<List<PaymentRequest>> = flow {
        val path = "payments"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PaymentRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    handleFirestoreError(root, OperationType.LIST, path)
                    throw root
                }
        )
    }

    fun observeAllSubscriptions(): Flow<List<UserSubscription>> = flow {
        val path = "subscriptions"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserSubscription::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    handleFirestoreError(root, OperationType.LIST, path)
                    throw root
                }
        )
    }

    fun observeAllSupportRequests(): Flow<List<SupportRequest>> = flow {
        val path = "support_requests"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SupportRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    handleFirestoreError(root, OperationType.LIST, path)
                    throw root
                }
        )
    }

    fun observeAdminActivityLogs(): Flow<List<AdminActivityLog>> = flow {
        val path = "admin_activity_logs"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AdminActivityLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    handleFirestoreError(root, OperationType.LIST, path)
                    throw root
                }
        )
    }

    suspend fun reviewPaymentAndActivateIfConfirmed(
        payment: PaymentRequest,
        approve: Boolean,
        adminNotes: String,
        plansCatalog: List<SubscriptionPlan>,
        actorRole: AdminRoleType
    ): Result<Unit> {
        return try {
            val (actorUid, actorEmail) = requireAdminActor()
            require(payment.id.isNotBlank()) { "Payment ID missing." }
            require(payment.status == PaymentStatus.PENDING.name) {
                "Only PENDING payments can be reviewed."
            }

            val payRef = db.collection("payments").document(payment.id)
            val subRef = db.collection("subscriptions").document(payment.userId)
            val logRef = db.collection("admin_activity_logs").document()

            val newStatus = if (approve) PaymentStatus.CONFIRMED.name else PaymentStatus.DECLINED.name
            val cleanNotes = adminNotes.trim().takeIf { it.isNotEmpty() }?.take(300)

            val matchedPlan = plansCatalog.firstOrNull {
                it.id.equals(payment.planId, ignoreCase = true) ||
                    it.planKey.equals(payment.planId, ignoreCase = true)
            } ?: defaultPlansCatalog().firstOrNull {
                it.id.equals(payment.planId, ignoreCase = true)
            } ?: defaultPlansCatalog()[1]

            db.runTransaction { tx ->
                // 1. Re-read payment & subscription atomically inside the transaction
                val paySnap = tx.get(payRef)
                if (!paySnap.exists()) {
                    throw IllegalStateException("Payment record no longer exists.")
                }
                val liveStatus = paySnap.getString("status")
                if (liveStatus != PaymentStatus.PENDING.name) {
                    throw IllegalStateException(
                        "Duplicate review prevented: payment is already $liveStatus."
                    )
                }

                val existingSub = tx.get(subRef)
                if (approve && existingSub.exists() && existingSub.getString("lastPaymentId") == payment.id) {
                    throw IllegalStateException(
                        "Duplicate activation prevented: payment ${payment.id} already activated this subscription."
                    )
                }

                // 2. Update payment with admin decision, ID & timestamps
                val payUpdate = mutableMapOf<String, Any?>(
                    "status" to newStatus,
                    "decision" to newStatus,
                    "adminNotes" to cleanNotes,
                    "reviewedByUid" to actorUid,
                    "reviewedByEmail" to actorEmail.take(200),
                    "reviewedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                tx.update(payRef, payUpdate)

                // 3. Activate subscription ONLY on verified CONFIRMED approval
                if (approve) {
                    val nowMillis = System.currentTimeMillis()
                    val currentExpiry = existingSub.getTimestamp("expiresAt")?.toDate()?.time ?: 0L
                    val existingStatus = existingSub.getString("status")
                    val baseMillis = if (existingSub.exists() && existingStatus == SubscriptionStatus.ACTIVE.name) {
                        maxOf(nowMillis, currentExpiry)
                    } else {
                        nowMillis
                    }
                    val expiryDate = Timestamp(Date(baseMillis + matchedPlan.durationDays * 86_400_000L))

                    val subFields = mutableMapOf<String, Any>(
                        "userId" to payment.userId,
                        "planId" to matchedPlan.id.ifBlank { matchedPlan.planKey.lowercase() },
                        "planName" to matchedPlan.name.take(60),
                        "status" to SubscriptionStatus.ACTIVE.name,
                        "aiMonthlyLimit" to matchedPlan.aiMonthlyLimit,
                        "analyticsHistoryDays" to matchedPlan.analyticsHistoryDays,
                        "startsAt" to FieldValue.serverTimestamp(),
                        "expiresAt" to expiryDate,
                        "lastPaymentId" to payment.id,
                        "updatedByUid" to actorUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (!existingSub.exists()) {
                        subFields["createdAt"] = FieldValue.serverTimestamp()
                        tx.set(subRef, subFields)
                    } else {
                        tx.update(
                            subRef,
                            subFields.filterKeys { it != "userId" && it != "createdAt" }
                        )
                    }
                }

                // 4. Write immutable audit log with admin ID, decision, amount, reference & timestamp
                val txRef = payment.utrNumber?.takeIf { it.isNotBlank() } ?: payment.paymentReference
                val logMap = mutableMapOf<String, Any?>(
                    "actorUid" to actorUid,
                    "actorEmail" to actorEmail.take(200),
                    "actorRole" to actorRole.name,
                    "actionType" to if (approve) "CONFIRM_PAYMENT" else "DECLINE_PAYMENT",
                    "targetCollection" to "payments",
                    "targetId" to payment.id,
                    "decision" to newStatus,
                    "amountUsd" to payment.amountUsd,
                    "amountInr" to payment.amountInr,
                    "transactionReference" to txRef.take(120),
                    "summary" to "${if (approve) "Confirmed" else "Declined"} ${payment.planName} ($txRef) for ${payment.userEmail}".take(400),
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                tx.set(logRef, logMap)
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "payments/${payment.id}")
            Result.failure(e)
        }
    }

    suspend fun manageUserSubscription(
        targetUserId: String,
        plan: SubscriptionPlan,
        newStatus: SubscriptionStatus,
        durationDays: Long,
        actorRole: AdminRoleType
    ): Result<Unit> {
        return try {
            val (actorUid, actorEmail) = requireAdminActor()
            require(targetUserId.isNotBlank()) { "Target user ID required." }
            require(durationDays in 1L..3650L) { "Duration must be 1 to 3650 days." }

            val subRef = db.collection("subscriptions").document(targetUserId)
            val existing = subRef.get().await()
            val baseMillis = if (existing.exists() && newStatus == SubscriptionStatus.ACTIVE) {
                val currentExp = existing.getTimestamp("expiresAt")?.toDate()?.time ?: 0L
                maxOf(System.currentTimeMillis(), currentExp)
            } else {
                System.currentTimeMillis()
            }
            val newExpiry = Timestamp(Date(baseMillis + durationDays * 86_400_000L))

            val batch = db.batch()
            if (!existing.exists()) {
                batch.set(
                    subRef,
                    mapOf(
                        "userId" to targetUserId,
                        "planId" to plan.id.ifBlank { plan.planKey.lowercase() },
                        "planName" to plan.name.take(60),
                        "status" to newStatus.name,
                        "aiMonthlyLimit" to plan.aiMonthlyLimit,
                        "analyticsHistoryDays" to plan.analyticsHistoryDays,
                        "startsAt" to FieldValue.serverTimestamp(),
                        "expiresAt" to newExpiry,
                        "updatedByUid" to actorUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    subRef,
                    mapOf(
                        "planId" to plan.id.ifBlank { plan.planKey.lowercase() },
                        "planName" to plan.name.take(60),
                        "status" to newStatus.name,
                        "aiMonthlyLimit" to plan.aiMonthlyLimit,
                        "analyticsHistoryDays" to plan.analyticsHistoryDays,
                        "startsAt" to FieldValue.serverTimestamp(),
                        "expiresAt" to newExpiry,
                        "updatedByUid" to actorUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val action = when (newStatus) {
                SubscriptionStatus.CANCELLED -> "CANCEL_SUBSCRIPTION"
                SubscriptionStatus.ACTIVE -> "ACTIVATE_SUBSCRIPTION"
                else -> "EXTEND_SUBSCRIPTION"
            }
            val logRef = db.collection("admin_activity_logs").document()
            batch.set(
                logRef,
                mapOf(
                    "actorUid" to actorUid,
                    "actorEmail" to actorEmail.take(200),
                    "actorRole" to actorRole.name,
                    "actionType" to action,
                    "targetCollection" to "subscriptions",
                    "targetId" to targetUserId,
                    "summary" to "Set subscription for $targetUserId to ${plan.name} (${newStatus.name}, ${durationDays}d)".take(400),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "subscriptions/$targetUserId")
            Result.failure(e)
        }
    }

    suspend fun replySupportRequest(
        ticket: SupportRequest,
        newStatus: SupportStatus,
        adminReply: String,
        actorRole: AdminRoleType
    ): Result<Unit> {
        return try {
            val (actorUid, actorEmail) = requireAdminActor()
            val cleanReply = adminReply.trim()
            require(cleanReply.isNotEmpty() && cleanReply.length <= 1500) {
                "Admin reply must be 1 to 1500 characters."
            }

            val batch = db.batch()
            val ticketRef = db.collection("support_requests").document(ticket.id)
            batch.update(
                ticketRef,
                mapOf(
                    "status" to newStatus.name,
                    "adminReply" to cleanReply,
                    "handledByUid" to actorUid,
                    "handledByEmail" to actorEmail.take(200),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val logRef = db.collection("admin_activity_logs").document()
            batch.set(
                logRef,
                mapOf(
                    "actorUid" to actorUid,
                    "actorEmail" to actorEmail.take(200),
                    "actorRole" to actorRole.name,
                    "actionType" to "UPDATE_SUPPORT_TICKET",
                    "targetCollection" to "support_requests",
                    "targetId" to ticket.id,
                    "summary" to "Updated ticket '${ticket.subject}' to ${newStatus.name}".take(400),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "support_requests/${ticket.id}")
            Result.failure(e)
        }
    }

    suspend fun assignAdminRole(
        targetUser: UserProfile,
        role: AdminRoleType,
        actorRole: AdminRoleType
    ): Result<Unit> {
        return try {
            val (actorUid, actorEmail) = requireAdminActor()
            val roleRef = db.collection("admin_roles").document(targetUser.userId)
            val existing = roleRef.get().await()

            val batch = db.batch()
            if (!existing.exists()) {
                batch.set(
                    roleRef,
                    mapOf(
                        "targetUid" to targetUser.userId,
                        "email" to targetUser.email.take(200),
                        "displayName" to targetUser.displayName.take(120),
                        "role" to role.name,
                        "active" to true,
                        "assignedByUid" to actorUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    roleRef,
                    mapOf(
                        "role" to role.name,
                        "active" to true,
                        "displayName" to targetUser.displayName.take(120),
                        "assignedByUid" to actorUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val logRef = db.collection("admin_activity_logs").document()
            batch.set(
                logRef,
                mapOf(
                    "actorUid" to actorUid,
                    "actorEmail" to actorEmail.take(200),
                    "actorRole" to actorRole.name,
                    "actionType" to "ASSIGN_ROLE",
                    "targetCollection" to "admin_roles",
                    "targetId" to targetUser.userId,
                    "summary" to "Assigned ${role.name} to ${targetUser.email}".take(400),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "admin_roles/${targetUser.userId}")
            Result.failure(e)
        }
    }

    suspend fun removeAdminRole(record: AdminRoleRecord, actorRole: AdminRoleType): Result<Unit> {
        return try {
            val (actorUid, actorEmail) = requireAdminActor()
            require(record.targetUid != actorUid) { "You cannot remove your own active admin role." }

            val batch = db.batch()
            batch.delete(db.collection("admin_roles").document(record.targetUid))
            batch.set(
                db.collection("admin_activity_logs").document(),
                mapOf(
                    "actorUid" to actorUid,
                    "actorEmail" to actorEmail.take(200),
                    "actorRole" to actorRole.name,
                    "actionType" to "REMOVE_ROLE",
                    "targetCollection" to "admin_roles",
                    "targetId" to record.targetUid,
                    "summary" to "Removed ${record.role} from ${record.email}".take(400),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "admin_roles/${record.targetUid}")
            Result.failure(e)
        }
    }

    suspend fun upsertSubscriptionPlan(plan: SubscriptionPlan, actorRole: AdminRoleType): Result<Unit> {
        return try {
            val (actorUid, actorEmail) = requireAdminActor()
            val planId = plan.id.ifBlank { plan.planKey.lowercase() }
            val planRef = db.collection("subscription_plans").document(planId)
            val existing = planRef.get().await()

            val batch = db.batch()
            if (!existing.exists()) {
                batch.set(
                    planRef,
                    mapOf(
                        "planKey" to plan.planKey,
                        "name" to plan.name.trim().take(60),
                        "tagline" to plan.tagline.trim().take(160),
                        "priceUsd" to plan.priceUsd,
                        "durationDays" to plan.durationDays,
                        "aiMonthlyLimit" to plan.aiMonthlyLimit,
                        "analyticsHistoryDays" to plan.analyticsHistoryDays,
                        "features" to plan.features.take(12),
                        "active" to plan.active,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    planRef,
                    mapOf(
                        "name" to plan.name.trim().take(60),
                        "tagline" to plan.tagline.trim().take(160),
                        "priceUsd" to plan.priceUsd,
                        "durationDays" to plan.durationDays,
                        "aiMonthlyLimit" to plan.aiMonthlyLimit,
                        "analyticsHistoryDays" to plan.analyticsHistoryDays,
                        "features" to plan.features.take(12),
                        "active" to plan.active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                db.collection("admin_activity_logs").document(),
                mapOf(
                    "actorUid" to actorUid,
                    "actorEmail" to actorEmail.take(200),
                    "actorRole" to actorRole.name,
                    "actionType" to "UPDATE_PLAN",
                    "targetCollection" to "subscription_plans",
                    "targetId" to planId,
                    "summary" to "Updated plan ${plan.name} ($${plan.priceUsd}, ${plan.durationDays}d, ${plan.aiMonthlyLimit} AI/mo)".take(400),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "subscription_plans/${plan.id}")
            Result.failure(e)
        }
    }

    suspend fun toggleUserStatus(user: UserProfile, actorRole: AdminRoleType): Result<Unit> {
        return try {
            val (actorUid, actorEmail) = requireAdminActor()
            val newStatus = if (user.accountStatus == AccountStatus.ACTIVE.name) {
                AccountStatus.SUSPENDED.name
            } else {
                AccountStatus.ACTIVE.name
            }

            val batch = db.batch()
            batch.update(
                db.collection("users").document(user.userId),
                mapOf(
                    "accountStatus" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("admin_activity_logs").document(),
                mapOf(
                    "actorUid" to actorUid,
                    "actorEmail" to actorEmail.take(200),
                    "actorRole" to actorRole.name,
                    "actionType" to "UPDATE_USER_STATUS",
                    "targetCollection" to "users",
                    "targetId" to user.userId,
                    "summary" to "Changed ${user.email} accountStatus to $newStatus".take(400),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/${user.userId}")
            Result.failure(e)
        }
    }
}
