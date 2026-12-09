package com.example.data.youtube

import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

// --- YouTube Data API v3 DTOs ---

@JsonClass(generateAdapter = true)
data class YtChannelListResponse(
    val items: List<YtChannelItem>? = null
)

@JsonClass(generateAdapter = true)
data class YtChannelItem(
    val id: String = "",
    val snippet: YtChannelSnippet? = null,
    val statistics: YtChannelStatistics? = null,
    val contentDetails: YtChannelContentDetails? = null
)

@JsonClass(generateAdapter = true)
data class YtChannelSnippet(
    val title: String? = null,
    val description: String? = null,
    val customUrl: String? = null,
    val thumbnails: YtThumbnailMap? = null
)

@JsonClass(generateAdapter = true)
data class YtThumbnailMap(
    val default: YtThumbnail? = null,
    val medium: YtThumbnail? = null,
    val high: YtThumbnail? = null
)

@JsonClass(generateAdapter = true)
data class YtThumbnail(
    val url: String? = null
)

@JsonClass(generateAdapter = true)
data class YtChannelStatistics(
    val viewCount: String? = null,
    val subscriberCount: String? = null,
    val videoCount: String? = null
)

@JsonClass(generateAdapter = true)
data class YtChannelContentDetails(
    val relatedPlaylists: YtRelatedPlaylists? = null
)

@JsonClass(generateAdapter = true)
data class YtRelatedPlaylists(
    val uploads: String? = null
)

@JsonClass(generateAdapter = true)
data class YtPlaylistItemsResponse(
    val items: List<YtPlaylistItem>? = null
)

@JsonClass(generateAdapter = true)
data class YtPlaylistItem(
    val contentDetails: YtPlaylistItemContent? = null
)

@JsonClass(generateAdapter = true)
data class YtPlaylistItemContent(
    val videoId: String? = null
)

@JsonClass(generateAdapter = true)
data class YtVideoListResponse(
    val items: List<YtVideoItem>? = null
)

@JsonClass(generateAdapter = true)
data class YtVideoItem(
    val id: String = "",
    val snippet: YtVideoSnippet? = null,
    val statistics: YtVideoStatistics? = null
)

@JsonClass(generateAdapter = true)
data class YtVideoSnippet(
    val title: String? = null,
    val publishedAt: String? = null,
    val thumbnails: YtThumbnailMap? = null
)

@JsonClass(generateAdapter = true)
data class YtVideoStatistics(
    val viewCount: String? = null,
    val likeCount: String? = null,
    val commentCount: String? = null
)

// --- YouTube Analytics API v2 DTOs ---

@JsonClass(generateAdapter = true)
data class YtAnalyticsReportResponse(
    val columnHeaders: List<YtColumnHeader>? = null,
    val rows: List<List<Any>>? = null
)

@JsonClass(generateAdapter = true)
data class YtColumnHeader(
    val name: String = "",
    val columnType: String = "",
    val dataType: String = ""
)

interface YouTubeDataApi {
    @GET("youtube/v3/channels")
    suspend fun getMyChannel(
        @Header("Authorization") bearerAuth: String,
        @Query("part") part: String = "snippet,statistics,contentDetails",
        @Query("mine") mine: Boolean = true
    ): YtChannelListResponse

    @GET("youtube/v3/playlistItems")
    suspend fun getUploadPlaylistItems(
        @Header("Authorization") bearerAuth: String,
        @Query("part") part: String = "contentDetails",
        @Query("playlistId") playlistId: String,
        @Query("maxResults") maxResults: Int = 15
    ): YtPlaylistItemsResponse

    @GET("youtube/v3/videos")
    suspend fun getVideosByIds(
        @Header("Authorization") bearerAuth: String,
        @Query("part") part: String = "snippet,statistics",
        @Query("id") ids: String
    ): YtVideoListResponse
}

interface YouTubeAnalyticsApi {
    @GET("v2/reports")
    suspend fun getChannelReport(
        @Header("Authorization") bearerAuth: String,
        @Query("ids") ids: String = "channel==MINE",
        @Query("startDate") startDate: String,
        @Query("endDate") endDate: String,
        @Query("metrics") metrics: String = "views,estimatedMinutesWatched,averageViewDuration,subscribersGained,subscribersLost",
        @Query("dimensions") dimensions: String = "day",
        @Query("sort") sort: String = "day"
    ): YtAnalyticsReportResponse
}

object YouTubeApiFactory {
    private val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    val dataApi: YouTubeDataApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://www.googleapis.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(YouTubeDataApi::class.java)
    }

    val analyticsApi: YouTubeAnalyticsApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://youtubeanalytics.googleapis.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(YouTubeAnalyticsApi::class.java)
    }
}
