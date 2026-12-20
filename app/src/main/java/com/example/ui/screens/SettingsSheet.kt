package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppSettings
import com.example.model.ConnectionTestState
import com.example.model.GestureSpeed
import com.example.model.ModelOption
import com.example.model.ThinkingOption
import com.example.model.VoicePreset
import com.example.ui.theme.AmberAct
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.EmeraldTeach
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSolid
import java.util.Locale

private val ACCENT_SWATCHES = listOf(0xFF22D3EEL, 0xFF6366F1L, 0xFF10B981L, 0xFFF59E0BL, 0xFFF43F5EL)
private val BG_SWATCHES = listOf(0xE60B0F19L, 0xE6111827L, 0xE60F172AL, 0xE61C1917L, 0xE6F8FAFCL)
private val TEXT_SWATCHES = listOf(0xFFF8FAFCL, 0xFFE2E8F0L, 0xFF22D3EEL, 0xFFFDE68AL, 0xFF0B0F19L)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: AppSettings,
    connectionTest: ConnectionTestState,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onTestConnection: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Models", "Controls", "Voice & Theme", "Safety")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSolid,
        contentColor = InkPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "Opendive Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        color = InkPrimary,
                    )
                    Text(
                        text = "Built-in Gemini · Zero API key required",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanPulse,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("settings_close_button"),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close settings", tint = InkSecondary)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = ObsidianSolid,
                contentColor = CyanPulse,
                indicator = { tabPositions ->
                    SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = CyanPulse,
                    )
                },
            ) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        selectedContentColor = CyanPulse,
                        unselectedContentColor = InkSecondary,
                        modifier = Modifier.testTag("settings_tab_$idx"),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (selectedTab) {
                    0 -> ModelsQuotaTab(settings, connectionTest, onUpdate, onTestConnection)
                    1 -> ControlsSpeedTab(settings, onUpdate)
                    2 -> VoiceThemeTab(settings, onUpdate)
                    3 -> SafetyRulesTab(settings, onUpdate)
                }
            }
        }
    }
}

@Composable
private fun ModelsQuotaTab(
    settings: AppSettings,
    connectionTest: ConnectionTestState,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onTestConnection: () -> Unit,
) {
    SettingsCard(title = "Firebase AI Logic Status", icon = Icons.Rounded.VerifiedUser) {
        Text(
            text = "Connected through Firebase App Check attestation. No manual API key, credit card, or third-party billing required.",
            style = MaterialTheme.typography.bodyMedium,
            color = InkSecondary,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = onTestConnection,
                enabled = connectionTest !is ConnectionTestState.Testing,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CyanPulse, contentColor = Color(0xFF060912)),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("settings_test_connection_button"),
            ) {
                if (connectionTest is ConnectionTestState.Testing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFF060912),
                    )
                } else {
                    Text("Test Connection")
                }
            }

            when (connectionTest) {
                is ConnectionTestState.Success -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldTeach, modifier = Modifier.size(18.dp))
                    Text(
                        text = "${connectionTest.latencyMs}ms OK",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldTeach,
                    )
                }

                is ConnectionTestState.Failed -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(18.dp))
                    Text(
                        text = connectionTest.message,
                        style = MaterialTheme.typography.labelSmall,
                        color = CrimsonAlert,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                else -> Spacer(modifier = Modifier.weight(1f))
            }
        }
    }

    SettingsCard(title = "Primary Gemini Model") {
        ModelOption.entries.forEach { option ->
            val selected = option == settings.model
            SelectableOptionRow(
                title = option.displayName,
                subtitle = when (option) {
                    ModelOption.HYDROGEN -> "Primary precision vision & automation (auto-failover to Flash-Lite)"
                    ModelOption.FLASH_LITE -> "Ultra-fast low-latency quota backup (supports Minimal thinking)"
                    ModelOption.FLASH_38 -> "Fast multimodal alternative with balanced accuracy"
                },
                selected = selected,
                onClick = { onUpdate { it.copy(model = option) } },
                tag = "model_option_${option.name.lowercase()}",
            )
        }
    }

    SettingsCard(title = "Reasoning Depth (Thinking Level)") {
        val availableLevels = ThinkingOption.entries.filter {
            settings.model.supportsMinimalThinking || it != ThinkingOption.MINIMAL
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            availableLevels.forEach { level ->
                val selected = settings.effectiveThinkingFor(settings.model) == level
                ChipPill(
                    label = level.shortLabel,
                    selected = selected,
                    onClick = { onUpdate { it.copy(thinkingLevel = level) } },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (!settings.model.supportsMinimalThinking) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Note: ${settings.model.displayName} uses Low or higher; Minimal is enabled automatically on Flash-Lite.",
                style = MaterialTheme.typography.labelSmall,
                color = InkSecondary,
            )
        }
    }
}

