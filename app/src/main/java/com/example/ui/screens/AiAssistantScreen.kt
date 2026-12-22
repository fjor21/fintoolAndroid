package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ai.AiConsentStatus
import com.example.data.ai.AiUsageSnapshot
import com.example.data.firebase.AiPayloadLimits
import com.example.data.model.AiChatMessage
import com.example.data.model.UiState
import com.example.ui.AiStreamState
import com.example.ui.components.ErrorBanner
import com.example.ui.components.FintechCard
import com.example.ui.components.StatusPill
import com.example.ui.i18n.LocalStrings
import com.example.ui.theme.Amber700
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.Emerald100
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Emerald700
import com.example.ui.theme.Navy900
import com.example.ui.theme.PureWhite

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiAssistantScreen(
    messagesState: UiState<List<AiChatMessage>>,
    streamState: AiStreamState,
    usageSnapshot: AiUsageSnapshot,
    consentStatus: AiConsentStatus,
    isBackendConfigured: Boolean,
    canRetry: Boolean,
    onGrantConsent: () -> Unit,
    onDeclineConsent: () -> Unit,
    prefillPrompt: String?,
    onPrefillConsumed: () -> Unit,
    onSendMessage: (String, String) -> Unit,
    onRetryLastMessage: () -> Unit,
    onClearConversation: () -> Unit,
    onDismissError: () -> Unit,
    onOpenPlans: () -> Unit,
) {
    val strings = LocalStrings.current
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    var inputText by remember { mutableStateOf("") }
    var showConsentReview by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(prefillPrompt) {
        if (!prefillPrompt.isNullOrBlank()) {
            inputText = prefillPrompt.take(AiPayloadLimits.MAX_USER_PROMPT_CHARS)
            onPrefillConsumed()
        }
    }

    LaunchedEffect(messages.size, streamState) {
        val totalItems = messages.size + if (streamState is AiStreamState.Loading || streamState is AiStreamState.Streaming) 1 else 0
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    val isBusy = streamState is AiStreamState.Loading || streamState is AiStreamState.Streaming
    val isServiceDisabled = isBackendConfigured && usageSnapshot.isAuthoritative && !usageSnapshot.aiEnabled
    val isLimitReached = isBackendConfigured && usageSnapshot.isLimitReached
    val hasConsent = consentStatus == AiConsentStatus.GRANTED
    val canCompose = isBackendConfigured && !isServiceDisabled && !isLimitReached

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 760.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("FinanTool AI", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                        StatusPill("Gemini", Emerald100, Emerald700)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        val badgeText = when {
                            !isBackendConfigured -> strings.aiBackendNotConnectedBadge
                            isServiceDisabled -> strings.aiServerPausedBadge
                            usageSnapshot.isLoading && !usageSnapshot.isAuthoritative -> strings.aiQuotaLoading
                            usageSnapshot.isAuthoritative -> strings.aiPlanQuotaLine(
                                usageSnapshot.planTier,
                                usageSnapshot.usedToday,
                                usageSnapshot.dailyLimit,
                                usageSnapshot.remainingToday,
                            )
                            else -> strings.aiSubtitle
                        }
                        StatusPill(
                            text = badgeText,
                            containerColor = if (!isBackendConfigured || isServiceDisabled || isLimitReached) {
                                AmberContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = if (!isBackendConfigured || isServiceDisabled || isLimitReached) {
                                Amber700
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.testTag("ai_quota_badge"),
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hasConsent) {
                        IconButton(onClick = onDeclineConsent, modifier = Modifier.testTag("ai_revoke_consent_icon_button")) {
                            Icon(Icons.Outlined.PrivacyTip, contentDescription = strings.aiConsentRevoke, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (messages.isNotEmpty()) {
                        IconButton(onClick = onClearConversation, modifier = Modifier.testTag("clear_ai_chat_button")) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = strings.aiClear, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            if (!isBackendConfigured) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AmberContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("ai_backend_not_configured_banner"),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = strings.aiBackendNotConfiguredTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Amber700,
                        )
                        Text(
                            text = strings.aiBackendNotConfiguredBody,
                            style = MaterialTheme.typography.bodySmall,
                            color = Amber700,
                        )
                    }
                }
            }

            // Hard RGPD consent gate before transmitting any financial data
            if (!hasConsent || showConsentReview) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (consentStatus == AiConsentStatus.DECLINED && !showConsentReview) {
                        FintechCard {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PrivacyTip,
                                    contentDescription = strings.aiConsentDeclinedTitle,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(36.dp),
                                )
                                Text(
                                    text = strings.aiConsentDeclinedTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = strings.aiConsentDeclinedBody,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(
                                    onClick = { showConsentReview = true },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("ai_review_consent_button"),
                                ) {
                                    Text(strings.aiConsentEnableAgain)
                                }
                            }
                        }
                    } else {
                        FintechCard {
                            Column(
                                modifier = Modifier.fillMaxWidth().testTag("ai_rgpd_consent_card"),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier.size(40.dp).clip(CircleShape).background(Emerald100),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.PrivacyTip,
                                            contentDescription = strings.aiConsentTitle,
                                            tint = Emerald700,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                    Text(
                                        text = strings.aiConsentTitle,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Text(
                                    text = strings.aiConsentBody,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    strings.aiConsentDataItems.forEach { item ->
                                        Text(
                                            text = "• $item",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                                Text(
                                    text = strings.aiConsentBackendNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            showConsentReview = false
                                            onDeclineConsent()
                                        },
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("ai_consent_decline_button"),
                                        shape = RoundedCornerShape(12.dp),
                                    ) {
                                        Text(strings.aiConsentDecline)
                                    }
                                    Button(
                                        onClick = {
                                            showConsentReview = false
                                            onGrantConsent()
                                        },
                                        enabled = isBackendConfigured,
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("ai_consent_accept_button"),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Navy900, contentColor = PureWhite),
                                    ) {
                                        Text(strings.aiConsentAccept)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (messagesState is UiState.Error) {
                    ErrorBanner(message = messagesState.message, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                }
                if (isServiceDisabled) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = AmberContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("ai_service_disabled_banner"),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = strings.aiServiceDisabledTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = Amber700,
                            )
                            Text(
                                text = strings.aiServiceDisabledBody,
                                style = MaterialTheme.typography.bodySmall,
                                color = Amber700,
                            )
                        }
                    }
                }
                if (streamState is AiStreamState.Error) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ErrorBanner(
                            message = streamState.kind.resolve(strings),
                            onDismiss = onDismissError,
                        )
                        if (canRetry) {
                            OutlinedButton(
                                onClick = onRetryLastMessage,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(48.dp).testTag("ai_retry_button"),
                            ) {
                                Text(strings.aiRetryAction)
                            }
                        }
                    }
                }
                if (isLimitReached) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = AmberContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("ai_limit_reached_banner"),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = strings.aiLimitReachedTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = Amber700,
                            )
                            Text(
                                text = strings.aiLimitReachedBody(usageSnapshot.dailyLimit),
                                style = MaterialTheme.typography.bodySmall,
                                color = Amber700,
                            )
                            Button(
                                onClick = onOpenPlans,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Navy900, contentColor = PureWhite),
                                modifier = Modifier.testTag("ai_view_plans_button"),
                            ) {
                                Text(strings.aiViewPlans)
                            }
                        }
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth().testTag("ai_chat_list"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (messages.isEmpty() && !isBusy) {
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier.size(56.dp).clip(CircleShape).background(Navy900),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Outlined.AutoAwesome, contentDescription = "AI", tint = Emerald500, modifier = Modifier.size(28.dp))
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(strings.aiEmptyTitle, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(strings.aiEmptySub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(20.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    strings.aiSuggestedPrompts.forEach { prompt ->
                                        Surface(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable(enabled = canCompose) { onSendMessage(prompt, "GENERAL") },
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        ) {
                                            Text(
                                                text = prompt,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                color = if (!canCompose) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = strings.aiLocalQuotaDisclaimer,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                TextButton(
                                    onClick = onDeclineConsent,
                                    modifier = Modifier.testTag("ai_revoke_consent_button"),
                                ) {
                                    Text(strings.aiConsentRevoke, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    items(messages, key = { it.id }) { msg ->
                        ChatBubble(text = msg.content, isUser = msg.role != "MODEL")
                    }

                    when (streamState) {
                        AiStreamState.Loading -> item(key = "streaming_loading") {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Emerald500, strokeWidth = 2.dp)
                                        Text(strings.aiAnalyzing, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        is AiStreamState.Streaming -> item(key = "streaming_text") {
                            ChatBubble(text = streamState.partialText, isUser = false)
                        }
                        else -> Unit
                    }
                }

                Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it.take(AiPayloadLimits.MAX_USER_PROMPT_CHARS) },
                            placeholder = { Text(strings.aiInputHint) },
                            enabled = canCompose,
                            maxLines = 4,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.weight(1f).testTag("ai_prompt_input"),
                        )
                        val canSend = inputText.isNotBlank() && !isBusy && canCompose
                        Surface(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .clickable(enabled = canSend) {
                                    val prompt = inputText
                                    inputText = ""
                                    onSendMessage(prompt, "GENERAL")
                                }
                                .testTag("ai_send_button"),
                            shape = CircleShape,
                            color = if (canSend) Emerald500 else MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = strings.sendLabel,
                                    tint = if (canSend) Navy900 else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(text: String, isUser: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 310.dp),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp,
            ),
            color = if (isUser) Navy900 else MaterialTheme.colorScheme.surface,
            border = if (isUser) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isUser) PureWhite else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}
