package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AiResultState
import com.example.core.unwrapFirestoreError
import com.example.data.ai.GeminiAssistantRepository
import com.example.data.ai.SeoMetadataResult
import com.example.data.ai.ThumbnailConceptItem
import com.example.data.ai.VideoIdeaItem
import com.example.data.model.AiUsageRecord
import com.example.data.model.SubscriptionStatus
import com.example.data.model.UserSubscription
import com.example.data.model.YouTubeAnalyticsSnapshot
import com.example.data.model.YouTubeChannel
import com.example.data.repository.BillingSupportRepository
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ChatTurn(
    val isFromUser: Boolean,
    val text: String,
    val modelUsed: String? = null
)

class AiStudioViewModel(
    private val geminiRepo: GeminiAssistantRepository,
    private val billingSupportRepo: BillingSupportRepository,
    private val currentUserId: String
) : ViewModel() {

    companion object {
        private const val TAG = "AiStudioVM"
        private const val STOP_TIMEOUT_MS = 5000L
    }

    val monthlyUsage: StateFlow<List<AiUsageRecord>> =
        billingSupportRepo.observeMonthlyAiUsage(currentUserId)
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing AI usage", root)
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val _auditState = MutableStateFlow<AiResultState>(AiResultState.Idle)
    val auditState: StateFlow<AiResultState> = _auditState.asStateFlow()

    private val _ideasLoading = MutableStateFlow(false)
    val ideasLoading: StateFlow<Boolean> = _ideasLoading.asStateFlow()
    private val _ideasError = MutableStateFlow<String?>(null)
    val ideasError: StateFlow<String?> = _ideasError.asStateFlow()
    private val _ideas = MutableStateFlow<List<VideoIdeaItem>>(emptyList())
    val ideas: StateFlow<List<VideoIdeaItem>> = _ideas.asStateFlow()

    private val _seoLoading = MutableStateFlow(false)
    val seoLoading: StateFlow<Boolean> = _seoLoading.asStateFlow()
    private val _seoError = MutableStateFlow<String?>(null)
    val seoError: StateFlow<String?> = _seoError.asStateFlow()
    private val _seoResult = MutableStateFlow<SeoMetadataResult?>(null)
    val seoResult: StateFlow<SeoMetadataResult?> = _seoResult.asStateFlow()

    private val _thumbLoading = MutableStateFlow(false)
    val thumbLoading: StateFlow<Boolean> = _thumbLoading.asStateFlow()
    private val _thumbError = MutableStateFlow<String?>(null)
    val thumbError: StateFlow<String?> = _thumbError.asStateFlow()
    private val _thumbnails = MutableStateFlow<List<ThumbnailConceptItem>>(emptyList())
    val thumbnails: StateFlow<List<ThumbnailConceptItem>> = _thumbnails.asStateFlow()

    private val _chatTurns = MutableStateFlow<List<ChatTurn>>(emptyList())
    val chatTurns: StateFlow<List<ChatTurn>> = _chatTurns.asStateFlow()
    private val _chatStreamingText = MutableStateFlow<String?>(null)
    val chatStreamingText: StateFlow<String?> = _chatStreamingText.asStateFlow()
    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()
    private val _isChatSending = MutableStateFlow(false)
    val isChatSending: StateFlow<Boolean> = _isChatSending.asStateFlow()

    private val geminiHistory = mutableListOf<Content>()

    private fun checkQuotaRemaining(subscription: UserSubscription): String? {
        val exp = subscription.expiresAt?.toDate()?.time
        val isExpired = exp != null && exp < System.currentTimeMillis() && subscription.planId != "free"
        val effectiveLimit = if (isExpired || subscription.status == SubscriptionStatus.CANCELLED.name) {
            5L
        } else {
            subscription.aiMonthlyLimit
        }
        val used = monthlyUsage.value.size.toLong()
        return if (used >= effectiveLimit) {
            "Monthly Gemini AI quota reached ($used / $effectiveLimit runs on ${subscription.planName}). Upgrade your plan to unlock more runs."
        } else {
            null
        }
    }

    fun runChannelAudit(
        channel: YouTubeChannel?,
        analytics: YouTubeAnalyticsSnapshot?,
        focusArea: String,
        subscription: UserSubscription
    ) {
        val quotaMsg = checkQuotaRemaining(subscription)
        if (quotaMsg != null) {
            _auditState.value = AiResultState.Error(quotaMsg)
            return
        }
        viewModelScope.launch {
            _auditState.value = AiResultState.Loading
            try {
                val (text, model) = geminiRepo.streamChannelAudit(
                    channel = channel,
                    analytics = analytics,
                    focusArea = focusArea,
                    onChunk = { partial -> _auditState.value = AiResultState.Streaming(partial) }
                )
                _auditState.value = if (text.isNotBlank()) {
                    AiResultState.Success(text, model)
                } else {
                    AiResultState.Error("Gemini returned an empty audit.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Audit timed out", e)
                _auditState.value = AiResultState.Error("AI generation timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Channel audit failed", e)
                _auditState.value = AiResultState.Error(e.localizedMessage ?: "AI audit failed.")
            }
        }
    }

    fun generateIdeas(
        channel: YouTubeChannel?,
        analytics: YouTubeAnalyticsSnapshot?,
        nicheTopic: String,
        subscription: UserSubscription
    ) {
        val quotaMsg = checkQuotaRemaining(subscription)
        if (quotaMsg != null) {
            _ideasError.value = quotaMsg
            return
        }
        viewModelScope.launch {
            _ideasLoading.value = true
            _ideasError.value = null
            try {
                val (items, _) = geminiRepo.generateVideoIdeas(channel, analytics, nicheTopic)
                _ideas.value = items
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Ideas generation timed out", e)
                _ideasError.value = "Generation timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Ideas generation failed", e)
                _ideasError.value = e.localizedMessage ?: "Failed to generate video ideas."
            } finally {
                _ideasLoading.value = false
            }
        }
    }

    fun generateSeo(
        videoTopic: String,
        targetAudience: String,
        subscription: UserSubscription
    ) {
        if (videoTopic.isBlank()) {
            _seoError.value = "Enter a video topic or working title first."
            return
        }
        val quotaMsg = checkQuotaRemaining(subscription)
        if (quotaMsg != null) {
            _seoError.value = quotaMsg
            return
        }
        viewModelScope.launch {
            _seoLoading.value = true
            _seoError.value = null
            try {
                val (res, _) = geminiRepo.generateSeoMetadata(videoTopic, targetAudience)
                _seoResult.value = res
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "SEO generation timed out", e)
                _seoError.value = "SEO generation timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "SEO generation failed", e)
                _seoError.value = e.localizedMessage ?: "Failed to generate SEO metadata."
            } finally {
                _seoLoading.value = false
            }
        }
    }

    fun generateThumbnails(
        videoTitle: String,
        emotionCue: String,
        subscription: UserSubscription
    ) {
        if (videoTitle.isBlank()) {
            _thumbError.value = "Enter a video title to generate thumbnail concepts."
            return
        }
        val quotaMsg = checkQuotaRemaining(subscription)
        if (quotaMsg != null) {
            _thumbError.value = quotaMsg
            return
        }
        viewModelScope.launch {
            _thumbLoading.value = true
            _thumbError.value = null
            try {
                val (items, _) = geminiRepo.generateThumbnailConcepts(videoTitle, emotionCue)
                _thumbnails.value = items
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Thumbnail concepts timed out", e)
                _thumbError.value = "Generation timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Thumbnail generation failed", e)
                _thumbError.value = e.localizedMessage ?: "Failed to generate thumbnail concepts."
            } finally {
                _thumbLoading.value = false
            }
        }
    }

    fun sendChatMessage(
        message: String,
        channel: YouTubeChannel?,
        analytics: YouTubeAnalyticsSnapshot?,
        subscription: UserSubscription
    ) {
        val cleanMsg = message.trim()
        if (cleanMsg.isEmpty()) return
        val quotaMsg = checkQuotaRemaining(subscription)
        if (quotaMsg != null) {
            _chatError.value = quotaMsg
            return
        }

        viewModelScope.launch {
            _isChatSending.value = true
            _chatError.value = null
            _chatTurns.value = _chatTurns.value + ChatTurn(isFromUser = true, text = cleanMsg)
            _chatStreamingText.value = ""

            try {
                val contextSummary = geminiRepo.buildChannelContextSummary(channel, analytics)
                val (reply, modelUsed) = geminiRepo.streamGrowthChatReply(
                    history = geminiHistory.toList(),
                    userMessage = cleanMsg,
                    channelContext = contextSummary,
                    onChunk = { partial -> _chatStreamingText.value = partial }
                )
                _chatStreamingText.value = null
                if (reply.isNotBlank()) {
                    geminiHistory.add(content("user") { text(cleanMsg) })
                    geminiHistory.add(content("model") { text(reply) })
                    _chatTurns.value = _chatTurns.value + ChatTurn(
                        isFromUser = false,
                        text = reply,
                        modelUsed = modelUsed
                    )
                } else {
                    _chatError.value = "Model returned an empty reply."
                }
            } catch (e: TimeoutCancellationException) {
                _chatStreamingText.value = null
                _chatError.value = "Chat timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _chatStreamingText.value = null
                Log.e(TAG, "Chat turn failed", e)
                _chatError.value = e.localizedMessage ?: "Failed to send message."
            } finally {
                _isChatSending.value = false
            }
        }
    }
}
