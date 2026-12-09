package com.example.data.ai

import android.util.Log
import com.example.core.Formatters
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.AiFeatureType
import com.example.data.model.YouTubeAnalyticsSnapshot
import com.example.data.model.YouTubeChannel
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class VideoIdeaItem(
    val title: String,
    val hook: String,
    val angle: String,
    val estimatedCtrPotential: String
)

data class SeoMetadataResult(
    val optimizedTitles: List<String>,
    val description: String,
    val hashtags: List<String>,
    val keywordTags: List<String>
)

data class ThumbnailConceptItem(
    val conceptName: String,
    val visualComposition: String,
    val overlayText: String,
    val colorContrastStrategy: String
)

class GeminiAssistantRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    companion object {
        private const val TAG = "GeminiAiRepo"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }

    private val systemPrompt = content {
        text(
            "You are AnalyTube AI, an elite YouTube growth strategist, retention analyst, and packaging architect. " +
                "Ground recommendations in concrete creator metrics (CTR, AVD, watch time, subscriber conversion). " +
                "Be crisp, actionable, and avoid filler."
        )
    }

    private val primaryTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
            systemInstruction = systemPrompt
        )
    }

    private val fallbackTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
            systemInstruction = systemPrompt
        )
    }

    private val videoIdeasSchema = Schema.obj(
        properties = mapOf(
            "ideas" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string("High-CTR YouTube title"),
                        "hook" to Schema.string("First 15-second spoken/visual hook"),
                        "angle" to Schema.string("Why this resonates with the audience"),
                        "ctrPotential" to Schema.string("High, Very High, or Breakout")
                    )
                ),
                description = "4 data-backed video ideas"
            )
        )
    )

    private val seoSchema = Schema.obj(
        properties = mapOf(
            "optimizedTitles" to Schema.array(items = Schema.string(), description = "3 high-CTR SEO title options"),
            "description" to Schema.string("Search-optimized YouTube description with timestamp outline"),
            "hashtags" to Schema.array(items = Schema.string(), description = "6 relevant hashtags starting with #"),
            "keywordTags" to Schema.array(items = Schema.string(), description = "8 YouTube search keyword tags")
        )
    )

    private val thumbnailSchema = Schema.obj(
        properties = mapOf(
            "concepts" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "conceptName" to Schema.string("Short concept label"),
                        "visualComposition" to Schema.string("Subject framing, expression, and background elements"),
                        "overlayText" to Schema.string("2-4 bold words max for thumbnail text"),
                        "colorContrastStrategy" to Schema.string("Color palette and mobile-feed contrast cue")
                    )
                ),
                description = "3 distinct thumbnail A/B test concepts"
            )
        )
    )

    private fun structuredModel(modelName: String, level: ThinkingLevel, schema: Schema): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            },
            systemInstruction = systemPrompt
        )

    private val primaryIdeasModel by lazy { structuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, videoIdeasSchema) }
    private val fallbackIdeasModel by lazy { structuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, videoIdeasSchema) }

    private val primarySeoModel by lazy { structuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, seoSchema) }
    private val fallbackSeoModel by lazy { structuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, seoSchema) }

    private val primaryThumbModel by lazy { structuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, thumbnailSchema) }
    private val fallbackThumbModel by lazy { structuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, thumbnailSchema) }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
                TRANSIENT_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryTextModel,
        fallback: GenerativeModel = fallbackTextModel,
        block: suspend (GenerativeModel, String) -> T
    ): Pair<T, String> {
        try {
            val res = withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, PRIMARY_MODEL) }
            return res to PRIMARY_MODEL
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model $PRIMARY_MODEL timed out; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model $PRIMARY_MODEL transient failure; falling back", e)
        }
        val fallbackRes = withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, FALLBACK_MODEL) }
        return fallbackRes to FALLBACK_MODEL
    }

    fun buildChannelContextSummary(
        channel: YouTubeChannel?,
        analytics: YouTubeAnalyticsSnapshot?
    ): String {
        if (channel == null) {
            return "No YouTube channel connected yet. Provide general creator best practices."
        }
        val topTitles = analytics?.parsedTopVideos()?.take(5)?.joinToString("; ") {
            "\"${it.title}\" (${it.views} views, ${it.likes} likes)"
        }.orEmpty()
        return buildString {
            append("Channel: ${channel.channelTitle} (${channel.customUrl}) [${channel.dataSource}]. ")
            append("Subscribers: ${channel.subscriberCount}, Lifetime Views: ${channel.viewCount}, Videos: ${channel.videoCount}. ")
            if (analytics != null) {
                append("Last ${analytics.rangeDays}d: ${analytics.totalViews} views, ")
                append("${analytics.watchTimeMinutes} watch mins, avg duration ${analytics.avgViewDurationSec}s, ")
                append("+${analytics.subscribersGained}/-${analytics.subscribersLost} subs. ")
            }
            if (topTitles.isNotBlank()) {
                append("Top videos: $topTitles.")
            }
        }
    }

    suspend fun streamChannelAudit(
        channel: YouTubeChannel?,
        analytics: YouTubeAnalyticsSnapshot?,
        focusArea: String,
        onChunk: (String) -> Unit
    ): Pair<String, String> {
        val contextSummary = buildChannelContextSummary(channel, analytics)
        val prompt = """
            Analyze this YouTube channel's performance and deliver a structured growth audit:
            Context: $contextSummary
            Creator focus / question: ${focusArea.ifBlank { "Full retention, CTR, and subscriber conversion audit" }}
            
            Include:
            1. Executive Diagnosis (what's working vs bottleneck)
            2. Watch-Time & Retention Action Plan (3 concrete tactics)
            3. Packaging & Next 30-Day Growth Roadmap
        """.trimIndent()

        val (fullText, modelUsed) = runWithFallback { model, _ ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString()
        }
        recordUsage(AiFeatureType.CHANNEL_AUDIT, focusArea.ifBlank { "Channel Audit" }, fullText, modelUsed)
        return fullText to modelUsed
    }

    suspend fun generateVideoIdeas(
        channel: YouTubeChannel?,
        analytics: YouTubeAnalyticsSnapshot?,
        nicheTopic: String
    ): Pair<List<VideoIdeaItem>, String> {
        val contextSummary = buildChannelContextSummary(channel, analytics)
        val prompt = """
            Generate 4 high-retention YouTube video ideas tailored to this channel and topic.
            Channel Context: $contextSummary
            Topic / Niche Focus: ${nicheTopic.ifBlank { "Next breakout upload based on top performing videos" }}
        """.trimIndent()

        val (jsonText, modelUsed) = runWithFallback(primaryIdeasModel, fallbackIdeasModel) { model, _ ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        val root = JSONObject(jsonText)
        val array = root.getJSONArray("ideas")
        val items = (0 until array.length()).map { idx ->
            val obj = array.getJSONObject(idx)
            VideoIdeaItem(
                title = obj.optString("title", "Untitled Idea"),
                hook = obj.optString("hook", ""),
                angle = obj.optString("angle", ""),
                estimatedCtrPotential = obj.optString("ctrPotential", "High")
            )
        }
        recordUsage(
            AiFeatureType.VIDEO_IDEAS,
            nicheTopic.ifBlank { "4 Video Ideas" },
            items.joinToString(" | ") { it.title },
            modelUsed
        )
        return items to modelUsed
    }

    suspend fun generateSeoMetadata(
        videoTopic: String,
        targetAudience: String
    ): Pair<SeoMetadataResult, String> {
        val prompt = """
            Create YouTube SEO packaging for this upcoming video:
            Video Topic / Draft Title: $videoTopic
            Target Audience: ${targetAudience.ifBlank { "General YouTube viewers interested in this topic" }}
        """.trimIndent()

        val (jsonText, modelUsed) = runWithFallback(primarySeoModel, fallbackSeoModel) { model, _ ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        val root = JSONObject(jsonText)
        val titlesArr = root.getJSONArray("optimizedTitles")
        val hashtagsArr = root.getJSONArray("hashtags")
        val tagsArr = root.getJSONArray("keywordTags")

        val result = SeoMetadataResult(
            optimizedTitles = (0 until titlesArr.length()).map { titlesArr.getString(it) },
            description = root.optString("description", ""),
            hashtags = (0 until hashtagsArr.length()).map { hashtagsArr.getString(it) },
            keywordTags = (0 until tagsArr.length()).map { tagsArr.getString(it) }
        )
        recordUsage(
            AiFeatureType.SEO_METADATA,
            videoTopic,
            result.optimizedTitles.firstOrNull() ?: videoTopic,
            modelUsed
        )
        return result to modelUsed
    }

    suspend fun generateThumbnailConcepts(
        videoTitle: String,
        emotionOrAngle: String
    ): Pair<List<ThumbnailConceptItem>, String> {
        val prompt = """
            Design 3 high-CTR YouTube thumbnail concepts to A/B test for:
            Video Title: $videoTitle
            Visual Style / Emotion Cue: ${emotionOrAngle.ifBlank { "Curiosity, bold contrast, mobile feed readability" }}
        """.trimIndent()

        val (jsonText, modelUsed) = runWithFallback(primaryThumbModel, fallbackThumbModel) { model, _ ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        val root = JSONObject(jsonText)
        val array = root.getJSONArray("concepts")
        val items = (0 until array.length()).map { idx ->
            val obj = array.getJSONObject(idx)
            ThumbnailConceptItem(
                conceptName = obj.optString("conceptName", "Concept ${idx + 1}"),
                visualComposition = obj.optString("visualComposition", ""),
                overlayText = obj.optString("overlayText", ""),
                colorContrastStrategy = obj.optString("colorContrastStrategy", "")
            )
        }
        recordUsage(
            AiFeatureType.THUMBNAIL_CONCEPT,
            videoTitle,
            items.joinToString(" | ") { "${it.conceptName}: ${it.overlayText}" },
            modelUsed
        )
        return items to modelUsed
    }

    suspend fun streamGrowthChatReply(
        history: List<Content>,
        userMessage: String,
        channelContext: String,
        onChunk: (String) -> Unit
    ): Pair<String, String> {
        val augmentedMessage = if (history.isEmpty()) {
            "Channel Context: $channelContext\n\nCreator Question: $userMessage"
        } else {
            userMessage
        }

        val (replyText, modelUsed) = runWithFallback { model, _ ->
            val chat = model.startChat(history = history)
            val buffer = StringBuilder()
            chat.sendMessageStream(augmentedMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString()
        }
        recordUsage(AiFeatureType.GROWTH_CHAT, userMessage, replyText, modelUsed)
        return replyText to modelUsed
    }

    private suspend fun recordUsage(
        featureType: AiFeatureType,
        promptSummary: String,
        responsePreview: String,
        modelUsed: String
    ) {
        val uid = auth.currentUser?.uid ?: return
        val docRef = db.collection("ai_usage").document()
        try {
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "featureType" to featureType.name,
                    "promptSummary" to promptSummary.trim().ifEmpty { featureType.title }.take(400),
                    "responsePreview" to responsePreview.trim().ifEmpty { "Completed" }.take(2000),
                    "modelName" to modelUsed.take(80),
                    "monthKey" to Formatters.currentMonthKey(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
        }
    }
}
