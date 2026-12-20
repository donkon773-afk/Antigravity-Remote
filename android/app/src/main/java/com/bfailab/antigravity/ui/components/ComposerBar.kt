package com.bfailab.antigravity.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bfailab.antigravity.R
import com.bfailab.antigravity.model.DefaultCatalog
import com.bfailab.antigravity.model.SlashCommandSpec
import com.bfailab.antigravity.model.ThinkingLevel
import com.bfailab.antigravity.ui.theme.AgyColors

@Composable
fun ComposerBar(
    text: String,
    onTextChange: (String) -> Unit,
    selectedModelName: String,
    thinkingLevel: ThinkingLevel,
    isStreaming: Boolean,
    isReadOnlyDesktop: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onOpenModelPicker: () -> Unit,
    onCycleThinking: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val matchingCommands: List<SlashCommandSpec> = remember(text) {
        val trimmed = text.trimStart()
        if (trimmed.startsWith("/") && !trimmed.contains(" ")) {
            DefaultCatalog.slashCommands.filter {
                it.command.startsWith(trimmed.lowercase())
            }
        } else {
            emptyList()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(AgyColors.ObsidianBg)
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Slash Command Autocomplete Popup
        AnimatedVisibility(visible = matchingCommands.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AgyColors.ElevatedSurface,
                border = BorderStroke(1.dp, AgyColors.HairlineBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    matchingCommands.forEachIndexed { idx, spec ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onTextChange("${spec.command} ") }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = AgyColors.OrbitalIndigoContainer,
                            ) {
                                Text(
                                    text = spec.command,
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AgyColors.PlasmaCyan,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(spec.titleRes),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AgyColors.TextPrimary,
                                )
                                Text(
                                    text = stringResource(spec.descriptionRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AgyColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (idx < matchingCommands.lastIndex) {
                            HorizontalDivider(color = AgyColors.SubtleBorder)
                        }
                    }
                }
            }
        }

        // Floating Antigravity Composer Container
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = AgyColors.CardSurface,
            border = BorderStroke(
                1.dp,
                if (isStreaming) AgyColors.PlasmaCyan.copy(alpha = 0.5f) else AgyColors.HairlineBorder,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                ) {
                    if (text.isEmpty()) {
                        Text(
                            text = stringResource(
                                if (isReadOnlyDesktop) R.string.composer_placeholder_readonly
                                else R.string.composer_placeholder
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = AgyColors.TextMuted,
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = onTextChange,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = AgyColors.TextPrimary),
                        cursorBrush = SolidColor(AgyColors.PlasmaCyan),
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Quick Control Chips: Model + Thinking + Slash hint
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Surface(
                            onClick = onOpenModelPicker,
                            shape = RoundedCornerShape(9.dp),
                            color = AgyColors.ElevatedSurface,
                            border = BorderStroke(1.dp, AgyColors.SubtleBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = null,
                                    tint = AgyColors.OrbitalIndigoSoft,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = selectedModelName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AgyColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Surface(
                            onClick = onCycleThinking,
                            shape = RoundedCornerShape(9.dp),
                            color = if (thinkingLevel != ThinkingLevel.OFF) AgyColors.PlasmaCyanContainer else AgyColors.ElevatedSurface,
                            border = BorderStroke(
                                1.dp,
                                if (thinkingLevel != ThinkingLevel.OFF) AgyColors.PlasmaCyan.copy(alpha = 0.4f) else AgyColors.SubtleBorder,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Psychology,
                                    contentDescription = null,
                                    tint = if (thinkingLevel != ThinkingLevel.OFF) AgyColors.PlasmaCyan else AgyColors.TextMuted,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = stringResource(thinkingLevel.labelRes),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (thinkingLevel != ThinkingLevel.OFF) AgyColors.PlasmaCyan else AgyColors.TextMuted,
                                )
                            }
                        }

                        if (text.isEmpty()) {
                            Surface(
                                onClick = { onTextChange("/") },
                                shape = RoundedCornerShape(9.dp),
                                color = AgyColors.ElevatedSurface,
                                border = BorderStroke(1.dp, AgyColors.SubtleBorder),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Bolt,
                                        contentDescription = stringResource(R.string.composer_slash_commands),
                                        tint = AgyColors.AmberPulse,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    // Send or Stop Button
                    if (isStreaming) {
                        Surface(
                            onClick = onStop,
                            shape = CircleShape,
                            color = AgyColors.CrimsonAlert,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Stop,
                                    contentDescription = stringResource(R.string.composer_stop),
                                    tint = AgyColors.ObsidianBg,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    } else {
                        val canSend = text.isNotBlank()
                        Surface(
                            onClick = { if (canSend) onSend() },
                            shape = CircleShape,
                            color = if (canSend) AgyColors.OrbitalIndigo else AgyColors.ElevatedSurface,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.ArrowUpward,
                                    contentDescription = stringResource(R.string.composer_send),
                                    tint = if (canSend) AgyColors.TextPrimary else AgyColors.TextMuted,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