@Composable
private fun ControlsSpeedTab(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
) {
    SettingsCard(title = "Act Gesture Speed", icon = Icons.Rounded.Speed) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GestureSpeed.entries.forEach { speed ->
                ChipPill(
                    label = speed.label,
                    selected = settings.gestureSpeed == speed,
                    onClick = { onUpdate { it.copy(gestureSpeed = speed) } },
                    accent = AmberAct,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    SettingsCard(title = "Adaptive Live Frame Rate") {
        Text(
            text = String.format(Locale.getDefault(), "%.1f FPS · resized to 1024px JPEG (RAM only)", settings.liveFps),
            style = MaterialTheme.typography.labelSmall,
            color = CyanPulse,
        )
        Slider(
            value = settings.liveFps,
            onValueChange = { fps -> onUpdate { it.copy(liveFps = (fps * 10).toInt() / 10f) } },
            valueRange = 0.5f..1.5f,
            steps = 9,
            colors = SliderDefaults.colors(thumbColor = CyanPulse, activeTrackColor = CyanPulse),
        )
    }

    SettingsCard(title = "Idle Quota Guard") {
        Text(
            text = "Auto-stop after ${settings.idleTimeoutMinutes} min of inactivity",
            style = MaterialTheme.typography.labelSmall,
            color = EmeraldTeach,
        )
        Slider(
            value = settings.idleTimeoutMinutes.toFloat(),
            onValueChange = { mins -> onUpdate { it.copy(idleTimeoutMinutes = mins.toInt()) } },
            valueRange = 2f..30f,
            colors = SliderDefaults.colors(thumbColor = EmeraldTeach, activeTrackColor = EmeraldTeach),
        )
    }
}

@Composable
private fun VoiceThemeTab(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
) {
    SettingsCard(title = "Voice Output & Barge-In") {
        ToggleRow(
            label = "Speak guidance aloud",
            checked = settings.voiceEnabled,
            onToggle = { enabled -> onUpdate { it.copy(voiceEnabled = enabled) } },
        )
        Spacer(modifier = Modifier.height(8.dp))
        VoicePreset.entries.forEach { preset ->
            SelectableOptionRow(
                title = preset.label,
                subtitle = "Pitch ${preset.pitch} · Rate ${preset.rate}",
                selected = settings.voicePreset == preset,
                onClick = { onUpdate { it.copy(voicePreset = preset) } },
            )
        }
    }

    SettingsCard(title = "Teach Overlay Palette") {
        SwatchRow(
            label = "Accent",
            colors = ACCENT_SWATCHES,
            selected = settings.overlayPalette.accentHex,
            onPick = { hex -> onUpdate { it.copy(overlayPalette = it.overlayPalette.copy(accentHex = hex)) } },
        )
        Spacer(modifier = Modifier.height(10.dp))
        SwatchRow(
            label = "Card Background",
            colors = BG_SWATCHES,
            selected = settings.overlayPalette.backgroundHex,
            onPick = { hex -> onUpdate { it.copy(overlayPalette = it.overlayPalette.copy(backgroundHex = hex)) } },
        )
        Spacer(modifier = Modifier.height(10.dp))
        SwatchRow(
            label = "Note Text",
            colors = TEXT_SWATCHES,
            selected = settings.overlayPalette.textHex,
            onPick = { hex -> onUpdate { it.copy(overlayPalette = it.overlayPalette.copy(textHex = hex)) } },
        )
    }
}

@Composable
private fun SafetyRulesTab(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
) {
    SettingsCard(title = "Human-First Guardrails") {
        ToggleRow(
            label = "Confirm high-stakes actions (Send, Delete, Pay)",
            checked = settings.safetyConfirmHighStakes,
            onToggle = { v -> onUpdate { it.copy(safetyConfirmHighStakes = v) } },
        )
        ToggleRow(
            label = "Pause immediately on human touch",
            checked = settings.humanTouchPriority,
            onToggle = { v -> onUpdate { it.copy(humanTouchPriority = v) } },
        )
        ToggleRow(
            label = "Guard password & credential entry",
            checked = settings.passwordFieldGuard,
            onToggle = { v -> onUpdate { it.copy(passwordFieldGuard = v) } },
        )
    }

    SettingsCard(title = "Custom Standing Instructions") {
        var rulesDraft by remember(settings.customInstructions) { mutableStateOf(settings.customInstructions) }
        OutlinedTextField(
            value = rulesDraft,
            onValueChange = {
                rulesDraft = it
                onUpdate { prev -> prev.copy(customInstructions = it) }
            },
            placeholder = {
                Text(
                    "Example: Always prefer Teach mode in banking apps. Speak concisely.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSecondary,
                )
            },
            minLines = 3,
            maxLines = 6,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CyanPulse,
                unfocusedBorderColor = ObsidianBorder,
                cursorColor = CyanPulse,
                focusedTextColor = InkPrimary,
                unfocusedTextColor = InkPrimary,
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_custom_rules_input"),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Saved privately on this device. Screenshots and audio are never written to disk.",
            style = MaterialTheme.typography.labelSmall,
            color = InkSecondary,
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ObsidianElevated,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp)),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = CyanPulse, modifier = Modifier.size(18.dp))
                }
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
            }
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SelectableOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) CyanPulse.copy(alpha = 0.14f) else Color.Transparent)
            .border(1.dp, if (selected) CyanPulse.copy(alpha = 0.6f) else ObsidianBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .let { if (tag != null) it.testTag(tag) else it },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, color = InkPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = InkSecondary)
        }
        if (selected) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = CyanPulse, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun ChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = CyanPulse,
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent.copy(alpha = 0.22f) else ObsidianSolid)
            .border(1.dp, if (selected) accent else ObsidianBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) accent else InkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = InkPrimary,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        Switch(
            checked = checked,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF060912),
                checkedTrackColor = CyanPulse,
            ),
        )
    }
}

@Composable
private fun SwatchRow(
    label: String,
    colors: List<Long>,
    selected: Long,
    onPick: (Long) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = InkSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            colors.forEach { hex ->
                val isSelected = hex == selected
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) Color.White else ObsidianBorder,
                            shape = CircleShape,
                        )
                        .clickable { onPick(hex) }
                )
            }
        }
    }
}
