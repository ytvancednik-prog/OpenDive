package com.example.model

import java.util.UUID

enum class AgentMode(val label: String) {
    ACT("Act"),
    TEACH("Teach"),
}

enum class OrbState(val label: String) {
    IDLE("Ready"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    ACTING("Acting"),
    TEACHING("Guiding"),
    SAFETY_PAUSE("Safety Pause"),
    ERROR("Attention"),
}

enum class ModelOption(
    val id: String,
    val displayName: String,
    val badge: String,
    val supportsMinimalThinking: Boolean,
) {
    HYDROGEN(
        id = "gemini-4-hydrogen",
        displayName = "Gemini 4 Hydrogen",
        badge = "4-Hydrogen",
        supportsMinimalThinking = false,
    ),
    FLASH_LITE(
        id = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        badge = "3.5-Lite",
        supportsMinimalThinking = true,
    ),
    FLASH_38(
        id = "gemini-3.8-flash",
        displayName = "Gemini 3.8 Flash",
        badge = "3.8-Flash",
        supportsMinimalThinking = false,
    );

    companion object {
        fun fromId(id: String): ModelOption = entries.firstOrNull { it.id == id } ?: HYDROGEN
    }
}

enum class ThinkingOption(val label: String, val shortLabel: String) {
    MINIMAL("Minimal (Fastest)", "Minimal"),
    LOW("Low (Balanced)", "Low"),
    MEDIUM("Medium (Deeper)", "Medium"),
    HIGH("High (Precision)", "High");

    companion object {
        fun fromName(name: String): ThinkingOption = entries.firstOrNull { it.name == name } ?: LOW
    }
}

enum class GestureSpeed(val label: String, val durationMs: Long) {
    DELIBERATE("Deliberate", 520L),
    BALANCED("Balanced", 280L),
    FAST("Fast", 140L);

    companion object {
        fun fromName(name: String): GestureSpeed = entries.firstOrNull { it.name == name } ?: BALANCED
    }
}

enum class VoicePreset(val label: String, val pitch: Float, val rate: Float) {
    AOEDE("Aoede · Warm", 1.04f, 1.00f),
    PUCK("Puck · Bright", 1.12f, 1.08f),
    CHARON("Charon · Calm", 0.90f, 0.95f),
    KORE("Kore · Crisp", 1.00f, 1.05f),
    FENRIR("Fenrir · Deep", 0.84f, 0.96f);

    companion object {
        fun fromName(name: String): VoicePreset = entries.firstOrNull { it.name == name } ?: AOEDE
    }
}

data class OverlayPalette(
    val accentHex: Long = 0xFF22D3EEL,
    val backgroundHex: Long = 0xE60B0F19L,
    val textHex: Long = 0xFFF8FAFCL,
)

data class AppSettings(
    val model: ModelOption = ModelOption.HYDROGEN,
    val thinkingLevel: ThinkingOption = ThinkingOption.LOW,
    val gestureSpeed: GestureSpeed = GestureSpeed.BALANCED,
    val liveFps: Float = 1.0f,
    val idleTimeoutMinutes: Int = 10,
    val voicePreset: VoicePreset = VoicePreset.AOEDE,
    val voiceEnabled: Boolean = true,
    val overlayPalette: OverlayPalette = OverlayPalette(),
    val safetyConfirmHighStakes: Boolean = true,
    val humanTouchPriority: Boolean = true,
    val passwordFieldGuard: Boolean = true,
    val customInstructions: String = "",
) {
    fun effectiveThinkingFor(target: ModelOption): ThinkingOption =
        if (!target.supportsMinimalThinking && thinkingLevel == ThinkingOption.MINIMAL) {
            ThinkingOption.LOW
        } else {
            thinkingLevel
        }
}

data class TimelineEntry(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val detail: String = "",
    val mode: AgentMode = AgentMode.TEACH,
    val timestampLabel: String,
    val isWarning: Boolean = false,
    val isError: Boolean = false,
)

enum class MarkKind {
    PULSE_RING,
    HIGHLIGHT_BOX,
    DIRECTIONAL_ARROW,
    POINTER_BEACON,
    NOTE_CARD,
    ACTION_RIPPLE;

