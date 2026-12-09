package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.Formatters
import com.example.core.UiState
import com.example.data.model.DataSourceType
import com.example.data.model.VideoPerformance
import com.example.data.model.YouTubeAnalyticsSnapshot
import com.example.data.model.YouTubeChannel
import com.example.ui.components.DataSourceBanner
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GrowthAreaChart
import com.example.ui.components.MetricKpiCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberPending
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedCharcoal
import com.example.ui.theme.EmeraldGrowth
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.SoftSilver
import com.example.ui.theme.VioletPro
import com.example.ui.theme.YouTubeRed
import com.example.ui.theme.YouTubeRedBright
import com.example.ui.viewmodel.MainDashboardViewModel

@Composable
fun AnalyticsDashboardScreen(
    viewModel: MainDashboardViewModel,
    onNavigateToPlans: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val channelState by viewModel.channelState.collectAsStateWithLifecycle()
    val analyticsState by viewModel.analyticsState.collectAsStateWithLifecycle()
    val selectedRange by viewModel.selectedRangeDays.collectAsStateWithLifecycle()
    val subscription by viewModel.subscription.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val syncMessage by viewModel.syncMessage.collectAsStateWithLifecycle()
    val syncError by viewModel.syncError.collectAsStateWithLifecycle()

    var showWatchTimeChart by remember { mutableStateOf(false) }

    val consentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.handleYouTubeOAuthConsentResult(context, result.data)
    }

    val channel = (channelState as? UiState.Success)?.data
    val analytics = (analyticsState as? UiState.Success)?.data
    val dataSource = channel?.dataSource?.let { DataSourceType.safeParse(it) }
    val allowedDays = viewModel.effectiveAnalyticsHistoryLimitDays()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            DataSourceBanner(
                dataSource = dataSource,
                channelHandle = channel?.customUrl?.ifBlank { channel.channelTitle }
            )
        }

        item {
            NoticeBanner(
                message = syncError ?: syncMessage,
                isError = syncError != null,
                onDismiss = { viewModel.clearBanners() }
            )
        }

        // Channel Connection & OAuth Card
        item {
            ChannelHeroCard(
                channel = channel,
                isSyncing = isSyncing,
                onConnectAndSync = {
                    viewModel.connectYouTubeAndSync(context) { pendingIntent ->
                        consentLauncher.launch(
                            IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                        )
                    }
                },
                onLoadDemo = { viewModel.loadDemoPreview() },
                onDisconnect = { viewModel.disconnectChannel() }
            )
        }

        // Date Range Filter Chips
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Performance Window",
                    style = MaterialTheme.typography.titleMedium,
                    color = CrispWhite
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(7, 28, 90).forEach { days ->
                        val isLocked = days > allowedDays
                        val selected = selectedRange == days
                        FilterChip(
                            selected = selected,
                            onClick = {
                                if (isLocked) onNavigateToPlans()
                                else viewModel.selectRangeDays(days)
                            },
                            label = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (isLocked) {
                                        Icon(
                                            imageVector = Icons.Filled.Lock,
                                            contentDescription = "Upgrade required",
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                    }
                                    Text("${days}D")
                                }
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonContainer,
                                selectedLabelColor = YouTubeRedBright,
                                containerColor = CharcoalSurface,
                                labelColor = MutedSlate
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = CharcoalBorder,
                                selectedBorderColor = YouTubeRed
                            ),
                            modifier = Modifier.testTag("range_chip_${days}d")
                        )
                    }
                }
            }
        }

        // KPI Grid
        if (analytics != null) {
            item {
                KpiGridSection(analytics = analytics)
            }

            // Chart Mode Toggle + Interactive Growth Chart
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !showWatchTimeChart,
                        onClick = { showWatchTimeChart = false },
                        label = { Text("Views Trend") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CrimsonContainer,
                            selectedLabelColor = YouTubeRedBright,
                            containerColor = CharcoalSurface,
                            labelColor = MutedSlate
                        ),
                        modifier = Modifier.testTag("chart_toggle_views")
                    )
                    FilterChip(
                        selected = showWatchTimeChart,
                        onClick = { showWatchTimeChart = true },
                        label = { Text("Watch Time Trend") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElevatedCharcoal,
                            selectedLabelColor = ElectricBlue,
                            containerColor = CharcoalSurface,
                            labelColor = MutedSlate
                        ),
                        modifier = Modifier.testTag("chart_toggle_watchtime")
                    )
                }
            }

            item {
                GrowthAreaChart(
                    points = analytics.parsedDailySeries(),
                    showWatchTime = showWatchTimeChart
                )
            }

            // Top Performing Videos Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Top Performing Videos",
                        style = MaterialTheme.typography.titleMedium,
                        color = CrispWhite
                    )
                    StatusPill(
                        label = if (analytics.dataSource == DataSourceType.DEMO.name) "DEMO" else "REAL API",
                        containerColor = if (analytics.dataSource == DataSourceType.DEMO.name) AmberSurface else ElevatedCharcoal,
                        contentColor = if (analytics.dataSource == DataSourceType.DEMO.name) AmberPending else EmeraldGrowth
                    )
                }
            }

            val topVideos = analytics.parsedTopVideos()
            if (topVideos.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.PlayCircle,
                        title = "No Video Telemetry Returned",
                        description = "Upload public videos on your authorized channel or verify YouTube Data API v3 permissions."
                    )
                }
            } else {
                items(topVideos, key = { it.videoId }) { video ->
                    TopVideoCard(video = video)
                }
            }
        } else if (channelState is UiState.Loading || analyticsState is UiState.Loading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = YouTubeRed)
                }
            }
        } else {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.CloudOff,
                    title = "No Analytics Synced for ${selectedRange}D",
                    description = "Tap 'Connect YouTube OAuth' above to authorize YouTube Data API v3 & YouTube Analytics API, or tap 'Load Demo Preview' to inspect sample charts."
                )
            }
        }
    }
}

