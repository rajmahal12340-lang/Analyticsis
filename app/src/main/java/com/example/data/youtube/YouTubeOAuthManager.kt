package com.example.data.youtube

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.tasks.await

sealed interface YouTubeAuthOutcome {
    data class Authorized(val accessToken: String) : YouTubeAuthOutcome
    data class NeedsUserConsent(val pendingIntent: PendingIntent) : YouTubeAuthOutcome
    data class Failed(val message: String) : YouTubeAuthOutcome
}

object YouTubeOAuthManager {
    private const val TAG = "YouTubeOAuth"

    val YOUTUBE_SCOPES = listOf(
        Scope("https://www.googleapis.com/auth/youtube.readonly"),
        Scope("https://www.googleapis.com/auth/yt-analytics.readonly")
    )

    suspend fun requestYouTubeAuthorization(context: Context): YouTubeAuthOutcome {
        return try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(YOUTUBE_SCOPES)
                .build()
            val result = Identity.getAuthorizationClient(context)
                .authorize(request)
                .await()

            val pendingIntent = result.pendingIntent
            if (result.hasResolution() && pendingIntent != null) {
                YouTubeAuthOutcome.NeedsUserConsent(pendingIntent)
            } else {
                val token = result.accessToken
                if (!token.isNullOrBlank()) {
                    YouTubeAuthOutcome.Authorized(token)
                } else {
                    YouTubeAuthOutcome.Failed("Google Authorization did not return a YouTube access token.")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "YouTube OAuth authorization failed", e)
            YouTubeAuthOutcome.Failed(e.localizedMessage ?: "Failed to authorize YouTube access.")
        }
    }

    fun extractTokenFromActivityResult(context: Context, data: Intent?): YouTubeAuthOutcome {
        return try {
            val result = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(data)
            val token = result.accessToken
            if (!token.isNullOrBlank()) {
                YouTubeAuthOutcome.Authorized(token)
            } else {
                YouTubeAuthOutcome.Failed("YouTube authorization was not granted.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed extracting YouTube OAuth result", e)
            YouTubeAuthOutcome.Failed(e.localizedMessage ?: "YouTube OAuth consent cancelled or failed.")
        }
    }
}
