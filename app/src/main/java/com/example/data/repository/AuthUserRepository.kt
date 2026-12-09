package com.example.data.repository

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.core.unwrapFirestoreError
import com.example.data.model.AccountStatus
import com.example.data.model.AdminRoleRecord
import com.example.data.model.AdminRoleType
import com.example.data.model.SubscriptionPlan
import com.example.data.model.SubscriptionStatus
import com.example.data.model.UserProfile
import com.example.data.model.UserSubscription
import com.example.data.model.defaultPlansCatalog
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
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

class AuthUserRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    companion object {
        const val BOOTSTRAP_SUPER_ADMIN_EMAIL = "rajmahal12340@gmail.com"
    }

    suspend fun ensureUserAndFreeSubscription(user: FirebaseUser): Result<Unit> {
        return try {
            val uid = user.uid
            val email = user.email?.take(200) ?: "creator@analytube.app"
            val displayName = (user.displayName?.takeIf { it.isNotBlank() } ?: email.substringBefore("@")).take(120)
            val photoUrl = user.photoUrl?.toString()?.take(500)

            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            if (!userSnap.exists()) {
                val createMap = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "email" to email,
                    "displayName" to displayName,
                    "photoUrl" to photoUrl,
                    "emailVerified" to user.isEmailVerified,
                    "accountStatus" to AccountStatus.ACTIVE.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                userRef.set(createMap).await()
            } else {
                val updateMap = mutableMapOf<String, Any?>(
                    "email" to email,
                    "displayName" to displayName,
                    "photoUrl" to photoUrl,
                    "emailVerified" to user.isEmailVerified,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                userRef.update(updateMap).await()
            }

            // Initialize baseline FREE subscription if none exists yet
            val subRef = db.collection("subscriptions").document(uid)
            val subSnap = subRef.get().await()
            if (!subSnap.exists()) {
                val thirtyDaysLater = Timestamp(Date(System.currentTimeMillis() + 30L * 86_400_000L))
                val subPayload = mapOf(
                    "userId" to uid,
                    "planId" to "free",
                    "planName" to "Free Starter",
                    "status" to SubscriptionStatus.FREE.name,
                    "aiMonthlyLimit" to 5L,
                    "analyticsHistoryDays" to 7L,
                    "startsAt" to FieldValue.serverTimestamp(),
                    "expiresAt" to thirtyDaysLater,
                    "updatedByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                subRef.set(subPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/${user.uid}")
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(root, OperationType.GET, path)
                    }
                    throw root
                }
        )
    }

    fun observeSubscription(userId: String): Flow<UserSubscription> = flow {
        val path = "subscriptions/$userId"
        emitAll(
            db.collection("subscriptions").document(userId)
                .snapshots()
                .map { snap ->
                    snap.toObject(UserSubscription::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: UserSubscription(userId = userId)
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(root, OperationType.GET, path)
                    }
                    throw root
                }
        )
    }

    fun observeEffectiveAdminRole(userId: String, email: String?, emailVerified: Boolean): Flow<AdminRoleType?> = flow {
        val isBootstrapped = email.equals(BOOTSTRAP_SUPER_ADMIN_EMAIL, ignoreCase = true) && emailVerified
        val path = "admin_roles/$userId"
        emitAll(
            db.collection("admin_roles").document(userId)
                .snapshots()
                .map { snap ->
                    if (isBootstrapped) {
                        AdminRoleType.SUPER_ADMIN
                    } else if (snap.exists()) {
                        val record = snap.toObject(
                            AdminRoleRecord::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                        if (record?.active == true) AdminRoleType.safeParse(record.role) else null
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    if (isBootstrapped) {
                        emit(AdminRoleType.SUPER_ADMIN)
                    } else {
                        if (auth.currentUser?.uid == userId) {
                            handleFirestoreError(root, OperationType.GET, path)
                        }
                        throw root
                    }
                }
        )
    }

    fun observeSubscriptionPlans(): Flow<List<SubscriptionPlan>> = flow {
        val path = "subscription_plans"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    val docs = snap.toObjects(
                        SubscriptionPlan::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { it.active }
                    if (docs.isEmpty()) defaultPlansCatalog()
                    else docs.sortedBy { it.priceUsd }
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    handleFirestoreError(root, OperationType.LIST, path)
                    throw root
                }
        )
    }
}
