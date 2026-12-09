package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.UiState
import com.example.core.unwrapFirestoreError
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentRequest
import com.example.data.model.SubscriptionPlan
import com.example.data.model.SupportCategory
import com.example.data.model.SupportRequest
import com.example.data.repository.BillingSupportRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BillingSupportViewModel(
    private val repository: BillingSupportRepository,
    private val currentUserId: String
) : ViewModel() {

    companion object {
        private const val TAG = "BillingSupportVM"
        private const val STOP_TIMEOUT_MS = 5000L
    }

    val userPayments: StateFlow<UiState<List<PaymentRequest>>> =
        repository.observeUserPayments(currentUserId)
            .map<List<PaymentRequest>, UiState<List<PaymentRequest>>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing payments", root)
                emit(UiState.Error(root.message ?: "Failed to load payments"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val userSupportTickets: StateFlow<UiState<List<SupportRequest>>> =
        repository.observeUserSupportRequests(currentUserId)
            .map<List<SupportRequest>, UiState<List<SupportRequest>>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing support tickets", root)
                emit(UiState.Error(root.message ?: "Failed to load support requests"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun clearFeedback() {
        _feedbackMessage.value = null
        _errorMessage.value = null
    }

    fun submitPaymentRequest(
        plan: SubscriptionPlan,
        method: PaymentMethod,
        reference: String,
        utrNumber: String?,
        amountInr: Double?,
        qrPayload: String?,
        notes: String,
        onSubmitted: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            _feedbackMessage.value = null
            _errorMessage.value = null
            val res = repository.submitPaymentRequest(
                plan = plan,
                method = method,
                paymentReference = reference,
                utrNumber = utrNumber,
                amountInr = amountInr,
                qrPayload = qrPayload,
                userNotes = notes
            )
            _isSubmitting.value = false
            res.fold(
                onSuccess = {
                    _feedbackMessage.value =
                        "Payment submitted with status PENDING. Your ${plan.name} plan activates only after a Payment Admin verifies your reference."
                    onSubmitted()
                },
                onFailure = { err ->
                    _errorMessage.value = err.localizedMessage ?: "Payment submission failed."
                }
            )
        }
    }

    fun submitSupportRequest(
        subject: String,
        category: SupportCategory,
        message: String
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            _feedbackMessage.value = null
            _errorMessage.value = null
            val res = repository.submitSupportRequest(subject, category, message)
            _isSubmitting.value = false
            res.fold(
                onSuccess = {
                    _feedbackMessage.value = "Support request created. Our Support Admin team will reply shortly."
                },
                onFailure = { err ->
                    _errorMessage.value = err.localizedMessage ?: "Failed to submit support ticket."
                }
            )
        }
    }
}