    companion object {
        fun fromApi(raw: String): MarkKind = when (raw.lowercase().trim()) {
            "pulse_ring", "circle", "ring" -> PULSE_RING
            "highlight_box", "box", "rect", "highlight" -> HIGHLIGHT_BOX
            "directional_arrow", "arrow" -> DIRECTIONAL_ARROW
            "pointer_beacon", "beacon", "pointer" -> POINTER_BEACON
            "note_card", "note", "label" -> NOTE_CARD
            "action_ripple", "ripple" -> ACTION_RIPPLE
            else -> PULSE_RING
        }
    }
}

data class OverlayMark(
    val id: String = UUID.randomUUID().toString(),
    val kind: MarkKind,
    val x: Int,
    val y: Int,
    val x2: Int = x,
    val y2: Int = y,
    val width: Int = 180,
    val height: Int = 80,
    val label: String = "",
    val colorHex: Long? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val expiresAtMs: Long = System.currentTimeMillis() + 8_500L,
)

enum class PlannedActionType {
    NONE,
    TAP,
    DOUBLE_TAP,
    LONG_PRESS,
    SWIPE,
    SCROLL_DOWN,
    SCROLL_UP,
    TYPE_TEXT,
    BACK,
    HOME,
    RECENTS,
    WAIT;

    companion object {
        fun fromApi(raw: String): PlannedActionType = when (raw.lowercase().trim()) {
            "tap", "click" -> TAP
            "double_tap", "double_click" -> DOUBLE_TAP
            "long_press" -> LONG_PRESS
            "swipe", "drag" -> SWIPE
            "scroll_down", "scroll" -> SCROLL_DOWN
            "scroll_up" -> SCROLL_UP
            "type_text", "type" -> TYPE_TEXT
            "back" -> BACK
            "home" -> HOME
            "recents" -> RECENTS
            "wait" -> WAIT
            else -> NONE
        }
    }
}

data class PlannedAction(
    val type: PlannedActionType = PlannedActionType.NONE,
    val x: Int = 500,
    val y: Int = 500,
    val x2: Int = 500,
    val y2: Int = 500,
    val text: String = "",
    val targetLabel: String = "",
    val riskHint: String = "low",
)

data class AiDecision(
    val narration: String,
    val stepTitle: String,
    val marks: List<OverlayMark> = emptyList(),
    val action: PlannedAction = PlannedAction(),
    val restyleAccentHex: Long? = null,
    val restyleBackgroundHex: Long? = null,
    val restyleTextHex: Long? = null,
    val clearMarks: Boolean = false,
    val modelUsed: String = "",
    val usedFallback: Boolean = false,
)

data class SafetyRequest(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val reason: String,
    val action: PlannedAction,
    val riskCategory: String,
)

data class PermissionStatus(
    val overlayGranted: Boolean = false,
    val accessibilityEnabled: Boolean = false,
    val micGranted: Boolean = false,
    val notificationGranted: Boolean = false,
    val screenCaptureReady: Boolean = false,
)

sealed interface ConnectionTestState {
    data object Idle : ConnectionTestState
    data object Testing : ConnectionTestState
    data class Success(val modelName: String, val latencyMs: Long) : ConnectionTestState
    data class Failed(val message: String) : ConnectionTestState
}

data class CursorState(
    val visible: Boolean = false,
    val x: Int = 500,
    val y: Int = 420,
    val label: String = "",
    val isClicking: Boolean = false,
)

data class SessionUiState(
    val isRunning: Boolean = false,
    val isDockVisible: Boolean = false,
    val isUsingSandbox: Boolean = true,
    val isMicListening: Boolean = false,
    val isMicMuted: Boolean = false,
    val isTextInputExpanded: Boolean = false,
    val isTimelineExpanded: Boolean = false,
    val mode: AgentMode = AgentMode.TEACH,
    val orbState: OrbState = OrbState.IDLE,
    val micRmsLevel: Float = 0f,
    val liveTranscript: String = "",
    val activeModelBadge: String = ModelOption.HYDROGEN.badge,
    val elapsedSeconds: Long = 0L,
    val statusLine: String = "Ready to watch, guide, or act",
    val lastNarration: String = "",
    val toastMessage: String? = null,
    val timeline: List<TimelineEntry> = emptyList(),
    val overlayMarks: List<OverlayMark> = emptyList(),
    val cursor: CursorState = CursorState(),
    val pendingSafety: SafetyRequest? = null,
    val permissions: PermissionStatus = PermissionStatus(),
    val connectionTest: ConnectionTestState = ConnectionTestState.Idle,
    val errorBanner: String? = null,
    val lastFrameBytes: Int = 0,
    val framesProcessed: Int = 0,
)
