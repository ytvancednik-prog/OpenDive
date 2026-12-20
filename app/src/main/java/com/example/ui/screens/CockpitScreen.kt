package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AgentMode
import com.example.model.AppSettings
import com.example.model.SessionUiState
import com.example.ui.components.AnnotationOverlayCanvas
import com.example.ui.components.FloatingDockContent
import com.example.ui.components.SafetyReviewCard
import com.example.ui.components.VoiceOrb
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
import com.example.ui.theme.ObsidianSolid
import com.example.ui.theme.VoidBlack

private enum class DisclosureKind { OVERLAY, ACCESSIBILITY, CAPTURE }

private val QUICK_PROMPTS = listOf(
    "Highlight Export Report" to AgentMode.TEACH,
    "Switch overlay to emerald" to AgentMode.TEACH,
    "Tap Billing Settings" to AgentMode.ACT,
    "Tap Delete Draft" to AgentMode.ACT,
)

@Composable
fun CockpitScreen(
    state: SessionUiState,
    settings: AppSettings,
    onSetMode: (AgentMode) -> Unit,
    onToggleMic: () -> Unit,
    onToggleText: () -> Unit,
    onSubmitPrompt: (String) -> Unit,
    onClearMarks: () -> Unit,
    onToggleTimeline: () -> Unit,
    onOpenSettings: () -> Unit,
    onStartStopSession: () -> Unit,
    onLaunchFloatingDock: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestAccessibilityPermission: () -> Unit,
    onRequestScreenCapture: () -> Unit,
    onTriggerSandboxDemo: (String) -> Unit,
    onToggleCursor: () -> Unit,
    onAllowSafety: () -> Unit,
    onCancelSafety: () -> Unit,
    onDismissError: () -> Unit,
) {
    var pendingDisclosure by remember { mutableStateOf<DisclosureKind?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack)
    ) {
        // Main scrollable cockpit content
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            val isWide = maxWidth >= 720.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 178.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = if (isWide) 960.dp else 600.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    HeroHeaderCard(
                        state = state,
                        settings = settings,
                        onLaunchFloatingDock = onLaunchFloatingDock,
                        onOpenSettings = onOpenSettings,
                        onToggleMic = onToggleMic,
                    )

                    if (!state.errorBanner.isNullOrBlank()) {
                        ErrorBannerCard(
                            message = state.errorBanner,
                            onDismiss = onDismissError,
                        )
                    }

                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                PermissionsSection(
                                    state = state,
                                    onTapOverlay = { pendingDisclosure = DisclosureKind.OVERLAY },
                                    onTapCapture = { pendingDisclosure = DisclosureKind.CAPTURE },
                                    onTapAccessibility = { pendingDisclosure = DisclosureKind.ACCESSIBILITY },
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1.1f),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                InteractiveSandboxCard(
                                    state = state,
                                    settings = settings,
                                    onTriggerDemo = onTriggerSandboxDemo,
                                    onQuickPrompt = { prompt, mode ->
                                        onSetMode(mode)
                                        onSubmitPrompt(prompt)
                                    },
                                )
                            }
                        }
                    } else {
                        PermissionsSection(
                            state = state,
                            onTapOverlay = { pendingDisclosure = DisclosureKind.OVERLAY },
                            onTapCapture = { pendingDisclosure = DisclosureKind.CAPTURE },
                            onTapAccessibility = { pendingDisclosure = DisclosureKind.ACCESSIBILITY },
                        )

                        InteractiveSandboxCard(
                            state = state,
                            settings = settings,
                            onTriggerDemo = onTriggerSandboxDemo,
                            onQuickPrompt = { prompt, mode ->
                                onSetMode(mode)
                                onSubmitPrompt(prompt)
                            },
                        )
                    }

                    // Privacy & Quota Guard Footer
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = ObsidianSolid,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(18.dp)),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = EmeraldTeach,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "RAM-only screen stream (${settings.liveFps} FPS, 1024px JPEG) · Idle guard ${settings.idleTimeoutMinutes}m · Zero screenshots or audio saved to disk.",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkSecondary,
                            )
                        }
                    }
                }
            }
        }

        // Bottom Floating Obsidian Glass Pill Dock (in-app mirror)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            FloatingDockContent(
                state = state,
                onSetMode = onSetMode,
                onToggleMic = onToggleMic,
                onToggleText = onToggleText,
                onSubmitPrompt = onSubmitPrompt,
                onClearMarks = onClearMarks,
                onToggleTimeline = onToggleTimeline,
                onOpenSettings = onOpenSettings,
                onStartStop = onStartStopSession,
                onCloseDock = onStartStopSession,
                onToggleCursor = onToggleCursor,
            )
        }

        // High-Stakes Safety Review Modal Overlay
        val pendingSafety = state.pendingSafety
        if (pendingSafety != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.68f))
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                SafetyReviewCard(
                    request = pendingSafety,
                    onAllowOnce = onAllowSafety,
                    onCancel = onCancelSafety,
                )
            }
        }
    }

    // Play-Policy-Compliant Prominent Disclosure Dialogs
    pendingDisclosure?.let { kind ->
        val (title, body, cta, action) = when (kind) {
            DisclosureKind.OVERLAY -> Quad(
                "Display Over Other Apps",
                "Opendive uses the overlay window permission to float the draggable glass pill dock and draw click-through Teach guidance marks (rings, arrows, notes) on top of other apps. You can hide or stop it at any time.",
                "Open Overlay Settings",
                onRequestOverlayPermission,
            )
            DisclosureKind.CAPTURE -> Quad(
                "Live Screen Watching (MediaProjection)",
                "Opendive inspects your screen frame-by-frame strictly in memory (up to 1.5 FPS, resized to 1024px) to guide or assist your requests. No screenshots or video are ever recorded or saved to disk.",
                "Start Screen Share",
                onRequestScreenCapture,
            )
            DisclosureKind.ACCESSIBILITY -> Quad(
                "Accessibility Control Disclosure",
                "Opendive uses Android's AccessibilityService strictly when you turn on Act Mode to perform requested taps, swipes, scrolling, and text entry — and to detect physical user touches so the agent immediately yields control to you.",
                "Open Accessibility Settings",
                onRequestAccessibilityPermission,
            )
        }
        AlertDialog(
            onDismissRequest = { pendingDisclosure = null },
            containerColor = ObsidianElevated,
            titleContentColor = InkPrimary,
            textContentColor = InkSecondary,
            title = { Text(title, style = MaterialTheme.typography.titleLarge) },
            text = { Text(body, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDisclosure = null
                        action()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPulse, contentColor = VoidBlack),
                ) {
                    Text(cta)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDisclosure = null }) {
                    Text("Not Now", color = InkSecondary)
                }
            },
        )
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun HeroHeaderCard(
    state: SessionUiState,
    settings: AppSettings,
    onLaunchFloatingDock: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleMic: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = ObsidianSolid,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ObsidianBorder, RoundedCornerShape(28.dp)),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.skydive_hero_bg_1797737434947),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.72f,
                modifier = Modifier.matchParentSize(),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                ObsidianSolid.copy(alpha = 0.35f),
                                ObsidianSolid.copy(alpha = 0.88f),
                            )
                        )
                    )
            )
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(
                                    if (state.isRunning) EmeraldTeach else CyanPulse,
                                    CircleShape
                                )
                        )
                        Text(
                            text = if (state.isRunning) "SESSION LIVE" else "READY · ${settings.model.badge.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.isRunning) EmeraldTeach else CyanPulse,
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("hero_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings",
                            tint = InkPrimary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    VoiceOrb(
                        orbState = state.orbState,
                        rmsLevel = state.micRmsLevel,
                        size = 76.dp,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable(onClick = onToggleMic),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Opendive",
                            style = MaterialTheme.typography.displayLarge,
                            color = InkPrimary,
                        )
                        Text(
                            text = "Watch, teach on-screen, or act across any app with built-in Gemini AI.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onLaunchFloatingDock,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("launch_floating_dock_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanPulse,
                            contentColor = VoidBlack,
                        ),
                    ) {
                        Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = if (state.isDockVisible) "Dock Active" else "Launch Dock",
                            maxLines = 1,
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("hero_tune_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = InkPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Tune", color = InkPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionsSection(
    state: SessionUiState,
    onTapOverlay: () -> Unit,
    onTapCapture: () -> Unit,
    onTapAccessibility: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "SYSTEM READINESS",
            style = MaterialTheme.typography.labelSmall,
            color = InkSecondary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        PermissionReadinessCard(
            icon = Icons.Rounded.Layers,
            title = "Draw Over Apps",
            subtitle = "Floating frosted-glass dock & click-through Teach canvas",
            granted = state.permissions.overlayGranted,
            onClick = onTapOverlay,
            tag = "perm_overlay_card",
        )
        PermissionReadinessCard(
            icon = Icons.Rounded.ScreenShare,
            title = "Screen Capture",
            subtitle = "Live RAM-only MediaProjection vision stream",
            granted = state.permissions.screenCaptureReady,
            onClick = onTapCapture,
            tag = "perm_capture_card",
        )
        PermissionReadinessCard(
            icon = Icons.Rounded.AccessibilityNew,
            title = "Accessibility Control",
            subtitle = "Act gestures & physical touch yield safety",
            granted = state.permissions.accessibilityEnabled,
            onClick = onTapAccessibility,
            tag = "perm_accessibility_card",
        )
    }
}

@Composable
private fun PermissionReadinessCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit,
    tag: String,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ObsidianElevated,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (granted) EmeraldTeach.copy(alpha = 0.55f) else ObsidianBorder,
                shape = RoundedCornerShape(20.dp),
            )
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        (if (granted) EmeraldTeach else IndigoPulse).copy(alpha = 0.16f),
                        RoundedCornerShape(12.dp)
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (granted) EmeraldTeach else CyanPulse,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = InkSecondary)
            }
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.OpenInNew,
                contentDescription = if (granted) "Enabled" else "Configure",
                tint = if (granted) EmeraldTeach else InkSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun InteractiveSandboxCard(
    state: SessionUiState,
    settings: AppSettings,
    onTriggerDemo: (String) -> Unit,
    onQuickPrompt: (String, AgentMode) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "INTERACTIVE PREVIEW SANDBOX",
                style = MaterialTheme.typography.labelSmall,
                color = InkSecondary,
            )
            Text(
                text = if (state.isUsingSandbox) "Active" else "Live Screen Mode",
                style = MaterialTheme.typography.labelSmall,
                color = if (state.isUsingSandbox) CyanPulse else EmeraldTeach,
            )
        }

        // Sample app canvas with live AnnotationOverlayCanvas floating on top
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = ObsidianSolid,
            modifier = Modifier
                .fillMaxWidth()
                .height(276.dp)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(24.dp)),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Mock Search Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianElevated, RoundedCornerShape(12.dp))
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = InkSecondary, modifier = Modifier.size(16.dp))
                        Text("Search workspace…", style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                    }

                    // Mock Export Report Card
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(IndigoPulse.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                            .border(1.dp, IndigoPulse.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, tint = CyanPulse, modifier = Modifier.size(22.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Export Report", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                            Text("Q4 Analytics · PDF / CSV", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                        }
                    }

                    // Mock Billing + Delete row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ObsidianElevated,
                            modifier = Modifier
                                .weight(1f)
                                .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp)),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Billing Settings", style = MaterialTheme.typography.titleMedium, color = InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Manage plan", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = CrimsonAlert.copy(alpha = 0.12f),
                            modifier = Modifier
                                .weight(1f)
                                .border(1.dp, CrimsonAlert.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(18.dp))
                                Text("Delete Draft", style = MaterialTheme.typography.labelLarge, color = CrimsonAlert, maxLines = 1)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onTriggerDemo("cursor") },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("sandbox_cursor_demo_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Cursor", color = CyanPulse, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onTriggerDemo("teach") },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("sandbox_teach_demo_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = EmeraldTeach, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Teach", color = EmeraldTeach, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onTriggerDemo("safety") },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("sandbox_safety_demo_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Safety", color = CrimsonAlert, maxLines = 1)
                        }
                    }
                }

                // Live shared AnnotationOverlayCanvas with animated AI Mouse Cursor Arrow
                AnnotationOverlayCanvas(
                    marks = state.overlayMarks,
                    palette = settings.overlayPalette,
                    cursor = state.cursor,
                )
            }
        }

        // Quick Gemini Prompt Chips
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(QUICK_PROMPTS) { (prompt, mode) ->
                val accent = if (mode == AgentMode.ACT) AmberAct else EmeraldTeach
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = ObsidianGlass,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onQuickPrompt(prompt, mode) },
                ) {
                    Text(
                        text = "${mode.label}: $prompt",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ErrorBannerCard(message: String, onDismiss: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CrimsonAlert.copy(alpha = 0.14f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CrimsonAlert.copy(alpha = 0.55f), RoundedCornerShape(16.dp)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = InkPrimary,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDismiss) {
                Text("Dismiss", color = CrimsonAlert)
            }
        }
    }
}
