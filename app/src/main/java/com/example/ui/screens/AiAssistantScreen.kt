package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.AiResultState
import com.example.core.UiState
import com.example.data.model.AiFeatureType
import com.example.ui.components.NoticeBanner
import com.example.ui.components.StatusPill
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalSurface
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
import com.example.ui.viewmodel.AiStudioViewModel
import com.example.ui.viewmodel.MainDashboardViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiAssistantScreen(
    aiViewModel: AiStudioViewModel,
    dashboardViewModel: MainDashboardViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val channelState by dashboardViewModel.channelState.collectAsStateWithLifecycle()
    val analyticsState by dashboardViewModel.analyticsState.collectAsStateWithLifecycle()
    val subscription by dashboardViewModel.subscription.collectAsStateWithLifecycle()
    val monthlyUsage by aiViewModel.monthlyUsage.collectAsStateWithLifecycle()

    val channel = (channelState as? UiState.Success)?.data
    val analytics = (analyticsState as? UiState.Success)?.data

    var selectedTool by rememberSaveable { mutableStateOf(AiFeatureType.CHANNEL_AUDIT) }
    var copiedNotice by remember { mutableStateOf<String?>(null) }

    val auditState by aiViewModel.auditState.collectAsStateWithLifecycle()
    val ideasLoading by aiViewModel.ideasLoading.collectAsStateWithLifecycle()
    val ideasError by aiViewModel.ideasError.collectAsStateWithLifecycle()
    val ideas by aiViewModel.ideas.collectAsStateWithLifecycle()

    val seoLoading by aiViewModel.seoLoading.collectAsStateWithLifecycle()
    val seoError by aiViewModel.seoError.collectAsStateWithLifecycle()
    val seoResult by aiViewModel.seoResult.collectAsStateWithLifecycle()

    val thumbLoading by aiViewModel.thumbLoading.collectAsStateWithLifecycle()
    val thumbError by aiViewModel.thumbError.collectAsStateWithLifecycle()
    val thumbnails by aiViewModel.thumbnails.collectAsStateWithLifecycle()

    val chatTurns by aiViewModel.chatTurns.collectAsStateWithLifecycle()
    val chatStreaming by aiViewModel.chatStreamingText.collectAsStateWithLifecycle()
    val chatError by aiViewModel.chatError.collectAsStateWithLifecycle()
    val isChatSending by aiViewModel.isChatSending.collectAsStateWithLifecycle()

    var auditFocus by rememberSaveable { mutableStateOf("") }
    var ideaNiche by rememberSaveable { mutableStateOf("") }
    var seoTopic by rememberSaveable { mutableStateOf("") }
    var seoAudience by rememberSaveable { mutableStateOf("") }
    var thumbTitle by rememberSaveable { mutableStateOf("") }
    var thumbCue by rememberSaveable { mutableStateOf("") }
    var chatInput by rememberSaveable { mutableStateOf("") }

    val usedCount = monthlyUsage.size
    val limitCount = subscription.aiMonthlyLimit.toInt().coerceAtLeast(1)
    val progress = (usedCount.toFloat() / limitCount.toFloat()).coerceIn(0f, 1f)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // AI Studio Header & Quota
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, CharcoalBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_ai_studio_orb_1796832225524),
                            contentDescription = "Gemini AI Studio Orb",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Gemini AI Creator Studio",
                                style = MaterialTheme.typography.titleLarge,
                                color = CrispWhite
                            )
                            Text(
                                text = if (channel != null) {
                                    "Context: ${channel.channelTitle} (${channel.dataSource})"
                                } else {
                                    "Connect YouTube or load demo for channel-grounded AI"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedSlate
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Monthly AI Quota (${subscription.planName})",
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftSilver
                            )
                            Text(
                                text = "$usedCount / $limitCount runs",
                                style = MaterialTheme.typography.labelMedium,
                                color = YouTubeRedBright
                            )
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            color = YouTubeRed,
                            trackColor = ElevatedCharcoal,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }
        }

        item {
            NoticeBanner(
                message = copiedNotice,
                isError = false,
                onDismiss = { copiedNotice = null }
            )
        }

        // Tool Switcher
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AiFeatureType.entries) { tool ->
                    val selected = selectedTool == tool
                    FilterChip(
                        selected = selected,
                        onClick = { selectedTool = tool },
                        label = { Text(tool.title) },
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
                        modifier = Modifier.testTag("ai_tab_${tool.name.lowercase()}")
                    )
                }
            }
        }

        when (selectedTool) {
            AiFeatureType.CHANNEL_AUDIT -> {
                item {
                    AiPromptCard(
                        title = "Channel Performance Audit",
                        subtitle = "Streams retention, CTR, and 30-day growth actions grounded in your synced channel stats.",
                        inputLabel = "Focus area (optional)",
                        inputPlaceholder = "e.g. Improve Shorts-to-Longform conversion & 30s retention",
                        value = auditFocus,
                        onValueChange = { auditFocus = it },
                        buttonLabel = "Run Gemini Audit",
                        isLoading = auditState is AiResultState.Loading || auditState is AiResultState.Streaming,
                        buttonTestTag = "run_audit_button",
                        onSubmit = {
                            aiViewModel.runChannelAudit(channel, analytics, auditFocus, subscription)
                        }
                    )
                }
                item {
                    when (val state = auditState) {
                        is AiResultState.Loading -> AiLoadingCard("Analyzing channel telemetry with Gemini...")
                        is AiResultState.Streaming -> AiStreamCard(text = state.text, modelUsed = "Streaming...")
                        is AiResultState.Success -> AiStreamCard(text = state.text, modelUsed = state.modelUsed)
                        is AiResultState.Error -> NoticeBanner(
                            message = state.message,
                            isError = true,
                            onDismiss = {}
                        )
                        AiResultState.Idle -> Unit
                    }
                }
            }

            AiFeatureType.VIDEO_IDEAS -> {
                item {
                    AiPromptCard(
                        title = "Viral Video Idea Generator",
                        subtitle = "Structured concepts with spoken hooks, audience angles, and CTR potential.",
                        inputLabel = "Topic or niche angle",
                        inputPlaceholder = "e.g. AI workflow comparisons for solo creators",
                        value = ideaNiche,
                        onValueChange = { ideaNiche = it },
                        buttonLabel = "Generate 4 Ideas",
                        isLoading = ideasLoading,
                        buttonTestTag = "generate_ideas_button",
                        onSubmit = {
                            aiViewModel.generateIdeas(channel, analytics, ideaNiche, subscription)
                        }
                    )
                }
                if (ideasError != null) {
                    item {
                        NoticeBanner(message = ideasError, isError = true, onDismiss = {})
                    }
                }
                if (ideasLoading) {
                    item { AiLoadingCard("Generating structured video ideas...") }
                }
                items(ideas) { idea ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, CharcoalBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusPill(
                                    label = "CTR: ${idea.estimatedCtrPotential}",
                                    containerColor = EmeraldSurface,
                                    contentColor = EmeraldGrowth
                                )
                                Icon(
                                    imageVector = Icons.Filled.Lightbulb,
                                    contentDescription = "Idea",
                                    tint = YouTubeRedBright,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = idea.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = CrispWhite,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Hook: ${idea.hook}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ElectricBlue
                            )
                            Text(
                                text = idea.angle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = SoftSilver
                            )
                        }
                    }
                }
            }

            AiFeatureType.SEO_METADATA -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, CharcoalBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "SEO Titles, Description & Hashtags",
                                style = MaterialTheme.typography.titleMedium,
                                color = CrispWhite
                            )
                            OutlinedTextField(
                                value = seoTopic,
                                onValueChange = { seoTopic = it },
                                label = { Text("Video topic or draft title") },
                                singleLine = true,
                                colors = darkTextFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("seo_topic_input")
                            )
                            OutlinedTextField(
                                value = seoAudience,
                                onValueChange = { seoAudience = it },
                                label = { Text("Target audience (optional)") },
                                singleLine = true,
                                colors = darkTextFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = { aiViewModel.generateSeo(seoTopic, seoAudience, subscription) },
                                enabled = !seoLoading,
                                colors = ButtonDefaults.buttonColors(containerColor = YouTubeRed),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("generate_seo_button")
                            ) {
                                Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (seoLoading) "Optimizing SEO..." else "Generate SEO Package")
                            }
                        }
                    }
                }
                if (seoError != null) {
                    item { NoticeBanner(message = seoError, isError = true, onDismiss = {}) }
                }
                if (seoLoading) {
                    item { AiLoadingCard("Crafting SEO titles, timestamps & hashtags...") }
                }
                seoResult?.let { seo ->
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, CharcoalBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("Optimized Titles", style = MaterialTheme.typography.titleMedium, color = CrispWhite)
                                seo.optimizedTitles.forEach { titleOption ->
                                    Surface(
                                        color = ElevatedCharcoal,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = titleOption,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = CrispWhite,
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(onClick = {
                                                copyToClipboard(context, "Title", titleOption)
                                                copiedNotice = "Copied SEO title to clipboard."
                                            }) {
                                                Icon(
                                                    Icons.Filled.ContentCopy,
                                                    contentDescription = "Copy title",
                                                    tint = MutedSlate,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("SEO Description", style = MaterialTheme.typography.titleMedium, color = CrispWhite)
                                    IconButton(onClick = {
                                        copyToClipboard(context, "Description", seo.description)
                                        copiedNotice = "Copied SEO description."
                                    }) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy description", tint = MutedSlate)
                                    }
                                }
                                Text(seo.description, style = MaterialTheme.typography.bodyMedium, color = SoftSilver)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Hashtags", style = MaterialTheme.typography.titleMedium, color = CrispWhite)
                                    IconButton(onClick = {
                                        copyToClipboard(context, "Hashtags", seo.hashtags.joinToString(" "))
                                        copiedNotice = "Copied hashtags."
                                    }) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy hashtags", tint = MutedSlate)
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    seo.hashtags.forEach { tag ->
                                        StatusPill(
                                            label = tag,
                                            containerColor = CrimsonContainer,
                                            contentColor = YouTubeRedBright
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AiFeatureType.THUMBNAIL_CONCEPT -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, CharcoalBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Thumbnail A/B Concept Lab",
                                style = MaterialTheme.typography.titleMedium,
                                color = CrispWhite
                            )
                            OutlinedTextField(
                                value = thumbTitle,
                                onValueChange = { thumbTitle = it },
                                label = { Text("Video title") },
                                singleLine = true,
                                colors = darkTextFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("thumb_title_input")
                            )
                            OutlinedTextField(
                                value = thumbCue,
                                onValueChange = { thumbCue = it },
                                label = { Text("Emotion or visual style (optional)") },
                                singleLine = true,
                                colors = darkTextFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = { aiViewModel.generateThumbnails(thumbTitle, thumbCue, subscription) },
                                enabled = !thumbLoading,
                                colors = ButtonDefaults.buttonColors(containerColor = YouTubeRed),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("generate_thumbnails_button")
                            ) {
                                Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (thumbLoading) "Designing Concepts..." else "Suggest 3 Thumbnails")
                            }
                        }
                    }
                }
                if (thumbError != null) {
                    item { NoticeBanner(message = thumbError, isError = true, onDismiss = {}) }
                }
                if (thumbLoading) {
                    item { AiLoadingCard("Designing 3 A/B thumbnail concepts...") }
                }
                items(thumbnails) { concept ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, CharcoalBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(concept.conceptName, style = MaterialTheme.typography.titleMedium, color = CrispWhite)
                                StatusPill(
                                    label = "TEXT: ${concept.overlayText}",
                                    containerColor = VioletSurface,
                                    contentColor = VioletPro
                                )
                            }
                            Text(concept.visualComposition, style = MaterialTheme.typography.bodyMedium, color = SoftSilver)
                            Text(
                                text = "Contrast: ${concept.colorContrastStrategy}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricBlue
                            )
                        }
                    }
                }
            }

            AiFeatureType.GROWTH_CHAT -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, CharcoalBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Gemini Growth Coach (Multi-Turn)",
                                style = MaterialTheme.typography.titleMedium,
                                color = CrispWhite
                            )
                            Text(
                                text = "Ask follow-up strategy questions about publishing cadence, monetization, or retention.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedSlate
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = chatInput,
                                    onValueChange = { chatInput = it },
                                    placeholder = { Text("Ask AnalyTube AI...") },
                                    colors = darkTextFieldColors(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ai_chat_input")
                                )
                                Button(
                                    onClick = {
                                        val msg = chatInput
                                        chatInput = ""
                                        aiViewModel.sendChatMessage(msg, channel, analytics, subscription)
                                    },
                                    enabled = !isChatSending && chatInput.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(containerColor = YouTubeRed),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(54.dp)
                                        .testTag("ai_chat_send_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                                }
                            }
                        }
                    }
                }
                if (chatError != null) {
                    item { NoticeBanner(message = chatError, isError = true, onDismiss = {}) }
                }
                if (chatStreaming != null) {
                    item {
                        AiStreamCard(text = chatStreaming.orEmpty(), modelUsed = "Streaming...")
                    }
                }
                items(chatTurns.reversed()) { turn ->
                    Surface(
                        color = if (turn.isFromUser) CrimsonContainer else CharcoalSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, if (turn.isFromUser) YouTubeRed.copy(alpha = 0.4f) else CharcoalBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (turn.isFromUser) "YOU" else "ANALYTUBE AI (${turn.modelUsed ?: "Gemini"})",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (turn.isFromUser) YouTubeRedBright else ElectricBlue
                            )
                            Text(
                                text = turn.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CrispWhite
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiPromptCard(
    title: String,
    subtitle: String,
    inputLabel: String,
    inputPlaceholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    buttonLabel: String,
    isLoading: Boolean,
    buttonTestTag: String,
    onSubmit: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, CharcoalBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = CrispWhite)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MutedSlate)
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                label = { Text(inputLabel) },
                placeholder = { Text(inputPlaceholder) },
                colors = darkTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = onSubmit,
                enabled = !isLoading,
                colors = ButtonDefaults.buttonColors(containerColor = YouTubeRed),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag(buttonTestTag)
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (isLoading) "Generating..." else buttonLabel)
            }
        }
    }
}

@Composable
private fun AiLoadingCard(label: String) {
    Surface(
        color = CharcoalSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(color = YouTubeRed, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, color = SoftSilver)
        }
    }
}

@Composable
private fun AiStreamCard(text: String, modelUsed: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, CharcoalBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Gemini Analysis", style = MaterialTheme.typography.titleMedium, color = CrispWhite)
                StatusPill(label = modelUsed, containerColor = ElevatedCharcoal, contentColor = ElectricBlue)
            }
            Text(text = text, style = MaterialTheme.typography.bodyLarge, color = SoftSilver)
        }
    }
}

@Composable
fun darkTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = YouTubeRed,
    unfocusedBorderColor = CharcoalBorder,
    focusedTextColor = CrispWhite,
    unfocusedTextColor = CrispWhite,
    focusedLabelColor = YouTubeRedBright,
    unfocusedLabelColor = MutedSlate,
    cursorColor = YouTubeRed,
    focusedContainerColor = ObsidianBlack,
    unfocusedContainerColor = ObsidianBlack
)

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}
