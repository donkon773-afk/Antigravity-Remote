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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bfailab.antigravity.data.DeviceBinding
import com.bfailab.antigravity.model.AppSettings
import com.bfailab.antigravity.model.ConnectionMode
import com.bfailab.antigravity.ui.theme.AgyColors

@Composable
fun SettingsDialog(
    currentSettings: AppSettings,
    activeRouteLabel: String,
    isTesting: Boolean,
    testResult: Pair<Boolean, String>?,
    onTestConnection: (AppSettings) -> Unit,
    onRestoreBinding: () -> Unit,
    onSave: (AppSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(currentSettings) { mutableStateOf(currentSettings) }
    var showSecret by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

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
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Закрыть", tint = AgyColors.TextPrimary)
                    }
                    Text(
                        text = "Подключение Antigravity",
                        style = MaterialTheme.typography.titleLarge,
                        color = AgyColors.TextPrimary,
                    )
                }
                Button(
                    onClick = { onSave(draft) },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AgyColors.OrbitalIndigo),
                ) {
                    Text("Сохранить")
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Mode Selection Cards
                Text(
                    text = "РЕЖИМ ПОДКЛЮЧЕНИЯ",
                    style = MaterialTheme.typography.labelSmall,
                    color = AgyColors.TextMuted,
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModeCard(
                        selected = draft.connectionMode == ConnectionMode.PC_BRIDGE,
                        icon = Icons.Outlined.Computer,
                        title = "ПК-мост Antigravity (Рекомендуется)",
                        subtitle = "Antigravity SDK, стриминг мыслей и вызовов инструментов, синхронизация локальных чатов Desktop и файлов проекта по Wi-Fi / Tailscale / USB.",
                        onClick = { draft = draft.copy(connectionMode = ConnectionMode.PC_BRIDGE) },
                    )
                    ModeCard(
                        selected = draft.connectionMode == ConnectionMode.DIRECT_GEMINI,
                        icon = Icons.Outlined.Cloud,
                        title = "Прямой Gemini API (Автономно)",
                        subtitle = "Работает прямо с телефона без ПК. Поддерживает потоковую генерацию, Thinking и историю диалогов локально на устройстве.",
                        onClick = { draft = draft.copy(connectionMode = ConnectionMode.DIRECT_GEMINI) },
                    )
                    ModeCard(
                        selected = draft.connectionMode == ConnectionMode.CONVERSATION_SERVICE,
                        icon = Icons.Outlined.Hub,
                        title = "Прямой Connect RPC (ConversationService)",
                        subtitle = "Напрямую к product.v1.ConversationService локального Antigravity Language Server по адресу и CSRF-токену.",
                        onClick = { draft = draft.copy(connectionMode = ConnectionMode.CONVERSATION_SERVICE) },
                    )
                }

                // Mode-specific fields
                when (draft.connectionMode) {
                    ConnectionMode.PC_BRIDGE -> {
                        if (DeviceBinding.isBound) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = AgyColors.OrbitalIndigoContainer,
                                border = BorderStroke(1.dp, AgyColors.OrbitalIndigo),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Постоянная привязка к ПК",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = AgyColors.PlasmaCyan,
                                            )
                                            Text(
                                                text = "${DeviceBinding.hostName} ← ${DeviceBinding.deviceName.ifBlank { "Это устройство" }}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = AgyColors.TextPrimary,
                                            )
                                        }
                                        Switch(
                                            checked = draft.permanentDeviceBinding,
                                            onCheckedChange = { enabled ->
                                                draft = if (enabled) {
                                                    DeviceBinding.profile.applyPermanentBinding(
                                                        draft.copy(permanentDeviceBinding = true)
                                                    )
                                                } else {
                                                    draft.copy(permanentDeviceBinding = false)
                                                }
                                            },
                                            colors = SwitchDefaults.colors(checkedThumbColor = AgyColors.PlasmaCyan),
                                        )
                                    }
                                    val routeInfo = buildString {
                                        if (activeRouteLabel.isNotBlank()) {
                                            append("Активный маршрут: $activeRouteLabel • ")
                                        }
                                        append("Автопереключение: Wi-Fi LAN → Tailscale → USB → UDP-поиск")
                                    }
                                    Text(
                                        text = routeInfo,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AgyColors.TextSecondary,
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            val restored = DeviceBinding.profile.resetToBoundProfile(draft)
                                            draft = restored
                                            onRestoreBinding()
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, AgyColors.PlasmaCyan.copy(alpha = 0.5f)),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = "Переподключить к ${DeviceBinding.hostName}",
                                            color = AgyColors.PlasmaCyan,
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = "ПАРАМЕТРЫ ПК-МОСТА",
                            style = MaterialTheme.typography.labelSmall,
                            color = AgyColors.TextMuted,
                        )
                        SettingsInput(
                            label = "URL ПК-моста",
                            value = draft.bridgeUrl,
                            onValueChange = { draft = draft.copy(bridgeUrl = it) },
                            placeholder = "http://192.168.1.50:8787 или http://127.0.0.1:8787",
                        )
                        SettingsInput(
                            label = "Токен авторизации (если задан AGY_BRIDGE_TOKEN)",
                            value = draft.bridgeToken,
                            onValueChange = { draft = draft.copy(bridgeToken = it) },
                            placeholder = "Необязательно для домашней сети",
                            secret = !showSecret,
                            trailingIcon = {
                                IconButton(onClick = { showSecret = !showSecret }) {
                                    Icon(
                                        if (showSecret) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = null,
                                        tint = AgyColors.TextSecondary,
                                    )
                                }
                            },
                        )
                        SettingsInput(
                            label = "Gemini API Key (опционально, передаётся на ПК-мост)",
                            value = draft.geminiApiKey,
                            onValueChange = { draft = draft.copy(geminiApiKey = it) },
                            placeholder = "AIza... (если не задан в env на ПК)",
                            secret = !showSecret,
                        )

                        // USB / LAN quick tip card
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = AgyColors.CardSurface,
                            border = BorderStroke(1.dp, AgyColors.SubtleBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Подключение по USB (без Wi-Fi)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = AgyColors.PlasmaCyan,
                                    )
                                    Text(
                                        text = "adb reverse tcp:8787 tcp:8787  →  http://127.0.0.1:8787",
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AgyColors.TextSecondary,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString("adb reverse tcp:8787 tcp:8787"))
                                    }
                                ) {
                                    Icon(
                                        Icons.Outlined.ContentCopy,
                                        contentDescription = "Копировать команду",
                                        tint = AgyColors.TextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Синхронизировать Antigravity Desktop",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AgyColors.TextPrimary,
                                )
                                Text(
                                    text = "Показывать локальные сессии и артефакты с ПК",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AgyColors.TextMuted,
                                )
                            }
                            Switch(
                                checked = draft.showDesktopSessions,
                                onCheckedChange = { draft = draft.copy(showDesktopSessions = it) },
                                colors = SwitchDefaults.colors(checkedThumbColor = AgyColors.PlasmaCyan),
                            )
                        }
                    }

                    ConnectionMode.DIRECT_GEMINI -> {
                        Text(
                            text = "ПРЯМОЙ GEMINI API",
                            style = MaterialTheme.typography.labelSmall,
                            color = AgyColors.TextMuted,
                        )
                        SettingsInput(
                            label = "Gemini API Key",
                            value = draft.geminiApiKey,
                            onValueChange = { draft = draft.copy(geminiApiKey = it) },
                            placeholder = "AIza... (aistudio.google.com/app/api-keys)",
                            secret = !showSecret,
                            trailingIcon = {
                                IconButton(onClick = { showSecret = !showSecret }) {
                                    Icon(
                                        if (showSecret) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = null,
                                        tint = AgyColors.TextSecondary,
                                    )
                                }
                            },
                        )
                    }

                    ConnectionMode.CONVERSATION_SERVICE -> {
                        Text(
                            text = "ANTIGRAVITY LANGUAGE SERVER (CONNECT RPC)",
                            style = MaterialTheme.typography.labelSmall,
                            color = AgyColors.TextMuted,
                        )
                        SettingsInput(
                            label = "ANTIGRAVITY_LS_ADDRESS (host:port)",
                            value = draft.lsAddress,
                            onValueChange = { draft = draft.copy(lsAddress = it) },
                            placeholder = "127.0.0.1:42100",
                        )
                        SettingsInput(
                            label = "x-antigravity-csrf-token",
                            value = draft.lsCsrfToken,
                            onValueChange = { draft = draft.copy(lsCsrfToken = it) },
                            placeholder = "CSRF токен сервера",
                            secret = !showSecret,
                        )
                    }
                }

                // Live Test Connection Button + Result Banner
                OutlinedButton(
                    onClick = { onTestConnection(draft) },
                    enabled = !isTesting,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AgyColors.OrbitalIndigo),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = AgyColors.PlasmaCyan,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Проверка соединения...", color = AgyColors.TextPrimary)
                    } else {
                        Text("Проверить подключение", color = AgyColors.PlasmaCyan)
                    }
                }

                if (testResult != null) {
                    val (ok, msg) = testResult
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (ok) AgyColors.SignalEmeraldContainer else AgyColors.CrimsonContainer,
                        border = BorderStroke(
                            1.dp,
                            if (ok) AgyColors.SignalEmerald.copy(alpha = 0.5f) else AgyColors.CrimsonAlert.copy(alpha = 0.5f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = if (ok) AgyColors.SignalEmerald else AgyColors.CrimsonAlert,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (ok) AgyColors.SignalEmerald else AgyColors.CrimsonAlert,
                            )
                        }
                    }
                }

                // System Instructions
                Text(
                    text = "СИСТЕМНЫЕ ИНСТРУКЦИИ АГЕНТА",
                    style = MaterialTheme.typography.labelSmall,
                    color = AgyColors.TextMuted,
                )
                OutlinedTextField(
                    value = draft.systemInstructions,
                    onValueChange = { draft = draft.copy(systemInstructions = it) },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = AgyColors.CardSurface,
                        unfocusedContainerColor = AgyColors.CardSurface,
                        focusedBorderColor = AgyColors.OrbitalIndigo,
                        unfocusedBorderColor = AgyColors.SubtleBorder,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun ModeCard(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) AgyColors.OrbitalIndigoContainer else AgyColors.CardSurface,
        border = BorderStroke(
            1.2.dp,
            if (selected) AgyColors.OrbitalIndigo else AgyColors.SubtleBorder,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) AgyColors.PlasmaCyan else AgyColors.TextSecondary,
                modifier = Modifier.size(22.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = AgyColors.TextPrimary,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = AgyColors.TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun SettingsInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    secret: Boolean = false,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = AgyColors.TextSecondary,
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = {
                Text(
                    placeholder,
                    style = MaterialTheme.typography.bodySmall,
                    color = AgyColors.TextMuted,
                )
            },
            singleLine = true,
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            trailingIcon = trailingIcon,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = AgyColors.CardSurface,
                unfocusedContainerColor = AgyColors.CardSurface,
                focusedBorderColor = AgyColors.OrbitalIndigo,
                unfocusedBorderColor = AgyColors.SubtleBorder,
                focusedTextColor = AgyColors.TextPrimary,
                unfocusedTextColor = AgyColors.TextPrimary,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