@Composable
private fun ChannelHeroCard(
    channel: YouTubeChannel?,
    isSyncing: Boolean,
    onConnectAndSync: () -> Unit,
    onLoadDemo: () -> Unit,
    onDisconnect: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (channel != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (channel.thumbnailUrl.isNotBlank()) {
                        AsyncImage(
                            model = channel.thumbnailUrl,
                            contentDescription = "Channel Avatar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(CrimsonContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayCircle,
                                contentDescription = "Channel Avatar",
                                tint = YouTubeRedBright,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = channel.channelTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = CrispWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${channel.customUrl.ifBlank { channel.channelId }} • Synced ${Formatters.formatDateTime(channel.lastSyncedAt)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedSlate,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChannelStatChip(
                        label = "Subscribers",
                        value = Formatters.compactNumber(channel.subscriberCount),
                        modifier = Modifier.weight(1f)
                    )
                    ChannelStatChip(
                        label = "Total Views",
                        value = Formatters.compactNumber(channel.viewCount),
                        modifier = Modifier.weight(1f)
                    )
                    ChannelStatChip(
                        label = "Videos",
                        value = Formatters.compactNumber(channel.videoCount),
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Text(
                    text = "Connect Your YouTube Studio",
                    style = MaterialTheme.typography.titleLarge,
                    color = CrispWhite
                )
                Text(
                    text = "Authorize read-only access to YouTube Data API v3 & YouTube Analytics API. AnalyTube never writes to or modifies your channel.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSlate
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onConnectAndSync,
                    enabled = !isSyncing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = YouTubeRed,
                        contentColor = CrispWhite
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("connect_youtube_button")
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            color = CrispWhite,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Syncing...")
                    } else {
                        Icon(
                            imageVector = if (channel?.dataSource == DataSourceType.YOUTUBE_API.name) {
                                Icons.Filled.Refresh
                            } else {
                                Icons.Filled.Link
                            },
                            contentDescription = "Connect YouTube",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (channel?.dataSource == DataSourceType.YOUTUBE_API.name) {
                                "Sync Live Data"
                            } else {
                                "Connect YouTube"
                            },
                            maxLines = 1
                        )
                    }
                }

                if (channel == null) {
                    OutlinedButton(
                        onClick = onLoadDemo,
                        enabled = !isSyncing,
                        border = BorderStroke(1.dp, CharcoalBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("load_demo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Science,
                            contentDescription = "Demo Preview",
                            tint = AmberPending,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Demo", color = SoftSilver)
                    }
                } else {
                    OutlinedButton(
                        onClick = onDisconnect,
                        enabled = !isSyncing,
                        border = BorderStroke(1.dp, CharcoalBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("disconnect_youtube_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LinkOff,
                            contentDescription = "Disconnect",
                            tint = MutedSlate,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Clear", color = MutedSlate)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelStatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ElevatedCharcoal,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MutedSlate
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = CrispWhite,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun KpiGridSection(analytics: YouTubeAnalyticsSnapshot) {
    val netSubs = analytics.subscribersGained - analytics.subscribersLost
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricKpiCard(
                title = "${analytics.rangeDays}D Views",
                value = Formatters.compactNumber(analytics.totalViews),
                subtitle = "Authorized range",
                icon = Icons.Filled.Visibility,
                accentColor = YouTubeRed,
                modifier = Modifier.weight(1f)
            )
            MetricKpiCard(
                title = "Watch Time",
                value = Formatters.formatWatchHours(analytics.watchTimeMinutes),
                subtitle = "${Formatters.compactNumber(analytics.watchTimeMinutes)} mins",
                icon = Icons.Filled.AccessTime,
                accentColor = ElectricBlue,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricKpiCard(
                title = "Avg Duration",
                value = Formatters.formatDurationSeconds(analytics.avgViewDurationSec),
                subtitle = "Per view retention",
                icon = Icons.Filled.TrendingUp,
                accentColor = VioletPro,
                modifier = Modifier.weight(1f)
            )
            MetricKpiCard(
                title = "Net Subscribers",
                value = "${if (netSubs >= 0) "+" else ""}${Formatters.compactNumber(netSubs)}",
                subtitle = "+${analytics.subscribersGained} / -${analytics.subscribersLost}",
                icon = Icons.Filled.People,
                accentColor = EmeraldGrowth,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TopVideoCard(video: VideoPerformance) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (video.thumbnailUrl.isNotBlank()) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(96.dp)
                        .height(56.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .height(56.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ElevatedCharcoal),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayCircle,
                        contentDescription = video.title,
                        tint = YouTubeRedBright,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = CrispWhite,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${Formatters.compactNumber(video.views)} views",
                        style = MaterialTheme.typography.labelMedium,
                        color = YouTubeRedBright
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.ThumbUp,
                            contentDescription = "Likes",
                            tint = MutedSlate,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = Formatters.compactNumber(video.likes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSlate
                        )
                    }
                    if (video.publishedAt.isNotBlank()) {
                        Text(
                            text = video.publishedAt,
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSlate
                        )
                    }
                }
            }
        }
    }
}
