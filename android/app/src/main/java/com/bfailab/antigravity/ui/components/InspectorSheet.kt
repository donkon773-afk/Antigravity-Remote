package com.bfailab.antigravity.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bfailab.antigravity.R
import com.bfailab.antigravity.model.ArtifactSummary
import com.bfailab.antigravity.ui.state.AntigravityUiState
import com.bfailab.antigravity.ui.theme.AgyColors

/**
 * Mobile counterpart of Antigravity 2.0's right-hand Auxiliary Pane:
 * inspects active tool calls, token telemetry, Desktop Markdown artifacts,
 * and workspace files streamed from the PC Companion Bridge.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuxiliaryInspectorSheet(
    state: AntigravityUiState,
    onOpenArtifact: (ArtifactSummary) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        stringResource(R.string.inspector_tab_tools, state.allSessionToolCalls.size),
        stringResource(R.string.inspector_tab_artifacts, state.artifacts.size),
        stringResource(R.string.inspector_tab_files, state.workspaceFiles.size),
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = AgyColors.SidebarSurface,
        contentColor = AgyColors.TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 340.dp, max = 560.dp)
                .navigationBarsPadding(),
        ) {
            Text(
                text = stringResource(R.string.session_inspector),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            )

            // Session Token Telemetry Row
            val tokens = state.sessionTokens
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MetricTile(stringResource(R.string.inspector_metric_input), tokens.promptTokens.toString(), Modifier.weight(1f))
                MetricTile(stringResource(R.string.inspector_metric_output), tokens.outputTokens.toString(), Modifier.weight(1f))
                MetricTile(stringResource(R.string.inspector_metric_thoughts), tokens.thoughtTokens.toString(), Modifier.weight(1f))
            }

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = AgyColors.SidebarSurface,
                contentColor = AgyColors.PlasmaCyan,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = AgyColors.PlasmaCyan,
                    )
                },
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }

            when (selectedTab) {
                0 -> {
                    val tools = state.allSessionToolCalls
                    if (tools.isEmpty()) {
                        EmptyInspectorHint(
                            icon = Icons.Outlined.Terminal,
                            text = stringResource(R.string.inspector_empty_tools),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(tools, key = { it.id }) { call ->
                                ToolCallCard(call = call)
                            }
                        }
                    }
                }

                1 -> {
                    if (state.artifacts.isEmpty()) {
                        EmptyInspectorHint(
                            icon = Icons.Outlined.Description,
                            text = stringResource(R.string.inspector_empty_artifacts),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(state.artifacts, key = { it.name }) { artifact ->
                                Surface(
                                    onClick = { onOpenArtifact(artifact) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = AgyColors.CardSurface,
                                    border = BorderStroke(1.dp, AgyColors.SubtleBorder),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(
                                            Icons.Outlined.Description,
                                            contentDescription = null,
                                            tint = AgyColors.PlasmaCyan,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = artifact.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = AgyColors.TextPrimary,
                                            )
                                            Text(
                                                text = stringResource(R.string.inspector_bytes, artifact.sizeBytes),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = AgyColors.TextMuted,
                                            )
                                        }
                                        Text(
                                            text = stringResource(R.string.action_open),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = AgyColors.OrbitalIndigoSoft,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    if (state.workspaceFiles.isEmpty()) {
                        EmptyInspectorHint(
                            icon = Icons.Outlined.FolderOpen,
                            text = stringResource(R.string.inspector_empty_files),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (state.workspacePath.isNotBlank()) {
                                item {
                                    Text(
                                        text = state.workspacePath,
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AgyColors.PlasmaCyan,
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    )
                                }
                            }
                            items(state.workspaceFiles, key = { it.path }) { file ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(AgyColors.CardSurface, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.InsertDriveFile,
                                        contentDescription = null,
                                        tint = AgyColors.TextMuted,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = file.path,
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AgyColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = AgyColors.CardSurface,
        border = BorderStroke(1.dp, AgyColors.SubtleBorder),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = AgyColors.TextMuted)
            Text(
                value,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.titleSmall,
                color = AgyColors.TextPrimary,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun EmptyInspectorHint(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = null, tint = AgyColors.TextMuted, modifier = Modifier.size(28.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = AgyColors.TextSecondary,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
fun ArtifactViewerDialog(
    name: String,
    content: String,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(AgyColors.ObsidianBg)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AgyColors.SidebarSurface)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.action_close), tint = AgyColors.TextPrimary)
                }
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    color = AgyColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                MarkdownText(markdown = content)
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
