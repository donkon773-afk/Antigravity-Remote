package com.bfailab.antigravity.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bfailab.antigravity.R
import com.bfailab.antigravity.model.ModelOption
import com.bfailab.antigravity.model.ThinkingLevel
import com.bfailab.antigravity.ui.theme.AgyColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelPickerSheet(
    models: List<ModelOption>,
    selectedModelId: String,
    thinkingLevel: ThinkingLevel,
    onSelectModel: (String) -> Unit,
    onSelectThinking: (ThinkingLevel) -> Unit,
    onDismiss: () -> Unit,
) {
    var customModel by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = AgyColors.SidebarSurface,
        contentColor = AgyColors.TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.model_picker_title, models.size),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // Thinking Level Segmented Row
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Psychology,
                        contentDescription = null,
                        tint = AgyColors.PlasmaCyan,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.model_picker_thinking_depth),
                        style = MaterialTheme.typography.labelLarge,
                        color = AgyColors.TextSecondary,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ThinkingLevel.entries.forEach { level ->
                        val active = level == thinkingLevel
                        Surface(
                            onClick = { onSelectThinking(level) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) AgyColors.PlasmaCyanContainer else AgyColors.CardSurface,
                            border = BorderStroke(
                                1.dp,
                                if (active) AgyColors.PlasmaCyan else AgyColors.SubtleBorder,
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = stringResource(level.labelRes),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) AgyColors.PlasmaCyan else AgyColors.TextSecondary,
                                modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }

            // Scrollable Models List (handles all 20+ Antigravity models cleanly)
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(models, key = { it.id }) { option ->
                    val selected = option.id == selectedModelId
                    Surface(
                        onClick = { onSelectModel(option.id) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) AgyColors.OrbitalIndigoContainer else AgyColors.CardSurface,
                        border = BorderStroke(
                            1.dp,
                            if (selected) AgyColors.OrbitalIndigo else AgyColors.SubtleBorder,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = option.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = AgyColors.TextPrimary,
                                    )
                                    if (option.badge.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = AgyColors.ElevatedSurface,
                                        ) {
                                            Text(
                                                text = option.badge,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = AgyColors.PlasmaCyan,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "${option.id} • ${option.provider}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AgyColors.TextMuted,
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    tint = AgyColors.PlasmaCyan,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Custom Model ID Input
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = customModel,
                    onValueChange = { customModel = it },
                    placeholder = {
                        Text(
                            stringResource(R.string.model_picker_custom_placeholder),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = AgyColors.CardSurface,
                        unfocusedContainerColor = AgyColors.CardSurface,
                        focusedBorderColor = AgyColors.OrbitalIndigo,
                        unfocusedBorderColor = AgyColors.SubtleBorder,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        if (customModel.isNotBlank()) {
                            onSelectModel(customModel.trim())
                        }
                    },
                    enabled = customModel.isNotBlank(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AgyColors.OrbitalIndigo),
                ) {
                    Text(stringResource(R.string.action_ok))
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}
