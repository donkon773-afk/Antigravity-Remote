package com.bfailab.antigravity.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bfailab.antigravity.R
import com.bfailab.antigravity.model.Conversation
import com.bfailab.antigravity.ui.state.AntigravityUiState
import com.bfailab.antigravity.ui.state.ConnectionState
import com.bfailab.antigravity.ui.theme.AgyColors

@Composable
fun AntigravityDrawerContent(
    state: AntigravityUiState,
    onNewConversation: () -> Unit,
    onSelectConversation: (Conversation) -> Unit,
    onSearchChange: (String) -> Unit,
    onTogglePin: (Conversation) -> Unit,
    onToggleStar: (Conversation) -> Unit,
    onRequestRename: (Conversation) -> Unit,
    onDeleteConversation: (Conversation) -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val filtered = remember(state.conversations, state.searchQuery) {
        val q = state.searchQuery.trim().lowercase()
        if (q.isEmpty()) state.conversations
        else state.conversations.filter {
            it.title.lowercase().contains(q) || it.summary.lowercase().contains(q)
        }
    }
    val pinned = remember(filtered) { filtered.filter { it.pinned && it.source != "desktop" } }
    val regular = remember(filtered) { filtered.filter { !it.pinned && it.source != "desktop" } }
    val desktop = remember(filtered) { filtered.filter { it.source == "desktop" } }

    ModalDrawerSheet(
        drawerContainerColor = AgyColors.SidebarSurface,
        drawerContentColor = AgyColors.TextPrimary,
        modifier = Modifier.width(310.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Brand Header + Sync Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AntigravityBrandMark(size = 30.dp)
                    Column {
                        Text(
                            text = "ANTIGRAVITY",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = AgyColors.TextPrimary,
                        )
                        Text(
                            text = stringResource(state.settings.connectionMode.shortLabelRes),
                            style = MaterialTheme.typography.labelSmall,
                            color = AgyColors.PlasmaCyan,
                        )
                    }
                }
                IconButton(onClick = onRefresh, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.action_sync),
                        tint = AgyColors.TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Connection Status Pill
            ConnectionStatusPill(
                connectionState = state.connectionState,
                modeLabel = stringResource(state.settings.connectionMode.labelRes),
                engine = state.bridgeHealth?.engine,
                onClick = onOpenSettings,
                modifier = Modifier.padding(horizontal = 14.dp),
            )

            Spacer(Modifier.height(12.dp))

            // Primary "New Conversation" Button
            Button(
                onClick = onNewConversation,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AgyColors.OrbitalIndigo,
                    contentColor = AgyColors.TextPrimary,
                ),
                contentPadding = PaddingValues(vertical = 11.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.new_conversation),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Spacer(Modifier.height(10.dp))

            // Search Input
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchChange,
                placeholder = {
                    Text(
                        stringResource(R.string.drawer_search_placeholder),
                        style = MaterialTheme.typography.bodySmall,
                        color = AgyColors.TextMuted,
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Outlined.Search,
                        contentDescription = null,
                        tint = AgyColors.TextMuted,
                        modifier = Modifier.size(17.dp),
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = AgyColors.CardSurface,
                    unfocusedContainerColor = AgyColors.CardSurface,
                    focusedBorderColor = AgyColors.OrbitalIndigo,
                    unfocusedBorderColor = AgyColors.SubtleBorder,
                    focusedTextColor = AgyColors.TextPrimary,
                    unfocusedTextColor = AgyColors.TextPrimary,
                ),
                textStyle = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
            )

            Spacer(Modifier.height(10.dp))

            // Conversations List
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (pinned.isNotEmpty()) {
                    item { SectionLabel(stringResource(R.string.drawer_section_pinned)) }
                    items(pinned, key = { "pin_${it.id}" }) { conv ->
                        ConversationRow(
                            conversation = conv,
                            selected = state.activeConversation?.id == conv.id,
                            onClick = { onSelectConversation(conv) },
                            onTogglePin = { onTogglePin(conv) },
                            onToggleStar = { onToggleStar(conv) },
                            onRename = { onRequestRename(conv) },
                            onDelete = { onDeleteConversation(conv) },
                        )
                    }
                }

                if (regular.isNotEmpty()) {
                    item { SectionLabel(stringResource(R.string.drawer_section_chats)) }
                    items(regular, key = { it.id }) { conv ->
                        ConversationRow(
                            conversation = conv,
                            selected = state.activeConversation?.id == conv.id,
                            onClick = { onSelectConversation(conv) },
                            onTogglePin = { onTogglePin(conv) },
                            onToggleStar = { onToggleStar(conv) },
                            onRename = { onRequestRename(conv) },
                            onDelete = { onDeleteConversation(conv) },
                        )
                    }
                }

                if (desktop.isNotEmpty()) {
                    item { SectionLabel(stringResource(R.string.drawer_section_desktop, desktop.size)) }
                    items(desktop, key = { it.id }) { conv ->
                        ConversationRow(
                            conversation = conv,
                            selected = state.activeConversation?.id == conv.id,
                            onClick = { onSelectConversation(conv) },
                            onTogglePin = { onTogglePin(conv) },
                            onToggleStar = { onToggleStar(conv) },
                            onRename = { onRequestRename(conv) },
                            onDelete = { onDeleteConversation(conv) },
                        )
                    }
                }

                if (filtered.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.drawer_empty_chats),
                                style = MaterialTheme.typography.bodySmall,
                                color = AgyColors.TextMuted,
                            )
                        }
                    }
                }
            }

            // Bottom Workspace & Settings Dock
            HorizontalDivider(color = AgyColors.SubtleBorder)
            if (state.workspacePath.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        tint = AgyColors.OrbitalIndigoSoft,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = state.workspacePath,
                        style = MaterialTheme.typography.labelSmall,
                        color = AgyColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenSettings)
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = null,
                        tint = AgyColors.TextSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                    Text(
                        text = stringResource(R.string.drawer_connection_settings),
                        style = MaterialTheme.typography.bodyMedium,
                        color = AgyColors.TextPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = AgyColors.TextMuted,
        modifier = Modifier.padding(start = 8.dp, top = 10.dp, bottom = 4.dp),
    )
}

