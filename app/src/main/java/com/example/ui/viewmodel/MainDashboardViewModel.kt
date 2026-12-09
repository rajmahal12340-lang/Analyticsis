package com.example.ui.viewmodel

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.UiState
import com.example.core.unwrapFirestoreError
import com.example.data.model.AdminRoleType
import com.example.data.model.SubscriptionPlan
import com.example.data.model.SubscriptionStatus
import com.example.data.model.UserProfile
import com.example.data.model.UserSubscription
import com.example.data.model.YouTubeAnalyticsSnapshot
import com.example.data.model.YouTubeChannel
import com.example.data.model.defaultPlansCatalog
import com.example.data.repository.AuthUserRepository
import com.example.data.youtube.YouTubeAuthOutcome
import com.example.data.youtube.YouTubeOAuthManager
import com.example.data.youtube.YouTubeRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MainDashboardViewModel(
    private val authUserRepository: AuthUserRepository,
    private val youTubeRepository: YouTubeRepository,
    private val currentUserId: String,
    private val userEmail: String?,
    private val isEmailVerified: Boolean
) : ViewModel() {

    companion object {
        private const val TAG = "MainDashboardVM"
        private const val STOP_TIMEOUT_MS = 5000L
    }

    private val _selectedRangeDays = MutableStateFlow(7)
    val selectedRangeDays: StateFlow<Int> = _selectedRangeDays.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    private val _oauthAccessToken = MutableStateFlow<String?>(null)
    val hasLiveOAuthToken: StateFlow<Boolean> = _oauthAccessToken
        .map { !it.isNullOrBlank() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

    val userProfile: StateFlow<UiState<UserProfile?>> =
        authUserRepository.observeUserProfile(currentUserId)
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing user profile", root)
                emit(UiState.Error(root.message ?: "Failed to load user profile"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val subscription: StateFlow<UserSubscription> =
        authUserRepository.observeSubscription(currentUserId)
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing subscription", root)
                emit(UserSubscription(userId = currentUserId))
            }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                UserSubscription(userId = currentUserId)
            )

    val adminRole: StateFlow<AdminRoleType?> =
        authUserRepository.observeEffectiveAdminRole(currentUserId, userEmail, isEmailVerified)
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing admin role", root)
                emit(null)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val plansCatalog: StateFlow<List<SubscriptionPlan>> =
        authUserRepository.observeSubscriptionPlans()
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing plans", root)
                emit(defaultPlansCatalog())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), defaultPlansCatalog())

    val channelState: StateFlow<UiState<YouTubeChannel?>> =
        youTubeRepository.observeChannel(currentUserId)
            .map<YouTubeChannel?, UiState<YouTubeChannel?>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing channel", root)
                emit(UiState.Error(root.message ?: "Failed to load YouTube channel"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val analyticsState: StateFlow<UiState<YouTubeAnalyticsSnapshot?>> =
        _selectedRangeDays.flatMapLatest { range ->
            youTubeRepository.observeAnalytics(currentUserId, range)
                .map<YouTubeAnalyticsSnapshot?, UiState<YouTubeAnalyticsSnapshot?>> { UiState.Success(it) }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    Log.w(TAG, "Error observing analytics", root)
                    emit(UiState.Error(root.message ?: "Failed to load YouTube analytics"))
                }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    init {
        viewModelScope.launch {
            val currentUser = Firebase.auth.currentUser
            if (currentUser != null && currentUser.uid == currentUserId) {
                authUserRepository.ensureUserAndFreeSubscription(currentUser)
            }
        }
    }

    fun selectRangeDays(days: Int) {
        val allowedDays = effectiveAnalyticsHistoryLimitDays()
        if (days > allowedDays) {
            _syncError.value =
                "Your current plan allows up to ${allowedDays}-day analytics history. Upgrade to Pro or Premium for ${days}-day history."
            return
        }
        _syncError.value = null
        _selectedRangeDays.value = days
    }

    fun effectiveAnalyticsHistoryLimitDays(): Int {
        val sub = subscription.value
        val exp = sub.expiresAt?.toDate()?.time
        val isExpired = exp != null && exp < System.currentTimeMillis() && sub.planId != "free"
        return if (isExpired || sub.status == SubscriptionStatus.CANCELLED.name) 7
        else sub.analyticsHistoryDays.toInt().coerceAtLeast(7)
    }

    fun clearBanners() {
        _syncError.value = null
        _syncMessage.value = null
    }

    fun connectYouTubeAndSync(
        context: Context,
        onNeedsConsent: (PendingIntent) -> Unit
    ) {
        viewModelScope.launch {
            _isSyncing.value = true
            _syncError.value = null
            _syncMessage.value = null
            try {
                when (val outcome = YouTubeOAuthManager.requestYouTubeAuthorization(context)) {
                    is YouTubeAuthOutcome.Authorized -> {
                        _oauthAccessToken.value = outcome.accessToken
                        syncWithAccessToken(outcome.accessToken)
                    }
                    is YouTubeAuthOutcome.NeedsUserConsent -> {
                        _isSyncing.value = false
                        onNeedsConsent(outcome.pendingIntent)
                    }
                    is YouTubeAuthOutcome.Failed -> {
                        _isSyncing.value = false
                        _syncError.value = outcome.message
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _isSyncing.value = false
                _syncError.value = e.localizedMessage ?: "Failed to connect YouTube."
            }
        }
    }

    fun handleYouTubeOAuthConsentResult(context: Context, intent: Intent?) {
        viewModelScope.launch {
            _isSyncing.value = true
            _syncError.value = null
            when (val outcome = YouTubeOAuthManager.extractTokenFromActivityResult(context, intent)) {
                is YouTubeAuthOutcome.Authorized -> {
                    _oauthAccessToken.value = outcome.accessToken
                    syncWithAccessToken(outcome.accessToken)
                }
                is YouTubeAuthOutcome.Failed -> {
                    _isSyncing.value = false
                    _syncError.value = outcome.message
                }
                is YouTubeAuthOutcome.NeedsUserConsent -> {
                    _isSyncing.value = false
                    _syncError.value = "Additional consent required."
                }
            }
        }
    }

    private suspend fun syncWithAccessToken(token: String) {
        val range = _selectedRangeDays.value
        val result = youTubeRepository.syncLiveYouTubeData(
            accessToken = token,
            rangeDays = range,
            connectedEmail = userEmail
        )
        _isSyncing.value = false
        result.fold(
            onSuccess = { channel ->
                _syncMessage.value = "Synced live YouTube data for ${channel.channelTitle} (${range}d)."
            },
            onFailure = { err ->
                _syncError.value = err.localizedMessage ?: "YouTube API sync failed."
            }
        )
    }

    fun loadDemoPreview() {
        viewModelScope.launch {
            _isSyncing.value = true
            _syncError.value = null
            _syncMessage.value = null
            val range = _selectedRangeDays.value
            val result = youTubeRepository.loadDemoPreview(range)
            _isSyncing.value = false
            result.fold(
                onSuccess = {
                    _syncMessage.value = "Loaded labeled DEMO preview dataset (${range}d)."
                },
                onFailure = { err ->
                    _syncError.value = err.localizedMessage ?: "Failed to load demo preview."
                }
            )
        }
    }

    fun disconnectChannel() {
        viewModelScope.launch {
            _isSyncing.value = true
            _oauthAccessToken.value = null
            val result = youTubeRepository.disconnectChannel()
            _isSyncing.value = false
            result.fold(
                onSuccess = { _syncMessage.value = "Disconnected channel data." },
                onFailure = { _syncError.value = it.localizedMessage ?: "Disconnect failed." }
            )
        }
    }
}
