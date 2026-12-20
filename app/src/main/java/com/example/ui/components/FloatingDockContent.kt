package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AgentMode
import com.example.model.SessionUiState
import com.example.model.TimelineEntry
import com.example.ui.theme.AmberAct
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.EmeraldTeach
import com.example.ui.theme.IndigoPulse
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianGlass
import java.util.Locale

@Composable
fun FloatingDockContent(
    state: SessionUiState,
    onSetMode: (AgentMode) -> Unit,
    onToggleMic: () -> Unit,
    onToggleText: () -> Unit,
    onSubmitPrompt: (String) -> Unit,
    onClearMarks: () -> Unit,
    onToggleTimeline: () -> Unit,
    onOpenSettings: () -> Unit,
    onStartStop: () -> Unit,
    onCloseDock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var draftText by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Non-blocking toast pill (429 fallback, touch yield, idle guard)
        AnimatedVisibility(
            visible = !state.toastMessage.isNullOrBlank(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = ObsidianElevated,
                modifier = Modifier.border(1.dp, CyanPulse.copy(alpha = 0.45f), RoundedCornerShape(999.dp)),
            ) {
                Text(
                    text = state.toastMessage.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }

        // Expandable Live Action Timeline Drawer
        AnimatedVisibility(
            visible = state.isTimelineExpanded,
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = ObsidianGlass,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(22.dp)),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "LIVE ACTION TIMELINE",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanPulse,
                        )
                        Text(
                            text = "${state.timeline.size} steps",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    if (state.timeline.isEmpty()) {
                        Text(
                            text = "No actions yet. Speak or type a command to guide or act.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 180.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(state.timeline.take(12), key = { it.id }) { entry ->
                                TimelinePillRow(entry)
                            }
                        }
                    }
                }
            }
        }

        // Expandable Inline Text Composer
        AnimatedVisibility(
            visible = state.isTextInputExpanded || state.liveTranscript.isNotBlank(),
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ObsidianGlass,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp)),
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    if (state.liveTranscript.isNotBlank()) {
                        Text(
                            text = "Listening: \"${state.liveTranscript}\"",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanPulse,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = draftText,
                            onValueChange = { draftText = it },
                            placeholder = {
                                Text(
                                    text = if (state.mode == AgentMode.ACT) "Tell Opendive what to do…" else "Ask what to highlight…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InkSecondary,
                                )
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = InkPrimary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = {
                                if (draftText.isNotBlank()) {
                                    onSubmitPrompt(draftText)
                                    draftText = ""
                                }
                            }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanPulse,
                                unfocusedBorderColor = ObsidianBorder,
                                cursorColor = CyanPulse,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dock_prompt_input"),
                        )
                        IconButton(
                            onClick = {
                                if (draftText.isNotBlank()) {
                                    onSubmitPrompt(draftText)
                                    draftText = ""
                                }
                            },
                            modifier = Modifier
                                .background(
                                    Brush.linearGradient(listOf(CyanPulse, IndigoPulse)),
                                    CircleShape
                                )
                                .testTag("dock_send_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = stringResource(R.string.cd_send_prompt),
                                tint = Color(0xFF060912),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }

        // Main Frosted-Glass Pill Dock
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = ObsidianGlass,
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 18.dp,
                    shape = RoundedCornerShape(24.dp),
                    ambientColor = CyanPulse.copy(alpha = 0.25f),
                    spotColor = IndigoPulse.copy(alpha = 0.30f),
                )
                .border(1.dp, ObsidianBorder, RoundedCornerShape(24.dp)),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Row 1: Orb + Status + Model/Timer Pill + Close
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VoiceOrb(
                        orbState = state.orbState,
                        rmsLevel = state.micRmsLevel,
                        size = 40.dp,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable(onClick = onToggleMic),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.statusLine,
                            style = MaterialTheme.typography.titleMedium,
                            color = InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = state.activeModelBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanPulse,
                            )
                            Text(
                                text = "· ${formatDuration(state.elapsedSeconds)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkSecondary,
                            )
                        }
                    }
                    // Start / Stop Pill Button
                    val startStopColor by animateColorAsState(
                        if (state.isRunning) CrimsonAlert else CyanPulse,
                        label = "start_stop_color"
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = startStopColor,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onStartStop)
                            .testTag("dock_start_stop_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (state.isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = if (state.isRunning) InkPrimary else Color(0xFF060912),
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = if (state.isRunning) "Stop" else "Start",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (state.isRunning) InkPrimary else Color(0xFF060912),
                            )
                        }
                    }
                    IconButton(
                        onClick = onCloseDock,
                        modifier = Modifier.testTag("dock_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_close_dock),
                            tint = InkSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                // Row 2: Segmented Mode Pill + Compact Action Icons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    ModeSegmentedPill(
                        selected = state.mode,
                        onSelect = onSetMode,
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        IconButton(
                            onClick = onToggleMic,
                            modifier = Modifier.testTag("dock_mic_button"),
                        ) {
                            Icon(
                                imageVector = if (state.isMicListening) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                                contentDescription = stringResource(R.string.cd_mic_toggle),
                                tint = if (state.isMicListening) CyanPulse else InkSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = onToggleText,
                            modifier = Modifier.testTag("dock_keyboard_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Keyboard,
                                contentDescription = "Toggle text input",
                                tint = if (state.isTextInputExpanded) CyanPulse else InkSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = onClearMarks,
                            modifier = Modifier.testTag("dock_clear_marks_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LayersClear,
                                contentDescription = stringResource(R.string.cd_clear_marks),
                                tint = if (state.overlayMarks.isNotEmpty()) EmeraldTeach else InkSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = onToggleTimeline,
                            modifier = Modifier.testTag("dock_timeline_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = "Toggle action timeline",
                                tint = if (state.isTimelineExpanded) CyanPulse else InkSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("dock_settings_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = stringResource(R.string.cd_settings),
                                tint = InkSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ModeSegmentedPill(
    selected: AgentMode,
    onSelect: (AgentMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .background(ObsidianElevated, RoundedCornerShape(14.dp))
            .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AgentMode.entries.forEach { mode ->
            val active = mode == selected
            val accent = if (mode == AgentMode.ACT) AmberAct else EmeraldTeach
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (active) accent.copy(alpha = 0.22f) else Color.Transparent)
                    .clickable { onSelect(mode) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("mode_pill_${mode.name.lowercase()}"),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = if (mode == AgentMode.ACT) Icons.Rounded.TouchApp else Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = if (active) accent else InkSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) accent else InkSecondary,
                    )
                }
            }
        }
    }
}

@Composable
fun TimelinePillRow(entry: TimelineEntry, modifier: Modifier = Modifier) {
    val dotColor = when {
        entry.isError -> CrimsonAlert
        entry.isWarning -> AmberAct
        entry.mode == AgentMode.ACT -> AmberAct
        else -> EmeraldTeach
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(ObsidianElevated.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
            .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .padding(top = 5.dp)
                .size(8.dp)
                .background(dotColor, CircleShape)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.bodyMedium,
                color = InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.detail.isNotBlank()) {
                Text(
                    text = entry.detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            text = entry.timestampLabel,
            style = MaterialTheme.typography.labelSmall,
            color = InkSecondary,
        )
    }
}

fun formatDuration(seconds: Long): String {
    val m = seconds / 60L
    val s = seconds % 60L
    return String.format(Locale.getDefault(), "%02d:%02d", m, s)
}
