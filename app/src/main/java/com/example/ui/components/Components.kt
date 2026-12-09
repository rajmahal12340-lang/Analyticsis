package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.Formatters
import com.example.data.model.AdminRoleType
import com.example.data.model.DailyMetricPoint
import com.example.data.model.DataSourceType
import com.example.data.model.UserSubscription
import com.example.ui.theme.AmberPending
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.BlueSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.CrimsonBorder
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedCharcoal
import com.example.ui.theme.EmeraldGrowth
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SoftSilver
import com.example.ui.theme.VioletPro
import com.example.ui.theme.VioletSurface
import com.example.ui.theme.YouTubeRed
import com.example.ui.theme.YouTubeRedBright
import kotlin.math.roundToInt

@Composable
fun AnalyTubeTopHeader(
    subscription: UserSubscription,
    adminRole: AdminRoleType?,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianBlack,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(YouTubeRed, Color(0xFFB80D19))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "AnalyTube brand mark",
                        tint = CrispWhite,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "ANALYTYUBE",
                        style = MaterialTheme.typography.titleLarge,
                        color = CrispWhite,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Creator Intelligence SaaS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSlate
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (adminRole != null) {
                    StatusPill(
                        label = adminRole.name.replace("_", " "),
                        containerColor = VioletSurface,
                        contentColor = VioletPro
                    )
                }
                val isPaid = subscription.planId != "free" && subscription.status == "ACTIVE"
                StatusPill(
                    label = subscription.planName.uppercase(),
                    containerColor = if (isPaid) CrimsonContainer else ElevatedCharcoal,
                    contentColor = if (isPaid) YouTubeRedBright else SoftSilver
                )
            }
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun DataSourceBanner(
    dataSource: DataSourceType?,
    channelHandle: String?,
    modifier: Modifier = Modifier
) {
    val (bg, border, dotColor, title, subtitle) = when (dataSource) {
        DataSourceType.YOUTUBE_API -> Tuple5(
            EmeraldSurface,
            EmeraldGrowth.copy(alpha = 0.45f),
            EmeraldGrowth,
            "LIVE YOUTUBE API CONNECTED",
            "Authorized via Google OAuth (${channelHandle ?: "YouTube Channel"})"
        )
        DataSourceType.DEMO -> Tuple5(
            AmberSurface,
            AmberPending.copy(alpha = 0.55f),
            AmberPending,
            "DEMO DATA — NOT LIVE YOUTUBE",
            "Preview dataset active. Connect YouTube OAuth to fetch real channel metrics."
        )
        null -> Tuple5(
            CharcoalSurface,
            CharcoalBorder,
            MutedSlate,
            "YOUTUBE NOT CONNECTED",
            "Connect your Google account via OAuth to view real channel & video analytics."
        )
    }

    Surface(
        color = bg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, border),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = dotColor,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SoftSilver
                )
            }
        }
    }
}

private data class Tuple5<A, B, C, D, E>(
    val a: A,
    val b: B,
    val c: C,
    val d: D,
    val e: E
)

