package com.bfailab.antigravity.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bfailab.antigravity.R
import com.bfailab.antigravity.model.ChatMessage
import com.bfailab.antigravity.model.MessageRole
import com.bfailab.antigravity.model.ToolCallItem
import com.bfailab.antigravity.model.ToolCallStatus
import com.bfailab.antigravity.ui.theme.AgyColors

@Composable
fun MessageItemView(
    message: ChatMessage,
    isLastAssistant: Boolean,
    onRegenerate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (message.role == MessageRole.USER) {
        UserMessageBubble(message = message, modifier = modifier)
    } else {
        AssistantTurnView(
            message = message,
            isLastAssistant = isLastAssistant,
            onRegenerate = onRegenerate,
            modifier = modifier,
        )
    }
}

@Composable
private fun UserMessageBubble(
    message: ChatMessage,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.End,
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 6.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
            color = AgyColors.UserBubble,
            border = BorderStroke(1.dp, AgyColors.OrbitalIndigo.copy(alpha = 0.35f)),
            modifier = Modifier.widthIn(max = 310.dp),
        ) {
            Text(
                text = message.content,
                style = MaterialTheme.typography.bodyLarge,
                color = AgyColors.TextPrimary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun AssistantTurnView(
    message: ChatMessage,
    isLastAssistant: Boolean,
    onRegenerate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboardManager.current
    val infiniteTransition = rememberInfiniteTransition(label = "stream_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_alpha",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Antigravity Agent Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(
                        color = if (message.isError) AgyColors.CrimsonContainer else AgyColors.OrbitalIndigoContainer,
                        shape = RoundedCornerShape(7.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (message.isError) Icons.Outlined.ErrorOutline else Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = if (message.isError) AgyColors.CrimsonAlert else AgyColors.PlasmaCyan,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = "Antigravity",
                style = MaterialTheme.typography.titleSmall,
                color = AgyColors.TextPrimary,
                fontWeight = FontWeight.SemiBold,
            )
            if (message.isStreaming) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .alpha(pulseAlpha)
                        .background(AgyColors.PlasmaCyan, CircleShape)
                )
                Text(
                    text = stringResource(
                        if (message.thinking.isNotEmpty() && message.content.isEmpty()) R.string.status_thinking
                        else R.string.status_generating
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = AgyColors.PlasmaCyan,
                )
            }
        }

        // Collapsible Thinking / Reasoning Section
        if (message.thinking.isNotBlank()) {
            ThinkingAccordion(
                thinking = message.thinking,
                isStreaming = message.isStreaming && message.content.isEmpty(),
            )
        }

        // Structured Tool Calls
        if (message.toolCalls.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                message.toolCalls.forEach { call ->
                    ToolCallCard(call = call)
                }
            }
        }

        // Main Response Markdown Body
        if (message.content.isNotBlank()) {
            if (message.isError) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AgyColors.CrimsonContainer,
                    border = BorderStroke(1.dp, AgyColors.CrimsonAlert.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AgyColors.CrimsonAlert,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            } else {
                MarkdownText(markdown = message.content)
            }
        } else if (message.isStreaming && message.thinking.isBlank() && message.toolCalls.isEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 4.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = AgyColors.PlasmaCyan,
                )
                Text(
                    text = stringResource(R.string.status_connecting_agent),
                    style = MaterialTheme.typography.bodySmall,
                    color = AgyColors.TextMuted,
                )
            }
        }

        // Footer Actions & Token Telemetry
        if (!message.isStreaming && (message.content.isNotBlank() || message.usage != null)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { clipboard.setText(AnnotatedString(message.content)) },
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = stringResource(R.string.action_copy_response),
                            tint = AgyColors.TextMuted,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    if (isLastAssistant) {
                        IconButton(
                            onClick = onRegenerate,
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = stringResource(R.string.action_retry),
                                tint = AgyColors.TextMuted,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }

                message.usage?.takeIf { it.totalTokens > 0 }?.let { u ->
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = AgyColors.CardSurface,
                        border = BorderStroke(1.dp, AgyColors.SubtleBorder),
                    ) {
                        Text(
                            text = buildString {
                                append("↑${u.promptTokens} · ↓${u.outputTokens}")
                                if (u.thoughtTokens > 0) append(" · ✦${u.thoughtTokens}")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = AgyColors.TextMuted,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThinkingAccordion(
    thinking: String,
    isStreaming: Boolean,
) {
    var expanded by remember(isStreaming) { mutableStateOf(isStreaming) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = AgyColors.CardSurface,
        border = BorderStroke(
            1.dp,
            if (isStreaming) AgyColors.PlasmaCyan.copy(alpha = 0.45f) else AgyColors.SubtleBorder,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Psychology,
                        contentDescription = null,
                        tint = AgyColors.PlasmaCyan,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(
                            if (isStreaming) R.string.thinking_process_streaming
                            else R.string.thinking_process
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = AgyColors.PlasmaCyan,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = AgyColors.TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
            AnimatedVisibility(visible = expanded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(24.dp)
                            .background(AgyColors.PlasmaCyan.copy(alpha = 0.5f), RoundedCornerShape(2.dp))
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = thinking.trim(),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 18.sp,
                        ),
                        color = AgyColors.TextSecondary,
                    )
                }
            }
        }
    }
}

@Composable
fun ToolCallCard(
    call: ToolCallItem,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = AgyColors.ElevatedSurface,
        border = BorderStroke(1.dp, AgyColors.HairlineBorder),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    when (call.status) {
                        ToolCallStatus.RUNNING -> CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = AgyColors.AmberPulse,
                        )

                        ToolCallStatus.COMPLETED -> Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = AgyColors.SignalEmerald,
                            modifier = Modifier.size(16.dp),
                        )

                        ToolCallStatus.ERROR -> Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = AgyColors.CrimsonAlert,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.Terminal,
                        contentDescription = null,
                        tint = AgyColors.OrbitalIndigoSoft,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = call.name,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = AgyColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = AgyColors.TextMuted,
                    modifier = Modifier.size(16.dp),
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AgyColors.CodeSurface)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (call.args.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.tool_args),
                            style = MaterialTheme.typography.labelSmall,
                            color = AgyColors.TextMuted,
                        )
                        Text(
                            text = call.args,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            color = AgyColors.PlasmaCyan,
                        )
                    }
                    if (call.result.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.tool_output),
                            style = MaterialTheme.typography.labelSmall,
                            color = AgyColors.TextMuted,
                        )
                        Text(
                            text = call.result.take(1500),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            color = AgyColors.TextSecondary,
                        )
                    }
                }
            }
        }
    }
}
