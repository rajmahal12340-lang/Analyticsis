package com.example.data.youtube

import android.util.Log
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.core.unwrapFirestoreError
import com.example.data.model.DataSourceType
import com.example.data.model.YouTubeChannel
import com.example.data.model.YouTubeAnalyticsSnapshot
import com.google.firebase.Firebase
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
import retrofit2.HttpException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

class YouTubeRepository(
    private val db: FirebaseFirestore,
    private val dataApi: YouTubeDataApi = YouTubeApiFactory.dataApi,
    private val analyticsApi: YouTubeAnalyticsApi = YouTubeApiFactory.analyticsApi,
    private val auth: FirebaseAuth = Firebase.auth
) {
    companion object {
        private const val TAG = "YouTubeRepo"
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Google Sign-In required.")

    fun observeChannel(userId: String): Flow<YouTubeChannel?> = flow {
        val path = "youtube_channels/$userId"
        emitAll(
            db.collection("youtube_channels").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        YouTubeChannel::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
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

    fun observeAnalytics(userId: String, rangeDays: Int): Flow<YouTubeAnalyticsSnapshot?> = flow {
        val docId = "${userId}_${rangeDays}d"
        val path = "youtube_analytics/$docId"
        emitAll(
            db.collection("youtube_analytics").document(docId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        YouTubeAnalyticsSnapshot::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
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

    /**
     * Fetches REAL authorized data from YouTube Data API v3 and YouTube Analytics API v2
     * using the user's OAuth 2.0 access token, and persists the verified snapshot to Firestore.
     */
    suspend fun syncLiveYouTubeData(
        accessToken: String,
        rangeDays: Int,
        connectedEmail: String?
    ): Result<YouTubeChannel> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val bearer = "Bearer $accessToken"
        return try {
            // 1. Fetch real channel metadata from YouTube Data API v3
            val channelResponse = dataApi.getMyChannel(bearerAuth = bearer)
            val channelItem = channelResponse.items?.firstOrNull()
                ?: return Result.failure(
                    IllegalStateException(
                        "No YouTube channel found on this Google account. Create or select a YouTube channel and try again."
                    )
                )

            val snippet = channelItem.snippet
            val stats = channelItem.statistics
            val thumbUrl = snippet?.thumbnails?.high?.url
                ?: snippet?.thumbnails?.medium?.url
                ?: snippet?.thumbnails?.default?.url
                ?: ""

            val subCount = stats?.subscriberCount?.toLongOrNull() ?: 0L
            val viewCount = stats?.viewCount?.toLongOrNull() ?: 0L
            val videoCount = stats?.videoCount?.toLongOrNull() ?: 0L

            // 2. Fetch real recent/top videos from uploads playlist + videos endpoint
            val uploadsPlaylistId = channelItem.contentDetails?.relatedPlaylists?.uploads
            val topVideosList = mutableListOf<Map<String, Any>>()
            if (!uploadsPlaylistId.isNullOrBlank()) {
                val playlistRes = dataApi.getUploadPlaylistItems(
                    bearerAuth = bearer,
                    playlistId = uploadsPlaylistId,
                    maxResults = 15
                )
                val videoIds = playlistRes.items
                    ?.mapNotNull { it.contentDetails?.videoId }
                    ?.take(15)
                    .orEmpty()

                if (videoIds.isNotEmpty()) {
                    val videosRes = dataApi.getVideosByIds(
                        bearerAuth = bearer,
                        ids = videoIds.joinToString(",")
                    )
                    val sortedVideos = videosRes.items.orEmpty()
                        .sortedByDescending { it.statistics?.viewCount?.toLongOrNull() ?: 0L }
                        .take(10)

                    sortedVideos.forEach { video ->
                        val vThumb = video.snippet?.thumbnails?.medium?.url
                            ?: video.snippet?.thumbnails?.default?.url
                            ?: ""
                        topVideosList.add(
                            mapOf(
                                "videoId" to video.id,
                                "title" to (video.snippet?.title ?: "Untitled Video").take(140),
                                "thumbnailUrl" to vThumb,
                                "publishedAt" to (video.snippet?.publishedAt ?: "").take(10),
                                "views" to (video.statistics?.viewCount?.toLongOrNull() ?: 0L),
                                "likes" to (video.statistics?.likeCount?.toLongOrNull() ?: 0L),
                                "comments" to (video.statistics?.commentCount?.toLongOrNull() ?: 0L)
                            )
                        )
                    }
                }
            }

            // 3. Fetch real time-series from YouTube Analytics API v2
            val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val endCal = Calendar.getInstance()
            val startCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -rangeDays) }
            val startDateStr = dateFmt.format(startCal.time)
            val endDateStr = dateFmt.format(endCal.time)

            var totalViews = 0L
            var watchTimeMinutes = 0L
            var avgDurationSum = 0L
            var avgDurationCount = 0L
            var subsGained = 0L
            var subsLost = 0L
            val dailySeries = mutableListOf<Map<String, Any>>()

            try {
                val report = analyticsApi.getChannelReport(
                    bearerAuth = bearer,
                    startDate = startDateStr,
                    endDate = endDateStr
                )
                report.rows.orEmpty().forEach { row ->
                    // Columns: [day, views, estimatedMinutesWatched, averageViewDuration, subscribersGained, subscribersLost]
                    val dayStr = row.getOrNull(0)?.toString() ?: ""
                    val dayViews = (row.getOrNull(1) as? Number)?.toLong() ?: 0L
                    val dayWatch = (row.getOrNull(2) as? Number)?.toLong() ?: 0L
                    val dayAvgDur = (row.getOrNull(3) as? Number)?.toLong() ?: 0L
                    val daySubsGain = (row.getOrNull(4) as? Number)?.toLong() ?: 0L
                    val daySubsLoss = (row.getOrNull(5) as? Number)?.toLong() ?: 0L

                    totalViews += dayViews
                    watchTimeMinutes += dayWatch
                    if (dayAvgDur > 0L) {
                        avgDurationSum += dayAvgDur
                        avgDurationCount++
                    }
                    subsGained += daySubsGain
                    subsLost += daySubsLoss

                    if (dailySeries.size < 90) {
                        dailySeries.add(
                            mapOf(
                                "date" to dayStr,
                                "views" to dayViews,
                                "watchMinutes" to dayWatch,
                                "subscribersGained" to daySubsGain
                            )
                        )
                    }
                }
            } catch (analyticsEx: HttpException) {
                // Keep Data API channel stats if Analytics API scope/enablement returns 403/400,
                // but surface a clear warning in logs rather than faking series!
                Log.w(TAG, "YouTube Analytics API returned HTTP ${analyticsEx.code()}", analyticsEx)
                if (analyticsEx.code() == 401 || analyticsEx.code() == 403) {
                    return Result.failure(
                        IllegalStateException(
                            "YouTube Analytics API returned HTTP ${analyticsEx.code()}. Verify YouTube Analytics API is enabled in Google Cloud Console and grant Analytics scope."
                        )
                    )
                }
            }

            val avgDurationSec = if (avgDurationCount > 0) (avgDurationSum / avgDurationCount).coerceAtLeast(0L) else 0L

            // 4. Persist verified channel snapshot in Firestore
            val channelDocRef = db.collection("youtube_channels").document(uid)
            val existingChannel = channelDocRef.get().await()
            val safeChannelTitle = (snippet?.title?.takeIf { it.isNotBlank() } ?: "YouTube Channel").take(150)
            val channelPayload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "channelId" to channelItem.id.take(128).ifBlank { "UC_UNKNOWN" },
                "channelTitle" to safeChannelTitle,
                "customUrl" to (snippet?.customUrl ?: "").take(120),
                "description" to (snippet?.description ?: "").take(1000),
                "thumbnailUrl" to thumbUrl.take(500),
                "subscriberCount" to subCount.coerceAtLeast(0L),
                "viewCount" to viewCount.coerceAtLeast(0L),
                "videoCount" to videoCount.coerceAtLeast(0L),
                "dataSource" to DataSourceType.YOUTUBE_API.name,
                "connectedEmail" to connectedEmail?.take(200),
                "lastSyncedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!existingChannel.exists()) {
                channelPayload["createdAt"] = FieldValue.serverTimestamp()
                channelDocRef.set(channelPayload.filterValues { it != null }).await()
            } else {
                channelDocRef.update(channelPayload.filterKeys { it != "userId" }.filterValues { it != null }).await()
            }

            // 5. Persist verified analytics snapshot in Firestore
            val analyticsDocId = "${uid}_${rangeDays}d"
            val analyticsDocRef = db.collection("youtube_analytics").document(analyticsDocId)
            val existingAnalytics = analyticsDocRef.get().await()
            val analyticsPayload = mutableMapOf<String, Any>(
                "userId" to uid,
                "channelId" to channelItem.id.take(128).ifBlank { "UC_UNKNOWN" },
                "rangeDays" to rangeDays.toLong(),
                "totalViews" to totalViews.coerceAtLeast(0L),
                "watchTimeMinutes" to watchTimeMinutes.coerceAtLeast(0L),
                "avgViewDurationSec" to avgDurationSec,
                "subscribersGained" to subsGained.coerceAtLeast(0L),
                "subscribersLost" to subsLost.coerceAtLeast(0L),
                "dataSource" to DataSourceType.YOUTUBE_API.name,
                "dailySeries" to dailySeries,
                "topVideos" to topVideosList,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!existingAnalytics.exists()) {
                analyticsPayload["createdAt"] = FieldValue.serverTimestamp()
                analyticsDocRef.set(analyticsPayload).await()
            } else {
                analyticsDocRef.update(analyticsPayload.filterKeys { it != "userId" }).await()
            }

            val savedChannel = YouTubeChannel(
                id = uid,
                userId = uid,
                channelId = channelItem.id,
                channelTitle = safeChannelTitle,
                customUrl = snippet?.customUrl ?: "",
                description = snippet?.description ?: "",
                thumbnailUrl = thumbUrl,
                subscriberCount = subCount,
                viewCount = viewCount,
                videoCount = videoCount,
                dataSource = DataSourceType.YOUTUBE_API.name,
                connectedEmail = connectedEmail
            )
            Result.success(savedChannel)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            val errorBody = try { e.response()?.errorBody()?.string() } catch (_: Exception) { null }
            Log.e(TAG, "YouTube API HTTP ${e.code()}: $errorBody", e)
            Result.failure(
                IllegalStateException(
                    "YouTube API HTTP ${e.code()}: Ensure YouTube Data API v3 & Analytics API are enabled on this project."
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to sync YouTube data", e)
            handleFirestoreError(e, OperationType.WRITE, "youtube_channels/$uid")
            Result.failure(e)
        }
    }

    /**
     * Explicitly labeled DEMO preview data (ONLY triggered when user taps "Load Demo Preview").
     */
    suspend fun loadDemoPreview(rangeDays: Int): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val channelDocRef = db.collection("youtube_channels").document(uid)
            val existingChannel = channelDocRef.get().await()
            val channelPayload = mutableMapOf<String, Any>(
                "userId" to uid,
                "channelId" to "UC_DEMO_ANALYTUBE",
                "channelTitle" to "Apex Creator Lab (DEMO)",
                "customUrl" to "@apexcreatorlab_demo",
                "description" to "Labeled demo dataset for exploring AnalyTube charts & Gemini AI workflows before connecting a live YouTube channel.",
                "thumbnailUrl" to "",
                "subscriberCount" to 128_400L,
                "viewCount" to 9_420_850L,
                "videoCount" to 184L,
                "dataSource" to DataSourceType.DEMO.name,
                "lastSyncedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!existingChannel.exists()) {
                channelPayload["createdAt"] = FieldValue.serverTimestamp()
                channelDocRef.set(channelPayload).await()
            } else {
                channelDocRef.update(channelPayload.filterKeys { it != "userId" }).await()
            }

            val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val dailySeries = (0 until rangeDays).map { offset ->
                val cal = Calendar.getInstance().apply {
                    add(Calendar.DAY_OF_YEAR, -(rangeDays - 1 - offset))
                }
                val wave = kotlin.math.sin(offset * 0.42) * 0.25 + 1.0
                val trend = 1.0 + (offset.toDouble() / rangeDays) * 0.35
                val dayViews = (14200 * wave * trend).roundToLong()
                val dayWatch = (dayViews * 4.3).roundToLong()
                val daySubs = (dayViews * 0.0085).roundToLong()
                mapOf(
                    "date" to dateFmt.format(cal.time),
                    "views" to dayViews,
                    "watchMinutes" to dayWatch,
                    "subscribersGained" to daySubs
                )
            }

            val totalViews = dailySeries.sumOf { (it["views"] as Long) }
            val totalWatch = dailySeries.sumOf { (it["watchMinutes"] as Long) }
            val totalSubsGained = dailySeries.sumOf { (it["subscribersGained"] as Long) }

            val demoVideos = listOf(
                mapOf(
                    "videoId" to "demo_vid_1",
                    "title" to "I Tested Gemini AI on 100 Viral YouTube Hooks (Data Breakdown)",
                    "thumbnailUrl" to "",
                    "publishedAt" to dateFmt.format(Date(System.currentTimeMillis() - 86400000L * 4)),
                    "views" to 214_800L,
                    "likes" to 14_200L,
                    "comments" to 920L
                ),
                mapOf(
                    "videoId" to "demo_vid_2",
                    "title" to "How Watch Time Curves Actually Predict 1M Views",
                    "thumbnailUrl" to "",
                    "publishedAt" to dateFmt.format(Date(System.currentTimeMillis() - 86400000L * 11)),
                    "views" to 162_400L,
                    "likes" to 9_850L,
                    "comments" to 612L
                ),
                mapOf(
                    "videoId" to "demo_vid_3",
                    "title" to "2026 YouTube Packaging Blueprint: CTR Above 11%",
                    "thumbnailUrl" to "",
                    "publishedAt" to dateFmt.format(Date(System.currentTimeMillis() - 86400000L * 19)),
                    "views" to 118_900L,
                    "likes" to 7_110L,
                    "comments" to 408L
                ),
                mapOf(
                    "videoId" to "demo_vid_4",
                    "title" to "Why Shorts Subscribers Behave Differently Than Long-Form",
                    "thumbnailUrl" to "",
                    "publishedAt" to dateFmt.format(Date(System.currentTimeMillis() - 86400000L * 26)),
                    "views" to 89_300L,
                    "likes" to 4_620L,
                    "comments" to 285L
                )
            )

            val analyticsDocId = "${uid}_${rangeDays}d"
            val analyticsDocRef = db.collection("youtube_analytics").document(analyticsDocId)
            val existingAnalytics = analyticsDocRef.get().await()
            val analyticsPayload = mutableMapOf<String, Any>(
                "userId" to uid,
                "channelId" to "UC_DEMO_ANALYTUBE",
                "rangeDays" to rangeDays.toLong(),
                "totalViews" to totalViews,
                "watchTimeMinutes" to totalWatch,
                "avgViewDurationSec" to 268L,
                "subscribersGained" to totalSubsGained,
                "subscribersLost" to (totalSubsGained * 0.14).roundToLong(),
                "dataSource" to DataSourceType.DEMO.name,
                "dailySeries" to dailySeries,
                "topVideos" to demoVideos,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!existingAnalytics.exists()) {
                analyticsPayload["createdAt"] = FieldValue.serverTimestamp()
                analyticsDocRef.set(analyticsPayload).await()
            } else {
                analyticsDocRef.update(analyticsPayload.filterKeys { it != "userId" }).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "youtube_channels/$uid")
            Result.failure(e)
        }
    }

    suspend fun disconnectChannel(): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            db.collection("youtube_channels").document(uid).delete().await()
            listOf(7, 28, 90).forEach { days ->
                db.collection("youtube_analytics").document("${uid}_${days}d").delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "youtube_channels/$uid")
            Result.failure(e)
        }
    }
}
