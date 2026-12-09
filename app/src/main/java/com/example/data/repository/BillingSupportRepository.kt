package com.example.data.repository

import com.example.core.Formatters
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.core.unwrapFirestoreError
import com.example.data.model.AiUsageRecord
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentRequest
import com.example.data.model.PaymentStatus
import com.example.data.model.SubscriptionPlan
import com.example.data.model.SupportCategory
import com.example.data.model.SupportRequest
import com.example.data.model.SupportStatus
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

class BillingSupportRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Google Sign-In required.")

    fun observeUserPayments(userId: String): Flow<List<PaymentRequest>> = flow {
        val path = "payments"
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PaymentRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(root, OperationType.LIST, path)
                    }
                    throw root
                }
        )
    }

    suspend fun submitPaymentRequest(
        plan: SubscriptionPlan,
        method: PaymentMethod,
        paymentReference: String,
        utrNumber: String?,
        amountInr: Double?,
        qrPayload: String?,
        userNotes: String?
    ): Result<Unit> {
        val docRef = db.collection("payments").document()
        return try {
            val user = auth.currentUser ?: error("Google Sign-In required.")
            val trimmedRef = paymentReference.trim()
            require(trimmedRef.length in 4..80) {
                "Payment reference must be between 4 and 80 characters."
            }
            require(plan.priceUsd > 0.0 && plan.priceUsd <= 10000.0) {
                "Only paid plans require payment verification."
            }

            val cleanUtr = utrNumber?.trim()?.takeIf { it.isNotEmpty() }
            if (method == PaymentMethod.UPI) {
                require(!cleanUtr.isNullOrBlank() && cleanUtr.matches(Regex("^[A-Za-z0-9_\\-]{6,60}$"))) {
                    "Enter a valid UPI UTR / Transaction ID (6-60 letters/digits, no spaces)."
                }
            }

            val targetPlanId = plan.id.ifBlank { plan.planKey.lowercase() }

            // Guard against accidental duplicate PENDING submissions for the same plan
            val existingUserPayments = db.collection("payments")
                .whereEqualTo("userId", user.uid)
                .get()
                .await()
            val hasDuplicatePending = existingUserPayments.documents.any { doc ->
                doc.getString("status") == PaymentStatus.PENDING.name &&
                    doc.getString("planId").equals(targetPlanId, ignoreCase = true)
            }
            require(!hasDuplicatePending) {
                "You already have a PENDING payment awaiting admin verification for ${plan.name}."
            }

            val effectiveInr = (amountInr ?: Formatters.usdToInr(plan.priceUsd)).coerceAtLeast(1.0)
            val utrClaimSource = cleanUtr ?: trimmedRef
            val utrKey = Formatters.normalizeUtrKey(utrClaimSource)
            require(utrKey.length in 4..80) { "Transaction reference must be valid." }

            val claimRef = db.collection("utr_claims").document(utrKey)
            val trimmedNotes = userNotes?.trim()?.takeIf { it.isNotEmpty() }?.take(300)

            val payload = mutableMapOf<String, Any?>(
                "userId" to user.uid,
                "userEmail" to (user.email ?: "user@analytube.app").take(200),
                "planId" to targetPlanId,
                "planName" to plan.name.take(60),
                "amountUsd" to plan.priceUsd,
                "amountInr" to effectiveInr,
                "currency" to if (method == PaymentMethod.UPI) "INR" else "USD",
                "merchantUpiId" to if (method == PaymentMethod.UPI) com.example.data.model.PaymentConstants.MERCHANT_UPI_ID else null,
                "paymentMethod" to method.name,
                "paymentReference" to trimmedRef,
                "utrNumber" to cleanUtr,
                "qrPayload" to qrPayload?.take(400),
                "status" to PaymentStatus.PENDING.name,
                "userNotes" to trimmedNotes,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            db.runTransaction { tx ->
                val claimSnap = tx.get(claimRef)
                if (claimSnap.exists()) {
                    throw IllegalStateException(
                        "This UTR / transaction reference ($utrClaimSource) has already been submitted."
                    )
                }
                tx.set(
                    claimRef,
                    mapOf(
                        "utrKey" to utrKey,
                        "paymentId" to docRef.id,
                        "userId" to user.uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(docRef, payload)
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeUserSupportRequests(userId: String): Flow<List<SupportRequest>> = flow {
        val path = "support_requests"
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SupportRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(root, OperationType.LIST, path)
                    }
                    throw root
                }
        )
    }

    suspend fun submitSupportRequest(
        subject: String,
        category: SupportCategory,
        message: String
    ): Result<Unit> {
        val docRef = db.collection("support_requests").document()
        return try {
            val user = auth.currentUser ?: error("Google Sign-In required.")
            val cleanSubject = subject.trim()
            val cleanMessage = message.trim()
            require(cleanSubject.length in 3..120) { "Subject must be 3 to 120 characters." }
            require(cleanMessage.length in 5..1500) { "Message must be 5 to 1500 characters." }

            val payload = mapOf(
                "userId" to user.uid,
                "userEmail" to (user.email ?: "user@analytube.app").take(200),
                "subject" to cleanSubject,
                "category" to category.name,
                "message" to cleanMessage,
                "status" to SupportStatus.OPEN.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeMonthlyAiUsage(userId: String): Flow<List<AiUsageRecord>> = flow {
        val path = "ai_usage"
        val currentMonth = Formatters.currentMonthKey()
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AiUsageRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.monthKey == currentMonth }
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(root, OperationType.LIST, path)
                    }
                    throw root
                }
        )
    }
}
