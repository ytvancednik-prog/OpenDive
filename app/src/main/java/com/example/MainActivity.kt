package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.service.SkyDiveOverlayService
import com.example.service.SkyDiveSessionController
import com.example.ui.screens.CockpitScreen
import com.example.ui.screens.SettingsSheet
import com.example.ui.theme.SkyDiveTheme

class MainActivity : ComponentActivity() {

    private lateinit var controller: SkyDiveSessionController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase operations.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        controller = SkyDiveSessionController.getInstance(this)
        controller.attachActivity(this)

        setContent {
            val state by controller.state.collectAsStateWithLifecycle()
            val settings by controller.settings.collectAsStateWithLifecycle()
            var showSettings by rememberSaveable {
                mutableStateOf(intent?.getBooleanExtra(EXTRA_OPEN_SETTINGS, false) == true)
            }

            val notificationPermLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { controller.refreshPermissions() }

            val micPermLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                controller.refreshPermissions()
                if (granted) {
                    controller.toggleMic()
                } else {
                    controller.showToast("Microphone denied — use the inline text bar instead")
                }
            }

            val screenCaptureLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                val data = result.data
                if (result.resultCode == RESULT_OK && data != null) {
                    com.example.service.ScreenCaptureService.start(this, result.resultCode, data)
                    if (Settings.canDrawOverlays(this)) {
                        SkyDiveOverlayService.showDock(this)
                    }
                } else {
                    controller.showToast("Screen capture cancelled — sandbox mode remains ready")
                }
                controller.refreshPermissions()
            }

            val overlaySettingsLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) {
                controller.refreshPermissions()
                if (Settings.canDrawOverlays(this)) {
                    SkyDiveOverlayService.showDock(this)
                }
            }

            val accessibilitySettingsLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) {
                controller.refreshPermissions()
            }

            val systemVoiceFallbackLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode == RESULT_OK) {
                    val text = result.data
                        ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                        ?.firstOrNull()
                        .orEmpty()
                    if (text.isNotBlank()) {
                        controller.handleSystemVoiceResult(text)
                    }
                }
            }

            LaunchedEffect(Unit) {
                controller.setSystemVoiceFallbackHandler {
                    try {
                        val voiceIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(
                                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                            )
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to Opendive…")
                        }
                        systemVoiceFallbackLauncher.launch(voiceIntent)
                    } catch (_: Throwable) {
                        controller.showToast("Voice input unavailable — use the text box below")
                        controller.toggleTextInput()
                    }
                }
            }

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            SkyDiveTheme {
                CockpitScreen(
                    state = state,
                    settings = settings,
                    onSetMode = controller::setMode,
                    onToggleMic = {
                        val granted = ContextCompat.checkSelfPermission(
                            this,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            controller.toggleMic()
                        } else {
                            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onToggleText = controller::toggleTextInput,
                    onSubmitPrompt = { controller.submitPrompt(it) },
                    onClearMarks = controller::clearMarks,
                    onToggleTimeline = controller::toggleTimeline,
                    onOpenSettings = { showSettings = true },
                    onStartStopSession = {
                        if (state.isRunning) {
                            controller.emergencyStop("Stopped")
                        } else {
                            controller.startSession(sandboxMode = !controller.captureManager.isActive)
                        }
                    },
                    onLaunchFloatingDock = {
                        if (Settings.canDrawOverlays(this)) {
                            SkyDiveOverlayService.showDock(this)
                            controller.showToast("Floating dock launched over apps")
                        } else {
                            val i = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:$packageName")
                            )
                            overlaySettingsLauncher.launch(i)
                        }
                    },
                    onRequestOverlayPermission = {
                        val i = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                        overlaySettingsLauncher.launch(i)
                    },
                    onRequestAccessibilityPermission = {
                        accessibilitySettingsLauncher.launch(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    onRequestScreenCapture = {
                        val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                        screenCaptureLauncher.launch(mgr.createScreenCaptureIntent())
                    },
                    onTriggerSandboxDemo = controller::triggerSandboxDemo,
                    onToggleCursor = controller::toggleCursor,
                    onAllowSafety = controller::allowPendingSafetyAction,
                    onCancelSafety = controller::cancelPendingSafetyAction,
                    onDismissError = controller::dismissErrorBanner,
                )

                if (showSettings) {
                    SettingsSheet(
                        settings = settings,
                        connectionTest = state.connectionTest,
                        onUpdate = controller::updateSettings,
                        onTestConnection = controller::testConnection,
                        onDismiss = { showSettings = false },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::controller.isInitialized) {
            controller.attachActivity(this)
            controller.refreshPermissions()
        }
    }

    override fun onDestroy() {
        if (::controller.isInitialized) {
            controller.setSystemVoiceFallbackHandler(null)
            controller.attachActivity(null)
        }
        super.onDestroy()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && ::controller.isInitialized) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_ESCAPE -> {
                    if (controller.handleHardwareEscapeKey()) return true
                }

                KeyEvent.KEYCODE_D -> {
                    if (event.isCtrlPressed || event.isMetaPressed) {
                        controller.toggleTextInput()
                        return true
                    }
                }

                KeyEvent.KEYCODE_SPACE -> {
                    if ((event.isCtrlPressed || event.isMetaPressed) && event.isShiftPressed) {
                        controller.emergencyStop("Hotkey Stop")
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    companion object {
        const val EXTRA_OPEN_SETTINGS = "extra_open_settings"
    }
}