@Composable
fun NoticeBanner(
    message: String?,
    isError: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(visible = !message.isNullOrBlank()) {
        val bg = if (isError) CrimsonContainer else EmeraldSurface
        val border = if (isError) CrimsonBorder else EmeraldGrowth.copy(alpha = 0.45f)
        val tint = if (isError) YouTubeRedBright else EmeraldGrowth
        val icon = if (isError) Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle

        Surface(
            color = bg,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, border),
            modifier = modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = if (isError) "Error" else "Success",
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = message.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = CrispWhite,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Dismiss notice",
                        tint = MutedSlate,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun MetricKpiCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color = YouTubeRed,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSlate,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = CrispWhite
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = SoftSilver,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun GrowthAreaChart(
    points: List<DailyMetricPoint>,
    showWatchTime: Boolean,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) {
        EmptyStateCard(
            icon = Icons.Filled.WarningAmber,
            title = "No Time-Series Data",
            description = "Sync your connected YouTube channel or load the labeled demo dataset to plot daily growth curves.",
            modifier = modifier
        )
        return
    }

    var selectedIndex by remember(points) { mutableIntStateOf(points.lastIndex) }
    val safeIdx = selectedIndex.coerceIn(0, points.lastIndex)
    val activePoint = points[safeIdx]
    val accentColor = if (showWatchTime) ElectricBlue else YouTubeRed

    Card(
        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (showWatchTime) "Daily Watch Time (mins)" else "Daily Channel Views",
                        style = MaterialTheme.typography.titleMedium,
                        color = CrispWhite
                    )
                    Text(
                        text = "Tap or drag chart to inspect daily performance",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSlate
                    )
                }
                Surface(
                    color = ElevatedCharcoal,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CharcoalBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = activePoint.date,
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSlate
                        )
                        Text(
                            text = if (showWatchTime) {
                                "${Formatters.compactNumber(activePoint.watchMinutes)} mins"
                            } else {
                                "${Formatters.compactNumber(activePoint.views)} views"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = accentColor
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            val values = points.map {
                if (showWatchTime) it.watchMinutes.toFloat() else it.views.toFloat()
            }
            val maxVal = (values.maxOrNull() ?: 1f).coerceAtLeast(1f)
            val minVal = (values.minOrNull() ?: 0f)
            val span = (maxVal - minVal).coerceAtLeast(1f)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            selectedIndex = (ratio * (points.size - 1)).roundToInt()
                        }
                    }
                    .pointerInput(points) {
                        detectHorizontalDragGestures { change, _ ->
                            val ratio = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            selectedIndex = (ratio * (points.size - 1)).roundToInt()
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val topPad = 12.dp.toPx()
                    val bottomPad = 14.dp.toPx()
                    val chartH = (h - topPad - bottomPad).coerceAtLeast(1f)

                    // Subtle horizontal grid lines
                    val gridSteps = 3
                    for (i in 0..gridSteps) {
                        val y = topPad + (chartH / gridSteps) * i
                        drawLine(
                            color = CharcoalBorder.copy(alpha = 0.65f),
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                        )
                    }

                    val coords = values.mapIndexed { idx, v ->
                        val x = if (values.size == 1) w / 2f else (idx.toFloat() / (values.size - 1)) * w
                        val normalized = (v - minVal) / span
                        val y = topPad + chartH * (1f - normalized)
                        Offset(x, y)
                    }

                    if (coords.size >= 2) {
                        val linePath = Path().apply {
                            moveTo(coords.first().x, coords.first().y)
                            for (i in 1 until coords.size) {
                                val prev = coords[i - 1]
                                val curr = coords[i]
                                val cx = (prev.x + curr.x) / 2f
                                cubicTo(cx, prev.y, cx, curr.y, curr.x, curr.y)
                            }
                        }

                        val fillPath = Path().apply {
                            addPath(linePath)
                            lineTo(coords.last().x, h - bottomPad)
                            lineTo(coords.first().x, h - bottomPad)
                            close()
                        }

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = 0.34f),
                                    accentColor.copy(alpha = 0.02f)
                                ),
                                startY = topPad,
                                endY = h - bottomPad
                            )
                        )

                        drawPath(
                            path = linePath,
                            color = accentColor,
                            style = Stroke(
                                width = 2.6.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }

                    val selectedCoord = coords[safeIdx]
                    drawLine(
                        color = CrispWhite.copy(alpha = 0.35f),
                        start = Offset(selectedCoord.x, topPad),
                        end = Offset(selectedCoord.x, h - bottomPad),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawCircle(
                        color = ObsidianBlack,
                        radius = 6.dp.toPx(),
                        center = selectedCoord
                    )
                    drawCircle(
                        color = accentColor,
                        radius = 4.dp.toPx(),
                        center = selectedCoord
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = points.first().date,
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedSlate
                )
                Text(
                    text = "+${Formatters.compactNumber(activePoint.subscribersGained)} subs on day",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldGrowth
                )
                Text(
                    text = points.last().date,
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedSlate
                )
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CharcoalSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(ElevatedCharcoal),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = YouTubeRedBright,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = CrispWhite
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MutedSlate
            )
        }
    }
}

fun paymentStatusColors(status: String): Pair<Color, Color> = when (status) {
    "CONFIRMED" -> EmeraldSurface to EmeraldGrowth
    "DECLINED" -> CrimsonContainer to YouTubeRedBright
    else -> AmberSurface to AmberPending
}

fun supportStatusColors(status: String): Pair<Color, Color> = when (status) {
    "RESOLVED" -> EmeraldSurface to EmeraldGrowth
    "IN_PROGRESS" -> BlueSurface to ElectricBlue
    else -> AmberSurface to AmberPending
}

fun subscriptionStatusColors(status: String): Pair<Color, Color> = when (status) {
    "ACTIVE" -> EmeraldSurface to EmeraldGrowth
    "CANCELLED", "EXPIRED" -> CrimsonContainer to YouTubeRedBright
    else -> ElevatedCharcoal to SoftSilver
}
