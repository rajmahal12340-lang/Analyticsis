package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.unwrapFirestoreError
import com.example.data.model.AdminActivityLog
import com.example.data.model.AdminRoleRecord
import com.example.data.model.AdminRoleType
import com.example.data.model.PaymentRequest
import com.example.data.model.SubscriptionPlan
import com.example.data.model.SubscriptionStatus
import com.example.data.model.SupportRequest
import com.example.data.model.SupportStatus
import com.example.data.model.UserProfile
import com.example.data.model.UserSubscription
import com.example.data.repository.AdminRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdminPanelViewModel(
    private val adminRepository: AdminRepository,
    private val role: AdminRoleType
) : ViewModel() {

    companion object {
        private const val TAG = "AdminPanelVM"
        private const val STOP_TIMEOUT_MS = 5000L
    }

    val canManagePayments: Boolean = role == AdminRoleType.SUPER_ADMIN || role == AdminRoleType.PAYMENT_ADMIN
    val canManageSubscriptions: Boolean = role == AdminRoleType.SUPER_ADMIN || role == AdminRoleType.SUBSCRIPTION_ADMIN
    val canManageSupport: Boolean = role == AdminRoleType.SUPER_ADMIN || role == AdminRoleType.SUPPORT_ADMIN
    val isSuperAdmin: Boolean = role == AdminRoleType.SUPER_ADMIN

    val allPayments: StateFlow<List<PaymentRequest>> =
        if (canManagePayments) {
            adminRepository.observeAllPayments()
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    Log.w(TAG, "Error observing all payments", root)
                    emit(emptyList())
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())
        } else {
            MutableStateFlow<List<PaymentRequest>>(emptyList()).asStateFlow()
        }

    val allSubscriptions: StateFlow<List<UserSubscription>> =
        if (canManageSubscriptions || canManagePayments) {
            adminRepository.observeAllSubscriptions()
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    Log.w(TAG, "Error observing all subscriptions", root)
                    emit(emptyList())
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())
        } else {
            MutableStateFlow<List<UserSubscription>>(emptyList()).asStateFlow()
        }

    val allSupportTickets: StateFlow<List<SupportRequest>> =
        if (canManageSupport) {
            adminRepository.observeAllSupportRequests()
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    Log.w(TAG, "Error observing support tickets", root)
                    emit(emptyList())
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())
        } else {
            MutableStateFlow<List<SupportRequest>>(emptyList()).asStateFlow()
        }

    val allUsers: StateFlow<List<UserProfile>> =
        adminRepository.observeAllUsers()
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing all users", root)
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val adminRoles: StateFlow<List<AdminRoleRecord>> =
        if (isSuperAdmin) {
            adminRepository.observeAdminRoles()
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    Log.w(TAG, "Error observing admin roles", root)
                    emit(emptyList())
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())
        } else {
            MutableStateFlow<List<AdminRoleRecord>>(emptyList()).asStateFlow()
        }

    val activityLogs: StateFlow<List<AdminActivityLog>> =
        adminRepository.observeAdminActivityLogs()
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing audit logs", root)
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun clearNotices() {
        _statusMessage.value = null
        _errorMessage.value = null
    }

    fun reviewPayment(
        payment: PaymentRequest,
        approve: Boolean,
        adminNotes: String,
        plans: List<SubscriptionPlan>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            clearNotices()
            val res = adminRepository.reviewPaymentAndActivateIfConfirmed(
                payment = payment,
                approve = approve,
                adminNotes = adminNotes,
                plansCatalog = plans,
                actorRole = role
            )
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _statusMessage.value = if (approve) {
                        "Payment confirmed & ${payment.planName} subscription activated for ${payment.userEmail}."
                    } else {
                        "Payment declined and logged to audit history."
                    }
                },
                onFailure = { _errorMessage.value = it.localizedMessage ?: "Payment review failed." }
            )
        }
    }

    fun manageSubscription(
        targetUserId: String,
        plan: SubscriptionPlan,
        status: SubscriptionStatus,
        durationDays: Long
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            clearNotices()
            val res = adminRepository.manageUserSubscription(targetUserId, plan, status, durationDays, role)
            _isBusy.value = false
            res.fold(
                onSuccess = { _statusMessage.value = "Subscription updated (${plan.name}, ${status.name})." },
                onFailure = { _errorMessage.value = it.localizedMessage ?: "Subscription update failed." }
            )
        }
    }

    fun replySupportTicket(ticket: SupportRequest, status: SupportStatus, reply: String) {
        viewModelScope.launch {
            _isBusy.value = true
            clearNotices()
            val res = adminRepository.replySupportRequest(ticket, status, reply, role)
            _isBusy.value = false
            res.fold(
                onSuccess = { _statusMessage.value = "Ticket updated to ${status.name}." },
                onFailure = { _errorMessage.value = it.localizedMessage ?: "Support update failed." }
            )
        }
    }

    fun assignAdminRole(user: UserProfile, targetRole: AdminRoleType) {
        viewModelScope.launch {
            _isBusy.value = true
            clearNotices()
            val res = adminRepository.assignAdminRole(user, targetRole, role)
            _isBusy.value = false
            res.fold(
                onSuccess = { _statusMessage.value = "Assigned ${targetRole.label} to ${user.email}." },
                onFailure = { _errorMessage.value = it.localizedMessage ?: "Role assignment failed." }
            )
        }
    }

    fun removeAdminRole(record: AdminRoleRecord) {
        viewModelScope.launch {
            _isBusy.value = true
            clearNotices()
            val res = adminRepository.removeAdminRole(record, role)
            _isBusy.value = false
            res.fold(
                onSuccess = { _statusMessage.value = "Removed admin permissions from ${record.email}." },
                onFailure = { _errorMessage.value = it.localizedMessage ?: "Failed to remove admin role." }
            )
        }
    }

    fun savePlan(plan: SubscriptionPlan) {
        viewModelScope.launch {
            _isBusy.value = true
            clearNotices()
            val res = adminRepository.upsertSubscriptionPlan(plan, role)
            _isBusy.value = false
            res.fold(
                onSuccess = { _statusMessage.value = "Saved plan ${plan.name} ($${plan.priceUsd})." },
                onFailure = { _errorMessage.value = it.localizedMessage ?: "Plan update failed." }
            )
        }
    }

    fun toggleUserAccountStatus(user: UserProfile) {
        viewModelScope.launch {
            _isBusy.value = true
            clearNotices()
            val res = adminRepository.toggleUserStatus(user, role)
            _isBusy.value = false
            res.fold(
                onSuccess = { _statusMessage.value = "Updated account status for ${user.email}." },
                onFailure = { _errorMessage.value = it.localizedMessage ?: "User status update failed." }
            )
        }
    }
}
