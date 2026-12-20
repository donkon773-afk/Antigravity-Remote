package com.bfailab.antigravity.ui.screens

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bfailab.antigravity.R
import com.bfailab.antigravity.model.MessageRole
import com.bfailab.antigravity.model.ThinkingLevel
import com.bfailab.antigravity.ui.components.AntigravityBrandMark
import com.bfailab.antigravity.ui.components.AntigravityDrawerContent
import com.bfailab.antigravity.ui.components.ArtifactViewerDialog
import com.bfailab.antigravity.ui.components.AuxiliaryInspectorSheet
import com.bfailab.antigravity.ui.components.ComposerBar
import com.bfailab.antigravity.ui.components.MessageItemView
import com.bfailab.antigravity.ui.components.ModelPickerSheet
import com.bfailab.antigravity.ui.components.SettingsDialog
import com.bfailab.antigravity.ui.state.AntigravityUiState
import com.bfailab.antigravity.ui.state.AntigravityViewModel
import com.bfailab.antigravity.ui.state.ConnectionState
import com.bfailab.antigravity.ui.theme.AgyColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AntigravityAppScreen(viewModel: AntigravityViewModel) {
    val state by viewModel.uiState.collectAsState()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    var composerText by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    // Smooth auto-scroll to newest token during streaming
    val lastMsgLength = state.messages.lastOrNull()?.let { it.content.length + it.thinking.length } ?: 0
    LaunchedEffect(state.messages.size, lastMsgLength) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    val selectedModelDisplay = remember(state.settings.selectedModel, state.models) {
        state.models.find { it.id == state.settings.selectedModel }?.name ?: state.settings.selectedModel
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            AntigravityDrawerContent(
                state = state,
                onNewConversation = {
                    viewModel.startNewConversation()
                    scope.launch { drawerState.close() }
                },
                onSelectConversation = { conv ->
                    viewModel.selectConversation(conv)
                    scope.launch { drawerState.close() }
                },
                onSearchChange = viewModel::setSearchQuery,
                onTogglePin = viewModel::togglePin,
                onToggleStar = viewModel::toggleStar,
                onRequestRename = viewModel::setRenamingConversation,
                onDeleteConversation = viewModel::deleteConversation,
                onRefresh = { viewModel.refreshAll(silent = false) },
                onOpenSettings = {
                    scope.launch { drawerState.close() }
                    viewModel.setShowSettingsDialog(true)
                },
            )
        },
    ) {
        Scaffold(
            containerColor = AgyColors.ObsidianBg,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = AgyColors.ObsidianBg,
                        titleContentColor = AgyColors.TextPrimary,
                    ),
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(
                                imageVector = Icons.Outlined.Menu,
                                contentDescription = stringResource(R.string.action_menu),
                                tint = AgyColors.TextPrimary,
                            )
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = state.activeConversation?.title?.ifBlank { stringResource(R.string.new_conversation) } ?: stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                val dotColor = when (state.connectionState) {
                                    ConnectionState.CONNECTED -> AgyColors.SignalEmerald
                                    ConnectionState.DIRECT_READY -> AgyColors.PlasmaCyan
                                    ConnectionState.CONNECTING -> AgyColors.AmberPulse
                                    ConnectionState.NEEDS_SETUP -> AgyColors.AmberPulse
                                    ConnectionState.OFFLINE -> AgyColors.CrimsonAlert
                                }
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(dotColor, CircleShape)
                                )
                                val connectionLabel = when {
                                    state.connectionState == ConnectionState.CONNECTED &&
                                        !state.bridgeHealth?.hostname.isNullOrBlank() -> {
                                        val host = state.bridgeHealth?.hostname.orEmpty()
                                        if (state.activeRouteLabel.isNotBlank()) "$host (${state.activeRouteLabel})" else host
                                    }
                                    else -> stringResource(state.settings.connectionMode.shortLabelRes)
                                }
                                Text(
                                    text = "$connectionLabel • $selectedModelDisplay",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AgyColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { viewModel.setShowInspectorSheet(true) }) {
                            Icon(
                                imageVector = Icons.Outlined.Terminal,
                                contentDescription = stringResource(R.string.session_inspector),
                                tint = AgyColors.PlasmaCyan,
                            )
                        }
                        IconButton(onClick = { viewModel.setShowSettingsDialog(true) }) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = stringResource(R.string.connection_settings),
                                tint = AgyColors.TextSecondary,
                            )
                        }
                    },
                )
            },
            bottomBar = {
                ComposerBar(
                    text = composerText,
                    onTextChange = { composerText = it },
                    selectedModelName = selectedModelDisplay,
                    thinkingLevel = state.settings.thinkingLevel,
                    isStreaming = state.isStreaming,
                    isReadOnlyDesktop = state.activeConversation?.source == "desktop",
                    onSend = {
                        val toSend = composerText
                        composerText = ""
                        viewModel.sendMessage(toSend)
                    },
                    onStop = viewModel::stopGeneration,
                    onOpenModelPicker = { viewModel.setShowModelSheet(true) },
                    onCycleThinking = {
                        val levels = ThinkingLevel.entries
                        val next = levels[(levels.indexOf(state.settings.thinkingLevel) + 1) % levels.size]
                        viewModel.setThinkingLevel(next)
                    },
                )
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Offline / Setup Diagnostic Banner
                if (state.connectionBanner != null || state.connectionState == ConnectionState.NEEDS_SETUP) {
                    val bannerMsg = state.connectionBanner
                        ?: stringResource(R.string.banner_needs_setup)
                    Surface(
                        onClick = { viewModel.setShowSettingsDialog(true) },
                        color = AgyColors.AmberPulseContainer,
                        border = BorderStroke(1.dp, AgyColors.AmberPulse.copy(alpha = 0.4f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = bannerMsg,
                            style = MaterialTheme.typography.bodySmall,
                            color = AgyColors.AmberPulse,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }

                if (state.messages.isEmpty()) {
                    EmptyHeroCanvas(
                        state = state,
                        onSelectStarter = { prompt ->
                            composerText = prompt
                        },
                        onOpenSettings = { viewModel.setShowSettingsDialog(true) },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    val lastAssistantId = state.messages.lastOrNull { it.role == MessageRole.ASSISTANT }?.id
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(top = 8.dp, bottom = 18.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        itemsIndexed(
                            items = state.messages,
                            key = { idx, msg -> "${msg.id}_$idx" },
                        ) { _, message ->
                            MessageItemView(
                                message = message,
                                isLastAssistant = message.id == lastAssistantId,
                                onRegenerate = viewModel::regenerateLastResponse,
                            )
                        }
                    }
                }
            }
        }
    }

    // Bottom Sheets & Dialogs
    if (state.showModelSheet) {
        ModelPickerSheet(
            models = state.models,
            selectedModelId = state.settings.selectedModel,
            thinkingLevel = state.settings.thinkingLevel,
            onSelectModel = viewModel::selectModel,
            onSelectThinking = viewModel::setThinkingLevel,
            onDismiss = { viewModel.setShowModelSheet(false) },
        )
    }

    if (state.showSettingsDialog) {
        SettingsDialog(
            currentSettings = state.settings,
            activeRouteLabel = state.activeRouteLabel,
            isTesting = state.isTestingConnection,
            testResult = state.connectionTestResult,
            onTestConnection = viewModel::testConnectionDraft,
            onRestoreBinding = viewModel::restorePermanentBinding,
            onSave = viewModel::updateSettingsAndSave,
            onDismiss = { viewModel.setShowSettingsDialog(false) },
        )
    }

    if (state.showInspectorSheet) {
        AuxiliaryInspectorSheet(
            state = state,
            onOpenArtifact = { artifact ->
                viewModel.setShowInspectorSheet(false)
                viewModel.openArtifact(artifact)
            },
            onDismiss = { viewModel.setShowInspectorSheet(false) },
        )
    }

    state.activeArtifactContent?.let { (name, content) ->
        ArtifactViewerDialog(
            name = name,
            content = content,
            onDismiss = viewModel::closeArtifactPreview,
        )
    }

    state.renamingConversation?.let { conv ->
        var newTitle by remember(conv.id) { mutableStateOf(conv.title) }
        AlertDialog(
            onDismissRequest = { viewModel.setRenamingConversation(null) },
            containerColor = AgyColors.ElevatedSurface,
            title = { Text(stringResource(R.string.rename_dialog_title), color = AgyColors.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.renameConversation(conv, newTitle) }) {
                    Text(stringResource(R.string.action_save), color = AgyColors.PlasmaCyan)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.setRenamingConversation(null) }) {
                    Text(stringResource(R.string.action_cancel), color = AgyColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun EmptyHeroCanvas(
    state: AntigravityUiState,
    onSelectStarter: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AntigravityBrandMark(size = 64.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            color = AgyColors.TextPrimary,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.hero_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = AgyColors.TextSecondary,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(16.dp))

        // Quick connection pill
        Surface(
            onClick = onOpenSettings,
            shape = RoundedCornerShape(99.dp),
            color = AgyColors.CardSurface,
            border = BorderStroke(1.dp, AgyColors.HairlineBorder),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val dot = when (state.connectionState) {
                    ConnectionState.CONNECTED -> AgyColors.SignalEmerald
                    ConnectionState.DIRECT_READY -> AgyColors.PlasmaCyan
                    else -> AgyColors.AmberPulse
                }
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(dot, CircleShape)
                )
                val pillLabel = if (state.connectionState == ConnectionState.CONNECTED &&
                    !state.bridgeHealth?.hostname.isNullOrBlank()
                ) {
                    val host = state.bridgeHealth?.hostname.orEmpty()
                    if (state.activeRouteLabel.isNotBlank()) "$host • ${state.activeRouteLabel}" else host
                } else {
                    stringResource(state.settings.connectionMode.labelRes)
                }
                Text(
                    text = pillLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = AgyColors.TextPrimary,
                )
                Text(
                    text = stringResource(R.string.action_change_dot),
                    style = MaterialTheme.typography.labelMedium,
                    color = AgyColors.PlasmaCyan,
                )
            }
        }

        Spacer(Modifier.height(26.dp))

        // 2x2 Quick Starter Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StarterCard(
                icon = Icons.Outlined.Route,
                title = stringResource(R.string.starter_plan_title),
                subtitle = stringResource(R.string.starter_plan_sub),
                onClick = { onSelectStarter("/plan ") },
                modifier = Modifier.weight(1f),
            )
            StarterCard(
                icon = Icons.Outlined.BugReport,
                title = stringResource(R.string.starter_debug_title),
                subtitle = stringResource(R.string.starter_debug_sub),
                onClick = { onSelectStarter("/debug ") },
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StarterCard(
                icon = Icons.Outlined.RateReview,
                title = stringResource(R.string.starter_review_title),
                subtitle = stringResource(R.string.starter_review_sub),
                onClick = { onSelectStarter("/review ") },
                modifier = Modifier.weight(1f),
            )
            StarterCard(
                icon = Icons.Outlined.Code,
                title = stringResource(R.string.starter_refactor_title),
                subtitle = stringResource(R.string.starter_refactor_sub),
                onClick = { onSelectStarter("/refactor ") },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StarterCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = AgyColors.CardSurface,
        border = BorderStroke(1.dp, AgyColors.SubtleBorder),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = AgyColors.PlasmaCyan,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = AgyColors.TextPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = AgyColors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