@Composable
private fun ConnectionStatusPill(
    connectionState: ConnectionState,
    modeLabel: String,
    engine: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (dotColor, bgColor, statusText) = when (connectionState) {
        ConnectionState.CONNECTED -> Triple(
            AgyColors.SignalEmerald,
            AgyColors.SignalEmeraldContainer,
            when (engine) {
                "agy-cli" -> stringResource(R.string.status_agy_online)
                "antigravity-sdk" -> stringResource(R.string.status_sdk_online)
                else -> stringResource(R.string.status_connected)
            },
        )

        ConnectionState.DIRECT_READY -> Triple(
            AgyColors.PlasmaCyan,
            AgyColors.PlasmaCyanContainer,
            stringResource(R.string.status_gemini_ready),
        )

        ConnectionState.CONNECTING -> Triple(
            AgyColors.AmberPulse,
            AgyColors.AmberPulseContainer,
            stringResource(R.string.status_connecting),
        )

        ConnectionState.NEEDS_SETUP -> Triple(
            AgyColors.AmberPulse,
            AgyColors.AmberPulseContainer,
            stringResource(R.string.status_needs_api_key),
        )

        ConnectionState.OFFLINE -> Triple(
            AgyColors.CrimsonAlert,
            AgyColors.CrimsonContainer,
            stringResource(R.string.status_offline),
        )
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(dotColor, CircleShape)
                )
                Column {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelLarge,
                        color = dotColor,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = modeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = AgyColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                text = stringResource(R.string.action_configure),
                style = MaterialTheme.typography.labelSmall,
                color = AgyColors.TextPrimary,
            )
        }
    }
}

@Composable
private fun ConversationRow(
    conversation: Conversation,
    selected: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleStar: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val isDesktop = conversation.source == "desktop"

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) AgyColors.OrbitalIndigoContainer else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, AgyColors.OrbitalIndigo.copy(alpha = 0.45f)) else null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (isDesktop) Icons.Outlined.Computer else Icons.Outlined.ChatBubbleOutline,
                contentDescription = null,
                tint = when {
                    selected -> AgyColors.PlasmaCyan
                    isDesktop -> AgyColors.OrbitalIndigoSoft
                    else -> AgyColors.TextMuted
                },
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = conversation.title.ifBlank { stringResource(R.string.new_conversation) },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = AgyColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (conversation.starred) {
                        Icon(
                            imageVector = Icons.Outlined.Star,
                            contentDescription = null,
                            tint = AgyColors.AmberPulse,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                if (conversation.summary.isNotBlank()) {
                    Text(
                        text = conversation.summary,
                        style = MaterialTheme.typography.labelSmall,
                        color = AgyColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (!isDesktop) {
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = stringResource(R.string.action_actions),
                            tint = AgyColors.TextMuted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = AgyColors.ElevatedSurface,
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(if (conversation.pinned) R.string.action_unpin else R.string.action_pin)) },
                            leadingIcon = { Icon(Icons.Outlined.PushPin, null, Modifier.size(17.dp)) },
                            onClick = {
                                menuExpanded = false
                                onTogglePin()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(if (conversation.starred) R.string.action_unstar else R.string.action_star)) },
                            leadingIcon = {
                                Icon(
                                    if (conversation.starred) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                                    null,
                                    Modifier.size(17.dp),
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleStar()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_rename)) },
                            leadingIcon = { Icon(Icons.Outlined.Edit, null, Modifier.size(17.dp)) },
                            onClick = {
                                menuExpanded = false
                                onRename()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete), color = AgyColors.CrimsonAlert) },
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    null,
                                    tint = AgyColors.CrimsonAlert,
                                    modifier = Modifier.size(17.dp),
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                        )
                    }
                }
            }
        }
    }
}
