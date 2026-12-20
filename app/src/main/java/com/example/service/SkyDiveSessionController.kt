package com.example.service

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.ai.SkyDiveAiClient
import com.example.core.SafetyGuard
import com.example.data.SettingsRepository
import com.example.ensureFirebaseInitialized
import com.example.model.AgentMode
import com.example.model.AppSettings
import com.example.model.ConnectionTestState
import com.example.model.CursorState
import com.example.model.MarkKind
import com.example.model.OrbState
import com.example.model.OverlayMark
import com.example.model.PermissionStatus
import com.example.model.PlannedAction
import com.example.model.PlannedActionType
import com.example.model.SessionUiState
import com.example.model.TimelineEntry
import com.example.voice.VoiceIoManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "SkyDiveSession"
private const val MAX_TIMELINE_ITEMS = 40

class SkyDiveSessionController private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val settingsRepo = SettingsRepository(appContext)
    private val aiClient = SkyDiveAiClient(appContext)
    val captureManager = ScreenCaptureManager(appContext)

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = AppSettings(),
    )

    private val _state = MutableStateFlow(SessionUiState())
    val state: StateFlow<SessionUiState> = _state.asStateFlow()

    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    private var timerJob: Job? = null
    private var markPrunerJob: Job? = null
    private var activePromptJob: Job? = null
    private var toastDismissJob: Job? = null
    private var lastActivityAtMs: Long = System.currentTimeMillis()
    private var lastEscapePressAtMs: Long = 0L

    private var systemVoiceFallbackHandler: (() -> Unit)? = null

    private val voiceIo = VoiceIoManager(
        context = appContext,
        onRmsChanged = { rms ->
            _state.update { it.copy(micRmsLevel = rms) }
        },
        onPartialTranscript = { partial ->
            _state.update { it.copy(liveTranscript = partial) }
        },
        onFinalTranscript = { final ->
            _state.update { it.copy(liveTranscript = "", isMicListening = false) }
            if (final.isNotBlank()) {
                submitPrompt(final)
            }
        },
        onListeningStateChanged = { listening ->
            _state.update { curr ->
                val nextOrb = when {
                    listening -> OrbState.LISTENING
                    curr.pendingSafety != null -> OrbState.SAFETY_PAUSE
                    curr.isRunning -> if (curr.mode == AgentMode.ACT) OrbState.ACTING else OrbState.TEACHING
                    else -> OrbState.IDLE
                }
                curr.copy(isMicListening = listening, orbState = nextOrb)
            }
        },
        onError = { msg ->
            showToast(msg)
        },
        onRequestSystemVoiceDialog = {
            val handler = systemVoiceFallbackHandler
            if (handler != null) {
                handler()
            } else {
                showToast("Voice service busy — type your command below")
                _state.update { it.copy(isTextInputExpanded = true) }
            }
        }
    )

    fun attachActivity(activity: android.app.Activity?) {
        voiceIo.attachActivity(activity)
    }

    fun setSystemVoiceFallbackHandler(handler: (() -> Unit)?) {
        systemVoiceFallbackHandler = handler
    }

    fun handleSystemVoiceResult(transcript: String) {
        val clean = transcript.trim()
        if (clean.isNotEmpty()) {
            _state.update { it.copy(liveTranscript = "", isMicListening = false) }
            submitPrompt(clean)
        }
    }

    init {
        ensureFirebaseInitialized(appContext)
        SkyDiveAccessibilityService.onHumanInteraction = {
            if (_state.value.isRunning && settings.value.humanTouchPriority) {
                scope.launch {
                    pauseForHumanTouch()
                }
            }
        }
        scope.launch {
            settings.collect { s ->
                voiceIo.applyPreset(s.voicePreset)
                _state.update { it.copy(activeModelBadge = s.model.badge) }
            }
        }
        refreshPermissions()
    }

    fun refreshPermissions() {
        val overlayGranted = Settings.canDrawOverlays(appContext)
        val accessibilityEnabled = isAccessibilityServiceEnabled(appContext)
        val micGranted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val captureReady = captureManager.isActive
        _state.update {
            it.copy(
                permissions = PermissionStatus(
                    overlayGranted = overlayGranted,
                    accessibilityEnabled = accessibilityEnabled,
                    micGranted = micGranted,
                    notificationGranted = notifGranted,
                    screenCaptureReady = captureReady,
                ),
                isUsingSandbox = !captureReady,
            )
        }
    }

    fun startSession(sandboxMode: Boolean = !captureManager.isActive) {
        lastActivityAtMs = System.currentTimeMillis()
        _state.update {
            it.copy(
                isRunning = true,
                isUsingSandbox = sandboxMode,
                elapsedSeconds = 0L,
                errorBanner = null,
                orbState = if (it.mode == AgentMode.ACT) OrbState.ACTING else OrbState.TEACHING,
                statusLine = if (sandboxMode) {
                    "Sandbox live · ${it.mode.label} mode ready"
                } else {
                    "Watching screen · ${it.mode.label} mode active"
                },
            )
        }
        addTimeline("Session started (${_state.value.mode.label})", if (sandboxMode) "In-app sandbox" else "Live MediaProjection")
        startTimerLoop()
        startMarkPruner()
    }

    fun stopSession(reason: String = "Session stopped") {
        activePromptJob?.cancel()
        activePromptJob = null
        voiceIo.stopListening()
        voiceIo.stopSpeaking()
        timerJob?.cancel()
        timerJob = null
        _state.update {
            it.copy(
                isRunning = false,
                isMicListening = false,
                pendingSafety = null,
                micRmsLevel = 0f,
                orbState = OrbState.IDLE,
                statusLine = reason,
            )
        }
        addTimeline(reason)
    }

    fun emergencyStop(source: String = "Emergency Stop") {
        stopSession(source)
        clearMarks()
        showToast("$source — control returned to you")
        _state.update { it.copy(orbState = OrbState.IDLE) }
    }

    fun handleHardwareEscapeKey(): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastEscapePressAtMs <= 1_000L) {
            lastEscapePressAtMs = 0L
            emergencyStop("Esc×2 Stop")
            return true
        }
        lastEscapePressAtMs = now
        return false
    }

    private fun pauseForHumanTouch() {
        activePromptJob?.cancel()
        voiceIo.stopSpeaking()
        _state.update {
            it.copy(
                isRunning = false,
                orbState = OrbState.IDLE,
                statusLine = "Paused · Human touch priority",
            )
        }
        addTimeline("Yielded to user touch", "Agent paused for safety", isWarning = true)
        showToast("Physical touch detected — Opendive paused")
    }

    fun setMode(mode: AgentMode) {
        _state.update { curr ->
            curr.copy(
                mode = mode,
                orbState = when {
                    curr.pendingSafety != null -> OrbState.SAFETY_PAUSE
                    curr.isMicListening -> OrbState.LISTENING
                    curr.isRunning -> if (mode == AgentMode.ACT) OrbState.ACTING else OrbState.TEACHING
                    else -> OrbState.IDLE
                },
                statusLine = if (curr.isRunning) "${mode.label} mode active" else "Ready · ${mode.label} mode",
            )
        }
    }

    fun toggleTimeline() {
        _state.update { it.copy(isTimelineExpanded = !it.isTimelineExpanded) }
    }

    fun toggleTextInput() {
        _state.update {
            val next = !it.isTextInputExpanded
            if (next) {
                voiceIo.stopListening()
                voiceIo.stopSpeaking()
            }
            it.copy(isTextInputExpanded = next)
        }
    }

    fun setDockVisible(visible: Boolean) {
        _state.update { it.copy(isDockVisible = visible) }
    }

    fun toggleMic() {
        val curr = _state.value
        if (curr.isMicListening) {
            voiceIo.stopListening()
            _state.update { it.copy(isMicMuted = true) }
        } else {
            val micGranted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (!micGranted) {
                showToast("Grant Microphone permission to speak, or type a command")
                _state.update { it.copy(isTextInputExpanded = true) }
                return
            }
            lastActivityAtMs = System.currentTimeMillis()
            _state.update { it.copy(isMicMuted = false, liveTranscript = "") }
            voiceIo.startListening()
        }
    }

    fun toggleCursor() {
        val curr = _state.value.cursor
        if (curr.visible) {
            _state.update { it.copy(cursor = curr.copy(visible = false, isClicking = false)) }
            showToast("AI mouse arrow hidden")
        } else {
            triggerSandboxDemo("cursor")
        }
    }

    fun clearMarks() {
        _state.update { it.copy(overlayMarks = emptyList(), cursor = it.cursor.copy(visible = false, isClicking = false)) }
        addTimeline("Cleared on-screen marks")
    }

    fun submitPrompt(prompt: String, sandboxBitmap: Bitmap? = null) {
        val clean = prompt.trim()
        if (clean.isEmpty()) return

        lastActivityAtMs = System.currentTimeMillis()
        voiceIo.stopSpeaking()
        if (!_state.value.isRunning) {
            startSession(sandboxMode = !captureManager.isActive)
        }

        val currentSettings = settings.value
        val mode = _state.value.mode
        val liveFrame = captureManager.getLatestFrame()
        val frameToUse = liveFrame?.bitmap ?: sandboxBitmap
        val contextNote = if (liveFrame == null) {
            "In-app interactive Android sandbox dashboard showing Export Report button, Billing Settings row, Delete Draft button, Search Bar, and Share Sheet icon."
        } else {
            "Live Android device screen (${liveFrame.screenWidthPx}x${liveFrame.screenHeightPx})."
        }

        activePromptJob?.cancel()
        activePromptJob = scope.launch {
            _state.update {
                it.copy(
                    orbState = OrbState.THINKING,
                    statusLine = "Thinking with ${currentSettings.model.badge}…",
                    errorBanner = null,
                    lastFrameBytes = liveFrame?.jpegSizeBytes ?: 0,
                    framesProcessed = it.framesProcessed + if (frameToUse != null) 1 else 0,
                )
            }
            addTimeline("You: \"${clean.take(40)}\"", mode.label)

            try {
                val decision = aiClient.analyzeScreenAndPlan(
                    userPrompt = clean,
                    screenshot = frameToUse,
                    settings = currentSettings,
                    mode = mode,
                    screenContextNote = contextNote,
                    onFailoverNotice = { notice ->
                        showToast(notice)
                        addTimeline(notice, "Quota fallback", isWarning = true)
                    }
                )

                // Handle live overlay restyling via voice/text
                if (decision.restyleAccentHex != null ||
                    decision.restyleBackgroundHex != null ||
                    decision.restyleTextHex != null
                ) {
                    settingsRepo.update { prev ->
                        prev.copy(
                            overlayPalette = prev.overlayPalette.copy(
                                accentHex = decision.restyleAccentHex ?: prev.overlayPalette.accentHex,
                                backgroundHex = decision.restyleBackgroundHex ?: prev.overlayPalette.backgroundHex,
                                textHex = decision.restyleTextHex ?: prev.overlayPalette.textHex,
                            )
                        )
                    }
                    showToast("Updated overlay theme")
                }

                val existingMarks = if (decision.clearMarks) emptyList() else _state.value.overlayMarks
                val combinedMarks = (existingMarks + decision.marks).takeLast(12)

                val primaryMark = combinedMarks.firstOrNull()
                val nextCursor = when {
                    mode == AgentMode.ACT && decision.action.type != PlannedActionType.NONE -> CursorState(
                        visible = true,
                        x = decision.action.x,
                        y = decision.action.y,
                        label = decision.action.targetLabel.ifBlank { decision.stepTitle },
                        isClicking = false,
                    )
                    primaryMark != null -> CursorState(
                        visible = true,
                        x = primaryMark.x,
                        y = primaryMark.y,
                        label = decision.stepTitle,
                        isClicking = false,
                    )
                    else -> _state.value.cursor
                }

                _state.update {
                    it.copy(
                        overlayMarks = combinedMarks,
                        cursor = nextCursor,
                        lastNarration = decision.narration,
                        activeModelBadge = if (decision.usedFallback) "3.5-Lite" else currentSettings.model.badge,
                        statusLine = decision.stepTitle,
                        orbState = if (mode == AgentMode.ACT) OrbState.ACTING else OrbState.TEACHING,
                    )
                }
                startMarkPruner()
                addTimeline(decision.stepTitle, decision.narration)
                voiceIo.speak(decision.narration, currentSettings.voiceEnabled)

                // Act mode execution + safety review gate
                if (mode == AgentMode.ACT && decision.action.type != PlannedActionType.NONE) {
                    val safetyReq = SafetyGuard.evaluate(
                        action = decision.action,
                        settings = currentSettings,
                        stepContext = decision.stepTitle,
                    )
                    if (safetyReq != null) {
                        _state.update {
                            it.copy(
                                pendingSafety = safetyReq,
                                orbState = OrbState.SAFETY_PAUSE,
                                statusLine = "Safety pause · ${safetyReq.riskCategory}",
                            )
                        }
                        addTimeline("Safety pause: ${safetyReq.title}", safetyReq.reason, isWarning = true)
                    } else {
                        performAction(decision.action, currentSettings)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini planning failed", e)
                val msg = e.localizedMessage ?: "Gemini request failed."
                _state.update {
                    it.copy(
                        orbState = OrbState.ERROR,
                        errorBanner = msg,
                        statusLine = "Request error",
                    )
                }
                addTimeline("AI Error", msg, isError = true)
                showToast(msg)
            }
        }
    }

    fun allowPendingSafetyAction() {
        val pending = _state.value.pendingSafety ?: return
        _state.update {
            it.copy(
                pendingSafety = null,
                orbState = OrbState.ACTING,
                statusLine = "Confirmed · executing once",
            )
        }
        addTimeline("Allowed once: ${pending.title}", pending.action.targetLabel)
        performAction(pending.action, settings.value)
    }

    fun cancelPendingSafetyAction() {
        val pending = _state.value.pendingSafety ?: return
        _state.update {
            it.copy(
                pendingSafety = null,
                orbState = if (it.isRunning) OrbState.TEACHING else OrbState.IDLE,
                statusLine = "Cancelled sensitive action",
            )
        }
        addTimeline("Cancelled: ${pending.title}", "Blocked by user", isWarning = true)
        showToast("Action cancelled")
    }

    private fun performAction(action: PlannedAction, currentSettings: AppSettings) {
        val ripple = OverlayMark(
            kind = MarkKind.ACTION_RIPPLE,
            x = action.x,
            y = action.y,
            label = action.targetLabel,
            createdAtMs = System.currentTimeMillis(),
            expiresAtMs = System.currentTimeMillis() + 1_800L,
        )
        _state.update {
            it.copy(
                cursor = CursorState(
                    visible = true,
                    x = action.x,
                    y = action.y,
                    label = action.targetLabel.ifBlank { "Acting" },
                    isClicking = true,
                ),
                overlayMarks = (it.overlayMarks + ripple).takeLast(14),
            )
        }
        scope.launch {
            delay(360L)
            _state.update { it.copy(cursor = it.cursor.copy(isClicking = false)) }
        }
        startMarkPruner()

        val accessibility = SkyDiveAccessibilityService.instance
        if (accessibility != null && !_state.value.isUsingSandbox) {
            accessibility.executeAction(action, currentSettings.gestureSpeed) { ok, label ->
                scope.launch {
                    addTimeline(
                        title = if (ok) "Executed: $label" else "Failed: $label",
                        detail = action.targetLabel,
                        isWarning = !ok,
                    )
                    _state.update { it.copy(statusLine = if (ok) "Done · $label" else label) }
                }
            }
        } else {
            val label = action.targetLabel.ifBlank { action.type.name.lowercase().replace('_', ' ') }
            addTimeline("Sandbox ripple: $label", "(${action.x}, ${action.y})")
        }
    }

    fun triggerSandboxDemo(kind: String) {
        val now = System.currentTimeMillis()
        when (kind) {
            "cursor" -> {
                _state.update {
                    it.copy(
                        cursor = CursorState(visible = true, x = 220, y = 260, label = "Pointing…", isClicking = false),
                        statusLine = "AI Mouse Arrow active",
                    )
                }
                scope.launch {
                    delay(480L)
                    _state.update {
                        it.copy(
                            cursor = CursorState(visible = true, x = 500, y = 340, label = "Export Report", isClicking = false)
                        )
                    }
                    delay(620L)
                    _state.update {
                        it.copy(
                            cursor = CursorState(visible = true, x = 500, y = 340, label = "Tap!", isClicking = true),
                            overlayMarks = (it.overlayMarks + OverlayMark(
                                kind = MarkKind.ACTION_RIPPLE,
                                x = 500, y = 340,
                                createdAtMs = System.currentTimeMillis(),
                                expiresAtMs = System.currentTimeMillis() + 1_600L,
                            )).takeLast(12),
                        )
                    }
                    startMarkPruner()
                    delay(350L)
                    _state.update {
                        it.copy(cursor = it.cursor.copy(isClicking = false, label = "Ready"))
                    }
                }
                addTimeline("Cursor preview: Glided to Export", "Mouse arrow active")
            }

            "teach" -> {
                setMode(AgentMode.TEACH)
                _state.update {
                    it.copy(
                        cursor = CursorState(visible = true, x = 440, y = 320, label = "Look here", isClicking = false),
                        overlayMarks = listOf(
                            OverlayMark(
                                kind = MarkKind.HIGHLIGHT_BOX,
                                x = 500, y = 300, width = 760, height = 170,
                                label = "Export Report",
                                createdAtMs = now, expiresAtMs = now + 9_000L,
                            ),
                            OverlayMark(
                                kind = MarkKind.DIRECTIONAL_ARROW,
                                x = 220, y = 520, x2 = 430, y2 = 340,
                                label = "Tap here",
                                createdAtMs = now, expiresAtMs = now + 9_000L,
                            ),
                            OverlayMark(
                                kind = MarkKind.NOTE_CARD,
                                x = 500, y = 590,
                                label = "Choose PDF or CSV to share cleanly.",
                                createdAtMs = now, expiresAtMs = now + 9_000L,
                            ),
                        ),
                        orbState = OrbState.TEACHING,
                        statusLine = "Teach demo · highlighting Export",
                    )
                }
                startMarkPruner()
                addTimeline("Teach preview: Highlighted Export", "Cursor + box + arrow + note")
            }

            "safety" -> {
                setMode(AgentMode.ACT)
                val req = SafetyGuard.evaluate(
                    action = PlannedAction(
                        type = PlannedActionType.TAP,
                        x = 720,
                        y = 760,
                        targetLabel = "Delete Draft",
                        riskHint = "high",
                    ),
                    settings = settings.value.copy(safetyConfirmHighStakes = true),
                    stepContext = "Delete Draft confirmation",
                )
                if (req != null) {
                    _state.update {
                        it.copy(
                            pendingSafety = req,
                            orbState = OrbState.SAFETY_PAUSE,
                            statusLine = "Safety pause · Destructive",
                        )
                    }
                    addTimeline("Safety review triggered", "Awaiting Allow Once / Cancel", isWarning = true)
                }
            }
        }
    }

    fun testConnection() {
        scope.launch {
            _state.update { it.copy(connectionTest = ConnectionTestState.Testing) }
            val result = aiClient.testConnection(settings.value)
            _state.update { it.copy(connectionTest = result) }
            when (result) {
                is ConnectionTestState.Success -> showToast("Connected to ${result.modelName} (${result.latencyMs}ms)")
                is ConnectionTestState.Failed -> showToast(result.message)
                else -> Unit
            }
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        scope.launch { settingsRepo.update(transform) }
    }

    fun dismissErrorBanner() {
        _state.update { it.copy(errorBanner = null) }
    }

    fun showToast(message: String) {
        toastDismissJob?.cancel()
        _state.update { it.copy(toastMessage = message) }
        toastDismissJob = scope.launch {
            delay(3_600L)
            _state.update { if (it.toastMessage == message) it.copy(toastMessage = null) else it }
        }
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (_state.value.isRunning) {
                delay(1_000L)
                val idleMinutes = settings.value.idleTimeoutMinutes
                val idleMs = System.currentTimeMillis() - lastActivityAtMs
                if (idleMs >= idleMinutes * 60_000L) {
                    stopSession("Idle Quota Guard ($idleMinutes min)")
                    showToast("Auto-stopped after $idleMinutes min of inactivity to protect quota")
                    break
                }
                _state.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1L) }
            }
        }
    }

    private fun startMarkPruner() {
        if (markPrunerJob?.isActive == true) return
        markPrunerJob = scope.launch {
            while (true) {
                val now = System.currentTimeMillis()
                val curr = _state.value.overlayMarks
                if (curr.isEmpty()) break
                val remaining = curr.filter { it.expiresAtMs > now }
                if (remaining.size != curr.size) {
                    _state.update { it.copy(overlayMarks = remaining) }
                }
                if (remaining.isEmpty()) break
                delay(350L)
            }
        }
    }

    private fun addTimeline(
        title: String,
        detail: String = "",
        isWarning: Boolean = false,
        isError: Boolean = false,
    ) {
        val entry = TimelineEntry(
            title = title,
            detail = detail,
            mode = _state.value.mode,
            timestampLabel = timeFormat.format(Date()),
            isWarning = isWarning,
            isError = isError,
        )
        _state.update { it.copy(timeline = (listOf(entry) + it.timeline).take(MAX_TIMELINE_ITEMS)) }
    }

    private fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val expected = ComponentName(context, SkyDiveAccessibilityService::class.java).flattenToString()
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            if (splitter.next().equals(expected, ignoreCase = true)) return true
        }
        return false
    }

    companion object {
        @Volatile
        private var INSTANCE: SkyDiveSessionController? = null

        fun getInstance(context: Context): SkyDiveSessionController =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: SkyDiveSessionController(context.applicationContext).also { INSTANCE = it }
            }
    }
}
